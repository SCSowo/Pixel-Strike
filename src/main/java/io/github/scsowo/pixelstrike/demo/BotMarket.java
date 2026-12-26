package io.github.scsowo.pixelstrike.demo;

import java.util.*;
import io.github.scsowo.pixelstrike.demo.BotTactics.*;
import io.github.scsowo.pixelstrike.demo.UtilityItem.Kind;

/** Score complete baskets before touching the wallet. A zero-cost hold means keeping the issued/saved weapon. */
final class BotMarket {
    static final int KIT_PRICE=400;
    private static final Kind[] TYPES=Kind.values();
    record Gun(String key,int price,boolean rifle) {
        boolean awp() {return key.contains("awp");}
    }
    private static final Gun KEEP=new Gun("",0,false);
    record Stock(int kits,int smoke,int flash,int rifles,int snipers) {}
    record Buyer(boolean t,Role role,Buy plan,Style style,int budget,boolean savedPrimary,
                 boolean savedKit,KitRules.Armor vest,EnumSet<Kind> carried,Stock team) {}
    record Basket(String primary,String pistol,int armor,boolean kit,EnumSet<Kind> utilities,int spend) {}
    private record Gear(int armor,boolean kit,EnumSet<Kind> utilities,int spend,int score) {}
    private record Offer(Gun gun,int value) {}

    private static List<Gear> gear(Buyer b,Random rng) {
        var choices=new ArrayList<Gear>();
        boolean entry=b.role==Role.ENTRY, rush=b.t && b.style==Style.FAST;
        int kitValue=(b.team.kits==0?39:b.team.kits==1?20:9)+rng.nextInt(10);
        int[] values=new int[TYPES.length];
        for(var kind:TYPES) values[kind.ordinal()]=rng.nextInt(8)+switch(kind) {
            case FLASH -> 7+(rush || entry?9:0)+(b.team.flash==0?6:0);
            case SMOKE -> 10+(b.team.smoke==0?12:0)+(b.style==Style.CONTROL?5:0);
            case FIRE -> b.t?9:14;
            case HE -> 8;
        };
        int protection=(entry?68:56)+rng.nextInt(12);
        int helmet=(entry || rush?25:18)+rng.nextInt(9);
        for(int tier=0;tier<=2;tier++) {
            int armorPrice=tier==0?0:b.vest.price(tier==2);
            if(tier>0 && (armorPrice==0 || tier==2 && b.vest.helmet)) continue;
            int value=tier==0?0:protection*(100-b.vest.points)/100+(tier==2?helmet:0);
            for(int kit=0;kit<=(b.t || b.savedKit?0:1);kit++) {
                int base=armorPrice+kit*KIT_PRICE;
                if(base>b.budget) continue;
                masks: for(int mask=0;mask<1<<TYPES.length;mask++) {
                    var add=EnumSet.noneOf(Kind.class);
                    int cost=base,score=value+kit*kitValue;
                    for(var kind:TYPES) if((mask & (1<<kind.ordinal()))!=0) {
                        if(b.carried.contains(kind)) continue masks;
                        cost+=kind.price;
                        if(cost>b.budget) continue masks;
                        add.add(kind);
                        score+=values[kind.ordinal()];
                    }
                    choices.add(new Gear(tier,kit==1,add,cost,score));
                }
            }
        }
        return choices;
    }

    static Basket choose(Buyer b,List<Gun> mains,List<Gun> pistols,Random rng) {
        var main=new ArrayList<Offer>();
        var side=new ArrayList<Offer>();
        main.add(new Offer(KEEP,0));
        side.add(new Offer(KEEP,0));
        boolean sniper=b.role==Role.SNIPER, close=b.role==Role.ENTRY || b.t && b.style==Style.FAST;
        // An occasional deliberate glass cannon on a supported long hold or a must-win round.
        boolean risk=sniper && b.team.snipers==0 && (b.plan==Buy.FORCE ||
                b.plan==Buy.FULL && b.team.rifles>=2 && !close) && rng.nextInt(100)<5;
        if(!b.savedPrimary) for(var gun:mains) {
            if(gun.price>b.budget) continue;
            int value;
            if(gun.awp()) {
                // First scope becomes viable as teammates cover the guns and utility it displaces.
                int coverage=Math.min(2,b.team.rifles)*9+(b.team.smoke>0?7:0)+(b.team.flash>0?5:0);
                value=(sniper?188+coverage:105)-b.team.snipers*45-(close?18:0);
            }
            else if(gun.key.equals("m700")) value=sniper?107:67;
            else if(gun.rifle) value=113+Math.min(22,gun.price/140);
            else value=65+Math.min(31,gun.price/80)+(close?23:0);
            main.add(new Offer(gun,value+rng.nextInt(16)));
        }
        for(var pistol:pistols) if(pistol.price<=b.budget)
            side.add(new Offer(pistol,20+Math.min(28,pistol.price/25)+rng.nextInt(22)));
        var gear=gear(b,rng);
        int best=Integer.MIN_VALUE;
        Basket basket=null;
        for(var weapon:main) for(var g:gear) {
            var gun=weapon.gun;
            int cost=gun.price+g.spend;
            if(cost>b.budget) continue;
            int value=weapon.value+g.score;
            if(gun!=KEEP && g.armor==0 && b.vest.points==0) {
                if(gun.awp()) {
                    if(!risk || gun.price+b.vest.price(false)<=b.budget) continue;
                    value+=115;
                } else if(gun.price>=1800) value-=42;
            }
            for(var backup:side) {
                int total=cost+backup.gun.price;
                if(total>b.budget) continue;
                int score=value+backup.value/(gun==KEEP && !b.savedPrimary?1:gun.awp()?3:6);
                // Prefer saving small marginal upgrades outside decisive rounds.
                if(b.plan!=Buy.FORCE) score-=total/110;
                if(score>best || score==best && total<basket.spend) {
                    best=score;
                    basket=new Basket(gun.key,backup.gun.key,g.armor,g.kit,g.utilities,total);
                }
            }
        }
        return basket;
    }
}
