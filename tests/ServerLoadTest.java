package io.github.scsowo.pixelstrike.demo;

import net.minecraft.nbt.CompoundTag;

public class ServerLoadTest {
    public static void main(String[] args) {
        var queue=new RestoreQueue<Integer>();
        for(int i=0;i<10000;i++) queue.add(i,i%10==0);
        int[] counts={0,0};
        java.util.function.Consumer<Integer> place=i->{
            assert i==counts[0];
            counts[0]++;
        };
        java.util.function.Consumer<Integer> load=i->{
            assert counts[0]==10000 && i==counts[1]*10;
            counts[1]++;
        };
        assert !queue.drain(256,Long.MIN_VALUE,place,load);
        assert counts[0]==1;
        for(int i=0;i<40;i++) {
            assert !queue.drain(256,Long.MAX_VALUE,place,load);
            assert counts[0]+counts[1]==1+(i+1)*256;
        }
        assert queue.drain(Integer.MAX_VALUE,Long.MAX_VALUE,place,load);
        assert counts[1]==1000;

        var arena=new CompoundTag();
        arena.putIntArray("bounds",new int[]{1,2,3,4,5,6});
        arena.putIntArray("spawnPoints",new int[4096]);
        var frame=TeamRadar.geometry(arena);
        assert !frame.contains("spawnPoints");
        arena.getIntArray("bounds")[0]=9;
        assert frame.getIntArray("bounds")[0]==1;
    }
}
