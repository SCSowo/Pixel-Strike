// Original PS M4A4, in the coordinate space of the M4A1-S action tracks.
// Run from any directory with Node 22.15+. X points left, Y up, -Z forward.
import { mkdirSync, writeFileSync } from 'node:fs';
import { atlas, png, render } from '../ak47/surface.mjs';

const output = new URL('../../src/main/resources/assets/pixelstrike/custom/pixelstrike_competitive/assets/pixelstrike/', import.meta.url);
const deg = Math.PI / 180;
const rounded = vector => vector.map(n => +n.toFixed(5));
const sides = [-1, 1];

function rifle(lod) {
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
    function tube(m,y,start,end,r,x=0) {
        if (lod) return box(m,x,y,(start+end)/2,2*r,2*r,end-start);
        for (let i=0;i<4;i++) box(m,x,y,(start+end)/2,2*r,.829*r,end-start-i*.004,0,45*i);
    }
    function stud(m,x,y,z,r) {
        box(m,x,y,z,.092,r*1.48,r*1.48,45);
    }

    // Keep both detail levels on the same rig. The tactical stock is part of the mesh.
    bone('root',[0,7,-1.425],null);
    bone('muzzle_flash',[0,9.55,-26.25]);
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

    // Black telescoping stock, open triangular brace and inset adjustment latch.
    bone('carbine_stock',[0,9.55,1.5]);
    tube('plate',9.55,1.05,6.56,.583);
    box('dark',0,9.06,4.54,.77,.701,4.2);
    tube('steel',9.55,1.59,2.03,.717);
    tube('blue',9.55,5.61,14.976,.823);
    box('well',0,8.599,10.122,1.439,1.109,8.922);
    beam('plate',0,10.12,8.35,15.627,5.532,1.289,.605);
    beam('dark',0,14.797,10.281,15.72,5.399,1.63,.541);
    beam('blue',0,14.717,10.302,15.638,5.432,1.672,.207);
    beam('plate',0,13.582,8.221,15.149,6.141,.88,.485);
    box('dark',0,8.126,7.7,1.418,.971,2.98);
    for (const s of sides) {
        beam('well',s*.69,6.862,8.18,8.85,8.176,.288,.565);
        beam('blue',s*.683,8.713,8.209,10.823,7.573,.338,.642);
        if (lod) continue;
        beam('steel',s*.799,8.978,8.437,10.828,7.88,.132,.09);
        for (let i=0;i<5;i++) box('plate',s*.859,7.814+i*.049,10.536-i*.164,.047,.361,.069,-17);
        stud('dark',s*.834,8.161,7.233,.232);
        stud('edge',s*.876,8.161,7.233,.115);
        stud('edge',s*.724,8.105,12.224,.336);
        stud('rivet',s*.769,8.105,12.224,.218);
        beam('steel',s*.726,13.205,8.078,14.623,9.184,.148,.16);
        box('dark',s*.719,8.841,6.319,.051,.326,.342,45);
    }
    if (!lod) {
        box('edge',0,10.354,10.169,.481,.058,8.713);
        for (let i=0;i<12;i++) box('well',0,10.074-i*.398,15.125+i*.075,1.383,.16,.114,10.7);
        tube('edge',9.55,2.034,2.15,.643);
        box('dark',0,8.06,5.839,.723,.955,.185);
        box('dark',0,7.633,6.189,.728,.168,.796);
    }

    // Forged lower, slanted magazine collar and the trigger guard.
    bone('lower_receiver',[0,8.2,-4.2]);
    box('steel',0,8.64,-3.607,1.358,1.325,9.151);
    box('blue',0,8.321,-6.365,1.463,1.88,3.9);
    beam('steel',0,-8.271,7.758,-4.453,7.252,1.48,.559);
    beam('edge',0,-8.319,7.511,-4.423,6.995,1.589,.195);
    box('plate',0,7.025,-3.018,.56,.206,2.971);
    beam('blue',0,-1.747,7.061,-1.321,7.992,.681,.264);
    beam('blue',0,-4.51,7.777,-4.371,7.02,.613,.245);
    beam('dark',0,-3.111,8.071,-2.692,7.674,.247,.194);
    beam('well',0,-2.939,7.189,-2.694,7.746,.224,.164);
    if (!lod) {
        for (const s of sides) {
            for (const z of [-7.89,-4.197,-2.05,.365]) stud('plate',s*.716,8.911,z,.115);
            stud('pin',s*.752,8.91,-7.89,.057);
            box('edge',s*.69,8.62,-5.585,.129,1.275,.163);
            box('well',s*.669,8.403,-2.599,.078,.153,.12);
        }
        // Two diagonal strikes on the viewer-facing side.
        for (const z of [-7.125,-6.898]) box('stamp',.739,8.053,z,.062,.349,.125,22.5);
    }
    bone('grip',[0,7.9,-.2]);
    box('plate',0,7.913,-.167,1.191,.509,2.074);
    beam('plate',0,-.432,7.839,1.016,4.372,1.11,1.971);
    box('dark',0,4.27,1.065,1.201,.395,2.17,22.66);
    if (!lod) {
        for (const s of sides) {
            box('well',s*.558,5.933,.391,.088,2.414,1.391,22.66);
            for (let i=0;i<4;i++) box('plate',s*.605,5.174+i*.479,.707-i*.2,.054,.092,1.277,22.66);
        }
        box('well',0,4.065,1.15,.764,.09,1.49,22.66);
    }
    bone('selector',[.69476,7.93549,-1.1875]);
    stud('blue',.72,7.93549,-1.1875,.251);
    box('well',.789,7.955,-.762,.207,.225,.989);
    bone('bolt_release',[.85468,8.48126,-4.52343]);
    box('well',.757,8.78,-4.608,.201,1.059,.28);
    box('edge',.837,9.188,-4.608,.185,.485,.514);
    bone('mag_release',[.32031,7.82032,-4.59375]);
    box('well',-.694,8.151,-4.008,.328,.426,.601);
    box('edge',.782,8.427,-5.036,.192,.271,1.568);

    // Split the upper around the ejection port so the moving carrier can recede
    // completely inside the stock even when the draw and bolt-caught tracks overlap.
    bone('upper_receiver',[0,9.55,-4.01]);
    tube('blue',9.55,-8.722,-7.779,.721);
    tube('blue',9.55,-3.614,1.519,.721);
    box('blue',.201,9.553,-5.699,1.044,.754,4.264);
    box('blue',0,9.885,-5.699,1.129,.323,4.218);
    box('blue',0,10.108,-5.699,.693,.332,4.199);
    box('well',0,9.172,-5.685,1.283,.337,4.218);
    box('plate',0,10.294,-4.38,1.201,.304,8.218);
    box('dark',-.325,9.518,-5.695,.056,.702,4.197);
    box('steel',-.582,9.922,-5.695,.316,.292,4.197);
    box('plate',-.824,9.054,-5.722,.228,.4,4.335);
    box('well',-.847,9.566,-3.312,.412,.928,.632,-19);
    box('edge',0,10.533,-4.48,1.254,.197,8.107);
    if (!lod) {
        box('edge',.647,9.826,-4.271,.143,.17,8.546);
        box('steel',-.942,9.437,-1.244,1.285,.427,.464,0,0,31);
        box('plate',-1.499,9.437,-.902,.303,.645,.678,0,0,31);
        box('edge',-.939,9.171,-5.762,.119,.109,4.086);
        box('steel',-.941,8.941,-5.692,.061,.129,3.72);
        for (let i=0;i<14;i++) box('blue',0,10.708,-8.259+i*.574,1.313,.208,.341);
    }
    bone('m4a1_pull',[0,11,0]);
    box('plate',0,10.232,-2.244,.579,.279,6.207);
    box('blue',0,10.324,.797,2.129,.432,.486);
    if (!lod) {
        for (const s of sides) box('edge',s*.911,10.399,.656,.395,.372,.636,0,0,s*29);
        box('well',.899,10.379,.317,.277,.273,.536);
    }
    bone('m4a1_bolt',[0,8,-8],'m4a1_pull');
    box('carrier',-.388,9.534,-5.656,.119,.43,3.936);
    if (!lod) {
        box('crown',-.453,9.657,-5.662,.047,.083,3.828);
        for (const z of [-5,-4.654]) stud('plate',-.449,9.499,z,.082);
        bone('bullet_in_barrel',[0,8.375,-10.1],'m4a1_bolt');
        box('brass',0,9.55,-9.939,.312,.312,1.775);
    }

    // Aperture and windage knob. Keep the opening clear through both detail levels.
    bone('rear_aperture',[0,10.84,-1.639]);
    box('well',0,10.69,-1.739,1.149,.249,1.397);
    box('plate',0,10.875,-1.739,1.558,.254,1.755);
    box('blue',0,11.161,-1.578,.795,.409,.882);
    for (const s of sides) {
        box('steel',s*.391,11.654,-1.603,.252,.674,.357);
        box('edge',s*.265,11.986,-1.603,.232,.469,.361,0,-45*s);
    }
    box('steel',0,12.127,-1.603,.441,.154,.36);
    box('well',-.59,11.199,-1.591,.529,.473,.467,45);
    if (!lod) {
        for (const s of sides) stud('pin',s*.785,10.871,-2.196,.172);
        stud('dark',-.865,11.194,-1.591,.186);
    }

    // Separate ribbed top cover, vent strip and lower rail on the short fore-end.
    bone('handguard_default',[0,9.55,-13.812]);
    tube('plate',9.55,-9.822,-8.502,1.091);
    box('well',0,9.412,-14.147,1.718,1.743,8.688);
    box('blue',0,10.387,-14.956,1.305,.843,6.982);
    box('plate',0,8.421,-14.168,1.437,.437,8.686);
    for (const s of sides) {
        box('steel',s*.689,10.467,-14.955,.572,.437,6.971,0,s*45);
        box('plate',s*.885,8.807,-14.157,.303,.746,8.679);
        for (let i=0;i<6;i++) {
            const z=-17.697+i*1.355;
            box('rivet',s*.863,9.514,z,.058,.383,.71);
            if (!lod) box('steel',s*.876,9.289,z,.061,.083,.602);
        }
        if (lod) continue;
        for (let i=0;i<15;i++) box('blue',s*1.052,8.815,-18.135+i*.57,.13,.735,.356);
        for (let i=0;i<9;i++) box('well',s*1.08,9.55,-9.631+i*.122,.066,.84,.064);
    }
    box('steel',0,10.383,-10.708,1.4,.505,1.578);
    if (!lod) {
        for (let i=0;i<8;i++) {
            const z=-18.167+i*.914;
            box('well',0,10.826,z,1.27,.097,.1);
            for (const s of sides) box('well',s*.817,10.606,z,.506,.165,.107,0,s*45);
        }
        for (let i=0;i<15;i++) box('blue',0,8.153,-18.135+i*.57,1.213,.151,.351);
        box('plate',0,10.617,-10.663,.607,.203,.922);
        for (const s of sides) stud('edge',s*.914,8.85,-17.686,.138);
    }

    // Open triangular sight, sling loop and a short, slotted flash hider.
    bone('front_post',[0,9.55,-20.73]);
    tube('blue',9.55,-23.181,-18.253,.371);
    tube('steel',9.55,-21.453,-20.572,.513);
    beam('blue',0,-21.198,9.764,-20.552,11.682,.626,.404);
    beam('steel',0,-20.472,11.623,-18.597,9.976,.403,.238);
    box('well',0,11.659,-20.531,.744,.337,.759);
    box('dark',0,11.986,-20.576,.112,.529,.115);
    for (const s of sides) box('blue',s*.331,11.976,-20.576,.159,.636,.577,0,s*12);
    box('plate',0,9.014,-20.925,.534,.349,1.276);
    if (!lod) {
        tube('steel',9.55,-19.06,-18.58,.541);
        for (const s of sides) {
            stud('pin',s*.321,10.084,-20.993,.107);
            box('well',s*.745,8.617,-19.241,.164,1.205,.191,14);
        }
        box('steel',0,8.061,-19.104,1.62,.161,.195);
        box('steel',0,9.142,-19.372,1.623,.162,.189);
    }
    bone('flash_hider',[0,9.55,-25.62]);
    tube('steel',9.55,-23.787,-22.877,.49);
    tube('plate',9.55,-25.949,-23.655,.531);
    tube('rivet',9.55,-25.977,-25.921,.333);
    if (!lod) {
        for (const z of [-23.69,-23.378]) tube('edge',9.55,z-.05,z+.053,.522);
        for (const s of sides) {
            for (let i=0;i<6;i++) box('dark',s*.531,9.55,-25.645+i*.268,.067,.418,.144);
            box('steel',s*.332,9.892,-24.888,.381,.119,1.883,0,s*45);
        }
    }

    // One shallow bend across the pressed aluminium shell. Offset strips share a mitre.
    bone('mag_and_bullet',[0,5,-6]);
    bone('magazine',[0,5,-6],'mag_and_bullet');
    bone('mag_standard',[0,5,-6],'magazine');
    let y=8.969,z=-6.219;
    const join=Math.tan(8*deg);
    for (const [pitch,length] of [[0,3.51],[16,2.984]]) {
        const c=Math.cos(pitch*deg),s=Math.sin(pitch*deg);
        function strip(m,x,offset,width,depth) {
            const extra=(offset+depth/2)*join;
            const start=pitch ? -extra : 0, end=pitch ? length : length+extra;
            const mid=(start+end)/2;
            box(m,x,y-mid*c-offset*s,z-mid*s+offset*c,width+(pitch ? .003 : 0),end-start+.006,depth,-pitch);
        }
        strip('carrier',0,0,1.066,3.325);
        if (!lod) for (const sign of sides) {
            for (const offset of [-1.033,.169,1.171]) {
                strip('steel',sign*.538,offset,.07,.218);
                strip('crown',sign*.564,offset+.129,.056,.099);
            }
            strip('glint',sign*.528,-1.579,.073,.114);
        }
        y-=length*c;
        z-=length*s;
    }
    box('steel',0,y,z,1.156,.226,3.436,-16);
    if (!lod) {
        box('edge',0,y-.104,z-.03,1.197,.124,3.466,-16);
        box('plate',0,y-.162,z-.048,.88,.088,3.023,-16);
        bone('bullet_in_mag',[0,8.975,-6],'magazine');
        tube('brass',9.012,-7.029,-4.893,.175);
        tube('copper',9.012,-7.645,-7.028,.141);
    }
    return bones;
}

