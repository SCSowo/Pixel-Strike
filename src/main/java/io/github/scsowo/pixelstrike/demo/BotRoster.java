package io.github.scsowo.pixelstrike.demo;

import java.util.*;

/** A seat can change sides or occupants. Difficulty belongs to the bot until it leaves. */
final class BotRoster {
    private final Map<UUID,Integer> levels=new LinkedHashMap<>();

    Set<UUID> ids() {return levels.keySet();}
    void add(UUID id) {levels.putIfAbsent(id,1);}
    int skill(UUID id) {return levels.getOrDefault(id,1);}

    // Request.value is limited to 32 characters. An old click cannot change a replacement bot.
    void cycle(String compactId) {
        for(var entry:levels.entrySet()) {
            if(entry.getKey().toString().replace("-","").equals(compactId)) {
                entry.setValue((entry.getValue()+1)%3);
                return;
            }
        }
    }
}
