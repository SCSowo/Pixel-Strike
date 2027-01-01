package io.github.scsowo.pixelstrike.demo;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

/** Only skip the old, standalone TaCZ export. Never move or rewrite a player's pack. */
public final class LegacyGunPack {
    private LegacyGunPack() {}
    private static final String NAME="pixelstrike_competitive";
    private static final String KEY="io.github.scsowo.pixelstrike.PixelStrike|"+CompetitiveGuns.ROOT+"|"+NAME;
    private static final String GUNS="data/pixelstrike/index/guns/";
    private static final Set<String> DATA=Set.of(
            GUNS+"ak47.json",GUNS+"m4a1_s.json",GUNS+"m4a4.json",
            "data/pixelstrike/data/guns/ak47_data.json","data/pixelstrike/data/guns/m4a1_s_data.json",
            "data/pixelstrike/data/guns/m4a4_data.json","data/pixelstrike/data/attachments/m4a1_s_stock_data.json",
            "data/pixelstrike/index/attachments/m4a1_s_stock.json",
            "data/pixelstrike/index/attachments/m4a1_s_suppressor.json",
            "data/pixelstrike/tacz_tags/attachments/allow_attachments/m4a1_s.json");

    public static boolean skip(Path dir) {
        if(dir.getFileName()==null || !NAME.equals(dir.getFileName().toString())) return false;
        Path state=dir.resolveSibling(".export-state.json"), meta=dir.resolve("gunpack.meta.json");
        try {
            if(!Files.isRegularFile(state) || !Files.isRegularFile(meta) || Files.isSymbolicLink(dir)
                    || !Files.isRegularFile(dir.resolve(GUNS+"ak47.json"))
                    || !Files.isRegularFile(dir.resolve(GUNS+"m4a1_s.json"))) return false;
            var entries=JsonParser.parseString(Files.readString(state)).getAsJsonObject().get("entries");
            if(entries==null || !entries.isJsonObject() || !entries.getAsJsonObject().has(KEY)) return false;
            var ns=JsonParser.parseString(Files.readString(meta)).getAsJsonObject().get("namespace");
            if(ns==null || !ns.isJsonPrimitive() || !"pixelstrike".equals(ns.getAsString())) return false;
            try(var files=Files.walk(dir)) {
                return files.allMatch(path -> {
                    if(Files.isSymbolicLink(path)) return false;
                    if(Files.isDirectory(path) || path.equals(meta)) return true;
                    String name=dir.relativize(path).toString().replace('\\','/');
                    return DATA.contains(name) || name.startsWith("assets/pixelstrike/");
                });
            }
        } catch(IOException | RuntimeException unreadable) {
            return false; // Leave unrecognized packs to TaCZ.
        }
    }
}
