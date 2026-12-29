package io.github.scsowo.pixelstrike.demo;

/** One burst per shooter. The client predicts only camera motion, never projectile direction. */
public final class RifleAccuracy {
    /** Absolute angles in degrees relative to the player's current aim, not cumulative deltas. */
    public record Offset(float right,float up) {
        public static final Offset ZERO=new Offset(0,0);
    }

    private CompetitiveGuns.Rifle last;
    private long lastShot;
    private float burst,index;

    boolean continues(CompetitiveGuns.Rifle rifle,long tick) {
        return last!=null && last==rifle
                && tick>=lastShot && tick-lastShot<recoveryTicks();
    }

    private void advance(CompetitiveGuns.Rifle rifle,long tick) {
        var b=rifle.rules();
        long gap=tick-lastShot;
        if(!continues(rifle,tick)) {
            burst=0;
            index=0;
        }
        else {
            // A fractional interval can round up, with one extra tick of network jitter.
            float grace=(float)Math.ceil(rifle.ticksPerShot())+1;
            float retained=Math.min(1f,(b.recoveryTicks()-gap)/Math.max(1f,b.recoveryTicks()-grace));
            index=Math.min(index+1,b.spray().size()-1)*retained*retained;
            burst=Math.min(b.burstMax(),burst+b.burstStep())*retained;
        }
        last=rifle;
        lastShot=tick;
    }

    private Offset sample(float at) {
        var path=last.rules().spray();
        int lower=(int)at;
        if(lower>=path.size()-1) return path.get(path.size()-1);
        var a=path.get(lower);
        if(at==lower) return a;
        var b=path.get(lower+1);
        float t=at-lower;
        return new Offset(a.right+(b.right-a.right)*t,a.up+(b.up-a.up)*t);
    }

    Offset offset() {return sample(index);}

    // The visual kick follows the shot just fired, towards the next bullet's offset.
    public Offset predict(String gunId,long tick) {
        var rifle=CompetitiveGuns.get(gunId);
        if(rifle==null) return null;
        advance(rifle,tick);
        return sample(index+1);
    }

    public int recoveryTicks() {return last.rules().recoveryTicks();}

    float fire(CompetitiveGuns.Rifle rifle,float nativeSpread,long tick,double speed,double runLimit,
               boolean grounded,long sinceLanding) {
        advance(rifle,tick);
        var b=rifle.rules();
        // TaCZ's binary MOVE state can lag behind a counter-strafe. Keep its stance/ADS bonus,
        // but derive the movement penalty once, from actual accepted displacement.
        float rest=Math.min(nativeSpread,rifle.stand());
        double fraction=Math.min(1,speed/Math.max(.001,runLimit));
        float moving=(float)Math.max(0,(fraction-b.stopFraction())/(1-b.stopFraction()));
        float spread=rest+(rifle.moving()-rest)*moving;
        if(!grounded) spread=b.airborne();
        else if(sinceLanding<b.landingTicks()) {
            float landing=(1-(float)sinceLanding/b.landingTicks())*b.airborne()*.6f;
            spread=Math.max(spread,landing);
        }
        return spread+burst;
    }
}
