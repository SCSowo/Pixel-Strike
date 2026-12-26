package io.github.scsowo.pixelstrike.demo;

public class BotTacticsStyleTest {
    public static void main(String[] args) {
        // hidden job assignment: small teams stay rifle/entry, big teams get one sniper and one lurker
        assert BotTactics.roleFor(0, 1) == BotTactics.Role.ENTRY;
        assert BotTactics.roleFor(0, 2) == BotTactics.Role.ENTRY;
        assert BotTactics.roleFor(1, 2) == BotTactics.Role.RIFLE;
        assert BotTactics.roleFor(0, 3) == BotTactics.Role.SNIPER;
        assert BotTactics.roleFor(1, 4) == BotTactics.Role.LURKER;
        int snipers = 0, lurkers = 0;
        for (int i = 0; i < 5; i++) {
            var role = BotTactics.roleFor(i, 5);
            if (role == BotTactics.Role.SNIPER) snipers++;
            if (role == BotTactics.Role.LURKER) lurkers++;
        }
        assert snipers == 1 && lurkers == 1;

        // temperament changes the escape lead but never the hard defuse rule
        assert BotTactics.escapeLead(BotTactics.Personality.CONSERVATIVE)
                > BotTactics.escapeLead(BotTactics.Personality.BALANCED);
        assert BotTactics.escapeLead(BotTactics.Personality.BALANCED)
                > BotTactics.escapeLead(BotTactics.Personality.AGGRESSIVE);

        // Losing sight for one more tick cannot turn a full wait into instant fire.
        for(int skill=0;skill<3;skill++) {
            int prior=0;
            for(int gap=1;gap<=91;gap++) {
                int now=BotTactics.reaction(skill,10,gap,1);
                assert now>=3 && now>=prior && (prior==0 || now-prior<=1);
                prior=now;
            }
            assert prior==24-8*skill;
            assert BotTactics.reaction(skill,100,1,1)>=3;
            assert BotTactics.reaction(skill,0,0,.5)>prior;
        }
        assert BotTactics.threat(100,1,true)<BotTactics.threat(81,1,false);
        assert BotTactics.threat(100,1,true)>BotTactics.threat(9,1,false);
        // Dust II B: 13 seconds left, no kit, within eye reach.
        assert BotTactics.canFinish(260,false,0,3.5);
        assert BotTactics.canFinish(201,false,0,4.5);
        assert !BotTactics.canFinish(201,false,0,5.1);
        double stalled=BotTactics.defuseCost(5,false,true,false,false);
        assert stalled<Double.MAX_VALUE && stalled>BotTactics.defuseCost(6,false,false,false,false);
        assert BotTactics.defuseCost(3,false,true,true,false)==BotTactics.defuseCost(3,false,false,true,false);

        // A visible enemy always blocks defusing.
        assert BotTactics.defuseSafe(false, 800, 200);
        assert BotTactics.defuseSafe(false, 100, 200);
        assert !BotTactics.defuseSafe(true, 400, 200);
        assert !BotTactics.defuseSafe(true, 200, 200);
        assert !BotTactics.defuseSafe(true, 150, 200);

        // deterministic across calls
        int hash = "AI test".hashCode();
        assert BotTactics.personality(hash) == BotTactics.personality(hash);

        // rotation chance follows temperament and stays inside a sane range
        assert BotTactics.reinforceChance(1f) > BotTactics.reinforceChance(0f);
        assert BotTactics.reinforceChance(-1f) < BotTactics.reinforceChance(0f);
        assert BotTactics.reinforceChance(1e6f) <= 100 && BotTactics.reinforceChance(-1e6f) >= 0;

        // heard gun kind changes how the bot leaves cover
        assert BotTactics.maneuver(BotTactics.GunKind.SNIPER, 0f, 75) == BotTactics.Maneuver.NONE;
        assert BotTactics.maneuver(BotTactics.GunKind.RIFLE, 0f, 75) == BotTactics.Maneuver.WIDE;
        assert BotTactics.maneuver(BotTactics.GunKind.SNIPER, 0f, 5) == BotTactics.Maneuver.SHOULDER;
        int aggressive = 0, conservative = 0;
        for (int roll = 0; roll < 100; roll++) {
            var a = BotTactics.maneuver(BotTactics.GunKind.RIFLE, 1f, roll);
            var c = BotTactics.maneuver(BotTactics.GunKind.RIFLE, -1f, roll);
            if (a == BotTactics.Maneuver.JUMP || a == BotTactics.Maneuver.WIDE) aggressive++;
            if (c == BotTactics.Maneuver.JUMP || c == BotTactics.Maneuver.WIDE) conservative++;
        }
        assert aggressive > conservative;
    }
}
