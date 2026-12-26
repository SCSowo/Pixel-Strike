package io.github.scsowo.pixelstrike.demo;

public class FlashbangTest {
    public static void main(String[] args) {
        assert Flashbang.duration(0,1)==80;
        assert Flashbang.duration(9,1)==60;
        assert Flashbang.duration(18,1)==0 && Flashbang.duration(30,1)==0;
        for(int d=0;d<18;d++) {
            int direct=Flashbang.duration(d,1);
            assert direct>=Flashbang.duration(d+1,1);
            assert direct>Flashbang.duration(d,0);
            assert Flashbang.duration(d,0)>=Flashbang.duration(d,-1);
        }
        assert Flashbang.alpha(Flashbang.duration(0,-1))<180;
        assert Flashbang.alpha(20)==255 && Flashbang.alpha(80)==255;
        assert Flashbang.alpha(10)==128 && Flashbang.alpha(0)==0 && Flashbang.alpha(-1)==0;
        for(float i=0;i<21;i+=.25f) assert Flashbang.alpha(i)<=Flashbang.alpha(i+.25f);
    }
}
