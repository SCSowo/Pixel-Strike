package io.github.scsowo.pixelstrike.client;

public final class FfaAdjustmentTest {
    public static void main(String[] args) {
        var red=FfaAdjustment.compare(35,100/4.3,100,false);
        assert red.value().equals("35.0 → 23.3") && red.change().equals("-33.6%");
        assert red.start(100)==23 && red.end(100)==35 && red.original()>red.adjusted();
        var green=FfaAdjustment.compare(15,20,100,false);
        assert green.value().equals("15.0 → 20.0") && green.change().equals("+33.3%");
        assert green.start(100)==15 && green.end(100)==20 && green.adjusted()>green.original();
        var cap=FfaAdjustment.compare(250,100,100,false);
        assert cap.start(100)==40 && cap.end(100)==100 && cap.change().equals("-60.0%");
        var multiplier=FfaAdjustment.compare(1.5,1.49999998,5,true);
        assert multiplier.value().equals("x1.50") && multiplier.change().isEmpty();
        var old=FfaAdjustment.compare(Double.NaN,35,100,false);
        assert old.value().equals("35.0") && old.change().isEmpty() && old.start(100)==old.end(100);
        assert FfaAdjustment.compare(0,0,100,false).change().isEmpty();
        assert FfaAdjustment.compare(0,24,100,false).change().equals("+24.0");
        assert FfaAdjustment.compare(Float.MAX_VALUE,100,100,false).end(100)==100;
    }
}
