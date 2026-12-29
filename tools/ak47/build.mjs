// Run with Node 22.15+ from any directory. All dimensions are in Bedrock model units.
// +X is the player's left, +Y is up, -Z points downrange. No source meshes or bitmaps.
import { mkdirSync, writeFileSync } from 'node:fs';
import { atlas, density, png, render } from './surface.mjs';
import { correctLength } from '../rifle-proportions.mjs';

const output = new URL('../../src/main/resources/assets/pixelstrike/custom/pixelstrike_competitive/assets/pixelstrike/', import.meta.url);
const deg = Math.PI / 180;
const rounded = values => values.map(n => +n.toFixed(5));
const both = [-1, 1];
// Keep the slim cover. Lower sections gain a quarter texel on each side,
// translating the raised details without stretching them.
const receiverWidth = 1.56;
const bodyScale = (receiverWidth - 1/density) / receiverWidth;
const halfGain = .25/density;
const wider = width => width + 2*halfGain/bodyScale;
const outward = x => x + Math.sign(x)*halfGain/bodyScale;
// The receiver already had a quarter-texel shoulder on each side.
const shoulder = .25/density + halfGain;
const halfBody = receiverWidth*bodyScale/2 + shoulder;
const side = x => x + Math.sign(x)*shoulder/bodyScale;

