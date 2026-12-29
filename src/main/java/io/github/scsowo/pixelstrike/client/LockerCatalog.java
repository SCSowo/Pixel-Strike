package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.Soundtrack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import java.util.*;

/** The server numbers T first. The locker displays CT on the left. */
final class LockerCatalog {
    static String team(int side) {return side==1?"CT":"T";}

    enum Kind {
        ALL("all","所有物品"),START("start","起始手枪"),PISTOL("pistols","其他手枪"),
        MID("smgs","中级"),RIFLE("rifles","步枪"),PRIMARY("primary","初始主武器"),
        KNIFE("knife","匕首"),MUSIC("album","音乐盒");
        final String key,caption;
        Kind(String key,String caption) {this.key=key;this.caption=caption;}
        String title(){return RoomChrome.text("locker."+key,caption).getString();}
        boolean gun(){return this==PISTOL || this==MID || this==RIFLE;}
        int group(){return this==RIFLE?2:this==MID?1:0;}
    }

    record Item(String key,Kind kind,CompoundTag data,ItemStack stack,Soundtrack song,String name) {
        static Item from(CompoundTag data,Kind kind) {
            var stack=ItemStack.of(data.getCompound("stack"));
            String name=stack.getHoverName().getString();
            return new Item(data.getString("key"),kind,data,stack,null,name);
        }
        boolean usable(int side) {
            String limit=data.getString("team");
            return limit.isEmpty() || limit.equals(team(side));
        }
        boolean starting(int side) {return data.getByte("start"+team(side))>0;}
        boolean matches(Kind filter,int side) {
            return switch(filter) {
                case ALL -> true;
                case START -> kind==Kind.PISTOL && starting(side);
                case PRIMARY -> (kind==Kind.RIFLE || kind==Kind.MID) && starting(side);
                default -> kind==filter && usable(side);
            };
        }
        int price(){return data.getInt("price");}
        String id(){return stack.getTag()==null?"":stack.getTag().getString("GunId");}
        String subhead(){
            if(song!=null) return songTitle(song);
            return kind.gun()?"$"+price():kind.title();
        }
        String fullName(){return song==null?name:UiStyle.music(song).getString();}
        private static String songTitle(Soundtrack song) {
            String title=UiStyle.music(song).getString();
            int index=title.indexOf(" - ");
            return index<0?title:title.substring(index+3);
        }
    }

    final List<Item> items=new ArrayList<>();
    private final Item[][] slots=new Item[2][15];
    private final Item[] primary=new Item[2],pistol=new Item[2],knife=new Item[2];
    private Soundtrack music;

    LockerCatalog(CompoundTag data) {
        music(data);
        for(var song:Soundtrack.choices(data)) items.add(new Item(song.id,Kind.MUSIC,new CompoundTag(),
                ItemStack.EMPTY,song,ArenaScreen.tr("musicKit").getString()));
        for(var row:data.getList("items",Tag.TAG_COMPOUND)) {
            var tag=(CompoundTag)row;
            Kind kind=switch(tag.getString("group")){
                case "pistols" -> Kind.PISTOL;
                case "smgs" -> Kind.MID;
                case "rifles" -> Kind.RIFLE;
                default -> null;
            };
            if(kind==null) continue;
            var item=Item.from(tag,kind);
            items.add(item);
            for(int side=0;side<2;side++) {
                int slot=tag.getByte(team(side))-1;
                if(slot>=0 && slot<5) slots[side][kind.group()*5+slot]=item;
                if(tag.getByte("start"+team(side))==2) {
                    if(kind==Kind.PISTOL) pistol[side]=item;
                    else primary[side]=item;
                }
            }
        }
        for(var row:data.getList("knives",Tag.TAG_COMPOUND)){
            var item=Item.from((CompoundTag)row,Kind.KNIFE);
            items.add(item);
            for(int side=0;side<2;side++) if(knife[side]==null || item.key.equals(data.getString("knife"+team(side))))
                knife[side]=item;
        }
    }
    void music(CompoundTag n) {music=Soundtrack.read(n);}
    Item equipped(int side,Kind k,int slot) {
        return switch(k) {
            case KNIFE -> knife[side];
            case MUSIC -> items.stream().filter(it->it.song==music).findFirst().orElse(null);
            case START -> pistol[side];
            case PRIMARY -> primary[side];
            default -> slots[side][k.group()*5+slot];
        };
    }
    boolean worn(Item item,int side) {
        if(!item.kind.gun()) return item==equipped(side,item.kind,0);
        return item.data.getByte(team(side))>0 || primary[side]==item || pistol[side]==item;
    }
}
