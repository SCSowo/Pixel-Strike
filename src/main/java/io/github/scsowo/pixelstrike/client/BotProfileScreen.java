package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.BotProfiles;
import io.github.scsowo.pixelstrike.demo.BotRoster;
import io.github.scsowo.pixelstrike.demo.MatchSeats;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static io.github.scsowo.pixelstrike.client.ArenaScreen.tr;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Live roster, named snapshots, and the members of the selected snapshot. */
final class BotProfileScreen extends MenuPage {
    private static final int ROWS=8;
    final ManagementScreen parent;
    private ListTag entries;
    private int revision,page,feedback;
    private boolean first=true,confirmDelete;
    private EditBox name;
    private Button save,apply,delete,prev,next;
    private final Button[] rows=new Button[ROWS];
    private final int[] slots=new int[MatchSeats.CASUAL];
    private final ItemStack tag=new ItemStack(Items.NAME_TAG);
    private int bots;

    BotProfileScreen(ManagementScreen parent,CompoundTag n) {
        super(tr("aiProfiles"));
        this.parent=parent;
        accept(n);
    }

    void accept(CompoundTag n) {
        entries=n.getCompound("aiProfiles").getList("entries",Tag.TAG_COMPOUND);
        revision=n.getInt("profileRevision");
        feedback="saved".equals(n.getString("msg"))?40:0;
        n.remove("aiProfiles");
        parent.update(n);
        confirmDelete=false;
        if(name!=null) {
            if(feedback>0) select();
            else update();
        }
    }
    void poll(CompoundTag n) {
        if(revision!=n.getInt("profileRevision")) parent.request("aiProfiles","");
        else update();
    }
    @Override public void onClose() {minecraft.setScreen(parent);}
    @Override public void tick() {
        parent.tick();
        name.tick();
        if(feedback>0) feedback--;
    }

    private String key() {return name.getValue().strip();}
    private int selected() {
        String key=key();
        for(int i=0;i<entries.size();i++) if(entries.getCompound(i).getString("name").equals(key)) return i;
        return -1;
    }
    private void submit(String action) {
        parent.request(action,(first?"t:":"ct:")+revision+":"+key());
    }
    private void select() {
        confirmDelete=false;
        int index=selected();
        if(index>=0) page=index/ROWS;
        update();
    }
    private void update() {
        boolean existing=selected()>=0;
        bots=0;
        for(int i=0;i<MatchSeats.PAGE*2;i++)
            if(MatchSeats.attacker(i)==first && parent.n.getBoolean("bot"+i)) slots[bots++]=i;
        save.setMessage(existing?tr("aiOverwrite"):GunEditor.text("save"));
        save.active=bots>0 && !key().isEmpty() && (existing || entries.size()<BotProfiles.LIMIT);
        apply.active=existing && (confirmDelete || bots>0);
        apply.setMessage(tr(confirmDelete?"spawn_back":"aiUse"));
        delete.active=existing;
        page=Math.max(0,Math.min(page,(entries.size()-1)/ROWS));
        prev.visible=next.visible=entries.size()>ROWS;
        prev.active=page>0;
        next.active=(page+1)*ROWS<entries.size();
        for(int row=0;row<ROWS;row++) {
            int index=page*ROWS+row;
            rows[row].visible=index<entries.size();
            if(rows[row].visible) rows[row].setMessage(Component.literal(
                    MapScreen.shorten(font,entries.getCompound(index).getString("name"),150)));
        }
    }
    @Override protected void init() {
        if(parent.width!=width || parent.height!=height) parent.resize(minecraft,width,height);
        parent.ai.init(this::addRenderableWidget,true);
        button(478,9,60,tr("spawn_back"),this::onClose);
        button(12,51,82,Component.literal(ReviewStats.Team.A.label()),()->{first=true;select();});
        button(98,51,82,Component.literal(ReviewStats.Team.B.label()),()->{first=false;select();});
        String current=name==null?"":name.getValue();
        name=addRenderableWidget(new EditBox(font,216,57,138,12,tr("aiProfileName")));
        name.setMaxLength(BotRoster.TEAM_LIMIT);
        name.setBordered(false);
        name.setTextColor(WHITE);
        name.setValue(current);
        for(int i=0;i<ROWS;i++) {
            int row=i;
            rows[i]=button(191,80+i*23,168,Component.empty(),()->{
                name.setValue(entries.getCompound(page*ROWS+row).getString("name"));
            });
        }
        prev=button(191,273,40,tr("prev"),()->{page--;update();});
        next=button(319,273,40,tr("next"),()->{page++;update();});
        save=action(12,273,168,20,ItemStack.EMPTY,GunEditor.text("save"),ACCENT,
                ()->submit(selected()<0?"aiSave":"aiOverwrite"));
        delete=button(370,273,74,tr("aiDelete"),()->{
            if(confirmDelete) submit("aiDelete");
            else {confirmDelete=true;update();}
        });
        apply=action(448,273,90,20,ItemStack.EMPTY,tr("aiUse"),ACCENT,()->{
            if(confirmDelete) select();
            else submit("aiUse");
        });
        name.setResponder(value->{feedback=0;select();});
        setInitialFocus(name);
        update();
    }
    private void member(GuiGraphics g,int x,int y,int height,int row,String nick,int skill,int ink) {
        g.fill(x,y,x+168,y+height-2,0xff1f2a3e);
        int mid=y+height/2-1;
        int number=row<bots?parent.n.getInt("number"+slots[row]):row+1;
        if(row<bots && parent.n.hasUUID("u"+slots[row])) {
            int size=height>20?18:12;
            MatchView.seatFace(g,minecraft,parent.n,slots[row],x+14-size/2,mid-size/2,size);
        }
        var label=tr("skill"+skill);
        int w=font.width(label);
        g.drawString(font,MapScreen.shorten(font,BotRoster.label(nick,number),130-w),x+28,mid-4,WHITE,false);
        g.drawString(font,label,x+163-w,mid-4,ink,false);
    }

