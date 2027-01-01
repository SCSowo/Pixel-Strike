package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.WaveField;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** A local, live projection of the loaded map. All coordinates below are relative to the charge. */
final class BlastTerrain {
    static final int SKY = 160, CORE = 10, RANGE = 256;
    private static final int WATCH = 34, DIAMETER = 2 * WATCH + 1;
    private static final float INF = Float.POSITIVE_INFINITY;
    private final WaveField.Surface field = new WaveField.Surface(RANGE);
    private final boolean[] blocked = new boolean[DIAMETER * DIAMETER];
    private final float[][] roofs = new float[2 * CORE + 1][2 * CORE + 1];
    private final Vec3 origin;
    final float cx, cy, cz;
    private int last = -1;
    boolean loaded, obstructed;
    float exposure, upperExposure, aperture = 1;
    final List<Wall> walls = new ArrayList<>();
    final List<Opening> openings = new ArrayList<>();
    final List<Tile> tiles = new ArrayList<>();

    record Wall(float x, float z, int nx, int nz, float height, float travel) {}
    record Opening(float x, float y, float z, int tick) {}
    record Tile(float x, float z, float a, float b, float c, float d) {}

    BlastTerrain(Vec3 origin) {
        this.origin = origin;
        cx = offset(origin.x);
        cy = offset(origin.y);
        cz = offset(origin.z);
    }

    private static float offset(double pos) { return (float) (Math.floor(pos) + .5 - pos); }

    interface Blocks {
        boolean loaded(int x, int z);
        boolean solid(int x, int y, int z);
        float roof(int x, int z);
        boolean visible(Vec3 target);
    }

    void sample(ClientLevel world, Vec3 eye, int age, float radius) {
        if (age == last) return;
        var base = BlockPos.containing(origin);
        var pos = new BlockPos.MutableBlockPos();
        update(new Blocks() {
            public boolean loaded(int x, int z) {
                return world.hasChunkAt(pos.setWithOffset(base, x, 0, z));
            }

            public boolean solid(int x, int y, int z) {
                pos.setWithOffset(base, x, y, z);
                var state = world.getBlockState(pos);
                return !state.isAir() && !state.getCollisionShape(world, pos).isEmpty();
            }

            public float roof(int x, int z) {
                if (!loaded(x,z)) return 0;
                int top = world.getHeight(Heightmap.Types.MOTION_BLOCKING, base.getX()+x, base.getZ()+z);
                int limit = Math.min(SKY, top - base.getY());
                for (int y = 1; y < limit; y++) {
                    if (!solid(x,y,z)) continue;
                    var shape = world.getBlockState(pos).getCollisionShape(world, pos);
                    return (float) (y + cy - .5 + shape.min(Direction.Axis.Y));
                }
                return SKY;
            }

            public boolean visible(Vec3 target) {
                return eye.distanceToSqr(origin) < 98 * 98 && world.clip(new ClipContext(eye, target,
                        ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, null)).getType() == HitResult.Type.MISS;
            }
        }, age, radius);
        // A narrow doorway may expose the white core without admitting a full-screen wash.
        // Measure its angular span from the actual camera, including third-person/spectator views.
        if (loaded && exposure > 0 && age < 28) {
            Vec3 across = new Vec3(eye.z-origin.z,0,origin.x-eye.x).normalize();
            int lit=0;
            for (int i=-3; i<=3; i++) {
                Vec3 point = origin.add(across.scale(i*2)).add(0,Math.min(1,roof(0,0)*.5),0);
                if (world.clip(new ClipContext(eye, point, ClipContext.Block.VISUAL,
                        ClipContext.Fluid.NONE, null)).getType()==HitResult.Type.MISS) lit++;
            }
            aperture=.08f+.92f*lit*lit/49;
        }
    }

