package io.github.scsowo.pixelstrike.demo;

public class KitRulesTest {
    public static void main(String[] args) {
        var vest=new KitRules.Armor();
        assert vest.price(false)==650 && vest.price(true)==1000;
        vest.equip(false);
        assert vest.price(true)==350 && vest.price(false)==0;
        assert vest.absorb(10,true)==10 && vest.points==100;
        vest.equip(true);
        assert vest.price(true)==0 && vest.absorb(10,true)<10 && vest.points<100;
        assert vest.price(true)==650;
        vest.absorb(200,false);
        assert vest.points==0 && !vest.helmet;
        var supply=KitRules.supply("tacz:glock_17");
        assert supply.reserve()==60 && supply.remaining(60,59)==59;
        assert supply.remaining(59,59)==59 && supply.remaining(59,60)==59;
        assert supply.remaining(59,39)==39 && supply.remaining(2,-1)==0;
        assert supply.remaining(20,0)==0;
        assert KitRules.supply("other:unlisted")==null;
        System.out.println("Kit rules passed");
    }
}
