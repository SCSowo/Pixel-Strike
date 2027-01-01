package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static io.github.scsowo.pixelstrike.client.LockerCatalog.*;
import static io.github.scsowo.pixelstrike.client.LockerCatalog.Kind.*;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;
import static io.github.scsowo.pixelstrike.client.PersonalScreen.request;

/** F6 personal loadouts. Uses server snapshots for equipment and local state for filters. */
final class LockerPanel {
    private static final int GOLD=0xfff7d88a,ICE=0xff98d6ff,INK=0xff12182e;
    private static final int SLOT_WIDTH=68,COLUMN_STEP=SLOT_WIDTH+6;
    private static final int MID_X=275-SLOT_WIDTH/2,PISTOL_X=MID_X-COLUMN_STEP,RIFLE_X=MID_X+COLUMN_STEP;
    private static final int SIDE_WIDTH=PISTOL_X-9;
    private static final ResourceLocation[] PORTRAITS={
        ResourceLocation.fromNamespaceAndPath("pixelstrike","textures/gui/locker_t.png"),
        ResourceLocation.fromNamespaceAndPath("pixelstrike","textures/gui/locker_ct.png")};
    private static final ResourceLocation[] HANDS={
        ResourceLocation.fromNamespaceAndPath("pixelstrike","textures/gui/locker_t_hands.png"),
        ResourceLocation.fromNamespaceAndPath("pixelstrike","textures/gui/locker_ct_hands.png")};
    private final ItemStack shears=new ItemStack(Items.SHEARS),tnt=new ItemStack(Items.TNT);
    private enum Popup {NONE,KINDS,MODELS,OPTIONS,SWAP,INSPECT}
    private record Hit(int x,int y,int w,int h,Runnable run) {
        boolean inside(double mx,double my) {return mx>=x && mx<x+w && my>=y && my<y+h;}
    }
    private final Font font=Minecraft.getInstance().font;
    private final List<Hit> hits=new ArrayList<>();
    private final Map<String,LockerIcon> icons=new HashMap<>();
    private LockerCatalog catalog;
    private List<Item> choices,shown;
    private int side=1,slot=-1,row,mx,my,menuX,menuY,menuOffset,swap;
    private Kind filter=ALL;
    private Popup popup=Popup.NONE;
    private Item picked;
    private GunPreview preview;
    private String model="";
    private String hint;

    LockerPanel(CompoundTag data) {accept(data);}
    void accept(CompoundTag n) {
        catalog=new LockerCatalog(n);
        preview=null;
        popup=Popup.NONE;
        hits.clear();
        refresh();
    }
    void music(CompoundTag n){catalog.music(n);}
    private void select(Kind group,int target) {
        filter=group;
        slot=target;
        row=0;
        model="";
        popup=Popup.NONE;
        refresh();
    }
    private void refresh(){
        choices=catalog.items.stream().filter(i->i.matches(filter,side)).toList();
        if(choices.stream().noneMatch(it->it.key().equals(model))) model="";
        shown=model.isEmpty()?choices:choices.stream().filter(it->it.key().equals(model)).toList();
        row=Math.min(row,maxRow());
    }
    private int maxRow(){return Math.max(0,(shown.size()+5)/6-2);}
    boolean back(){
        if(popup==Popup.NONE) return false;
        preview=null;
        popup=Popup.NONE;
        hits.clear();
        return true;
    }
    boolean scroll(double x,double y,double amount){
        if(amount==0 || y<45 || y>=306 || x<0 || x>=550) return false;
        if(preview!=null) {
            preview.zoom(amount,x,y);
            return true;
        }
        int step=amount>0?-1:1;
        if(popup==Popup.MODELS) menuOffset=Math.max(0,Math.min(choices.size()+1-8,menuOffset+step));
        else if(popup==Popup.NONE) row=Math.max(0,Math.min(maxRow(),row+step));
        else return false;
        hits.clear();
        return true;
    }
    boolean drag(double dx,double dy){return preview!=null && preview.drag(dx,dy);}
    boolean release(){return preview!=null && preview.release();}
    boolean click(double x,double y,int button){
        if(button==1) return back();
        if(preview!=null && preview.press(x,y,button)) return true;
        if(button!=0) return false;
        for(int i=hits.size()-1;i>=0;i--) {
            var hit=hits.get(i);
            if(hit.inside(x,y)) {
                hits.clear();
                hit.run.run();
                return true;
            }
        }
        return back();
    }
    private boolean button(int x,int y,int w,int h,Runnable action){
        var hit=new Hit(x,y,w,h,action);
        hits.add(hit);
        return hit.inside(mx,my);
    }
    private static String tr(String key,String fallback,Object... args){
        return RoomChrome.text("locker."+key,fallback,args).getString();
    }
    private static int tint(int side){return side==1?ICE:GOLD;}
    private int tint(){return tint(side);}
    private void label(GuiGraphics g,String value,int x,int y,int width,int ink) {
        g.drawString(font,MapScreen.shorten(font,value,width),x,y,ink,false);
    }
    private void outline(GuiGraphics g,int x,int y,int w,int h,int ink){
        g.fill(x,y,x+w,y+1,ink); g.fill(x,y+h-1,x+w,y+h,ink);
        g.fill(x,y,x+1,y+h,ink); g.fill(x+w-1,y,x+w,y+h,ink);
    }
    private int stripe(Item item){
        if(item.kind()==MUSIC) return ACCENT;
        if(item.kind()==KNIFE) return 0xfff66d66;
        return switch(item.kind()) {
            case PISTOL -> 0xff78c9f1;
            case MID -> 0xff748af7;
            default -> 0xffc185ee;
        };
    }

