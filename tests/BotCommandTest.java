package io.github.scsowo.pixelstrike.demo;

import java.util.UUID;
import static io.github.scsowo.pixelstrike.demo.BotTactics.*;

public class BotCommandTest {
    public static void main(String[] args) {
        var c=new BotCommand();
        var a=new UUID(0,1);
        c.reset(false);
        c.seen(a,false,2);
        c.seen(a,false,15);
        assert c.defenders(false,18)==1;
        c.seen(a,true,18);
        assert c.defenders(false,19)==0 && c.defenders(true,19)==1;
        assert c.defenders(true,119)==0;
        c.seen(a,false,120);
        c.down(false,122);
        c.clearLane(true,124);
        assert !c.rotate(125,900,50,false,false,false,false);
        assert !c.rotate(150,900,50,false,false,false,false);
        assert c.rotate(155,900,50,false,false,false,false);
        c.blocked(160);
        assert !c.rotate(165,900,50,false,false,true,false);
        c.blocked(450);
        assert !c.rotate(450,250,50,false,false,false,false);
        assert !c.rotate(450,900,50,false,false,false,true);
        assert c.rotate(450,900,50,false,false,false,false);
        c.blocked(710);
        assert !c.rotate(710,900,50,false,false,false,false);
        c.reset(true);
        c.blocked(10);
        assert !c.rotate(10,900,30,true,false,true,false);
        assert !c.rotate(20,900,30,true,true,true,false);
        assert c.rotate(40,900,30,true,true,false,false);

        c.assemble(60,600,5,1,false,0);
        assert c.waitForTeam(61,false,true);
        c.assemble(65,590,5,3,false,87);
        assert c.waitForTeam(86,false,true);
        assert !c.waitForTeam(87,false,true) && c.waitForTeam(87,true,false);
        assert !c.waitForTeam(101,true,false);
        c.reset(false);
        c.assemble(10,1000,5,1,false,0);
        c.assemble(50,960,5,1,false,0);
        assert c.executing(56);
        c.reset(true);
        c.assemble(50,150,4,2,false,120);
        assert c.executing(50);
        assert BotCommand.giftBudget(9000,800,Buy.HALF)==0;
        assert BotCommand.giftBudget(3000,500,Buy.FULL)==1600;
        assert BotCommand.giftBudget(16000,2400,Buy.FULL)==0;
        assert BotCommand.giftBudget(9000,100,Buy.FORCE)==3500;
        var book=new BotCommand.Playbook();
        book.choose(Route.FAKE,Route.SPLIT,0);
        book.finish(false);
        assert book.choose(Route.FAKE,Route.SPLIT,0)==Route.SPLIT;
        book.clear();
        assert book.choose(Route.FAKE,Route.SPLIT,0)==Route.FAKE;

        assert BotPlant.score(2,0,false,false,4,true)>BotPlant.score(0,3,true,true,3,true);
        assert BotPlant.score(1,3,true,true,4,false)>BotPlant.score(2,0,false,false,3,false);
    }
}
