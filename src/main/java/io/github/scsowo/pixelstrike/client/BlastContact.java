package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;

import static io.github.scsowo.pixelstrike.client.BlastRenderer.vertex;

/** Additive light on the incident side of solid blocks, and short-lived incandescent chips. */
final class BlastContact {
    private static final int HOT = 0xffeef7, ROSE = 0xff2458, RED = 0xff0012;
    private BlastContact() {}

    static void draw(VertexConsumer out, Matrix4f m, BlastTerrain terrain, float age, float radius, float width,
                     BlastRenderer.Beam beam) {
        for (var wall : terrain.walls) {
            float t = (radius-wall.travel()) / 1.5f;
            float visible = beam.visibility(wall.x(),wall.z());
            if (visible <= 0) continue;
            float wash = width > 0 ? visible * .75f * clamp((width+3-wall.travel())/4) : 0;
            if (wash <= 0 && (t < -.45f || t >= 6)) continue;
            float floor = terrain.cy-.49f;
            // Each piece has its own arrival time and lift. The shorter, hotter pulse climbs
            // the face ahead of the fading red wash. Both stop at the actual top of the wall.
            float lift = 1 - (float) Math.exp(-Math.max(t,0)*1.3f);
            float pulse = visible * clamp((t+.45f)*2.4f) * clamp(1-t/6);
            float along = wall.x()*wall.nz() - wall.z()*wall.nx();
            if (wash>0) band(out,m,wall,-.5f,.5f,floor,0,0,RED,wash,wall.height(),wall.height(),RED,0);
            for (int i=0; i<4; i++) {
                float a=i*.25f-.5f, b=a+.25f;
                float h0=Math.min(wall.height(),height(along+a,age,lift));
                float h1=Math.min(wall.height(),height(along+b,age,lift));
                if (pulse<=0) continue;
                band(out,m,wall,a,b,floor,0,0,HOT,pulse,h0*.29f,h1*.29f,ROSE,.93f*pulse);
                band(out,m,wall,a,b,floor,h0*.29f,h1*.29f,ROSE,.93f*pulse,h0,h1,RED,0);
                float rim = pulse*pulse;
                band(out,m,wall,a,b,floor,h0*.5f,h1*.5f,RED,0,h0*.75f,h1*.75f,HOT,rim);
                band(out,m,wall,a,b,floor,h0*.75f,h1*.75f,HOT,rim,h0,h1,ROSE,0);
            }
        }
        for (var p : terrain.openings) {
            float t = age-p.tick();
            if (t < 0 || t >= 8) continue;
            float alpha = (1-t/8)*beam.visibility(p.x(),p.z());
            float angle = p.x()*8.71f + p.z()*15.23f;
            for (int i=0; i<3; i++) {
                float dx = (float)Math.cos(angle+2.1*i), dz = (float)Math.sin(angle+2.1*i);
                float x = p.x()+dx*t*.19f, z = p.z()+dz*t*.19f;
                float y = p.y()+t*(.24f+i*.1f)-t*t*.039f;
                float size = alpha*.095f;
                vertex(out,m,x,y+size,z,HOT,alpha);
                vertex(out,m,x-dz*size,y,z+dx*size,ROSE,alpha);
                vertex(out,m,x-dx*.35f,y-.34f,z-dz*.35f,RED,0);
                vertex(out,m,x+dz*size,y,z-dx*size,ROSE,alpha);
            }
        }
    }

    private static float height(float x,float age,float lift) {
        return .35f + lift * (2.35f + .36f*(float)Math.sin(x*2.7f-age*.7f)
                + .22f*(float)Math.sin(x*9.5f+age));
    }

    private static void band(VertexConsumer out,Matrix4f m,BlastTerrain.Wall wall,float a,float b,float floor,
                             float y0,float y1,int bottom,float low,float y2,float y3,int top,float high) {
        float x = wall.x()+.018f*wall.nx(), z = wall.z()+.018f*wall.nz();
        float x0=x+a*wall.nz(), z0=z-a*wall.nx(), x1=x+b*wall.nz(), z1=z-b*wall.nx();
        vertex(out,m,x0,floor+y0,z0,bottom,low);
        vertex(out,m,x1,floor+y1,z1,bottom,low);
        vertex(out,m,x1,floor+y3,z1,top,high);
        vertex(out,m,x0,floor+y2,z0,top,high);
    }

    static void ceiling(VertexConsumer out,Matrix4f m,BlastTerrain terrain,float width,float heat) {
        if (width <= 0) return;
        int r=Math.min(BlastTerrain.CORE,(int)Math.ceil(width+2));
        for (int x=-r; x<=r; x++) for (int z=-r; z<=r; z++) {
            float y=terrain.underside(x,z);
            if (y>=BlastTerrain.SKY || y>terrain.roof(0,0) || y<=0) continue;
            float u=x+terrain.cx, v=z+terrain.cz;
            if (!terrain.clear(u,v)) continue;
            float a=heat/(1+.12f*y);
            ceilingPoint(out,m,u-.5f,y,v-.5f,width,a);
            ceilingPoint(out,m,u+.5f,y,v-.5f,width,a);
            ceilingPoint(out,m,u+.5f,y,v+.5f,width,a);
            ceilingPoint(out,m,u-.5f,y,v+.5f,width,a);
        }
    }

    private static void ceilingPoint(VertexConsumer out,Matrix4f m,float x,float y,float z,float width,float a) {
        float d=(float)Math.hypot(x,z);
        vertex(out,m,x,y-.016f,z,d<1?HOT:RED,a*clamp(1-d/(width+2)));
    }

    private static float clamp(float v) { return Math.max(0,Math.min(1,v)); }
}
