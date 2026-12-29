package io.github.scsowo.pixelstrike.client;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import java.util.*;

/** One row per shop key. Faction filters describe the registration, not a player's eligibility. */
final class GunAdminList {
    static final int ROWS=8;
    record Gun(CompoundTag data,ItemStack stack,String name) {
        static Gun from(CompoundTag data) {
            var stack=ItemStack.of(data.getCompound("stack"));
            return new Gun(data,stack,stack.getHoverName().getString());
        }
        String key() {return data.getString("key");}
        String group() {return data.getString("group");}
        String team() {return data.getString("team");}
        boolean matches(String query) {
            if(query.isEmpty()) return true;
            String id=key().contains(":")?key():"tacz:"+key();
            return normalize(name).contains(query) || normalize(id).contains(query);
        }
    }
    private List<Gun> all=List.of();
    private final List<Gun> shown=new ArrayList<>();
    private String group="",team="*",query="";
    private int page;

    int total() {return all.size();}
    int size() {return shown.size();}
    int page() {return page;}
    int last() {return Math.max(0,(size()-1)/ROWS);}
    void page(int next) {page=Math.max(0,Math.min(last(),next));}
    String group() {return group;}
    String team() {return team;}
    String query() {return query;}
    boolean filtered() {return !group.isEmpty() || !team.equals("*") || !query.isEmpty();}
    Gun row(int row) {
        int i=page*ROWS+row;
        return i<size()?shown.get(i):null;
    }
    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replace(" ","").replace("-","").replace("_","");
    }
    void filter(String group,String team,String search) {
        this.group=group;
        this.team=team;
        query=search;
        page=0;
        refresh();
    }
    private void refresh() {
        shown.clear();
        String needle=normalize(query);
        for(var gun:all) if((group.isEmpty() || gun.group().equals(group))
                && (team.equals("*") || gun.team().equals(team)) && gun.matches(needle)) shown.add(gun);
        page(page);
    }
    // Keep the current view on removal. Reveal a saved gun even if its new team changed.
    void accept(List<Gun> guns,String focus) {
        all=guns;
        refresh();
        if(focus.isEmpty()) return;
        for(var gun:all) if(gun.key().equals(focus)) {
            if(!group.isEmpty() && !group.equals(gun.group())) group="";
            if(!team.equals("*") && !team.equals(gun.team())) team="*";
            if(!gun.matches(normalize(query))) query="";
            refresh();
            page=shown.indexOf(gun)/ROWS;
            return;
        }
    }
}
