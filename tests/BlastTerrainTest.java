package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.WaveField;
import net.minecraft.world.phys.Vec3;

/** Exercises the live client field without loading a world or a GL context. */
public final class BlastTerrainTest {
    private static final class Room implements BlastTerrain.Blocks {
        boolean loaded=true, blind=true, door=false, hole=false;
        int queries;
        public boolean loaded(int x,int z) { return loaded; }
        public boolean solid(int x,int y,int z) {
            queries++;
            return y<4 && (Math.abs(x)==4 || Math.abs(z)==4) && !(door && x==4 && z==0);
        }
        public float roof(int x,int z) { return hole && x==0 && z==0 ? 160 : 3.5f; }
        public boolean visible(Vec3 target) { return !blind; }
    }

    public static void main(String[] args) {
        var ground = new WaveField.Surface(64);
        ground.advanceTo(40,(x,y,z)->{
            assert y==0;
            return x==4 && Math.abs(z)<=5;
        });
        assert ground.distance(-3,4)==5;
        assert ground.distance(8,0)>12 && ground.distance(8,0)<18 : "no delay around wall";
        assert !Float.isFinite(ground.distance(4,0));
        ground.reset();
        ground.advanceTo(20,(x,y,z)->x+z==1);
        assert !Float.isFinite(ground.distance(1,1)) : "cut diagonally through two touching blocks";
        ground.reset();
        ground.advanceTo(8,(x,y,z)->false);
        assert !Float.isFinite(ground.distance(25,0));
        ground.advanceTo(50,(x,y,z)->false);
        assert ground.distance(25,0)==25;

        var room = new Room();
        var terrain = new BlastTerrain(new Vec3(24_000_000.5,80.5,-24_000_000.5));
        terrain.update(room,0,0);
        int samples = room.queries;
        terrain.update(room,0,.5f);
        assert room.queries==samples : "repeated work within a tick";
        assert terrain.exposure==0 && !terrain.clear(6,0);
        assert terrain.roof(0,0)==3.5f;
        assert Math.abs(terrain.limit(0,0,1,0,10)-3.5f)<.02f;
        for (int sign : new int[]{-1,1}) {
            assert terrain.limit(0,3.5f*sign,0,sign,2)==0;
            assert terrain.limit(0,3.5f*sign,0,-sign,2)==2;
            assert terrain.limit(3.5f*sign,0,sign,0,2)==0;
            assert terrain.limit(3.5f*sign,0,-sign,0,2)==2;
        }
        assert !terrain.clear(5,5);
        var beam = new BlastRenderer.Beam(new Vec3(0,-1,-12),terrain,7,6);
        assert beam.left*1.42f < 3.5f && beam.right*1.42f < 3.5f;
        assert beam.visibility(0,-3)==0 && beam.visibility(0,3)==1;
        terrain.update(room,2,3);
        assert terrain.walls.stream().anyMatch(w->w.x()==3.5f && w.z()==0 && w.nx()==-1 && w.height()==4);
        terrain.update(room,5,7.5f);
        assert terrain.tiles.isEmpty() : "escaped a sealed room";
        room.door=true;
        room.hole=true;
        room.blind=false;
        terrain.update(room,6,9);
        assert terrain.exposure>.99f && terrain.roof(0,0)==160 && terrain.roof(1,0)==3.5f;
        assert terrain.clear(7,0) && !terrain.clear(7,3);
        assert terrain.beamReach(1,0,8)<.5f : "escaped through the side of the skylight";
        assert terrain.openings.size()==2 : "one wall and one ceiling opening";
        assert terrain.tiles.stream().anyMatch(c->c.x()>7);
        terrain.update(room,14,21);
        assert terrain.openings.isEmpty();
        room.loaded=false;
        terrain.update(room,15,22.5f);
        assert !terrain.loaded && terrain.tiles.isEmpty() && terrain.walls.isEmpty();

        var shifted = new BlastTerrain(new Vec3(2.75,18.5,-7.25));
        room.loaded=true;
        room.door=false;
        shifted.update(room,0,0);
        assert Math.abs(shifted.limit(0,0,1,0,8)-3.25f)<.02f;
        assert Math.abs(shifted.limit(0,0,0,-1,8)-3.75f)<.02f;
        var open = new WaveField.Surface(256);
        for (int i=1; i<=245; i+=3) open.advanceTo(i,(x,y,z)->false);
        assert Math.abs(open.distance(132,-176)-220)<.001f;
        System.out.println("C4 terrain: detours, corners, occlusion, breach, roof and unloaded chunks passed");
    }
}
