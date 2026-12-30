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
        for(String name:new String[]{"helmet","bare"}) {
            var sound=sounds.getAsJsonObject("headshot."+name).getAsJsonArray("sounds").get(0).getAsJsonObject();
            assert sound.get("name").getAsString().equals("pixelstrike:headshot/"+name);
            assert sound.get("preload").getAsBoolean();
            byte[] audio=resource("sounds/headshot/"+name+".ogg");
            assert new String(audio,0,4,StandardCharsets.US_ASCII).equals("OggS");
            assert !Arrays.equals(previous,audio);
            previous=audio;
        }
    }
}
