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
    // Short faceted bosses seen end-on in profile. Stagger the end faces.
    function boss(m,x,y,z,r,depth,yaw=0) {
        for (let i=0;i<4;i++)
            box(m,x,y,z,depth-i*.003,2*r,.829*r,i*45,0,yaw);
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
    bone('grip',[0,7.9,-.2]);
    box('plate',0,7.739,-.434,1.191,.634,1.914);
    beam('plate',0,.118,7.497,.499,7.956,1.147,.342);
    box('plate',0,7.254,-.436,1.123,.741,1.734);
    beam('plate',0,-.432,7.839,1.016,4.372,1.11,1.971);
    box('dark',0,4.27,1.065,1.201,.315,2.17,22.66);
    if (!lod) {
        box('plate',0,6.116,-.742,.962,.273,.34);
        beam('plate',0,-.965,6.02,-.724,6.415,.974,.224);
        for (const s of sides) {
            box('well',s*.558,5.909,.377,.088,2.48,1.403,22.66);
            box('blue',s*.598,5.658,-.279,.037,2.378,.064,22.66);
            box('dark',s*.599,6.188,1.031,.033,2.424,.061,22.66);
            for (let i=0;i<5;i++) box('plate',s*.592,5.098+i*.405,.714-i*.169,.043,.057,1.225,22.66);
        }
        box('well',0,4.092,1.14,.764,.126,1.49,22.66);
    }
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
    // Leave the middle of the window clear for the carrier in every pose.
    box('blue',-.618,9.854,-5.681,.271,.13,4.26);
    box('plate',-.784,9.06,-5.722,.237,.376,4.335);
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
        box('dark',-.895,9.033,-5.723,.081,.253,3.816);
        box('blue',-.948,9.032,-5.724,.046,.184,3.663);
        box('steel',-.927,9.218,-5.74,.112,.103,4.165);
        for (const s of sides)
            box('blue',-.95,9.221,-5.761+s*1.275,.153,.151,1.475);
        box('well',-.961,9.195,-5.761,.136,.179,.608);
        box('steel',-.997,9.147,-5.761,.087,.185,.327);
        // Small cast pad set into the opposite shoulder, above the release lever.
        box('well',.667,9.747,-6.287,.242,.324,.977);
        box('blue',.676,9.909,-6.287,.202,.174,.792,0,24);
        for (const s of sides) box('well',.695,9.851,-6.287+s*.425,.174,.157,.205,-s*45);
        box('plate',.771,9.665,-6.285,.062,.133,.638);
        for (let i=0;i<14;i++) box('blue',0,10.68,-8.259+i*.574,1.153,.219,.341);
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
        box('steel',-.446,9.352,-5.64,.042,.078,3.778);
        box('plate',-.456,9.511,-5.486,.034,.265,.118);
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
    // Enlarge the cross section about the bore. Keep the length, pad spacing
    // and barrel unchanged so the handguard still meets the sight and receiver.
    const barrelRadius=.435, guardScale=1.16;
    function rail(m,angle,r,z,w,h,d) {
        radial(m,angle,r*guardScale,z,w*guardScale,h*guardScale,d);
    }
    tube('dark',9.55,-18.459,-9.738,barrelRadius);
    tube('plate',9.55,-9.822,-8.502,1.026*guardScale,0,8);
    if (!lod) {
        for (let i=0;i<16;i++) rail('well',i*22.5,1.04,-9.163,.249,.078,1.151);
        tube('steel',9.55,-18.526,-18.29,.806*guardScale,0,6);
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
            const w=2*(r+h/2)*Math.tan(13*deg);
            box(m,x*guardScale,9.55+y*guardScale,z,w*guardScale,h*guardScale,d,0,dir);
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
        rail('plate',angle,.643,-14.145,.524,.674,8.688-angle*.0001);
        rail('blue',angle,1.011,-14.145,.892,.167,8.656);
        if (!lod) {
            for (let i=0;i<7;i++) {
                rail('plate',angle+45,.676,-18.202+i*1.351,.674,.214,.621);
            }
            for (let i=0;i<15;i++) {
                const z=-18.135+i*.57;
                if (z > panelFront+pads*panelPitch) rail('steel',angle,1.127,z,.784,.13,.356);
            }
        }
        if (pads) cover(angle,pads);
    }
    if (!lod) {
        rail('steel',90,1.212,-11.801,.645,.128,.468);
        rail('plate',90,1.282,-11.812,.317,.063,.206);
        rail('steel',0,1.235,-10.205,.536,.185,.347);
    }

    // Open triangular sight, sling loop and a short, slotted flash hider.
    bone('front_post',[0,9.55,-20.73]);
    tube('blue',9.55,-23.181,-18.253,barrelRadius,0,6);
    // Keep the leading edge plumb. Only the brace against the handguard slopes.
    const postZ=-21.103;
    tube('steel',9.55,postZ-.408,postZ+.41,.513);
    tube('steel',9.55,-19.093,-18.573,.541);
    box('blue',0,10.838,postZ,.46,1.926,.287);
    box('well',0,10.17,postZ,.543,.396,.376);
    box('well',0,10.213,-19.935,.265,.132,2.425);
    box('well',0,10.084,-18.787,.418,.288,.38);
    beam('blue',0,postZ+.425,12.008,-18.679,10.156,.373,.214);
    box('well',0,11.777,postZ+.17,.686,.318,.63);
    box('dark',0,11.991,postZ+.137,.111,.501,.117);
    for (const s of sides) {
        box('blue',s*.323,11.958,postZ+.094,.152,.493,.468,0,s*10);
        box('blue',s*.362,12.187,postZ+.112,.142,.175,.324,0,s*10);
        box('blue',s*.348,12.06,postZ+.332,.144,.21,.398,-43,s*10);
    }
    box('plate',0,9.086,postZ,.56,.318,1.053);
    box('well',0,8.913,postZ-.088,.644,.151,.836);
    if (!lod) {
        box('plate',0,11.664,postZ+.122,.313,.239,.25);
        boss('plate',0,9.202,postZ,.131,1.012);
        for (const s of sides) {
            box('well',s*.238,10.942,postZ,.062,1.557,.219);
            box('steel',s*.224,10.22,postZ+.135,.103,.154,.162,45);
            stud('steel',s*.479,9.202,postZ,.065);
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
