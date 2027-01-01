package io.github.scsowo.pixelstrike.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.particle.SimpleAnimatedParticle;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import io.github.scsowo.pixelstrike.demo.C4Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * 客户端爆炸状态。光效由 {@link BlastRenderer} 绘制。
 */
public final class ClientFx {

    private static final List<Fx> EFFECTS = new ArrayList<>();
    private static final java.util.Map<Integer,Stagger> impacts=new java.util.HashMap<>();
    record Stagger(io.github.scsowo.pixelstrike.network.PixelStrikeNetwork.Impact hit,long start) {
        float weight(double time) {
            double t=(time-start)/17;
            if(t<0 || t>=1) return 0;
            return hit.power()*(float)(Math.sin(Math.PI*Math.pow(t,.57))*(1-.35*t));
        }
    }
    private static net.minecraft.client.multiplayer.ClientLevel world;
    private static void checkWorld() {
        var level=Minecraft.getInstance().level;
        if(world!=level) {impacts.clear(); EFFECTS.clear(); world=level;}
    }
    public static void impact(io.github.scsowo.pixelstrike.network.PixelStrikeNetwork.Impact hit) {
        checkWorld();
        if(world!=null) impacts.put(hit.id(),new Stagger(hit,world.getGameTime()));
    }
    static Stagger stagger(int id) {checkWorld();return impacts.get(id);}
    /** C4 安放期间同步过来的预计伤害，画在血条上 */
    private static float pendingDamage;
    private static long expires;
    private static net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;

    private ClientFx() {
    }

    public static void setPendingDamage(float damage) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        dimension = level.dimension();
        expires = level.getGameTime() + 10;
        pendingDamage = Math.max(0.0f, damage);
    }

    public static float pendingDamage() {
        var level = Minecraft.getInstance().level;
        if (level == null || level.dimension() != dimension || level.getGameTime() >= expires
                || level.getGameTime() < expires - 10) pendingDamage = 0;
        return pendingDamage;
    }

    public static void add(double x, double y, double z,
                           float damageRadius, float visualRadius, int lifeTicks, boolean sparks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        Vec3 center = new Vec3(x, y, z);
        if (lifeTicks == 0) {
            GlassFx.start(center, visualRadius, 0);
            return;
        }
        // 远处补足空间音效的衰减，旁观玩家也按摄像机位置判断。
        double distance = mc.gameRenderer.getMainCamera().getPosition().distanceTo(center);
        float volume = (float) Math.min(1.0, (distance - 48.0) / 48.0) * 0.6f;
        if (volume > 0) {
            mc.getSoundManager().play(new SimpleSoundInstance(C4Sound.DISTANT,SoundSource.BLOCKS,volume,1f,
                    SoundInstance.createUnseededRandom(),false,0,SoundInstance.Attenuation.NONE,x,y,z,false));
        }
        io.github.scsowo.pixelstrike.PixelStrike.LOGGER.info("C4 wave shader={} radius={} visual={} ticks={} cameraDistance={}",ObjectiveLight.shaders(),damageRadius,visualRadius,lifeTicks,Math.round(distance));
        GlassFx.start(center, visualRadius, lifeTicks);
        checkWorld();
        var fx=new Fx(center,damageRadius,visualRadius,Math.max(1,lifeTicks),now);
        fx.terrain = new BlastTerrain(center);
        EFFECTS.add(fx);
        if(sparks) fx.particles=new BlastParticles(center,damageRadius);
        tickEffects();
    }

    static void tickEffects() {
        if(EFFECTS.isEmpty()) return;
        checkWorld();
        if(world==null) return;
        var mc=Minecraft.getInstance();
        var camera=mc.gameRenderer.getMainCamera().getPosition();
        var density=mc.options.particles().get();
        for(var fx:EFFECTS) {
            int age=(int)(world.getGameTime()-fx.start);
            if (age < 0 || age >= fx.life) continue;
            var terrain = fx.terrain;
            terrain.sample(world,camera,age,fx.visualRadius * ((float)age / fx.life));
            if (fx.particles == null || !terrain.loaded) continue;
            fx.particles.tick(age,camera,(spark,x,y,z,vx,vy,vz)->{
                // The particle engine lets us tint a full-bright sprite. Apply the usual client
                // distance and density limits here because this bypasses LevelRenderer.
                if (density==ParticleStatus.MINIMAL || camera.distanceToSqr(x,y,z)>32*32) return;
                if (density==ParticleStatus.DECREASED && world.random.nextInt(3)==0) return;
                float dx=(float)(x-fx.pos.x), dz=(float)(z-fx.pos.z);
                if (!terrain.clear(dx,dz) || y-fx.pos.y >= terrain.roof(terrain.cellX(dx),terrain.cellZ(dz))) return;
                var dot=mc.particleEngine.createParticle(ParticleTypes.END_ROD,x,y,z,vx,vy,vz);
                if (dot==null) return;
                dot.setLifetime(spark?8:11);
                dot.scale(spark?.62f:.78f);
                dot.setColor(1,spark?.42f:.04f,spark?.52f:.12f);
                if (dot instanceof SimpleAnimatedParticle p) p.setFadeColor(0xb70014);
            });
            if(age>=BlastParticles.TICKS) fx.particles=null;
        }
    }

    /** 取出未过期的特效，顺手清理过期的。 */
    public static List<Fx> active(long now) {
        checkWorld();
        impacts.values().removeIf(i->now-i.start>18);
        EFFECTS.removeIf(fx -> fx.isDone(now));
        return EFFECTS;
    }

    public static final class Fx {
        BlastTerrain terrain;
        private BlastParticles particles;
        public final Vec3 pos;
        public final float damageRadius;
        public final float visualRadius;
        public final int life;
        public final long start;

        Fx(Vec3 pos, float damageRadius, float visualRadius, int life, long start) {
            this.pos = pos;
            this.damageRadius = damageRadius;
            this.visualRadius = visualRadius;
            this.life = life;
            this.start = start;
        }

        public float progress(long now, float partial) {
            return Math.min(1.0f, (now - start + partial) / life);
        }

        boolean isDone(long now) {
            return now - start > life;
        }
    }
}
