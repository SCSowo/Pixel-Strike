// Pixel Strike M4 family. X points left, Y up, -Z forward.
import { mkdirSync, writeFileSync } from 'node:fs';
import { atlas, png, render } from '../ak47/surface.mjs';
import { correctLength } from '../rifle-proportions.mjs';

const output = new URL('../../src/main/resources/assets/pixelstrike/custom/pixelstrike_competitive/assets/pixelstrike/', import.meta.url);
const deg = Math.PI / 180;
const rounded = vector => vector.map(n => +n.toFixed(5));
const sides = [-1, 1];

export function mesh(lod) {
    const bones = [];
    let part;
    function bone(name, pivot, parent='root', rotation) {
        part = {name, pivot};
        if (parent) part.parent = parent;
        if (rotation) part.rotation = rotation;
        bones.push(part);
    }
    function box(material,x,y,z,w,h,d,pitch=0,roll=0,yaw=0) {
        const cube = {origin:rounded([x-w/2,y-h/2,z-d/2]),size:rounded([w,h,d]),material};
        if (pitch || roll || yaw) {
            cube.pivot = rounded([x,y,z]);
            cube.rotation = rounded([pitch,yaw,roll]);
        }
        (part.cubes ??= []).push(cube);
    }
    function beam(m,x,z1,y1,z2,y2,width,h) {
        box(m,x,(y1+y2)/2,(z1+z2)/2,width,h,Math.hypot(z2-z1,y2-y1),
            Math.atan2(y2-y1,z2-z1)/deg);
    }
    function tube(m,y,start,end,r,x=0,steps=4) {
        if (lod && steps===4) return box(m,x,y,(start+end)/2,2*r,2*r,end-start);
        const n=lod ? 4 : steps;
        // Keep the original octagonal width on small parts such as the magazine round.
        const face=n===4 ? .829*r : 2*r*Math.tan(Math.PI/(2*n));
        // Opposite faces share one box. Stagger the caps to avoid coplanar ends.
        for (let i=0;i<n;i++) box(m,x,y,(start+end)/2,2*r,face,end-start-i*.004,0,180*i/n);
    }
    // Cross section around the bore. A positive turn points from the top to the left.
    function radial(m,angle,r,z,w,h,d) {
        box(m,r*Math.sin(angle*deg),9.55+r*Math.cos(angle*deg),z,w,h,d,0,angle);
    }
    function stud(m,x,y,z,r) {
        box(m,x,y,z,.092,r*1.48,r*1.48,45);
    }
    // Short faceted bosses seen end-on in profile. Stagger the end faces.
    function boss(m,x,y,z,r,depth,yaw=0) {
        for (let i=0;i<4;i++)
            box(m,x,y,z,depth-i*.003,2*r,.829*r,i*45,0,yaw);
    }
    return {lod,bones,bone,box,beam,tube,radial,stud,boss};
}

// Both rifles use the same action space, with separate muzzle and attachment positions.
export function rig({lod,bone},flashZ) {
    bone('root',[0,7,-1.425],null);
    bone('muzzle_flash',[0,9.55,flashZ]);
    bone('shell',[-.72,9.6,-6.025]);
    bone('thirdperson_hand',[0,6.875,-2.65],null);
    bone('fixed',[1.5625,8.1,-6.775],null,[0,90,0]);
    bone('ground',[0,-.9,-7.35],null);
    if (!lod) {
        bone('camera',[3,13.15625,6.05],null);
        bone('idle_view',[3.25,13.40625,6.8],null);
        bone('iron_view',[0,12.58125,3],null);
        bone('refit_view',[23,10,-7],null,[0,90,0]);
        bone('constraint',[0,12.5875,-6.625]);
        bone('lefthand',[-6,19,0]);
        bone('lefthand_pos',[0,8,0],'lefthand');
        bone('righthand',[6,19,0]);
        bone('righthand_pos',[0,8,0],'righthand');
    }
}

