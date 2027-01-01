package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class GuardFfaGameTest {
    private static Guards.Guard bot(BlockPos start,boolean t) {
        var state=RoundDemo.state();
        var g=Guards.TYPE.get().create(state.level);
        var pos=Vec3.atBottomCenterOf(start);
        g.key=g.getUUID();
        g.t=t;
        g.moveTo(pos.x,pos.y,pos.z,0,0);
        g.setYHeadRot(0);
        g.setOnGround(true);
        g.gun=new BotGun(g);
        Guards.state().roster.add(g.key);
        Guards.state().live.put(g.key,g);
        state.spawns.put(g.key,new SpawnPoints.Spawn(pos,0,0));
        return g;
    }

    @GameTest(template="rollback",timeoutTicks=60)
    public static void individualContacts(GameTestHelper h) {
        var level=h.getLevel();
        var origin=h.absolutePos(new BlockPos(4,2,4));
        for(var p:BlockPos.betweenClosed(origin.offset(-4,-1,-4),origin.offset(4,3,4)))
            level.setBlockAndUpdate(p,(p.getY()<origin.getY()?Blocks.STONE:Blocks.AIR).defaultBlockState());
        var previous=RoomScope.enter(new RoomScope());
        try {
            var s=RoundDemo.state();
            s.level=level;
            s.clock.phase=RoundClock.Phase.LIVE;
            s.ffa=new FfaMatch(new FfaRules(1200,10));
            s.arena.putIntArray("bounds",Arena.zone(origin.offset(-4,0,-4),origin.offset(4,2,4)));
            Guards.map(level,s.arena,1);
            var guard=bot(origin,true);
            var other=bot(origin.east(3),true);
            other.setPos(Vec3.atBottomCenterOf(origin.north(3)));
            guard.tickCount=1;
            Guards.sound(other,true,50);
            // A sound behind the bot is a fixed clue, not a live tracking handle.
            other.setPos(Vec3.atBottomCenterOf(origin.west(3)));
            guard.deathmatch();
            h.assertTrue(origin.north(3).equals(guard.getNavigation().getTargetPos()),
                    "ignored same-seat gunshot or followed hidden opponent");

            guard.suspendFfa();
            h.assertFalse(guard.canHit(other),"dead guard could still attack");
            Guards.sound(other,true,50);
            guard.resumeFfa();
            guard.tickCount++;
            guard.deathmatch();
            h.assertTrue(origin.east(3).equals(guard.getNavigation().getTargetPos()),
                    "carried sound across lives or patrolled own feet");
            other.t=false;
            Guards.reload(other,false);
            guard.tickCount++;
            guard.deathmatch();
            h.assertTrue(origin.west(3).equals(guard.getNavigation().getTargetPos()),"ignored reload on other side");

            var front=Vec3.atBottomCenterOf(origin.south(3));
            other.setPos(front.add(.3,0,.2));
            s.ffa.rules.spawn(other.key);
            guard.tickCount++;
            guard.deathmatch();
            h.assertTrue(guard.getLookControl().getWantedX()<guard.getX()-2,"aimed at protected player");
            s.ffa.rules.fire(other.key);
            guard.tickCount++;
            guard.deathmatch();
            h.assertTrue(guard.getLookControl().getWantedX()>guard.getX(),"missed visible opponent");
            var nearer=bot(origin.south(3),true);
            nearer.setPos(front.add(-.3,0,0));
            guard.tickCount++;
            guard.deathmatch();
            h.assertTrue(guard.getLookControl().getWantedX()>guard.getX(),"small range change reset aim");
            s.out.add(other.key);
            guard.tickCount++;
            guard.deathmatch();
            h.assertTrue(guard.getLookControl().getWantedZ()>guard.getZ()+2
                    && guard.getLookControl().getWantedX()<guard.getX(),"failed to acquire active same-seat target");
            level.setBlockAndUpdate(origin.south(),Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(origin.south().above(),Blocks.STONE.defaultBlockState());
            guard.tickCount++;
            guard.deathmatch();
            h.assertTrue(guard.getLookControl().getWantedX()<guard.getX()-2,
                    "kept aiming through a wall instead of investigating the last sound");
        } finally {RoomScope.enter(previous);}
        h.succeed();
    }
}
