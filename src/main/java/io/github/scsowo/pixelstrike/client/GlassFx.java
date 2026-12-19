package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.scsowo.pixelstrike.demo.GlassRound;
import io.github.scsowo.pixelstrike.demo.GlassRules;
import io.github.scsowo.pixelstrike.network.GlassPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.*;

public final class GlassFx {
    private static final int MAX_SHARDS = 384;
    private static final Map<BlockPos, Pulse> pulses = new LinkedHashMap<>();
    private static final Map<BlockPos, Scar> scars = new HashMap<>();
    private record Scar(Vec3 center, long start, float radius, int ticks) {}
    private static long nextScan;
    private static final List<Shard> shards = new ArrayList<>();
    private static ClientLevel world;
    private static int nextId = -500000;
    private static long nextSound, nextBreak;
    private static final Random random = new Random();

    private record Pulse(int id, long start, boolean crack, int rgb) {}

    private static int tint(BlockState s) {
        if (s.getBlock() instanceof BeaconBeamBlock stained)
            return stained.getColor().getTextColor();
        return s.is(Blocks.TINTED_GLASS) ? 0xa79abc : 0xc9f5ff;
    }

    private static void clear() {
        if (world != null) pulses.forEach((pos, p) -> world.destroyBlockProgress(p.id, pos, -1));
        pulses.clear();
        scars.clear();
        nextScan = 0;
        shards.clear();
        nextSound = nextBreak = 0;
        world = null;
    }

    private static void bind(ClientLevel level) {
        if (world != level) {
            clear();
            world = level;
        }
    }

    // Sample nearby, loaded windows on each client. Never request remote chunks.
    static void start(Vec3 center, float radius, int ticks) {
        var mc = Minecraft.getInstance();
        bind(mc.level);
        if (world == null) return;
        long now = world.getGameTime();
        // A zero-duration replay restores old cracks without sound or camera effects.
        scars.putIfAbsent(BlockPos.containing(center), new Scar(center, ticks == 0 ? now-100 : now, radius, ticks));
        if (ticks > 0) scan(center, radius, ticks);
        nextScan = now + 8;
    }

    private static void scan(Vec3 center, float radius, int ticks) {
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        BlockPos origin = BlockPos.containing(camera);
        if (center == null && scars.values().stream().noneMatch(s -> s.center.distanceToSqr(camera) <= 82*82)) return;
        long now = world.getGameTime();
        int added = 0;
        // Vanilla destroy overlays are visible within 32 blocks. Skip sections without glass.
        for (int cx=(origin.getX()-32)>>4; cx<=((origin.getX()+32)>>4); cx++) {
            for (int cz=(origin.getZ()-32)>>4; cz<=((origin.getZ()+32)>>4); cz++) {
                var chunk = world.getChunkSource().getChunkNow(cx,cz);
                if (chunk == null) continue;
                int low = Math.max(world.getMinSection(), (origin.getY()-32)>>4);
                int high = Math.min(world.getMaxSection()-1, (origin.getY()+32)>>4);
                for (int cy=low; cy<=high; cy++) {
                    var section = chunk.getSection(world.getSectionIndexFromSectionY(cy));
                    if (section.hasOnlyAir() || !section.maybeHas(GlassRound::glass)) continue;
                    for (int i=0; i<4096; i++) {
                        int x=i&15, y=i>>8, z=(i>>4)&15;
                        BlockState s = section.getBlockState(x,y,z);
                        if (s.isAir() || !GlassRound.glass(s)) continue;
                        BlockPos pos = new BlockPos(cx*16+x, cy*16+y, cz*16+z);
                        if (pos.distToCenterSqr(camera) > 32*32) continue;
                        if (track(pos, s, now, center, radius, ticks, added < 256)) added++;
                    }
                }
            }
        }
    }

