package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.RoundClock;
import io.github.scsowo.pixelstrike.client.ReviewStats.Team;
import net.minecraft.nbt.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** F6 archive. All layout and hit testing use the same 640 by 356 coordinate space. */
final class ReviewPanel {
    static final int W=640,H=356,LEFT=174,MAIN=182;
    private static final int WIN=0xff89e5b1,LOSS=0xffff938c;
    private static final int RATING=5;
    private static final int[] COLUMNS={349,390,432,538,472,607};
    private static final String[] LABELS={"kills","deaths","assists","damage","mvp"};
    private static final String[] PERIODS={"全场","上半场","下半场"};
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("MM/dd  HH:mm");
    private static final int PER_PAGE=6;

    interface Surface {
        void fill(int x,int y,int x2,int y2,int color);
        void logo(int x,int y,int size);
        void redstone(int x,int y);
        void art(int x,int y,int u,int v,int w,int h);
        void face(UUID id,int x,int y,int size);
        void outcome(int x,int y,char reason,float scale);
        void text(String s,int x,int y,int width,float scale,boolean centered,int color);
        String tr(String key,Object... values);
        default void center(String s,int x,int y,int width,int color) {
            text(s,x,y,width,1,true,color);
        }
        default void label(String s,int x,int y,int width,int color) {
            text(s,x,y,width,1,false,color);
        }
    }

    private final ListTag games;
    private final Runnable close;
    private final int serverPage,serverPages;
    private final java.util.function.IntConsumer fetch;
    private final List<Control> controls=new ArrayList<>();
    private int selected,part,round,sort=RATING;
    private final int[] teamPages=new int[Team.values().length];
    private boolean ascending;
    private double mx,my;
    private record Control(int x,int y,int w,int h,Runnable action) {
        boolean contains(double u,double v) {return u>=x && v>=y && u<x+w && v<y+h;}
    }

    ReviewPanel(ListTag games,Runnable close) {
        this(games,close,0,0,null);
    }

    ReviewPanel(ListTag games,Runnable close,int page,int pages,java.util.function.IntConsumer fetch) {
        this.serverPage=page;
        this.serverPages=pages;
        this.fetch=fetch;
        this.games=games;
        this.close=close;
    }

    private boolean button(int x,int y,int w,int h,Runnable action) {
        var control=new Control(x,y,w,h,action);
        controls.add(control);
        return control.contains(mx,my);
    }

    boolean click(double x,double y) {
        for(var c:controls) if(c.contains(x,y)) {
            c.action.run();
            return true;
        }
        return false;
    }

    void select(int index) {
        if(index<0 || index>=games.size()) return;
        selected=index;
        round=part=0;
        java.util.Arrays.fill(teamPages,0);
    }

    void move(int step) {
        int to=selected+step;
        if(serverPages>1 && to>=games.size() && serverPage+1<serverPages) fetch.accept(serverPage+1);
        else select(to);
    }
    int selected() {return selected;}
    int selectedRound() {return round;}
    int round() {return round;}

    record Rounds(int first,int last) {
        boolean includes(int number) {return number>=first && number<=last;}
    }
    Rounds replayRounds() {
        if(round>0) return new Rounds(round,round);
        return switch(part) {
            case 1 -> new Rounds(1,RoundClock.HALF);
            case 2 -> new Rounds(RoundClock.HALF+1,ReviewStats.overtime(games.getCompound(selected))
                    ?RoundClock.REGULATION:RoundStrip.LEGACY);
            case ReviewStats.OT -> new Rounds(RoundClock.REGULATION+1,RoundClock.MAX_ROUNDS);
            default -> new Rounds(1,RoundClock.MAX_ROUNDS);
        };
    }

    private static int teamColor(CompoundTag game,Team team,int period,int view) {
        if((period==0 || period==ReviewStats.OT) && view==0) return WHITE;
        int number=view>0?view:period==1?1:RoundClock.HALF+1;
        return team.attacking(game,number)?T:CT;
    }
    private static int ratingColor(int value) {
        return value<0?MUTED:value>=120?WIN:value<80?LOSS:WHITE;
    }

    static String mapName(Surface g,CompoundTag game) {
        String name=game.getString("map");
        if(!name.isBlank()) return name;
        if(!game.contains("slot",Tag.TAG_INT)) return g.tr("tab.final");
        return g.tr(game.getInt("slot")==0?"menu.test":"menu.unnamed");
    }

