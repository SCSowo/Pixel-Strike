package io.github.scsowo.pixelstrike.demo;

public class BotMindTest {
    public static void main(String[] args) {
        var fresh = new BotMind();
        assert fresh.form == 0 && fresh.tilt == 0 && fresh.focus == 0;

        var killer = new BotMind();
        killer.kill();
        assert killer.form > 0 && killer.tilt < 0 + 1e-6f;

        var dead = new BotMind();
        dead.death();
        assert dead.form < 0 && dead.tilt > 0;

        // trailing by two: more focused, more tilted; leading by two: better form, looser focus
        var trailing = new BotMind();
        trailing.round(false, -2, true);
        assert trailing.focus > 0.05f && trailing.tilt > 0.1f;

        var leading = new BotMind();
        leading.round(true, 3, false);
        assert leading.form > 0;
        assert leading.focus <= 0;

        // spread follows form/tilt and never goes negative; aggression is bounded
        var good = new BotMind();
        good.form = 1;
        var bad = new BotMind();
        bad.tilt = 1;
        assert good.spread(2) < new BotMind().spread(2);
        assert bad.spread(2) > new BotMind().spread(2);
        for (int i = 0; i < 50; i++) {
            good.round(false, -3, true);
            assert good.form >= -1 && good.form <= 1;
            assert good.tilt >= 0 && good.tilt <= 1;
            assert good.focus >= 0 && good.focus <= 1;
            assert good.aggression() >= -1 && good.aggression() <= 1;
        }

        // halftime calms the values down
        float before = good.tilt;
        good.halftime();
        assert good.tilt <= before;
    }
}
