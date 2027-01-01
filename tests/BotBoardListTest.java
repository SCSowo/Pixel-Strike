package io.github.scsowo.pixelstrike.client;

import java.util.ArrayList;
import java.util.List;

import static io.github.scsowo.pixelstrike.client.BotBoardList.*;
import static io.github.scsowo.pixelstrike.client.EquipmentAdminList.*;

public class BotBoardListTest {
    private static Gun gun(int i,String team,boolean ct,boolean t) {
        var entry=new Entry("addon:gun_"+i,"Gun "+i,"addon:gun_"+i,false,null,300+i);
        return new Gun(entry,team,ct,t);
    }

    public static void main(String[] args) {
        var list=new BotBoardList();
        var ct=list.columns.get(0);
        var ctChosen=list.columns.get(1);
        var t=list.columns.get(2);
        var tChosen=list.columns.get(3);
        assert ct.ct && !ct.selected && ctChosen.ct && ctChosen.selected;
        assert !t.ct && !t.selected && !tChosen.ct && tChosen.selected;
        list.accept(List.of(gun(1,"CT",true,true),gun(2,"T",true,false),gun(3,"",false,true)));
        assert ct.size()==1 && ct.row(0).name().equals("Gun 3");
        assert ctChosen.size()==1 && ctChosen.row(0).name().equals("Gun 1");
        assert t.size()==1 && t.row(0).name().equals("Gun 2");
        assert tChosen.size()==1 && tChosen.row(0)==ct.row(0);
        list.filter("ADDON:GUN-3");
        assert ct.size()==1 && tChosen.size()==1 && ctChosen.size()==0 && t.size()==0;
        assert ctChosen.total()==1 && t.total()==1;
        list.accept(List.of(gun(1,"CT",true,false),gun(2,"T",false,false),gun(3,"",true,true)));
        assert list.query().equals("ADDON:GUN-3") && ct.size()==0;
        assert ctChosen.size()==1 && ctChosen.total()==2 && ctChosen.row(0)==tChosen.row(0);

        var guns=new ArrayList<Gun>();
        for(int i=0;i<36;i++) guns.add(gun(i,"",i%2==0,i%2==1));
        list.filter("");
        list.accept(guns);
        int offset=1;
        for(var col:list.columns) col.scrollTo(offset++);
        list.accept(guns);
        assert ct.row(0).name().equals("Gun 3") && ctChosen.row(0).name().equals("Gun 4");
        assert t.row(0).name().equals("Gun 6") && tChosen.row(0).name().equals("Gun 9");
        t.scrollTo(999);
        assert t.offset()==18-ROWS && t.row(ROWS-1).name().equals("Gun 34");
        assert t.row(-1)==null && t.row(ROWS)==null;
        guns.set(34,gun(34,"",true,true));
        list.accept(guns);
        assert t.offset()==17-ROWS && tChosen.offset()==4 && ctChosen.offset()==2 && ct.offset()==1;
        list.filter("Gun 0");
        for(var col:list.columns) assert col.offset()==0;
        assert ctChosen.row(0).price()==300 && t.size()==1;
        list.accept(List.of());
        for(var col:list.columns) assert col.size()==0 && col.total()==0 && col.last()==0 && col.row(0)==null;
    }
}
