// Deterministic pixel materials, UV packing and orthographic icons. No art dependencies.
import { crc32, deflateSync } from 'node:zlib';

const clamp = (x,lo=0,hi=1) => Math.max(lo,Math.min(hi,x));
const canvas = (w,h) => ({w,h,rgba: Buffer.alloc(w*h*4)});
function uint(n) {
    const b=Buffer.alloc(4);
    b.writeUInt32BE(n);
    return b;
}
function chunk(name,data) {
    const bytes=Buffer.concat([Buffer.from(name),data]);
    return Buffer.concat([uint(data.length),bytes,uint(crc32(bytes))]);
}
export function png({w,h,rgba}) {
    const rows=Buffer.alloc((w*4+1)*h);
    for (let y=0;y<h;y++) rgba.copy(rows,1+y*(w*4+1),y*w*4,(y+1)*w*4);
    return Buffer.concat([
        Buffer.from('89504e470d0a1a0a','hex'),
        chunk('IHDR',Buffer.concat([uint(w),uint(h),Buffer.from([8,6,0,0,0])])),
        chunk('IDAT',deflateSync(rows,{level:9})),chunk('IEND',Buffer.alloc(0))
    ]);
}

// Broad, hand-picked value bands. Use large texels and let the geometry carry the bevels.
const wood = [0x241713,0x34221a,0x413027,0x503a30,0x594236,0x654c3d,0x765b48,
    0x886b54,0x9e7c5e,0xb79174,0xd1ac90,0xe1c1a8];
const grip = [0x241b21,0x33232a,0x39292e,0x423034,0x4b3738,0x563d3d,0x624949,0x745555];
const steel = [0x111116,0x17171c,0x1e1f24,0x27282d,0x303136,0x38393e,0x414249,
    0x4c4d54,0x595b63,0x6a6d76,0x81838e,0x9c9ea9,0xb5b8c1,0xd3d5d9];
const brass = [0x614227,0x81532d,0x996535,0xb88142,0xd8a965,0xedc886];
const tones = {
    walnut:[wood,4],toe:[wood,3],comb:[wood,9],honey:[wood,7],wood:[wood,5],upper:[wood,4],
    resin:[grip,4],check:[grip,3],brass:[brass,3],copper:[brass,1],
    blue:[steel,5],steel:[steel,6],edge:[steel,7],dark:[steel,2],pin:[steel,9],
    glint:[steel,10],crown:[steel,11],seam:[steel,2],
    // AK cover only. Leave the carrier and the aluminium magazine highlights alone.
    coverTop:[steel,10],facet:[steel,6],coverLip:[steel,9],cap:[steel,4],coverShadow:[steel,0],
    well:[steel,4],carrier:[steel,9],plate:[steel,3],rivet:[steel,1],stamp:[steel,7],
    mag:[steel,3],rib:[steel,6],channel:[steel,1],rim:[steel,5]
};
const axes = {west:[2,1], east:[2,1], up:[0,2], down:[0,2], north:[0,1], south:[0,1]};
function hash(x,y) {
    let n=Math.imul(x,374761393)+Math.imul(y,668265263);
    n=Math.imul(n ^ n>>>13,1274126177);
    return ((n ^ n>>>16)>>>0)/4294967296;
}
function paint(tex,tile) {
    const {m,w,h,side,x,y,plank}=tile;
    const [ramp,base]=tones[m];
    const top=side==='up', bottom=side==='down';
    const profile=side==='west';
    for (let j=0;j<h;j++) for (let i=0;i<w;i++) {
        let u=top||bottom?j:i, v=top||bottom?i:j;
        if (plank) {
            // The grain crosses the separate faces of the stock without restarting.
            const z=(i+.5-w/2)*plank.sign, down=j+.5-h/2;
            u=Math.floor(plank.u+plank.cos*z+plank.sin*down);
            v=Math.floor(plank.v+plank.cos*down-plank.sin*z);
        }
        let n=base+(top?1:bottom?-2:profile?0:-1);
        let tint=0;
        if (ramp===wood) {
            // Long grain, with the same value on adjacent pieces of the same plank.
            const grain=hash(Math.floor((u+v*2)/7),v);
            tint=grain<.24 ? -5 : grain>.8 ? 5 : 0;
            if (plank && m==='walnut') n+=v<14?1:v>=17?-1:0;
            if (profile && m==='wood') n+=j===0?2:-1;
            if (profile && m==='upper' && j===h-1) n--;
        } else if (m==='check' && profile) {
            n+=(u+v)%2;
        } else if (ramp===steel) {
            // Let the bevels define the bright lines. Keep small faces solid and
            // use only broad, low-contrast steps along the length of long faces.
            const length=profile ? w : top||bottom ? h : 0;
            if (length>=12) {
                tint=u<length*.25 ? -3 : u<length*.65 ? 2 : 0;
                if (profile && h>=3 && (m==='blue'||m==='steel'))
                    n+=j===0 ? 1 : j===h-1 ? -1 : 0;
            }
            if (m==='mag' && profile) n+=i===w-1?-1:i===0?1:0;
            if (m==='rib' && profile && j===0) n++;
        }
        const rgb=ramp[clamp(n,0,ramp.length-1)]+tint*0x010101;
        tex.rgba.writeUInt32BE(rgb*256+255,4*((y+j)*tex.w+x+i));
    }
    // One texel of bleed on each edge for linear filtering.
    for (let j=-1;j<=h;j++) for (let i=-1;i<=w;i++) {
        if (j>=0 && j<h && i>=0 && i<w) continue;
        const src=4*((y+clamp(j,0,h-1))*tex.w+x+clamp(i,0,w-1));
        tex.rgba.copy(tex.rgba,4*((y+j)*tex.w+x+i),src,src+4);
    }
}

