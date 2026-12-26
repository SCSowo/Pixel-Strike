package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import io.github.scsowo.pixelstrike.demo.BotTactics.*;
import io.github.scsowo.pixelstrike.demo.BotMarket.*;
import io.github.scsowo.pixelstrike.demo.UtilityItem.Kind;

public class BotMarketTest {
    static final List<Gun> primary=List.of(new Gun("ai_awp",4750,true),new Gun("ak47",2700,true),
            new Gun("p90",2350,false),new Gun("ump45",1200,false));
    static final List<Gun> backup=List.of(new Gun("deagle",700,false),new Gun("cz75",500,false));
    static int cost(List<Gun> guns,String key) {
        return key.isEmpty()?0:guns.stream().filter(g->g.key().equals(key)).findFirst().orElseThrow().price();
    }
    public static void main(String[] args) {
        var rng=new Random(412);
        var naked=new KitRules.Armor();
        var gear=EnumSet.noneOf(Kind.class);
        var empty=new Stock(0,0,0,0,0);
        var support=new Stock(1,1,1,2,0);
        int glass=0,scopes=0,kits=0;
        var openings=new HashSet<Basket>();
        for(int i=0;i<1000;i++) {
            var normal=new Buyer(true,Role.SNIPER,Buy.FULL,Style.BALANCED,4750,false,false,naked,gear,empty);
            var safe=BotMarket.choose(normal,primary,backup,rng);
            assert !safe.primary().equals("ai_awp") && safe.armor()>0 : safe;
            var supported=new Buyer(true,Role.SNIPER,Buy.FULL,Style.CONTROL,4750,false,false,naked,gear,support);
            var risky=BotMarket.choose(supported,primary,backup,rng);
            if(risky.primary().equals("ai_awp")) {glass++;assert risky.spend()==4750;}
            var full=new Buyer(true,Role.SNIPER,Buy.FULL,Style.CONTROL,5400,false,false,naked,gear,support);
            var equipped=BotMarket.choose(full,primary,backup,rng);
            assert equipped.armor()>0;
            if(equipped.primary().equals("ai_awp")) scopes++;
            var ct=new Buyer(false,Role.RIFLE,Buy.PISTOL,Style.CONTROL,800,false,false,naked,gear,empty);
            var opening=BotMarket.choose(ct,primary,backup,rng);
            if(opening.kit()) kits++;
            openings.add(opening);
            boolean t=rng.nextBoolean(),retained=rng.nextBoolean();
            var vest=new KitRules.Armor();
            vest.points=rng.nextInt(101);
            vest.helmet=vest.points>0 && rng.nextBoolean();
            var owned=EnumSet.of(Kind.SMOKE);
            var plan=Buy.values()[i%Buy.values().length];
            var budget=BotTactics.budget(plan,rng.nextInt(16001),rng.nextInt(5),t);
            var b=new Buyer(t,Role.values()[i%4],plan,Style.FAST,budget,retained,!t && retained,vest,owned,support);
            var pick=BotMarket.choose(b,primary,backup,rng);
            int amount=cost(primary,pick.primary())+cost(backup,pick.pistol())+(pick.kit()?400:0)
                    +(pick.armor()==0?0:vest.price(pick.armor()==2));
            for(var kind:pick.utilities()) amount+=kind.price;
            assert amount==pick.spend() && amount<=budget;
            assert !pick.kit() || !t && !retained;
            assert !retained || pick.primary().isEmpty();
            assert !pick.utilities().contains(Kind.SMOKE) && owned.equals(EnumSet.of(Kind.SMOKE));
        }
        System.out.println("market: supported glass="+glass+" armored AWP="+scopes+" opening kits="+kits+" baskets="+openings.size());
        assert glass>10 && glass<90;
        assert scopes>0 && kits>0 && openings.size()>=3;
        var manual=new Buyer(false,Role.ENTRY,Buy.FULL,Style.FAST,4000,false,false,naked,gear,empty);
        var configured=BotMarket.choose(manual,List.of(new Gun("pack:carbine",2200,true)),List.of(),rng);
        assert configured.primary().equals("pack:carbine") && configured.kit() && configured.armor()>0;
        assert BotMarket.choose(manual,List.of(),List.of(),rng).primary().isEmpty();
    }
}
