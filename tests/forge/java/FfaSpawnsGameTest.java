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
