package io.github.scsowo.pixelstrike.client;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Model space is in skin pixels, +X to the operator's right, -Z forward. */
public final class ActionRig {
    public interface Mesh {
        void block(Matrix4f transform);
        void shears(Matrix4f transform);
        void shell(Matrix4f pose,float x,float y,float w,float h,int u,int v);
        void box(Matrix4f pose,float x,float y,float z,float w,float h,float d,int rgb);
    }
    public final Vector3f left=new Vector3f(),right=new Vector3f();
    private final Matrix4f board=new Matrix4f(),tool=new Matrix4f(),fuse=new Matrix4f();
    private final Matrix4f lid;
    public final boolean plant,kit;
    public final float bend,open,extract;
    private final float tick,progress;
    private static final int DARK=0x18212d, STEEL=0x526477, LED=0x56ffe1;

    private static float sin(float x) {return (float)Math.sin(x);}
    private static float smooth(float t) {
        t=Math.max(0,Math.min(1,t));
        return t*t*(3-2*t);
    }
    public ActionRig(int duration,float elapsed) {this(duration,elapsed,false);}
    public ActionRig(int duration,float elapsed,boolean third) {
        this(duration,elapsed,third,null);
    }
    /** Pose of the ground model in actor-local pixels, before the renderer's scale. */
    record Target(Vector3f center,float angle,float modelScale) {}
    ActionRig(int duration,float elapsed,boolean third,Target target) {
        plant=duration==64;
        kit=duration==100;
        tick=Math.min(duration,Math.max(0,elapsed));
        progress=tick/duration;
        // The shears give leverage on the first try. Bare hands lose their grip twice.
        float pry=plant?0:kit?smooth((tick-14)/8):
                .28f*smooth((tick-13)/11)*(1-smooth((tick-24)/8))
                +.55f*smooth((tick-34)/13)*(1-smooth((tick-48)/9))+smooth((tick-59)/17);
        float flip=plant?0:kit?smooth((tick-22)/13):smooth((tick-76)/21);
        float fall=kit?smooth((tick-30)/11):smooth((tick-89)/17);
        open=.22f*pry+.78f*flip;
        lid=plant?null:cover(pry,flip,fall);
        extract=plant?0:smooth((progress-.73f)/.22f);
        float grip=kit?smooth((tick-43)/21):smooth((tick-100)/30);
        bend=plant?smooth((tick-52)/12):smooth(tick/6);
        float lift=smooth(tick/7)*(plant?1-bend:1);
        float bob=sin(tick*.19f);
        board.translation(-.55f,16.65f+.13f*bob-4.6f*(1-lift),-9.15f+.18f*sin(tick*.12f))
                .rotateY(.24f+.035f*bob).rotateX(.15f+.04f*bob-.14f*(1-lift)).rotateZ(-.04f+.025f*sin(tick*.24f));
        if(third) {
            // Lower the held block with the crouching actor before reaching for the ground.
            board.m31(board.m31()-3.6f);
            var at=contact(target==null?null:target.center);
            var goal=new Matrix4f().scaling(target==null?1:1/target.modelScale).translate(at.x,at.y+3.3f,at.z);
            if(!plant) board.set(goal).rotateY(target==null?0:target.angle);
            else board.lerp(goal,bend);
        }
        float lit=kit?smooth((tick-29)/25):smooth((tick-92)/38);
        float twist=kit?0:sin((tick-6)*.25f)*.46f*lit*(1-extract);
        fuse.translation(1.3f*extract,-.33f+.92f*lit+2.2f*extract,.35f*extract)
                .rotateY(twist).rotateZ(extract*.44f);
        board.transformPosition(-4.15f+.95f*open,-.72f+1.38f*open,1.18f+.6f*pry,left);
        if(plant) {
            // Tap the intact cube in time with the six existing activation sounds.
            float key=Math.max(0,Math.min(5,(tick-12)/8));
            int i=(int)key;
            float mix=smooth(key-i);
            float x=column(i)+(column(Math.min(5,i+1))-column(i))*mix;
            float z=(i%2+(1-2*(i%2))*mix)*1.36f-.3f;
            float press=smooth(1-Math.abs(tick-12-8*Math.round((tick-12)/8f))/3.6f)
                    *smooth((tick-6)/3)*smooth((58-tick)/3);
            board.transformPosition(1.25f+x+2.6f*(1-lift),2.85f-1.42f*press,z+.95f,right);
        } else if(kit) {
            // Slip under the near right corner, press down the handles, then let the lid flip away.
            float insert=smooth(tick/12);
            float withdraw=smooth((tick-22)/14);
            float rock=sin((tick-34)*.32f)*(1-extract);
            var tip=corner(flip).transformPosition(3.14f,-.72f,3.32f,new Vector3f());
            tip.add(1.55f*(1-insert),2.15f*(1-insert),.76f*(1-insert));
            tip.lerp(new Vector3f(.52f,1.18f,.4f+.58f*rock),withdraw);
            tip.y+=1.44f*sin(withdraw*3.14159f);
            tool.set(board).translate(tip);
            tool.lerp(new Matrix4f(board).mul(fuse).translate(.23f,.17f,0),grip);
            tool.rotateY(-.28f+.12f*rock).rotateZ(.62f-.76f*pry+.54f*withdraw+.11f*rock).rotateX(-.47f);
            tool.transformPosition(5.9f,0,0,right);
            // ItemDisplayContext.NONE: the vanilla blades point towards the upper right.
            tool.translate(3.55f,0,0).rotateZ((float)Math.PI*.75f).scale(7.6f);
        } else {
            // Regrip the same corner as it settles, then follow the fuse as it twists out.
            float reach=smooth(tick/12);
            float withdraw=smooth((tick-76)/24);
            var hand=corner(flip).transformPosition(4.53f,-.26f,3.15f,new Vector3f());
            hand.add(1.25f*(1-reach),2.08f*(1-reach),.8f*sin(tick*.27f)*(1-pry));
            hand.lerp(new Vector3f(3.16f,1.36f,.65f),withdraw);
            hand.y+=1.92f*sin(withdraw*3.14159f);
            board.transformPosition(hand,right);
            right.lerp(new Matrix4f(board).mul(fuse).transformPosition(1.85f,1.92f,.15f,new Vector3f()),grip);
            left.y-=.46f*pry*(1-flip);
            left.z+=.48f*twist;
        }
    }
    private static final Matrix4f RAISED=cover(1,0,0);
    private Matrix4f corner(float flip) {
        return flip==0?lid:RAISED;
    }
    private static Matrix4f cover(float lift,float flip,float drop) {
        // First rock diagonally about the far left corner, then pivot around the back edge.
        return new Matrix4f().translation(-4,-.8f-5*drop,-4-.25f*flip)
                .rotateZ(.16f*lift*(1-flip)).rotateX(-.12f*lift-((float)Math.PI-.12f)*flip)
                .translate(4,.75f,4);
    }
    static Vector3f contact(Vector3f target) {
        if(target==null) return new Vector3f(0,4,-10.4f);
        float z=Math.min(-5,target.z);
        float scale=Math.min(1,17f/(float)Math.hypot(target.x,z));
        return new Vector3f(target.x*scale,Math.max(3,Math.min(16,target.y)),z*scale);
    }
    private static float column(int i) {return switch(i) {case 0,4 -> 1.35f; case 2,3 -> -1.35f; default -> 0;};}

