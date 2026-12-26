package io.github.scsowo.pixelstrike.demo;

import java.util.ArrayDeque;
import java.util.function.Consumer;

/** Restore every supporting block before loading any block entity data. */
final class RestoreQueue<T> {
    private final ArrayDeque<T> states=new ArrayDeque<>(),entities=new ArrayDeque<>();

    void add(T key,boolean hasData) {
        states.addLast(key);
        if(hasData) entities.addLast(key);
    }

    boolean drain(int limit,long deadline,Consumer<T> place,Consumer<T> load) {
        for(int i=0;i<limit;i++) {
            if(i>0 && deadline!=Long.MAX_VALUE && System.nanoTime()>=deadline) break;
            if(!states.isEmpty()) {
                place.accept(states.getFirst());
                states.removeFirst();
            } else if(!entities.isEmpty()) {
                load.accept(entities.getFirst());
                entities.removeFirst();
            } else return true;
        }
        return states.isEmpty() && entities.isEmpty();
    }
}
