package io.github.scsowo.pixelstrike.client;

import static io.github.scsowo.pixelstrike.demo.CompetitiveGuns.*;
import static io.github.scsowo.pixelstrike.client.RifleCamera.follow;
import static io.github.scsowo.pixelstrike.client.RifleCamera.kick;

public final class RifleCameraTest {
    private static void burst(String id,int recovery) {
        var camera=new RifleCamera(id);
        assert camera.frame(0)==null;
        float peak=kick(id,0);
        int shots=M4.equals(id)?20:30;
        double now=0;
        for(int i=0;i<shots;i++) {
            int tick=100+Math.round(i*(M4A4.equals(id)?1.8f:2f));
            // The first render can cross a tick boundary after the shot event.
            now=tick+1.25;
            var previous=camera.frame(now);
            camera.shot(tick);
            var first=camera.frame(now);
            assert first.equals(camera.frame(now)) && first.roll()==peak*.2f;
            if(previous!=null) assert Math.abs(first.yaw()-previous.yaw())<.00001f;
            assert first.rise()>camera.frame(now+.25).rise();
        }
        var last=camera.frame(now+.25);
        for(int ms=13;ms<50*recovery;ms++) {
            var next=camera.frame(now+ms/50.0);
            assert next.rise()>=0 && next.rise()<=last.rise();
            assert next.roll()>=0 && next.roll()<=last.roll();
            last=next;
        }
        assert last.rise()<.001f && camera.frame(now+recovery)==null;
    }

    public static void main(String[] args) {
        assert kick("tacz:ak47",0)==0 && kick("tacz:ak47",.8f)==0;
        assert kick(M4,0)<kick(M4A4,0)*.8f && kick(M4,0)<kick(AK,0)*.8f;
        for(String id:new String[]{AK,M4A4,M4}) {
            float peak=kick(id,0);
            assert kick(id,-.1f)==0 && peak>=1f && peak<1.5f;
            // Full impulse on the first frame, then a visible tail after the next
            // shot interval, even at 30 FPS. End at rest with no negative overshoot.
            assert kick(id,20f/30)>.85f*peak;
            assert kick(id,2)>.6f*peak;
            assert kick(id,4)>.25f*peak;
            assert kick(id,6)>0 && kick(id,6)<.05f*peak;
            float last=peak;
            for(int ms=1;ms<=350;ms++) {
                float v=kick(id,ms/50f);
                assert v>=0 && v<last;
                last=v;
            }
            assert last==0 && kick(id,8)==0;
            int recovery=AK.equals(id)?8:7;
            burst(id,recovery);
            assert follow(0,recovery)==1 && follow(2,recovery)==1;
            last=1;
            for(int ms=101;ms<=50*recovery;ms++) {
                float v=follow(ms/50f,recovery);
                assert v>=0 && v<=last;
                last=v;
            }
            assert last==0 && follow(recovery+1,recovery)==0;
        }
    }
}