    private static void avatar(Surface g,CompoundTag row,int x,int y,int size,int color) {
        g.fill(x-1,y-1,x+size+1,y+size+1,0xff080d13);
        if(row.hasUUID("id")) g.face(row.getUUID("id"),x,y,size);
        else {
            g.fill(x,y,x+size,y+size,0xff303c45);
            var s=row.getString("name");
            if(!s.isEmpty()) g.center(s.substring(0,s.offsetByCodePoints(0,1)),x+size/2,y+(size-8)/2,size,color);
        }
    }

    private static String periodName(Surface g,int index) {
        return index==ReviewStats.OT?g.tr("tab.overtime"):PERIODS[index];
    }

    private void library(Surface g) {
        int page=serverPages>0?serverPage:selected/PER_PAGE;
        int pages=serverPages>0?serverPages:(games.size()+PER_PAGE-1)/PER_PAGE;
        g.logo(6,4,22);
        g.text(g.tr("menu.review"),35,10,69,1.25f,false,WHITE);
        if(pages>1) {
            for(int dir:new int[]{-1,1}) {
                int x=dir<0?104:154;
                int to=page+dir;
                boolean enabled=to>=0 && to<pages;
                boolean hover=enabled && button(x,4,20,23,()->{
                    if(serverPages>0) fetch.accept(to);
                    else select(to*PER_PAGE);
                });
                if(hover) g.fill(x,4,x+20,27,0x22ffffff);
                g.center(dir<0?"<":">",x+10,11,16,!enabled?0xff47505a:hover?ACCENT:WHITE);
            }
            g.center((page+1)+"/"+pages,139,11,30,MUTED);
        }
        int offset=serverPages>0?0:page*PER_PAGE;
        for(int i=0;i<PER_PAGE && i+offset<games.size();i++) {
            int index=offset+i,y=32+47*i;
            var game=games.getCompound(index);
            var rows=game.getList("rows",Tag.TAG_COMPOUND);
            int self=game.getInt("self");
            boolean member=self>=0 && self<rows.size();
            int a=ReviewStats.score(game,Team.A,0,0),b=ReviewStats.score(game,Team.B,0,0);
            boolean won=member && ReviewStats.won(game,rows.getCompound(self));
            boolean active=index==selected;
            boolean hover=button(0,y,LEFT,44,()->select(index));
            g.fill(0,y,LEFT,y+44,active?0xff302c45:hover?0xff293540:0xff18212a);
            if(active) {
                g.fill(0,y,4,y+44,ACCENT);
                g.fill(0,y+43,LEFT,y+44,0x99b8a5ff);
            }
            g.text(mapName(g,game),12,y+8,105,1.1f,false,active?ACCENT:WHITE);
            if(game.contains("end"))
                g.label(DATE.format(Instant.ofEpochMilli(game.getLong("end")).atZone(ZoneId.systemDefault())),12,y+27,105,MUTED);
            g.text(a+":"+b,145,y+7,52,1.35f,true,WHITE);
            if(ReviewStats.draw(game)) g.center(g.tr("ui.draw"),145,y+27,52,ACCENT);
            else if(member) g.center(g.tr(won?"ui.match_win":"ui.match_loss"),145,y+27,52,won?WIN:LOSS);
        }
    }

    private void heading(Surface g,CompoundTag game,int periods,int inspecting) {
        g.text(mapName(g,game),191,10,119,1.2f,false,WHITE);
        if(game.contains("seconds")) {
            int secs=game.getInt("seconds");
            g.outcome(319,15,'H',.75f);
            g.label(String.format(Locale.ROOT,"%d:%02d",secs/60,secs%60),330,11,55,MUTED);
        }
        int step=periods==4?49:61;
        for(int i=0;i<periods;i++) {
            int k=i,x=585-(periods-i)*step,w=step-1;
            boolean active=part==i && inspecting==0;
            boolean hover=button(x,0,w,30,()->{part=k;round=0;});
            if(hover || active) g.fill(x,0,x+w,30,active?0x21b8a5ff:0x19ffffff);
            if(active) g.fill(x,28,x+w,30,ACCENT);
            g.text(periodName(g,i),x+w/2,11,w-4,i==ReviewStats.OT?.87f:1,true,active?ACCENT:hover?WHITE:MUTED);
        }
        boolean hover=button(595,4,40,22,close);
        g.fill(595,5,635,25,hover?0xff4c555c:0xff262e35);
        g.center("ESC",615,11,35,hover?ACCENT:MUTED);
    }

