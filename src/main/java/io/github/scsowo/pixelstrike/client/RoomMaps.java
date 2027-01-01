package io.github.scsowo.pixelstrike.client;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;


/** The host drafts the match independently of the global map editor. */
final class RoomMaps {
    private RoomMaps() {}

    /** Keep the server directory intact so a local mode change can restore every slot. */
    static ListTag visible(ListTag rows,String preset) {
        if("ffa".equals(preset)) return rows;
        var result=new ListTag();
        if(preset.isEmpty()) return result;
        for(int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            if(!row.getBoolean("ffaOnly")) result.add(row);
        }
        return result;
    }

    static boolean permitted(CompoundTag option,ListTag rows) {
        if(!option.getBoolean("enabled")) return false;
        if("ffa".equals(option.getString("id")) || rows.isEmpty()) return true;
        for(int i=0;i<rows.size();i++) if(!rows.getCompound(i).getBoolean("ffaOnly")) return true;
        return false;
    }

    static String preset(ListTag options,ListTag rows,String preferred) {
        String fallback="";
        for(int i=0;i<options.size();i++) {
            var option=options.getCompound(i);
            if(!permitted(option,rows)) continue;
            String id=option.getString("id");
            if(id.equals(preferred)) return id;
            if(fallback.isEmpty()) fallback=id;
        }
        return fallback;
    }

    static int index(ListTag rows,CompoundTag menu,int selected) {
        int fallback=0;
        int slot=menu.getInt("matchMap");
        if(slot==0) slot=menu.getInt("slot");
        for(int i=0;i<rows.size();i++) {
            int id=rows.getCompound(i).getInt("slot");
            if(id==selected) return i;
            if(id==slot) fallback=i;
        }
        return fallback;
    }

    // Layout, hit tests and keyboard scrolling all use the same complete rows.
    record Grid(int count,int top,int bottom) {
        static final int LEFT=312, RIGHT=538, GAP=4;
        int columns() {return count<2?1:count<=4?2:count<=6 || count==9?3:4;}
        int rows() {return (count+columns()-1)/columns();}
        int visibleRows() {return Math.max(1,Math.min(3,rows()));}
        int maxScroll() {return Math.max(0,rows()-visibleRows());}
        int first(int scroll) {return scroll*columns();}
        int end(int scroll) {return Math.min(count,first(scroll+visibleRows()));}
        int visibleFocus(int index,int scroll) {
            return Math.min(end(scroll)-1,Math.max(first(scroll),index));
        }
        int width() {return (RIGHT-LEFT+GAP)/columns()-GAP;}
        int height() {return Math.min(112,(bottom-top+GAP)/visibleRows()-GAP);}
        int left(int index) {return LEFT+index%columns()*(width()+GAP);}
        int y(int index,int scroll) {return top+(index/columns()-scroll)*(height()+GAP);}
        int reveal(int index,int scroll) {
            int row=index/columns();
            return Math.max(0,Math.min(maxScroll(),Math.max(row-visibleRows()+1,Math.min(scroll,row))));
        }
        int at(double x,double y,int scroll) {
            if(x<LEFT || x>=RIGHT || y<top || y>=bottom) return -1;
            int col=(int)(x-LEFT)/(width()+GAP),row=(int)(y-top)/(height()+GAP);
            int index=(scroll+row)*columns()+col;
            if(col>=columns() || row>=visibleRows() || index>=count) return -1;
            return x<left(index)+width() && y<y(index,scroll)+height()?index:-1;
        }
    }
}
