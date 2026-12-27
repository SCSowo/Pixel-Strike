package io.github.scsowo.pixelstrike.demo;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import io.github.scsowo.pixelstrike.PixelStrike;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;

/** Definitions live in the exported pack. Only the two exact stock IDs are retired in matches. */
public final class CompetitiveGuns {
    private CompetitiveGuns() {}
    static final String ROOT="/assets/pixelstrike/custom/pixelstrike_competitive";
    static final String AK="pixelstrike:ak47", M4="pixelstrike:m4a1_s";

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

    // TaCZ's rifle animations play their own keyframe sounds, independently of display.sounds.
    // A missing cue is silent. Keep the three mechanical events tied to the animation so a
    // cancelled reload cannot finish audibly, and a tactical reload never cycles the action.
    public static ResourceLocation animationSound(String id,ResourceLocation cue) {
        if(cue==null || !(AK.equals(id) || M4.equals(id))) return cue;
        String path=cue.getPath();
        // The source animations also carry unqualified placeholder sounds for actions
        // already covered by the display. Don't play a second layer or request missing files.
        if(cue.getNamespace().equals("minecraft")) {
            return switch(path) {
                case "ar_akilo_drop","ar_akilo_raise_shoulder" -> AK.equals(id)?null:cue;
                case "p01_ar_mike4_raise","p01_ar_mike4_drop","weap_iw9_mike4_fire_plr_02" -> M4.equals(id)?null:cue;
                default -> cue;
            };
        }
        if(!cue.getNamespace().equals("tacz")) return cue;
        if(AK.equals(id) && path.startsWith("ak47/ak47_reload_")) {
            return switch(path) {
                case "ak47/ak47_reload_magout","ak47/ak47_reload_empty_magout" -> AK_MAG_OUT;
                case "ak47/ak47_reload_magin","ak47/ak47_reload_empty_magin" -> AK_MAG_IN;
                case "ak47/ak47_reload_empty_chamber" -> AK_CHARGE;
                default -> null;
            };
        }
        if(M4.equals(id) && path.startsWith("m4a1/m4a1_reload_")) {
            return switch(path) {
                case "m4a1/m4a1_reload_tactical_magout","m4a1/m4a1_reload_empty_magout" -> M4_MAG_OUT;
                case "m4a1/m4a1_reload_tactical_magin","m4a1/m4a1_reload_empty_magin" -> M4_MAG_IN;
                case "m4a1/m4a1_reload_empty_charge" -> M4_CHARGE;
                default -> null;
            };
        }
        return cue;
    }

    private static final ResourceLocation AK_MAG_OUT=ResourceLocation.fromNamespaceAndPath(PixelStrike.MOD_ID,"rifles/ak47_magout");
    private static final ResourceLocation AK_MAG_IN=ResourceLocation.fromNamespaceAndPath(PixelStrike.MOD_ID,"rifles/ak47_magin");
    private static final ResourceLocation AK_CHARGE=ResourceLocation.fromNamespaceAndPath(PixelStrike.MOD_ID,"rifles/ak47_charge");
    private static final ResourceLocation M4_MAG_OUT=ResourceLocation.fromNamespaceAndPath(PixelStrike.MOD_ID,"rifles/m4a1_s_magout");
    private static final ResourceLocation M4_MAG_IN=ResourceLocation.fromNamespaceAndPath(PixelStrike.MOD_ID,"rifles/m4a1_s_magin");
    private static final ResourceLocation M4_CHARGE=ResourceLocation.fromNamespaceAndPath(PixelStrike.MOD_ID,"rifles/m4a1_s_charge");

    record Balance(String team,int price,int reserve,int reward,int hearing,
                   float stopFraction,float airborne,int landingTicks,
                   float burstStep,float burstMax,int recoveryTicks) {}

    record Rifle(KitRules.Supply supply,float stand,float moving,float ticksPerShot,Balance rules) {}

    private static Rifle read(String id) {
        String path=ROOT+"/data/pixelstrike/data/guns/"+id.substring(id.indexOf(':')+1)+"_data.json";
        try(var reader=new InputStreamReader(CompetitiveGuns.class.getResourceAsStream(path),StandardCharsets.UTF_8)) {
            var data=JsonParser.parseReader(reader).getAsJsonObject();
            var rules=new Gson().fromJson(data.get("pixelstrike"),Balance.class);
            var accuracy=data.getAsJsonObject("inaccuracy");
            return new Rifle(new KitRules.Supply(data.get("ammo_amount").getAsInt(),rules.reserve()),
                    accuracy.get("stand").getAsFloat(),accuracy.get("move").getAsFloat(),
                    1200f/data.get("rpm").getAsInt(),rules);
        } catch(IOException ex) {
            throw new IllegalStateException(path,ex);
        }
    }

    private static final class Pack {
        static final Rifle ak=read(AK), m4=read(M4);
    }
    static Rifle get(String id) {
        return switch(id) {
            case AK -> Pack.ak;
            case M4 -> Pack.m4;
            default -> null;
        };
    }

    static int hearing(ItemStack gun) {
        var rifle=gun.hasTag()?get(gun.getTag().getString("GunId")):null;
        return rifle==null?52:rifle.rules.hearing();
    }
}
