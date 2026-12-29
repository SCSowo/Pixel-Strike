// The two moulded shells taper together about the barrel centreline.
const deg=Math.PI/180;
const front=-18.224, rear=-9.666, length=rear-front;
const radius=z=>1.086+.10*(z-front)/length;
const pitch=Math.atan(.10/length)/deg;

export function handguard({lod,bone,box,tube}) {
    bone('handguard_default',[0,9.55,(front+rear)/2]);
    tube('plate',9.55,-18.528,-18.173,.933,0,6);
    tube('plate',9.55,-9.732,-8.422,.906,0,6);
    if (lod) {
        tube('blue',9.55,-9.245,-8.498,1.072,0,6);
    } else {
        // A stepped compression ring with narrow valleys between the turns.
        for (let i=0;i<6;i++) {
            const z=-9.556+i*.177;
            tube('blue',9.55,z,z+.148,.961+i*.034,0,6);
        }
        tube('well',9.55,-18.296,-18.138,1.044,0,8);
        tube('well',9.55,-9.753,-9.594,1.138,0,8);
    }

    // Tilt each facet along its local normal. This keeps the broad highlight
    // continuous through the full length of the handguard between the ribs.
    function panel(m,angle,start,end,w,h,lift=0,x=0) {
        const z=(start+end)/2, r=radius(z)+lift-h/2, a=angle*deg;
        box(m,r*Math.sin(a)+x*Math.cos(a),9.55+r*Math.cos(a)-x*Math.sin(a),
            z,w,h,end-start,pitch,angle);
    }
    const steps=lod ? 4 : 8;
    for (let i=0;i<steps*2;i++) {
        if (!lod && i%steps===0) continue;
        const angle=i*180/steps;
        const m=angle>90 && angle<270 ? 'plate' : 'well';
        panel(m,angle,front+i*.001,rear-i*.001,lod ? .993 : .4755,.302);
    }
    for (const a of [90,270]) {
        panel('plate',a,front+.012,rear-.019,.197,.134,.072);
        if (!lod) panel('blue',a,front+.029,rear-.034,.102,.074,.084);
    }
    if (lod) {
        // Retain the segmented outline on dropped rifles.
        for (let i=1;i<12;i++) {
            const z=front+length*i/12, r=radius(z)+.052;
            box('steel',0,9.55,z,2*r,.79*r,.119);
            box('steel',0,9.55,z,2*r,.79*r,.115,0,90);
        }
        return;
    }

    // Eleven raised transverse ribs stop either side of the perforated spine.
    // Each box supplies two opposite faces, with the end faces offset slightly.
    for (let i=1;i<12;i++) {
        const z=front+length*i/12, r=radius(z)+.055;
        for (let k=-3;k<=3;k++)
            box('steel',0,9.55,z,2*r,2*r*Math.tan(Math.PI/16),.112-k*.003,0,k*22.5);
    }

    // Six recesses in each half. A backing strip sits below the openings,
    // with the narrow lips and the small chamfers proud of the dark floor.
    for (const a of [0,180]) {
        panel('rivet',a,front+.036,rear-.04,.575,.125,-.123);
        for (const s of [-1,1])
            panel('blue',a,front+.021,rear-.022,.103,.19,.021,s*.266);
        let start=front+.013;
        for (let i=0;i<6;i++) {
            const z=front+.868+i*1.038;
            panel('well',a,start,z-.227,.464,.2);
            for (const s of [-1,1]) for (const t of [-1,1]) {
                const at=z+t*.213;
                box('well',s*.201,9.55+(a===0?1:-1)*(radius(at)-.081),at,
                    .154,.154,.154,0,0,45);
            }
            start=z+.227;
        }
        panel('well',a,start,rear-.025,.464,.2);
    }
}
