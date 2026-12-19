package io.github.scsowo.pixelstrike.demo;
import java.util.UUID;

public class PauseShopTest {
    public static void main(String[] args) {
        var a=UUID.randomUUID();
        var b=UUID.randomUUID();
        var pause=new MatchPause();
        assert !pause.active();
        pause.disconnect(a);
        for(int i=0;i<100;i++) assert !pause.expired();
        pause.disconnect(b);
        assert pause.left()==2300;
        pause.reconnect(a);
        assert pause.waiting() && pause.first().equals(b);
        pause.reconnect(b);
        assert !pause.waiting() && pause.left()==60;
        for(int i=0;i<59;i++) assert !pause.expired() && pause.active();
        pause.disconnect(a);
        assert pause.left()==2300;
        pause.reconnect(a);
        for(int i=0;i<60;i++) assert !pause.expired();
        assert !pause.active();
        pause.disconnect(b);
        for(int i=0;i<2299;i++) assert !pause.expired();
        assert pause.expired();
        var clock=new RoundClock();
        assert Wallet.window(clock)==0;
        clock.begin();
        assert Wallet.window(clock)==500;
        for(int i=0;i<499;i++) clock.tick(false,1,1);
        assert Wallet.window(clock)==1;
        clock.tick(false,1,1);
        assert Wallet.window(clock)==0;
        clock.begin();
        for(int i=0;i<100;i++) clock.tick(false,1,1);
        clock.plant();
        assert Wallet.window(clock)==0;
        var w=new Wallet();
        assert w.cash==800;
        var time=RoundClock.Outcome.TIME;
        for (int amount:new int[]{1900,2400,2900,3400,3400}) {
            int old=w.cash;
            w.finish(false,time,true,false,0);
            assert w.cash==old+amount;
        }
        w.finish(true,time,false,true,0);
        assert w.cash==16000;
        w.cash=0;
        w.finish(false,time,true,false,0);
        assert w.cash==2900;
        w.finish(false,time,true,true,0);
        assert w.cash==2900;
        w=new Wallet();
        w.finish(true,time,false,true,3);
        assert w.cash==4200;
        w.finish(false,RoundClock.Outcome.DEFUSED,true,false,0);
        assert w.cash==6200;
        w.finish(true,RoundClock.Outcome.EXPLODED,true,true,0);
        assert w.cash==9700;
        w.credit(-10000);
        assert w.cash==0;
        assert Wallet.reward("knife")==1500 && Wallet.reward("tacz:ai_awp")==100;
        assert Wallet.reward("tacz:ump45")==600 && Wallet.reward("tacz:ak47")==300;
        System.out.println("PauseShopTest passed");
    }
}
