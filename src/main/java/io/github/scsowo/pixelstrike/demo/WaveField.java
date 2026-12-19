package io.github.scsowo.pixelstrike.demo;

import java.util.Arrays;

/** Bounded Dijkstra flood. Face steps cost 5, two-axis steps cost 7. */
final class WaveField {
    interface Blocked {
        boolean at(int x, int y, int z);
    }

    private static final int UNIT = 5, DIAGONAL = 7;
    private final int radius, limit, side, plane, origin;
    private final float peak;
    // Zero is unseen, -1 is solid. Positive entries store travel cost + 1.
    private final short[] costs;
    // Maximum edge cost is seven, so eight rotating buckets cover all pending costs.
    private final int[][] buckets = new int[8][128];
    private final int[] sizes = new int[8];
    private int current, pending;

    WaveField(int radius, float peak) {
        if (radius < 1 || radius > 80) throw new IllegalArgumentException("radius");
        this.radius = radius;
        this.peak = peak;
        limit = radius * UNIT;
        side = 2 * radius + 1;
        plane = side * side;
        origin = radius * (plane + side + 1);
        costs = new short[plane * side];
        enqueue(origin, 0);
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
        while (pending > 0 && budget-- > 0) {
            while (sizes[current & 7] == 0) current++;
            int b = current & 7;
            int i = buckets[b][--sizes[b]];
            pending--;
            if (costs[i] != current + 1 || current + UNIT >= limit) continue;
            visit(i - 1, UNIT, blocked);
            visit(i + 1, UNIT, blocked);
            visit(i - side, UNIT, blocked);
            visit(i + side, UNIT, blocked);
            visit(i - plane, UNIT, blocked);
            visit(i + plane, UNIT, blocked);
            if (current + DIAGONAL >= limit) continue;
            diagonals(i, 1, side, blocked);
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
        if (known == 0 && blocked.at(i % side - radius, i / plane - radius, i / side % side - radius)) {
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
