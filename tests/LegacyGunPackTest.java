package io.github.scsowo.pixelstrike.demo;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

public final class LegacyGunPackTest {
    public static void main(String[] args) throws Exception {
        Path root=Files.createTempDirectory("ps-legacy-pack-");
        try {
            Path pack=root.resolve("pixelstrike_competitive");
            Path guns=Files.createDirectories(pack.resolve("data/pixelstrike/index/guns"));
            Path meta=Files.writeString(pack.resolve("gunpack.meta.json"),"{\"namespace\":\"pixelstrike\"}");
            Path state=root.resolve(".export-state.json");
            String key="io.github.scsowo.pixelstrike.PixelStrike|/assets/pixelstrike/custom/pixelstrike_competitive|pixelstrike_competitive";
            String json="{\"entries\":{\""+key+"\":\"old-hash\"}}";
            Files.writeString(guns.resolve("ak47.json"),"{}");
            Files.writeString(guns.resolve("m4a1_s.json"),"{}");
            assert !LegacyGunPack.skip(pack);
            Files.writeString(state,json.replace(key,key+"-custom"));
            assert !LegacyGunPack.skip(pack);
            Files.writeString(state,json);
            assert LegacyGunPack.skip(pack);
            Files.writeString(guns.resolve("m4a4.json"),"{}");
            Path attachments=Files.createDirectories(guns.resolveSibling("attachments"));
            Files.writeString(attachments.resolve("m4a1_s_stock.json"),"{}");
            Files.writeString(attachments.resolve("m4a1_s_suppressor.json"),"{}");
            assert LegacyGunPack.skip(pack);
            assert Files.readString(state).equals(json) && Files.exists(guns.resolve("m4a4.json"));
            for(String extra:new String[]{"guns/custom.json","attachments/custom.json","ammo/custom.json",
                    "../../another/index/guns/ak47.json"}) {
                Path file=guns.getParent().resolve(extra).normalize();
                Files.createDirectories(file.getParent());
                Files.writeString(file,"{}");
                assert !LegacyGunPack.skip(pack) : extra;
                Files.delete(file);
            }
            Files.writeString(meta,"{\"namespace\":\"other\"}");
            assert !LegacyGunPack.skip(pack);
            Files.writeString(meta,"{\"namespace\":\"pixelstrike\"}");
            Files.writeString(state,"{");
            assert !LegacyGunPack.skip(pack);
            Files.writeString(state,json);
            Files.delete(guns.resolve("m4a1_s.json"));
            assert !LegacyGunPack.skip(pack);
        } finally {
            try(var paths=Files.walk(root)) {
                for(Path path:paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }
}
