package io.github.scsowo.pixelstrike.network;

import io.netty.buffer.Unpooled;
import java.util.*;
import net.minecraft.network.FriendlyByteBuf;

public class MatchBoardTest {
    public static void main(String[] args) {
        var b=new FriendlyByteBuf(Unpooled.buffer());
        try {
            var row=new MatchBoard.Row(UUID.randomUUID(),"Pixel",true,false,3,1,2,345,1);
            var rows=List.of(row);
            var original=new MatchBoard(3,9,7,true,false,false,"C".repeat(3)+"T".repeat(9),rows);
            original.write(b);
            int size=b.readableBytes();
            assert MatchBoard.read(b).equals(original) && !b.isReadable();
            for(int team:new int[]{1,2}) for(boolean switched:new boolean[]{false,true}) {
                var board=new MatchBoard(3,9,7,true,false,false,original.history(),rows,team,switched);
                board.write(b);
                assert b.readableBytes()==size+2;
                assert MatchBoard.read(b).equals(board) && !b.isReadable();
            }
            MatchBoard.EMPTY.write(b);
            assert MatchBoard.read(b).equals(MatchBoard.EMPTY) && !b.isReadable();
        } finally {
            b.release();
        }
    }
}
