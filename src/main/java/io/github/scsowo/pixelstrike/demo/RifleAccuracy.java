package io.github.scsowo.pixelstrike.demo;

/** One server-side burst per shooter. The returned value is TaCZ's single inaccuracy input. */
final class RifleAccuracy {
    private CompetitiveGuns.Rifle last;
    private long lastShot;
    private float burst;

    float fire(CompetitiveGuns.Rifle rifle,float nativeSpread,long tick,double speed,double runLimit,
               boolean grounded,long sinceLanding) {
        var b=rifle.rules();
        long gap=tick-lastShot;
        if(last!=rifle || gap<0 || gap>=b.recoveryTicks()) burst=0;
        else {
            // Firing at the cyclic rate builds up the full penalty. Longer gaps let it decay.
            float retained=Math.min(1f,(b.recoveryTicks()-gap)/Math.max(1f,b.recoveryTicks()-rifle.ticksPerShot()));
            burst=Math.min(b.burstMax(),burst+b.burstStep())*retained;
        }
        last=rifle;
        lastShot=tick;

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