function rifle(lod) {
    const bones = [];
    let part;
    function bone(name, pivot, parent = 'root', rotation) {
        part = { name, pivot };
        if (parent) part.parent = parent;
        if (rotation) part.rotation = rotation;
        bones.push(part);
    }
    // All boxes rotate about their centres. Pitch is positive when the back rises.
    function box(material, x,y,z, w,h,d, pitch=0, roll=0, yaw=0) {
        if (part.name!=='gas_block' && part.name!=='iron_sight4') {
            x*=bodyScale;
            if (roll) {
                // Preserve both ends of the sloping edge and its perpendicular thickness.
                const dx=bodyScale*Math.cos(roll*deg), dy=Math.sin(roll*deg);
                const length=Math.hypot(dx,dy);
                w*=length;
                h*=bodyScale/length;
                roll=Math.atan2(dy,dx)/deg;
            } else w*=bodyScale;
        }
        solid(material,x,y,z,w,h,d,pitch,roll,yaw);
    }
    function solid(material,x,y,z,w,h,d,pitch=0,roll=0,yaw=0) {
        const cube = {origin: rounded([x-w/2,y-h/2,z-d/2]), size: rounded([w,h,d]), material};
        if (pitch || roll || yaw) {
            cube.pivot = rounded([x,y,z]);
            cube.rotation = rounded([pitch,yaw,roll]);
        }
        (part.cubes ??= []).push(cube);
    }
    function beam(m,x,z1,y1,z2,y2,width,thick) {
        box(m,x,(y1+y2)/2,(z1+z2)/2,width,thick,Math.hypot(z2-z1,y2-y1),
            Math.atan2(y2-y1,z2-z1)/deg);
    }
    // Overlapping strips give octagonal sections. Stagger the caps to avoid coplanar faces.
    function tube(m,y,start,end,r,x=0) {
        if (lod) return box(m,x,y,(start+end)/2,2*r,2*r,end-start);
        for (let i=0;i<4;i++) box(m,x,y,(start+end)/2,2*r,.829*r,end-start-i*.003,0,i*45);
    }
    function pin(x,y,z,r,metal='rivet') {
        box(metal,x,y,z,.086,r*1.52,r*1.52,45);
    }

    // Animation and display anchors are independent of the model detail level.
    bone('root',[0,8.2,6.5],null);
    bone('muzzle_flash',[0,8.55,-20.9]);
    bone('shell',[-.74,9.13,.28]);
    bone('thirdperson_hand',[0,6.825,5.425],null);
    bone('fixed',[.1,6.1,0],null,[0,90,0]);
    bone('ground',[0,.49,0],null);
    if (!lod) {
        bone('camera',[2.5,12,13.75],null);
        bone('idle_view',[2.5,12,13.75],null);
        bone('iron_view',[0,10.96,10.2],null);
        bone('refit_view',[21,6.6,0],null,[0,90,0]);
        bone('constraint',[0,10.95,-18.82]);
        bone('lefthand',[-6,19,0]);
        bone('lefthand_pos',[0,8,0],'lefthand');
        bone('righthand',[6,19,0]);
        bone('righthand_pos',[0,8,0],'righthand');
    }

    // A scooped wrist, long sloping toe and a bevel that catches the light along the comb.
    bone('walnut_stock',[0,8,9.46]);
    box('walnut',0,7.57,14.96,wider(1.32),1.13,11);
    beam('walnut',0,9.49,8.4,12.5,7.91,wider(1.33),.59);
    beam('walnut',0,12.12,7.85,13.61,8.42,wider(1.34),.65);
    box('walnut',0,8.11,16.98,wider(1.38),1.22,6.94);
    beam('toe',0,10.04,7.76,20.29,5.59,wider(1.335),1.28);
    beam('walnut',0,13.35,7.39,20.31,6.12,wider(1.35),1.06);
    box('walnut',0,6.95,18.35,wider(1.36),1.09,4.14);
    // Fill the narrow gap between the bevelled toe and the flat butt plate.
    box('toe',0,6.06,20.275,wider(1.31),2.12,.32);
    box('plate',0,6.832,20.522,wider(1.42),3.753,.26);
    if (!lod) {
        box('comb',0,8.659,16.98,wider(1.065),.346,6.9);
        for (const s of both) {
            box('honey',outward(s*.58),8.689,16.98,.325,.182,6.88,0,s*45);
            box('edge',outward(s*.493),5.244,18.98,.07,.315,.1);
        }
        box('dark',0,5.106,18.98,wider(1.04),.09,.1);
        box('blue',0,8.565,10.44,.61,.16,1.93,-8);
        for (const y of [5.51,8.13]) box('pin',0,y,20.656,.23,.23,.06,0,45);
    }

    bone('bakelite_grip',[0,7.16,6.91]);
    box('dark',0,7.226,7.1,wider(1.24),.21,2.67);
    box('resin',0,6.938,7.14,wider(1.22),.6,2.56);
    box('resin',0,5.34,7.74,wider(1.15),3.53,1.97,22.5);
    box('resin',0,3.808,8.374,wider(1.19),.51,2.12,22.5);
    if (!lod) {
        for (const s of both) {
            box('check',outward(s*.574),5.34,7.78,.05,2.68,1.37,22.5);
            pin(outward(s*.594),6.88,7.36,.088);
        }
        box('dark',0,3.568,8.46,wider(.84),.12,1.61,22.5);
    }

    // The two shoulders taper back into the original cover at y=9.
    bone('stamped_receiver',[0,8.4,4]);
    solid('blue',0,8.125-shoulder/2,3.47,2*halfBody,1.75-shoulder,12.32);
    box('blue',0,8.87,3.47,receiverWidth,.26,12.316);
    for (const s of both) {
        const thickness=.2, inset=shoulder/2+thickness/(2*Math.SQRT2);
        solid('steel',s*(halfBody-inset),9-inset,3.47,shoulder*Math.SQRT2,thickness,12.314,0,s*45);
    }
    box('coverShadow',0,9.034,3.383,1.581,.213,12.084);
    box('cap',0,9.338,3.2085,1.653,.475,11.589);
    box('coverTop',0,9.751,3.065,.919,.435,11.09);
    // Join the outer face to the crown, not the centre of the inclined box.
    // All three bands share one 45-degree plane and widen towards the butt.
    const ridgeEnd=8.61, ridgeTop=9.9685;
    function rearBand(top,bottom,width) {
        const offset=.48/(2*Math.SQRT2);
        const z=y=>ridgeEnd+ridgeTop-y-offset;
        beam('cap',0,z(top),top-offset,z(bottom),bottom-offset,width,.48);
    }
    rearBand(ridgeTop,9.76,.915);
    rearBand(9.76,9.5755,1.28);
    rearBand(9.5755,8.97,1.645);
    // Close the triangular recess between the side facets and the middle band.
    box('cap',0,9.66,8.6765,1.272,.20,.284);
    const ribs=[-.719,2.496,5.711];
    if (!lod) for (const z of ribs) {
        box('coverTop',0,ridgeTop,z,.978,.061,.092);
        box('edge',0,ridgeTop-.006,z+.056,.952,.047,.036);
    }
    for (const s of both) {
        box('facet',s*.58,9.711,3.0775,.523,.21,11.105,0,s*45);
        if (lod) continue;
        box('coverLip',s*.746,9.636,3.0775,.148,.112,11.089,0,s*45);
        for (const z of ribs)
            box('facet',s*.63,9.791,z,.499,.081,.107,0,s*45);
        box('dark',side(s*.781),7.332,3.437,.046,.086,12.22);
    }
    if (!lod) {
        for (const [z,y] of [[-2.29,8.61],[.97,7.87],[1.61,7.87],[3.48,7.84],[8.84,8.56]])
            pin(side(-.795),y,z,.156);
        box('seam',side(-.792),8.131,-.787,.075,.599,2.652);
        box('well',side(-.823),8.116,-.787,.05,.443,2.671);
        box('steel',side(-.821),7.87,-.787,.048,.082,2.592);
        for (const z of [-2.057,.482]) pin(side(-.791),8.131,z,.27,'well');
        box('dark',-.811,9.267,-.101,.084,.697,4.955);
        box('steel',0,9.266,9.339,.549,.228,.265,-45);
        box('dark',0,9.355,9.428,.51,.055,.162,-45);
    }

    // Low stepped relief on the left. Depth is measured from the final receiver
    // face so the thin returns stay attached when the lower changes width.
    function relief(m,z,y,length,height,depth,pitch=0) {
        const inset=.018;
        solid(m,halfBody+(depth-inset)/2,y,z,depth+inset,height,length,pitch);
    }
    function head(m,z,y,r,depth) {
        for (let i=0;i<4;i++) relief(m,z,y,r*.829,2*r,depth-i*.002,i*45);
    }
    // Main ledge, sloping nose, and the dropped saddle in the middle.
    relief('well',4.934,8.143,5.04,.381,.126);
    relief('well',2.276,8.012,.798,.398,.121,36);
    relief('well',4.72,7.8,1.206,.774,.118);
    relief('blue',5.403,7.77,.798,.336,.109,49);
    if (!lod) {
        // Front pressings, a small recessed oval and the two maker's strokes.
        relief('well',-1.306,8.676,2.658,.114,.032);
        relief('steel',-1.339,8.711,2.569,.046,.046);
        for (const [z,y] of [[-2.323,8.481],[-1.581,8.481],[.036,7.867],[8.921,8.512]]) {
            head('plate',z,y,.126,.046);
            head('steel',z,y,.092,.062);
        }
        for (const z of [-.952,-.789]) relief('steel',z,8.136,.083,.23,.019,22.5);
        relief('plate',1.221,7.861,.733,.39,.024);
        relief('steel',1.221,7.676,.666,.048,.036);
        relief('well',1.221,7.858,.729,.219,.045);
        for (const z of [.867,1.575]) {
            head('plate',z,7.861,.194,.029);
            head('well',z,7.858,.113,.048);
        }
        // The top edge is continuous; two shallow rebates split the face below.
        relief('blue',4.972,8.28,4.978,.162,.151);
        relief('steel',4.951,8.335,4.921,.056,.164);
        relief('blue',2.279,8.103,.642,.154,.146,37);
        relief('plate',3.49,8.085,2.156,.202,.147);
        relief('well',3.093,7.943,1.554,.178,.129,9);
        relief('blue',4.064,7.823,.499,.27,.132,-54);
        relief('plate',6.424,8.06,1.626,.178,.152);
        relief('blue',6.418,7.968,1.618,.064,.163);
        relief('steel',7.186,8.084,.083,.275,.166);
        relief('plate',4.708,7.46,1.119,.108,.13);
        relief('blue',4.694,7.937,.649,.508,.157);
        head('well',2.078,7.813,.265,.158);
        head('well',7.451,8.083,.25,.155);
        for (const [z,y,r] of [[2.078,7.813,.16],[4.694,7.93,.121],[7.451,8.083,.128]]) {
            head('seam',z,y,r+.045,.173);
            head('steel',z,y,r,.191);
        }
        for (const [z,y] of [[3.893,7.749],[5.627,7.566]]) head('well',z,y,.122,.046);
    }

    // A stepped shoulder above the tapered stamping and a short folded lip.
    bone('safety3',[-.848,8.145,6.92]);
    beam('well',side(-.872),2.647,8.47,6.94,8.051,.199,.304);
    if (lod) {
        box('steel',side(-.875),8.145,6.92,.23,.432,.432,45);
    } else {
        box('well',side(-.867),8.251,6.303,.191,.283,1.246);
        beam('well',side(-.862),5.91,8.213,5.333,8.509,.191,.302);
        beam('well',side(-.86),5.438,8.45,2.698,8.491,.191,.349);
        beam('plate',side(-.984),6.674,8.089,3.089,8.419,.063,.106);
        beam('steel',side(-.992),6.636,8.136,3.09,8.462,.065,.043);
        box('blue',side(-1.014),8.481,2.816,.365,.107,.596,-3);
        box('edge',side(-1.196),8.531,2.812,.073,.159,.594,-3);
        // Stagger the faces of the two octagons to avoid flicker.
        for (let i=0;i<4;i++) {
            box('plate',side(-.919),8.145,6.92,.306-i*.003,.574,.239,i*45);
            box('edge',side(-1.078),8.145,6.92,.092-i*.003,.357,.148,i*45);
        }
    }

    // Animated carrier. The handle centre follows the support hand through its full stroke.
    bone('bolt',[-1.62,9.77,.08]);
    box('carrier',-.859,9.208,-.983,.19,.625,2.992);
    box('dark',-.864,9.203,1.407,.104,.521,1.918);
    box('steel',-1.272,9.435,.046,.94,.264,.406,0,17);
    box('edge',-1.752,9.647,.06,.263,.385,.513,0,19);
    if (!lod) {
        box('glint',-.96,9.442,-.975,.043,.106,2.955);
        box('steel',-.968,9.155,-.379,.056,.338,1.415);
        box('steel',-1.831,9.78,.055,.17,.19,.553,0,33);
        bone('bullet_in_barrel',[0,8.61,-1.92]);
        box('brass',-.546,8.775,-1.512,.335,.268,1.106);
    }

    bone('trigger_group',[0,7.2,4.4]);
    box('blue',0,6.87,3.407,wider(.747),.931,.773);
    box('steel',0,6.109,4.85,wider(.49),.113,1.996);
    beam('steel',0,3.681,6.552,3.91,6.109,wider(.494),.12);
    beam('steel',0,5.761,6.109,6.12,6.394,wider(.493),.127);
    box('steel',0,6.763,6.094,wider(.491),.875,.13);
    beam('dark',0,4.9,7.351,5.25,6.796,.242,.205);
    beam('edge',0,5.25,6.821,5.1,6.472,.234,.134);
    if (!lod) {
        beam('edge',0,5.143,6.519,4.908,6.384,.225,.096);
        for (const s of both) pin(outward(s*.38),6.777,3.39,.107);
    }
    bone('magrelease',[0,6.79,3.281]);
    box('steel',0,6.312,3.251,wider(.374),1.042,.141,-11);
    box('edge',0,5.842,3.121,wider(.536),.124,.294);

    // Pressed curved magazine. Each rib follows the same arc as the shell.
    bone('mag_and_bullet',[0,6.9,1.5]);
    bone('magazine',[0,6.9,1.5],'mag_and_bullet');
    bone('mag_standard',[0,6.9,1.5],'magazine');
    box('mag',0,7.48,1.397,wider(1.173),1.17,2.718);
    box('dark',0,7.02,1.385,wider(1.315),.285,2.916);
    // Use three planes and a common mitre for the shell, pressings and lip.
    // A strip displaced along the local Z axis meets its neighbour further down.
    const bends=[0,22.5,45], lengths=[1.42,3.18,2.78];
    let z=1.46, y=7.45;
    const half=Math.tan(11.25*deg);
    for (const [i,pitch] of bends.entries()) {
        const sin=Math.sin(pitch*deg), cos=Math.cos(pitch*deg);
        function segment(m,x,offset,width,depth) {
            const extra=(offset+depth/2)*half;
            const start=i===0?0:-extra;
            const stop=lengths[i]+(i===2?0:extra);
            const centre=(start+stop)/2;
            box(m,outward(x),y-centre*cos-offset*sin,z-centre*sin+offset*cos,
                (x===0 ? wider(width) : width)+i*.002,stop-start+.008,depth,-pitch);
        }
        segment('mag',0,0,1.227,2.641);
        if (!lod) {
            for (const s of both) {
                for (const r of [-.612,0,.612]) {
                    segment('channel',s*.613,r,.065,.359);
                    segment('rib',s*.652,r+.071,.08,.195);
                }
                segment('rim',s*.605,-1.215,.082,.125);
            }
        }
        y-=cos*lengths[i];
        z-=sin*lengths[i];
    }
    box('dark',0,y,z,wider(1.416),.385,2.79,-45);
    box('rib',0,y-.106,z-.106,wider(1.449),.14,2.82,-45);
    if (!lod) {
        box('steel',0,y-.155,z-.155,wider(.987),.077,2.02,-45);
        for (const s of both) {
            box('rim',outward(s*.68),y+.314,z+.314,.101,.155,2.472,-45);
            box('blue',outward(s*.549),8.048,1.37,.17,.294,2.427);
        }
        bone('bullet_in_mag',[0,8.11,1.48],'magazine');
        tube('brass',8.08,.778,2.56,.224,.208);
        tube('copper',8.08,.329,.786,.153,.208);
        tube('copper',8.08,.152,.35,.086,.208);
    }

    // Spine and upper wood are separate so that the vent slots read from either side.
    bone('handguard2',[0,8.55,-6.15]);
    box('wood',0,8.298,-6.235,wider(1.84),1.047,6.953);
    box('toe',0,7.868,-6.236,wider(1.356),.761,6.922);
    box('toe',0,7.537,-3.555,wider(1.78),.797,1.525);
    beam('toe',0,-5.276,7.798,-4.194,7.387,wider(1.761),.504);
    box('upper',0,9.373,-7.381,1.497,.627,4.729);
    box('comb',0,9.79,-7.39,.921,.4,4.715);
    for (const z of [-9.425,-7.415,-5.432]) box('upper',0,8.938,z,1.384,.285,.81);
    for (const s of both) {
        box('honey',s*.545,9.776,-7.385,.443,.204,4.67,0,45*s);
        box('toe',outward(s*.74),7.732,-6.239,.399,.28,6.887,0,-45*s);
        if (lod) continue;
        box('honey',outward(s*.849),8.787,-6.266,.231,.138,6.855,0,45*s);
        for (const z of [-8.419,-6.414]) {
            box('seam',s*.678,8.884,z,.195,.215,1.186);
        }
    }
    bone('fore_end_ferrules',[0,8.55,-9.89]);
    for (const z of [-9.841,-2.752]) {
        box('steel',0,8.196,z,wider(1.824),1.371,.239);
        if (!lod) {
            box('edge',0,8.236,z,wider(1.881),1.256,.086);
            box('blue',0,7.574,z,wider(1.393),.373,.223);
        }
    }
    for (const z of [-9.887,-4.917]) tube('blue',9.462,z-.128,z+.128,.666);
    if (!lod) {
        for (const s of both) box('edge',outward(s*.936),8.235,-9.854,.103,.716,.246);
        for (const y of [8.01,8.569]) box('steel',outward(1.136),y,-9.835,.341,.105,.137);
        box('steel',outward(1.321),8.291,-9.835,.109,.633,.129);
    }

    bone('gas_block',[0,8.55,-14.12]);
    tube('steel',8.55,-19.545,-9.91,.266);
    tube('blue',8.55,-14.826,-13.715,.398);
    tube('steel',8.55,-13.806,-9.921,.321);
    tube('blue',9.461,-13.715,-9.915,.303);
    beam('blue',0,-14.638,8.643,-13.337,9.542,.627,.504);
    tube('blue',8.023,-18.648,-9.782,.075);
    if (!lod) {
        box('glint',0,9.766,-11.79,.242,.067,3.52);
        tube('edge',9.461,-12.556,-12.366,.346);
        tube('edge',9.461,-10.547,-10.245,.348);
        tube('edge',8.55,-15.006,-14.764,.326);
        box('steel',0,8.003,-14.342,.458,.291,.476);
        for (const s of both) pin(s*.403,8.562,-14.332,.088);
    }
    tube('blue',8.55,-20.172,-19.418,.291);
    tube('edge',8.55,-19.78,-19.61,.316);
    tube('dark',8.55,-20.236,-20.168,.186);
    box('steel',0,8.349,-20.312,.412,.132,.461,9);
    if (!lod) for (const s of both) box('blue',s*.196,8.457,-20.321,.115,.176,.409,18);

    bone('iron_sight4',[0,10.163,-18.82]);
    tube('blue',8.55,-19.447,-18.282,.407);
    box('blue',0,8.89,-18.882,.619,.281,1.108);
    box('steel',0,9.913,-18.856,.71,.591,.815);
    box('blue',0,9.38,-19.155,.534,.862,.191);
    beam('blue',0,-18.361,8.919,-18.586,9.827,.528,.19);
    box('dark',0,10.508,-18.824,.121,.843,.168);
    for (const s of both) {
        box('steel',s*.348,10.357,-18.824,.133,.56,.678,0,s*22.5);
        box('edge',s*.383,10.737,-18.824,.124,.357,.656,0,-s*22.5);
        if (!lod) pin(s*.33,9.911,-18.852,.182);
    }
    if (!lod) {
        box('pin',0,10.821,-18.736,.101,.171,.048);
        box('blue',0,8.104,-18.89,.466,.264,.48);
        tube('edge',8.057,-19.152,-18.977,.123);
    }
    bone('rear_leaf',[0,9.683,-4.084]);
    box('blue',0,9.365,-3.406,1.545,1.022,2.845);
    box('steel',0,9.973,-3.734,1.392,.337,2.019);
    box('dark',0,10.264,-2.784,.723,.179,3.395,4.95);
    box('edge',0,10.354,-2.873,1.095,.254,.406,4.95);
    box('steel',0,10.431,-1.132,1.134,.272,.242);
    for (const s of both) {
        box('dark',s*.36,10.596,-1.129,.431,.26,.243);
        if (lod) continue;
        pin(s*.732,9.879,-4.439,.168);
        pin(s*.566,10.357,-2.876,.189);
        beam('steel',s*.643,-3.634,9.936,-2.387,9.408,.229,.263);
        box('edge',s*.421,10.129,-3.895,.127,.349,1.072,16);
        box('pin',s*.356,10.638,-.997,.106,.093,.023);
        for (let i=0;i<4;i++) {
            const z=-3.9+i*.6;
            box('pin',s*.234,10.372+(z+2.784)*.087,z,.179,.052,.112,4.95);
        }
    }
    return bones;
}

