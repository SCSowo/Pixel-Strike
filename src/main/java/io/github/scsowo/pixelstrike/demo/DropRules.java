package io.github.scsowo.pixelstrike.demo;

import java.util.List;
import java.util.function.IntUnaryOperator;

public final class DropRules {
    private DropRules() {}
    public record Selection(int gun,int utility) {}
    public static Selection select(List<Integer> guns,List<Integer> utilities,int hand,int offhand,
                                   IntUnaryOperator random) {
        int gun=guns.isEmpty() ? -1 : guns.get(0);
        return new Selection(gun, utilities.isEmpty() ? -1 : utilities.get(random.applyAsInt(utilities.size())));
    }
    public static boolean autoPickup(boolean active,boolean attacker,boolean carrier,boolean planted) {
        return active && attacker && !carrier && !planted;
    }
    public static double bounce(double speed) {
        return speed < -0.15 ? Math.min(0.23,-speed*0.34) : 0;
    }
}