export function lower(model,grip) {
    const {lod,bone,box,beam,boss,stud}=model;
    // The rear of the forging sweeps up from the grip into the round stock collar.
    bone('lower_receiver',[0,8.2,-4.2]);
    const selectorY=8.531, selectorZ=-.817;
    box('steel',0,8.595,-3.954,1.358,1.397,8.723);
    box('steel',0,8.948,.864,1.345,.681,1.258);
    beam('steel',0,.178,8.127,1.141,8.924,1.35,.629);
    box('blue',0,8.631,1.232,1.323,.347,.501);
    box('well',0,9.247,-3.437,1.391,.102,9.558);
    // Lift the flat panels clear of the inclined lip, including the forward corner.
    box('blue',0,8.513,-6.364,1.463,1.497,3.876);
    beam('blue',0,-8.254,7.91,-4.471,7.41,1.458,.839);
    beam('steel',0,-8.297,7.535,-4.459,7.027,1.542,.222);
    beam('well',0,-8.289,7.444,-4.475,6.939,1.517,.123);
    beam('blue',0,-8.537,9.037,-8.152,8.646,1.409,.351);
    box('steel',0,9.024,-8.384,1.485,.417,.505);

    // Thin bow with a rolled edge and chamfered returns at both hinge blocks.
    box('well',0,6.991,-3.048,.681,.153,2.758);
    box('blue',0,7.468,-4.32,1.214,1.085,.36);
    box('blue',0,7.545,-1.522,1.164,1.222,.487);
    for (const s of sides) {
        const z=-2.953+s*1.20;
        box('blue',0,7.894,z,1.085,.386,.386,45);
        beam('well',0,z+s*.036,7.17,z-s*.226,6.986,.721,.151);
    }
    // A slim, continuous hook. The tip stays clear of the guard at both LODs.
    beam('plate',0,-3.122,7.978,-2.851,7.72,.353,.184);
    beam('well',0,-2.893,7.782,-2.806,7.516,.327,.152);
    beam('well',0,-2.806,7.55,-2.872,7.303,.302,.126);
    beam('blue',0,-2.851,7.336,-3.022,7.175,.29,.096);
    if (!lod) {
        beam('edge',0,-8.314,7.551,-4.44,7.038,1.595,.089);
        box('blue',0,7.019,-2.955,.694,.058,2.392);
        boss('well',0,9.004,-8.374,.148,1.579);
        boss('well',0,8.874,.43,.174,1.423);
        for (const s of sides) {
            stud('edge',s*.756,9.005,-8.374,.071);
            stud('steel',s*.677,8.877,.43,.099);
            for (const [z,y] of [[-3.683,8.52],[-2.536,8.254],[-2.106,8.624]])
                stud('well',s*.663,y,z,.083);
            stud('plate',s*.588,7.121,-4.328,.102);
            stud('well',s*.563,7.123,-1.614,.1);
            box('steel',s*.71,8.204,-4.435,.096,1.958,.139);
            box('plate',s*.686,9.226,-1.939,.046,.068,5.156);
            beam('blue',s*.673,.453,8.023,.956,8.487,.047,.088);
        }
        // Left reinforcing rib and small PS stamp, clear of the flared lip.
        box('steel',.74,8.302,-5.791,.106,1.823,.674);
        box('edge',.786,8.323,-6.093,.055,1.827,.066);
        box('well',.774,8.311,-5.489,.065,1.782,.053);
        for (const z of [-7.336,-7.135]) box('stamp',.738,8.079,z,.043,.296,.098,22.5);
        // The opposite side has a shield around the magazine release.
        box('steel',-.731,8.596,-4.105,.172,.124,1.097);
        box('steel',-.732,8.275,-4.595,.178,.639,.146);
        beam('steel',-.729,-4.584,7.984,-4.384,7.787,.166,.154);
        box('blue',-.715,8.199,-4.041,.102,.654,.773);
        boss('well',-.686,selectorY,selectorZ,.162,.114);
    }
    grip(model);
    // static_auto turns the lever down by 90 degrees. Keep it above the grip.
    bone('selector',[.69476,selectorY,selectorZ]);
    boss('well',.729,selectorY,selectorZ,.192,.169);
    box('blue',.802,selectorY,selectorZ+.238,.139,.148,.499);
    if (!lod) {
        stud('steel',.785,selectorY,selectorZ,.094);
        box('steel',.837,selectorY+.02,selectorZ+.417,.104,.206,.288);
    }
    bone('bolt_release',[.85468,8.48126,-4.52343]);
    box('well',.764,8.929,-4.569,.213,.858,.187);
    box('blue',.838,9.279,-4.569,.183,.35,.434);
    if (!lod) {
        boss('steel',.794,8.796,-4.569,.124,.289);
        box('well',.867,9.283,-4.569,.158,.246,.48);
        for (const y of [9.205,9.333]) box('steel',.943,y,-4.569,.043,.049,.35);
    }
    bone('mag_release',[.32031,7.82032,-4.59375]);
    box('well',-.736,8.192,-4.037,.316,.431,.507);
    box('well',.764,8.431,-5.037,.294,.226,1.579);
    if (!lod) {
        boss('steel',.843,8.431,-5.778,.154,.171);
        boss('blue',.837,8.431,-4.314,.14,.174);
        box('steel',.912,8.458,-5.032,.036,.092,1.305);
        box('blue',-.869,8.189,-4.037,.089,.345,.394);
        for (const y of [8.088,8.189,8.29]) box('steel',-.912,y,-4.037,.042,.046,.283);
    }
}

