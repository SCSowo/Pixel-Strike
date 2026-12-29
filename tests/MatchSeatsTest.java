package io.github.scsowo.pixelstrike.demo;

import java.util.*;

public class MatchSeatsTest {
    public static void main(String[] args) {
        var small=new UUID[10];
        Arrays.setAll(small,i->new UUID(0,i+1));
        assert MatchSeats.resize(small,6)==null;
        var full=MatchSeats.resize(small,10);
        assert Arrays.equals(small,Arrays.copyOf(full,10));
        for(int i=10;i<20;i++) full[i]=new UUID(0,i+1);
        var original=full.clone();
        var teams=new HashMap<UUID,Boolean>();
        var accounts=new HashMap<UUID,Wallet>();
        for(int i=0;i<20;i++) {
            assert MatchSeats.number(i)==(i<10?1:6)+i%5;
            assert MatchSeats.attacker(i)==(i<5 || (i>=10 && i<15));
            assert MatchSeats.index(MatchSeats.attacker(i)?0:1,MatchSeats.number(i)-1)==i;
            teams.put(full[i],MatchSeats.attacker(i));
            var wallet=new Wallet();
            wallet.cash=i*500;
            accounts.put(full[i],wallet);
        }
        assert MatchSeats.resize(full,5)==null && Arrays.equals(full,original);
        MatchSeats.swap(full);
        for(int i=0;i<20;i++) assert MatchSeats.attacker(i)!=teams.get(full[i]);
        MatchSeats.swap(full);
        assert Arrays.equals(full,original);
        var viewer=new UUID(0,99);
        assert Shop.boardCash(accounts,teams,viewer,true).size()==20;
        assert Shop.boardCash(accounts,teams,viewer,false).isEmpty();
        assert Shop.boardCash(accounts,Map.of(),full[0],false).size()==1;
        for(int half=0;half<2;half++) {
            for(var id:full) {
                var cash=Shop.boardCash(accounts,teams,id,true);
                assert cash.size()==10 && cash.equals(Shop.boardCash(accounts,teams,id,false));
                for(var other:full) {
                    String key=other.toString();
                    assert cash.contains(key)==teams.get(id).equals(teams.get(other));
                    if(cash.contains(key)) assert cash.getInt(key)==accounts.get(other).cash;
                }
            }
            teams.replaceAll((id,t)->!t);
        }
        Arrays.fill(full,0,10,null);
        var compact=MatchSeats.resize(full,5);
        assert Arrays.equals(compact,Arrays.copyOfRange(original,10,20));
        assert MatchSeats.resize(full,4,10)==null && MatchSeats.resize(full,10,4)==null;
        var partial=MatchSeats.resize(full,6,5);
        assert partial.length==20 && partial[10].equals(original[10]);
        assert partial[5].equals(original[15]) && partial[15]==null;
        assert !MatchSeats.allowed(11,6,5) && !MatchSeats.allowed(15,6,5);
        for(int t=1;t<=10;t++) for(int ct=1;ct<=10;ct++) {
            var seats=MatchSeats.resize(new UUID[10],t,ct);
            int a=0,b=0;
            for(int i=0;i<20;i++) if(MatchSeats.allowed(i,t,ct)) {
                assert i<seats.length;
                if(MatchSeats.attacker(i)) a++;else b++;
                seats[i]=original[i];
            }
            assert a==t && b==ct;
            MatchSeats.swap(seats);
            for(int i=0;i<seats.length;i++) assert (seats[i]!=null)==MatchSeats.allowed(i,ct,t);
            assert MatchSeats.resize(seats,ct,t-1)==null;
        }
        assert MatchSeats.resize(full,11,0)==null;
        var bots=new BotRoster();
        for(var id:original) bots.add(id);
        for(int i=0;i<20;i+=5)
            assert bots.assign(original,original[i].toString().replace("-",""),"botRandom",null,List.of());
        assert bots.nickname(original[19]).isEmpty();
        System.out.println("5v5/10v10 seat changes, name exhaustion, side swaps and TAB balance visibility passed");
    }
}