export const density=2;
export function atlas(bones) {
    const tiles=new Map();
    for (const b of bones) for (const cube of b.cubes??[]) {
        const m=cube.material;
        delete cube.material;
        cube.uv={};
        for (const [face,[a,b]] of Object.entries(axes)) {
            const side=face==='east'?'west':face==='south'?'north':face;
            const size=i=>Math.max(1,Math.round(cube.size[i]*density));
            const w=size(a),h=size(b);
            let plank;
            if (side==='west' && tones[m][0]===wood) {
                const pitch=(cube.rotation?.[0]??0)*Math.PI/180;
                plank={sin:Math.sin(pitch),cos:Math.cos(pitch),sign:face==='west'?1:-1,
                    u:density*(cube.origin[2]+cube.size[2]/2),v:density*(15-cube.origin[1]-cube.size[1]/2)};
            }
            const key=JSON.stringify([m,side,w,h,plank]);
            if (!tiles.has(key)) tiles.set(key,{m,side,w,h,plank,uv:[]});
            cube.uv[face]={uv:tiles.get(key).uv,uv_size:[w,h]};
        }
    }
    const tex=canvas(128,128);
    let left=1,top=1,row=0;
    for (const t of [...tiles.values()].sort((a,b)=>b.h-a.h||b.w-a.w)) {
        if (left+t.w>=tex.w) {
            top+=row+2;
            left=1;
            row=0;
        }
        if (top+t.h>=tex.h) throw Error('Atlas overflow: '+top);
        t.uv.push(left,top);
        t.x=left;
        t.y=top;
        paint(tex,t);
        row=Math.max(row,t.h);
        left+=t.w+2;
    }
    console.log(tiles.size,'material tiles, height',top+row);
    return tex;
}


