package io.github.scsowo.pixelstrike.client;

import java.util.ArrayList;
import java.util.List;
import static io.github.scsowo.pixelstrike.client.EquipmentAdminList.*;

public final class EquipmentAdminListTest {
    private static Entry entry(int i,boolean enabled) {
        return new Entry("key"+i,"设计 "+i,"pack:skin_"+i+"  #"+(300+i),enabled,null,0);
    }

    private static void botPool() {
        var list=new EquipmentAdminList();
        var weapons=new ArrayList<Entry>();
        for(int i=0;i<23;i++)
            weapons.add(new Entry("ps:rifle_"+i,"Rifle "+i,"ps:rifle_"+i,i%2==0,null,1000+100*i));
        list.accept(weapons,"");
        list.filter("PS:RIFLE-",true);
        list.turn(1);
        var old=list.row(1);
        assert old.key().equals("ps:rifle_16") && old.price()==2600;
        weapons.set(16,new Entry(old.key(),old.name(),old.detail(),false,null,old.price()));
        list.accept(weapons,"");
        assert list.page()==1 && list.onlyAllowed() && list.query().equals("PS:RIFLE-");
        assert list.size()==11 && list.row(1).key().equals("ps:rifle_18");
        list.filter("Rifle 16",false);
        assert list.size()==1 && !list.row(0).allowed() && list.row(0).price()==2600;
    }

    public static void main(String[] args) {
        botPool();
        var list=new EquipmentAdminList();
        var guns=new ArrayList<Entry>();
        for(int i=0;i<15;i++) guns.add(entry(i,i%2==0));
        list.accept(guns,"");
        assert list.total()==15 && list.count()==8 && list.last()==2;
        list.filter("",true);
        list.turn(1);
        assert list.page()==1 && list.row(0)==guns.get(14) && list.row(1)==null;
        guns.set(14,entry(14,false));
        list.accept(guns,"");
        assert list.onlyAllowed() && list.page()==0 && list.size()==7;
        list.filter("PACK:SKIN-1",false);
        assert list.size()==6 && list.row(1)==guns.get(10);
        list.filter("设计 14",true);
        assert list.preview()==null && list.last()==0;
        guns.set(14,entry(14,true));
        list.accept(guns,"");
        assert list.size()==1 && list.preview()==guns.get(14);

        var knives=new ArrayList<Entry>();
        knives.add(new Entry("reset","默认刀","minecraft:iron_sword",false,null,0));
        for(int i=1;i<=96;i++) knives.add(entry(i,false));
        list.filter("",false);
        list.accept(knives,"");
        assert list.preview().standard() && list.last()==13;
        list.turn(50);
        list.select(5);
        assert list.page()==13 && list.preview()==knives.get(96);
        knives.remove(96);
        list.accept(knives,"");
        assert list.page()==13 && list.preview()==knives.get(95);
        list.filter("#301",false);
        list.accept(knives,"key1");
        assert list.size()==1 && list.preview()==knives.get(1);
        list.accept(knives,"key94");
        assert list.query().isEmpty() && list.page()==13 && list.preview()==knives.get(94);
        list.accept(List.of(),"");
        assert list.page()==0 && list.preview()==null;
        System.out.println("Equipment search, saved filters, knife previews and paging passed");
    }
}
