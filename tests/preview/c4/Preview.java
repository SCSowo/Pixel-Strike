import io.github.scsowo.pixelstrike.client.*;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import java.awt.*;
import java.awt.image.*;
import java.io.*;
import javax.imageio.ImageIO;
import java.util.*;

public class Preview extends ActionMesh {
    static final int W=1440,H=810;
    BufferedImage im=new BufferedImage(W,H,BufferedImage.TYPE_3BYTE_BGR);
    byte[] pixels=((DataBufferByte)im.getRaster().getDataBuffer()).getData();
    int[] skin;
    BufferedImage shears;
    boolean slim;
    float[] depth=new float[W*H];
    float[] X=new float[4],Y=new float[4],Z=new float[4],U=new float[4],V=new float[4];
    int k,x0,y0,w,h,tint;
    Matrix4f vp;
    Vector4f pt=new Vector4f();
    float red,green,blue;
    boolean back,rest;
    String out;
    Font font=new Font("Microsoft YaHei",Font.BOLD,24),latin=new Font("Bahnschrift",Font.PLAIN,22);
    Preview(String path,String folder) throws Exception {
        var tex=ImageIO.read(new File(path));
        skin=tex.getRGB(0,0,64,64,null,0,64);
        var tool=System.getProperty("preview.shears");
        if(tool!=null) shears=ImageIO.read(new File(tool));
        slim=(skin[20*64+55]>>>24)==0 && (skin[30*64+55]>>>24)==0;
        out=folder;
    }
    public void block(Matrix4f m) {box(m,0,-3.3f,0,8,8,8,-2);}
    public void shears(Matrix4f m) {
        // The standalone renderer has no game item registry. A local sprite is optional.
        if(shears!=null) box(m,0,0,0,1,1,1f/16,-3);
    }
    protected void vertex(Vector3f p,Vector3f n,float u,float v,int color) {
        vp.transform(pt.set(p,1));
        if(pt.w<.2f) back=true;
        Z[k]=1/Math.max(.1f,pt.w);
        X[k]=x0+w*.5f*(1+pt.x*Z[k]);
        Y[k]=y0+h*.5f*(1-pt.y*Z[k]);
        U[k]=u*Z[k];V[k]=v*Z[k];
        if(++k<4)return;
        k=0;
        if(!back) {
            float light=.67f+.38f*Math.max(0,-.48f*n.x+.82f*n.y-.34f*n.z);
            float rim=Math.max(0,n.x*.7f+n.z*.7f);
            red=light;green=light+.08f*rim;blue=light+.18f*rim+.04f;
            if(color==0x56ffe1||color==0xffb647) red=green=blue=1.12f;
            tint=color;
            tri(0,1,2);tri(0,2,3);
        }
        back=false;
    }
    void tri(int a,int b,int c) {
        float dx1=X[b]-X[a],dy1=Y[b]-Y[a],dx2=X[c]-X[a],dy2=Y[c]-Y[a],det=dx1*dy2-dx2*dy1;
        if(det>=-.0001f)return;
        int l=Math.max(x0,(int)Math.min(X[a],Math.min(X[b],X[c]))),r=Math.min(x0+w-1,(int)Math.max(X[a],Math.max(X[b],X[c])));
        int t=Math.max(y0,(int)Math.min(Y[a],Math.min(Y[b],Y[c]))),bot=Math.min(y0+h-1,(int)Math.max(Y[a],Math.max(Y[b],Y[c])));
        for(int y=t;y<=bot;y++) for(int x=l;x<=r;x++){
            int idx=y*W+x;
            float xRel=x+.5f-X[a],yRel=y+.5f-Y[a];
            float j=(xRel*dy2-yRel*dx2)/det,m=(yRel*dx1-xRel*dy1)/det,i=1-j-m;
            if(i<-.00001f||j<-.00001f||m<-.00001f)continue;
            float z=Z[a]*i+Z[b]*j+Z[c]*m;
            if(z<=depth[idx])continue;
            int col=tint;
            if(tint==-2) {
                int u=Math.min(15,(int)((U[a]*i+U[b]*j+U[c]*m)/z)%16),v=Math.min(15,(int)((V[a]*i+V[b]*j+V[c]*m)/z)%16);
                int edge=Math.min(Math.min(v,15-v),Math.min(u,15-u));
                int rnd=(u*6563+v*271+u*v*8609+932)%39;
                int lum=edge==0?142:edge==1?228:edge==2?177:192;
                col=(Math.min(255,lum+rnd)<<16)|((edge==1?31:4)+rnd/3)<<8|12;
            }
            if(tint==-3) {
                float u=(U[a]*i+U[b]*j+U[c]*m)/z;
                float v=(V[a]*i+V[b]*j+V[c]*m)/z;
                if(u<48 || v<16 || v>=32) continue;
                col=shears.getRGB(Math.min(shears.getWidth()-1,(int)((u-48)*shears.getWidth()/16)),
                        (int)((v-16)*shears.getHeight()/16));
                if((col>>>24)<100)continue;
            }
            if(tint==-1) {
                int u=Math.min(63,(int)((U[a]*i+U[b]*j+U[c]*m)/z)),v=Math.min(63,(int)((V[a]*i+V[b]*j+V[c]*m)/z));
                col=skin[v*64+u];
                if((col>>>24)<100)continue;
            }
            depth[idx]=z;
            int bidx=idx*3;
            pixels[bidx]=(byte)Math.min(255,(col&255)*blue);
            pixels[bidx+1]=(byte)Math.min(255,(col>>8&255)*green);
            pixels[bidx+2]=(byte)Math.min(255,(col>>16&255)*red);
        }
    }
    void body(ActionRig rig) {
        var m=new Matrix4f();
        var head=new Matrix4f().translate(0,24-5.8f*rig.bend,-3*rig.bend).rotateX(-.45f-.22f*rig.bend).translate(0,4,0);
        skin(head,0,0,0,8,8,8,0,0,0);
        skin(head,0,0,0,8,8,8,32,0,1);
        m.translate(0,24-5.1f*rig.bend,0).rotateX(-.58f*rig.bend).translate(0,-24,0);
        skin(m,0,18,0,8,12,4,16,16,0);
        skin(m,0,18,0,8,12,4,16,32,.5f);
        for(int s:new int[]{-1,1}) {
            var leg=new Matrix4f().translate(s*2,12,3*rig.bend).rotateX(.085f*s);
            skin(leg,0,-6,0,4,12,4,s==1?0:16,s==1?16:48,0);
            skin(leg,0,-6,0,4,12,4,0,s==1?32:48,.5f);
        }
    }
    void view(Graphics2D g,boolean first,ActionRig rig,float tick,float progress) {
        x0=first?34:809;y0=108;w=first?762:597;h=606;
        if(!first) rig=new ActionRig(rest?64:rig.plant?64:rig.kit?100:200,rest?64-Math.min(12,tick):tick,true);
        var clip=g.getClip();
        g.setClip(x0,y0,w,h);
        g.setPaint(new GradientPaint(0,y0,new Color(0x33495b),0,y0+h,new Color(0x162431)));
        g.fillRect(x0,y0,w,h);
        var gra=new RadialGradientPaint(x0+w*.53f,y0+h*.43f,w*.58f,new float[]{0,1},new Color[]{new Color(0x454e7c88,true),new Color(0,true)});
        g.setPaint(gra);
        g.fillRect(x0,y0,w,h);
        int horizon=y0+(first?116:375);
        g.setColor(new Color(0x16232e));
        g.fillRect(x0,horizon-5,w,5);
        g.setColor(new Color(0x25b9d5de,true));
        for(int i=0;i<7;i++)g.fillRect(x0+18+i*147,y0,1,horizon-y0-5);
        for(int i=-12;i<=12;i++)g.drawLine(x0+w/2+i*50,horizon,x0+w/2+i*310,y0+h);
        for(float row=13;row<y0+h-horizon;row*=1.66f)g.fillRect(x0,horizon+(int)row,w,1);
        if(!first) {

            float ang=.65f+.13f*(float)Math.sin(progress*Math.PI*2-.75f);
            float radius=57+1.5f*rig.bend;
            vp=new Matrix4f().perspective(.605f,(float)w/h,.1f,120).lookAt(-radius*(float)Math.sin(ang),48-8*rig.bend,-radius*(float)Math.cos(ang),0,18-5.35f*rig.bend,-2-3*rig.bend,0,1,0);
            ellipse(g,0,0,2,131,46);
            ellipse(g,0,0,-10.4f,120,46);
            if(rest) glow(g,tick);
            body(rig);
        } else {
            vp=ActionRig.firstView((float)w/h);
            if(rest) {
                vp=new Matrix4f().perspective(.86f,(float)w/h,.1f,100).lookAt(7,22,8,0,4,-10.4f,0,1,0);
                ellipse(g,0,0,-10.4f,176,67);
                glow(g,tick);
            }
        }
        if(rest) {
            var a=new Matrix4f().translation(0,7.3f+2.56f*(float)Math.pow(Math.max(0,1-tick/4),2),-10.4f);
            block(a);
            rig.left.set(-6.5f,12.5f-6*rig.bend,-2.9f-6*rig.bend);
            rig.right.set(6.5f,12.5f-6*rig.bend,-2.9f-6*rig.bend);
        } else rig.draw(this);
        if(!rest || !first) {arm(rig,true,first,slim,true);arm(rig,false,first,slim,true);}
        g.setClip(clip);
        g.setColor(new Color(0xe3111e2b,true));g.fillRoundRect(x0+19,y0+18,148,40,8,8);
        g.setFont(font.deriveFont(18f));g.setColor(Color.WHITE);
        g.drawString(first?"第一视角":"第三视角",x0+35,y0+45);
        g.setFont(latin.deriveFont(16f));g.setColor(new Color(0x89abbd));g.drawString(first?"01":"02",x0+129,y0+44);
    }
    void ellipse(Graphics2D g,float ax,float ay,float az,int rx,int ry) {
        vp.transform(pt.set(ax,ay,az,1));
        int x=(int)(x0+w*.5*(1+pt.x/pt.w)),y=(int)(y0+h*.5*(1-pt.y/pt.w));
        g.setColor(new Color(0x3c061219,true));
        for(int i=0;i<9;i++)g.fillOval(x-rx+i*6,y-ry+i*2,2*rx-i*12,2*ry-i*4);
    }
    void glow(Graphics2D g,float t) {
        vp.transform(pt.set(0,0,-10.4f,1));
        int x=(int)(x0+w*.5*(1+pt.x/pt.w)),y=(int)(y0+h*.5*(1-pt.y/pt.w));
        int alpha=(int)(110+140*Math.exp(-.38f*(t%20)));
        g.setPaint(new RadialGradientPaint(x,y,w*.35f,new float[]{0,1},new Color[]{new Color(255,40,14,alpha),new Color(245,43,12,0)}));
        g.fillRect(x0,y0,w,h);
    }
    void frame(int scene,float t) {
        rest=scene==3;
        if(rest)scene=0;
        int ticks=new int[]{64,100,200}[scene];
        if(rest)ticks=32;
        var rig=new ActionRig(ticks,t);
        Arrays.fill(depth,0);
        var g=im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0xb141e));g.fillRect(0,0,W,H);
        int accent=scene==0?0xffac4c:scene==1?0x5ce8cc:0x80bfff;
        g.setColor(new Color(accent));g.fillRect(35,31,6,49);
        g.setFont(latin.deriveFont(Font.BOLD,27f));g.drawString("PIXEL STRIKE",57,52);
        g.setFont(latin.deriveFont(15f));g.setColor(new Color(0x829bae));g.drawString("C4   /   MOTION STUDY",58,78);
        String[] names={"下包","有钳拆包","徒手拆包"};
        for(int i=0;i<3;i++){
            int x=802+i*204;
            if(i==scene){g.setColor(new Color(0x1d303e));g.fillRoundRect(x,30,190,52,8,8);}
            g.setColor(new Color(i==scene?accent:0x647e94));
            g.setFont(latin.deriveFont(19f));g.drawString("0"+(i+1),x+23,63);
            g.setFont(font.deriveFont(21f));g.drawString(names[i],x+65,64);
        }
        g.setColor(Color.WHITE);g.setFont(font.deriveFont(27f));g.drawString(rest?"落地，红光随提示音脉动":new String[]{"激活红石块，俯身安放","破开外壳，用钳子取出引信","徒手拆壳，旋出引信"}[scene],299,66);
        view(g,true,rig,t,t/ticks);view(g,false,rig,t,t/ticks);
        g.setColor(new Color(0x30404e));g.fillRect(35,758,1107,6);
        g.setColor(new Color(accent));g.fillRect(35,758,(int)(1107*t/ticks),6);
        g.setFont(latin.deriveFont(29f));g.drawString(String.format(Locale.ROOT,"%05.2f",t/20),1180,770);
        g.setFont(latin.deriveFont(23f));g.setColor(new Color(0xacc1cf));g.drawString(String.format(Locale.ROOT,"/  %05.2f  s",ticks/20f),1282,769);
        g.dispose();
    }
    public static void main(String[] args)throws Exception{
        var p=new Preview(args[0],args[1]);
        int[] length={64,100,200,32};
        if(args.length==2) {
            System.out.println("slim "+p.slim);
            for(int i=0;i<4;i++){p.frame(i,new int[]{12,59,53,20}[i]);ImageIO.write(p.im,"png",new File(args[1]+"/view"+i+".png"));}
        } else {
            var process=new ProcessBuilder("ffmpeg","-hide_banner","-loglevel","error","-y","-f","rawvideo","-pix_fmt","bgr24","-s","1440x810","-r","30","-i","pipe:0","-c:v","libx264","-pix_fmt","yuv420p","-crf","16","-preset","veryfast","-movflags","+faststart",args[1]+"/C4.mp4").redirectError(ProcessBuilder.Redirect.INHERIT).start();
            try(var s=new BufferedOutputStream(process.getOutputStream(),1048576)){
                for(int i:new int[]{0,3,1,2}) for(int f=0;f<length[i]*1.5+(i==1||i==2?15:0);f++) {p.frame(i,Math.min(length[i],f*2/3f));s.write(p.pixels);}
            }
            if(process.waitFor()!=0)throw new IOException("encode");
        }
    }
}
