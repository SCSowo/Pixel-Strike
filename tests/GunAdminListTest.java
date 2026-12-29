package io.github.scsowo.pixelstrike.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;

public final class GunAdminListTest {
    private static GunAdminList.Gun gun(String key,String name,String group,String team) {
        var n=new CompoundTag();
        n.putString("key",key);
        n.putString("group",group);
        n.putString("team",team);
        return new GunAdminList.Gun(n,null,name);
    }

    public static void main(String[] args) {
        var list=new GunAdminList();
        var guns=new ArrayList<GunAdminList.Gun>();
        for(int i=0;i<61;i++) guns.add(gun("pack:r"+i,"步枪 "+i,"rifles",i%2==0?"T":"CT"));
        guns.add(gun("glock_17","Glock-17","pistols",""));
        var m4=gun("pixelstrike:m4a1_s","M4A1-S","rifles","CT");
        guns.add(m4);
        list.accept(guns,"");
        assert list.total()==63 && list.size()==63 && list.last()==7 && !list.filtered();
        list.page(100);
        assert list.page()==7 && list.row(6)==m4 && list.row(7)==null;
        list.filter("","*","M4a1s");
        assert list.page()==0 && list.size()==1 && list.row(0)==m4;
        list.filter("","*","tacz:glock_17");
        assert list.size()==1 && list.row(0).key().equals("glock_17");
        list.filter("","*","步枪 12");
        assert list.size()==1 && list.row(0).key().equals("pack:r12");
        list.filter("rifles","T","");
        assert list.size()==31 && list.last()==3;
        list.filter("","CT","");
        assert list.size()==31;
        list.filter("","","");
        assert list.size()==1 && list.row(0).group().equals("pistols");
        list.filter("rifles","CT","m4");
        var updated=gun(m4.key(),m4.name(),"rifles","T");
        guns.set(62,updated);
        list.accept(guns,m4.key());
        assert list.group().equals("rifles") && list.team().equals("*") && list.query().equals("m4");
        assert list.row(0)==updated;
        list.accept(guns,"glock_17");
        assert !list.filtered() && list.page()==7;
        list.accept(guns.subList(0,56),"");
        assert list.page()==6 && list.row(7)==guns.get(55);
        list.accept(List.of(),"");
        assert list.page()==0 && list.last()==0 && list.size()==0 && list.row(0)==null;
        System.out.println("Admin catalog search, filters, paging and refresh passed");
    }
}
