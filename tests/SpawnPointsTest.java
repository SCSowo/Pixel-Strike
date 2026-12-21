package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.demo.SpawnPoints.Spawn;
import net.minecraft.nbt.*;
import net.minecraft.world.phys.Vec3;

public final class SpawnPointsTest {
    public static void main(String[] args) {
        var maps=new Arena();
        maps.selected=4;
        var map=new CompoundTag();
        map.putIntArray("t",new int[]{-5,-1,-40,-38,-6,-1});
        map.putIntArray("ct",new int[]{1,5,-40,-38,1,6});
        var here=new Spawn(new Vec3(-.125,-39.5,-3.875),137.5f,-16.25f);
        assert SpawnPoints.inZone(map,"t",here);
        assert !SpawnPoints.inZone(map,"ct",here);
        assert !SpawnPoints.inZone(map,"t",new Spawn(here.pos(),Float.NaN,0));
        assert !SpawnPoints.inZone(map,"t",new Spawn(here.pos(),0,-91));
        assert !SpawnPoints.inZone(map,"t",new Spawn(here.pos().add(0,4,0),0,0));
        map.putIntArray("bounds",new int[]{-5,-3,-40,-38,-6,-1});
        assert !SpawnPoints.inZone(map,"t",here);
        map.putIntArray("bounds",new int[]{-10,10,0,0,-10,10});
        assert SpawnPoints.inZone(map,"ct",here);
        assert SpawnPoints.inZone(map,"t",new Spawn(here.pos().add(8,0,0),0,0));
        map.remove("bounds");
        var box=SpawnPoints.body(here.pos());
        assert box.intersects(SpawnPoints.body(here.pos().add(.5,0,.2)));
        assert !box.intersects(SpawnPoints.body(here.pos().add(.7,0,0)));
        assert !box.intersects(SpawnPoints.body(here.pos().add(0,2,0)));

        var data=new CompoundTag();
        assert !SpawnPoints.configured(data);
        var list=new ListTag();
        var tag=new CompoundTag();
        tag.putDouble("x",here.pos().x);
        tag.putDouble("y",here.pos().y);
        tag.putDouble("z",here.pos().z);
        tag.putFloat("yaw",here.yaw());
        tag.putFloat("pitch",here.pitch());
        list.add(tag);
        list.add(tag.copy());
        data.put("t",list);
        data.putInt("revision",42);
        map.put(SpawnPoints.KEY,data);
        maps.store(map);
        var copy=Arena.load(maps.save(new CompoundTag()));
        var saved=copy.current().getCompound(SpawnPoints.KEY);
        assert SpawnPoints.configured(saved);
        assert SpawnPoints.list(saved,"ct").isEmpty();
        assert SpawnPoints.list(saved,"t").get(0).equals(here);
        String key=SpawnPoints.selection(saved,"t",0);
        assert SpawnPoints.edit(null,copy.current(),"spawnRemove","a:0:42",here).equals("refresh");
        assert SpawnPoints.edit(null,copy.current(),"spawnRemove","t:-1:42",here).equals("refresh");
        assert SpawnPoints.edit(null,copy.current(),"spawnRemove","t:999999999999:42",here).equals("refresh");
        assert SpawnPoints.edit(null,copy.current(),"spawnRemove",key,here).equals("saved");
        assert SpawnPoints.edit(null,copy.current(),"spawnRemove",key,here).equals("refresh");
        assert SpawnPoints.list(saved,"t").size()==1;
        assert SpawnPoints.list(data,"t").size()==2;
        assert SpawnPoints.edit(null,copy.current(),"spawnRemove","t:0:43",here).equals("saved");
        assert !SpawnPoints.configured(saved);
        copy.selected=3;
        assert !copy.current().contains(SpawnPoints.KEY);
        System.out.println("Spawn point persistence, geometry and stale selection tests passed");
    }
}
