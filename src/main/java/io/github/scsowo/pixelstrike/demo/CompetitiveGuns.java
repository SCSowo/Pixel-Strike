package io.github.scsowo.pixelstrike.demo;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import io.github.scsowo.pixelstrike.PixelStrike;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;

/** Definitions live in the exported pack. Only the two exact stock IDs are retired in matches. */
public final class CompetitiveGuns {
    private CompetitiveGuns() {}
    static final String ROOT="/assets/pixelstrike/custom/pixelstrike_competitive";
    public static final String AK="pixelstrike:ak47", M4="pixelstrike:m4a1_s", M4A4="pixelstrike:m4a4";

    public static void register() {
        if(!ModList.get().isLoaded("tacz")) return;
        try {
            Class.forName("com.tacz.guns.api.resource.ResourceManager")
                    .getMethod("registerExportResource",Class.class,String.class)
                    .invoke(null,PixelStrike.class,ROOT);
        } catch(ReflectiveOperationException | LinkageError ex) {
            PixelStrike.LOGGER.warn("TaCZ could not register the Pixel Strike gun pack",ex);
        }
    }

    static String migrate(String key) {
        return switch(key) {
            case "ak47","tacz:ak47" -> AK;
            case "m4a1","tacz:m4a1" -> M4;
            default -> key;
        };
    }

    static boolean retired(ItemStack stack) {
        if(!stack.hasTag()) return false;
        String id=stack.getTag().getString("GunId");
        return id.equals("tacz:ak47") || id.equals("tacz:m4a1");
    }

    public static boolean hipFireOnly(ItemStack gun) {
        var tag=gun.getTag();
        return tag!=null && isBuiltInRifle(tag.getString("GunId"));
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
        static final Rifle ak=read(AK), m4=read(M4), m4a4=read(M4A4);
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