function save(path,bytes) {
    const file=new URL(path,output);
    mkdirSync(new URL('.',file),{recursive:true});
    writeFileSync(file,bytes);
}

const near=rifle(false), far=rifle(true);
correctLength('ak47',near,far);
const tex=atlas([...near,...far]);
save('textures/gun/uv/ak47.png',png(tex));
for (const [name,bones] of [['ak47',near],['ak47_lod',far]]) {
    const description = {
        identifier: 'geometry.pixelstrike.'+name, texture_width: tex.w, texture_height: tex.h,
        visible_bounds_width: 4, visible_bounds_height: 3, visible_bounds_offset: [0,.5,0],
    };
    const model = {format_version:'1.12.0','minecraft:geometry':[{description,bones}]};
    // Keep one line per cube for readable geometry and small diffs.
    const json=JSON.stringify(model,null,2)
        .replace(/\[\s+[-.\d,\s]+\]/g, a=>JSON.stringify(JSON.parse(a)))
        .replace(/\{\s*"origin":.*?\n            \}/gs, c=>JSON.stringify(JSON.parse(c)));
    save('geo_models/gun/'+name+'.json',json+'\n');
    console.log(name,bones.length,'bones',bones.flatMap(b=>b.cubes??[]).length,'boxes');
}
save('textures/gun/slot/ak47.png',png(render(near,tex,64,64,{angle:23,yaw:7,elevation:10,margin:2,icon:true})));
save('textures/gun/hud/ak47.png',png(render(near,tex,384,128,{margin:6,mask:true})));
