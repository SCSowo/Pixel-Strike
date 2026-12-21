package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.network.MatchBoard;

/** Visibility and color must be resolved for the same viewer, even in a teammate's camera. */
public enum MatchOutline {
    VANILLA(null,0), HIDDEN(false,0), ATTACK(true,UiStyle.T), DEFEND(true,UiStyle.CT);

    public final Boolean visible;
    public final int rgb;

    MatchOutline(Boolean visible,int color) {
        this.visible=visible;
        this.rgb=color&0xffffff;
    }

    static MatchOutline resolve(MatchBoard.Row viewer,MatchBoard.Row target,boolean broadcast,boolean excluded) {
        if(target==null || viewer==null && !broadcast) return VANILLA;
        if(excluded || !target.alive() || viewer!=null && viewer.id().equals(target.id())) return HIDDEN;
        // Eliminated participants are Minecraft spectators but still belong to their side.
        if(viewer!=null && viewer.attacker()!=target.attacker()) return HIDDEN;
        return target.attacker()?ATTACK:DEFEND;
    }
}
