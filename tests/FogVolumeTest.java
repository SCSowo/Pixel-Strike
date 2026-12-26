package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.SmokeCloud;
import net.minecraft.nbt.*;
import java.util.BitSet;
import java.util.List;
import net.minecraft.world.phys.Vec3;

public class FogVolumeTest {
    public static void main(String[] args) {
        // Centered snapshot with a narrow cut along the Z axis.
        var cells=new BitSet();
        cells.set(0,SmokeCloud.SIZE*SmokeCloud.SIZE*SmokeCloud.SIZE);
        var data=new CompoundTag();
        data.putLongArray("cells",cells.toLongArray());
        data.putInt("age",40);
        var cuts=new ListTag();
        cuts.add(new IntArrayTag(new int[]{0,0,-320,0,0,640,43,0}));
        data.put("cuts",cuts);
        var volume=new FogVolume();
        int n=FogVolume.N,center=n*n*n/2;
        volume.update(SmokeCloud.load(data));
        volume.prepare();
        var eye=new Vec3(.5,.5,.5);
        assert FogVolume.opacity(List.of(volume),eye)==0 : "fresh bullet tunnel";
        assert FogVolume.opacity(List.of(volume),eye.add(1,0,0))==255;
        assert FogVolume.opacity(List.of(volume),eye.add(12,0,0))==0;
        assert !volume.prepare(false) : "reuse settled projection";
        assert volume.color(center)==0;
        assert volume.color(center+3)>>>24>0;
        int below=center+3-15*n;
        assert volume.color(below)>>>24>0 : "lower layers must render below the lip";
        assert (volume.color(center+3)>>>8&15)==0 : "voxel shade must be quantized";
        assert volume.color(0)==0;
        for(int i=0;i<3;i++) volume.tick();
        volume.prepare();
        assert volume.color(center)>>>24>0;
        assert FogVolume.opacity(List.of(volume),eye)==255 : "camera cannot see out of the core";
        assert volume.prepare(true) && volume.size()==SmokeCloud.SIZE;
        assert volume.color(SmokeCloud.SIZE*SmokeCloud.SIZE*SmokeCloud.SIZE/2)>>>24>0;
        assert volume.prepare(false) && volume.size()==n;
        assert volume.color(center)>>>24>0;
        cuts.clear();
        cuts.add(new IntArrayTag(new int[]{0,0,0,0,0,0,91,1}));
        volume.update(SmokeCloud.load(data));
        assert FogVolume.opacity(List.of(volume),eye)==0 : "HE cavity";
        cuts.clear();
        // Measure the accumulated opacity across a full diameter, not one slice.
        double last=1;
        for(int left=SmokeCloud.FADE_TICKS;left>=0;left-=10) {
            data.putInt("age",SmokeCloud.LIFE-left);
            volume.update(SmokeCloud.load(data,volume.cloud));
            volume.prepare();
            double through=1;
            for(int x=-n/2;x<=n/2;x++)
                through*=1-(volume.color(center+x)>>>24)/255.0;
            double cover=1-through;
            assert cover<=last+.001;
            if(left==30) assert cover>.5 && cover<.95 : cover;
            if(left==10) assert cover>.01 && cover<.25 : cover;
            last=cover;
        }
        assert last==0;
        data.putInt("age",SmokeCloud.LIFE-36);
        volume.update(SmokeCloud.load(data));
        int previous=255;
        for(int i=0;i<36;i++) {
            volume.tick();
            int alpha=FogVolume.opacity(List.of(volume),eye);
            assert alpha<=previous;
            if(i==16) {
                assert alpha>0 && alpha<255;
                assert FogVolume.opacity(List.of(volume,volume),eye)>alpha;
            }
            previous=alpha;
        }
        assert previous==0;
        data.putInt("age",90);
        // A real server snapshot contains only reachable cells. Flooding an
        // oversized solid cube would trim unreachable corners on every load.
        cells.clear();
        for(int y=6;y<=8;y++) for(int z=4;z<=8;z++)
            cells.set((y*13+z)*13+4,(y*13+z)*13+9);
        data.putLongArray("cells",cells.toLongArray());
        volume.update(SmokeCloud.load(data));
        assert FogVolume.opacity(List.of(volume),eye.add(0,-1,0))==0 : "sealed floor";
        assert volume.prepare(false);
        data.putInt("age",91);
        volume.update(SmokeCloud.load(data,volume.cloud),1);
        assert !volume.prepare(false) : "unchanged mask can keep the previous frame";
        volume.tick(2);
        assert volume.prepare(false);
        cuts.add(new IntArrayTag(new int[]{0,0,-320,0,0,640,100,0}));
        volume.update(SmokeCloud.load(data,volume.cloud),3);
        assert volume.prepare(false) && volume.color(center)==0 : "cut must bypass staggering";
        data.putInt("age",SmokeCloud.LIFE);
        volume.update(SmokeCloud.load(data));
        volume.prepare();
        assert volume.color(center)==0 && volume.color(center+3)==0 && volume.color(below)==0;
        System.out.println("Fog sampling tests passed");
    }
}
