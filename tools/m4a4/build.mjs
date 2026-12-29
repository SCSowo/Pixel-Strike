// Original PS M4A4, in the coordinate space of the M4A1-S action tracks.
// Run from any directory with Node 22.15+. X points left, Y up, -Z forward.
import { mesh, rig, lower, upper, magazine, writeRifle } from '../m4/common.mjs';

const deg = Math.PI / 180;
const sides = [-1, 1];

function grip({lod,bone,box,beam}) {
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
}

function rifle(lod) {
    const model=mesh(lod);
    const {bone,box,beam,tube,radial,stud,boss}=model;
    rig(model,-26.25);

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

    lower(model,grip);
    upper(model,{flatTop:true});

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

    magazine(model);
    return model.bones;
}

writeRifle('m4a4',rifle(false),rifle(true));
