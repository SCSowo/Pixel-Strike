package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.SmokeCloud;
import net.minecraft.nbt.*;
import java.util.BitSet;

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
        assert volume.color(center)==0;
        assert volume.color(center+3)>>>24>0;
        int below=center+3-15*n;
        assert volume.color(below)>>>24>0 : "lower layers must render below the lip";
        assert (volume.color(center+3)>>>8&15)==0 : "voxel shade must be quantized";
        assert volume.color(0)==0;
        for(int i=0;i<3;i++) volume.tick();
        volume.prepare();
        assert volume.color(center)>>>24>0;
        data.putInt("age",SmokeCloud.LIFE);
        volume.update(SmokeCloud.load(data));
        volume.prepare();
        assert volume.color(center)==0 && volume.color(center+3)==0 && volume.color(below)==0;
        System.out.println("Fog sampling tests passed");
    }
}
