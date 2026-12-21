package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;

public class SmokeCloudTest {
    private static void advance(SmokeCloud s,int ticks) {
        for(int i=0;i<ticks;i++) assert !s.tick();
    }

    public static void main(String[] args) {
        var origin=new BlockPos(-120,70,520);
        var c=Vec3.atCenterOf(origin);
        var a=c.add(-9,.75,0);
        var b=c.add(9,.75,0);
        assert SmokeCloud.spread(origin,p->false)==null;
        // Both bars occupy the same cell column. Only the near side of the pane
        // is reachable, even when the far cell is closer to the hit.
        var pane=SmokeCloud.spreadFrom(c.add(0,0,.1),p->p.getZ()!=origin.getZ(),v->v.z<c.z);
        assert pane!=null && pane.center.equals(c.add(0,0,-1));
        advance(pane,24);
        assert pane.density(c.x,c.y,c.z+1)==0;
        assert SmokeCloud.spreadFrom(c,p->!p.equals(origin),v->false)==null;
        assert SmokeCloud.spreadFrom(c,p->false,v->true)==null;
        assert SmokeCloud.spreadFrom(c,p->true,v->false).center.equals(c);
        var slab=SmokeCloud.spreadFrom(c.add(0,.04,0),p->p.getY()>origin.getY(),v->true);
        assert slab!=null && slab.center.equals(c.add(0,1,0));

        // Clip the step, not the whole throw. Preserve a wall hit just inside
        // the boundary in both directions, including negative world coordinates.
        var end=RoundUtility.smokeEndpoint(c.add(0,0,-.56),c.add(0,0,.59),p->p.getZ()<=origin.getZ());
        assert end.z<c.z+.5 && end.z>c.z+.49;
        end=RoundUtility.smokeEndpoint(c.add(.55,0,0),c.add(-.6,0,0),p->p.getX()>=origin.getX());
        assert end.x>c.x-.5 && end.x<c.x-.49;

        var closed=SmokeCloud.spread(origin,p->p.getX()!=origin.getX()+1);
        advance(closed,25);
        assert closed.density(c.x+2,c.y,c.z)==0;
        assert closed.density(c.x-2,c.y,c.z)>0;
        var gap=SmokeCloud.spread(origin,p->p.getX()!=origin.getX()+1 || p.getZ()==origin.getZ()-1);
        advance(gap,25);
        assert gap.density(c.x+2,c.y,c.z)>0;
        assert gap.density(c.x+1,c.y,c.z)==0;

        var s=SmokeCloud.spread(origin,p->p.getY()>=origin.getY());
        assert s.density(c.x+3,c.y,c.z)==0;
        advance(s,24);
        assert s.density(c.x+3,c.y,c.z)>0;
        assert s.density(c.x,c.y-1,c.z)==0;
        assert s.extinguishes(c.add(2,0,0)) && !s.extinguishes(c.add(6,0,0));
        assert s.opticalDepth(a,b)>=1.3 && s.opticalDepth(b,a)>=1.3;
        assert !s.pierce(a,a) && !s.pierce(a.add(0,0,8),b.add(0,0,8));
        assert s.pierce(a,b);
        assert s.opticalDepth(a,b)==0;
        assert s.opticalDepth(a.add(0,0,1),b.add(0,0,1))>=1.3;
        var mirror=SmokeCloud.load(s.save());
        assert mirror.age()==s.age() && mirror.center.equals(s.center);
        assert mirror.opticalDepth(b,a)==0;
        advance(s,11);
        assert s.opticalDepth(a,b)>=1.3;
        assert !s.blast(c.add(30,0,0)) && s.blast(c);
        assert s.opticalDepth(a,b)<.2 && s.density(c.x,c.y,c.z+3)==0;
        for(int i=0;i<50;i++) assert s.pierce(a,b);
        assert s.save().getList("cuts",Tag.TAG_INT_ARRAY).size()==20;
        assert SmokeCloud.load(s.save()).density(c.x,c.y,c.z+3)==0;
        advance(s,42);
        assert s.opticalDepth(a,b)>=1.3 && s.save().getList("cuts",Tag.TAG_INT_ARRAY).isEmpty();
        advance(s,SmokeCloud.LIFE-s.age()-1);
        assert s.density(c.x,c.y,c.z)<.05;
        assert s.tick();
        assert s.opticalDepth(a,b)==0;

        Vec3 v=new Vec3(1,-2,0);
        var rebound=RoundUtility.bounce(v,new Vec3(0,1,0));
        assert rebound.y>0 && rebound.x>0 && rebound.lengthSqr()<v.lengthSqr();
        System.out.println("Smoke volume and bounce tests passed");
    }
}
