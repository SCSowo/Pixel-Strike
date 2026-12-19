package io.github.scsowo.pixelstrike.client;

public class PanelMotionTest {
    public static void main(String[] args) {
        PanelMotion p=new PanelMotion();
        assert p.sample(0,false)==0;
        assert p.sample(1,true)==0;
        float mid=p.sample(91,true);
        assert mid>0 && mid<1;
        assert p.sample(181,true)==1;
        assert p.sample(501,false)==1;
        float interrupted=p.sample(561,false);
        assert interrupted>0 && interrupted<1;
        assert p.sample(561,true)==interrupted;
        assert p.sample(741,true)==1;
        assert p.sample(742,false)==1;
        assert p.sample(862,false)==0;
        p.sample(900,true);
        p.reset();
        assert p.sample(950,false)==0;
        System.out.println("Panel motion tests passed");
    }
}
