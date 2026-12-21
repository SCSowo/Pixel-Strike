package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.network.MatchBoard.Row;
import java.util.UUID;
import static io.github.scsowo.pixelstrike.client.MatchOutline.*;

public class MatchOutlineTest {
    private static Row row(int id,boolean attacker,boolean alive) {
        return new Row(new UUID(0,id),"Player "+id,attacker,alive,0,0,0,0,0);
    }

    public static void main(String[] args) {
        var t=row(1,true,true);
        var ct=row(2,false,true);
        var teammate=row(3,true,true);
        assert VANILLA.visible==null && !HIDDEN.visible;
        assert ATTACK.visible && ATTACK.rgb==0xff9bbf;
        assert DEFEND.visible && DEFEND.rgb==0x9cddff;
        assert resolve(null,t,true,false)==ATTACK;
        assert resolve(null,ct,true,false)==DEFEND;
        assert resolve(null,t,false,false)==VANILLA;
        assert resolve(t,null,false,false)==VANILLA;
        assert resolve(null,null,true,false)==VANILLA;
        assert resolve(t,teammate,false,false)==ATTACK;
        assert resolve(t,ct,false,false)==HIDDEN;
        assert resolve(ct,t,false,false)==HIDDEN;
        assert resolve(t,row(1,true,true),false,false)==HIDDEN;
        assert resolve(t,teammate,false,true)==HIDDEN;
        assert resolve(null,ct,true,true)==HIDDEN;
        assert resolve(null,row(3,true,false),true,false)==HIDDEN;
        var eliminated=row(1,true,false);
        assert resolve(eliminated,teammate,false,false)==ATTACK;
        assert resolve(eliminated,ct,true,false)==HIDDEN;
        // Same UUIDs after switching sides.
        var switched=row(1,false,true);
        assert resolve(switched,row(3,false,true),false,false)==DEFEND;
        assert resolve(switched,row(2,true,true),false,false)==HIDDEN;
        assert resolve(null,row(2,true,true),true,false)==ATTACK;
        System.out.println("Match outline rules passed");
    }
}
