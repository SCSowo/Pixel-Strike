package io.github.scsowo.pixelstrike.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Read the same diagrams as TaCZ's refit screen, without borrowing its live main-hand cache. */
final class TaczRefit {
    static final String LABEL="gui.tacz.gun_refit.property_diagrams.";
    private static final String TACZ="com.tacz.guns.";
    record Stat(String key,String value,double fraction) {}

    private TaczRefit() {}

    static List<Stat> read(ItemStack template) {
        var rows=new ArrayList<Stat>();
        if(!template.hasTag()) return rows;
        try {
            var stack=template.copy();
            var id=ResourceLocation.tryParse(stack.getTag().getString("GunId"));
            if(id==null) return rows;
            var api=Class.forName(TACZ+"api.TimelessAPI");
            var entry=(Optional<?>)api.getMethod("getCommonGunIndex",ResourceLocation.class).invoke(null,id);
            if(entry.isEmpty()) return rows;
            var index=entry.get();
            var data=index.getClass().getMethod("getGunData").invoke(index);
            var gunData=Class.forName(TACZ+"resource.pojo.data.gun.GunData");
            float sprint=(float)gunData.getMethod("getSprintTime").invoke(data);
            rows.add(new Stat(LABEL+"sprint_time",String.format(Locale.ROOT,"%.2fs",sprint),sprint/.5));

            var properties=Class.forName(TACZ+"resource.modifier.AttachmentCacheProperty");
            var cache=properties.getConstructor().newInstance();
            properties.getMethod("eval",ItemStack.class,gunData).invoke(cache,stack,data);
            var manager=Class.forName(TACZ+"resource.modifier.AttachmentPropertyManager");
            var modifiers=(Map<?,?>)manager.getMethod("getModifiers").invoke(null);
            var modifier=Class.forName(TACZ+"api.modifier.IAttachmentModifier");
            var diagrams=modifier.getMethod("getPropertyDiagramsData",ItemStack.class,gunData,properties);
            var diagram=Class.forName(TACZ+"api.modifier.IAttachmentModifier$DiagramsData");
            var title=diagram.getMethod("titleKey");
            var value=diagram.getMethod("defaultString");
            var base=diagram.getMethod("defaultPercent");
            var change=diagram.getMethod("modifierPercent");
            for(var source:modifiers.values()) {
                try {
                    for(var row:(List<?>)diagrams.invoke(source,stack,data,cache)) {
                        // The plain string already includes attachments. Red/green is reserved for FFA.
                        String key=(String)title.invoke(row),number=(String)value.invoke(row);
                        double fraction=(double)base.invoke(row)+(double)change.invoke(row);
                        if(key!=null && number!=null && Double.isFinite(fraction))
                            rows.add(new Stat(key,number,fraction));
                    }
                } catch(ReflectiveOperationException | RuntimeException | LinkageError unsupported) {
                    // An optional modifier can omit its own chart without hiding the other rows.
                }
            }
        } catch(ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            // An older TaCZ may not expose the diagrams. Server-calibrated rows still work.
        }
        return rows;
    }
}
