package io.github.scsowo.pixelstrike.demo;

import java.util.Map;
import java.util.WeakHashMap;

/** Per-connection delivery state. Flash expiration follows the camera, not the player. */
final class UtilityFrames<T> {
    private record Last(int tick,boolean shared,int flashEnd) {}
    private final Map<T,Last> sent=new WeakHashMap<>();
    final UtilityDelta.Sender<T> deltas=new UtilityDelta.Sender<>();

    boolean due(T viewer,int now,boolean compact,boolean shared,boolean moving,boolean dirty,int flash) {
        if(!shared && flash==0) return sent.remove(viewer)!=null;
        int end=flash>0?now+flash:0;
        var old=sent.get(viewer);
        // Refresh flash-only frames before UtilityView's 32-tick expiry. Flying
        // projectiles and changes to smoke holes always use the fast path.
        int interval=!shared?20:compact?8:4;
        // Align with RoundUtility's four-tick sampling, even after an off-cycle event.
        if(old!=null && !dirty && !moving && shared==old.shared && end==old.flashEnd
                && now>=old.tick && now-old.tick<interval && now%interval!=0) return false;
        sent.put(viewer,new Last(now,shared,end));
        return true;
    }

    void forget(T viewer) {sent.remove(viewer);deltas.forget(viewer);}
    void clear() {sent.clear();deltas.clear();}
}
