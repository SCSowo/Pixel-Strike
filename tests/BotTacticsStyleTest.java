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

        // a visible enemy blocks defusing unless the timer is already past the point of no return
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
