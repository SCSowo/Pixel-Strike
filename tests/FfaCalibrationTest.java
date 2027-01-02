package io.github.scsowo.pixelstrike.demo;

import java.util.ArrayList;
import java.util.List;
import io.github.scsowo.pixelstrike.demo.FfaCalibration.Band;

public final class FfaCalibrationTest {
    public static void main(String[] args) {
        var curve=new ArrayList<>(List.of(new Band(20,28),new Band(40,27),new Band(80,10)));
        var rifle=new FfaCalibration("rifle",600,1,1.5f,curve);
        curve.clear();
        assert rifle.type().equals("rifle") && rifle.rpm()==600 && rifle.pellets()==1;
        assert rifle.body(10)==28 && rifle.head(10)==42;
        assert rifle.raw(19.999)==28 && rifle.raw(20)==27 && rifle.body(25)==27;
        assert rifle.raw(40)==10 && rifle.body(45)>10;
        assert rifle.rawHead(10)==42 && rifle.rawHead(25)==40.5f && rifle.rawHead(45)==15 && rifle.rawHead(80)==0;
        assert rifle.raw(80)==0 && rifle.body(80)==0 && rifle.head(80)==0;
        assert rifle.body(-1)==0 && rifle.body(Double.NaN)==0 && rifle.head(Double.POSITIVE_INFINITY)==0;
        check(rifle,4,4,5);
        check(gun("smg",900,15),5,6,9);
        check(gun("heavy",450,135),3,3,4);
        check(gun("sniper",60,250),2,2,2);
        var sniper=gun("sniper",60,250);
        assert sniper.rawHead(10)==2500 && sniper.head(10)==100;
        assert gun("sniper",60,Float.MAX_VALUE).rawHead(10)==Float.MAX_VALUE;
        var bands=List.of(new Band(200,250));
        var aboveCap=new FfaCalibration("sniper",60,1,3,bands);
        var belowFloor=new FfaCalibration("sniper",60,1,.5f,bands);
        assert aboveCap.head(10)==sniper.head(10) && !aboveCap.sameProfile(sniper);
        assert belowFloor.rawHead(10)==125 && belowFloor.head(10)==belowFloor.body(10);
        var shot=new FfaCalibration("shotgun",180,9,1.33f,List.of(new Band(100,180)));
        assert shot.pellets()==9 && shot.raw(10)==180 && shot.body(10)<100;
        check(shot,2,2,3);
        attachmentRates();

        // Extremely weak and strong packs must still agree on the number of complete hits to kill.
        for(int rpm=1;rpm<=1200;rpm++) {
            var weak=gun("rifle",rpm,.01f);
            var strong=gun("rifle",rpm,10000);
            for(double d:new double[]{0,10,18,25,35,45,100}) {
                float low=weak.body(d),high=strong.body(d);
                assert 0<low && low<=high && high<100;
                assert strong.head(d)<=Math.min(100,high*2);
                int n=(int)Math.ceil(100/low);
                assert high*(n-1)<100 && low*n>100;
                assert Math.ceil(100/(Math.round(high*10)/10d))==n;
                assert Math.ceil(100/(Math.round(low*10)/10d))==n;
            }
        }
        invalid("rpg",100,1,1);
        invalid("rifle",0,1,10);
        invalid("rifle",1201,1,10);
        invalid("rifle",600,0,10);
        invalid("rifle",600,1,Float.NaN);
        invalid("rifle",600,1,Float.POSITIVE_INFINITY);
    }

    private static void attachmentRates() {
        // Same 120 ms shot interval, even without a shared base rate.
        assert gun("rifle",499,50).body(10)==gun("rifle",500,50).body(10);
        var bands=List.of(new Band(200,50));
        var boost=new FfaCalibration("rifle",500,520,1,1.5f,bands);
        var normal=new FfaCalibration("rifle",520,1,1.5f,bands);
        assert boost.rpm()==520 && Math.ceil(100/boost.body(10))==3;
        assert Math.ceil(100/normal.body(10))==4 && !boost.sameProfile(normal);
        for(int rate=10;rate<=1200;rate+=10) {
            var base=new FfaCalibration("rifle",rate,1,1.5f,bands);
            for(int fitted:new int[]{rate-rate/10,rate,Math.min(1200,rate+rate/10)}) {
                var attachment=new FfaCalibration("rifle",rate,fitted,1,1.5f,bands);
                assert attachment.rpm()==fitted;
                for(int d:new int[]{0,10,18,25,35,45,100}) {
                    assert attachment.body(d)==base.body(d);
                    assert attachment.head(d)==base.head(d);
                }
            }
        }
        // Large modifiers must use the actual rate, even when the gun starts out very slow.
        for(int fitted:new int[]{100,480,720,1200})
            assert new FfaCalibration("rifle",600,fitted,1,1.5f,bands)
                    .sameProfile(new FfaCalibration("rifle",fitted,1,1.5f,bands));
    }

    private static FfaCalibration gun(String type,int rpm,float damage) {
        return new FfaCalibration(type,rpm,1,10,List.of(new Band(200,damage)));
    }

    private static void check(FfaCalibration gun,int near,int mid,int far) {
        assert Math.ceil(100/gun.body(10))==near;
        assert Math.ceil(100/gun.body(25))==mid;
        assert Math.ceil(100/gun.body(45))==far;
    }

    private static void invalid(String type,int rpm,int pellets,float damage) {
        try {
            new FfaCalibration(type,rpm,pellets,1,List.of(new Band(100,damage)));
            throw new AssertionError("Invalid gun accepted");
        } catch(IllegalArgumentException expected) {}
    }
}