    public void draw(Mesh m) {
        device(m,board);
        tool(m);
    }

    /** Ground model uses the same timeline as the close-up, anchored at the original block center. */
    public void ground(Mesh m) {device(m,new Matrix4f().translation(0,3.3f,0));}

    private void device(Mesh m,Matrix4f a) {
        if(open==0) {
            m.block(a);
            if(!plant && tick>5) {
                float gap=2.15f*smooth((tick-5)/7);
                m.box(a,4-gap*.5f,-.79f,4,gap,.13f,.05f,0x431425);
                m.box(a,4,-.79f,4-gap*.5f,.05f,.13f,gap,0x431425);
            }
            return;
        }
        m.shell(a,0,-4.05f,8,6.5f,0,3);
        m.shell(new Matrix4f(a).mul(lid),0,0,8,1.5f,0,0);
        // Keep the internals below the lid until there is room for them.
        if(open<.45f) a=new Matrix4f(a).translate(0,-1.18f*(1-smooth(open/.45f)),0);
        m.box(a,0,-.73f,0,7.6f,.26f,7.6f,DARK);
        for(int side=-1;side<=1;side+=2) {
            m.box(a,side*3.36f,-.32f,0,.48f,.72f,7,STEEL);
            m.box(a,0,-.34f,side*3.35f,6.44f,.67f,.44f,STEEL);
            m.box(a,side*2.35f,-.26f,0,.78f,.8f,3.54f,0xbd7824);
            for(int i=-1;i<=1;i++) {
                m.box(a,side*2.39f,.19f,i*1.24f,.9f,.25f,.5f,0xffc448);
                m.box(a,i*1.4f,-.32f,side*2.48f,.95f,.6f,.6f,extract>.9f?STEEL:0xf44532);
            }
        }
        if(progress>=1) return;
        // Stylised redstone fuse. The spent socket stays visibly empty after the round.
        var core=new Matrix4f(a).mul(fuse).scale(1-smooth((progress-.94f)/.06f));
        m.box(core,0,0,0,3.8f,.98f,1.15f,extract>.91f?STEEL:LED);
        for(int side=-1;side<=1;side+=2) {
            m.box(core,side*1.64f,0,0,.59f,1.42f,1.52f,0xe2ae49);
            m.box(core,side*.95f,0,0,.19f,1.09f,1.26f,0xe5fffa);
        }
    }

    public void tool(Mesh m) {
        if(kit) m.shears(tool);
    }

    // The same shoulder-to-hand direction drives vanilla player parts and the first-person sleeves.
    public static Matrix4f arm(Vector3f shoulder,Vector3f hand) {
        var delta=new Vector3f(hand).sub(shoulder);
        return new Matrix4f().translation(shoulder)
                .rotateY((float)Math.atan2(-delta.x,-delta.z))
                .rotateX((float)Math.atan2(Math.hypot(delta.x,delta.z),-delta.y))
                .scale(1,delta.length()/10,1);
    }
    public static Matrix4f firstView(float aspect) {
        return new Matrix4f().perspective((float)Math.toRadians(64),aspect,.1f,80)
                .rotateX(.37f).translate(0,-23.65f,-5.65f);
    }
}
