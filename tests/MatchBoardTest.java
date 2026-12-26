package io.github.scsowo.pixelstrike.network;

import io.netty.buffer.Unpooled;
import java.util.*;
import net.minecraft.network.FriendlyByteBuf;

public class MatchBoardTest {
    private static void checkOvertime(FriendlyByteBuf b,MatchBoard board) {
        b.clear();
        board.write(b);
        var old=new FriendlyByteBuf(b.duplicate());
        // Reproduce the legacy reader including its strict history bound and two optional fields.
        int ct=old.readVarInt(),t=old.readVarInt(),seconds=old.readVarInt();
        boolean result=old.readBoolean(),planted=old.readBoolean(),solo=old.readBoolean();
        String history=old.readUtf(25);
        var rows=old.readList(buf->new MatchBoard.Row(buf.readUUID(),buf.readUtf(),buf.readBoolean(),
                buf.readBoolean(),buf.readVarInt(),buf.readVarInt(),buf.readVarInt(),buf.readVarInt(),buf.readVarInt()));
        assert ct==board.ct() && t==board.t() && seconds==board.seconds();
        assert result==board.result() && planted==board.planted() && solo==board.solo();
        assert history.equals(board.history().substring(0,Math.min(25,board.history().length())));
        assert rows.equals(board.rows());
        assert old.readUnsignedByte()==board.surrenderedBy() && old.readBoolean()==board.switched();
        assert MatchBoard.read(b).equals(board) && !b.isReadable();
    }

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
            String history="TC".repeat(12)+"DBHTTC";
            for(int round=24;round<=30;round++) {
                var board=new MatchBoard(round/2,round-round/2,7,true,false,false,history.substring(0,round),rows);
                assert board.overtime();
                checkOvertime(b,board);
            }
            checkOvertime(b,new MatchBoard(15,12,7,true,false,false,history.substring(0,27),rows,1,true));
            checkOvertime(b,new MatchBoard(13,15,7,true,false,false,history.substring(0,28),rows,2,false));
            // A 13-12 packet without the extension is an old completed match.
            var legacy=new MatchBoard(13,12,7,true,false,false,history.substring(0,25),rows,0,false,false);
            legacy.write(b);
            assert MatchBoard.read(b).equals(legacy) && !b.isReadable();
            var solo=new MatchBoard(13,12,7,true,false,true,history.substring(0,25),rows);
            assert !solo.overtime();
            solo.write(b);
            assert MatchBoard.read(b).equals(solo) && !b.isReadable();
        } finally {
            b.release();
        }
    }
}
