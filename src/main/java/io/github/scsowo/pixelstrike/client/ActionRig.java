package io.github.scsowo.pixelstrike.client;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Model space is in skin pixels, +X to the operator's right, -Z forward. */
public final class ActionRig {
    public interface Mesh {
        void block(Matrix4f transform);
        void shell(Matrix4f pose,float x,float y,float w,float h,int u,int v);
        void box(Matrix4f pose,float x,float y,float z,float w,float h,float d,int rgb);
    }
    public final Vector3f left=new Vector3f(),right=new Vector3f();
    private final Matrix4f board=new Matrix4f(),tool=new Matrix4f();
    public final boolean plant,kit;
    public final float bend,open,extract;
    private final float tick,progress,press,turn;
    private static final int DARK=0x18212d, STEEL=0x526477, LIGHT=0xc9e3eb, LED=0x56ffe1;

    private static float sin(float x) {return (float)Math.sin(x);}
    private static float smooth(float t) {
        t=Math.max(0,Math.min(1,t));
        return t*t*(3-2*t);
    }

    public ActionRig(int duration,float elapsed) {this(duration,elapsed,false);}
    public ActionRig(int duration,float elapsed,boolean third) {
        plant=duration==64;
        kit=duration==100;
        tick=Math.min(duration,Math.max(0,elapsed));
        progress=tick/duration;
        open=plant?0:smooth((progress-.14f)/.21f);
        extract=plant?0:smooth((progress-.73f)/.22f);
        bend=plant?smooth((tick-52)/12):smooth(tick/6);
        float lift=smooth(tick/7)*(plant?1-bend:1);
        float bob=sin(tick*.19f);
        board.translation(-.55f,16.65f+.13f*bob-4.6f*(1-lift),-9.15f+.18f*sin(tick*.12f))
                .rotateY(.24f+.035f*bob).rotateX(.15f+.04f*bob-.14f*(1-lift)).rotateZ(-.04f+.025f*sin(tick*.24f));
        if(third) {
            if(!plant) board.translation(0,7.3f,-10.4f);
            else board.lerp(new Matrix4f().translation(0,7.3f,-10.4f),bend);
        }
        float recoil=sin(open*3.14159f);
        board.transformPosition(-4.15f+.95f*open,-.72f+1.38f*open+2.9f*recoil,1.18f+2.7f*recoil,left);
        if(plant) {
            // Tap the intact cube in time with the six existing activation sounds.
            float key=Math.max(0,Math.min(5,(tick-12)/8));
            int i=(int)key;
            float mix=smooth(key-i);
            float x=column(i)+(column(Math.min(5,i+1))-column(i))*mix;
            float z=(i%2+(1-2*(i%2))*mix)*1.36f-.3f;
            press=smooth(1-Math.abs(tick-12-8*Math.round((tick-12)/8f))/3.6f)
                    *smooth((tick-6)/3)*smooth((58-tick)/3);
            turn=0;
            board.transformPosition(1.25f+x+2.6f*(1-lift),2.85f-1.42f*press,z+.95f,right);
        } else if(kit) {
            float beat=sin((tick-4)*.31415927f);
            press=smooth((beat+.45f)/1.45f);
            turn=0;
            tool.set(board).translate(1.45f+.52f*sin(.15f*tick)+1.25f*extract,
                            2.22f-1.02f*press+1.7f*extract+1.74f*recoil,.27f+.52f*sin(.29f*tick))
                    .rotateY(-.48f+.19f*sin(.17f*tick)).rotateZ(.19f+.16f*(1-press));
            tool.transformPosition(2.9f,.12f,0,right);
        } else {
            turn=sin((tick-6)*.25f);
            press=smooth((sin(tick*.5f)+1)*.5f);
            board.transformPosition(2.1f+1.28f*turn+extract,2.52f-.92f*press+1.7f*extract+1.74f*recoil,.5f+.94f*sin(tick*.25f+1.57f),right);
            left.y+=.42f*press;
            left.z+=.48f*turn;
        }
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
            if(plant) return;
            // Fracture line grows across the upper face before the two pieces separate.
            for(int i=0;i<16 && i<progress*115;i++) {
                float x=(i%5<2?-.21f:.16f);
                m.box(a,x,.716f,-3.75f+.5f*i,.22f,.048f,.53f,0x431425);
                if(i%5==2 || i%5==0) m.box(a,0,.72f,-3.75f+.5f*i,.58f,.055f,.2f,0x431425);
                if(i==6 || i==10) m.box(a,i==6?-1:1,.72f,-3.75f+.5f*i,1.8f,.05f,.22f,0x561825);
            }
            return;
        }
        m.shell(a,0,-4.05f,8,6.5f,0,3);
        for(int side=-1;side<=1;side+=2) {
            float fall=smooth((open-.35f)/.65f);
            var piece=new Matrix4f(a).translate(side*(2+3.55f*open),-.05f+1.45f*sin(open*3.14159f)-5.11f*fall,0)
                    .rotateZ(-side*1.48f*open);
            m.shell(piece,0,0,4,1.5f,side<0?8:0,0);
            // Small chips fly out briefly and disappear, with no item entities or world edits.
            if(open<1) for(int i=0;i<4;i++) {
                float size=(.22f+.12f*i)*sin(3.14159f*open);
                m.box(a,side*(1+open*(4+i)),.8f+sin(3.14159f*open)*(1+i*.65f)-open*open*3,
                        i*1.9f-2.7f,size,size,size,i%2==0?0xff3922:0xa91a21);
            }
        }
        m.box(a,0,-.73f,0,7.6f,.26f,7.6f,DARK);
        float lit=smooth((progress-.29f)/.25f);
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
        var core=new Matrix4f(a).translate(1.3f*extract,-.33f+.92f*lit+2.2f*extract,.35f*extract)
                .rotateY(kit?0:turn*.46f*lit).rotateZ(extract*.44f).scale(1-smooth((progress-.94f)/.06f));
        m.box(core,0,0,0,3.8f,.98f,1.15f,extract>.91f?STEEL:LED);
        for(int side=-1;side<=1;side+=2) {
            m.box(core,side*1.64f,0,0,.59f,1.42f,1.52f,0xe2ae49);
            m.box(core,side*.95f,0,0,.19f,1.09f,1.26f,0xe5fffa);
        }
    }

    public void tool(Mesh m) {
        if(!kit) return;
        for(int side:new int[]{-1,1}) {
            var lever=new Matrix4f(tool).rotateY(side*(.14f+.33f*(1-press)));
            m.box(lever,-.25f,0,0,3.86f,.49f,.44f,LIGHT);
            m.box(lever,-1.95f,0,side*.09f,.66f,.58f,.5f,STEEL);
            m.box(lever,2.27f,0,0,3.38f,.72f,.72f,0xffa516);
            m.box(lever,3.89f,0,0,.41f,.76f,.76f,DARK);
        }
        m.box(tool,0,0,0,1.16f,.88f,1.16f,DARK);
        m.box(tool,0,.5f,0,.63f,.21f,.63f,LED);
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
