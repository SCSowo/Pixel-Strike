package io.github.scsowo.pixelstrike.demo;

import java.util.LinkedHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Small server-session cache of bot post outcomes. Never stores player locations. */
final class BotPosts {
    private final LinkedHashMap<BlockPos,Integer> scores=new LinkedHashMap<>(64,.75f,true);

    void record(Vec3 post,int delta) {
        var key=BlockPos.containing(post);
        scores.put(key,Math.max(-6,Math.min(6,scores.getOrDefault(key,0)+delta)));
        if(scores.size()>128) scores.remove(scores.keySet().iterator().next());
    }
    int bonus(Vec3 post) {return scores.getOrDefault(BlockPos.containing(post),0);}
    void decay() {
        scores.replaceAll((p,v)->v-Integer.signum(v));
        scores.values().removeIf(v->v==0);
    }
}
