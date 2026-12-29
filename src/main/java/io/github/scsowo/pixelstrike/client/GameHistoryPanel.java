package io.github.scsowo.pixelstrike.client;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.*;

import static io.github.scsowo.pixelstrike.client.RoomChrome.text;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Server-wide standings and recent matches, with the full review one click away. */
final class GameHistoryPanel {
    private static final int LEFT=60, RIGHT=490, TOP=58, TAB=51, ROW=27, FOOT=265, PAGE=6;
    private static final int[] COLUMNS={79,253,305,357,411,463};
    private static final int[] PODIUM={0xffffdc87,0xffc4dcff,0xffffaf75};
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("MM/dd HH:mm").withZone(ZoneId.systemDefault());
    private static final float SCALE=(float)MenuPage.W/ReviewPanel.W;
    private final PersonalScreen screen;
    private final boolean local;
    private CompoundTag ranks,archive=new CompoundTag();
    private ReviewPanel review;
    private boolean ranking;

    GameHistoryPanel(CompoundTag data,PersonalScreen screen) {
        this.screen=screen;
        local=!data.contains("pages") && !data.contains("leaders");
        accept(data);
        ranking=ranks!=null;
        if(local) open(0);
    }

    boolean accept(CompoundTag data) {
        if(!"records".equals(data.getString("msg"))) return false;
        if(data.contains("leaders",Tag.TAG_LIST)) ranks=data;
        if(data.contains("games",Tag.TAG_LIST)) {
            archive=data;
            if(detail()) open(data.getBoolean("last")?games().size()-1:0);
        }
        return true;
    }

    private ListTag games() {return archive.getList("games",Tag.TAG_COMPOUND);}
    private int page() {return ranking?ranks.getInt("rankPage"):archive.getInt("page");}
    private int pages() {return ranking?ranks.getInt("rankPages"):archive.getInt("pages");}
    private int firstPage() {return Math.max(0,Math.min(page()-2,pages()-5));}
    private int pagesLeft() {return RIGHT-8-20*Math.min(5,pages());}
    private void fetch(int next) {
        if(next>=0 && next<pages() && next!=page())
            PersonalScreen.request(ranking?"records":"historyPage",next,ranking?"rank":"");
    }

    private void open(int index) {
        review=new ReviewPanel(games(),screen::onClose,archive.getInt("page"),
                archive.getInt("pages"),this::fetch);
        review.select(index);
    }
    boolean detail() {return review!=null;}
    boolean back() {
        if(!detail() || local) return false;
        review=null;
        return true;
    }

    boolean scroll(double x,double y,double amount) {
        if(amount==0) return false;
        int step=amount<0?1:-1;
        if(detail()) {
            if(x<0 || x>=ReviewPanel.LEFT*SCALE) return false;
            if(step<0 && review.selected()==0 && page()>0)
                PersonalScreen.request("historyPage",page()-1,"last");
            else review.move(step);
        } else {
            if(x<LEFT || x>=RIGHT || y<TOP || y>=292) return false;
            fetch(page()+step);
        }
        return true;
    }

    boolean click(double x,double y,int button) {
        if(button!=0) return false;
        if(detail()) {
            double rx=x/SCALE,ry=y/SCALE;
            if(!playHit(rx,ry)) return review.click(rx,ry);
            long id=games().getCompound(review.selected()).getLong("matchId");
            var range=review.replayRounds();
            if(!TacticalReplay.available(id,range)) return false;
            Minecraft.getInstance().setScreen(new TacticalReplay(screen,id,range));
            return true;
        }
        if(x<LEFT || x>=RIGHT || y<TOP || y>=292) return false;
        if(y<83 && x>=LEFT+6 && x<LEFT+6+2*TAB) {
            ranking=ranks!=null && x<LEFT+6+TAB;
            if(!ranking && !archive.contains("games")) PersonalScreen.request("historyPage",0,"");
            return true;
        }
        if(y>=FOOT+4 && y<FOOT+23 && x>=pagesLeft() && x<RIGHT-8) {
            fetch(firstPage()+(int)(x-pagesLeft())/20);
            return true;
        }
        if(!ranking && y>=85 && y<FOOT) {
            int index=(int)(y-85)/30;
            if(index<games().size()) {open(index);return true;}
        }
        return false;
    }

