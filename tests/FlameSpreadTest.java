package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import java.util.function.Function;

public class FlameSpreadTest {
    public static void main(String[] args) {
        var impact=new Vec3(.5,1.04,.5);
        Function<BlockPos,Vec3> flat=p->p.getY()==0?Vec3.atBottomCenterOf(p).add(0,1.08,0):null;
        var field=FlameSpread.from(impact,flat,(a,b)->true);
        assert field.size()==81;
        assert field.stream().allMatch(v->v.subtract(impact).horizontalDistanceSqr()<=25);
        var steps=FlameSpread.from(impact,p->p.getY()==p.getX() && p.getZ()==0?
                Vec3.atBottomCenterOf(p).add(0,1.08,0):null,(a,b)->true);
        assert steps.size()==11 && steps.stream().anyMatch(p->p.y>6) && steps.stream().anyMatch(p->p.y< -3);
        assert FlameSpread.from(impact,p->null,(a,b)->true).isEmpty();
        assert FlameSpread.from(impact,flat,(a,b)->false).isEmpty();
        var walls=FlameSpread.from(impact,p->p.getX()==1 || p.getX()==-1?
                (p.getY()==2?Vec3.atBottomCenterOf(p).add(0,1.08,0):null):flat.apply(p),(a,b)->true);
        assert walls.size()==11;
        assert FlameSpread.from(impact,p->p.getX()==1?null:flat.apply(p),(a,b)->b.z<2).stream()
                .noneMatch(v->v.x>1 || v.z>2);
    }
}