    private static boolean track(BlockPos pos, BlockState s, long now, Vec3 center,
                                 float radius, int ticks, boolean allowPulse) {
        Vec3 point = Vec3.atCenterOf(pos);
        long at = Long.MAX_VALUE;
        if (!s.is(Blocks.TINTED_GLASS)) {
            for (Scar scar : scars.values()) {
                double distance = scar.center.distanceTo(point);
                if (distance <= 48) at = Math.min(at, scar.start +
                        GlassRules.arrival(distance, scar.radius, scar.ticks));
            }
        }
        boolean crack = at != Long.MAX_VALUE;
        if (!crack) {
            if (center == null || !allowPulse) return false;
            at = now + GlassRules.arrival(center.distanceTo(point), radius, ticks);
        }
        Pulse old = pulses.get(pos);
        if (old != null && old.crack && old.start <= at) return false;
        int id = old == null ? nextId-- : old.id;
        pulses.put(pos.immutable(), new Pulse(id, at, crack, tint(s)));
        if (crack && at < now-6) world.destroyBlockProgress(id, pos, 7);
        return !crack;
    }

    public static void receive(GlassPacket batch) {
        var mc = Minecraft.getInstance();
        bind(mc.level);
        if (batch.positions().isEmpty() || world == null) {
            clear();
            return;
        }
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        for (int i=0; i<batch.positions().size(); i++) {
            BlockPos pos = batch.positions().get(i);
            Pulse p = pulses.remove(pos);
            if (p != null) world.destroyBlockProgress(p.id, pos, -1);
            Vec3 center = Vec3.atCenterOf(pos);
            if (center.distanceToSqr(camera) > 48 * 48) continue;
            int rgb = tint(Block.stateById(batch.states().get(i)));
            sound(pos, true);
            int pieces = camera.distanceToSqr(center) < 16 * 16 ? 7 : 3;
            for (int k=0; k<pieces && shards.size()<MAX_SHARDS; k++) {
                shards.add(new Shard(center, rgb));
            }
        }
    }

    private static void sound(BlockPos pos, boolean broken) {
        long now = world.getGameTime();
        if (now < (broken ? nextBreak : nextSound)) return;
        world.playLocalSound(pos.getX()+0.5, pos.getY()+0.5, pos.getZ()+0.5,
                broken ? SoundEvents.GLASS_BREAK : SoundEvents.GLASS_HIT, SoundSource.BLOCKS,
                broken ? 1.5f : 0.55f, 0.9f + random.nextFloat()*0.35f, false);
        if (broken) nextBreak = now + 2;
        nextSound = now + 5;
    }