export function upper({lod,bone,box,radial,boss,stud},{flatTop}) {
    // Split the upper around the ejection port so the moving carrier can recede
    // completely inside the stock even when the draw and bolt-caught tracks overlap.
    bone('upper_receiver',[0,9.55,-4.01]);
    // Continuous curved shoulders. Only close the right side ahead of and behind the port.
    const step=lod ? 30 : 15;
    const faceWidth=2*.753*Math.tan(step*deg/2);
    // The open A1 port uses a thinner wall with the same outer radius.
    // Stop the two half-shells short of the centre and stagger the end caps.
    const wall=flatTop ? .798 : .664;
    function shoulder(m,a,z,d) {
        radial(m,a,.753-wall/2,z,faceWidth,wall,d);
    }
    for (let a=-60;a<=120;a+=step) {
        const m=Math.abs(a)===45 ? 'edge' : Math.abs(a)<45 ? 'steel' : a>90 ? 'plate' : 'well';
        shoulder(m,a,-3.602,10.244-(a+60)/step*.003);
    }
    for (let a=-120;a<-60;a+=step) {
        const trim=(a+120)/step*.003+(flatTop ? 0 : .059);
        shoulder('well',a,-8.248,.952-trim);
        shoulder('well',a,-1.052,5.139-trim);
    }
    box('plate',0,9.155,1.23,.941,.336,.56);
    box('well',0,9.186,-5.685,1.283,.302,4.218);
    box('plate',0,10.294,-4.38,.825,.304,8.218);
    box('dark',-.325,9.518,-5.695,.056,.702,flatTop ? 4.197 : 4.184);
    // Leave the middle of the window clear for the carrier in every pose.
    box('blue',-.618,9.854,-5.681,.271,.13,4.26);
    box('plate',-.784,9.06,-5.722,flatTop ? .237 : .183,.376,4.335);
    box('well',-.823,9.612,-3.253,.401,.849,.437,-12);
    // The assist housing sweeps back along the right shoulder of the receiver.
    const assistYaw=62;
    function assist(m,t,r,d) {
        boss(m,-.584-t*Math.cos(assistYaw*deg),9.582,-2.522+t*Math.sin(assistYaw*deg),r,d,assistYaw);
    }
    assist('well',.859,.29,1.953);
    box('blue',0,10.502,-4.48,1.016,.15,8.107);
    if (!lod) {
        for (const s of sides) box('steel',s*.504,10.546,-4.48,.139,.152,8.094,0,-s*45);
        box('blue',-.791,9.493,-2.356,.482,.51,1.215,0,0,-18);
        assist('plate',1.839,.236,.253);
        assist('blue',2.012,.319,.173);
        assist('well',2.094,.24,.074);
        // Folded deflector, recessed port and a split hinge with turned ends.
        box('blue',-.904,9.652,-3.087,.263,.758,.556,-12,0,-36);
        box('steel',-1.013,9.663,-3.385,.087,.712,.126,-12);
        box('well',-.709,9.531,-7.815,.127,.61,.169);
        for (const s of sides)
            box('blue',-.716,9.712,-5.68+s*2.025,.133,.146,.328,-s*43);
        box('steel',-.756,9.856,-5.689,.061,.048,3.823);
        if (flatTop) {
            box('dark',-.895,9.033,-5.723,.081,.253,3.816);
            box('blue',-.948,9.032,-5.724,.046,.184,3.663);
        }
        box('steel',-.927,9.218,-5.74,.112,.103,4.165);
        for (const s of sides)
            box('blue',-.95,9.221,-5.761+s*1.275,.153,.151,1.475);
        box('well',-.961,9.195,-5.761,.136,.179,.608);
        if (flatTop) box('steel',-.997,9.147,-5.761,.087,.185,.327);
        // Small cast pad set into the opposite shoulder, above the release lever.
        box('well',.667,9.747,-6.287,.242,.324,.977);
        box('blue',.676,9.909,-6.287,.202,.174,.792,0,24);
        for (const s of sides) box('well',.695,9.851,-6.287+s*.425,.174,.157,.205,-s*45);
        box('plate',.771,9.665,-6.285,.062,.133,.638);
        if (flatTop) for (let i=0;i<14;i++) box('blue',0,10.68,-8.259+i*.574,1.153,.219,.341);
    }
    // A single level T with swept ears. Trim the corners in plan so nothing
    // sticks up through the spine when viewed from the stock.
    bone('m4a1_pull',[0,11,0]);
    box('plate',0,10.232,-2.244,.579,.279,6.207);
    box('blue',0,10.337,.84,1.946,.393,.429);
    box('well',0,10.382,.514,.674,.237,.514);
    for (const s of sides) {
        box('blue',s*.953,10.337,.662,.354,.387,.47);
        if (lod) continue;
        // Mitres share the outline of the crossbar and the forward hooks.
        box('blue',s*.97,10.337,.894,.227,.379,.227,0,0,45);
        box('blue',s*.915,10.337,.455,.148,.378,.302);
        box('blue',s*.985,10.337,.448,.205,.371,.205,0,0,45);
        box('blue',s*.824,10.337,.554,.276,.382,.42,0,0,-s*37);
        box('plate',s*.94,10.138,.643,.303,.103,.528);
    }
    if (!lod) {
        // Narrow rear bevel and a flush pivot above the left latch.
        box('steel',0,10.492,1.012,1.913,.085,.108,-45);
        box('well',0,10.178,.989,1.902,.124,.168);
        for (let i=0;i<4;i++) box('plate',.785,10.534,.794,.192,.027-i*.002,.08,0,0,i*45);
        box('steel',.785,10.543,.794,.096,.019,.096,0,0,45);
        box('plate',1.113,10.328,.432,.126,.238,.63);
        box('well',1.184,10.336,.303,.127,.214,.42);
        box('blue',1.209,10.341,.283,.113,.153,.341);
        box('well',1.079,10.329,.102,.195,.202,.129,0,0,-28);
    }
    bone('m4a1_bolt',[0,8,-8],'m4a1_pull');
    box('edge',-.388,9.534,-5.656,.119,.43,3.936);
    if (!lod) {
        box('carrier',-.453,9.672,-5.662,.047,.071,3.828);
        if (!flatTop) {
            // The exposed silver insert travels with the bolt, clear of the port surround.
            box('carrier',-.461,9.549,-6.708,.058,.283,1.554);
            box('glint',-.483,9.632,-6.629,.041,.064,1.44);
            box('carrier',-.467,9.534,-5.227,.067,.339,.44);
            for (let i=0;i<4;i++) box('plate',-.462,9.506,-4.508+i*.154,.045,.225,.055,18);
        }
        box('steel',-.446,9.352,-5.64,.042,.078,3.778);
        box('plate',-.456,9.511,-5.486,.034,.265,.118);
        for (const z of [-5,-4.654]) stud('plate',-.449,9.499,z,.082);
        bone('bullet_in_barrel',[0,8.375,-10.1],'m4a1_bolt');
        box('brass',0,9.55,-9.939,.312,.312,1.775);
    }
}