    void draw(GuiGraphics g,int x,int y) {
        hits.clear();
        hint=null;
        mx=popup==Popup.NONE?x:-1;
        my=popup==Popup.NONE?y:-1;
        g.fillGradient(0,45,550,182,side==1?0xff2b4664:0xff504539,side==1?0xff192c47:0xff322e2c);
        int edge=side==1?549-SIDE_WIDTH:SIDE_WIDTH;
        g.fill(side==1?550-SIDE_WIDTH:0,45,side==1?550:SIDE_WIDTH,182,0x66081122);
        g.fill(edge,45,edge+1,182,tint());
        figure(g,1);figure(g,0);
        filter(g,START,PISTOL_X,47);
        slot(g,side,START,0,PISTOL_X,58,SLOT_WIDTH,17);
        filter(g,PISTOL,PISTOL_X,75);
        filter(g,MID,MID_X,47);
        filter(g,RIFLE,RIFLE_X,47);
        for(int i=0;i<5;i++){
            slot(g,side,PISTOL,i,PISTOL_X,86+i*19,SLOT_WIDTH,17);
            slot(g,side,MID,i,MID_X,58+i*25,SLOT_WIDTH,21);
            slot(g,side,RIFLE,i,RIFLE_X,58+i*25,SLOT_WIDTH,21);
        }
        gallery(g);
        if(popup!=Popup.NONE){
            hits.clear();
            mx=x;my=y;
            g.pose().pushPose();g.pose().translate(0,0,350);
            if(popup==Popup.KINDS || popup==Popup.MODELS) dropdown(g);
            else if(popup==Popup.INSPECT) inspect(g);
            else options(g);
            g.pose().popPose();
        } else if(hint!=null) {
            int w=Math.min(font.width(hint)+10,312),left=Math.min(mx+6,546-w);
            int top=my<277?my+10:my-17;
            g.pose().pushPose();g.pose().translate(0,0,350);
            g.fill(left,top,left+w,top+15,0xff101021);
            label(g,hint,left+5,top+4,w-8,WHITE);
            g.pose().popPose();
        }
    }

