package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;

public class TeamStackTest {
    private static AABB player(double x,double y,double z,double height) {
        return new AABB(x-.3,y,z-.3,x+.3,y+height,z+.3);
    }

    public static void main(String[] args) {
        var standing=player(0,0,0,1.8f);
        var crouched=player(0,0,0,1.5f);
        var upper=player(.12,0,0,1.8f);
        assert !TeamStack.climbing(upper,crouched,true);
        assert !TeamStack.climbing(upper.move(0,.42,0),standing,false);
        assert TeamStack.step(upper.move(0,1,0),crouched)==0;

        // Normal jump from the same floor. Push stops during ascent, but
        // a standing teammate is too tall to mount from this height.
        for(double dy=.42;dy>0;dy=(dy-.08)*.98) {
            upper=upper.move(0,dy,0);
            assert TeamStack.climbing(upper,crouched,true);
        }
        assert TeamStack.step(upper,standing)==0;
        double step=TeamStack.step(upper,crouched);
        assert step>0 && step<.26;
        upper=upper.move(0,step,0);
        assert TeamStack.touching(upper,crouched);
        assert TeamStack.climbing(upper,standing,false);
        upper=upper.move(0,TeamStack.step(upper,standing),0);
        assert TeamStack.touching(upper,standing);
        assert TeamStack.step(upper,standing)==0;

        // Native entity collision should stop a fall at the exact top and permit jumping off.
        var head=Shapes.create(standing);
        assert head.collide(Direction.Axis.Y,upper,-.0784)==0;
        assert head.collide(Direction.Axis.Y,upper,.42)==.42;
        assert Math.abs(head.collide(Direction.Axis.Y,upper.move(0,.42,0),-1)+.42)<1e-6;
        assert !TeamStack.touching(upper.move(0,.01,0),standing);
        assert !TeamStack.touching(upper,crouched);
        for(var away:new AABB[]{upper.move(.6,0,0),upper.move(0,0,-.7)}) {
            assert !TeamStack.touching(away,standing);
            assert TeamStack.step(away.move(0,-.2,0),standing)==0;
            assert head.collide(Direction.Axis.Y,away,-.0784)==-.0784;
        }
        System.out.println("Team stack tests passed");
    }
}