export function magazine({lod,bone,box,tube},{curved=false}={}) {
    // Join the flutes and shell along the same angle bisectors. The A1 uses a
    // slightly shorter, progressively curved shell on the same reload pivot.
    bone('mag_and_bullet',[0,5,-6]);
    bone('magazine',[0,5,-6],'mag_and_bullet');
    bone('mag_standard',[0,5,-6],'magazine');
    let y=8.969,z=-6.219;
    const sections=curved ? [[0,2.15],[5,1.32],[11,1.27],[16,1.46]] : [[0,3.51],[16,2.984]];
    for (const [i,[pitch,length]] of sections.entries()) {
        const c=Math.cos(pitch*deg),s=Math.sin(pitch*deg);
        const before=Math.tan((pitch-(sections[i-1]?.[0]??pitch))*deg/2);
        const after=Math.tan(((sections[i+1]?.[0]??pitch)-pitch)*deg/2);
        function strip(m,x,offset,width,depth) {
            const reach=offset+depth/2;
            // On the open magazine, terminate the raised strips just short of
            // the two end faces so neither cap flickers during a reload.
            const inset=curved && x!==0 ? .012+width*.3 : 0;
            const start=before ? -reach*before : inset;
            const end=after ? length+reach*after : length-inset;
            const mid=(start+end)/2;
            box(m,x,y-mid*c-offset*s,z-mid*s+offset*c,width+i*.003,end-start+.006,depth,-pitch);
        }
        strip('carrier',0,0,1.066,3.325);
        if (!lod) for (const sign of sides) {
            for (const offset of [-1.033,.169,1.171]) {
                strip(curved?'edge':'steel',sign*.538,offset,.07,.218);
                strip(curved?'glint':'crown',sign*.564,offset+.129,.056,.099);
            }
            strip('glint',sign*.528,-1.579,.073,.114);
        }
        y-=length*c;
        z-=length*s;
    }
    box('steel',0,y,z,curved ? 1.169 : 1.156,.226,3.436,-16);
    if (!lod) {
        box('edge',0,y-.104,z-.03,1.197,.124,3.466,-16);
        box('plate',0,y-.162,z-.048,.88,.088,3.023,-16);
        bone('bullet_in_mag',[0,8.975,-6],'magazine');
        tube('brass',9.012,-7.029,-4.893,.175);
        tube('copper',9.012,-7.645,-7.028,.141);
    }
}

