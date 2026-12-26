package io.github.scsowo.pixelstrike.client;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Shared cuboid geometry. UV coordinates are in pixels of a standard 64x64 skin. */
public abstract class ActionMesh implements ActionRig.Mesh {
    private final Vector3f[] points=new Vector3f[8];
    private final Vector3f normal=new Vector3f();
    protected ActionMesh() {
        for(int i=0;i<8;i++) points[i]=new Vector3f();
    }
    protected abstract void vertex(Vector3f point,Vector3f normal,float u,float v,int color);
    protected void shellFace(int x,int y,int z) {}

    private void quad(Matrix4f matrix,int a,int b,int c,int d,int u,int v,int w,int h,
                      int nx,int ny,int nz,int rgb) {
        if(rgb==-2) shellFace(nx,ny,nz);
        matrix.transformDirection(nx,ny,nz,normal).normalize();
        vertex(points[a],normal,u,v,rgb);
        vertex(points[b],normal,u,v+h,rgb);
        vertex(points[c],normal,u+w,v+h,rgb);
        vertex(points[d],normal,u+w,v,rgb);
    }
    private void corners(Matrix4f m,float x,float y,float z,float w,float h,float d) {
        for(int i=0;i<8;i++) m.transformPosition(x+((i&1)-.5f)*w,y+((i>>1&1)-.5f)*h,z+((i>>2)-.5f)*d,points[i]);
    }

    @Override public void box(Matrix4f m,float x,float y,float z,float w,float h,float d,int rgb) {
        corners(m,x,y,z,w,h,d);
        faces(m,0,0,16,16,16,rgb);
    }

    @Override public void shell(Matrix4f m,float x,float y,float w,float h,int u,int v) {
        corners(m,x,y,0,w,h,8);
        int pw=(int)(w*2),ph=(int)(h*2);
        quad(m,3,1,0,2,u,v,pw,ph,0,0,-1,-2);
        quad(m,6,4,5,7,16-pw-u,v,pw,ph,0,0,1,-2);
        quad(m,7,5,1,3,0,v,16,ph,1,0,0,-2);
        quad(m,2,0,4,6,0,v,16,ph,-1,0,0,-2);
        quad(m,2,6,7,3,16-pw-u,0,pw,16,0,1,0,-2);
        quad(m,4,0,1,5,16-pw-u,0,pw,16,0,-1,0,-2);
    }

    public void skin(Matrix4f m,float x,float y,float z,int w,int h,int d,int u,int v,float extra) {
        corners(m,x,y,z,w+extra,h+extra,d+extra);
        faces(m,u,v,w,h,d,-1);
    }

    private void faces(Matrix4f m,int u,int v,int w,int h,int d,int rgb) {
        quad(m,3,1,0,2,u+d,v+d,w,h,0,0,-1,rgb);
        quad(m,6,4,5,7,u+w+2*d,v+d,w,h,0,0,1,rgb);
        quad(m,7,5,1,3,u,v+d,d,h,1,0,0,rgb);
        quad(m,2,0,4,6,u+d+w,v+d,d,h,-1,0,0,rgb);
        quad(m,7,3,2,6,u+d,v,w,d,0,1,0,rgb);
        quad(m,1,5,4,0,u+d+w,v,w,d,0,-1,0,rgb);
    }

    public void arm(ActionRig rig,boolean right,boolean first,boolean slim,boolean sleeve) {
        int sign=right?1:-1;
        var shoulder=first?new Vector3f(sign*9,11.4f,-2.55f):new Vector3f(sign*5,22-6*rig.bend,-2*rig.bend);
        var transform=ActionRig.arm(shoulder,right?rig.right:rig.left);
        int w=slim?3:4;
        skin(transform,0,-4,0,w,12,4,right?40:32,right?16:48,0);
        if(sleeve) skin(transform,0,-4,0,w,12,4,right?40:48,right?32:48,.5f);
    }
}
