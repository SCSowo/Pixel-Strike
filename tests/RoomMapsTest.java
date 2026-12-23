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
        menu.putInt("votes8",2);
        assert RoomMaps.index(rows,menu,0)==5;
        menu.putInt("voteMine",4);
        assert RoomMaps.index(rows,menu,0)==2;
        assert RoomMaps.index(rows,menu,7)==4;
        assert RoomMaps.index(rows,menu,6)==2;
        rows.remove(2);
        assert RoomMaps.index(rows,menu,4)==4;
    }
}