    static void tick() {
        bind(Minecraft.getInstance().level);
        if (world == null || Minecraft.getInstance().player == null) return;
        long now = world.getGameTime();
        if (!scars.isEmpty() && now >= nextScan) {
            scan(null, 1, 0);
            nextScan = now + 15;
        }
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        var it = pulses.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            BlockPos pos = entry.getKey();
            Pulse p = entry.getValue();
            long age = now - p.start;
            if (age < 0) continue;
            if ((!p.crack && age >= 9) || pos.distToCenterSqr(camera) > 33*33 || !world.hasChunkAt(pos)
                    || !GlassRound.glass(world.getBlockState(pos))) {
                world.destroyBlockProgress(p.id, pos, -1);
                it.remove();
                continue;
            }
            if (age <= 1) sound(pos, false);
            if (p.crack && (age <= 6 || age % 40 == 0))
                world.destroyBlockProgress(p.id, pos, (int)Math.min(7, age + 1));
        }
        shards.removeIf(Shard::tick);
    }

    static boolean visible() { return !shards.isEmpty() || !pulses.isEmpty(); }

    static void draw(VertexConsumer out, Matrix4f matrix, float partial) {
        if (world == null || world != Minecraft.getInstance().level) return;
        for (var entry : pulses.entrySet()) {
            Pulse p = entry.getValue();
            float age = world.getGameTime() - p.start + partial;
            if (age < 0 || age >= 9) continue;
            var pos = entry.getKey();
            var shape = world.getBlockState(pos).getShape(world, pos);
            if (shape.isEmpty()) continue;
            var box = shape.bounds().move(pos).inflate(0.004).move(
                    Math.sin(age * 3) * 0.035 * (1-age/9), 0, Math.cos(age*3)*0.025*(1-age/9));
            float alpha = 0.35f * (1 - age/9);
            Vec3 c = box.getCenter();
            Vec3 x = new Vec3(box.getXsize()/2,0,0);
            Vec3 y = new Vec3(0,box.getYsize()/2,0);
            Vec3 z = new Vec3(0,0,box.getZsize()/2);
            for (int sign : new int[]{-1,1}) {
                face(out,matrix,c.add(x.scale(sign)),y,z,p.rgb,alpha);
                face(out,matrix,c.add(z.scale(sign)),x,y,p.rgb,alpha);
                face(out,matrix,c.add(y.scale(sign)),x,z,p.rgb,alpha);
            }
        }
        for (Shard s : shards) s.draw(out, matrix, partial);
    }

    private static void face(VertexConsumer out, Matrix4f m, Vec3 c, Vec3 u, Vec3 v, int rgb, float alpha) {
        vertex(out,m,c.subtract(u).subtract(v),rgb,alpha);
        vertex(out,m,c.add(u).subtract(v),rgb,alpha);
        vertex(out,m,c.add(u).add(v),rgb,alpha);
        vertex(out,m,c.subtract(u).add(v),rgb,alpha);
    }

    private static void vertex(VertexConsumer out, Matrix4f m, Vec3 p, int rgb, float a) {
        out.vertex(m,(float)p.x,(float)p.y,(float)p.z)
                .color((rgb>>16&255)/255f,(rgb>>8&255)/255f,(rgb&255)/255f,a).endVertex();
    }

    private static final class Shard {
        Vec3 pos, previous, velocity;
        final int rgb;
        final double size = 0.045 + random.nextDouble()*0.095;
        final float spin = random.nextFloat()*0.7f - 0.35f;
        final float yaw = random.nextFloat()*6.28f;
        final boolean triangle = random.nextBoolean();
        int age;
        boolean resting;

        Shard(Vec3 center, int color) {
            pos = previous = center.add(random.nextDouble()*0.5-0.25,random.nextDouble()*0.6-0.3,
                    random.nextDouble()*0.5-0.25);
            velocity = new Vec3(random.nextGaussian()*0.095, random.nextDouble()*0.16, random.nextGaussian()*0.095);
            rgb = color;
        }

        boolean tick() {
            if (++age > 120 || !world.hasChunkAt(BlockPos.containing(pos))) return true;
            previous = pos;
            if (resting) return false;
            velocity = velocity.scale(0.97).add(0,-0.035,0);
            Vec3 next = pos.add(velocity);
            var hit = world.clip(new ClipContext(pos,next,ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE,Minecraft.getInstance().player));
            if (hit.getType() == HitResult.Type.MISS) pos = next;
            else if (hit.getDirection() == net.minecraft.core.Direction.UP) {
                pos = hit.getLocation().add(0,0.012,0);
                resting = true;
            } else return true;
            return false;
        }

        void draw(VertexConsumer out, Matrix4f m, float partial) {
            Vec3 c = previous.lerp(pos,partial);
            float angle = resting ? 0 : (age+partial)*spin;
            Vec3 u = new Vec3(size,0,0).yRot(yaw);
            Vec3 v = new Vec3(0,0,size*0.63).xRot(angle).yRot(yaw);
            float alpha = 0.86f * Math.min(1,(120-age)/20f);
            vertex(out,m,c.add(u),rgb,alpha);
            vertex(out,m,c.add(v),rgb,alpha);
            vertex(out,m,c.subtract(u.scale(0.67)),rgb,alpha);
            vertex(out,m,triangle ? c.subtract(u.scale(0.67)) : c.subtract(v),rgb,alpha);
        }
    }

    private GlassFx() {}
}
