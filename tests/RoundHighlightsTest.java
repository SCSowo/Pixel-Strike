package io.github.scsowo.pixelstrike.demo;
import static io.github.scsowo.pixelstrike.demo.RoundHighlights.Tier.*;

public class RoundHighlightsTest {
    public static void main(String[] args) {
        var f=new RoundHighlights<String>();
        assert f.choose(n->{throw new AssertionError();},"").isEmpty();
        f.add(COMMON,"clean");
        f.add(RARE,"two");
        f.add(COMMON,"clean");
        assert f.choose(n->{throw new AssertionError();},"").equals("two");
        f.add(RARE,"close");
        assert f.choose(n->{assert n==2; return 1;},"").equals("close");
        f.add(EXCEPTIONAL,"ace");
        f.add(RARE,"two");
        f.add(EXCEPTIONAL,"last tick");
        assert f.choose(n->{assert n==2; return 0;},"").equals("ace");
        assert f.choose(n->{assert n==2; return 1;},"").equals("last tick");
        System.out.println("Round highlight tests passed");
    }
}
