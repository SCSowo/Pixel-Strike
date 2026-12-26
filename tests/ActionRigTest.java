package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.C4Item;
import io.github.scsowo.pixelstrike.demo.HoldClock;
import org.joml.*;

public class ActionRigTest extends ActionMesh {
    int blocks,vertices,panels;
    boolean lit,pliers;
    public void block(Matrix4f m) {
        assert m.isFinite();
        blocks++;
    }
    protected void vertex(Vector3f p,Vector3f n,float u,float v,int color) {
        assert p.isFinite() && n.isFinite();
        assert u>=0 && v>=0 && u<=64 && v<=64;
        if(color==-2) panels++;
        lit|=color==0x56ffe1;
        pliers|=color==0xffa516;
        vertices++;
    }

    public static void main(String[] args) {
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
                var floor=new ActionRigTest();
                world.ground(floor);
                assert !floor.pliers;
                if(duration==C4Item.PLANT_TICKS || t==0) {
                    assert floor.blocks==1 && floor.vertices==0;
                } else if(t>=duration*.36) {
                    assert floor.blocks==0 && floor.panels==3*24;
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
