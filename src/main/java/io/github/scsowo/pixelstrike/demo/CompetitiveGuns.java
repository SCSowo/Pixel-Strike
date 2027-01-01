package io.github.scsowo.pixelstrike.demo;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/** Retired PS IDs stay distinct from TaCZ defaults and third-party guns in saved loadouts. */
public final class CompetitiveGuns {
    private CompetitiveGuns() {}
    static final String ROOT="/assets/pixelstrike/custom/pixelstrike_competitive";
    public static final String AK="pixelstrike:ak47", M4="pixelstrike:m4a1_s", M4A4="pixelstrike:m4a4";

    static String migrate(String key) {
        return switch(key) {
            case "tacz:ak47" -> "ak47";
            case "tacz:m4a1" -> "m4a1";
            default -> key;
        };
    }

    static boolean retired(ItemStack stack) {
        return stack.hasTag() && isBuiltInRifle(stack.getTag().getString("GunId"));
    }

    public static boolean hipFireOnly(ItemStack gun) {
        var tag=gun.getTag();
        return tag!=null && get(tag.getString("GunId"))!=null;
    }

    public static boolean isBuiltInRifle(String id) {
        return AK.equals(id) || M4.equals(id) || M4A4.equals(id);
    }

    record Balance(String team,int price,int reserve,int reward,int hearing,
                   float stopFraction,float airborne,int landingTicks,
                   float burstStep,float burstMax,int recoveryTicks,List<RifleAccuracy.Offset> spray) {
        Balance {
            spray=List.copyOf(spray);
        }
    }

    record Rifle(KitRules.Supply supply,float stand,float moving,float ticksPerShot,Balance rules) {}

    private static Rifle read(String id) {
        String path=ROOT+"/data/pixelstrike/data/guns/"+id.substring(id.indexOf(':')+1)+"_data.json";
        try(var reader=new InputStreamReader(CompetitiveGuns.class.getResourceAsStream(path),StandardCharsets.UTF_8)) {
            var data=JsonParser.parseReader(reader).getAsJsonObject();
            var rules=new Gson().fromJson(data.get("pixelstrike"),Balance.class);
            var accuracy=data.getAsJsonObject("inaccuracy");
            int size=data.get("ammo_amount").getAsInt();
            if(rules.spray().size()!=size || !rules.spray().get(0).equals(RifleAccuracy.Offset.ZERO))
                throw new IllegalStateException("Expected one offset per round starting at zero: "+id);
            // TaCZ truncates the firing interval to whole milliseconds before scheduling shots.
            int intervalMs=60_000/data.get("rpm").getAsInt();
            return new Rifle(new KitRules.Supply(size,rules.reserve()),
                    accuracy.get("stand").getAsFloat(),accuracy.get("move").getAsFloat(),
                    intervalMs/50f,rules);
        } catch(IOException ex) {
            throw new IllegalStateException(path,ex);
        }
    }

    private static final class Pack {
        static final boolean available=CompetitiveGuns.class.getResource(ROOT+"/gunpack.meta.json")!=null;
        static final Rifle ak=available?read(AK):null, m4=available?read(M4):null, m4a4=available?read(M4A4):null;
    }
    static Rifle get(String id) {
        return switch(id) {
            case AK -> Pack.ak;
            case M4 -> Pack.m4;
            case M4A4 -> Pack.m4a4;
            default -> null;
        };
    }

    static int hearing(ItemStack gun) {
        var rifle=gun.hasTag()?get(gun.getTag().getString("GunId")):null;
        return rifle==null?52:rifle.rules.hearing();
    }
}