    private void banner(Surface g,CompoundTag game,CompoundTag self,int period,int view) {
        int mid=(W+MAIN)/2;
        g.fill(MAIN,32,W,94,0xff18212a);
        g.fill(MAIN,32,W,33,0xff34404c);
        int a=ReviewStats.score(game,Team.A,period,view),b=ReviewStats.score(game,Team.B,period,view);
        for(var team:Team.values()) {
            int dir=team==Team.A?-1:1,score=team==Team.A?a:b;
            int color=teamColor(game,team,period,view);
            int x=mid+dir*117;
            g.text(team.label(),x,52,106,1.65f,true,color);
            g.text(score<0?"-":""+score,mid+dir*30,44,46,3.25f,true,color);
        }
        g.fill(mid-2,51,mid+2,55,0xffd4dbe4);
        g.fill(mid-2,61,mid+2,65,0xffd4dbe4);
        String caption=g.tr("tab.final");
        int accent=ACCENT;
        if(view>0) caption=g.tr("tab.round",view);
        else if(period>0) caption=periodName(g,period);
        else if(ReviewStats.draw(game)) caption=g.tr("tab.draw");
        else if(!self.isEmpty()) {
            boolean won=ReviewStats.won(game,self);
            caption=g.tr(won?"ui.match_win":"ui.match_loss");
            accent=won?WIN:LOSS;
        }
        g.fill(mid-58,80,mid-37,81,accent);
        g.fill(mid+37,80,mid+58,81,accent);
        g.center(caption,mid,76,72,accent);
        if(view==0 && period==0 && game.contains("surrenderedBy"))
            g.center(g.tr("menu.surrender"),mid+(game.getInt("surrenderedBy")==1?-117:117),76,106,LOSS);
    }

    private void profile(Surface g,CompoundTag game,CompoundTag self,int period,int view) {
        if(self.isEmpty()) return;
        int color=teamColor(game,ReviewStats.team(game,self),period,view);
        g.fill(0,314,LEFT,H,0xff202932);
        g.fill(0,314,3,H,color);
        avatar(g,self,10,321,28,color);
        g.label(self.getString("name"),46,322,79,ACCENT);
        String kda=ReviewStats.stat(game,self,period,view,0)+" / "+ReviewStats.stat(game,self,period,view,1)
                +" / "+ReviewStats.stat(game,self,period,view,2);
        g.label(kda,46,338,79,WHITE);
        int rating=ReviewStats.rating(game,self,period,view);
        g.fill(126,321,127,349,0xff42515c);
        g.center("Rating",150,322,43,MUTED);
        g.text(ReviewStats.displayRating(rating),150,337,43,1.25f,true,ratingColor(rating));
    }