// Orthographic rasterizer for the HUD silhouette and inventory thumbnail.
// Boxes in this rig rotate about their centres. Bones are at rest.
function turn(v,k,degrees) {
    const i=(k+1)%3,j=(k+2)%3;
    const a=degrees*Math.PI/180,c=Math.cos(a),s=Math.sin(a);
    [v[i],v[j]]=[c*v[i]-s*v[j], s*v[i]+c*v[j]];
}
function downsample(im,n) {
    const out=canvas(im.w/n,im.h/n);
    for (let y=0;y<out.h;y++) for (let x=0;x<out.w;x++) {
        const dst=(x+y*out.w)*4;
        const sum=[0,0,0];
        let count=0;
        for (let j=0;j<n;j++) for (let i=0;i<n;i++) {
            const src=4*((n*y+j)*im.w+n*x+i);
            if (im.rgba[src+3]===0) continue;
            count++;
            for (let c=0;c<3;c++) sum[c]+=im.rgba[src+c];
        }
        if (!count) continue;
        for (let c=0;c<3;c++) out.rgba[dst+c]=Math.round(sum[c]/count);
        out.rgba[dst+3]=Math.round(255*count/(n*n));
    }
    return out;
}
export function render(bones,tex,w,h,{angle=0,yaw=0,elevation=0,margin=0,mask=false,icon=false,samples=4}={}) {
    const view=([x,y,z])=>{
        const p=[z,-y,x];
        turn(p,1,-yaw);
        turn(p,0,elevation);
        turn(p,2,angle);
        return p;
    };
    const faces=[];
    for (const b of bones) for (const cube of b.cubes??[]) {
        const centre=cube.origin.map((n,i)=>n+cube.size[i]/2);
        const [rx,ry,rz]=cube.rotation??[0,0,0];
        function vertex(coords) {
            const point=coords.map((n,i)=>n*cube.size[i]/2);
            turn(point,0,-rx);
            turn(point,1,ry);
            turn(point,2,-rz);
            return view(point.map((n,i)=>centre[i]+n));
        }
        for (const [face,[u,v]] of Object.entries(axes)) {
            const s=['west','up','south'].includes(face)?1:-1;
            const q=[0,0,0];
            q[3-u-v]=s;
            const p=(a,b)=>{
                q[u]=(face==='east'||face==='south'?-a:a);
                q[v]=-b;
                return vertex(q);
            };
            faces.push({corners:[p(-1,-1),p(1,-1),p(-1,1),p(1,1)],tile:cube.uv[face]});
        }
    }
    const all=faces.flatMap(f=>f.corners);
    const min=[0,1].map(i=>Math.min(...all.map(p=>p[i])));
    const max=[0,1].map(i=>Math.max(...all.map(p=>p[i])));
    const scale=samples*Math.min((w-2*margin)/(max[0]-min[0]),(h-2*margin)/(max[1]-min[1]));
    const out=canvas(w*samples,h*samples);
    const depth=new Float32Array(out.w*out.h).fill(-Infinity);
    for (const {corners,tile} of faces) {
        const points=corners.map(([x,y,z])=>[
            out.w/2+scale*(x-(min[0]+max[0])/2),
            out.h/2+scale*(y-(min[1]+max[1])/2),z
        ]);
        const [p,q,r]=points;
        const [ax,ay,az]=q.map((n,i)=>n-p[i]), [bx,by,bz]=r.map((n,i)=>n-p[i]);
        const det=ax*by-ay*bx;
        if (Math.abs(det)<1e-6) continue;
        const from=[0,1].map(i=>Math.max(0,Math.floor(Math.min(...points.map(p=>p[i])))));
        const to=[0,1].map(i=>Math.ceil(Math.max(...points.map(p=>p[i]))));
        const light=icon?1.39:1;
        for (let y=from[1];y<to[1];y++) for (let x=from[0];x<to[0];x++) {
            const dx=x+.5-p[0],dy=y+.5-p[1];
            const u=(dx*by-dy*bx)/det,v=(dy*ax-dx*ay)/det;
            if (u<0 || v<0 || u>=1 || v>=1) continue;
            const z=p[2]+u*az+v*bz;
            const i=y*out.w+x;
            if (z<depth[i]) continue;
            depth[i]=z;
            const tx=tile.uv[0]+Math.floor(u*tile.uv_size[0]);
            const ty=tile.uv[1]+Math.floor(v*tile.uv_size[1]);
            const j=ty*tex.w+tx;
            for (let c=0;c<3;c++) out.rgba[4*i+c]=mask?255:Math.min(255,tex.rgba[j*4+c]*light);
            out.rgba[4*i+3]=255;
        }
    }
    return downsample(out,samples);
}
