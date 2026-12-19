package io.github.scsowo.pixelstrike.demo;

import java.util.ArrayList;
import java.util.function.IntUnaryOperator;

/** Keep only the highest eligible tier. Ties are resolved once on the server. */
public final class RoundHighlights<T> {
    public enum Tier { COMMON, RARE, EXCEPTIONAL }
    private final ArrayList<T> candidates=new ArrayList<>();
    private Tier top=Tier.COMMON;

    public void add(Tier tier,T value) {
        if(tier.compareTo(top)<0) return;
        if(tier!=top) {
            top=tier;
            candidates.clear();
        }
        candidates.add(value);
    }

    public T choose(IntUnaryOperator draw,T fallback) {
        if(candidates.isEmpty()) return fallback;
        return candidates.get(candidates.size()==1 ? 0 : draw.applyAsInt(candidates.size()));
    }
}
