package io.github.scsowo.pixelstrike.demo;

import java.util.*;

public class BotNamesTest {
    private static String key(UUID id) { return id.toString().replace("-",""); }

    public static void main(String[] args) {
        var teams=BotRoster.lineups(List.of("Bad|1|2|3|4", "Blank|1|2||4|5",
                "Dup|One|one|three|four|five", "Bad|1|2|3|4|§a",
                " Squad | 甲 |乙|丙|丁|戊 ","Squad|a|b|c|d|e"));
        var five=List.of("甲","乙","丙","丁","戊");
        assert teams.size()==1 && teams.get("Squad").equals(five);
        assert BotRoster.lineups(List.of()).isEmpty();
        var bots=new BotRoster();
        var seats=new UUID[10];
        Arrays.setAll(seats,i->new UUID(0,i+1));
        for(var id:seats) bots.add(id);
        String a=key(seats[0]),b=key(seats[5]);
        assert BotRoster.label(bots.nickname(seats[2]),3).equals("AI 3");
        for(int round=0;round<20;round++) {
            assert bots.assign(seats,a,"botRandom",null,List.of());
            assert bots.assign(seats,b,"botRandom",null,List.of());
            var drawn=new HashSet<String>();
            for(var id:seats) assert drawn.add(bots.nickname(id));
            assert drawn.equals(Set.copyOf(BotRoster.RANDOM_NAMES));
        }
        assert bots.assign(seats,b,"botReset",null,List.of());
        bots.ids().remove(seats[1]); // human player, name taken from server
        assert !bots.rename(key(seats[1]),"human");
        assert bots.rename(a,"  NOVA  ");
        assert !bots.rename(a,"§4Red") && !bots.rename(a,"x\ny") && !bots.rename(a,"a\u202eb");
        assert !bots.rename(a,"x".repeat(BotRoster.NAME_LIMIT+1));
        assert bots.nickname(seats[0]).equals("NOVA");
        assert bots.assign(seats,a,"botRandom",null,List.of("echo"));
        assert bots.assign(seats,b,"botRandom",null,List.of("echo"));
        var used=new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        used.add("echo");
        for(var id:bots.ids()) assert used.add(bots.nickname(id));
        assert used.size()==10;
        assert !bots.assign(seats,a,"botPro",null,List.of());
        assert bots.assign(seats,a,"botPro",five,List.of());
        assert bots.nickname(seats[0]).equals("NOVA");
        assert bots.nickname(seats[2]).equals("丙") && bots.nickname(seats[4]).equals("戊");
        Collections.rotate(Arrays.asList(seats),5);
        bots.cycle(a);
        assert bots.nickname(seats[5]).equals("NOVA") && bots.nickname(seats[7]).equals("丙");
        assert bots.assign(seats,a,"botReset",null,List.of());
        assert bots.nickname(seats[7]).isEmpty() && !bots.nickname(seats[2]).isEmpty();
        assert bots.nickname(seats[5]).equals("NOVA");
        assert bots.rename(a," ") && bots.nickname(seats[5]).isEmpty();
        assert bots.assign(seats,a,"botPro",five,List.of());
        assert bots.nickname(seats[5]).equals("甲") && bots.skill(seats[5])==2;
        bots.ids().remove(seats[5]);
        bots.add(seats[5]=UUID.randomUUID());
        assert !bots.rename(a,"old") && !bots.assign(seats,a,"botReset",null,List.of());
        assert bots.nickname(seats[5]).isEmpty() && bots.nickname(seats[7]).equals("丙");
        bots.ids().clear();
        bots.add(seats[7]);
        assert bots.nickname(seats[7]).isEmpty();
        System.out.println("Bot name pools and manual names passed");
    }
}
