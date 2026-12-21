package io.github.scsowo.pixelstrike.client;

import java.util.List;
import io.github.scsowo.pixelstrike.client.TeamLabels.Box;

public class TeamLabelsTest {
    public static void main(String[] args) {
        var first=new Box(40,100,50);
        var second=new Box(45,100,60).above(List.of(first));
        assert second.y()==84;
        assert new Box(16,94,34).above(List.of(first,second)).y()==68;
        assert new Box(92,99,20).above(List.of(first)).y()==99;
        assert new Box(40,84,50).above(List.of(first)).y()==84;
        assert new Box(60,16,33).above(List.of(first,second)).y()==16;
        System.out.println("Team label placement passed");
    }
}