    void update(Blocks map, int age, float radius) {
        if (last == age || age < 0) return;
        boolean initial = !loaded;
        last = age;
        tiles.clear();
        walls.clear();
        openings.removeIf(o -> age - o.tick >= 8);
        loaded = map.loaded(0,0);
        if (!loaded || radius >= RANGE) return;

        // Recheck the destruction zone and the advancing band of breakable glass. A new opening
        // can change the best path, but it never changes the separate, precomputed damage result.
        boolean changed = initial;
        if (initial || age < 30) {
            int extent = initial ? WATCH : Math.min(WATCH, (int) radius + 5);
            for (int z = -extent; z <= extent; z++) for (int x = -extent; x <= extent; x++) {
                int d2 = x*x + z*z;
                if (!initial && d2 > 81 && d2 < (radius-6)*(radius-6)) continue;
                int i = index(x,z);
                boolean solid = (x != 0 || z != 0) && (!map.loaded(x,z) || map.solid(x,0,z));
                if (blocked[i] == solid) continue;
                if (!initial && !solid && d2 <= 81) breach(x+cx, 0, z+cz, age);
                blocked[i] = solid;
                changed = true;
            }
        }
        if (changed) {
            field.reset();
            obstructed = false;
        }
        int extent = (int) radius + 5;
        field.advanceTo((int) (extent * 1.09f) + 2, (x,y,z) -> {
            boolean solid = near(x,z) ? blocked[index(x,z)] : !map.loaded(x,z) || map.solid(x,0,z);
            if (solid) obstructed = true;
            return solid;
        });

        if (age < 28) {
            // Each strip of the column has its own headroom. A closed centre caps the whole
            // strike, including its edges, until the actual block update arrives.
            for (int x = -CORE; x <= CORE; x++) for (int z = -CORE; z <= CORE; z++) {
                float old = roofs[x+CORE][z+CORE];
                if (!initial && old > 9) continue;
                float top = map.roof(x,z);
                if (!initial && top > old && old > 0 && old <= 9) breach(x+cx, old, z+cz, age);
                roofs[x+CORE][z+CORE] = top;
            }
            float up = Math.min(2, roof(0,0)*.75f);
            exposure = map.visible(origin) ? .46f : 0;
            if (map.visible(origin.add(0,up,0))) exposure += .18f;
            for (int s : new int[]{-1,1}) {
                if (clear(2*s,0) && map.visible(origin.add(2*s,0,0))) exposure += .09f;
                if (clear(0,2*s) && map.visible(origin.add(0,0,2*s))) exposure += .09f;
            }
            exposure = Math.min(1, exposure);
            // A roof opening can reveal the shaft to an observer who still cannot see the charge.
            upperExposure = roof(0,0)>9 && map.visible(origin.add(0,8,0)) ? 1 : 0;
        }
        if (!obstructed || field.exhaustedBefore((int)radius-12)) return;
        // Build just the strip swept during this tick, including the next partial tick.
        int side = Math.min(RANGE-1, extent);
        for (int z = -side; z <= side; z++) for (int x = -side; x <= side; x++) {
            float travel = field.distance(x,z);
            if (!Float.isFinite(travel) || travel > radius + 5) continue;
            if (travel >= radius - 2) {
                float u = x+cx-.5f, v = z+cz-.5f;
                float a=corner(x,z,-1,-1), b=corner(x,z,1,-1), c=corner(x,z,1,1), d=corner(x,z,-1,1);
                if (Math.min(Math.min(a,b),Math.min(c,d))<=radius+1.51f &&
                        Math.max(Math.max(a,b),Math.max(c,d))>=radius)
                    tiles.add(new Tile(u,v,a,b,c,d));
            }
            if (near(x,z) && (travel < 12 && age < 28 || travel >= radius - 11)) {
                contact(map,x,z,1,0,travel);
                contact(map,x,z,-1,0,travel);
                contact(map,x,z,0,1,travel);
                contact(map,x,z,0,-1,travel);
            }
        }
    }

    private void breach(float x, float y, float z, int age) {
        if (openings.size() < 32) openings.add(new Opening(x,y,z,age));
    }

