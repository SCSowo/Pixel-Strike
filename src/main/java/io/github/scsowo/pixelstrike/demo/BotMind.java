package io.github.scsowo.pixelstrike.demo;

/** Hidden round-to-round form and mood. Never shown in any UI, name or message. */
final class BotMind {
    float form, tilt, focus;

    void kill() {
        form=clamp(form+.06f,-1,1);
        tilt=clamp(tilt-.04f,0,1);
    }

    void death() {
        form=clamp(form-.05f,-1,1);
        tilt=clamp(tilt+.06f,0,1);
    }

    /** margin is the bot's team score minus the opposing score. */
    void round(boolean won,int margin,boolean died) {
        form=clamp(form+(won?.06f:-.05f)-(died?.02f:0),-1,1);
        tilt=clamp(tilt+(won?-.05f:.07f)+(died?.03f:0),0,1);
        if(margin<=-2) {
            focus=clamp(focus+.10f,0,1);
            tilt=clamp(tilt+.02f,0,1);
        } else if(margin>=2) {
            focus=clamp(focus-.04f,0,1);
            form=clamp(form+.04f,-1,1);
        }
        form*=.99f;
        tilt*=.95f;
        focus*=.95f;
    }

    void halftime() {
        form*=.5f;
        tilt*=.4f;
        focus*=.5f;
    }

    float spread(int skill) {
        double base=skill==3?.35:4.0-1.2*skill;
        return (float)Math.max(0,base*(1+.5f*tilt-.3f*form));
    }

    float aggression() {
        return clamp(.4f*form+.3f*tilt-.2f*focus,-1,1);
    }

    static float clamp(float value,float low,float high) {
        return Math.max(low,Math.min(high,value));
    }
}
