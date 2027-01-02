package io.github.scsowo.pixelstrike.demo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Immutable server snapshot. All damage is for one complete shot on a 100 HP scale. */
final class FfaCalibration {
    private static final String TACZ="com.tacz.guns.";
    record Band(float until,float damage) {}
    private final String type;
    private final int rpm,pellets,damageIntervalMs;
    private final float rawHeadMultiplier,headMultiplier;
    private final List<Band> curve;

    FfaCalibration(String type,int rpm,int pellets,float headMultiplier,List<Band> curve) {
        this(type,rpm,rpm,pellets,headMultiplier,curve);
    }

    FfaCalibration(String type,int baseRpm,int rpm,int pellets,float headMultiplier,List<Band> curve) {
        if(type==null || type.isBlank() || type.equals("rpg") || baseRpm<1 || baseRpm>1200
                || rpm<1 || rpm>1200 || pellets<1 || pellets>64
                || !Float.isFinite(headMultiplier) || headMultiplier<0 || curve.isEmpty())
            throw new IllegalArgumentException("Unsupported gun profile");
        for(var band:curve) {
            if(!Float.isFinite(band.until) || band.until<0 || !Float.isFinite(band.damage) || band.damage<0)
                throw new IllegalArgumentException("Invalid damage curve");
        }
        this.type=type;
        this.rpm=rpm;
        this.damageIntervalMs=damageInterval(baseRpm,rpm);
        this.pellets=pellets;
        this.rawHeadMultiplier=headMultiplier;
        this.headMultiplier=Math.min(2,Math.max(1,headMultiplier));
        this.curve=List.copyOf(curve);
    }

    // Keep small attachment changes in the base fire mode's hit-count band. Between
    // 10% and 20% blend back to the fitted rate, so strong modifiers are still balanced.
    // TaCZ schedules shots in whole milliseconds (499 and 500 RPM both use 120 ms).
    private static int damageInterval(int baseRpm,int rpm) {
        int delta=rpm-baseRpm;
        double blend=Math.max(0,Math.min(1,10.0*Math.abs(delta)/baseRpm-1));
        return (int)(60000/(baseRpm+delta*blend));
    }

    String type() {return type;}
    int rpm() {return rpm;}
    int pellets() {return pellets;}
    boolean sameProfile(FfaCalibration other) {
        return type.equals(other.type) && rpm==other.rpm && pellets==other.pellets
                && damageIntervalMs==other.damageIntervalMs && rawHeadMultiplier==other.rawHeadMultiplier
                && curve.equals(other.curve);
    }

    float raw(double distance) {
        if(distance>=0) for(var band:curve) if(distance<band.until) return band.damage;
        return 0;
    }

    // The comparison includes overkill. Only guard against overflow from extreme pack values.
    float rawHead(double distance) {return Math.min(Float.MAX_VALUE,raw(distance)*rawHeadMultiplier);}

    // First shot at t=0. Interpolate the desired time to kill between the preview distances.
    private record Timing(int near,int mid,int far) {
        double at(double distance) {
            if(distance<=10) return near;
            if(distance<=25) return near+(mid-near)*(distance-10)/15;
            if(distance<=45) return mid+(far-mid)*(distance-25)/20;
            return far;
        }
    }
    private static final Timing RIFLE=new Timing(300,340,430), HEAVY=new Timing(300,330,390),
            SMG=new Timing(260,365,535), SHOTGUN=new Timing(260,430,650), PISTOL=new Timing(330,430,550);

    float body(double distance) {
        float damage=raw(distance);
        if(damage==0) return 0;
        var timing=switch(type) {
            case "smg" -> SMG;
            case "shotgun" -> SHOTGUN;
            case "pistol" -> PISTOL;
            case "sniper","dmr","mg","heavy" -> HEAVY;
            default -> RIFLE;
        };
        // Evaluate the centre of the interval bucket [n, n+1) rather than biasing
        // every gun towards its fastest possible rate when TaCZ truncates to ms.
        int shots=Math.max(2,1+(int)Math.round(timing.at(distance)/(damageIntervalMs+.5)));
        // Keep the pack's damage inside a narrow band, clear of either integer hit-count boundary.
        return (float)Math.min(100/(shots-.7),Math.max(100/(shots-.15),damage));
    }

    float head(double distance) {return Math.min(100,body(distance)*headMultiplier);}

    static final String FIRE_MODE="GunFireMode";
    /** Resolve the configured modes once. Never run attachment scripts or reflection per pellet. */
    record Modes(String gun,FfaCalibration selected,Map<String,FfaCalibration> profiles) {
        private static final Modes EMPTY=new Modes("",null,Map.of());
        FfaCalibration forShot(ItemStack hand) {
            // A late hit without a launch event may arrive after switching to the knife.
            if(!RoundLoot.gun(hand)) return selected;
            var tag=hand.getTag();
            if(tag==null || !gun.equals(tag.getString("GunId"))) return null;
            // Missing/unsupported modes fall through to the match's capped damage rule.
            return profiles.get(tag.getString(FIRE_MODE).toUpperCase(Locale.ROOT));
        }
    }

