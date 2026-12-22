package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.function.*;

/** Walk connected surfaces, testing the step from the previous tile, not from the bottle. */
final class FlameSpread {
    static final int RADIUS=5;
    private static final int[] STEPS={0,1,-1};

    static List<Vec3> from(Vec3 impact,Function<BlockPos,Vec3> surface,BiPredicate<Vec3,Vec3> clear) {
        BlockPos origin=BlockPos.containing(impact);
        var queue=new ArrayDeque<BlockPos>();
        var points=new LinkedHashMap<BlockPos,Vec3>();
        for(int d=0;d<=3;d++) {
            var base=origin.below(d);
            var start=surface.apply(base);
            if(start==null || start.y>impact.y+.55) continue;
            if(!clear.test(impact,start)) break;
            points.put(base,start);
            queue.add(base);
            break;
        }
        var columns=new HashSet<BlockPos>();
        columns.add(origin);
        while(!queue.isEmpty()) {
            var base=queue.remove();
            var here=points.get(base);
            for(var dir:Direction.Plane.HORIZONTAL) {
                var next=base.relative(dir);
                int dx=next.getX()-origin.getX(),dz=next.getZ()-origin.getZ();
                var column=next.atY(origin.getY());
                if(dx*dx+dz*dz>RADIUS*RADIUS || columns.contains(column)) continue;
                for(int dy:STEPS) {
                    var candidate=next.above(dy);
                    var there=surface.apply(candidate);
                    if(there==null || Math.abs(here.y-there.y)>1.001 || !clear.test(here,there)) continue;
                    points.put(candidate,there);
                    queue.add(candidate);
                    columns.add(column);
                    break;
                }
            }
        }
        return List.copyOf(points.values());
    }
}
