package io.github.scsowo.pixelstrike.demo;
import java.util.List;
public class DropRulesTest {
    public static void main(String[] args) {
        var guns=List.of(0,4,40);
        var utilities=List.of(2,8,19);
        for(int i=0;i<3;i++) {
            int pick=i;
            var rule=DropRules.select(guns,utilities,4,40,n->pick);
            assert rule.gun()==0 && rule.utility()==utilities.get(i);
        }
        var empty=DropRules.select(List.of(),List.of(),0,40,n->{throw new AssertionError();});
        assert empty.gun()==-1 && empty.utility()==-1;
        assert DropRules.select(guns,List.of(),8,40,x->0).gun()==0;
        assert DropRules.select(List.of(0,1),List.of(),8,40,x->0).gun()==0;
        for(int i=0;i<16;i++) assert DropRules.autoPickup((i&1)>0,(i&2)>0,(i&4)>0,(i&8)>0)==(i==3);
        assert DropRules.bounce(-.1)==0 && DropRules.bounce(-.3)>0 && DropRules.bounce(-2)<=.23;
        System.out.println("Drop rules tests passed");
    }
}