function save(path,bytes) {
    const file=new URL(path,output);
    mkdirSync(new URL('.',file),{recursive:true});
    writeFileSync(file,bytes);
}

function writeModel(folder,name,bones,tex) {
    const description = {
        identifier:'geometry.pixelstrike.'+name,texture_width:tex.w,texture_height:tex.h,
        visible_bounds_width:4,visible_bounds_height:3,visible_bounds_offset:[0,.5,0],
    };
    const model={format_version:'1.12.0','minecraft:geometry':[{description,bones}]};
    const json=JSON.stringify(model,null,2)
        .replace(/\[\s+[-.\d,\s]+\]/g, a=>JSON.stringify(JSON.parse(a)))
        .replace(/\{\s*"origin":.*?\n            \}/gs, c=>JSON.stringify(JSON.parse(c)));
    save('geo_models/'+folder+'/'+name+'.json',json+'\n');
    console.log(name,bones.length,'bones',bones.flatMap(b=>b.cubes??[]).length,'boxes');
}

function icon(bones,tex) {
    return png(render(bones,tex,64,64,{angle:23,yaw:7,elevation:10,margin:2,icon:true}));
}

// Author removable parts in the same frame as the rifle. Keep them on the icons,
// then translate both the box origins and rotation pivots into attachment space.
export function writeRifle(id,near,far,attachments=[]) {
    correctLength(id,near,far,attachments);
    const full=near.concat(...attachments.map(a=>a.near));
    const tex=atlas([...full,...far,...attachments.flatMap(a=>a.far)]);
    save('textures/gun/uv/'+id+'.png',png(tex));
    for (const [name,bones] of [[id,near],[id+'_lod',far]]) writeModel('gun',name,bones,tex);
    save('textures/gun/slot/'+id+'.png',icon(full,tex));
    save('textures/gun/hud/'+id+'.png',png(render(full,tex,384,128,{margin:6,mask:true})));
    for (const {name,near,far,pivot} of attachments) {
        save('textures/attachment/slot/'+name+'.png',icon(near,tex));
        const local=v=>rounded(v.map((n,i)=>n-pivot[i]));
        for (const b of [...near,...far]) {
            b.pivot=local(b.pivot);
            for (const c of b.cubes??[]) {
                c.origin=local(c.origin);
                if (c.pivot) c.pivot=local(c.pivot);
            }
        }
        writeModel('attachment',name,near,tex);
        writeModel('attachment',name+'_lod',far,tex);
    }
}
