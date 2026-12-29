// The reference frames were stretched from 4:3 to 16:9. In model space
// the length is Z. Keep the trigger hand, eye and animation origin fixed.
const lengthScale=(4/3)/(16/9);
const round=n=>+n.toFixed(5);
const rig=new Set(['root','camera','idle_view','iron_view','lefthand','lefthand_pos','righthand','righthand_pos']);

export function correctLength(id,near,far,attachments=[]) {
    const grip=id==='ak47'?7.45:-1.65;
    const point=([x,y,z])=>[x,y,round(grip+(z-grip)*lengthScale)];
    const bones=[...near,...far];
    for (const part of attachments) {
        bones.push(...part.near,...part.far);
        part.pivot=point(part.pivot);
    }
    for (const bone of bones) {
        if (!rig.has(bone.name)) bone.pivot=point(bone.pivot);
        for (const cube of bone.cubes??[]) {
            const size=cube.size;
            const center=point(cube.origin.map((v,i)=>v+size[i]/2));
            if (cube.pivot) cube.pivot=point(cube.pivot);
            const [pitch,yaw]=cube.rotation??[];
            if (yaw) resizeSlope(cube,1,0);
            else if (pitch) resizeSlope(cube,0,1);
            else size[2]=round(size[2]*lengthScale);
            cube.origin=center.map((v,i)=>round(v-size[i]/2));
        }
    }
}

// A shortened diagonal cannot retain its old angle. Project the long axis
// exactly, and scale the perpendicular thickness to preserve the new area.
function resizeSlope(cube,axis,cross) {
    const angle=cube.rotation[axis]*Math.PI/180;
    const along=cube.size[2]>=cube.size[cross];
    const c=Math.cos(angle)*(along?lengthScale:1);
    const s=Math.sin(angle)*(along?1:lengthScale);
    const projected=Math.hypot(c,s);
    const across=lengthScale/projected;
    cube.rotation[axis]=round(Math.atan2(s,c)*180/Math.PI);
    cube.size[2]=round(cube.size[2]*(along?projected:across));
    cube.size[cross]=round(cube.size[cross]*(along?across:projected));
}
