// The two built-in parts are separate TaCZ items. Use rifle coordinates until
// export so the assembled silhouette and the inventory image stay in sync.
const sides=[-1,1];

export function stock({lod,bone,box,beam,tube,radial,boss,stud},mount) {
    bone('sleeve',mount,null);
    // Thin rounded cheek, short flat skirt and a narrow lip at the tube joint.
    tube('plate',9.55,6.31,13.43,.644,0,8);
    if (!lod) for (let i=-3;i<=3;i++) {
        radial(Math.abs(i)<2?'blue':'well',i*22.5,.587,9.862,.263,.122,7.142-i*.003);
    }
    box('plate',0,8.977,9.886,1.175,.736,7.174);
    if (!lod) for (const s of sides) {
        box('well',s*.563,9.145,9.88,.151,.674,7.152);
        box('blue',s*.554,8.816,9.882,.142,.212,7.154,0,s*22.5);
    }
    box('dark',0,8.642,9.891,1.141,.128,7.193);
    tube('blue',9.55,6.234,6.36,.674,0,6);
    box('well',0,8.967,6.305,1.179,.741,.119);

    // The slot in front of the heel passes through both sides of the web.
    bone('web',mount,'sleeve');
    box('plate',0,8.31,9.623,.765,.72,3.854);
    box('plate',0,8.423,13.267,.76,.471,.341);
    box('plate',0,8.114,12.502,.757,.399,2.003);
    beam('plate',0,9.698,8.231,13.474,6.761,.763,.585);
    beam('plate',0,11.217,8.106,13.35,7.277,.754,.557);
    box('plate',0,7.862,12.962,.75,.479,1.022);
    beam('well',0,10.427,7.69,13.517,6.487,.826,.122);
    box('dark',0,7.974,7.866,.941,.169,.682);
    if (!lod) for (const s of sides) {
        box('plate',0,8.441,12.32+s*.79,.751,.106,.106,45);
        box('well',s*.384,8.346,9.113,.068,.512,.18);
        box('dark',s*.416,8.312,8.023,.096,.491,.148);
    }

    // Release paddle flares down at the back. A thin pad below the front
    // surrounds the exposed end of the locking pin.
    bone('paddle',mount,'sleeve');
    box('well',0,7.892,9.243,1.072,.636,1.592);
    beam('well',0,8.171,7.794,8.559,7.996,1.048,.412);
    beam('well',0,9.889,7.927,11.331,7.187,1.088,.66);
    box('well',0,7.173,11.364,1.066,.572,.332);
    if (!lod) {
        beam('blue',0,8.415,8.19,9.934,8.19,1.091,.068);
        beam('blue',0,9.91,8.199,11.494,7.387,1.097,.065);
        beam('dark',0,9.984,7.584,11.249,6.935,1.059,.131);
        box('plate',0,7.449,8.903,.446,.383,.414);
        boss('well',0,7.376,8.903,.13,.475);
        for (const s of sides) stud('dark',s*.21,7.381,8.903,.082);
    }

    // Heel in end view: round hood, inset keyhole and a tapered rubber toe.
    bone('buttplate',mount,'sleeve');
    tube('dark',9.55,13.314,13.633,.796,0,8);
    box('dark',0,9.04,13.497,1.563,1.072,.305);
    box('dark',0,8.101,13.482,1.127,1.062,.318);
    box('dark',0,7.241,13.489,.818,1.027,.296);
    for (const s of sides) {
        box('dark',s*.516,7.781,13.505,.257,2.158,.337,0,s*8.9);
        if (lod) continue;
        box('plate',s*.542,7.859,13.339,.166,2.303,.124,0,s*8.9);
        box('plate',s*.713,9.07,13.345,.152,1.161,.133);
    }
    tube('dark',6.858,13.317,13.662,.439,0,6);
    tube('rivet',9.55,13.61,13.695,.519,0,8);
    if (lod) return;
    box('rivet',0,9.031,13.669,.443,.496,.077);
    for (let i=0;i<16;i++) {
        const a=i*22.5;
        if (i===7||i===8||i===9) continue;
        radial(i<4||i>12?'well':'plate',a,.565,13.69,.258,.139,.121-i*.002);
    }
    for (let i=0;i<10;i++) box('plate',0,6.749+i*.187,13.664,.56+i*.07,.061,.05);
    // Retain the daylight between the sling bar and the comb.
    box('well',0,10.304,12.47,.275,.093,1.926);
    box('well',0,10.195,11.531,.29,.201,.128);
    beam('well',0,11.51,10.248,11.606,10.305,.281,.101);
}

export function suppressor({lod,bone,tube,radial},mount) {
    bone('coupling',mount,null);
    if (lod) {
        tube('steel',9.55,-27.267,-26.478,.493,0,6);
        tube('well',9.55,-35.431,-26.947,.751,0,8);
        tube('plate',9.55,-35.645,-35.378,.682,0,8);
        return;
    }
    tube('edge',9.55,-26.829,-26.478,.456,0,6);
    tube('steel',9.55,-26.908,-26.681,.547,0,6);
    tube('plate',9.55,-27.206,-26.806,.637,0,8);
    tube('well',9.55,-27.291,-26.951,.735,0,8);
    tube('dark',9.55,-27.382,-27.239,.744,0,8);

    // Three dark sections share a slightly recessed core at the two joins.
    // Keep a continuous top reflection and a much darker underside.
    bone('can',mount,'coupling');
    tube('dark',9.55,-35.504,-27.218,.726,0,8);
    for (const [start,end] of [[-29.948,-27.307],[-32.581,-30.005],[-35.43,-32.642]]) {
        for (let i=0;i<16;i++) {
            const a=i*22.5, t=Math.min(i,16-i);
            const m=['blue','well','steel','well','plate','plate','dark','dark','dark'][t];
            radial(m,a,.628,(start+end)/2,.303,.253,end-start-.0015*i);
        }
    }
    // Narrow longitudinal flutes on the rear band, visible at grazing angles.
    for (let i=0;i<16;i++) {
        const angle=i*22.5;
        if (i%8===0) continue;
        radial('dark',angle,.751,-29.012,.142,.029,1.265);
        radial('well',angle,.765,-29.011,.096,.016,1.172);
    }
    bone('endcap',mount,'coupling');
    tube('plate',9.55,-35.568,-35.401,.702,0,8);
    tube('well',9.55,-35.644,-35.55,.64,0,8);
    for (let i=0;i<16;i++) {
        radial('blue',i*22.5,.643,-35.563,.27,.081,.194-i*.002);
    }
    // Shallow crown and a recessed black centre.
    for (let i=0;i<12;i++) radial('plate',i*30,.146,-35.655,.096,.071,.064-i*.0015);
    tube('coverShadow',9.55,-35.656,-35.598,.114,0,6);
}
