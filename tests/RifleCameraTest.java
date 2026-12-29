package io.github.scsowo.pixelstrike.client;

import static io.github.scsowo.pixelstrike.demo.CompetitiveGuns.*;
import static io.github.scsowo.pixelstrike.client.RifleCamera.kick;

public final class RifleCameraTest {
    public static void main(String[] args) {
        assert kick("tacz:ak47",.8f)==0;
        for(String id:new String[]{AK,M4A4,M4}) {
            assert kick(id,-.1f)==0 && kick(id,0)==0;
            float peak=kick(id,.8f);
            assert peak>1f && peak<1.5f;
            // Even at 30 FPS there is a visible impact. No residual impact
            // at the next fire interval or when the sustained recoil recovers.
            assert kick(id,20f/30)>.8f*peak;
            float last=0;
            for(int ms=1;ms<=100;ms++) {
                float v=kick(id,ms/50f);
                assert v>=0 && v<=peak;
                assert (ms<=40?v>=last:v<=last);
                last=v;
            }
            assert kick(id,1.8f)==0 && kick(id,8)==0;
        }
    }
}
