package io.github.scsowo.pixelstrike.demo;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.*;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class RoundBodiesGameTest {
    @GameTest(template="rollback",timeoutTicks=60)
    public static void bodyPhysics(GameTestHelper h) throws ReflectiveOperationException {
        var level=h.getLevel();
        var base=h.absolutePos(new BlockPos(3,3,3));
        var victim=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"Body"));
        victim.moveTo(base.getX()+.5,base.getY(),base.getZ()+.5,0,0);
        var field=RoundDemo.State.class.getDeclaredField("pause");
        field.setAccessible(true);
        var previous=field.get(RoundDemo.state());
        try {
            for(var pos:BlockPos.betweenClosed(base.offset(-2,-1,-2),base.offset(2,2,2)))
                level.setBlockAndUpdate(pos,(pos.getY()<base.getY()?Blocks.STONE:Blocks.AIR).defaultBlockState());
            RoundBodies.died(level,victim,true,null,false);
            RoundBodies.died(level,victim,true,null,false);
            h.assertTrue(RoundBodies.active(level).size()==1,"duplicate body");
            var body=RoundBodies.active(level).iterator().next();
            h.assertTrue(victim.getUUID().equals(RoundBodies.owner(body)),"owner mismatch");
            var initial=body.pose();
            var pause=new MatchPause();
            pause.disconnect(UUID.randomUUID(),true,false,RoundClock.Phase.READY);
            field.set(RoundDemo.state(),pause);
            var origin=initial[Ragdoll.PELVIS].add(-2,0,0);
            RoundBodies.impulse(level,origin,7,.7);
            RoundBodies.tick(level);
            h.assertTrue(Arrays.equals(initial,body.pose()),"body moved during pause");
            field.set(RoundDemo.state(),new MatchPause());
            var wall=base.west();
            level.setBlockAndUpdate(wall,Blocks.STONE.defaultBlockState());
            RoundBodies.impulse(level,origin,7,.7);
            RoundBodies.tick(level);
            h.assertTrue(body.point(Ragdoll.PELVIS).distanceTo(initial[Ragdoll.PELVIS])<.15,"blast passed through wall");
            level.setBlockAndUpdate(wall,Blocks.AIR.defaultBlockState());
            RoundBodies.impulse(level,origin,7,.7);
            RoundBodies.tick(level);
            h.assertTrue(body.point(Ragdoll.PELVIS).x-initial[Ragdoll.PELVIS].x>.1,"missing blast impulse");
        } finally {
            field.set(RoundDemo.state(),previous);
            RoundBodies.clear();
        }
        h.assertTrue(RoundBodies.active(level).isEmpty(),"round cleanup");
        h.succeed();
    }
}
