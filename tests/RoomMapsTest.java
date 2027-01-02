package io.github.scsowo.pixelstrike.client;

import net.minecraft.nbt.*;

public class RoomMapsTest {
    public static void main(String[] args) {
        var menu=new CompoundTag();
        var rows=new ListTag();
        for(int slot:new int[]{1,3,4,5,7,8}) {
            var row=new CompoundTag();
            row.putInt("slot",slot);
            rows.add(row);
        }
        menu.putInt("slot",3);
        assert RoomMaps.index(rows,menu,0)==1;
        menu.putInt("matchMap",4);
        assert RoomMaps.index(rows,menu,0)==2;
        assert RoomMaps.index(rows,menu,7)==4;
        assert RoomMaps.index(rows,menu,6)==2;
        rows.remove(2);
        assert RoomMaps.index(rows,menu,4)==0;
        verifyModeFilter();
        verifyGrid(new RoomMaps.Grid(32,110,263));
        for(int count:new int[]{0,1,2,3,4,5,6,7,8,9,10,12,13,17,28,32,65}) {
            verifyGrid(new RoomMaps.Grid(count,110,294));
            verifyGrid(new RoomMaps.Grid(count,81,263));
        }
        System.out.println("Host selection, rule drawer grid and scroll hit tests passed");
    }

    private static void verifyModeFilter() {
        var options=new ListTag();
        for(String id:new String[]{"competitive","casual","ffa"}) {
            var option=new CompoundTag();
            option.putString("id",id);
            option.putBoolean("enabled",true);
            options.add(option);
        }
        var rows=new ListTag();
        var bounds=new CompoundTag();
        bounds.putInt("slot",7);
        bounds.putBoolean("ffaOnly",true);
        rows.add(bounds);
        assert RoomMaps.visible(rows,"casual").isEmpty();
        assert !RoomMaps.permitted(options.getCompound(0),rows);
        assert RoomMaps.preset(options,rows,"competitive").equals("ffa");
        options.getCompound(2).putBoolean("enabled",false);
        assert RoomMaps.preset(options,rows,"ffa").isEmpty();
        options.getCompound(2).putBoolean("enabled",true);

        var full=new CompoundTag();
        full.putInt("slot",28);
        rows.add(full);
        var filtered=RoomMaps.visible(rows,"competitive");
        assert filtered.size()==1 && filtered.getCompound(0).getInt("slot")==28;
        assert RoomMaps.visible(rows,"casual").equals(filtered);
        assert RoomMaps.preset(options,rows,"casual").equals("casual");
        assert RoomMaps.preset(options,rows,"ffa").equals("ffa");
        var ffa=RoomMaps.visible(rows,"ffa");
        assert ffa.size()==2 && ffa.getCompound(0).equals(bounds);
        assert RoomMaps.index(ffa,new CompoundTag(),28)==1;
        assert RoomMaps.index(filtered,new CompoundTag(),28)==0;
        assert !full.contains("ffaOnly");
        full.putBoolean("defusalOnly",true);
        assert RoomMaps.visible(rows,"ffa").size()==1;
        rows.remove(0);
        assert !RoomMaps.permitted(options.getCompound(2),rows);
        assert RoomMaps.preset(options,rows,"ffa").equals("competitive");
    }

    private static void verifyGrid(RoomMaps.Grid grid) {
        assert grid.at(RoomMaps.Grid.LEFT-1,grid.top(),0)==-1;
        assert grid.at(RoomMaps.Grid.RIGHT,grid.top(),0)==-1;
        assert grid.at(RoomMaps.Grid.LEFT,grid.bottom(),grid.maxScroll())==-1;
        if(grid.count()==0) assert grid.at(RoomMaps.Grid.LEFT,grid.top(),0)==-1;
        if(grid.count()<=8) assert grid.maxScroll()==0;
        assert grid.end(grid.maxScroll())==grid.count();
        for(int scroll=0;scroll<=grid.maxScroll() && grid.count()>0;scroll++) {
            assert grid.first(scroll)==grid.at(RoomMaps.Grid.LEFT,grid.top(),scroll);
            assert grid.visibleFocus(-1,scroll)==grid.first(scroll);
            assert grid.visibleFocus(grid.count(),scroll)==grid.end(scroll)-1;
            for(int i=grid.first(scroll);i<grid.end(scroll);i++) assert grid.visibleFocus(i,scroll)==i;
        }
        for(int i=0;i<grid.count();i++) {
            for(int start:new int[]{0,grid.maxScroll()}) {
                int row=grid.reveal(i,start);
                int x=grid.left(i),y=grid.y(i,row);
                assert row>=0 && row<=grid.maxScroll();
                assert x>=RoomMaps.Grid.LEFT && x+grid.width()<=RoomMaps.Grid.RIGHT;
                assert y>=grid.top() && y+grid.height()<=grid.bottom();
                assert grid.at(x,y,row)==i;
                assert grid.at(x+grid.width()-.5,y+grid.height()-.5,row)==i;
                assert grid.at(x+grid.width(),y,row)==-1;
                assert grid.at(x,y+grid.height(),row)==-1;
            }
        }
    }
}
