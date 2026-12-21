package io.github.scsowo.pixelstrike.client;

import net.minecraft.nbt.*;
import net.minecraft.world.phys.Vec3;

public final class SpawnMarkersTest {
    private static CompoundTag point(double x,float yaw,float pitch) {
        var p=new CompoundTag();
        p.putDouble("x",x);
        p.putDouble("y",-39.5);
        p.putDouble("z",4.875);
        p.putFloat("yaw",yaw);
        p.putFloat("pitch",pitch);
        return p;
    }

    public static void main(String[] args) {
        var data=new CompoundTag();
        assert SpawnMarkers.read(data).isEmpty();
        var t=new ListTag();
        t.add(point(-332.125,0,0));
        t.add(point(-333,90,30));
        var ct=new ListTag();
        for(int i=0;i<16;i++) ct.add(point(i,-90,-90));
        data.put("t",t);
        data.put("ct",ct);
        var markers=SpawnMarkers.read(data);
        assert markers.size()==18;
        var a=markers.get(0);
        assert a.label().equals("T 01") && a.color()==UiStyle.T;
        assert a.feet().equals(new Vec3(-332.125,-39.5,4.875));
        assert a.look().distanceTo(new Vec3(0,0,1))<.0005;
        var b=markers.get(1);
        assert b.facing().distanceTo(new Vec3(-1,0,0))<.0005;
        assert Math.abs(b.look().y+.5)<.0005 && b.look().x<-.86;
        var c=markers.get(17);
        assert c.label().equals("CT 16") && c.color()==UiStyle.CT;
        assert c.look().y>.999 && c.facing().x>.999;
        var eye=new Vec3(0,1.62,0);
        var pos=new Vec3(0,0,6).subtract(eye);
        var view=new Vec3(0,0,1);
        var up=new Vec3(0,1,0);
        var flat=SpawnMarkers.labelPosition(pos,view,view,up,.02f);
        assert Math.abs(flat.y-pos.y-1.43)<.001;
        var high=SpawnMarkers.labelPosition(pos,up,view,up,.02f);
        assert high.y>pos.y+1.76 && high.z==flat.z;
        var down=SpawnMarkers.labelPosition(new Vec3(0,-8,0),view,up.scale(-1),view,.025f);
        assert down.z>.86;
        var placed=new java.util.ArrayList<SpawnMarkers.Label>();
        var first=new SpawnMarkers.Label(0,.05,.04,.01).place(placed);
        var behind=new SpawnMarkers.Label(.02,.04,.06,.02).place(placed);
        var third=new SpawnMarkers.Label(0,.05,.05,.01).place(placed);
        assert first.y()==.05 && behind.y()>=.08 && third.y()>=.11;
        assert new SpawnMarkers.Label(.5,.05,.04,.01).place(placed).y()==.05;
        t.remove(0);
        var changed=SpawnMarkers.read(data);
        assert changed.size()==17 && changed.get(0).label().equals("T 01");
        assert changed.get(0).feet().equals(b.feet()) && changed.get(1).label().equals("CT 01");
        System.out.println("Spawn marker pose, team color and numbering tests passed");
    }
}
