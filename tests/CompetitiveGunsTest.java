package io.github.scsowo.pixelstrike.demo;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import javax.imageio.ImageIO;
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
            var header=in.readNBytes(44);
            assert header.length==44 : name;
            assert new String(header,0,4,StandardCharsets.US_ASCII).equals("OggS");
            assert new String(header,29,6,StandardCharsets.US_ASCII).equals("vorbis");
            boolean stereo=name.endsWith("_fire_stereo");
            assert header[39]==(stereo?2:1) : name+" channel count";
            if(stereo || name.endsWith("_fire")) {
                int rate=java.nio.ByteBuffer.wrap(header).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(40);
                assert rate==48000 : name+" sample rate";
            }
        }
    }

    static String localAsset(JsonObject view,String key) {
        String id=view.get(key).getAsString();
        assert id.startsWith("pixelstrike:") : id;
        return id.substring("pixelstrike:".length());
    }

    static BufferedImage texture(JsonObject view,String key) throws Exception {
        String path=ROOT+"/assets/pixelstrike/textures/"+localAsset(view,key)+".png";
        try(var in=CompetitiveGunsTest.class.getResourceAsStream(path)) {
            assert in!=null : path;
            var image=ImageIO.read(in);
            assert image!=null : path;
            return image;
        }
    }

    static void modelCube(JsonObject box,BufferedImage atlas) {
        // Sloped pieces may rotate and have fractional dimensions. Only UVs use whole pixels.
        for(String key:new String[]{"origin","size","pivot","rotation"}) {
            if(!box.has("rotation") && (key.equals("pivot") || key.equals("rotation"))) continue;
            var vector=box.getAsJsonArray(key);
            assert vector!=null && vector.size()==3 : key;
            for(var axis:vector) {
                double value=axis.getAsDouble();
                assert Double.isFinite(value) && (!key.equals("size") || value>0) : key;
            }
        }
        var uv=box.getAsJsonObject("uv");
        for(String side:new String[]{"north","south","east","west","up","down"}) {
            var face=uv.getAsJsonObject(side);
            assert face!=null : side;
            var origin=face.getAsJsonArray("uv");
            var size=face.getAsJsonArray("uv_size");
            assert origin.size()==2 && size.size()==2 : side;
            int x=origin.get(0).getAsBigDecimal().intValueExact(), y=origin.get(1).getAsBigDecimal().intValueExact();
            int w=size.get(0).getAsBigDecimal().intValueExact(), h=size.get(1).getAsBigDecimal().intValueExact();
            assert x>=0 && w>0 && x<=atlas.getWidth()-w : face;
            assert y>=0 && h>0 && y<=atlas.getHeight()-h : face;
            for(int j=y;j<y+h;j++) for(int i=x;i<x+w;i++)
                assert (atlas.getRGB(i,j)>>>24)==255 : "Unpainted texel at "+i+","+j;
        }
    }

    // Check every face in both detail levels, including standalone attachments.
    static HashMap<String,JsonObject> modelBones(JsonObject view,BufferedImage atlas,HashSet<String> visible) throws Exception {
        var model=json("assets/pixelstrike/geo_models/"+localAsset(view,"model")+".json");
        assert model.get("format_version").getAsString().equals("1.12.0");
        var geometry=model.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        var description=geometry.getAsJsonObject("description");
        assert description.get("texture_width").getAsInt()==atlas.getWidth();
        assert description.get("texture_height").getAsInt()==atlas.getHeight();
        var bones=new HashMap<String,JsonObject>();
        for(var entry:geometry.getAsJsonArray("bones")) {
            var bone=entry.getAsJsonObject();
            String name=bone.get("name").getAsString();
            assert !bones.containsKey(name) : name;
            bones.put(name,bone);
        }
        // An animation pivot can move cubes nested several bones below it.
        for(var bone:bones.values()) {
            if(!bone.has("cubes") || bone.getAsJsonArray("cubes").isEmpty()) continue;
            for(var cube:bone.getAsJsonArray("cubes")) modelCube(cube.getAsJsonObject(),atlas);
            while(visible.add(bone.get("name").getAsString()) && bone.has("parent"))
                bone=bones.get(bone.get("parent").getAsString());
        }
        assert !visible.isEmpty();
        return bones;
    }

    static void attachmentModel(String name,JsonObject rifle,BufferedImage atlas) throws Exception {
        var index=json("data/pixelstrike/index/attachments/"+name+".json");
        String key=localAsset(index,"display");
        assert key.equals(name+"_display");
        var display=json("assets/pixelstrike/display/attachments/"+key+".json");
        assert !display.has("adapter");
        var icon=texture(display,"slot");
        assert icon.getWidth()==64 && icon.getHeight()==64;
        var lod=display.getAsJsonObject("lod");
        for(var view:new JsonObject[]{display,lod}) {
            assert view.get("texture").equals(rifle.get("texture"));
            assert localAsset(view,"model").equals("attachment/"+name+(view==lod?"_lod":""));
            modelBones(view,atlas,new HashSet<>());
        }
    }

    static void rifleModel(String id,JsonObject display,JsonObject actions) throws Exception {
        var slot=texture(display,"slot");
        var hud=texture(display,"hud");
        assert slot.getWidth()==64 && slot.getHeight()==64;
        assert hud.getWidth()==384 && hud.getHeight()==128;
        for(int x=0;x<24;x++) for(int y=0;y<14;y++)
            assert (slot.getRGB(x,y)>>>24)==0 : "Leave space for the PS badge";
        var atlas=texture(display,"texture");
        var lod=display.getAsJsonObject("lod");
        assert lod.get("texture").equals(display.get("texture"));
        assert !lod.get("model").equals(display.get("model"));
        if(M4.equals(id)) for(String part:new String[]{"m4a1_s_stock","m4a1_s_suppressor"})
            attachmentModel(part,display,atlas);
        var pivots=new HashMap<String,com.google.gson.JsonArray>();
        for(var view:new JsonObject[]{lod,display}) {
            var visible=new HashSet<String>();
            var bones=modelBones(view,atlas,visible);
            float muzzle=AK.equals(id)?-13.8125f:M4A4.equals(id)?-20.1f:-27.1725f;
            assert bones.get("muzzle_flash").getAsJsonArray("pivot").get(2).getAsFloat()==muzzle : id;
            if(M4.equals(id)) {
                assert visible.contains("carry_handle") && visible.contains("handguard_default");
                for(String key:new String[]{"stock_pos","muzzle_pos"}) {
                    var mount=bones.get(key);
                    assert mount!=null && mount.get("parent").getAsString().equals("root") : key;
                    var pivot=mount.getAsJsonArray("pivot");
                    assert pivot.size()==3 && pivot.get(0).getAsDouble()==0 && pivot.get(1).getAsDouble()==9.55;
                    assert pivot.get(2).getAsFloat()==(key.equals("stock_pos")?4.2975f:-20.3925f) : key;
                    if(view==lod) pivots.put(key,pivot);
                    else assert pivot.equals(pivots.get(key)) : "Misaligned "+key;
                }
            }
            if(view==lod) continue;
            for(String hand:new String[]{"lefthand","righthand"})
                assert bones.get(hand).get("parent").getAsString().equals("root") : id+" "+hand;
            for(String name:new String[]{"muzzle_flash","shell","thirdperson_hand","ground","fixed","idle_view"})
                assert bones.containsKey(name) : name;
            for(var action:actions.entrySet())
                for(String name:action.getValue().getAsJsonObject().getAsJsonObject("bones").keySet())
                    assert bones.containsKey(name) : action.getKey()+" missing "+name;
            assert visible.contains(AK.equals(id)?"bolt":"m4a1_bolt") && visible.contains("mag_and_bullet");
        }
    }

    static void draw(String id,String name,JsonObject display,JsonObject data,JsonObject action) throws Exception {
        var sounds=display.getAsJsonObject("sounds");
        assert !sounds.has("draw") : "TaCZ plays this slot immediately";
        assert display.getAsJsonArray("preload_sounds").contains(new com.google.gson.JsonPrimitive("draw_charge"));
        boolean m4=!AK.equals(id);
        var cues=action.getAsJsonObject("sound_effects").entrySet().iterator();
        if(m4) {
            var raise=cues.next();
            var effect=raise.getValue().getAsJsonObject().get("effect");
            assert effect.equals(sounds.get("draw_raise"));
            assert display.getAsJsonArray("preload_sounds").contains(new com.google.gson.JsonPrimitive("draw_raise"));
            assert Float.parseFloat(raise.getKey())>0 && Float.parseFloat(raise.getKey())<.06f;
            sound(name+"_raise",effect.getAsString());
        }
        var cue=cues.next();
        assert !cues.hasNext();
        var sample=cue.getValue().getAsJsonObject().get("effect");
        assert sample.equals(sounds.get("draw_charge"));
        sound(name+"_draw",sample.getAsString());

        float start=Float.parseFloat(cue.getKey());
        float ready=data.get("draw_time").getAsFloat();
        assert start>0 && start<ready && ready<action.get("animation_length").getAsFloat();
        var bones=action.getAsJsonObject("bones");
        var bolt=bones.getAsJsonObject(m4?"m4a1_pull":"bolt").getAsJsonObject("position");
        var rest=bolt.get("0.0");
        // Align the first and final transients in each sample, allowing two 60 Hz frames.
        String previous="0.0";
        boolean pulled=false;
        float hold=0;
        for(var key:bolt.entrySet()) {
            if(pulled && key.getValue().equals(bolt.get(previous)) && !rest.equals(key.getValue())) {
                hold=Math.max(hold,Float.parseFloat(key.getKey())-Float.parseFloat(previous));
            }
            if(!pulled && !rest.equals(key.getValue())) {
                assert Math.abs(Float.parseFloat(previous)-start-(m4?.030f:.090f))<.033f : name+" pull";
                pulled=true;
            }
            previous=key.getKey();
        }
        assert pulled && rest.equals(bolt.get(previous));
        assert hold>=(m4?.075f:.05f) : name+" missing pause before return";
        // Keep the pull and return to the fore-end visible, even if the end pose is held.
        float release=Float.parseFloat(previous);
        assert Math.abs(release-start-(m4?.375f:.330f))<.033f : name+" return";
        assert ready-release>=.30f : name+" draw compressed";
    }

    static void presentation(String id,String name,JsonObject index,JsonObject data) throws Exception {
        assert isBuiltInRifle(id);
        assert index.get("display").getAsString().equals(id+"_display");
        var display=json("assets/pixelstrike/display/guns/"+name+"_display.json");
        assert display.get("animation").getAsString().equals(id);
        assert display.get("iron_zoom").getAsFloat()==1;
        var sounds=display.getAsJsonObject("sounds");
        sound(name+(M4.equals(id)?"_fire":"_fire_stereo"),sounds.get("shoot").getAsString());
        sound(name+"_fire",sounds.get("shoot_3p").getAsString());
        if(M4.equals(id)) {
            assert sounds.get("shoot").equals(sounds.get("silence"));
            assert sounds.get("silence").equals(sounds.get("silence_3p"));
        } else assert !sounds.has("silence") && !sounds.has("silence_3p");
        var actions=json("assets/pixelstrike/animations/"+name+".animation.json").getAsJsonObject("animations");
        rifleModel(id,display,actions);
        // TaCZ supplies rifle defaults for missing clips. Keep these additive tracks neutral.
        assert !data.get("can_slide").getAsBoolean();
        for(String key:new String[]{"run_start","run","run_hold","run_end"}) {
            var bones=actions.getAsJsonObject(key).getAsJsonObject("bones");
            assert bones.size()==1 && bones.getAsJsonObject("root").size()==1;
            var positions=bones.getAsJsonObject("root").getAsJsonObject("position");
            assert positions.size()>=2;
            for(var frame:positions.entrySet()) assert frame.getValue().equals(JsonParser.parseString("[0,0,0]"));
        }
        draw(id,name,display,data,actions.getAsJsonObject("draw"));
        // Keep a static offscreen pose while TaCZ finishes the outgoing renderer.
        // Omitting this clip lets the default rifle animation take over.
        assert data.get("put_away_time").getAsFloat()==0 && !sounds.has("put_away") : name;
        var hidden=actions.getAsJsonObject("put_away");
        assert !hidden.has("sound_effects") && hidden.getAsJsonObject("bones").size()==1;
        var trackAway=hidden.getAsJsonObject("bones").getAsJsonObject("root").getAsJsonObject("position");
        assert trackAway.size()==2 && trackAway.get("0.0").equals(trackAway.get(hidden.get("animation_length").getAsString()));
        assert trackAway.getAsJsonArray("0.0").get(1).getAsDouble()<=-100 : name+" must disappear immediately";
        var idle=actions.getAsJsonObject("static_idle").getAsJsonObject("bones");
        assert idle.getAsJsonObject("righthand").getAsJsonArray("position").get(2).getAsFloat()
                ==(AK.equals(id)?7.45f:-1.65f);
        assert idle.getAsJsonObject("lefthand").getAsJsonArray("position").get(2).getAsFloat()
                ==(AK.equals(id)?-4.775f:-9.7875f);
        // Keep the handguard aligned with the sight and the barrel throughout the action.
        if(!AK.equals(id)) assert !idle.has("handguard_default");
        for(String key:new String[]{"draw","shoot","inspect","inspect_empty","reload_empty","reload_tactical"}) {
            var action=actions.getAsJsonObject(key);
            if(M4A4.equals(id) && key.startsWith("inspect")) {
                var cues=action.getAsJsonObject("sound_effects");
                assert cues!=null && cues.size()==3 : name+" "+key+" sounds";
                float previous=-1;
                int clip=0;
                for(var cue:cues.entrySet()) {
                    float time=Float.parseFloat(cue.getKey());
                    assert time>previous && time<action.get("animation_length").getAsFloat();
                    previous=time;
                    sound(name+"_inspect"+(++clip),cue.getValue().getAsJsonObject().get("effect").getAsString());
                }
            }
            var bones=action.getAsJsonObject("bones");
            assert !bones.has("camera");
            String end=action.get("animation_length").getAsString();
            // TaCZ uses the last keyframe for playback. Recoil overlays the main track.
            var zero=JsonParser.parseString("[0,0,0]");
            for(String bone:new String[]{"root","lefthand","righthand","mag_and_bullet"}) {
                boolean additive=key.equals("shoot");
                boolean magazine=bone.equals("mag_and_bullet");
                if(additive && !bone.equals("root") || magazine && !key.startsWith("reload_")) continue;
                var pose=bones.getAsJsonObject(bone);
                if(bone.endsWith("hand")) assert pose.get("scale").equals(idle.getAsJsonObject(bone).get("scale"));
                for(String channel:new String[]{"position","rotation"}) {
                    var value=pose.get(channel);
                    var rest=additive || magazine ? zero : idle.getAsJsonObject(bone).get(channel);
                    if(value.isJsonArray()) {
                        assert rest.equals(value) : name+" "+key+" "+bone+" "+channel;
                        continue;
                    }
                    var track=value.getAsJsonObject();
                    if(!key.equals("draw")) assert rest.equals(track.get("0.0")) : name+" "+key+" start "+bone+" "+channel;
                    assert rest.equals(track.get(end)) : name+" "+key+" end "+bone+" "+channel;
                }
            }
        }
        var shoot=actions.getAsJsonObject("shoot");
        assert !shoot.has("sound_effects") && shoot.get("animation_length").getAsFloat()==.32f;
        var pitch=shoot.getAsJsonObject("bones").getAsJsonObject("root").getAsJsonObject("rotation");
        float peak=AK.equals(id)?2.54f:M4A4.equals(id)?1.81f:1.36f;
        assert pitch.getAsJsonArray("0.008").get(0).getAsFloat()==-peak;
        assert -pitch.getAsJsonArray("0.104").get(0).getAsFloat()>.45f*peak;
        float remaining=peak;
        for(var key:pitch.entrySet()) {
            if(Float.parseFloat(key.getKey())<=.008f) continue;
            float up=-key.getValue().getAsJsonArray().get(0).getAsFloat();
            assert up>=0 && up<remaining : name+" recoil must settle without bouncing";
            remaining=up;
        }
        for(String type:new String[]{"empty","tactical"}) {
            assert !sounds.has("reload_"+type);
            var reload=actions.getAsJsonObject("reload_"+type);
            float length=reload.get("animation_length").getAsFloat();
            assert length==data.getAsJsonObject("reload").getAsJsonObject("cooldown").get(type).getAsFloat();
            float feed=data.getAsJsonObject("reload").getAsJsonObject("feed").get(type).getAsFloat();
            assert feed>0 && feed<length;
            var bones=reload.getAsJsonObject("bones");
            // No loose magazine or open bolt once the game has credited the new rounds.
            for(String part:new String[]{"mag_and_bullet", AK.equals(id)?"bolt":"m4a1_bolt"}) {
                if(!bones.has(part)) continue;
                var track=bones.getAsJsonObject(part).getAsJsonObject("position");
                var rest=JsonParser.parseString("[0,0,0]");
                var position=track.get("0.0");
                for(var key:track.entrySet()) {
                    if(Float.parseFloat(key.getKey())<=feed) position=key.getValue();
                    else assert rest.equals(key.getValue());
                }
                assert rest.equals(position) : name+" "+type+" feeds before "+part+" returns";
            }
            var cues=reload.getAsJsonObject("sound_effects").entrySet().iterator();
            var magazine=bones.getAsJsonObject("mag_and_bullet").getAsJsonObject("position");
            float released=0, seated=0;
            boolean moving=false;
            for(var key:magazine.entrySet()) {
                if(!magazine.get("0.0").equals(key.getValue())) moving=true;
                else if(moving) {seated=Float.parseFloat(key.getKey());break;}
                else released=Float.parseFloat(key.getKey());
            }
            float previous=0;
            for(String part:new String[]{"magout","magin","charge"}) {
                var entry=cues.next();
                float time=Float.parseFloat(entry.getKey());
                assert time>previous && time<length;
                previous=time;
                sound(name+"_"+part,entry.getValue().getAsJsonObject().get("effect").getAsString());
                if(part.equals("magout")) assert Math.abs(released-time)<.033f : name+" magazine release";
                if(part.equals("magin")) assert Math.abs(seated-time-(AK.equals(id)?.335f:.420f))<.033f : name+" magazine click";
            }
            assert !cues.hasNext();
            if(AK.equals(id)) {
                var bolt=bones.getAsJsonObject("bolt").getAsJsonObject("position");
                float closed=0;
                for(String key:bolt.keySet()) closed=Float.parseFloat(key);
                assert Math.abs(closed-previous-.25f)<.033f : name+" reload return";
            } else {
                // The ejected magazine tips past vertical before the new one arrives.
                var roll=bones.getAsJsonObject("mag_and_bullet").getAsJsonObject("rotation");
                float dropStart=released;
                assert roll.entrySet().stream().anyMatch(e -> {
                    float dt=Float.parseFloat(e.getKey())-dropStart;
                    return dt>0 && dt<.15f && e.getValue().getAsJsonArray().get(2).getAsFloat()>35;
                }) : name+" magazine tumble";
                var lever=bones.getAsJsonObject("bolt_release").getAsJsonObject("rotation");
                float press=previous+.02f;
                assert lever.entrySet().stream().anyMatch(e->Math.abs(Float.parseFloat(e.getKey())-press)<.033f
                        && e.getValue().getAsJsonArray().get(2).getAsFloat()<0) : name+" release";
            }
        }
    }

    static void rifle(String id,String team,int price,int mag,int reserve) throws Exception {
        String name=id.substring(id.indexOf(':')+1);
        var index=json("data/pixelstrike/index/guns/"+name+".json");
        assert index.get("type").getAsString().equals("rifle");
        assert index.get("data").getAsString().equals(id+"_data");
        assert index.get("name").getAsString().equals("pixelstrike.gun."+name);
        var data=json("data/pixelstrike/data/guns/"+name+"_data.json");
        presentation(id,name,index,data);
        assert data.get("ammo_amount").getAsInt()==mag;
        assert data.getAsJsonObject("bullet").get("bullet_amount").getAsInt()==1;
        assert data.getAsJsonObject("recoil").getAsJsonArray("pitch").size()>1;
        if(M4.equals(id)) {
            var fixed=data.getAsJsonObject("builtin_attachments");
            var muzzle=fixed.get("muzzle");
            assert muzzle.getAsString().equals("pixelstrike:m4a1_s_suppressor");
            var attachment=json("data/pixelstrike/index/attachments/m4a1_s_suppressor.json");
            assert attachment.get("data").getAsString().equals("tacz:muzzle_silencer_knight_qd_data");
            assert attachment.get("display").getAsString().equals(muzzle.getAsString()+"_display");
            var stock=fixed.get("stock");
            assert stock.getAsString().equals("pixelstrike:m4a1_s_stock");
            var stockIndex=json("data/pixelstrike/index/attachments/m4a1_s_stock.json");
            assert stockIndex.get("type").getAsString().equals("stock");
            assert stockIndex.get("hidden").getAsBoolean();
            assert stockIndex.get("display").getAsString().equals(stock.getAsString()+"_display");
            assert stockIndex.get("data").getAsString().equals(stock.getAsString()+"_data");
            var stockData=json("data/pixelstrike/data/attachments/m4a1_s_stock_data.json");
            assert stockData.size()==1 && stockData.get("weight").getAsFloat()==0;
            var types=data.getAsJsonArray("allow_attachment_types");
            assert types.size()==2 && types.contains(attachment.get("type")) && types.contains(stockIndex.get("type"));
            try(var in=CompetitiveGunsTest.class.getResourceAsStream(ROOT+"/data/pixelstrike/tacz_tags/attachments/allow_attachments/m4a1_s.json")) {
                var allowed=JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8)).getAsJsonArray();
                assert allowed.size()==2 && allowed.contains(muzzle) && allowed.contains(stock);
            }
        } else {
            assert !data.has("builtin_attachments") && data.getAsJsonArray("allow_attachment_types").isEmpty();
        }
        var bullet=data.getAsJsonObject("bullet");
        float headshot=bullet.getAsJsonObject("extra_damage").get("head_shot_multiplier").getAsFloat();
        assert headshot==(AK.equals(id)?6:M4A4.equals(id)?4:3.5f) : id+" headshot multiplier";
        if(M4A4.equals(id)) {
            var a1=json("data/pixelstrike/data/guns/m4a1_s_data.json");
            for(String key:new String[]{"ammo","movement_speed","fire_mode","sprint_time"})
                assert data.get(key).equals(a1.get(key)) : key;
            // Account for the A1-S factory suppressor when matching the TaCZ weight penalty.
            assert data.get("weight").getAsFloat()==a1.get("weight").getAsFloat()+.35f;
            assert bullet.get("damage").getAsFloat()==6.6f;
        }
        var rifle=get(id);
        var b=rifle.rules();
        assert b.team().equals(team) && b.price()==price && Wallet.reward(id)==300;
        assert KitRules.supply(id).equals(new KitRules.Supply(mag,reserve));
        assert rifle.ticksPerShot()==(M4A4.equals(id)?1.8f:2f) && b.recoveryTicks()>rifle.ticksPerShot();
        float rest=rifle.stand(),run=rifle.moving();
        assert run==(AK.equals(id)?13.8f:M4A4.equals(id)?13.2f:12.6f);
        assert b.airborne()==(AK.equals(id)?25f:M4A4.equals(id)?23f:22f);
        var shots=new RifleAccuracy();
        // ADS and a stale TaCZ MOVE classification must not override real displacement.
        assert shots.fire(rifle,run,0,.06,.24,true,10)==rest;
        assert Math.abs(shots.fire(rifle,.1f,20,.24,.24,true,10)-run)<.001f;
        float walk=shots.fire(rifle,rest,40,.12,.24,true,10);
        assert Math.abs(walk-(rest+(run-rest)/3))<.001f;
        assert Math.abs(shots.fire(rifle,rest,50,.32,.24,true,10)-run)<.001f;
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

    static void spray(String id) throws Exception {
        var rifle=get(id);
        var rules=rifle.rules();
        var path=rules.spray();
        var zero=RifleAccuracy.Offset.ZERO;
        int size=rifle.supply().size();
        assert path.size()==size && path.get(0).equals(zero);
        assert json("data/pixelstrike/data/guns/"+id.substring(id.indexOf(':')+1)+"_data.json")
                .getAsJsonObject("bullet").get("bullet_amount").getAsInt()==1;
        assert rules.airborne()>rifle.moving()+rules.burstMax();
        assert rifle.stand()+rules.burstMax()<1.5f;
        var still=new RifleAccuracy();
        var moving=new RifleAccuracy();
        var camera=new RifleAccuracy();
        long tick=1000;
        for(int i=0;i<size;i++) {
            tick+=i%2==0?1:3;
            float s=still.fire(rifle,rifle.stand(),tick,0,.24,true,20);
            float r=moving.fire(rifle,0,100+Math.round(i*rifle.ticksPerShot()),.24,.24,true,20);
            assert still.offset().equals(path.get(i)) && moving.offset().equals(still.offset());
            assert camera.predict(id,tick).equals(path.get(Math.min(i+1,size-1)));
            assert r>s && r>=rifle.moving();
        }
        assert camera.predict("addon:ak47",tick)==null;
        if(AK.equals(id)) {
            assert path.get(6).right()==-2.1879f && path.get(13).right()==5.5341f;
            assert path.get(18).right()==-3.7323f && path.get(25).up()==14.4144f && path.get(29).right()==4.5045f;
        } else if(M4A4.equals(id)) {
            assert path.get(9).right()==-2.574f && path.get(18).right()==5.4054f;
            assert path.get(29).right()==-1.287f && path.get(29).up()==11.7117f;
        } else {
            assert path.get(8).right()==-2.0592f && path.get(17).right()==3.9897f;
            assert path.get(15).up()==7.722f && path.stream().allMatch(k->k.up()<=7.722f);
        }
        still.fire(rifle,rifle.stand(),tick+2,0,.24,true,20);
        assert still.continues(rifle,tick+1+rules.recoveryTicks());
        assert !still.continues(rifle,tick+2+rules.recoveryTicks());
        assert !still.continues(null,tick+3);
        assert !still.continues(rifle,tick+1);
        assert still.offset().equals(path.get(size-1));
        still.fire(rifle,rifle.stand(),tick+2+rules.recoveryTicks(),0,.24,true,20);
        assert still.offset().equals(zero);
        still.fire(rifle,rifle.stand(),tick+4+rules.recoveryTicks(),0,.24,true,20);
        assert still.offset().equals(path.get(1));
        still.fire(rifle,rifle.stand(),tick+3+2*rules.recoveryTicks(),0,.24,true,20);
        assert still.offset().up()>0 && still.offset().up()<path.get(1).up();
        still.fire(get(AK.equals(id)?M4:AK),1,tick+5+2*rules.recoveryTicks(),0,.24,true,20);
        assert still.offset().equals(zero);
    }

    public static void main(String[] args) throws Exception {
        assert json("gunpack.meta.json").get("namespace").getAsString().equals("pixelstrike");
        rifle(AK,"T",2700,30,90);
        rifle(M4,"CT",2900,20,80);
        rifle(M4A4,"CT",2900,30,120);
        spray(AK);
        spray(M4);
        spray(M4A4);
        assert get(M4A4).rules().hearing()==get(AK).rules().hearing();
        assert get(M4A4).rules().stopFraction()==get(M4).rules().stopFraction();
        assert get(M4).moving()<get(M4A4).moving() && get(M4A4).moving()<get(AK).moving();
        assert get(M4).rules().burstStep()<get(M4A4).rules().burstStep()
                && get(M4A4).rules().burstStep()<get(AK).rules().burstStep();
        assert get(M4).rules().hearing()<get(AK).rules().hearing();
        assert get(M4).rules().burstStep()<get(AK).rules().burstStep();
        assert migrate("ak47").equals("ak47") && migrate("tacz:ak47").equals("ak47");
        assert migrate("m4a1").equals("m4a1") && migrate("tacz:m4a1").equals("m4a1");
        for(String key:new String[]{AK,M4,M4A4}) assert migrate(key).equals(key) && isBuiltInRifle(key);
        assert !isBuiltInRifle("tacz:ak47") && !isBuiltInRifle("tacz:m4a1");
        for(String key:new String[]{"cs2_wt:ak47","cs2_wt:m4a1","addon:ak47","other:m4a1","ak47_gold","m4a1_s","tacz:aug",
                "m4a4","tacz:m4a4","cs2_wt:m4a4","addon:m4a4"}) {
            assert migrate(key).equals(key) && get(key)==null;
            assert !isBuiltInRifle(key);
        }
    }
}