    static FfaCalibration analyze(ItemStack template) {return modes(template).selected();}

    /** Evaluate on copies: TaCZ readers may populate missing tags. */
    static Modes modes(ItemStack template) {
        if(template==null || template.isEmpty() || !template.hasTag()) return Modes.EMPTY;
        try {
            // Custom IGun implementations need not spawn EntityKineticBullet or use its damage curve.
            var gun=Class.forName(TACZ+"item.ModernKineticGunItem");
            if(!gun.isInstance(template.getItem())) return Modes.EMPTY;
            var id=ResourceLocation.tryParse(template.getTag().getString("GunId"));
            var index=Shop.gunIndex(id).orElse(null);
            if(index==null) return Modes.EMPTY;
            var data=read(index,"getGunData");
            if((boolean)read(data,"hasHeatData") || dynamicProperties(read(index,"getScript"))) return Modes.EMPTY;
            var available=(List<?>)read(data,"getFireModeSet");
            var selected=(Enum<?>)gun.getMethod("getFireMode",ItemStack.class).invoke(template.getItem(),template.copy());
            if(!available.contains(selected)) return Modes.EMPTY;
            var profiles=new HashMap<String,FfaCalibration>();
            for(Object entry:selected.getDeclaringClass().getEnumConstants()) {
                var mode=(Enum<?>)entry;
                if("UNKNOWN".equals(mode.name()) || !available.contains(mode)) continue;
                var profile=profile(template,index,data,mode);
                if(profile!=null) profiles.put(mode.name(),profile);
            }
            return new Modes(id.toString(),profiles.get(selected.name()),Map.copyOf(profiles));
        } catch(ReflectiveOperationException | LinkageError | RuntimeException unavailable) {
            return Modes.EMPTY;
        }
    }

    private static FfaCalibration profile(ItemStack template,Object index,Object data,Enum<?> mode) {
        try {
            var fireMode=mode.getDeclaringClass();
            if(data.getClass().getMethod("getChargeData",fireMode).invoke(data,mode)!=null) return null;
            var copy=template.copy();
            copy.getTag().putString(FIRE_MODE,mode.name());
            var cache=Class.forName(TACZ+"resource.modifier.AttachmentCacheProperty").getConstructor().newInstance();
            cache.getClass().getMethod("eval",ItemStack.class,Class.forName(TACZ+"resource.pojo.data.gun.GunData"))
                    .invoke(cache,copy,data);
            var ignite=property(cache,"IGNITE");
            if((boolean)read(property(cache,"EXPLOSION"),"isExplode")
                    || (boolean)read(ignite,"isIgniteEntity") || (boolean)read(ignite,"isIgniteBlock")) return null;
            // Match GunData.getShootInterval even when an attachment pushes the cached RPM over the cap.
            int baseRpm=Math.max(1,Math.min(1200,(int)data.getClass().getMethod("getRoundsPerMinute",fireMode).invoke(data,mode)));
            int rpm=Math.max(1,Math.min(1200,(int)property(cache,"ROUNDS_PER_MINUTE")));
            int pellets=(int)read(read(data,"getBulletData"),"getBulletAmount");
            float multiplier=(float)property(cache,"HEADSHOT_MULTIPLIER");
            float effectiveRange=(float)property(cache,"EFFECTIVE_RANGE");
            var curve=new ArrayList<Band>();
            // EntityKineticBullet substitutes effective range for the first cutoff only.
            // DAMAGE already totals all pellets. TaCZ splits it when spawning the individual projectiles.
            for(var pair:(List<?>)property(cache,"DAMAGE")) {
                float until=curve.isEmpty()?effectiveRange:(float)read(pair,"getDistance");
                curve.add(new Band(until,(float)read(pair,"getDamage")*5));
            }
            var result=new FfaCalibration((String)read(index,"getType"),baseRpm,rpm,pellets,multiplier,curve);
            return result.raw(10)>0?result:null;
        } catch(ReflectiveOperationException | LinkageError | RuntimeException unavailable) {
            return null;
        }
    }

    // Ordinary reload/bolt scripts are common. Reject explicit runtime property overrides without executing Lua.
    private static boolean dynamicProperties(Object script) throws ReflectiveOperationException {
        if(script==null) return false;
        var value=Class.forName("org.luaj.vm2.LuaValue");
        var key=value.getMethod("valueOf",String.class).invoke(null,"modify_property");
        var hook=value.getMethod("rawget",value).invoke(script,key);
        return (boolean)value.getMethod("isfunction").invoke(hook);
    }

    private static Object property(Object cache,String name) throws ReflectiveOperationException {
        var key=Class.forName(TACZ+"api.GunProperties").getField(name).get(null);
        return cache.getClass().getMethod("getCache",Class.forName(TACZ+"api.GunProperty")).invoke(cache,key);
    }

    private static Object read(Object source,String method) throws ReflectiveOperationException {
        return source.getClass().getMethod(method).invoke(source);
    }
}
