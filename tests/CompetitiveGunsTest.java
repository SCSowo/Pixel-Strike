package io.github.scsowo.pixelstrike.demo;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.resources.ResourceLocation;
import static io.github.scsowo.pixelstrike.demo.CompetitiveGuns.*;

public final class CompetitiveGunsTest {
    static JsonObject json(String path) throws Exception {
        try(var reader=new InputStreamReader(CompetitiveGunsTest.class.getResourceAsStream(ROOT+"/"+path),StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    static void sound(String name,String actual) throws Exception {
        assert actual.equals("pixelstrike:rifles/"+name) : actual;
        try(var in=CompetitiveGunsTest.class.getResourceAsStream(ROOT+"/assets/pixelstrike/tacz_sounds/rifles/"+name+".ogg")) {
            assert in!=null : name;
            var header=in.readNBytes(40);
            assert new String(header,0,4,StandardCharsets.US_ASCII).equals("OggS");
            assert new String(header,29,6,StandardCharsets.US_ASCII).equals("vorbis");
            assert header[39]==1 : "positional sounds must be mono";
        }
    }

    static void sounds(String id,String name,JsonObject index) throws Exception {
        assert index.get("display").getAsString().equals(id+"_display");
        var sounds=json("assets/pixelstrike/display/guns/"+name+"_display.json").getAsJsonObject("sounds");
        sound(name+"_draw",sounds.get("draw").getAsString());
        sound(name+"_fire",sounds.get("shoot").getAsString());
        assert sounds.get("shoot").equals(sounds.get("shoot_3p"));
        if(M4.equals(id)) {
            assert sounds.get("shoot").equals(sounds.get("silence"));
            assert sounds.get("silence").equals(sounds.get("silence_3p"));
        }
        // Whole reload tracks would overlap the animation's individual mechanical sounds.
        assert !sounds.has("reload_empty") && !sounds.has("reload_tactical");
        String base=AK.equals(id)?"tacz:ak47/ak47_reload_":"tacz:m4a1/m4a1_reload_";
        for(String part:new String[]{"magout","magin","charge"}) {
            String action=part.equals("charge")&&AK.equals(id)?"chamber":part;
            var cue=ResourceLocation.tryParse(base+"empty_"+action);
            var mapped=animationSound(id,cue);
            sound(name+"_"+part,mapped.toString());
            assert animationSound("other:ak47",cue)==cue;
            assert animationSound(AK.equals(id)?M4:AK,cue)==cue;
            if(!part.equals("charge")) {
                var tactical=ResourceLocation.tryParse(base+(AK.equals(id)?"":"tactical_")+part);
                assert mapped.equals(animationSound(id,tactical));
            }
        }
        var inspect=ResourceLocation.tryParse("tacz:ak47/ak47_inspect_magin");
        assert animationSound(id,inspect)==inspect;
        var extra=ResourceLocation.tryParse(AK.equals(id)?"minecraft:ar_akilo_drop":"minecraft:weap_iw9_mike4_fire_plr_02");
        assert animationSound(id,extra)==null;
        assert animationSound("tacz:ak47",extra)==extra;
        assert animationSound(id,ResourceLocation.tryParse(base+(AK.equals(id)?"empty_up":"empty_raise")))==null;
    }

    static void rifle(String id,String team,int price,int mag,int reserve) throws Exception {
        String name=id.substring(id.indexOf(':')+1);
        var index=json("data/pixelstrike/index/guns/"+name+".json");
        assert index.get("type").getAsString().equals("rifle");
        assert index.get("data").getAsString().equals(id+"_data");
        assert index.get("name").getAsString().equals("pixelstrike.gun."+name);
        sounds(id,name,index);
        var data=json("data/pixelstrike/data/guns/"+name+"_data.json");
        assert data.get("ammo_amount").getAsInt()==mag;
        assert data.getAsJsonObject("bullet").get("bullet_amount").getAsInt()==1;
        assert data.getAsJsonObject("recoil").getAsJsonArray("pitch").size()>1;
        if(M4.equals(id)) {
            var muzzle=data.getAsJsonObject("builtin_attachments").get("muzzle");
            assert muzzle.getAsString().equals("tacz:muzzle_silencer_knight_qd");
            assert data.getAsJsonArray("allow_attachment_types").get(0).getAsString().equals("muzzle");
            try(var in=CompetitiveGunsTest.class.getResourceAsStream(ROOT+"/data/pixelstrike/tacz_tags/attachments/allow_attachments/m4a1_s.json")) {
                assert JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8)).getAsJsonArray().contains(muzzle);
            }
        }
        var rifle=get(id);
        var b=rifle.rules();
        assert b.team().equals(team) && b.price()==price && Wallet.reward(id)==300;
        assert KitRules.supply(id).equals(new KitRules.Supply(mag,reserve));
        assert rifle.ticksPerShot()==2 && b.recoveryTicks()>rifle.ticksPerShot();
        float rest=rifle.stand(),run=rifle.moving();
        var shots=new RifleAccuracy();
        // ADS and a stale TaCZ MOVE classification must not override real displacement.
        assert shots.fire(rifle,run,0,.05,.24,true,10)==rest;
        assert shots.fire(rifle,.1f,20,.24,.24,true,10)>run-.001;
        float walk=shots.fire(rifle,rest,40,.12,.24,true,10);
        assert walk>rest && walk<run;
        assert shots.fire(rifle,.1f,60,0,.24,false,10)==b.airborne();
        assert shots.fire(rifle,rest,80,0,.24,true,0)>rest;
        assert shots.fire(rifle,.1f,100,0,.24,true,b.landingTicks())==.1f;
        for(int i=1;i<=16;i++) {
            float spread=shots.fire(rifle,rest,100+2*i,0,.24,true,10);
            assert spread>rest && spread<=rest+b.burstMax();
        }
        assert shots.fire(rifle,rest,136,0,.24,true,10)<rest+b.burstMax();
        assert shots.fire(rifle,rest,136+b.recoveryTicks(),0,.24,true,10)==rest;
        var other=get(id.equals(AK)?M4:AK);
        assert shots.fire(other,other.stand(),145,0,.24,true,10)==other.stand();
    }

    public static void main(String[] args) throws Exception {
        assert json("gunpack.meta.json").get("namespace").getAsString().equals("pixelstrike");
        rifle(AK,"T",2700,30,90);
        rifle(M4,"CT",2900,20,80);
        assert get(M4).rules().hearing()<get(AK).rules().hearing();
        assert get(M4).rules().burstStep()<get(AK).rules().burstStep();
        assert migrate("ak47").equals(AK) && migrate("tacz:ak47").equals(AK);
        assert migrate("m4a1").equals(M4) && migrate("tacz:m4a1").equals(M4);
        for(String key:new String[]{"addon:ak47","other:m4a1","ak47_gold","m4a1_s","tacz:aug"}) {
            assert migrate(key).equals(key) && get(key)==null;
        }
    }
}
