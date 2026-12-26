package io.github.scsowo.pixelstrike.demo;

public class DamagePreviewTest {
    public static void main(String[] args) {
        var visible=new DamagePreview();
        var safe=new DamagePreview();
        int packets=0,last=-6;
        for(int tick=0;tick<200;tick+=2) {
            assert !safe.update(tick%4==0?0:.5f,tick);
            if(visible.update(5.25f,tick)) {
                assert tick-last==6 && visible.value()==5.25f;
                last=tick;
                packets++;
            }
        }
        assert packets==34;
        assert visible.update(5.5f,200);
        assert visible.update(.5f,202) && visible.value()==0;
        assert !visible.update(0,204);
        assert visible.update(1,206) && visible.update(1,0);
        assert !visible.update(1,1) && visible.update(1,20);
        System.out.println("Damage preview, 200 ticks: unchanged hit "+packets+"/100, safe 0/100");
    }
}