    private void team(Surface g,CompoundTag game,List<CompoundTag> rows,CompoundTag self,Team team,int period,int view,int max) {
        int y=team==Team.A?94:248,color=teamColor(game,team,period,view);
        g.fill(MAIN,y,W,y+18,color==WHITE?0xff2b3640:color==T?0xff432936:0xff20394d);
        g.fill(MAIN,y,MAIN+3,y+18,color);
        g.label(team.label(),MAIN+10,y+5,44,color);
        int size=0;
        for(var row:rows) if(ReviewStats.team(game,row)==team) size++;
        int side=team.ordinal();
        if(size>5) {
            int page=teamPages[side];
            g.label(g.tr("tab.player"),MAIN+52,y+5,34,color);
            boolean hover=button(MAIN+88,y,56,18,()->teamPages[side]=1-page);
            if(hover) g.fill(MAIN+88,y,MAIN+144,y+18,0x23ffffff);
            g.center(page==0?"1 / 2  >":"<  2 / 2",MAIN+116,y+5,56,ACCENT);
        } else g.label(g.tr("tab.player"),MAIN+61,y+5,86,color);
        for(int i=0;i<COLUMNS.length;i++) {
            int k=i,x=COLUMNS[i],w=i==3?72:i==RATING?60:40;
            boolean hover=button(x-w/2,y,w,18,()->{
                ascending=sort==k && !ascending;
                sort=k;
            });
            if(hover) g.fill(x-w/2,y,x+w/2,y+18,0x23ffffff);
            g.center(i==RATING?"Rating":g.tr("tab."+LABELS[i]),x,y+5,w-2,i==sort?ACCENT:WHITE);
            if(i==sort) {
                g.fill(x-4,y+(ascending?16:14),x+4,y+(ascending?17:15),ACCENT);
                g.fill(x-2,y+15,x+2,y+16,ACCENT);
            }
        }
        int count=0,offset=teamPages[side]*5;
        for(var row:rows) {
            if(ReviewStats.team(game,row)!=team) continue;
            if(++count<=offset) continue;
            if(count>offset+5) break;
            int top=y+18+(count-offset-1)*18;
            boolean mine=row==self;
            boolean hover=mx>=MAIN && mx<W && my>=top && my<top+18;
            int bg=mine?SELECTED:hover?0xff35414c:count%2==1?0xff19232c:0xff141d25;
            g.fill(MAIN,top,W,top+17,bg);
            if(mine) g.fill(MAIN,top,MAIN+3,top+17,ACCENT);
            g.center((count<10?"0":"")+count,MAIN+13,top+5,20,mine?ACCENT:0xff81929d);
            avatar(g,row,MAIN+26,top+2,14,color);
            g.label(row.getString("name"),MAIN+47,top+5,98,mine?ACCENT:WHITE);
            for(int i=0;i<3;i++) g.center(""+ReviewStats.stat(game,row,period,view,i),COLUMNS[i],top+5,40,
                    mine||i==sort?WHITE:0xffc3cdd4);
            int mvp=ReviewStats.stat(game,row,period,view,4);
            if(mvp>0) {
                g.art(459,top+4,0,0,11,11);
                g.center(""+mvp,479,top+5,16,0xffffc456);
            } else g.center("-",472,top+5,22,0xff70808e);
            int damage=ReviewStats.stat(game,row,period,view,3);
            g.fill(496,top+7,526,top+11,0xff091119);
            if(damage>0) g.fill(496,top+7,496+Math.max(1,Math.round(30f*damage/max)),top+11,mine?ACCENT:color);
            g.center(""+damage,550,top+5,43,mine?WHITE:color);
            int rating=ReviewStats.rating(game,row,period,view);
            g.center(ReviewStats.displayRating(rating),COLUMNS[RATING],top+5,55,ratingColor(rating));
        }
    }

    private int history(Surface g,String history,int slots,boolean selectable) {
        int top=202+(46-RoundStrip.HEIGHT)/2;
        return RoundStrip.draw(g,MAIN,W,top,history,slots,round,selectable?(x,y,w,num)->button(x,y,w,RoundStrip.HEIGHT-2,()->{
            round=round==num?0:num;
            part=0;
        }):null);
    }

    void render(Surface g,double x,double y) {
        controls.clear();
        mx=x;my=y;
        g.fill(0,0,W,H,0xf30c1219);
        g.fill(0,0,W,30,0xff151c23);
        g.fill(0,30,W,31,0xff394047);
        g.fill(177,3,178,H,0xff343a40);
        if(games.isEmpty()) {
            library(g);
            g.center("暂无战绩",(MAIN+W)/2,H/2,200,MUTED);
            button(595,4,40,22,close);
            g.center("ESC",615,11,35,ACCENT);
            return;
        }
        library(g);
        var game=games.getCompound(selected);
        var list=game.getList("rows",Tag.TAG_COMPOUND);
        var self=list.getCompound(game.getInt("self"));
        var rows=new ArrayList<CompoundTag>();
        for(var entry:list) rows.add((CompoundTag)entry);
        var history=game.getString("history");
        boolean halves=!rows.isEmpty() && rows.stream().allMatch(r->r.getIntArray("half").length==5);
        boolean details=!rows.isEmpty() && rows.stream().allMatch(r->r.getIntArray("rounds").length>=5*history.length());
        boolean overtime=ReviewStats.overtime(game);
        int slots=RoundStrip.slots(game.getBoolean("solo"),overtime,history.length());
        int view=history(g,history,slots,details);
        int period=view==0?part:0;
        // Without the round 24 snapshot, regulation and overtime cannot be separated.
        int periods=halves?3:1;
        if(overtime && history.length()>RoundClock.REGULATION) periods=halves && details?4:1;
        heading(g,game,periods,view);
        banner(g,game,self,period,view);
        profile(g,game,self,period,view);
        var order=Comparator.<CompoundTag>comparingInt(r->sort==RATING
                ?ReviewStats.rating(game,r,period,view):ReviewStats.stat(game,r,period,view,sort));
        rows.sort(ascending?order:order.reversed());
        int max=Math.max(1,rows.stream().mapToInt(r->ReviewStats.stat(game,r,period,view,3)).max().orElse(1));
        team(g,game,rows,self,Team.A,period,view,max);
        team(g,game,rows,self,Team.B,period,view,max);
    }
}
