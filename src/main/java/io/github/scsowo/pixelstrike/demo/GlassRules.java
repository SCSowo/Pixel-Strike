package io.github.scsowo.pixelstrike.demo;

/** Game balance rules, independent of frame rate and the number of rendered fragments. */
public final class GlassRules {
    private GlassRules() {}

    // About 30 blocks per second, independent of the farthest viewer.
    public static int duration(float radius) {
        return Math.max(1, (int) Math.ceil(radius / 1.5));
    }

    static boolean facade(boolean vertical, boolean alongX, boolean alongZ) {
        return vertical && (alongX != alongZ);
    }

    public static int arrival(double distance, float radius, int ticks) {
        return (int) Math.ceil(ticks * Math.min(1, distance / radius));
    }

    static boolean inCore(double squaredDistance, double radius, boolean protectedGlass) {
        return !protectedGlass && squaredDistance <= radius * radius;
    }

    static boolean breaks(boolean pane, boolean fragile, boolean protectedGlass, double travel) {
        return !protectedGlass && travel >= 0 && (pane ? travel <= 32 : fragile && travel <= 8);
    }

    static int hit(double distanceSquared) {
        return distanceSquared <= 1.5 * 1.5 ? 2 : distanceSquared <= 2.5 * 2.5 ? 1 : 0;
    }

    static float total(float health, float base, int hits) {
        return base + Math.max(0, Math.min(Math.min(4, hits), health - base - 1));
    }
}
