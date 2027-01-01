package io.github.scsowo.pixelstrike.demo;

import java.util.Arrays;

/** Bounded Dijkstra flood. Face steps cost 5, two-axis steps cost 7. */
public final class WaveField {
    public interface Blocked {
        boolean at(int x, int y, int z);
    }

    private static final int UNIT = 5, DIAGONAL = 7;
    private final int radius, limit, side, plane, origin;
    private final boolean flat;
    private final float peak;
    // Zero is unseen, -1 is solid. Positive entries store travel cost + 1.
    private final short[] costs;
    // Maximum edge cost is seven, so eight rotating buckets cover all pending costs.
    private final int[][] buckets = new int[8][128];
    private final int[] sizes = new int[8];
    private int current, pending;

    WaveField(int radius, float peak) {
        this(radius, peak, false);
    }

    private WaveField(int radius, float peak, boolean flat) {
        if (radius < 1 || radius > (flat ? 256 : 80)) throw new IllegalArgumentException("radius");
        this.flat = flat;
        this.radius = radius;
        this.peak = peak;
        limit = radius * UNIT;
        side = 2 * radius + 1;
        plane = side * side;
        origin = radius * ((flat ? 0 : plane) + side + 1);
        costs = new short[flat ? plane : plane * side];
        enqueue(origin, 0);
    }

    /** Client-side ground transport. Never shares or revises the server's damage field. */
    public static final class Surface {
        private final WaveField field;

        public Surface(int radius) {
            field = new WaveField(radius, 0, true);
        }

        public void reset() {
            Arrays.fill(field.costs, (short) 0);
            Arrays.fill(field.sizes, 0);
            field.current = field.pending = 0;
            field.enqueue(field.origin, 0);
        }

        public void advanceTo(int distance, Blocked blocked) {
            field.advance(Integer.MAX_VALUE, blocked, distance * UNIT);
        }

        public boolean exhaustedBefore(int distance) {
            return field.pending == 0 && field.current < distance * UNIT;
        }

        /** Exact radial timing on open ground plus the extra cost of the shortest detour. */
        public float distance(int x, int z) {
            if (Math.abs(x) >= field.radius || Math.abs(z) >= field.radius) return Float.POSITIVE_INFINITY;
            int cost = field.costs[field.origin + x + z * field.side] - 1;
            if (cost < 0 || (field.pending > 0 && cost > field.current)) return Float.POSITIVE_INFINITY;
            int diagonal = Math.min(Math.abs(x), Math.abs(z));
            int direct = Math.abs(Math.abs(x) - Math.abs(z)) * UNIT + diagonal * DIAGONAL;
            return (float) Math.sqrt(x * x + z * z) + (float) (cost - direct) / UNIT;
        }
    }

    private void enqueue(int index, int distance) {
        int b = distance & 7;
        if (sizes[b] == buckets[b].length) {
            buckets[b] = Arrays.copyOf(buckets[b], sizes[b] * 2);
        }
        buckets[b][sizes[b]++] = index;
        costs[index] = (short) (distance + 1);
        pending++;
    }

    void advance(int budget, Blocked blocked) {
        advance(budget, blocked, limit);
    }

    private void advance(int budget, Blocked blocked, int until) {
        while (pending > 0 && budget-- > 0) {
            while (sizes[current & 7] == 0) current++;
            if (current > until) return;
            int b = current & 7;
            int i = buckets[b][--sizes[b]];
            pending--;
            if (costs[i] != current + 1 || current + UNIT >= limit) continue;
            visit(i - 1, UNIT, blocked);
            visit(i + 1, UNIT, blocked);
            visit(i - side, UNIT, blocked);
            visit(i + side, UNIT, blocked);
            if (!flat) {
                visit(i - plane, UNIT, blocked);
                visit(i + plane, UNIT, blocked);
            }
            if (current + DIAGONAL >= limit) continue;
            diagonals(i, 1, side, blocked);
            if (flat) continue;
            diagonals(i, 1, plane, blocked);
            diagonals(i, side, plane, blocked);
        }
    }

    private void diagonals(int i, int a, int b, Blocked blocked) {
        // Both adjacent faces must be open. Never cut through a solid corner.
        if (costs[i-a] > 0 && costs[i-b] > 0) visit(i-a-b, DIAGONAL, blocked);
        if (costs[i+a] > 0 && costs[i-b] > 0) visit(i+a-b, DIAGONAL, blocked);
        if (costs[i-a] > 0 && costs[i+b] > 0) visit(i-a+b, DIAGONAL, blocked);
        if (costs[i+a] > 0 && costs[i+b] > 0) visit(i+a+b, DIAGONAL, blocked);
    }

    private void visit(int i, int weight, Blocked blocked) {
        int known = costs[i];
        int next = current + weight;
        if (known != 0 && known <= next + 1) return;
        if (known == 0 && blocked.at(i % side - radius, flat ? 0 : i / plane - radius, i / side % side - radius)) {
            costs[i] = -1;
            return;
        }
        enqueue(i, next);
    }

    double frontierDistance() {
        return (double) current / UNIT;
    }

    float loss(int x, int y, int z, float health) {
        if (Math.abs(x) >= radius || Math.abs(y) >= radius || Math.abs(z) >= radius) return 0;
        int cost = costs[origin + x + y * plane + z * side] - 1;
        if (cost < 0 || (pending > 0 && cost > current)) return 0;
        double t = (double) cost / limit;
        return Math.min(health, Math.round(peak * (1 - t * t) * (1 - t * t)));
    }
}
