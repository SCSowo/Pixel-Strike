package io.github.scsowo.pixelstrike.demo;

import io.netty.buffer.Unpooled;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

public class HudTrafficTest {
    private static int size(CompoundTag data) {
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeNbt(data);
            return buf.readableBytes();
        } finally {buf.release();}
    }

    public static void main(String[] args) {
        for(boolean tv:new boolean[]{false,true}) simulate(tv);
        var first=new HudSnapshot();
        var store=new CompoundTag();
        var board=new CompoundTag();
        board.putInt("timerTotal",300);
        board.putInt("timerTicks",100);
        store.put("board",board);
        store.putInt("ticks",500);
        store.putInt("buyTotal",700);
        assert first.due(store,board,100,true,false);
        var copy=store.copy();
        var info=copy.getCompound("board");
        var tick=new HudClock(90,300,0,0,490);
        assert tick.apply(info,copy) && copy.getInt("ticks")==490;
        assert !first.due(copy,info,110,true,false);
        assert first.due(copy,info,99,true,false); // Clock rollback
        copy=copy.copy();
        info=copy.getCompound("board");
        copy.putInt("ticks",0);
        assert first.due(copy,info,101,true,false);
        assert tick.apply(info,copy) && copy.getInt("ticks")==0;
        assert !new HudClock(88,300,23,40,0).apply(info,copy);
        assert !new HudClock(800,800,0,0,0).apply(info,null);
        assert info.getInt("timerTicks")==90;
        var pause=copy.copy();
        pause.putBoolean("paused",true);
        info=pause.getCompound("board");
        info.putInt("pauseTicks",30);
        info.putInt("pauseTotal",40);
        assert first.due(pause,info,102,true,false);
        var next=pause.copy();
        info=next.getCompound("board");
        assert new HudClock(90,300,25,40,0).apply(info,next);
        assert !first.due(next,info,107,true,false);
        var bought=next.copy();
        bought.putInt("cash",450);
        assert first.due(bought,bought.getCompound("board"),108,true,false);
        var voted=bought.copy();
        voted.put("surrender",new CompoundTag());
        assert first.due(voted,voted.getCompound("board"),109,true,false);
        var changed=voted.copy();
        changed.getCompound("board").putBoolean("swapped",true);
        assert first.due(changed,changed.getCompound("board"),110,true,false);
        assert first.due(voted,voted.getCompound("board"),111,true,false);
        assert HudClock.read(new CompoundTag())==null;
    }

    // A steady ten-seat match. Charge the compact path for every extra byte on radar.
    private static void simulate(boolean tv) {
        var cache=new HudSnapshot();
        var legacy=new HudSnapshot();
        int full=0,bytes=0,old=0,count=0,corrections=0;
        var base=new CompoundTag();
        var cash=new CompoundTag();
        if(tv) base.putString("overlay","tv");
        else {
            base.putInt("ticks",0);
            base.putString("team","CT");
            base.putInt("armor",100);
            base.putInt("cash",800);
        }
        for(int i=0;i<10;i++) {
            String id=new UUID(1,i).toString();
            if(tv || i<5) cash.putInt(id,800);
            if(!tv) continue;
            var row=new CompoundTag();
            row.putInt("position",i%5);
            row.putInt("hp",100);
            row.putString("gun","test:rifle");
            row.putInt("magazine",30);
            base.put(id,row);
        }
        for(int t=0;t<200;t++) {
            if(t%(tv?10:8)==0) {
                var radar=new CompoundTag();
                var clock=new HudClock(800-t,800,0,0,0);
                int before=size(radar);
                clock.write(radar);
                assert clock.equals(HudClock.read(radar));
                bytes+=size(radar)-before;
                corrections++;
            }
            if(t%(tv?5:10)!=0) continue;
            var info=new CompoundTag();
            info.putInt("timerTotal",800);
            info.putInt("timerTicks",800-t);
            if(tv) info.putFloat("fuseFraction",(800-t)/800f);
            info.put("cash",cash);
            var packet=base.copy();
            packet.put("board",info);
            var state=tv?base:packet;
            assert legacy.due(state,info,t,false,tv);
            count++;
            old+=size(packet);
            if(cache.due(state,info,t,true,tv)) {
                full++;
                bytes+=size(packet);
            }
        }
        assert full==5 && count==(tv?40:20) && bytes*2<old;
        System.out.printf("HUD 200 ticks tv=%s packets=%d/%d corrections=%d payload=%d B baseline=%d B%n",
                tv,full,count,corrections,bytes,old);
        if(tv) {
            var hit=base.copy();
            hit.getCompound(new UUID(1,0).toString()).putInt("hp",95);
            var info=new CompoundTag();
            info.putInt("timerTotal",800);
            info.putInt("timerTicks",605);
            info.putFloat("fuseFraction",605f/800);
            info.put("cash",cash);
            assert cache.due(hit,info,195,true,true);
        }
    }
}
