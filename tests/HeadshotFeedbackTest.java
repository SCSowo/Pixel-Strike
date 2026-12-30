package io.github.scsowo.pixelstrike.client;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class HeadshotFeedbackTest {
    private static byte[] resource(String path) throws IOException {
        try(var in=HeadshotFeedbackTest.class.getResourceAsStream("/assets/pixelstrike/"+path)) {
            assert in!=null:path;
            return in.readAllBytes();
        }
    }

    public static void main(String[] args) throws IOException {
        var marker=new HeadshotFeedback.Marker();
        assert !marker.consume(null,null,100);
        assert marker.record(1,1000,100);
        assert !marker.consume(2,1000,101);
        assert !marker.consume(1,1001,102);
        assert marker.consume(1,1000,103);
        assert !marker.consume(1,1000,104);
        // The next pellet still replaces its own TaCZ callback, without another sound.
        assert !marker.record(1,1001,105);
        assert marker.consume(1,null,106);
        assert marker.record(2,1002,110);
        assert marker.consume(null,1002,112);
        assert marker.record(2,1003,150);
        assert !marker.consume(null,null,1151);
        marker.clear();
        assert marker.record(2,1004,1160);
        marker.clear();
        assert !marker.consume(2,1004,1161);
        assert marker.record(2,1005,1162);

        var sounds=JsonParser.parseString(new String(resource("sounds.json"),StandardCharsets.UTF_8)).getAsJsonObject();
        byte[] previous=null;
        for(String event:new String[]{"headshot.helmet","headshot.bare","c4.plant","c4.key","c4.armed",
                "c4.tick","c4.urgent","c4.final","c4.alarm","c4.blast","c4.distant","c4.tap","c4.disarmed"}) {
            var variants=sounds.getAsJsonObject(event).getAsJsonArray("sounds");
            assert variants.size()==(event.equals("headshot.bare")?2:1):event;
            for(int i=0;i<variants.size();i++) {
                var sound=variants.get(i).getAsJsonObject();
                String path=event.replace('.','/')+(i==0?"":"2");
                assert sound.get("name").getAsString().equals("pixelstrike:"+path);
                assert sound.get("preload").getAsBoolean();
                byte[] audio=resource("sounds/"+path+".ogg");
                assert new String(audio,0,4,StandardCharsets.US_ASCII).equals("OggS");
                assert !Arrays.equals(previous,audio);
                previous=audio;
            }
        }
    }
}
