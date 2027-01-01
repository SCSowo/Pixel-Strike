package io.github.scsowo.pixelstrike.demo;

import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Server-side TaCZ presets. Only identifiers and bounded settings cross the template boundary. */
final class GunBuild {
    private GunBuild() {}
    private static final String TACZ="com.tacz.guns.";
    private static final String[] SLOTS={"SCOPE","MUZZLE","STOCK","GRIP","LASER","EXTENDED_MAG"};

    static CompoundTag capture(ItemStack held) {
        if(held.isEmpty() || !held.hasTag()) return null;
        try {
            // Do not deserialize the held attachment stacks, including their capabilities.
            var trial=new ItemStack(held.getItem());
            trial.getOrCreateTag().putString("GunId",held.getTag().getString("GunId"));
            return rebuild(trial,held.getTag(),true);
        } catch(ReflectiveOperationException | RuntimeException | LinkageError invalid) {
            return null;
        }
    }

    static boolean apply(ItemStack clean,CompoundTag build) {
        if(clean.isEmpty() || !clean.hasTag() || build==null) return false;
        try {
            var trial=clean.copy();
            var normalized=rebuild(trial,build,false);
            if(normalized==null || !normalized.equals(build)) return false;
            clean.setTag(trial.getTag());
            return true;
        } catch(ReflectiveOperationException | RuntimeException | LinkageError invalid) {
            return false;
        }
    }

    static int capacity(ItemStack gun) {
        if(gun.isEmpty() || !gun.hasTag()) return 0;
        try {
            if(!Class.forName(TACZ+"api.item.IGun").isInstance(gun.getItem())) return 0;
            var index=index("Gun",id(gun.getTag(),"GunId"));
            var data=index.getClass().getMethod("getGunData").invoke(index);
            int count=(int)Class.forName(TACZ+"util.AttachmentDataUtils")
                    .getMethod("getAmmoCountWithAttachment",ItemStack.class,Class.forName(TACZ+"resource.pojo.data.gun.GunData"))
                    .invoke(null,gun,data);
            return count>0 && count<=500?count:0;
        } catch(ReflectiveOperationException | RuntimeException | LinkageError invalid) {
            return 0;
        }
    }

    private static Object index(String kind,ResourceLocation id) throws ReflectiveOperationException {
        var api=Class.forName(TACZ+"api.TimelessAPI");
        return ((Optional<?>)api.getMethod("getCommon"+kind+"Index",ResourceLocation.class).invoke(null,id)).orElseThrow();
    }

    private static ResourceLocation id(CompoundTag tag,String key) {
        String text=tag.getString(key);
        var id=text.length()<=GunCatalog.MAX_KEY?ResourceLocation.tryParse(text):null;
        if(id==null || !id.toString().equals(text) || id.getPath().isEmpty() || id.getPath().startsWith("/")
                || id.getPath().contains("..")) throw new IllegalArgumentException(key);
        return id;
    }

    // Display and skin resources are client-only. Store canonical IDs, never display or skin NBT.
    private static void appearance(CompoundTag source,CompoundTag out,String skin) {
        if(source.contains(skin)) out.putString(skin,id(source,skin).toString());
        if(source.contains("LaserColor")) {
            int rgb=source.getInt("LaserColor");
            if(!source.contains("LaserColor",Tag.TAG_INT) || (rgb>>>24)!=0 && (rgb>>>24)!=255)
                throw new IllegalArgumentException("LaserColor");
            out.putInt("LaserColor",rgb);
        }
    }

