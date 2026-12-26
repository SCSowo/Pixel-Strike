package io.github.scsowo.pixelstrike.demo;

import net.minecraft.nbt.*;
import java.util.UUID;

public class BotProfilesTest {
    static String key(UUID id) {return id.toString().replace("-","");}

    public static void main(String[] args) {
        var profiles=new BotProfiles();
        var roster=new BotRoster();
        var seats=new UUID[20];
        assert !profiles.edit("aiSave","Empty",0,true,roster,seats);
        for(int i:new int[]{0,2,5,6,10,15,16,19}) {
            seats[i]=UUID.randomUUID();
            if(i!=0 && i!=6) roster.add(seats[i]);
        }
        var human=seats[6];
        roster.rename(key(seats[2]),"北风");
        roster.cycle(key(seats[2]));
        roster.cycle(key(seats[10]));
        roster.cycle(key(seats[10]));
        roster.rename(key(seats[16]),"Keeper");
        var expected=roster.snapshot(seats,true);
        assert expected.size()==2;
        assert !profiles.edit("aiSave"," ",0,true,roster,seats);
        assert !profiles.edit("aiSave","x§y",0,true,roster,seats);
        assert !profiles.edit("aiSave","X".repeat(25),0,true,roster,seats);
        String name="阵容: Alpha";
        assert profiles.edit("aiSave",name,0,true,roster,seats);
        assert profiles.isDirty();
        assert !profiles.edit("aiSave",name,1,true,roster,seats);
        assert !profiles.edit("aiOverwrite","Unknown",1,true,roster,seats);
        assert !profiles.edit("aiUse",name,0,false,roster,seats);
        var tag=profiles.save(new CompoundTag());
        profiles=BotProfiles.load(tag);
        assert !profiles.isDirty() && profiles.revision()==1;
        roster.rename(key(seats[2]),"Changed");
        assert profiles.edit("aiUse",name,1,false,roster,seats);
        assert roster.snapshot(seats,false).subList(0,2).equals(expected);
        assert roster.nickname(seats[5]).equals("北风") && roster.skill(seats[5])==2;
        assert roster.nickname(seats[15]).isEmpty() && roster.skill(seats[15])==3;
        assert roster.nickname(seats[16]).equals("Keeper");
        assert seats[6].equals(human) && !roster.ids().contains(human);
        assert profiles.edit("aiOverwrite",name,1,false,roster,seats);
        assert !profiles.edit("aiDelete",name,1,true,roster,seats);
        assert profiles.edit("aiUse",name,2,true,roster,seats);
        assert roster.snapshot(seats,true).equals(expected);
        assert profiles.edit("aiDelete",name,2,true,roster,seats);
        assert !profiles.edit("aiUse",name,3,true,roster,seats);
        tag.getList("entries",Tag.TAG_COMPOUND).getCompound(0).getList("members",Tag.TAG_COMPOUND)
                .getCompound(1).putInt("skill",4);
        assert !BotProfiles.load(tag).edit("aiUse",name,1,false,roster,seats);
        for(int i=0;i<BotProfiles.LIMIT;i++) assert profiles.edit("aiSave","p"+i,3+i,true,roster,seats);
        assert !profiles.edit("aiSave","extra",profiles.revision(),true,roster,seats);
        System.out.println("Named team profiles passed");
    }
}
