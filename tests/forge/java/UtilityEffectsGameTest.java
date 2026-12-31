package io.github.scsowo.pixelstrike.demo;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.*;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.*;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class UtilityEffectsGameTest {
    private static final class Capture extends Connection {
        int packets,bursts,sparks;
        Capture() {super(PacketFlow.SERVERBOUND);}
        @Override public void send(Packet<?> packet,net.minecraft.network.PacketSendListener callback) {
            send(packet);
        }
        @Override public void send(Packet<?> packet) {
            if(packet instanceof ClientboundLevelParticlesPacket p) {
                packets++;
                if(p.getParticle()==ParticleTypes.EXPLOSION_EMITTER) bursts+=p.getCount();
                if(p.getParticle()==ParticleTypes.CRIT) sparks+=p.getCount();
            }
        }
    }

    private static java.lang.reflect.Field field(String key) throws ReflectiveOperationException {
        var f=RoundDemo.State.class.getDeclaredField(key);
        f.setAccessible(true);
        return f;
    }

    @GameTest(template="rollback",timeoutTicks=60)
    @SuppressWarnings("unchecked")
    public static void resultKeepsUtility(GameTestHelper h) throws ReflectiveOperationException {
        var w=h.getLevel();
        var feet=h.absolutePos(new BlockPos(1,2,4));
        var center=feet.east(3).above();
        var fire=Vec3.atCenterOf(feet);
        var p=new FakePlayer(w,new GameProfile(UUID.randomUUID(),"RoundProbe"));
        new ServerGamePacketListenerImpl(w.getServer(),new Capture(),p);
        var at=Vec3.atBottomCenterOf(feet.east(6));
        p.moveTo(at.x,at.y,at.z,0,0);
        var spawns=(Map<UUID,SpawnPoints.Spawn>)field("spawns").get(RoundDemo.state());
        var level=field("level");
        var oldLevel=level.get(RoundDemo.state());
        var state=field("clock");
        var oldClock=state.get(RoundDemo.state());
        var clock=new RoundClock();
        var snapshot=RoundUtility.class.getDeclaredMethod("snapshot");
        snapshot.setAccessible(true);
        try {
            level.set(RoundDemo.state(),w);
            state.set(RoundDemo.state(),clock);
            clock.phase=RoundClock.Phase.LIVE;
            spawns.put(p.getUUID(),new SpawnPoints.Spawn(at,0,0));
            w.players().add(p);
            RoundUtility.clear(w);
            for(int x=-3;x<=3;x++) w.setBlockAndUpdate(center.east(x),Blocks.AIR.defaultBlockState());
            var source=Vec3.atCenterOf(center);
            RoundUtility.detonate(w,p,UtilityItem.Kind.SMOKE,source);
            for(int i=0;i<30;i++) RoundUtility.tick(w);
            // Use a separate fire patch, beyond the smoke's suppression radius.
            var flame=fire.add(0,0,6);
            RoundUtility.addFlame(p,flame);
            RoundUtility.detonate(w,p,UtilityItem.Kind.FLASH,p.getEyePosition());
            h.assertTrue(RoundUtility.launch(p,UtilityItem.Kind.FLASH,ThrowPower.LOW),"live throw");
            clock.decide(RoundClock.Outcome.TIME);
            RoundUtility.tick(w);
            h.assertTrue(RoundUtility.burning(flame),"lost fire at result");
            h.assertTrue(!RoundUtility.sees(p,p.getEyePosition()),"lost blindness at result");
            h.assertTrue(RoundUtility.obscured(source.add(-2,0,0),source.add(2,0,0)),"lost smoke at result");
            h.assertTrue(!RoundUtility.launch(p,UtilityItem.Kind.HE,ThrowPower.HIGH),"new throw during result");
            var frame=(CompoundTag)snapshot.invoke(null);
            h.assertTrue(frame.getList("throws",Tag.TAG_COMPOUND).getCompound(0).getInt("age")==1,"flight frozen");
            h.assertTrue(frame.getList("clouds",Tag.TAG_COMPOUND).getCompound(0).getInt("age")==31,"reset smoke age");
            for(int i=1;i<140;i++) {clock.tick(false,1,1);RoundUtility.tick(w);}
            h.assertTrue(!RoundUtility.burning(flame) && RoundUtility.sees(p,p.getEyePosition()),"expiry");
            h.assertTrue(clock.ctScore==1 && clock.tScore==0 && clock.phase==RoundClock.Phase.RESULT,"rescore");
            h.assertTrue(RoundUtility.targets(w).contains(p),"missing combatant during ordinary result");
            clock.tScore=RoundClock.TARGET;
            RoundUtility.addFlame(p,flame);
            RoundUtility.addFlame(p,source);
            RoundUtility.tick(w);
            h.assertTrue(RoundUtility.burning(flame),"distant fire cleared at match end");
            h.assertTrue(!RoundUtility.burning(source),"smoke stopped putting out fire");
            h.assertTrue(RoundUtility.targets(w).isEmpty(),"terminal damage");
            clock.remaining=0;
            RoundUtility.tick(w);
            h.assertTrue(!RoundUtility.hasFire() && RoundUtility.now()==0
                    && !RoundUtility.obscured(source.add(-2,0,0),source.add(2,0,0)),"leaked into next round");
        } finally {
            RoundUtility.clear(w);
            w.players().remove(p);
            spawns.remove(p.getUUID());
            state.set(RoundDemo.state(),oldClock);
            level.set(RoundDemo.state(),oldLevel);
        }
        h.succeed();
    }

    @GameTest(template="rollback",timeoutTicks=60)
    @SuppressWarnings("unchecked")
    public static void grenadeVisibility(GameTestHelper h) throws ReflectiveOperationException {
        var w=h.getLevel();
        var feet=h.absolutePos(new BlockPos(4,2,2));
        var p=new FakePlayer(w,new GameProfile(UUID.randomUUID(),"FlashProbe"));
        var net=new Capture();
        new ServerGamePacketListenerImpl(w.getServer(),net,p);
        p.moveTo(feet.getX()+.5,feet.getY(),feet.getZ()+.5,0,0);
        var at=p.getEyePosition().add(0,0,4);
        var middle=BlockPos.containing(at.add(0,0,-2));
        for(int dz=-2;dz<=2;dz++) w.setBlockAndUpdate(middle.south(dz),Blocks.AIR.defaultBlockState());
        int direct=RoundUtility.flashDuration(w,p,p,at);
        h.assertTrue(direct==Flashbang.duration(4,1),"head-on flash");
        p.setYRot(180);
        h.assertTrue(RoundUtility.flashDuration(w,p,p,at)==Flashbang.duration(4,-1),"turned away");
        p.setYRot(0);
        w.setBlockAndUpdate(middle,Blocks.STONE.defaultBlockState());
        h.assertTrue(RoundUtility.flashDuration(w,p,p,at)==0,"flash through a wall");
        w.setBlockAndUpdate(middle,Blocks.AIR.defaultBlockState());
        var cloud=SmokeCloud.spread(middle,pos->true);
        for(int t=0;t<40;t++) cloud.tick();
        var field=RoundUtility.State.class.getDeclaredField("smoke");
        field.setAccessible(true);
        var smoke=(List<SmokeCloud>)field.get(RoundUtility.state());
        smoke.add(cloud);
        w.players().add(p);
        try {
            h.assertTrue(RoundUtility.flashDuration(w,p,p,at)==0,"flash through smoke");
            w.setBlockAndUpdate(middle.below(),Blocks.STONE.defaultBlockState());
            RoundUtility.detonate(w,p,UtilityItem.Kind.HE,Vec3.atCenterOf(middle));
            h.assertTrue(net.packets==2 && net.bursts==1 && net.sparks>0,"HE particle budget");
            h.assertTrue(w.getBlockState(middle.below()).is(Blocks.STONE),"HE damaged blocks");
            h.assertTrue(RoundUtility.flashDuration(w,p,p,at)==direct,"HE cavity should admit flash");
        } finally {
            w.players().remove(p);
            smoke.remove(cloud);
        }
        h.succeed();
    }
}