    private static boolean playHit(double x,double y) {return x>=600 && x<628 && y>=69 && y<87;}

    void draw(GuiGraphics g,int mx,int my) {
        var mc=Minecraft.getInstance();
        var painter=new ReviewPainter(g,mc);
        if(detail()) {
            g.pose().pushPose();
            g.pose().scale(SCALE,SCALE,1);
            double x=mx/SCALE,y=my/SCALE;
            review.render(painter,x,y);
            g.fill(0,0,ReviewPanel.W,1,ACCENT);
            long id=games().getCompound(review.selected()).getLong("matchId");
            if(TacticalReplay.available(id,review.replayRounds())) {
                g.fill(600,69,628,87,playHit(x,y)?0xff454365:0xff312e48);
                RoomChrome.icon(g,RoomChrome.PLAY,608,72,12,ACCENT);
            }
            g.pose().popPose();
            return;
        }
        g.fill(LEFT,TOP,RIGHT,292,0xff181a2b);
        g.fill(LEFT,TOP,RIGHT,83,0xff212338);
        for(int i=0;i<2;i++) {
            int left=LEFT+6+i*TAB;
            boolean selected=ranking==(i==0);
            boolean hover=mx>=left && mx<left+TAB && my>=TOP && my<83;
            if(selected) g.fill(left,82,left+TAB,83,ACCENT);
            var label=i==0?text("rankings","玩家排行"):text("matches","对局记录");
            painter.center(label.getString(),left+TAB/2,67,TAB-2,
                    i==0 && ranks==null?0xff676a80:selected||hover?WHITE:MUTED);
        }
        if(ranks!=null) {
            var summary=text("recordCount","全服 %s 名玩家 · %s 场对局",
                    ranks.getInt("playerCount"),ranks.getInt("matchCount"));
            g.drawString(mc.font,summary,RIGHT-9-mc.font.width(summary),67,MUTED,false);
        }
        if(ranking) leaders(painter); else matches(painter,mx,my);
        g.fill(LEFT,FOOT,RIGHT,FOOT+1,0xff303247);
        int total=pages();
        if(total==0) return;
        painter.label((page()+1)+" / "+total,LEFT+9,FOOT+10,145,MUTED);
        for(int i=0;i<Math.min(5,total);i++) {
            int number=firstPage()+i,x=pagesLeft()+i*20;
            boolean selected=page()==number;
            boolean hover=mx>=x && mx<x+20 && my>=FOOT+4 && my<FOOT+23;
            g.fill(x,FOOT+5,x+18,FOOT+22,selected?ACCENT:hover?SELECTED:0xff242639);
            painter.center(Integer.toString(number+1),x+9,FOOT+10,18,selected?0xff121326:WHITE);
        }
    }

    private void empty(ReviewPainter painter) {
        int y=ranking?164:154;
        RoomChrome.icon(painter.graphics(),ranking?RoomChrome.TROPHY:RoomChrome.MAP,264,y,22,ACCENT);
        var label=ranking?text("noRanks","暂无玩家排行"):text("noHistory","暂无战绩");
        painter.center(label.getString(),275,y+29,400,MUTED);
    }

