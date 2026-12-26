package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.demo.SpawnPoints.Spawn;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

import java.util.*;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class SpawnPointsGameTest {
    @GameTest(template="rollback",timeoutTicks=60)
    public static void sideSpawns(GameTestHelper h) {
        var world=h.getLevel();
        var t=h.absolutePos(new BlockPos(2,3,2));
        var ct=t.south(3);
        var map=new CompoundTag();
        map.putIntArray("t",Arena.zone(t,t.east(3)));
        map.putIntArray("ct",Arena.zone(ct,ct.east(3)));
        for(var base:List.of(t,ct)) for(int i=0;i<4;i++) {
            var p=base.east(i);
            world.setBlockAndUpdate(p.below(),Blocks.STONE.defaultBlockState());
            world.setBlockAndUpdate(p,Blocks.AIR.defaultBlockState());
            world.setBlockAndUpdate(p.above(),Blocks.AIR.defaultBlockState());
        }
        var a=new Spawn(Vec3.atBottomCenterOf(t).add(.45,0,0),37.25f,-8.5f);
        var b=new Spawn(Vec3.atBottomCenterOf(ct).add(.25,0,0),-112,19);
        map.putIntArray("a",Arena.zone(t.south(),t.south().east()));
        map.putIntArray("b",Arena.zone(ct.north(),ct.north().east()));
        UUID p=UUID.randomUUID(),q=UUID.randomUUID(),r=UUID.randomUUID();
        var roster=Map.of(p,true,q,true,r,false);
        var slots=new Arena();
        slots.editSlot(1);
        slots.store(map);
        var saved=Arena.load(slots.save(new CompoundTag())).current();
        h.assertTrue(Arena.ready(saved) && !saved.contains(SpawnPoints.KEY),"map without fixed points not playable");
        h.assertTrue(SpawnPoints.EMPTY.draw(world,saved,roster,false).size()==3,"automatic spawns without a list");
        h.assertTrue(SpawnPoints.edit(world,saved,"spawnAdd","t:0:0",a).equals("saved"),"optional T point");
        h.assertTrue(SpawnPoints.edit(world,saved,"spawnRemove","t:0:1",a).equals("saved"),"remove last T point");
        h.assertTrue(Arena.ready(saved) && !SpawnPoints.configured(saved.getCompound(SpawnPoints.KEY)),
                "empty point list invalidated the map");
        h.assertTrue(SpawnPoints.edit(world,map,"spawnAdd","t:0:0",a).equals("saved"),"T add");
        h.assertTrue(SpawnPoints.edit(world,map,"spawnAdd","ct:0:1",a).equals("spawn_zone"),"wrong side");
        var overlap=new Spawn(a.pos().add(.1,0,0),0,0);
        h.assertTrue(SpawnPoints.edit(world,map,"spawnAdd","t:1:1",overlap).equals("spawn_overlap"),"adjacent overlapping boxes");
        h.assertTrue(SpawnPoints.edit(world,map,"spawnAdd","ct:0:1",b).equals("saved"),"CT add");
        var data=map.getCompound(SpawnPoints.KEY);
        for(boolean swap:List.of(false,true)) {
            var draw=SpawnPoints.available(world,map,data).draw(world,map,roster,swap);
            h.assertTrue(draw.size()==3 && draw.containsValue(a) && draw.containsValue(b),"lost fixed point");
            h.assertTrue(draw.get(r).equals(swap?a:b),"wrong side after swap");
            for(var id:roster.keySet()) {
                var side=(roster.get(id)^swap)?"t":"ct";
                h.assertTrue(SpawnPoints.inZone(map,side,draw.get(id)),"wrong fallback zone");
                for(var other:roster.keySet()) if(!id.equals(other))
                    h.assertFalse(SpawnPoints.body(draw.get(id).pos()).intersects(SpawnPoints.body(draw.get(other).pos())),"overlap");
            }
        }
        world.setBlockAndUpdate(t.above(),Blocks.STONE.defaultBlockState());
        h.assertFalse(SpawnPoints.safe(world,a.pos()),"ceiling");
        var fallback=SpawnPoints.available(world,map,data).draw(world,map,roster,false);
        h.assertTrue(fallback.size()==3 && !fallback.containsValue(a),"blocked point not skipped");
        world.setBlockAndUpdate(t.above(),Blocks.AIR.defaultBlockState());
        world.setBlockAndUpdate(t,Blocks.WATER.defaultBlockState());
        h.assertFalse(SpawnPoints.safe(world,a.pos()),"liquid");
        world.setBlockAndUpdate(t,Blocks.AIR.defaultBlockState());
        world.setBlockAndUpdate(t.below(),Blocks.OAK_SLAB.defaultBlockState());
        var slab=new Spawn(Vec3.atBottomCenterOf(t).add(0,-.5,0),0,0);
        h.assertTrue(SpawnPoints.safe(world,slab.pos()),"slab support");
        h.assertFalse(SpawnPoints.safe(world,slab.pos().add(0,.2,0)),"airborne");
        map.putIntArray("ct",Arena.zone(ct,ct));
        h.assertTrue(SpawnPoints.available(world,map,data).draw(world,map,roster,false).size()==3,"first half");
        h.assertTrue(SpawnPoints.available(world,map,data).draw(world,map,roster,true).isEmpty(),"insufficient CT capacity after swap");
        h.succeed();
    }

    @GameTest(template="rollback",timeoutTicks=60)
    public static void outsideHomeAndBuyRadius(GameTestHelper h) {
        var w=h.getLevel();
        var t=h.absolutePos(new BlockPos(1,3,1));
        var ct=t.east();
        var outside=t.east(4).south(4);
        var map=new CompoundTag();
        map.putIntArray("t",Arena.zone(t,t));
        map.putIntArray("ct",Arena.zone(ct,ct));
        map.putIntArray("bounds",Arena.zone(t.west().north(),outside));
        w.setBlockAndUpdate(outside.below(),Blocks.STONE.defaultBlockState());
        w.setBlockAndUpdate(outside,Blocks.AIR.defaultBlockState());
        w.setBlockAndUpdate(outside.above(),Blocks.AIR.defaultBlockState());
        var point=new Spawn(Vec3.atBottomCenterOf(outside),74,-9);
        var beyond=new Spawn(point.pos().add(1,0,0),0,0);
        h.assertTrue(SpawnPoints.edit(w,map,"spawnAdd","t:0:0",beyond).equals("spawn_invalid"),"border edit");
        h.assertTrue(SpawnPoints.edit(w,map,"spawnAdd","t:0:0",point).equals("saved"),"outside old zone");
        var data=map.getCompound(SpawnPoints.KEY);
        var active=SpawnPoints.available(w,map,data);
        var player=UUID.randomUUID();
        h.assertTrue(point.equals(active.draw(w,map,Map.of(player,true),false).get(player)),"off-site spawn");
        h.assertTrue(active.canBuy(map,"t",Vec3.atBottomCenterOf(t)),"original home");
        h.assertTrue(active.canBuy(map,"t",point.pos().add(-5,0,0)),"five blocks");
        h.assertFalse(active.canBuy(map,"t",point.pos().add(-5.01,0,0)),"outside radius");
        h.assertFalse(active.canBuy(map,"ct",point.pos()),"opposing shop");
        h.assertFalse(active.canBuy(map,"t",beyond.pos()),"outside border");
        w.setBlockAndUpdate(outside.above(),Blocks.STONE.defaultBlockState());
        h.assertFalse(SpawnPoints.available(w,map,data).canBuy(map,"t",point.pos()),"blocked spot still enabled purchases");
        h.succeed();
    }
}
