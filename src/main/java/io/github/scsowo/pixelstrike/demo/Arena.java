package io.github.scsowo.pixelstrike.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public final class Arena extends SavedData {
    public static final String[] KEYS={"t","ct","a","b","bounds"};
    public int selected;
    // Transient operator input. A half-finished box is never part of a saved map.
    public record Corner(String zone,BlockPos first) {}
    private final Map<net.minecraft.server.level.ServerPlayer,Corner> corners=new WeakHashMap<>();
    public Corner corner(net.minecraft.server.level.ServerPlayer p) {return corners.get(p);}
    public void startCorner(net.minecraft.server.level.ServerPlayer p,String zone) {
        startCorner(p,zone,p.blockPosition());
    }
    public void startCorner(net.minecraft.server.level.ServerPlayer p,String zone,BlockPos pos) {
        corners.put(p,new Corner(zone,pos.immutable()));
    }
    public static BlockPos wandPoint(net.minecraft.world.entity.player.Player p) {
        if(!p.getMainHandItem().is(net.minecraft.world.item.Items.STICK)) return null;
        var hit=p.pick(64,1,false);
        if(hit.getType()!=net.minecraft.world.phys.HitResult.Type.BLOCK) return null;
        var pos=((net.minecraft.world.phys.BlockHitResult)hit).getBlockPos().above();
        return p.level().hasChunkAt(pos) && !p.level().isOutsideBuildHeight(pos)
                && p.level().getWorldBorder().isWithinBounds(pos)?pos:null;
    }
    public void cancelCorner(net.minecraft.server.level.ServerPlayer p) {corners.remove(p);}
    public void clearCorners() {corners.clear();}
    /** Canonical decimal NBT keys only. Slot zero is reserved for sandbox editing. */
    public static int parseSlot(String value) {
        if(value==null || value.isEmpty() || (value.length()>1 && value.charAt(0)=='0')) return -1;
        int slot=0;
        for(int i=0;i<value.length();i++) {
            char c=value.charAt(i);
            if(c<'0' || c>'9') return -1;
            int digit=c-'0';
            if(slot>(Integer.MAX_VALUE-digit)/10) return -1;
            slot=slot*10+digit;
        }
        return slot;
    }
    // Sparse numeric keys preserve existing saves. Never allocate by the largest ID.
    private NavigableSet<Integer> ids() {
        var ids=new TreeSet<Integer>();
        for(String key:slots.getAllKeys()) {
            int id=parseSlot(key);
            if(id>0 && !slots.getCompound(key).isEmpty()) ids.add(id);
        }
        return ids;
    }
    private static int free(Set<Integer> ids) {
        int id=1;
        while(ids.contains(id)) id++;
        return id;
    }
    public int freeSlot() {return free(ids());}
    public int adjacent(boolean next) {
        var ids=ids();
        ids.add(0);
        ids.add(free(ids));
        Integer id=next?ids.higher(selected):ids.lower(selected);
        return id!=null?id:next?ids.first():ids.last();
    }
    public void editSlot(int slot) {
        if(slot==selected || slot<0) return;
        clearCorners();
        selected=slot;
        setDirty();
    }
    final ListTag completed=new ListTag();
    public final CompoundTag slots=new CompoundTag();

    public static Arena get(ServerLevel w) {
        return w.getDataStorage().computeIfAbsent(Arena::load,Arena::new,"pixelstrike_arenas");
    }
    static Arena load(CompoundTag n) {
        Arena a=new Arena();
        int selected=n.getInt("selected");
        if(selected>=0) a.selected=selected;
        a.completed.addAll(n.getList("completed",10));
        a.slots.merge(n.getCompound("slots"));
        return a;
    }
    public CompoundTag save(CompoundTag n) {
        n.putInt("selected",selected);
        n.put("completed",completed.copy());
        n.put("slots",slots.copy());
        return n;
    }
    public CompoundTag current() { return slots.getCompound(Integer.toString(selected)); }
    public void store(CompoundTag slot) {
        slots.put(Integer.toString(selected),slot);
        setDirty();
    }
    public static int[] zone(BlockPos first,BlockPos second) {
        return new int[]{Math.min(first.getX(),second.getX()),Math.max(first.getX(),second.getX()),
                Math.min(first.getY(),second.getY()),Math.max(first.getY(),second.getY()),
                Math.min(first.getZ(),second.getZ()),Math.max(first.getZ(),second.getZ())};
    }
    public static boolean inside(int[] q,BlockPos p,boolean flat) {
        return q.length==6 && p.getX()>=q[0] && p.getX()<=q[1] && p.getZ()>=q[4] && p.getZ()<=q[5]
                && (flat || p.getY()>=q[2] && p.getY()<=q[3]);
    }
    public static boolean valid(int[] q,boolean border) {
        int limit=border ? 511 : 47;
        return q.length==6 && q[0]<=q[1] && q[2]<=q[3] && q[4]<=q[5]
                && (long)q[1]-q[0]<=limit && (long)q[5]-q[4]<=limit && (border || (long)q[3]-q[2]<=24);
    }
    public static boolean ffaReady(CompoundTag n) {
        int[] q=n.getIntArray("bounds");
        return valid(q,true) && q[0]>=-29999984 && q[1]<29999984 && q[4]>=-29999984 && q[5]<29999984;
    }
    // Unassigned legacy maps with bomb sites stay out of the deathmatch rotation.
    public static boolean allowsFfa(CompoundTag map) {
        if(!ffaReady(map)) return false;
        return switch(map.getString("pool")) {
            case "ffa","both" -> true;
            case "defusal" -> false;
            default -> Arrays.stream(KEYS).limit(4).noneMatch(map::contains);
        };
    }
    public static boolean allowsDefusal(CompoundTag map) {
        return !"ffa".equals(map.getString("pool")) && ffaReady(map) && ready(map);
    }
    public static boolean ready(CompoundTag n) {
        int[] border=n.getIntArray("bounds");
        if (n.contains("bounds") && !valid(border,true)) return false;
        for (int i=0;i<4;i++) {
            int[] q=n.getIntArray(KEYS[i]);
            if (!valid(q,false)) return false;
            if (border.length>0 && (q[0]<border[0] || q[1]>border[1] || q[4]<border[4] || q[5]>border[5])) return false;
        }
        return true;
    }
    static int radarKey(CompoundTag slot) {
        int key=1;
        for(String zone:KEYS) key=31*key+Arrays.hashCode(slot.getIntArray(zone));
        return key;
    }
    public ListTag playable() {return playable(Arena::ready);}
    ListTag playable(java.util.function.Predicate<CompoundTag> eligible) {
        var maps=new ListTag();
        for(int i:ids()) {
            var slot=slots.getCompound(Integer.toString(i));
            if(!eligible.test(slot)) continue;
            var row=new CompoundTag();
            row.putInt("slot",i);
            row.putString("name",slot.getString("name"));
            row.putIntArray("layout",layout(slot));
            row.putInt("radar",radarKey(slot));
            if(!ready(slot) || "ffa".equals(slot.getString("pool"))) row.putBoolean("ffaOnly",true);
            if(!allowsFfa(slot)) row.putBoolean("defusalOnly",true);
            maps.add(row);
        }
        return maps;
    }

    /** Operators can find unfinished slots without selecting them or sending world positions. */
    public ListTag drafts() {
        var drafts=new ListTag();
        for(int i:ids()) {
            var slot=slots.getCompound(Integer.toString(i));
            if(slot.isEmpty() || ready(slot)) continue;
            int mask=0;
            for(int j=0;j<KEYS.length;j++)
                if(valid(slot.getIntArray(KEYS[j]),j==4)) mask|=1<<j;
            String name=slot.getString("name");
            if(mask==0 && name.isBlank() && Arrays.stream(KEYS).noneMatch(slot::contains)
                    && !SpawnPoints.configured(slot.getCompound(SpawnPoints.KEY))) continue;
            var row=new CompoundTag();
            row.putInt("slot",i);
            row.putString("name",name);
            row.putInt("mask",mask);
            drafts.add(row);
        }
        return drafts;
    }
    // Project the four zone centres onto the X/Z plane without sending world coordinates.
    private static int[] layout(CompoundTag slot) {
        double[] x=new double[4],z=new double[4];
        for(int i=0;i<4;i++) {
            int[] q=slot.getIntArray(KEYS[i]);
            if(q.length!=6) return new int[8];
            x[i]=((double)q[0]+q[1])/2;
            z[i]=((double)q[4]+q[5])/2;
        }
        var xs=Arrays.stream(x).summaryStatistics();
        var zs=Arrays.stream(z).summaryStatistics();
        double span=Math.max(xs.getMax()-xs.getMin(),zs.getMax()-zs.getMin());
        int[] points=new int[8];
        if(span>0) for(int i=0;i<4;i++) {
            points[2*i]=(int)Math.round((2*x[i]-xs.getMin()-xs.getMax())*500/span);
            points[2*i+1]=(int)Math.round((2*z[i]-zs.getMin()-zs.getMax())*500/span);
        }
        return points;
    }
    public boolean selectPlayable(String target) {
        int slot=parseSlot(target);
        if(slot<1 || !ready(slots.getCompound(target))) return false;
        editSlot(slot);
        return true;
    }
    public static Vec3 spawn(ServerLevel w,int[] q,Set<BlockPos> taken) {
        return spawn(w,q,taken,v->w.noCollision(new net.minecraft.world.phys.AABB(
                v.x-.31,v.y,v.z-.31,v.x+.31,v.y+1.81,v.z+.31)));
    }
    static Vec3 spawn(ServerLevel w,int[] q,Set<BlockPos> taken,java.util.function.Predicate<Vec3> available) {
        int cx=(q[0]+q[1])>>1,cz=(q[4]+q[5])>>1;
        for(int r=0;r<=24;r++) for(int x=cx-r;x<=cx+r;x++) for(int z=cz-r;z<=cz+r;z++) {
            if (Math.max(Math.abs(x-cx),Math.abs(z-cz))!=r || x<q[0] || x>q[1] || z<q[4] || z>q[5]) continue;
            for(int y=q[2];y<=q[3];y++) {
                var p=new BlockPos(x,y,z);
                if (taken.contains(p) || w.isOutsideBuildHeight(p) || !w.getWorldBorder().isWithinBounds(p)) continue;
                var floor=w.getBlockState(p.below()).getCollisionShape(w,p.below());
                if (floor.isEmpty() || !w.getFluidState(p).isEmpty()) continue;
                var v=new Vec3(x+.5,y-1+floor.max(net.minecraft.core.Direction.Axis.Y),z+.5);
                if (!available.test(v)) continue;
                taken.add(p);
                return v;
            }
        }
        return null;
    }
}