    private void contact(Blocks map, int x, int z, int dx, int dz, float travel) {
        int bx=x+dx, bz=z+dz;
        if (!near(bx,bz) || !blocked[index(bx,bz)] || !map.loaded(bx,bz)) return;
        int h = 1;
        while (h < 5 && map.solid(bx,h,bz)) h++;
        float u=x+cx+.5f*dx, v=z+cz+.5f*dz;
        float arrival = travel + (float) Math.hypot(u,v) - (float) Math.hypot(x,z);
        walls.add(new Wall(u,v,-dx,-dz,h,arrival));
    }

    // Average only connected samples. The diagonal on the far side of a corner cannot
    // pull the wave through it. Subtract the straight-line cost to preserve circular arcs.
    private float corner(int x, int z, int dx, int dz) {
        float extra = delay(x,z);
        int count = 1;
        float a = delay(x+dx,z), b = delay(x,z+dz);
        if (Float.isFinite(a)) { extra+=a; count++; }
        if (Float.isFinite(b)) { extra+=b; count++; }
        if (count == 3) {
            float c = delay(x+dx,z+dz);
            if (Float.isFinite(c)) { extra+=c; count++; }
        }
        return (float) Math.hypot(x+cx+.5f*dx,z+cz+.5f*dz) + extra/count;
    }

    private float delay(int x,int z) {
        return field.distance(x,z) - (float) Math.sqrt(x*x+z*z);
    }

    private static int index(int x,int z) { return (z+WATCH)*DIAMETER + x+WATCH; }
    private static boolean near(int x,int z) { return Math.abs(x)<=WATCH && Math.abs(z)<=WATCH; }
    int cellX(float x) { return (int) Math.floor(x-cx+.5f); }
    int cellZ(float z) { return (int) Math.floor(z-cz+.5f); }

    float roof(int x, int z) {
        return Math.min(roofs[CORE][CORE], underside(x,z));
    }

    float underside(int x,int z) { return roofs[x+CORE][z+CORE]; }

    boolean clear(float x, float z) {
        float d = (float) Math.hypot(x,z);
        return d < .001f || limit(0,0,x/d,z/d,d) >= d;
    }

    // Walk grid boundaries, rather than taking fixed steps that can miss a thin corner.
    float limit(float x, float z, float vx, float vz, float max) {
        return limit(x,z,vx,vz,max,0);
    }

    float beamReach(float vx,float vz,float max) {
        return limit(0,0,vx,vz,max,roof(0,0));
    }

    private float limit(float x, float z, float vx, float vz, float max, float headroom) {
        // A contour endpoint can lie exactly on a face. Choose the cell in the direction of
        // travel before the first step or the glow skips a one-block wall on the positive axes.
        int i = cellX(x + vx*.0001f), k = cellZ(z + vz*.0001f);
        if (solid(i,k,headroom)) return 0;
        int sx = vx < 0 ? -1 : 1, sz = vz < 0 ? -1 : 1;
        float tx = vx == 0 ? INF : (i+cx+.5f*sx-x)/vx;
        float tz = vz == 0 ? INF : (k+cz+.5f*sz-z)/vz;
        while (Math.min(tx,tz) <= max) {
            float t = Math.min(tx,tz);
            boolean stepX = tx <= t+.00001f, stepZ = tz <= t+.00001f;
            if ((stepX && solid(i+sx,k,headroom)) || (stepZ && solid(i,k+sz,headroom))) return Math.max(0,t-.012f);
            if (stepX) { i+=sx; tx+=Math.abs(1/vx); }
            if (stepZ) { k+=sz; tz+=Math.abs(1/vz); }
            if (stepX && stepZ && solid(i,k,headroom)) return Math.max(0,t-.012f);
        }
        return max;
    }

    private boolean solid(int x,int z,float headroom) {
        if (headroom > 0 && (Math.abs(x)>CORE || Math.abs(z)>CORE || roof(x,z)<headroom)) return true;
        return near(x,z) ? blocked[index(x,z)] : !Float.isFinite(field.distance(x,z));
    }

    float arrival(int x,int z) { return field.distance(x,z); }
}