    @Override void renderPage(GuiGraphics g,int mx,int my,float partial) {
        AdminTabs.heading(g,VanillaIcons.BOT,getTitle());
        if(feedback>0) g.drawString(font,tr("saved"),387,15,ACCENT,false);
        g.drawString(font,tr("aiProfileName"),191,39,MUTED,false);
        String count=entries.size()+" / "+BotProfiles.LIMIT;
        g.drawString(font,count,359-font.width(count),39,MUTED,false);
        g.fill(191,51,359,71,0xff0c1220);
        g.renderItem(tag,195,53);
        g.fill(191,70,359,71,name.isFocused()?ACCENT:MUTED);
        int ink=first?T:CT;
        int index=selected();
        var members=index<0?null:entries.getCompound(index).getList("members",Tag.TAG_COMPOUND);
        g.fill(370,51,538,71,SELECTED);
        g.drawCenteredString(font,index<0?"–":MapScreen.shorten(font,key(),158),454,57,ACCENT);
        int lines=Math.max(MatchSeats.COMPETITIVE,Math.max(bots,members==null?0:members.size()));
        int height=180/lines;
        g.fill(191,80,359,262,0xff111a29);
        for(int row=0;row<lines;row++) {
            int y=80+row*height;
            g.fill(12,y,180,y+height-2,0xff151e2d);
            g.fill(370,y,538,y+height-2,0xff151e2d);
            if(row<bots) {
                int slot=slots[row];
                member(g,12,y,height,row,parent.n.getString("p"+slot),parent.n.getInt("skill"+slot),ink);
            }
            if(members!=null && row<members.size()) {
                var bot=members.getCompound(row);
                member(g,370,y,height,row,bot.getString("name"),bot.getInt("skill"),row<bots?ACCENT:MUTED);
            }
        }
        g.fill(12,266,538,267,0xff36485f);
        if(prev.visible) g.drawCenteredString(font,(page+1)+" / "+((entries.size()+ROWS-1)/ROWS),275,279,MUTED);
        super.renderPage(g,mx,my,partial);
        int left=first?12:98;
        g.fill(left,71,left+82,73,ink);
        if(index>=0 && index/ROWS==page) {
            int y=80+index%ROWS*23;
            g.fill(191,y,194,y+20,ACCENT);
        }
        if(confirmDelete) g.renderOutline(370,273,74,20,T);
    }
}
