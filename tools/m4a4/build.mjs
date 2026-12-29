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

    // Collapsible stock.
    bone('carbine_stock',[0,9.55,1.5]);
    tube('plate',9.55,1.05,6.56,.583,0,6);
    tube('steel',9.55,1.59,2.03,.717);
    box('dark',0,9.067,5.119,.692,.851,2.961);
    beam('well',0,3.384,9.061,3.822,8.746,.621,.276);
    if (!lod) for (let i=0;i<3;i++) tube('blue',9.55,2.02+i*.11,2.09+i*.11,.616);

    // Butterfly sling plate between the receiver and the stock collar.
    // Mirror the open outline, leaving both slots clear in the distant model too.
    const plateZ=1.548;
    tube('well',9.55,plateZ-.077,plateZ+.077,.705,0,6);
    box('well',0,8.816,plateZ,.923,1.066,.154);
    if (!lod) box('plate',0,8.623,plateZ+.079,.604,.314,.052);
    const wing=lod
        ? [[.4,9.052],[1.153,9.01],[1.153,8.57],[.954,8.34],[.346,8.34]]
        : [[.4,9.067],[1.021,9.046],[1.175,8.902],[1.175,8.657],
           [.985,8.412],[.817,8.34],[.346,8.34]];
    for (const s of sides) for (let i=1;i<wing.length;i++) {
        const [x,y]=wing[i-1], [endX,endY]=wing[i];
        const dx=endX-x,dy=endY-y;
        box('steel',s*(x+dx/2),y+dy/2,plateZ,Math.hypot(dx,dy)+.058,.108,
            .132-(i%2)*.009,0,-s*Math.atan2(dy,dx)/deg);
    }

    // Square off the front of the cheek rest at the buffer tube. Recess the
    // overlapping end faces very slightly so they don't flicker in close-ups.
    function cheek(m,x,y,w,h,end,roll=0,inset=0) {
        const front=5.65+inset;
        box(m,x,y,(front+end)/2,w,h,end-front,0,roll);
    }
    cheek('well',0,9.18,lod ? 1.64 : 1.304,1.731,14.962);
    cheek('blue',0,10.06,.6,.349,14.994,0,.003);
    cheek('plate',0,8.303,1.391,.287,14.96,0,.003);
    if (!lod) {
        for (const s of sides) {
            cheek('blue',s*.429,9.997,.426,.34,14.9835,s*22.5,.006);
            cheek('blue',s*.675,9.888,.275,.255,14.9765,s*50,.009);
            cheek('well',s*.754,9.508,.281,.708,14.9625,-s*6.4,.006);
            cheek('well',s*.752,8.868,.29,.661,14.942,s*6.5,.009);
            cheek('plate',s*.658,8.401,.247,.423,14.922,s*28,.006);
        }
    }

    // Thin triangular web, pierced right through for the two sling slots.
    // The inclined rim hides the stepped lower edges of the inset web.
    box('plate',0,8.091,10.52,.916,.228,8.834);
    box('plate',0,7.803,8.452,1.15,.639,4.716);
    box('plate',0,7.622,14.273,.884,.78,1.338);
    box('plate',0,6.396,14.475,.872,1.788,.756);
    box('plate',0,5.837,14.068,.865,.282,.623);
    beam('plate',0,14.178,5.73,14.91,5.339,.877,.355);
    box('plate',0,7.426,12.232,.89,.538,3.094);
    box('plate',0,6.844,13.043,.883,.693,1.451);
    box('plate',0,6.245,13.563,.864,.67,.425);
    beam('plate',0,11.3,7.418,13.591,6.209,.868,.564);
    beam('well',0,9.749,7.884,14.904,5.164,1.117,.223);
    beam('well',0,5.975,8.32,6.409,7.609,1.138,.219);
    if (!lod) {
        for (const s of sides) for (const t of sides) {
            box('plate',0,7.835+s*.136,12.207+t*1.392,.911,.133,.133,45);
            box('plate',0,6.599+s*.632,13.935+t*.167,.861,.13,.13,45);
        }
        beam('blue',0,12.52,6.559,14.475,8.121,1.037,.118);
        box('plate',0,6.914,14.832,1.079,3.059,.153);
        box('well',0,6.518,14.626,1.19,.452,.367);
        // The steel socket has a dark recess and an annular rim on both sides.
        const radius=.328;
        for (let i=0;i<12;i++) {
            const a=i*30;
            box('blue',0,6.918+radius*Math.cos(a*deg),13.102-radius*Math.sin(a*deg),
                1.311-i*.002,.142,.217,a);
        }
        for (const s of sides) {
            stud('rivet',s*.496,6.918,13.102,.251);
            stud('dark',s*.6,7.895,6.505,.152);
            box('blue',s*.46,7.675,12.174,.075,.059,2.487);
        }
    }

    // Latch paddle follows the slope of the web, with a small exposed pivot below.
    box('well',0,7.733,8.112,1.342,.675,2.09);
    beam('well',0,9.035,7.719,10.859,6.863,1.361,.69);
    beam('well',0,6.869,7.649,7.165,7.796,1.327,.509);
    box('plate',0,7.249,8.233,.431,.455,.513);
    if (!lod) {
        beam('blue',0,9.179,8.027,11.003,7.171,1.372,.056);
        beam('plate',0,9.042,7.395,10.77,6.584,1.34,.103);
        for (const s of sides) {
            stud('rivet',s*.218,7.187,8.234,.126);
            for (let i=0;i<5;i++) box('plate',s*.682,6.901+i*.074,10.704-i*.157,.034,.459,.067,-25);
        }
    }

    // Nearly vertical rubber pad, with separate rounded shoulders and heel.
    box('dark',0,7.628,15.278,1.465,4.528,.821);
    box('plate',0,7.62,15.024,1.593,4.631,.322);
    for (const s of sides) {
        box('dark',0,7.633+s*2.322,15.2,1.39,.419,.679);
        box('dark',0,7.633+s*2.255,15.482,1.432,.341,.431,-s*45);
        box('plate',0,7.632+s*2.335,15.018,1.493,.314,.382,s*36);
        if (lod) continue;
        box('plate',s*.735,7.63,15.448,.184,4.383,.414,0,0,-s*23);
        box('rivet',s*.797,7.623,15.156,.063,4.238,.089);
    }
    if (!lod) for (let i=0;i<14;i++) box('plate',0,5.537+i*.321,15.682,1.233,.139,.108);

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
    // Continuous curved shoulders. Only close the right side ahead of and behind the port.
    const step=lod ? 30 : 15;
    const faceWidth=2*.753*Math.tan(step*deg/2);
    for (let a=-60;a<=120;a+=step) {
        const m=Math.abs(a)===45 ? 'edge' : Math.abs(a)<45 ? 'steel' : a>90 ? 'plate' : 'well';
        radial(m,a,.354,-3.602,faceWidth,.798,10.244-(a+60)/step*.003);
    }
    for (let a=-120;a<-60;a+=step) {
        const trim=(a+120)/step*.003;
        radial('well',a,.354,-8.248,faceWidth,.798,.952-trim);
        radial('well',a,.354,-1.052,faceWidth,.798,5.139-trim);
    }
    box('plate',0,9.155,1.23,.941,.336,.56);
    box('well',0,9.186,-5.685,1.283,.302,4.218);
    box('plate',0,10.294,-4.38,.825,.304,8.218);
    box('dark',-.325,9.518,-5.695,.056,.702,4.197);
    box('steel',-.566,9.848,-5.695,.283,.103,4.197);
    box('plate',-.824,9.054,-5.722,.228,.4,4.335);
    box('well',-.847,9.566,-3.312,.412,.928,.632,-19);
    box('blue',0,10.502,-4.48,1.016,.15,8.107);
    if (!lod) {
        for (const s of sides) box('steel',s*.504,10.546,-4.48,.139,.152,8.094,0,-s*45);
        box('steel',-.942,9.437,-1.244,1.285,.427,.464,0,0,31);
        box('plate',-1.499,9.437,-.902,.303,.645,.678,0,0,31);
        box('edge',-.939,9.171,-5.762,.119,.109,4.086);
        box('steel',-.941,8.941,-5.692,.061,.129,3.72);
        for (let i=0;i<14;i++) box('blue',0,10.68,-8.259+i*.574,1.153,.219,.341);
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

    // Folding sight. The cheeks are separate from the thin central peep plate.
    bone('rear_aperture',[0,10.84,-1.639]);
    const sightZ=-1.603;
    box('well',0,10.687,-1.739,1.149,.264,1.558);
    box('plate',0,10.871,-1.739,1.327,.211,1.755);
    box('well',0,11.061,-1.69,1.038,.226,1.137);
    box('blue',0,11.328,sightZ,.993,.361,.693);
    box('plate',0,11.602,sightZ,.284,.246,.259);
    for (const s of sides) {
        const x=s*.445;
        box('well',x,11.651,sightZ,.174,.66,.665);
        // A rounded end in profile, leaving an open slot on either side of the peep.
        box('blue',x,11.989,sightZ,.169,.343,.317);
        for (const t of sides) box('blue',x,11.982,sightZ+t*.154,.166,.246,.258,-t*45);
        if (!lod) {
            box('plate',s*.573,10.966,-1.394,.204,.223,.78);
            stud('steel',s*.666,10.912,-2.202,.123);
            stud('rivet',s*.522,11.292,-1.769,.091);
        }
    }

    // Build the rim around a clear hole, including on the distant model.
    const segments=lod ? 8 : 12;
    const rimWidth=2*.222*Math.tan(Math.PI/segments);
    for (let i=0;i<segments;i++) {
        const a=i*360/segments;
        box('steel',.173*Math.sin(a*deg),11.933+.173*Math.cos(a*deg),sightZ,
            rimWidth,.098,.139-.001*i,0,a);
    }

    // Left adjustment wheel, right axle cap and the folding hinge at the base.
    const facets=lod ? 2 : 5;
    for (let i=0;i<facets;i++) {
        box('plate',.618,11.707,sightZ,.231-i*.004,.609,.609*Math.tan(Math.PI/(2*facets)),180*i/facets);
    }
    if (!lod) {
        for (let i=0;i<10;i++) {
            const a=i*36;
            box('well',.641,11.707+.307*Math.cos(a*deg),sightZ-.307*Math.sin(a*deg),
                .191,.061,.109,a);
        }
        stud('dark',.751,11.707,sightZ,.178);
        stud('edge',.793,11.707,sightZ,.089);
        stud('steel',-.546,11.707,sightZ,.135);
        box('dark',0,11.105,-1.129,.702,.202,.334);
    }

    // The barrel is visible through the diagonal openings between the four rails.
    bone('handguard_default',[0,9.55,-13.812]);
    const barrelRadius=.435;
    tube('dark',9.55,-18.459,-9.738,barrelRadius);
    tube('plate',9.55,-9.822,-8.502,1.026,0,8);
    if (!lod) {
        for (let i=0;i<16;i++) radial('well',i*22.5,1.04,-9.163,.249,.078,1.151);
        tube('steel',9.55,-18.526,-18.29,.806,0,6);
    }
    // A cover curls around the rail flange. Its narrow lips run continuously
    // below the ribs, leaving a recessed line between neighbouring pads.
    const panelPitch=.773, panelFront=-18.413;
    function cover(angle,count) {
        const length=count*panelPitch, mid=panelFront+length/2;
        const radius=.648, base=.656;
        function arc(m,a,r,h,z,d) {
            const dir=angle+a;
            const x=base*Math.sin(angle*deg)+r*Math.sin(dir*deg);
            const y=base*Math.cos(angle*deg)+r*Math.cos(dir*deg);
            box(m,x,9.55+y,z,2*(r+h/2)*Math.tan(13*deg),h,d,0,dir);
        }
        for (const a of [-52,-26,0,26,52]) {
            const lip=Math.abs(a)===52;
            const trim=(a+52)*.00015;
            if (lod || lip) {
                arc('plate',a,radius-.099,.198,mid,length-trim);
                continue;
            }
            arc('dark',a,radius-.128,.178,mid,length-trim);
            for (let i=0;i<count;i++) {
                const z=panelFront+(i+.5)*panelPitch;
                arc('well',a,radius-.027,.054,z,panelPitch-.059-trim);
            }
        }
    }
    for (const angle of [0,90,180,270]) {
        const pads=angle===180 ? 0 : angle===90 ? 8 : 11;
        // Offset end faces at the intersecting roots. The T-section remains
        // visible from the front even with all three covers in place.
        radial('plate',angle,.643,-14.145,.524,.674,8.688-angle*.0001);
        radial('blue',angle,1.011,-14.145,.892,.167,8.656);
        if (!lod) {
            for (let i=0;i<7;i++) {
                radial('plate',angle+45,.676,-18.202+i*1.351,.674,.214,.621);
            }
            for (let i=0;i<15;i++) {
                const z=-18.135+i*.57;
                if (z > panelFront+pads*panelPitch) radial('steel',angle,1.127,z,.784,.13,.356);
            }
        }
        if (pads) cover(angle,pads);
    }
    if (!lod) {
        box('steel',1.212,9.55,-11.801,.128,.645,.468);
        box('plate',1.282,9.55,-11.812,.063,.317,.206);
        box('steel',0,10.785,-10.205,.536,.185,.347);
    }

    // Open triangular sight, sling loop and a short, slotted flash hider.
    bone('front_post',[0,9.55,-20.73]);
    tube('blue',9.55,-23.181,-18.253,barrelRadius,0,6);
    tube('steel',9.55,-21.453,-20.572,.513);
    beam('blue',0,-21.198,9.764,-20.552,11.682,.424,.404);
    for (const s of sides) box('well',s*.223,10.651,-20.893,.123,1.856,.382,-18.6,s*3.8);
    beam('steel',0,-20.472,11.623,-18.597,9.976,.403,.238);
    box('well',0,11.659,-20.531,.744,.337,.759);
    box('dark',0,11.986,-20.576,.112,.529,.115);
    for (const s of sides) box('blue',s*.331,11.976,-20.576,.159,.636,.577,0,s*12);
    box('plate',0,9.014,-20.925,.534,.349,1.276);
    if (!lod) {
        tube('steel',9.55,-19.06,-18.58,.541);
        for (const s of sides) {
            stud('pin',s*.321,10.084,-20.993,.107);
            box('well',s*.739,8.473,-19.205,.125,.263,.152,14);
            for (const t of sides) {
                box('blue',s*.671,8.473+t*.184,-19.205-t*.046,.13,.212,.158,14,-s*t*45);
            }
        }
        box('plate',0,8.944,-19.315,.333,.547,.248,14);
        box('steel',0,8.228,-19.144,1.246,.131,.151,14);
        box('steel',0,8.718,-19.266,1.246,.131,.151,14);
    }
    bone('flash_hider',[0,9.55,-25.62]);
    tube('steel',9.55,-23.787,-22.877,.49);
    tube('plate',9.55,-25.858,-23.655,.483,0,8);
    tube('rivet',9.55,-25.884,-25.839,.332,0,6);
    if (!lod) {
        for (let i=0;i<16;i++) radial('steel',i*22.5,.404,-25.891,.194,.143,.16-i*.002);
        for (const z of [-23.69,-23.378]) tube('edge',9.55,z-.05,z+.053,.522);
        for (const s of sides) {
            for (let i=0;i<6;i++) box('dark',s*.472,9.55,-25.645+i*.268,.067,.325,.144);
            box('steel',s*.317,9.867,-24.888,.242,.107,1.826,0,s*45);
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