    private void leaders(ReviewPainter painter) {
        var g=painter.graphics();
        g.fill(LEFT,83,RIGHT,103,0xff111425);
        painter.label(text("player","玩家").getString(),101,89,112,MUTED);
        var labels=new String[]{text("rank","排名").getString(),text("played","场次").getString(),
                text("winRate","胜率").getString(),text("kills","击杀 ↓").getString(),
                text("deaths","死亡").getString(),"K/D"};
        for(int i=0;i<COLUMNS.length;i++) painter.center(labels[i],COLUMNS[i],89,47,MUTED);
        var rows=ranks.getList("leaders",Tag.TAG_COMPOUND);
        if(rows.isEmpty()) empty(painter);
        for(int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            int y=103+ROW*i,rank=PAGE*page()+i+1;
            boolean self=row.getBoolean("self");
            if(self) {
                g.fill(LEFT,y,RIGHT,y+ROW,0xff24263e);
                g.fill(LEFT,y,LEFT+2,y+ROW,ACCENT);
            }
            g.fill(LEFT,y+ROW-1,RIGHT,y+ROW,0xff2f3043);
            painter.center(Integer.toString(rank),COLUMNS[0],y+10,35,rank<=3?PODIUM[rank-1]:WHITE);
            if(row.hasUUID("id")) painter.face(row.getUUID("id"),101,y+6,15);
            painter.label(row.getString("name"),121,y+10,106,self?ACCENT:WHITE);
            int played=row.getInt("played"),kills=row.getInt("kills"),deaths=row.getInt("deaths");
            painter.center(""+played,COLUMNS[1],y+10,48,WHITE);
            painter.center(played==0?"—":Math.round(100.0*row.getInt("wins")/played)+"%",COLUMNS[2],y+10,49,WHITE);
            painter.center(""+kills,COLUMNS[3],y+10,48,ACCENT);
            painter.center(""+deaths,COLUMNS[4],y+10,48,WHITE);
            painter.center(deaths==0?"—":String.format(Locale.ROOT,"%.2f",(double)kills/deaths),COLUMNS[5],y+10,48,WHITE);
        }
    }

    private void matches(ReviewPainter painter,int mx,int my) {
        var g=painter.graphics();
        var list=games();
        if(list.isEmpty()) empty(painter);
        for(int i=0;i<list.size();i++) {
            int y=85+30*i;
            boolean hover=mx>=LEFT && mx<RIGHT && my>=y && my<y+30;
            if(hover) g.fill(LEFT,y,RIGHT,y+30,SELECTED);
            g.fill(LEFT,y+29,RIGHT,y+30,0xff303247);
            var game=list.getCompound(i);
            int a=ReviewStats.score(game,ReviewStats.Team.A,0,0);
            int b=ReviewStats.score(game,ReviewStats.Team.B,0,0);
            int loser=game.getInt("surrenderedBy");
            boolean draw=loser==0 && a==b,winA=loser==0?a>b:loser==2;
            var outcome=draw?painter.tr("tab.draw"):text("winner","%s 胜",winA?"Team A":"Team B").getString();
            RoomChrome.icon(g,RoomChrome.MAP,68,y+7,16,ACCENT);
            painter.label(outcome,92,y+5,96,draw?ACCENT:winA?T:CT);
            painter.label(ReviewPanel.mapName(painter,game),92,y+16,96,WHITE);
            if(game.contains("end")) painter.label(DATE.format(Instant.ofEpochMilli(game.getLong("end"))),192,y+11,76,MUTED);
            painter.center(""+a,282,y+11,22,T);
            painter.center(":",299,y+11,8,MUTED);
            painter.center(""+b,316,y+11,22,CT);
            CompoundTag top=null;
            int best=-1;
            for(var entry:game.getList("rows",Tag.TAG_COMPOUND)) {
                var row=(CompoundTag)entry;
                int kills=ReviewStats.stat(row,0,0,0);
                if(kills>best) {best=kills; top=row;}
            }
            if(top!=null) {
                if(top.hasUUID("id")) painter.face(top.getUUID("id"),343,y+7,16);
                painter.label(text("topKills","最多击杀 · %s",best).getString(),365,y+5,99,MUTED);
                painter.label(top.getString("name"),365,y+16,99,WHITE);
            }
            RoomChrome.icon(g,RoomChrome.NEXT,471,y+11,8,hover?WHITE:ACCENT);
        }
    }
}
