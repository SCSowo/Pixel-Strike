package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.network.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

final class PersonalScreen extends Screen {
    private static final int W=540,H=296,BLUE=0xff97d9ff,PINK=0xffff9abb,MINT=0xff72ead1,
            TEXT=0xffe8f2ff,DIM=0xffa1b6c9;
    private final CompoundTag data;
    private final boolean archive;
    private int selected,section,page;
    private double u,v;
    private Runnable click;
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("MM/dd  HH:mm");
    private static final String[] GROUP={"pistols","smgs","rifles"};

    PersonalScreen(CompoundTag data) {
        super(Component.translatable("pixelstrike.menu."+("records".equals(data.getString("msg"))?"review":"loadout")));
        this.data=data;
        archive="records".equals(data.getString("msg"));
        selected=data.getInt("code")%10;
    }
    static void load(int code,String key) {
        PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request("loadout",code,key));
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override public void onClose(){
        super.onClose();
        PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request("open",0,""));
    }
    @Override public void tick(){if(ShopScreen.enrolled()) minecraft.setScreen(null);}
    @Override public boolean mouseClicked(double x,double y,int button) {
        if(button!=0 || click==null) return false;
        var run=click;
        click=null;
        run.run();
        return true;
    }
    private void label(GuiGraphics g,String str,int x,int y,int width,int color) {
        g.drawString(font,font.plainSubstrByWidth(str,width),x,y,color,false);
    }
    private void box(GuiGraphics g,int x,int y,int w,int h,boolean active,int color,Runnable run) {
        boolean hover=u>=x && u<x+w && v>=y && v<y+h;
        g.fill(x,y,x+w,y+h,hover?0xff30465a:active?0xff243c50:0xff142537);
        if(active) g.fill(x,y,x+2,y+h,color);
        if(hover) click=run;
    }
    private void tab(GuiGraphics g,String name,int x,int y,int width,boolean active,int color,Runnable run) {
        box(g,x,y,width,18,active,color,run);
        g.drawCenteredString(font,name,x+width/2,y+5,active?color:DIM);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        renderBackground(g);
        float scale=Math.min(1.25f,Math.min((width-12f)/W,(height-12f)/H));
        float x=(width-W*scale)/2,y=(height-H*scale)/2;
        u=(mx-x)/scale; v=(my-y)/scale; click=null;
        var pose=g.pose();
        pose.pushPose();
        pose.translate(x,y,0); pose.scale(scale,scale,1);
        g.fillGradient(0,0,W,H,0xfd122234,0xfd08111d);
        g.fill(0,0,W,1,MINT);
        g.drawString(font,title,14,14,TEXT,false);
        tab(g,"ESC",483,8,44,false,DIM,this::onClose);
        if(archive) records(g); else loadout(g);
        pose.popPose();
    }
    private void loadout(GuiGraphics g) {
        int code=data.getInt("code"),side=code/30,group=code%30/10;
        int color=side==0?PINK:BLUE;
        tab(g,"T",102,8,40,side==0,PINK,()->load(group*10,""));
        tab(g,"CT",145,8,40,side==1,BLUE,()->load(30+group*10,""));
        for(int i=0;i<3;i++) {
            int k=i;
            tab(g,Component.translatable("pixelstrike.shop."+GROUP[i]).getString(),195+i*88,8,85,
                    group==i,color,()->load(side*30+k*10,""));
        }
        var pool=new ArrayList<CompoundTag>();
        var slots=new CompoundTag[5];
        for(var e:data.getList("items",Tag.TAG_COMPOUND)) {
            var item=(CompoundTag)e;
            int i=item.getInt("slot");
            if(i<0) pool.add(item); else if(i<5) slots[i]=item;
        }
        label(g,"出战  /  选择槽位",14,43,160,color);
        label(g,"备选  /  点击替换",202,43,164,TEXT);
        for(int i=0;i<5;i++) {
            int k=i,y=62+44*i;
            if(slots[i]==null) {g.fill(12,y,186,y+40,0xff101c29);continue;}
            box(g,12,y,174,40,i==selected,color,()->selected=k);
            weapon(g,slots[i],16,y,164);
        }
        for(int i=0;i<10 && page*10+i<pool.size();i++) {
            var item=pool.get(page*10+i);
            int x=200+166*(i%2),y=62+44*(i/2);
            box(g,x,y,162,40,false,color,()->load(side*30+group*10+selected,item.getString("key")));
            weapon(g,item,x+4,y,154);
        }
        if(pool.isEmpty()) label(g,"—",206,78,80,DIM);
        pages(g,pool.size(),10,465,36);
    }
    private void pages(GuiGraphics g,int count,int per,int x,int y) {
        if(page>0) tab(g,"<",x,y,26,false,DIM,()->page--);
        if((page+1)*per<count) tab(g,">",x+32,y,26,false,DIM,()->page++);
    }
    private void weapon(GuiGraphics g,CompoundTag entry,int x,int y,int w) {
        var stack=ItemStack.of(entry.getCompound("stack"));
        g.renderItem(stack,x+6,y+12);
        label(g,stack.getHoverName().getString(),x+30,y+8,w-32,TEXT);
        label(g,"$"+entry.getInt("price"),x+30,y+23,w-32,MINT);
    }
    private int round;
    private void selectGame(int index) {
        selected=index;
        page=index/6;
        section=round=0;
    }
    private int value(CompoundTag row,int index) {
        return ReviewStats.stat(row,section,round,index);
    }
    private void records(GuiGraphics g) {
        var games=data.getList("games",Tag.TAG_COMPOUND);
        if(games.isEmpty()) return;
        for(int i=0;i<6 && page*6+i<games.size();i++) {
            int k=page*6+i,y=36+i*42;
            var game=games.getCompound(k);
            var self=game.getList("rows",Tag.TAG_COMPOUND).getCompound(game.getInt("self"));
            int t=game.getInt("t"),ct=game.getInt("ct");
            boolean attack=self.getBoolean("attack"),won=attack==(t>ct);
            int accent=won?MINT:PINK;
            box(g,12,y,146,39,k==selected,accent,()->selectGame(k));
            label(g,game.getString("map"),19,y+6,84,TEXT);
            String score=(attack?t:ct)+" : "+(attack?ct:t);
            g.drawString(font,score,151-font.width(score),y+6,accent,false);
            label(g,DATE.format(Instant.ofEpochMilli(game.getLong("end")).atZone(ZoneId.systemDefault())),19,y+22,85,DIM);
            label(g,won?"胜利":"败北",123,y+22,34,accent);
        }
        if(page>0) tab(g,"<",100,8,26,false,DIM,()->selectGame((page-1)*6));
        if((page+1)*6<games.size()) tab(g,">",132,8,26,false,DIM,()->selectGame((page+1)*6));
        var game=games.getCompound(selected);
        int secs=game.getInt("seconds");
        label(g,game.getString("map"),172,13,93,TEXT);
        label(g,String.format(Locale.ROOT,"%d:%02d",secs/60,secs%60),268,13,45,DIM);
        var list=game.getList("rows",Tag.TAG_COMPOUND);
        var self=list.getCompound(game.getInt("self"));
        var rows=new ArrayList<CompoundTag>();
        for(var n:list) rows.add((CompoundTag)n);
        if(rows.isEmpty()) return;
        boolean halves=rows.stream().allMatch(r->r.getIntArray("half").length==5);
        for(int i=0;i<(halves?3:1);i++) {
            int k=i;
            tab(g,List.of("全场","上半场","下半场").get(i),316+i*53,8,50,round==0 && section==i,MINT,
                    ()->{section=k;round=0;});
        }

        g.fillGradient(170,34,528,58,0xff233950,0xff162a3c);
        if(self.hasUUID("id")) MatchView.face(g,minecraft,self.getUUID("id"),175,38,16);
        label(g,self.getString("name"),196,42,91,MINT);
        label(g,value(self,0)+" / "+value(self,1)+" / "+value(self,2),291,42,84,TEXT);
        if(round>0) label(g,Component.translatable("pixelstrike.tab.round",round).getString(),375,42,67,DIM);
        for(int side=0;side<2;side++) {
            int color=side==0?BLUE:PINK;
            int score=ReviewStats.score(game,side==1,section,round);
            String text=side==0?"CT":"T";
            if(score>=0) text+=" "+score;
            g.drawCenteredString(font,text,462+side*43,42,color);
        }

        int[] columns={330,367,404,450,505};
        String[] labels={"击杀","死亡","助攻","伤害","MVP"};
        rows.sort(Comparator.<CompoundTag>comparingInt(r->value(r,3)).reversed());
        int max=Math.max(1,value(rows.get(0),3));
        for(int side=0;side<2;side++) {
            int y=61+side*101,color=side==0?BLUE:PINK;
            g.fill(170,y,528,y+15,0x30000000|(color&0xffffff));
            label(g,(side==0?"CT":"T")+"    玩家",177,y+3,136,color);
            for(int i=0;i<5;i++) g.drawCenteredString(font,labels[i],columns[i],y+3,DIM);
            y+=16;
            for(var row:rows) {
                if(ReviewStats.attack(row,section,round)!=(side==1)) continue;
                boolean mine=row==self;
                g.fill(170,y,528,y+15,mine?0xff294560:0xff132233);
                g.fill(170,y,172,y+15,mine?MINT:color);
                if(row.hasUUID("id")) MatchView.face(g,minecraft,row.getUUID("id"),176,y+2,11);
                label(g,row.getString("name"),192,y+3,116,mine?MINT:TEXT);
                g.fill(425,y+13,425+(int)(50.0*value(row,3)/max),y+14,color);
                for(int i=0;i<5;i++) g.drawCenteredString(font,""+value(row,i),columns[i],y+3,i==3?color:TEXT);
                y+=16;
            }
        }
        String history=game.getString("history");
        if(history.isEmpty()) return;
        label(g,Component.translatable("pixelstrike.tab.history").getString(),171,271,39,DIM);
        for(int i=0;i<Math.min(history.length(),25);i++) {
            int n=i+1,x=213+12*i+(i>=12?5:0)+(i>=24?5:0);
            char reason=history.charAt(i);
            int color=ReviewStats.attackWon(reason)?PINK:BLUE;
            box(g,x,264,11,23,round==n,color,()->{round=round==n?0:n;section=0;});
            g.fill(x,285,x+11,287,color);
            RoundBanner.outcome(g,x+5,272,reason,.6f);
            var pose=g.pose();
            pose.pushPose();
            pose.translate(x+5.5f,278,0);
            pose.scale(.65f,.65f,1);
            g.drawCenteredString(font,""+n,0,0,round==n?MINT:TEXT);
            pose.popPose();
        }
    }
}