    private static CompoundTag rebuild(ItemStack trial,CompoundTag source,boolean held) throws ReflectiveOperationException {
        var gun=Class.forName(TACZ+"api.item.IGun");
        var gunId=id(trial.getTag(),"GunId");
        if(!gun.isInstance(trial.getItem()) || CompetitiveGuns.isBuiltInRifle(gunId.toString())) return null;
        if(!source.isEmpty() && !gunId.toString().equals(source.getString("GunId"))) return null;
        index("Gun",gunId);
        var out=new CompoundTag();
        appearance(source,out,"GunDisplayId");
        trial.getTag().merge(out);
        var slots=Class.forName(TACZ+"api.item.attachment.AttachmentType");
        var adapter=source.getCompound("SlotAdapters");
        var adapters=new CompoundTag();
        for(String key:SLOTS) {
            var raw=held?"Attachment"+key:key;
            if(!source.contains(raw) && !adapter.contains(key)) continue;
            var slot=slots.getField(key).get(null);
            if(adapter.contains(key)) {
                var selected=id(adapter,key);
                var helper=Class.forName(TACZ+"util.SlotAdapterHelper");
                if(!(boolean)helper.getMethod("isSlotAdapterAvailable",ItemStack.class,slots,ResourceLocation.class)
                        .invoke(null,trial,slot,selected)) return null;
                helper.getMethod("setSlotAdapter",ItemStack.class,slots,ResourceLocation.class).invoke(null,trial,slot,selected);
                adapters.putString(key,selected.toString());
            }
            if(!source.contains(raw)) continue;
            var part=source.getCompound(raw);
            if(held) {
                // TaCZ writes an empty stack to a slot after removing the attachment.
                if("minecraft:air".equals(part.getString("id")) && part.getInt("Count")==0) continue;
                if(!"tacz:attachment".equals(part.getString("id")) || part.getInt("Count")!=1) return null;
                part=part.getCompound("tag");
            }
            var partId=id(part,"AttachmentId");
            var data=attachment(part,gunId,partId,(Enum<?>)slot);
            if(data==null || !(boolean)gun.getMethod("allowAttachmentType",ItemStack.class,slots)
                    .invoke(trial.getItem(),trial,slot)) return null;
            var item=new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse("tacz:attachment")).orElseThrow());
            item.setTag(data.copy());
            // installAttachment enforces the pack's allow-list, but silently ignores a rejection.
            gun.getMethod("installAttachment",ItemStack.class,ItemStack.class).invoke(trial.getItem(),trial,item);
            if(!partId.equals(gun.getMethod("getAttachmentId",ItemStack.class,slots).invoke(trial.getItem(),trial,slot)))
                return null;
            out.put(key,data);
        }
        if(!adapters.isEmpty()) out.put("SlotAdapters",adapters);
        if(!out.isEmpty()) out.putString("GunId",gunId.toString());
        return out;
    }

    private static CompoundTag attachment(CompoundTag part,ResourceLocation gunId,ResourceLocation partId,
                                          Enum<?> slot) throws ReflectiveOperationException {
        var index=index("Attachment",partId);
        if(index.getClass().getMethod("getType").invoke(index)!=slot) return null;
        var data=new CompoundTag();
        data.putString("AttachmentId",partId.toString());
        appearance(part,data,"Skin");
        if(part.contains("ZoomNumber")) {
            int zoom=part.getInt("ZoomNumber");
            if(!slot.name().equals("SCOPE") || !part.contains("ZoomNumber",Tag.TAG_INT) || zoom<0 || zoom>15) return null;
            data.putInt("ZoomNumber",zoom);
        }
        // TaCZ 1.2. A pack downgrade must not turn a virtual factory part into a physical one.
        if(part.contains("Variant")) {
            var variant=id(part,"Variant");
            var rule=index("AttachmentVariant",variant);
            if(!(boolean)rule.getClass().getMethod("appliesTo",ResourceLocation.class).invoke(rule,partId)) return null;
            data.putString("Variant",variant.toString());
        }
        if(part.getBoolean("VirtualOemAttachment")) {
            var oem=Class.forName(TACZ+"util.VirtualOemAttachment");
            if(!(boolean)oem.getMethod("isAllowedVirtualOem",ResourceLocation.class,ResourceLocation.class,slot.getDeclaringClass())
                    .invoke(null,gunId,partId,slot)) return null;
            data.putBoolean("VirtualOemAttachment",true);
        }
        return data;
    }
}
