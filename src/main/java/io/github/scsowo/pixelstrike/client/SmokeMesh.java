package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Cache world-local slices. Camera rotation alone does not invalidate the mesh. */
final class SmokeMesh extends FogVolume implements AutoCloseable {
    private static final int[] NEAR={1,N,N*N},FAR={1,N/3,N/3*N/3};
    private VertexBuffer buffer;
    private int order=-1;
    private boolean empty;

    void draw(Matrix4f model,Vec3 eye) {
        var delta=cloud.center.subtract(eye);
        // The direction to the cloud stays fixed across turns. Near the edge, a
        // screen corner may look parallel to the primary planes, so cross them.
        int axis=Math.abs(delta.x)>Math.abs(delta.z)?0:2;
        if(Math.abs(delta.y)>Math.abs(axis==0?delta.x:delta.z)) axis=1;
        boolean crossed=bounds.contains(eye);
        int sides=(delta.x>0?1:0)|(delta.y>0?2:0)|(delta.z>0?4:0);
        int next=crossed?16+sides:axis*2+((sides>>axis)&1);
        if(prepare(distance>32*32 && !cloud.hasCuts()) || next!=order) {
            order=next;
            var b=Tesselator.getInstance().getBuilder();
            b.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
            if(crossed) {
                for(int a=0;a<3;a++) layers(b,a,(sides&(1<<a))!=0,true);
            } else layers(b,axis,(next&1)!=0,false);
            var mesh=b.endOrDiscardIfEmpty();
            empty=mesh==null;
            if(!empty) {
                if(buffer==null) buffer=new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
                buffer.bind();
                buffer.upload(mesh);
            }
        }
        if(empty) return;
        buffer.bind();
        var transform=new Matrix4f(RenderSystem.getModelViewMatrix()).mul(model)
                .translate((float)delta.x,(float)delta.y,(float)delta.z);
        buffer.drawWithShader(transform,RenderSystem.getProjectionMatrix(),RenderSystem.getShader());
    }

    private void layers(BufferBuilder b,int axis,boolean reverse,boolean crossed) {
        int n=size();
        int[] stride=n==N?NEAR:FAR;
        int du=stride[(axis+1)%3],dv=stride[(axis+2)%3];
        float step=step();
        for(int s=0;s<n;s++) {
            int k=reverse?n-1-s:s;
            // Crossed planes sample at twice the spacing along each of three axes.
            if(crossed && (k&1)==0) continue;
            float d=(k-n/2)*step;
            for(int j=0;j<n;j++) {
                int base=k*stride[axis]+j*dv;
                float v=(j-n/2-.5f)*step;
                for(int i=0;i<n;i++) {
                    int color=color(base+i*du);
                    if((color>>>24)==0) continue;
                    float u=(i-n/2-.5f)*step;
                    vertex(b,axis,d,u,v,color);
                    vertex(b,axis,d,u+step,v,color);
                    vertex(b,axis,d,u+step,v+step,color);
                    vertex(b,axis,d,u,v+step,color);
                }
            }
        }
    }

    private static void vertex(BufferBuilder b,int axis,float d,float u,float v,int color) {
        if(axis==0) b.vertex(d,u,v);
        else if(axis==1) b.vertex(v,d,u);
        else b.vertex(u,v,d);
        b.color(color).endVertex();
    }
    @Override public void close() {
        if(buffer!=null) buffer.close();
        buffer=null;
        order=-1;
    }
}
