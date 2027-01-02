package io.github.scsowo.pixelstrike.demo;

import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class FfaSpawnsGameTest {
    @GameTest(template="rollback",timeoutTicks=60)
    public static void checkCapacityAndFloors(GameTestHelper h) {
        var level=h.getLevel();
        var corner=h.absolutePos(new BlockPos(1,2,1));
        for(var p:BlockPos.betweenClosed(corner.below(),corner.offset(3,5,4)))
            level.setBlockAndUpdate(p,(p.getY()<corner.getY()?Blocks.STONE:Blocks.AIR).defaultBlockState());
        var map=new CompoundTag();
        var players=Set.of(UUID.randomUUID(),UUID.randomUUID());
        var opening=new HashMap<UUID,SpawnPoints.Spawn>();
        map.putIntArray("bounds",Arena.zone(corner,corner.offset(3,0,3)));
        var tiny=new FfaSpawns(level,map,new CompoundTag());
        h.assertTrue(tiny.capacity()==1 && !tiny.opening(players,opening),
                "one player at the center could deny every spawn on a 4x4 floor");

        map.putIntArray("bounds",Arena.zone(corner,corner.offset(3,0,4)));
        var compact=new FfaSpawns(level,map,new CompoundTag());
        h.assertTrue(compact.capacity()==2 && compact.opening(players,opening),"4x5 corners exactly 5 apart");
        var enemy=new Zombie(level);
        enemy.setPos(corner.getX()+2,corner.getY(),corner.getZ()+2.5);
        var spot=compact.respawn(List.of(enemy));
        h.assertTrue(spot!=null && enemy.distanceToSqr(spot.pos())>=6.25,"4x5 center prevented respawn");

        for(var p:BlockPos.betweenClosed(corner.above(2),corner.offset(3,2,3)))
            level.setBlockAndUpdate(p,Blocks.STONE.defaultBlockState());
        map.putIntArray("bounds",Arena.zone(corner,corner.offset(3,3,3)));
        var stacked=new FfaSpawns(level,map,new CompoundTag());
        var edge=Vec3.atBottomCenterOf(corner);
        h.assertTrue(stacked.insideSpawn(edge) && !stacked.insideSpawn(edge.add(-.4,0,0))
                && !stacked.insideSpawn(edge.add(0,0,3.4)) && !stacked.insideSpawn(edge.add(0,4,0))
                && !stacked.insideSpawn(edge.add(0,-1,0)),"recorded spawn crosses bounds");
        h.assertTrue(stacked.opening(players,opening),"two stacked floors were reduced to one");
        h.assertTrue(opening.values().stream().map(s->s.pos().y).distinct().count()==2,"one floor unused");
        for(int dy:new int[]{0,3}) {
            enemy.setPos(corner.getX()+2,corner.getY()+dy,corner.getZ()+2);
            var other=stacked.respawn(List.of(enemy));
            h.assertTrue(other!=null && Math.abs(other.pos().y-enemy.getY())==3,"wrong floor for respawn");
        }
        h.succeed();
    }

    @GameTest(template="rollback",timeoutTicks=60)
    public static void avoidRecentFightsAndFindNewExits(GameTestHelper h) {
        var level=h.getLevel();
        var left=h.absolutePos(new BlockPos(1,2,1));
        var right=left.offset(5,0,5);
        var map=new CompoundTag();
        map.putIntArray("bounds",Arena.zone(left,right.above()));
        for(var p:BlockPos.betweenClosed(left.below(),right.above(2)))
            level.setBlockAndUpdate(p,(p.getY()<left.getY()?Blocks.MAGMA_BLOCK:Blocks.AIR).defaultBlockState());
        for(var p:List.of(left,left.east())) level.setBlockAndUpdate(p.below(),Blocks.STONE.defaultBlockState());
        var limited=new FfaSpawns(level,map,new CompoundTag());
        for(var p:List.of(right,right.west())) level.setBlockAndUpdate(p.below(),Blocks.STONE.defaultBlockState());
        var enemy=new Zombie(level);
        enemy.setPos(Vec3.atBottomCenterOf(left));
        var found=limited.respawn(List.of(enemy));
        h.assertTrue(found!=null && found.pos().z==right.getZ()+.5,"failed to rescan a newly opened exit");

        // Only two pairs are safe and the gap exceeds the hotspot radius.
        var spawns=new FfaSpawns(level,map,new CompoundTag());
        var first=spawns.respawn(List.of());
        var second=spawns.respawn(List.of());
        h.assertTrue(first!=null && second!=null && first.pos().z!=second.pos().z,"repeated a recent spawn");
        spawns.death(second.pos());
        var third=spawns.respawn(List.of());
        h.assertTrue(third!=null && third.pos().z==first.pos().z,"respawned at a recent death");
        enemy.setPos(third.pos());
        var last=spawns.respawn(List.of(enemy));
        h.assertTrue(last!=null && last.pos().z==second.pos().z,"history overrode minimum separation");
        h.succeed();
    }

    @GameTest(template="rollback",timeoutTicks=60)
    public static void safeDeathmatchSpawns(GameTestHelper h) {
        var level=h.getLevel();
        var left=h.absolutePos(new BlockPos(1,3,3));
        var right=left.east(5);
        var map=new CompoundTag();
        map.putIntArray("bounds",Arena.zone(left,right.above()));
        // Two walkable pairs with a hazardous gap. The entire corridor fits in the sample grid.
        for(int i=0;i<6;i++) {
            var p=left.east(i);
            var floor=i==2 || i==3?Blocks.MAGMA_BLOCK:Blocks.STONE;
            level.setBlockAndUpdate(p.below(),floor.defaultBlockState());
            for(int y=0;y<=3;y++) level.setBlockAndUpdate(p.above(y),Blocks.AIR.defaultBlockState());
        }
        var spawns=new FfaSpawns(level,map,new CompoundTag());
        var a=UUID.randomUUID();
        var b=UUID.randomUUID();
        var opening=new HashMap<UUID,SpawnPoints.Spawn>();
        h.assertTrue(spawns.opening(Set.of(a,b),opening) && opening.size()==2,"bounds-only opening");
        for(var spawn:opening.values()) {
            var feet=BlockPos.containing(spawn.pos());
            h.assertTrue(Arena.inside(map.getIntArray("bounds"),feet,false) && SpawnPoints.safe(level,spawn.pos())
                    && level.getBlockState(feet.below()).is(Blocks.STONE),"spawned on an unsafe floor");
        }
        h.assertTrue(opening.get(a).pos().distanceTo(opening.get(b).pos())>=3,"opening did not separate players");
        opening.clear();
        h.assertFalse(spawns.opening(Set.of(a,b,UUID.randomUUID()),opening),"third player crowded into a pair");
        h.assertTrue(opening.isEmpty(),"failed opening retained partial placements");

        var enemy=new Zombie(level);
        enemy.setPos(Vec3.atBottomCenterOf(left));
        var spawn=spawns.respawn(List.of(enemy));
        h.assertTrue(spawn!=null && enemy.distanceToSqr(spawn.pos())>=16,"respawn too close to enemy");
        // Recheck live blocks even after sampling. With no other exit, a single blocked cell
        // makes the opposite pair unusable and the occupied pair must not be used as fallback.
        level.setBlockAndUpdate(right.above(),Blocks.STONE.defaultBlockState());
        h.assertTrue(spawns.respawn(List.of(enemy))==null,"spawned under a low ceiling or on an isolated pillar");
        level.setBlockAndUpdate(right.above(),Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(right,Blocks.WATER.defaultBlockState());
        h.assertTrue(spawns.respawn(List.of(enemy))==null,"spawned in water or without an exit");
        level.setBlockAndUpdate(right,Blocks.AIR.defaultBlockState());
        h.assertTrue(spawns.respawn(List.of(enemy))!=null,"failed to recover after obstruction cleared");

        double preferred=FfaSpawns.score(16,0);
        h.assertTrue(preferred>FfaSpawns.score(5,0) && preferred>FfaSpawns.score(40,0)
                && preferred>FfaSpawns.score(16,1),"distance or cover preference reversed");
        h.succeed();
    }
}
