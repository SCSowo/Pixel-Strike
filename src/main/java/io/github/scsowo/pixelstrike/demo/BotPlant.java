package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** Sample a small set of legal sites once on approach. A failed search keeps the original route. */
final class BotPlant {
    private record Option(Vec3 pos,double score) {}
    static double score(int walls,int links,boolean longAngle,boolean exposed,double travel,boolean threat) {
        return walls*(threat?8:2) + Math.min(3,links)*(threat?1:5) + (longAngle?4:0)
                - (exposed?(threat?14:2):0) - travel*(threat?1.5:.65);
    }
    static Vec3 choose(Guards.Guard bot,Vec3 lane,int[] bounds,List<LivingEntity> friends,boolean threat) {
        var options=new ArrayList<Option>();
        int[] zone=bot.site;
        var centre=new BlockPos((zone[0]+zone[1])>>1,BlockPos.containing(bot.goal).getY(),(zone[4]+zone[5])>>1);
        for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++) {
            int x=i==0?centre.getX():zone[i<0?0:1],z=j==0?centre.getZ():zone[j<0?4:5];
            var feet=GuardPosts.stand(bot,new BlockPos(x,centre.getY(),z),bounds);
            if(feet==null || !Arena.inside(zone,BlockPos.containing(feet),false) || bot.distanceToSqr(feet)>16*16) continue;
            int links=0;
            boolean longAngle=false;
            for(var friend:friends) {
                if(friend==bot || !friend.isAlive() || friend.distanceToSqr(feet)>36*36
                        || !GuardPosts.visible(bot,friend.position(),feet.add(0,.45,0))) continue;
                links++;
                if(friend.distanceToSqr(feet)>14*14 && friend instanceof Guards.Guard mate
                        && mate.role==BotTactics.Role.SNIPER) longAngle=true;
            }
            boolean exposed=lane!=null && GuardPosts.visible(bot,feet,lane.add(0,1.4,0));
            options.add(new Option(feet,score(GuardPosts.walls(bot,feet),links,longAngle,exposed,
                    bot.position().distanceTo(feet),threat)));
        }
        options.sort(Comparator.comparingDouble(Option::score).reversed());
        for(int i=0;i<Math.min(2,options.size());i++) {
            var feet=options.get(i).pos;
            if(GuardPosts.reachable(bot,feet,bounds)!=null) return feet;
        }
        return bot.goal;
    }
}
