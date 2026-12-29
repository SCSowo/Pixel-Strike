// M4A1-S furniture on the shared M4 receiver.
const deg=Math.PI/180;
const sides=[-1,1];

export function grip({lod,bone,box,beam,boss}) {
    bone('grip',[0,7.9,-.2]);
    box('plate',0,7.48,-.438,1.151,1.076,1.794);
    beam('plate',0,.188,7.463,.548,7.945,1.117,.344);
    // The heel has a shallower rake than the grip. End each strip inside the
    // sole so the rear edge meets it without a notch or an exposed corner.
    const pitch=31.6,c=Math.cos(pitch*deg),s=Math.sin(pitch*deg),n=lod?4:8;
    for (let i=0;i<n;i++) {
        const d=1.86/n,t=-.93+(i+.5)*d;
        const length=(7.602-4.26+.889*.18+(s-c*.18)*(t-d/2))/(c+s*.18)+.012;
        const mid=length/2+.002*i;
        const y=7.602+t*s-mid*c,z=-.469+t*c+mid*s;
        box('plate',0,y,z,Math.abs(t)>.69 ? .987 : 1.137+i*.002,length,d+.008,pitch);
    }
    beam('plate',0,.486,4.281,2.439,4.633,1.163,.28);
    if (lod) return;
    for (const s of sides) {
        beam('well',s*.544,-.164,7.152,1.338,4.711,.096,1.214);
        beam('blue',s*.573,.407,7.412,1.875,5.026,.052,.059);
        beam('dark',s*.572,-.65,6.816,.772,4.503,.046,.073);
    }
    beam('dark',0,.512,4.152,2.387,4.49,.936,.092);
    beam('well',0,.756,4.174,2.233,4.44,.709,.107);
    boss('well',0,4.308,.494,.226,1.154);
    boss('dark',0,4.308,.494,.123,1.177);
}

// The pressed cover hangs below the open ejection port. Keep its rolled edge
// independent of the moving bolt and the magazine release underneath.
export function dustCover({lod,bone,box,beam,boss}) {
    bone('port_cover',[-.95,9.217,-5.76]);
    box('blue',-.972,8.964,-5.744,.124,.548,3.983,0,9);
    if (lod) return;
    box('steel',-1.032,8.694,-5.747,.132,.112,3.794);
    for (const s of sides) {
        const z=-5.747+s*1.099;
        box('well',-1.051,8.965,z,.051,.39,1.475,0,9);
        box('steel',-1.075,8.965,z,.046,.312,1.376,0,9);
        beam('steel',-1.025,z+.75*s,8.691,z+.875*s,8.813,.106,.115);
        box('edge',-1.063,9.113,z,.039,.042,1.403);
    }
    box('well',-1.072,8.932,-5.748,.181,.399,.456,0,10);
    box('edge',-1.147,8.981,-5.748,.104,.376,.327,0,10);
    boss('plate',-1.12,8.855,-5.748,.073,.179);
}

export function carryHandle({lod,bone,box,beam,boss}) {
    bone('carry_handle',[0,10.395,-4.125]);
    box('well',0,10.417,-4.164,.894,.353,8.707);
    box('blue',0,10.587,-4.183,.953,.127,8.661);
    // Rounded nose. Each rail curls down and back into the base, leaving
    // the long oval window open right through to the opposite side.
    const z0=-7.914,y0=11.221,r=.665;
    const count=lod ? 5 : 8;
    for (let i=0;i<count;i++) {
        const a=(i+.5)*Math.PI/count;
        const length=2*r*Math.tan(Math.PI/(count*2))+.047;
        box(i===0?'steel':'blue',0,y0+r*Math.cos(a),z0-r*Math.sin(a),
            .882-i*.002,.18,length,a/deg);
    }
    // Unlike a flat top, the upper edge climbs towards the rear. The two
    // narrow lips sit above a recessed floor visible in the first person.
    beam('well',0,z0-.019,11.879,-1.17,11.997,.844,.175);
    for (const s of sides) {
        const x=s*.372;
        beam('blue',x,z0-.028,11.909,-.986,12.204,.151,.17);
        beam('blue',s*.363,z0+.061,11.863,-1.038,12.074,.156,.183);
        if (!lod) {
            beam('steel',s*.375,z0+.032,11.986,-1.067,12.283,.147,.037);
            beam('plate',s*.281,-7.81,11.969,-1.562,12.064,.054,.06);
        }
    }
    // Sloping heel, with a shadowed relief below the sight drum.
    beam('well',0,.173,10.524,-.968,12.097,.762,.409);
    beam('plate',0,-.611,10.568,-1.669,11.991,.775,.545);
    beam('plate',0,-.202,10.635,-1.066,11.872,.766,.753);
    box('blue',0,11.931,-1.384,.877,.56,1.117);
    for (const s of sides) {
        beam('blue',s*.41,.175,10.529,-.936,12.163,.136,.19);
        box('blue',s*.379,12.103,-1.452,.151,.322,1.061,2.6);
        beam('well',s*.416,-.238,10.649,-.013,10.875,.138,.12);
    }
    beam('blue',0,-1.875,11.684,-2.088,11.871,.865,.124);
    boss('well',0,11.852,-1.285,.448,.929);
    boss('steel',-.478,11.846,-1.287,.385,.172);
    boss('well',.457,11.846,-1.292,.181,.142);
    if (lod) return;
    // Two rear bevels frame the shallow notch visible from the idle camera.
    beam('plate',0,.246,10.782,-.723,12.118,.512,.078);
    box('plate',0,12.206,-1.195,.581,.081,.662);
    box('dark',0,12.248,-1.227,.277,.049,.536);
    for (const s of sides) {
        beam('blue',s*.308,.249,10.759,-.735,12.118,.112,.106);
        beam('steel',s*.349,.231,10.782,-.715,12.088,.057,.087);
        box('blue',s*.29,12.243,-1.169,.239,.163,.724);
        beam('blue',s*.288,-.744,12.143,-.935,12.291,.232,.121);
        box('steel',s*.303,12.323,-1.181,.196,.048,.533);
        box('well',s*.132,12.277,-1.136,.103,.118,.142);
        box('plate',s*.418,11.127,-.732,.034,.38,.79);
        beam('plate',s*.415,-.281,11.107,-.626,11.577,.042,.257);
        beam('well',s*.412,-.314,10.888,-1.073,10.888,.086,.073);
        beam('steel',s*.432,-7.863,10.627,-1.238,10.627,.118,.054);
    }
    boss('edge',.531,11.846,-1.287,.146,.052);
    box('plate',.557,11.846,-1.287,.025,.038,.244,35);
    boss('blue',-.571,11.846,-1.287,.318,.047);
    boss('edge',-.607,11.846,-1.287,.146,.107);
    boss('well',-.658,11.846,-1.287,.093,.034);
    box('steel',-.682,11.846,-1.287,.023,.03,.118,-29);
    for (let i=0;i<8;i++) {
        const a=i*45*deg;
        box('plate',-.599,11.846+.257*Math.cos(a),-1.287+.257*Math.sin(a),
            .031,.073,.074,45);
    }
}