function save(path,bytes) {
    const file=new URL(path,output);
    mkdirSync(new URL('.',file),{recursive:true});
    writeFileSync(file,bytes);
}

const near=rifle(false),far=rifle(true);
const tex=atlas([...near,...far]);
save('textures/gun/uv/m4a4.png',png(tex));
for (const [name,bones] of [['m4a4',near],['m4a4_lod',far]]) {
    const description = {
        identifier:'geometry.pixelstrike.'+name,texture_width:tex.w,texture_height:tex.h,
        visible_bounds_width:4,visible_bounds_height:3,visible_bounds_offset:[0,.5,0],
    };
    const model={format_version:'1.12.0','minecraft:geometry':[{description,bones}]};
    const json=JSON.stringify(model,null,2)
        .replace(/\[\s+[-.\d,\s]+\]/g, a=>JSON.stringify(JSON.parse(a)))
        .replace(/\{\s*"origin":.*?\n            \}/gs, c=>JSON.stringify(JSON.parse(c)));
    save('geo_models/gun/'+name+'.json',json+'\n');
    console.log(name,bones.length,'bones',bones.flatMap(b=>b.cubes??[]).length,'boxes');
}
save('textures/gun/slot/m4a4.png',png(render(near,tex,64,64,{angle:26,yaw:7,elevation:10,margin:2,icon:true})));
save('textures/gun/hud/m4a4.png',png(render(near,tex,384,128,{margin:6,mask:true})));
