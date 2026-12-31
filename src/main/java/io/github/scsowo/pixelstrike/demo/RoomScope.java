package io.github.scsowo.pixelstrike.demo;

import java.util.IdentityHashMap;
import java.util.function.Supplier;

/** One state container per room. Enter only around synchronous server callbacks. */
final class RoomScope {
    static final RoomScope LOBBY=new RoomScope();
    private static final ThreadLocal<RoomScope> CURRENT=ThreadLocal.withInitial(()->LOBBY);
    private final IdentityHashMap<Local<?>,Object> data=new IdentityHashMap<>();

    static final class Local<T> {
        private final Supplier<T> factory;
        Local(Supplier<T> factory) {this.factory=factory;}
        @SuppressWarnings("unchecked")
        T get() {
            var store=CURRENT.get().data;
            T value=(T)store.get(this);
            if(value==null) {
                value=factory.get();
                store.put(this,value);
            }
            return value;
        }
    }

    static RoomScope current() {return CURRENT.get();}
    static RoomScope enter(RoomScope next) {
        var old=CURRENT.get();
        CURRENT.set(next);
        return old;
    }
    void clear() {data.clear();}
}
