package io.github.scsowo.pixelstrike.client;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;

/** Local highlight is separate from both the server's map and a confirmed vote. */
final class RoomMaps {
    private RoomMaps() {}

    static net.minecraft.network.chat.MutableComponent goal(CompoundTag menu) {
        return Component.translatableWithFallback("pixelstrike.vote.goal","%s 票开赛",menu.getInt("voteNeed"));
    }

    static int index(ListTag rows,CompoundTag menu,int selected) {
        int best=0,score=-1,mine=-1;
        for(int i=0;i<rows.size();i++) {
            int slot=rows.getCompound(i).getInt("slot");
            if(slot==selected) return i;
            if(slot==menu.getInt("voteMine")) mine=i;
            int rank=menu.getInt("votes"+slot)*2+(slot==menu.getInt("slot")?1:0);
            if(rank>score) {
                best=i;
                score=rank;
            }
        }
        return mine>=0?mine:best;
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
