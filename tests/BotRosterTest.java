package io.github.scsowo.pixelstrike.demo;

import java.util.UUID;

public class BotRosterTest {
    public static void main(String[] args) {
        var bots=new BotRoster();
        UUID a=UUID.randomUUID(),b=UUID.randomUUID(),replacement=UUID.randomUUID();
        String key=a.toString().replace("-","");
        bots.add(a);
        bots.add(b);
        assert bots.skill(a)==1 && bots.skill(b)==1;
        bots.cycle(key);
        assert bots.skill(a)==2 && bots.skill(b)==1;
        bots.cycle("");
        bots.cycle("1");
        assert bots.skill(a)==2;
        bots.cycle(key);
        assert bots.skill(a)==3;
        bots.cycle(key);
        assert bots.skill(a)==0;
        bots.setSkill(key,3);
        bots.setSkill(key,4);
        bots.setSkill(key,-1);
        assert bots.skill(a)==3 && bots.skill(b)==1;
        bots.ids().remove(a);
        bots.add(replacement);
        bots.setSkill(key,0);
        bots.cycle(key);
        assert bots.skill(replacement)==1 && bots.ids().size()==2;
        bots.ids().clear();
        bots.add(a);
        assert bots.skill(a)==1;
        System.out.println("Per-bot difficulty tests passed");
    }
}
