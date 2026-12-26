package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.C4Item;
import io.github.scsowo.pixelstrike.demo.HoldClock;
import org.joml.*;

public class ActionRigTest extends ActionMesh {
    int blocks,vertices,panels;
    boolean lit,pliers;
    Vector3f center,core,tip,corner,hinge;
    public void block(Matrix4f m) {
        assert m.isFinite();
        center=m.transformPosition(0,-3.3f,0,new Vector3f());
        blocks++;
    }
    @Override public void shears(Matrix4f m) {
        assert m.isFinite() && !pliers;
        pliers=true;
        tip=m.transformPosition(.33f,.33f,0,new Vector3f());
    }
    @Override public void shell(Matrix4f m,float x,float y,float w,float h,int u,int v) {
        if(h==1.5f) {
            assert w==8 && corner==null;
            corner=m.transformPosition(3.14f,-.72f,3.32f,new Vector3f());
            hinge=m.transformPosition(-4,-.75f,-4,new Vector3f());
        }
        super.shell(m,x,y,w,h,u,v);
    }
    static ActionRigTest floor(int duration,int tick) {
        var mesh=new ActionRigTest();
        new ActionRig(duration,tick,true).ground(mesh);
        return mesh;
    }
    @Override public void box(Matrix4f m,float x,float y,float z,float w,float h,float d,int rgb) {
        if(w==3.8f) core=m.transformPosition(x,y,z,new Vector3f());
        super.box(m,x,y,z,w,h,d,rgb);
    }
    protected void vertex(Vector3f p,Vector3f n,float u,float v,int color) {
        assert p.isFinite() && n.isFinite();
        assert u>=0 && v>=0 && u<=64 && v<=64;
        if(color==-2) panels++;
        lit|=color==0x56ffe1;
        vertices++;
    }

    public static void main(String[] args) {
        var target=new ActionRig.Target(new Vector3f(3,6,-12),.48f,.9375f);
        var landing=new ActionRigTest();
        new ActionRig(64,64,true,target).draw(landing);
        assert landing.center.mul(target.modelScale()).distance(target.center())<.001f;
        var far=new Vector3f(-40,28,-50);
        var reach=ActionRig.contact(far);
        assert java.lang.Math.hypot(reach.x,reach.z)<=17.001 && reach.y==16;
        assert far.equals(new Vector3f(-40,28,-50));
        assert ActionRig.contact(new Vector3f(0,-3,5)).equals(new Vector3f(0,3,-5));
        // Bare hands must regrip twice. Both variants leave the same intact lid on the floor.
        assert floor(200,24).corner.y<floor(200,47).corner.y;
        assert floor(200,32).blocks==1 && floor(200,57).blocks==1;
        assert floor(100,22).corner.distance(floor(200,76).corner)<.001f;
        assert floor(100,100).corner.distance(floor(200,200).corner)<.001f;
        assert floor(100,100).corner.z < -4;
        for(int duration:new int[]{C4Item.PLANT_TICKS,HoldClock.KIT_DURATION,HoldClock.DURATION}) {
            for(int frame=0;frame<=duration*2;frame++) {
                float t=frame*.5f;
                var near=new ActionRig(duration,t);
                var world=new ActionRig(duration,t,true);
                assert near.open==world.open && near.extract==world.extract;
                assert near.right.isFinite() && near.left.isFinite();
                var hand=new ActionRigTest();
                near.draw(hand);
                assert hand.pliers==(duration==HoldClock.KIT_DURATION);
                if(hand.pliers && t>14 && t<=22) {
                    assert hand.tip.distance(hand.corner)<.01f;
                    assert hand.tip.distance(hand.hinge)>9;
                }
                if(hand.pliers && t>=64 && t<=94) {
                    assert hand.tip.distance(hand.core)<.4f;
                    var other=new ActionRigTest();
                    new ActionRig(duration,t,true,target).draw(other);
                    assert other.tip.distance(other.core)<.4f;
                }
                var floor=new ActionRigTest();
                world.ground(floor);
                assert !floor.pliers;
                if(duration==C4Item.PLANT_TICKS || t==0) {
                    assert floor.blocks==1 && floor.vertices==0;
                } else if(t>=duration*.36) {
                    assert floor.blocks==0 && floor.panels==2*24;
                    if(t==duration) assert !floor.lit && world.extract==1;
                    if(t==duration*.5) assert floor.lit;
                }
                hand.arm(near,true,true,true,true);
                hand.arm(near,false,true,false,true);
                assert hand.vertices%24==0;
            }
        }
        System.out.println("C4 placement, opening, tool and spent shell tests passed");
    }
}
