package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.UtilityItem;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.*;

/** A catalog item when available, or a small profile for legacy packets and missing gun packs. */
record WeaponIcon(ItemStack item,String key) {
    static WeaponIcon read(CompoundTag tag,String prefix,String weapon) {
        String key=weapon.substring(weapon.indexOf(':')+1).toLowerCase(Locale.ROOT).replace(' ','_');
        ItemStack item=tag.contains(prefix+"icon")?ItemStack.of(tag.getCompound(prefix+"icon")):ItemStack.EMPTY;
        if(item.isEmpty()) {
            for(var kind:UtilityItem.Kind.values()) if(kind.key.equals(key)) item=kind.stack();
            if(item.isEmpty()) item=switch(key) {
                case "knife","iron_sword" -> new ItemStack(Items.IRON_SWORD);
                case "shears" -> new ItemStack(Items.SHEARS);
                case "c4" -> new ItemStack(Items.REDSTONE_BLOCK);
                case "explosion" -> new ItemStack(Items.TNT);
                case "fall","fallingblock","anvil" -> new ItemStack(Items.ANVIL);
                case "infire","onfire","lava" -> new ItemStack(Items.FIRE_CHARGE);
                case "arrow" -> new ItemStack(Items.BOW);
                case "empty","player","mob","generic","" -> new ItemStack(Items.BONE);
                default -> ItemStack.EMPTY;
            };
        }
        return new WeaponIcon(item,key);
    }

    void draw(GuiGraphics g,int cx,int cy,boolean reverse) {
        if(!item.isEmpty()) {
            g.renderItem(item,cx-8,cy-8);
            return;
        }
        var pose=g.pose();
        pose.pushPose();
        pose.translate(cx,cy,0);
        profile(new Profile(g,reverse));
        pose.popPose();
    }

    // Mirroring the pose also reverses winding and culls the GUI quads.
    private record Profile(GuiGraphics g,boolean reverse) {
        void fill(int x,int y,int right,int bottom) {
            g.fill(reverse?-right:x,y,reverse?-x:right,bottom,UiStyle.WHITE);
        }
    }

    private void profile(Profile shape) {
        switch(key) {
            case "glock_17","deagle","m1911","cz75","pistol" -> {
                shape.fill(-8,-4,9,0);
                shape.fill(-8,-5,-6,-4);
                shape.fill(-7,0,-3,4);
                shape.fill(-8,3,-4,6);
                shape.fill(-3,2,1,3);
                shape.fill(0,0,1,2);
            }
            case "ai_awp","awp","sniper" -> {
                shape.fill(-14,-1,7,2);
                shape.fill(-14,2,-8,4);
                shape.fill(-3,2,1,5);
                shape.fill(7,0,15,1);
                shape.fill(12,-1,15,2);
                shape.fill(-5,-5,5,-3);
                shape.fill(-2,-3,1,-1);
                shape.fill(3,-6,6,-2);
            }
            case "ump45","hk_mp5a5","mp5","p90","smg" -> {
                shape.fill(-12,-2,9,1);
                shape.fill(-12,1,-10,4);
                shape.fill(-6,-4,6,-2);
                shape.fill(-5,1,-2,5);
                shape.fill(2,1,5,6);
                shape.fill(9,-1,12,1);
            }
            default -> {
                shape.fill(-14,-1,-7,3);
                shape.fill(-14,3,-12,4);
                shape.fill(-7,-2,8,1);
                shape.fill(-6,1,-3,5);
                shape.fill(8,-1,14,0);
                shape.fill(11,-3,12,-1);
                if(key.equals("ak47") || key.equals("ak_47")) {
                    shape.fill(-1,1,3,4);
                    shape.fill(1,4,5,6);
                    shape.fill(-6,-3,0,-2);
                } else {
                    shape.fill(-1,1,3,5);
                    shape.fill(-6,-4,0,-2);
                    shape.fill(12,-2,15,1);
                }
            }
        }
    }
}