    private void figure(GuiGraphics g,int s){
        int center=SIDE_WIDTH/2+14,cx=s==1?center:550-center,x=cx-50;
        boolean active=side==s;
        boolean over=button(x,47,100,133,()->{if(side!=s){side=s;select(ALL,-1);}});
        String badge=tr("equipTeam","装备 %s",team(s));
        int half=font.width(badge)/2+6;
        if(active) g.fill(cx-half,49,cx+half,62,tint(s));
        else outline(g,cx-half,49,half*2,13,0xff7c7880);
        g.drawCenteredString(font,badge,cx,52,active?INK:tint(s));
        // Only the character brightens on hover. The background and divider follow selection.
        RenderSystem.enableBlend();
        float value=over?1.14f:active?1:.84f;
        g.setColor(value,value,value,over || active?1:.53f);
        int sw=s==1?438:440;
        g.blit(PORTRAITS[s],cx-39,64,78,116,0f,0f,sw,654,sw,654);
        // Vanilla GUI items add 150 to Z. Keep them between the portrait and fingers.
        boolean ct=s==1;
        var pose=g.pose();
        pose.pushPose();
        pose.translate(cx+(ct?25:-7),64+(ct?34:50),-100);
        pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(ct?-12f:-6f));
        float scale=(ct?25f:35f)/16f;
        pose.scale(scale,scale,1);
        g.renderItem(ct?shears:tnt,-8,-8);
        pose.popPose();
        RenderSystem.enableBlend();
        g.setColor(value,value,value,over || active?1:.53f);
        pose.pushPose();
        pose.translate(0,0,100);
        g.blit(HANDS[s],cx-39,64,78,116,0f,0f,sw,654,sw,654);
        pose.popPose();
        g.setColor(1,1,1,1);
        RenderSystem.disableBlend();
        int rail=s==1?4:517;
        if(catalog.equipped(s,PRIMARY,0)!=null) slot(g,s,PRIMARY,0,rail,72,29,24);
        slot(g,s,KNIFE,0,rail,99,29,24);
        slot(g,s,MUSIC,0,rail,126,29,24);
    }
    private void funnel(GuiGraphics g,int x,int y,int color){
        g.fill(x,y,x+7,y+1,color);g.fill(x+1,y+1,x+6,y+2,color);
        g.fill(x+2,y+2,x+5,y+3,color);g.fill(x+3,y+3,x+5,y+6,color);
    }
    private void filter(GuiGraphics g,Kind k,int x,int y) {
        boolean on=k==filter,over=button(x,y,SLOT_WIDTH,11,()->select(on?ALL:k,-1));
        if(on) g.fill(x,y,x+SLOT_WIDTH,y+11,tint());
        funnel(g,x+3,y+2,on?INK:tint());
        label(g,k.title(),x+13,y+1,SLOT_WIDTH-15,on?INK:over?0xffffffff:tint());
    }
    private void slot(GuiGraphics g,int s,Kind kind,int index,int x,int y,int w,int h) {
        var item=catalog.equipped(s,kind,index);
        boolean on=s==side && filter==kind && (slot==index || !kind.gun());
        boolean over=button(x,y,w,h,()->{side=s;select(on?ALL:kind,on?-1:index);});
        g.fill(x,y,x+w,y+h,over?0x2ad3e1ff:0x54080d20);
        if(item!=null){
            icon(g,item,x+w/2,y+h/2,w-7,h-3);
            g.fill(x,y+h-1,x+w,y+h,stripe(item));
            if(over) hint=item.fullName()+(kind.gun()?"   $"+item.price():"");
        } else g.drawCenteredString(font,"+",x+w/2,y+h/2-4,MUTED);
        if(on) outline(g,x,y,w,h,tint());
    }
    private void icon(GuiGraphics g,Item item,int cx,int cy,int w,int h){
        if(item.song()!=null){
            icons.computeIfAbsent(item.song().id,k->LockerIcon.cover(item.song()))
                    .drawCover(g,item.song(),cx,cy,w,h);
            return;
        }
        var icon=item.kind().gun()?icons.computeIfAbsent(item.id(),LockerIcon::gun):LockerIcon.ITEM;
        icon.draw(g,item.stack(),cx,cy,w,h);
    }

    private void gallery(GuiGraphics g){
        g.fillGradient(0,182,550,306,0xff26283c,0xff191b2d);
        g.fill(0,182,550,183,0xff465067);
        funnel(g,9,191,WHITE);
        selector(g,21,88,filter.title(),Popup.KINDS);
        if(filter!=ALL && choices.size()>1) {
            selector(g,114,130,model.isEmpty()?tr("allModels","所有款式"):shown.get(0).fullName(),Popup.MODELS);
        }
        if(filter!=ALL){
            int x=choices.size()>1?247:112;
            boolean over=button(x,186,16,15,()->select(ALL,-1));
            g.drawCenteredString(font,"×",x+8,190,over?WHITE:MUTED);
        }
        String count=tr("count","%s 件物品",shown.size());
        int right=542;
        if(maxRow()>0) {
            right=502;
            for(int i=0;i<2;i++){
                int target=row+(i==0?-1:1),x=507+i*18;
                boolean can=target>=0 && target<=maxRow();
                boolean over=can && button(x,186,16,15,()->row=target);
                g.fill(x,186,x+16,201,over?0xff5d6078:0xff36384b);
                int dir=i==0?1:-1;
                for(int j=0;j<4;j++) {
                    int y=193+dir*(j-1);
                    g.fill(x+7-j,y,x+9+j,y+1,can?WHITE:0xff606173);
                }
            }
        }
        g.drawString(font,count,right-font.width(count),190,MUTED,false);
        if(shown.isEmpty()) g.drawCenteredString(font,tr("empty","暂无可用物品"),275,248,MUTED);
        for(int i=0;i<Math.min(12,shown.size()-row*6);i++){
            var item=shown.get(row*6+i);
            int x=9+i%6*90,y=205+i/6*50;
            boolean over=button(x,y,81,47,()->{
                picked=item;
                menuX=x<275?x+84:x-145;
                menuY=y;
                popup=Popup.OPTIONS;
            });
            g.fillGradient(x,y,x+81,y+28,over?0xff565b74:0xff404355,over?0xff757a92:0xff5c6076);
            icon(g,item,x+40,y+14,72,24);
            g.fill(x,y+28,x+81,y+29,stripe(item));
            int edge=x+80;
            for(int s=0;s<2;s++) if(catalog.worn(item,s)){
                int width=font.width(team(s))+3;
                edge-=width;
                g.fill(edge,y+1,edge+width,y+11,0xff121426);
                g.drawString(font,team(s),edge+2,y+2,tint(s),false);
                edge--;
            }
            label(g,item.name(),x,y+31,81,over?tint():WHITE);
            label(g,item.subhead(),x,y+40,81,MUTED);
            if(over && (font.width(item.name())>81 || font.width(item.subhead())>81)) hint=item.fullName();
        }
    }
    private void selector(GuiGraphics g,int x,int w,String title,Popup type){
        boolean over=button(x,186,w,15,()->{menuOffset=0;popup=type;});
        g.fill(x,186,x+w,201,over?0xff52536b:0xff393b50);
        outline(g,x,186,w,15,popup==type?tint():0xff515367);
        label(g,title,x+5,190,w-20,WHITE);
        RoomChrome.icon(g,RoomChrome.DOWN,x+w-12,190,8,WHITE);
    }
    private void dropdown(GuiGraphics g){
        boolean kinds=popup==Popup.KINDS;
        int size=kinds?Kind.values().length:choices.size()+1;
        int x=kinds?21:114,w=kinds?88:130;
        int rows=Math.min(size,8),top=184-rows*15;
        g.fill(x,top,x+w,184,0xff17192b);
        for(int i=0;i<rows;i++){
            int n=menuOffset+i,y=top+i*15;
            Kind group=kinds?Kind.values()[n]:null;
            Item item=kinds || n==0?null:choices.get(n-1);
            String key=item==null?"":item.key();
            String name=kinds?group.title():item==null?tr("allModels","所有款式"):item.fullName();
            boolean on=kinds?group==filter:model.equals(key);
            boolean over=button(x,y,w,15,()->{
                if(kinds) select(group,-1);
                else {model=key;row=0;popup=Popup.NONE;refresh();}
            });
            if(on || over) g.fill(x,y,x+w,y+15,over?0xff45465c:0xff34354b);
            label(g,name,x+5,y+4,w-10,on?tint():WHITE);
        }
        if(size>rows){
            int h=rows*15,l=rows*h/size,ty=top+(h-l)*menuOffset/(size-rows);
            g.fill(x+w-2,ty,x+w,ty+l,ACCENT);
        }
    }
    private record Action(String title,boolean disabled,Runnable run){}
    private void options(GuiGraphics g){
        var actions=new ArrayList<Action>();
        if(popup==Popup.SWAP){
            for(int i=0;i<5;i++) {
                int index=i;
                var old=catalog.equipped(swap,picked.kind(),i);
                String name=old==null?tr("emptySlot","空位"):old.name();
                actions.add(new Action((index+1)+"   "+name,false,()->setSlot(swap,index)));
                if(old==null) break;
            }
        }else{
            actions.add(new Action(tr("inspect","查看"),false,()->{
                preview=picked.kind().gun()?new GunPreview(picked.stack()):null;
                popup=Popup.INSPECT;
            }));
            if(picked.song()!=null){
                boolean worn=catalog.worn(picked,side);
                actions.add(new Action(worn?tr("worn","已装备"):tr("equip","装备"),worn,
                        ()->equip("music",0,picked.song().id)));
            }else for(int s:new int[]{side,1-side}) if(picked.usable(s)){
                Kind kind=picked.kind();
                if(kind==KNIFE) {
                    actions.add(new Action(tr("equipTeam","装备 %s",team(s)),catalog.worn(picked,s),
                            ()->equip("roomKnife",s,picked.key())));
                }else{
                    if(picked.starting(s)){
                        Kind starter=kind==PISTOL?START:PRIMARY;
                        actions.add(new Action(team(s)+"   "+starter.title(),catalog.equipped(s,starter,0)==picked,
                                ()->equip("roomStart",s*2+(kind==PISTOL?1:0),picked.key())));
                    }
                    actions.add(new Action(tr("equipTeam","装备 %s",team(s)),picked.data().getByte(team(s))>0,()->{
                        if(filter==kind && side==s && slot>=0) setSlot(s,slot);
                        else {popup=Popup.SWAP;swap=s;}
                    }));
                }
            }
        }
        int h=actions.size()*18+20,y=Math.min(301-h,menuY),x=menuX;
        g.fill(x+2,y+3,x+144,y+h+3,0x90101119);
        g.fill(x,y,x+142,y+h,0xff151727);
        String title=popup==Popup.SWAP?team(swap)+"   "+tr("replace","选择替换位置"):picked.fullName();
        label(g,title,x+6,y+5,130,ACCENT);
        g.fill(x+4,y+17,x+138,y+18,0xff34364b);
        y+=19;
        for(var action:actions) {
            boolean over=!action.disabled && button(x,y,142,18,action.run);
            if(over) g.fill(x,y,x+142,y+18,0xff3b3d57);
            label(g,action.title,x+6,y+5,action.disabled?117:130,action.disabled?MUTED:WHITE);
            if(action.disabled) g.drawString(font,"✓",x+126,y+5,tint(),false);
            y+=18;
        }
    }
    private void setSlot(int s,int target) {
        // When the catalog contains fewer than five weapons, new entries append without gaps.
        while(target>0 && catalog.equipped(s,picked.kind(),target-1)==null) target--;
        equip("roomSet",s*30+picked.kind().group()*10+target,picked.key());
    }
    private void equip(String action,int code,String key){
        popup=Popup.NONE;
        request(action,code,key);
    }
    private void control(GuiGraphics g,int x,int w,String text,Runnable action) {
        boolean over=button(x,267,w,18,action);
        g.fill(x,267,x+w,285,over?0xff454661:0xff303249);
        g.drawCenteredString(font,text,x+w/2,272,over?WHITE:0xffd6d9e8);
    }
    private void inspect(GuiGraphics g){
        g.fill(0,45,550,306,0xba070913);
        button(38,54,474,241,()->{});
        g.fillGradient(38,54,512,164,0xff30364e,0xff4b5670);
        g.fillGradient(38,164,512,295,0xff4b5670,0xff13172a);
        g.fill(38,54,512,56,stripe(picked));
        g.drawCenteredString(font,MapScreen.shorten(font,picked.fullName(),450),275,65,WHITE);
        if(preview!=null) {
            preview.draw(g);
            control(g,50,20,"<",()->preview.turn(-30));
            control(g,72,52,net.minecraft.network.chat.Component.translatable("controls.reset").getString(),preview::reset);
            control(g,126,20,">",()->preview.turn(30));
            control(g,404,20,"-",()->preview.zoom(-1));
            control(g,426,52,preview.percent()+"%",preview::reset);
            control(g,480,20,"+",()->preview.zoom(1));
        } else icon(g,picked,275,168,332,144);
        control(g,239,72,tr("close","关闭"),this::back);
    }
}
