// Original Pixel Strike M4A1-S. Run with Node 22.15+ from any directory.
import { mesh, rig, lower, upper, magazine, writeRifle } from '../m4/common.mjs';
import { carryHandle, dustCover, grip } from './receiver.mjs';
import { stock, suppressor } from './attachments.mjs';
import { handguard } from './handguard.mjs';

const sides=[-1,1];
const stockPos=[0,9.55,6.28], muzzlePos=[0,9.55,-26.64];

function extension({lod,bone,box,beam,tube}) {
    bone('buffer_tube',[0,9.55,1.5]);
    tube('well',9.55,1.074,6.989,.534,0,6);
    tube('steel',9.55,1.493,1.971,.641,0,6);
    tube('plate',9.55,1.948,2.127,.585,0,6);
    box('plate',0,8.954,5.31,.702,.473,3.393);
    beam('plate',0,3.002,9.143,3.876,8.877,.681,.312);
    // The early stock has a small oval under the end plate.
    box('well',0,8.564,1.564,.62,.129,.179);
    for (const s of sides) {
        box('well',s*.405,8.833,1.554,.151,.388,.17);
        box('well',s*.338,8.636,1.557,.13,.219,.158,0,-s*45);
    }
    if (!lod) {
        box('dark',0,8.761,5.388,.409,.136,1.656);
        for (let i=0;i<2;i++) tube('blue',9.55,2.105+i*.133,2.19+i*.133,.561,0,6);
    }
}

function front({lod,bone,box,beam,tube,boss,stud}) {
    bone('barrel',[0,9.55,-18.42]);
    tube('steel',9.55,-22.957,-18.285,.391,0,6);
    tube('blue',9.55,-24.173,-22.916,.354,0,6);
    tube('steel',9.55,-26.184,-24.119,.392,0,6);
    tube('blue',9.55,-26.685,-26.126,.366,0,6);
    tube('well',9.55,-26.732,-26.584,.414);
    if (!lod) {
        tube('edge',9.55,-24.224,-24.131,.399,0,6);
        tube('well',9.55,-26.191,-26.097,.399,0,6);
    }

    // Straight leading face, tapered rear brace and a notch between the ears.
    bone('front_post',[0,9.55,-20.727]);
    tube('well',9.55,-21.071,-20.514,.484,0,6);
    tube('well',9.55,-19.069,-18.481,.509,0,6);
    box('blue',0,10.889,-20.936,.405,2.325,.179);
    box('well',0,10.197,-19.825,.307,.187,2.366);
    box('well',0,10.104,-18.635,.414,.391,.226);
    beam('blue',0,-20.522,12.031,-18.596,10.194,.333,.181);
    box('well',0,11.697,-20.699,.475,.489,.439);
    box('dark',0,12.022,-20.761,.097,.506,.111);
    for (const s of sides) {
        box('blue',s*.253,11.99,-20.742,.132,.438,.56,0,s*7);
        box('steel',s*.275,12.228,-20.752,.128,.164,.415,0,s*7);
        beam('blue',s*.258,-20.615,12.218,-20.225,11.861,.118,.161);
    }
    box('plate',0,9.212,-20.781,.663,.376,.504);
    box('plate',0,9.161,-18.794,.683,.439,.515);
    if (lod) {
        box('well',0,8.793,-18.781,.277,.432,.241);
        for (const s of sides) {
            box('well',s*.71,8.282,-18.711,.142,.59,.148);
            box('steel',0,8.282+s*.25,-18.711,1.433,.141,.153);
        }
        return;
    }
    for (const z of [-20.794,-18.796]) {
        boss('plate',0,9.177,z,.119,.934);
        for (const s of sides) stud('steel',s*.452,9.179,z,.067);
    }
    for (const s of sides) {
        beam('well',s*.162,-20.392,11.904,-18.725,10.317,.062,.074);
        box('well',s*.204,10.989,-20.928,.043,1.635,.128);
    }
    // A rounded rectangular swivel lies across the bore, not along it.
    bone('swivel',[0,8.975,-18.797]);
    box('well',0,8.805,-18.776,.284,.481,.231,9);
    boss('steel',0,8.952,-18.778,.141,.553);
    for (const s of sides) {
        box('well',s*.747,8.281,-18.701,.126,.311,.134,9);
        box('steel',0,8.281+s*.266,-18.701-s*.042,1.303,.133,.138,9);
        for (const t of sides)
            box('blue',s*.686,8.281+t*.208,-18.701-t*.033,.129,.221,.131,9,-s*t*45);
    }
}

function rifle(lod) {
    const model=mesh(lod);
    rig(model,-35.68);
    model.bone('stock_pos',stockPos);
    model.bone('muzzle_pos',muzzlePos);
    if (!lod) {
        model.bone('refit_stock_view',[12,9,9],null,[0,90,0]);
        model.bone('refit_muzzle_view',[14,9.55,-31],null,[0,90,0]);
    }
    extension(model);
    lower(model,grip);
    upper(model,{flatTop:false});
    dustCover(model);
    carryHandle(model);
    handguard(model);
    front(model);
    magazine(model,{curved:true});
    return model.bones;
}

function part(name,build,pivot) {
    const near=mesh(false),far=mesh(true);
    build(near,pivot);
    build(far,pivot);
    return {name:'m4a1_s_'+name,near:near.bones,far:far.bones,pivot};
}

writeRifle('m4a1_s',rifle(false),rifle(true),[
    part('stock',stock,stockPos),
    part('suppressor',suppressor,muzzlePos),
]);
