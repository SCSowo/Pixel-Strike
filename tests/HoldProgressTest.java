package io.github.scsowo.pixelstrike.client;

public class HoldProgressTest {
    public static void main(String[] args) {
        var watch=new HoldProgress(4);
        double start=123456789.25;
        watch.accept(64,24,start,false);
        assert watch.remaining(start+2.5,false)==1875;
        int before=watch.remaining(start+3,false);
        watch.accept(64,28,start+3,false);
        assert watch.remaining(start+3,false)==before;
        assert watch.remaining(start+4,false)<before;
        assert watch.remaining(start+7,false)==1600;
        assert watch.remaining(start+30,false)==1600;
        watch.accept(64,32,start+30,false);
        int paused=watch.remaining(start+32,false);
        assert watch.remaining(start+32,true)==paused;
        assert watch.remaining(start+200,true)==paused;
        watch.accept(64,34,start+200,true);
        assert watch.remaining(start+300,false)==paused;
        assert watch.remaining(start+301,false)==paused-50;

        // Release, re-press and switch targets without carrying the last attempt forward.
        watch.accept(64,0,start+302,false);
        assert watch.remaining(start+302,false)==3200;
        watch.accept(0,0,start+303,false);
        assert watch.remaining(start+303,false)==0;
        watch.accept(100,99,start+304,false);
        assert watch.remaining(start+308,false)==1;
        watch.reset();
        watch.accept(100,40,start+309,true);
        assert watch.remaining(start+310,true)==3000;

        var defuse=new HoldProgress(10);
        defuse.accept(200,0,0,false);
        assert defuse.remaining(10,false)==9500;
        defuse.accept(200,9,10,false);
        assert defuse.remaining(10,false)==9500;
        assert defuse.remaining(11,false)<9500;
        assert defuse.remaining(20,false)==9050;
        assert defuse.remaining(25,false)==9050;
        System.out.println("Hold progress tests passed");
    }
}
