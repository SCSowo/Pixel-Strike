package io.github.scsowo.pixelstrike.demo;

import java.awt.image.BufferedImage;
import java.util.*;
import javax.imageio.ImageIO;

public class BotSkinsTest {
    private static void checkArm(BufferedImage image,String path,int u,int v,int sleeveU,int sleeveV) {
        boolean hasSleeve=false;
        for(int y=0;y<16;y++) for(int x=0;x<16;x++) {
            // Alex has two 3x4 end faces above a strip of 4, 3, 4 and 3 pixel wide sides.
            boolean used=y<4?x>=4 && x<10:x<14;
            int base=image.getRGB(u+x,v+y)>>>24;
            int sleeve=image.getRGB(sleeveU+x,sleeveV+y)>>>24;
            assert base==(used?255:0):path+" arm at "+(u+x)+","+(v+y);
            assert used || sleeve==0:path+" sleeve at "+(sleeveU+x)+","+(sleeveV+y);
            if(used && sleeve!=0) hasSleeve=true;
        }
        assert hasSleeve:path+" missing sleeve at "+sleeveU+","+sleeveV;
    }

    private static void check(BotRoster roster,Map<UUID,Boolean> teams) {
        for(boolean attack:new boolean[]{true,false}) {
            int[] counts=new int[BotRoster.STYLES.size()];
            for(UUID id:roster.ids()) {
                if(teams.get(id)!=attack) continue;
                int skin=roster.skin(id,attack);
                assert attack?skin>0:skin<0;
                counts[Math.abs(skin)-1]++;
            }
            var stats=Arrays.stream(counts).summaryStatistics();
            assert stats.getMax()-stats.getMin()<=1:Arrays.toString(counts);
        }
    }

    public static void main(String[] args) throws Exception {
        assert BotRoster.STYLES.size()==5;
        Set<String> textures=new HashSet<>();
        for(String team:List.of("ct","t")) for(String style:BotRoster.STYLES) {
            String path="/assets/pixelstrike/textures/entity/bot/"+team+"_"+style+".png";
            try(var input=BotSkinsTest.class.getResourceAsStream(path)) {
                assert input!=null:path;
                byte[] bytes=input.readAllBytes();
                assert textures.add(Base64.getEncoder().encodeToString(bytes));
                var preview=java.nio.file.Path.of("tests/preview/squad/slim",team+"_"+style+".png");
                assert Arrays.equals(bytes,java.nio.file.Files.readAllBytes(preview)):path;
                var image=ImageIO.read(new java.io.ByteArrayInputStream(bytes));
                assert image.getWidth()==64 && image.getHeight()==64;
                checkArm(image,path,40,16,40,32);
                checkArm(image,path,32,48,48,48);
            }
        }
        var roster=new BotRoster();
        Map<UUID,Boolean> teams=new LinkedHashMap<>();
        Map<UUID,Byte> original=new HashMap<>();
        UUID human=new UUID(0,999);
        teams.put(human,true);
        assert roster.skin(human,true)==0;
        // All IDs collide on hashCode. Both teams still get full sets.
        for(int i=1;i<=20;i++) {
            UUID id=new UUID(i,i);
            boolean attack=i%2==0;
            roster.add(id);
            teams.put(id,attack);
            roster.balanceStyles(teams,attack);
            check(roster,teams);
            original.put(id,roster.skin(id,attack));
        }
        teams.replaceAll((id,side)->!side);
        for(UUID id:roster.ids()) {
            assert roster.skin(id,teams.get(id))==-original.get(id);
            assert new BotRoster().skin(id,true)==0;
        }
        var random=new Random(12345);
        for(int i=0;i<400;i++) {
            var ids=new ArrayList<>(roster.ids());
            UUID removed=ids.get(random.nextInt(ids.size()));
            boolean side=teams.remove(removed);
            roster.ids().remove(removed);
            roster.balanceStyles(teams,side);
            check(roster,teams);
            UUID next=new UUID(42,i);
            roster.add(next);
            teams.put(next,side);
            roster.balanceStyles(teams,side);
            check(roster,teams);
        }
        while(!roster.ids().isEmpty()) {
            var ids=new ArrayList<>(roster.ids());
            UUID id=ids.get(random.nextInt(ids.size()));
            roster.ids().remove(id);
            boolean attack=teams.remove(id);
            roster.balanceStyles(teams,attack);
            check(roster,teams);
        }
        System.out.println("Bot skin assets, swaps and roster balance passed");
    }
}
