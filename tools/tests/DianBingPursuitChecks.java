package tv.wanban.apps.dianbing;

import android.graphics.Canvas;
import java.nio.file.Files;
import java.nio.file.Path;
import static tv.wanban.apps.dianbing.DianBingChecks.*;

/** Arrow collisions, playable pursuit rows and migration use production game code. */
public final class DianBingPursuitChecks {
    static TroopGame.Arrow arrow(TroopGame g, int lane, float x) {
        for (TroopGame.Arrow a : g.arrows) if (!a.alive) {
            a.alive = true; a.resolved = false; a.loss = 0; a.lane = lane; a.x = x; a.speed = 280; return a;
        }
        throw new AssertionError("arrow pool");
    }
    static int field(TroopGame g, String name) throws Exception {
        java.lang.reflect.Field f = TroopGame.class.getDeclaredField(name); f.setAccessible(true); return f.getInt(g);
    }
    static void arrowRules() {
        for (int count = 1; count <= 45; count++) for (int lane = 0; lane < 5; lane++) {
            TroopGame g = fresh(); g.mainCount = count; g.lane = lane; g.mainY = GameConfig.LANE_Y[lane];
            TroopGame.Arrow a = arrow(g, lane, 405); int expected = (int) Math.ceil(count * .25);
            check(TroopGame.arrowDamage(count) == expected, "percentage loss rounds up for every supported army size");
            g.update(.025f);
            check(g.mainCount == count - expected && a.resolved && a.loss == expected && g.arrowLoss == expected && g.arrowHits == 1,
                    "arrow forecast equals single collision settlement on all five lanes");
            if (!g.over) { a.x = 405; g.update(.025f); check(g.mainCount == count - expected, "same arrow never deals damage twice"); }
            check(count != 1 || g.over, "last soldier can die to an arrow");
        }
        TroopGame g = fresh(); g.mainCount = 36; rescue(g, 1, 6, 1000);
        check(TroopGame.arrowDamage(g.mainCount) == 9 && g.dispatch() && g.mainCount == 24
                && TroopGame.arrowDamage(g.mainCount) == 6, "dispatch immediately changes visible loss from nine to six");
        arrow(g, 2, 405); g.update(.025f);
        check(g.mainCount == 18 && g.partyCount == 12 && g.total() == 30, "only main army takes arrow damage; party remains exposed to return timing");
        g = fresh(); g.mainCount = 24; g.partyActive = g.partyPickedUp = true; g.partyCount = 12; g.missionAge = 3.99f;
        arrow(g, 2, 405); g.update(.025f);
        check(!g.partyActive && g.mainCount == 27 && g.arrowLoss == 9, "party returning before impact joins the damage calculation");
        g = fresh(); g.mainCount = 36; arrow(g, 2, 500); g.shift(-1); tick(g, .4f);
        check(g.mainCount == 36 && g.arrowHits == 0, "timely lane movement dodges the arrow entirely");
        g = fresh(); g.mainCount = 36; g.mainY = 195; g.lane = 1; arrow(g, 0, 405); arrow(g, 1, 405); g.update(.001f); g.update(.025f);
        check(g.arrowHits == 1 && g.mainCount == 27, "space between lane centres cannot evade two adjacent arrow cells or count twice");
        g = fresh(); g.mainCount = 0; g.partyCount = 5; g.partyActive = g.partyPickedUp = true;
        arrow(g, 2, 405); g.update(.025f);
        check(!g.over && g.partyCount == 5 && g.arrowHits == 0, "surviving party is safe until its fixed return");
        g = fresh(); g.mainCount = 1;
        for (int i = 0; i < 45 && !g.over; i++) { arrow(g, 2, 405); g.update(.025f); }
        check(g.over, "percentage rounding gives no permanent one-soldier immunity");
    }
    static TroopGame pursuit() {
        TroopGame g = fresh(); g.mainCount = 45; g.elapsed = 90; g.escaped = true; g.breakoutCount = 45; return g;
    }
    static void milestones() {
        TroopGame g = fresh(); g.mainCount = 30; g.elapsed = 89.99f; g.update(.025f);
        check(g.escaped && !g.over && g.breakoutCount == 30 && g.bannerUntil > g.elapsed, "90 seconds is a nonblocking, one-time milestone");
        int milestone = g.score(); g.mainCount = 10; g.update(.025f);
        check(g.score() == milestone && g.breakoutCount == 30, "breakout bonus locks actual milestone troop count and never falls with later losses");
        g.confirm(); check(g.breakoutCount == 30, "confirm in pursuit cannot restart or duplicate milestone bonus");
        g.mainCount = 0; g.update(.025f);
        check(g.over && g.escaped && g.elapsed > 90 && g.score() >= milestone, "pursuit ends on full defeat and keeps earned score");
        g.confirm(); check(!g.escaped && g.breakoutCount == 0 && g.arrowHits == 0 && g.elapsed == 0, "retry resets pursuit and arrow counters");
        for (float time : new float[]{89.9f, 90f, 149.99f, 150f, 209.99f, 210f, 300f, 3600f}) {
            g = fresh(); g.elapsed = time;
            int expected = time < 90 ? 0 : time < 150 ? 1 : time < 210 ? 2 : 3;
            check(g.pursuitLevel() == expected && g.spawnSpeed() <= 340 && g.waveInterval() >= 3.6f, "phase thresholds and capped speed/density");
        }
        g = pursuit(); g.elapsed = 149.99f; TroopGame.Arrow a = arrow(g, 0, 800); a.speed = 300;
        g.update(.025f);
        check(a.speed == 300 && Math.abs(a.x - 792.5f) < .001f && g.pursuitLevel() == 2,
                "phase changes never accelerate an already visible obstacle");
    }
    // Read only currently visible threats. Four distinct key presses take >= .72 s;
    // react when the closest row is <= 1.4 s away, and use actual smooth movement.
    static void steer(TroopGame g) {
        float nearest = Float.MAX_VALUE;
        for (TroopGame.Enemy e : g.enemies) if (e.alive && !e.resolved && e.x >= 350)
            nearest = Math.min(nearest, Math.max(0, (e.x - 420) / e.speed));
        for (TroopGame.Arrow a : g.arrows) if (a.alive && !a.resolved && a.x >= 400)
            nearest = Math.min(nearest, g.arrowEta(a));
        if (nearest > 1.4f) return;
        boolean[] blocked = new boolean[5];
        for (TroopGame.Enemy e : g.enemies) if (e.alive && !e.resolved && e.x >= 350
                && Math.max(0, (e.x - 420) / e.speed) <= nearest + .4f) blocked[e.lane] = true;
        for (TroopGame.Arrow a : g.arrows) if (a.alive && !a.resolved && a.x >= 400 && g.arrowEta(a) <= nearest + .4f) blocked[a.lane] = true;
        int desired = -1;
        for (int lane = 0; lane < 5; lane++) if (!blocked[lane] && (desired < 0 || Math.abs(g.lane - lane) < Math.abs(g.lane - desired))) desired = lane;
        if (desired >= 0 && desired != g.lane) g.shift(desired > g.lane ? 1 : -1);
    }
    static void playability() throws Exception {
        for (int startLane = 0; startLane < 5; startLane++) {
            TroopGame g = pursuit(); g.lane = startLane; g.mainY = GameConfig.LANE_Y[startLane];
            g.mainCount = g.breakoutCount = 1;
            int wave = 0, rows = 0, breaks = 0; boolean[] safeSeen = new boolean[5]; float lastSpawn = -100;
            float nextInput = 90;
            while (g.elapsed < 900 && !g.over) {
                if (g.elapsed >= nextInput) { steer(g); nextInput = g.elapsed + .18f; }
                // A one-soldier run without pickups fails on ANY collision. This
                // isolates route fairness from healing or the combat reward curve.
                for (TroopGame.Rescue r : g.rescues) r.alive = false;
                g.update(.025f); integrity(g);
                int spawned = field(g, "chaseWave");
                if (spawned != wave) {
                    boolean[] blocked = new boolean[5]; int danger = 0, arrows = 0;
                    for (TroopGame.Enemy e : g.enemies) if (e.alive && e.x > 1300) {
                        blocked[e.lane] = true; danger++;
                        check(e.count > 45 && e.count <= 90, "late enemies threaten even a full consolidated army");
                    }
                    for (TroopGame.Arrow a : g.arrows) if (a.alive && a.x > 1300) { blocked[a.lane] = true; danger++; arrows++; }
                    int free = 0; for (int lane = 0; lane < 5; lane++) if (!blocked[lane]) { free++; safeSeen[lane] = true; }
                    check(free >= 1 && danger <= 4 && arrows <= 2, "every authored row has a visible empty lane and bounded clutter");
                    check(g.elapsed - lastSpawn >= 3.59f, "consecutive waves retain time to reposition");
                    check((1340 - 430) / g.spawnSpeed() > 4 * .18f + 440 / 850f + .3f, "warning exceeds four key presses plus full-road travel and margin");
                    if (danger == 0) breaks++;
                    rows++; wave = spawned; lastSpawn = g.elapsed;
                }
            }
            check(!g.over && g.elapsed >= 900 && g.mainCount == 1 && g.arrowHits == 0, "visible-route policy with discrete inputs avoids every hit without healing from every initial lane");
            check(rows > 180 && breaks > 25, "sustained pursuit keeps generating threats and breathing rows");
            for (boolean seen : safeSeen) check(seen, "safe route rotates across the entire road");
            System.out.println("VISIBLE_ROUTE lane=" + startLane + " time=" + TroopGame.clock(g.elapsed) + " troops=" + g.total() + " rows=" + rows);
        }
        for (int lane = 0; lane < 5; lane++) for (boolean dispatch : new boolean[]{false, true}) {
            TroopGame g = pursuit(); g.lane = lane; g.mainY = GameConfig.LANE_Y[lane];
            while (!g.over && g.elapsed < 600) {
                if (dispatch && g.dispatchTarget() != null) g.dispatch();
                g.update(.025f);
            }
            check(g.over, "standing still cannot survive forever, including automatic dispatch at every opportunity");
            System.out.println("IDLE lane=" + lane + " dispatch=" + dispatch + " ends=" + TroopGame.clock(g.elapsed));
        }
    }
    static void savesAndPause() throws Exception {
        TroopGame g = pursuit(), copy = TroopGame.restore(g.snapshot(), 0);
        float nextInput = 90;
        for (int frame = 0; frame < 11000; frame++) {
            if (g.elapsed >= nextInput) { steer(g); steer(copy); nextInput = g.elapsed + .18f; }
            if (frame % 35 == 0 && g.dispatchTarget() != null) { g.dispatch(); copy.dispatch(); }
            g.update(.025f); copy.update(.025f);
            check(!g.over && g.snapshot().equals(copy.snapshot()) && g.score() == copy.score(), "mid-arrow, mission and wave saves resume deterministically across every level");
            if (frame % 43 == 0) { copy = TroopGame.restore(g.snapshot(), 0); check(copy != null, "live pursuit snapshots restore beyond 90 seconds"); }
        }
        Context ctx = new Context(); DianBingApp app = new DianBingApp(ctx); app.start(1000); app.game = g;
        arrow(g, g.lane, 700); app.pause(1025); String saved = g.snapshot();
        for (int i = 0; i < 10; i++) app.draw(new Canvas(), 3000 + i * 1000);
        check(saved.equals(app.game.snapshot()), "pause freezes arrow travel, mission and pursuit progression");
        app.stop(); app = new DianBingApp(ctx); app.start(100000); app.pause(100010); ctx.menu.onResult("restore", null);
        check(saved.equals(app.game.snapshot()), "host save restores the complete late-game world");
        app.resume(200000); app.draw(new Canvas(), 200025);
        check(app.game.elapsed < g.elapsed + .03f, "long time in hall does not advance pursuit or arrow countdowns"); app.stop();
        g = pursuit(); g.elapsed = Float.NaN;
        check(TroopGame.restore(g.snapshot(), 0) == null, "nonfinite pursuit time is rejected");
        g = pursuit(); arrow(g, 2, 500).speed = 1;
        check(TroopGame.restore(g.snapshot(), 0) == null, "invalid arrow speed is rejected");
        g = pursuit(); g.breakoutCount = 0;
        check(TroopGame.restore(g.snapshot(), 0) == null, "missing earned checkpoint state is rejected");
        Path fixtures = Path.of(System.getProperty("legacy.fixtures")); int migrated = 0;
        for (String line : Files.readAllLines(fixtures)) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] parts = line.split("\t"); g = TroopGame.restore(parts[1], 9999);
            check(g != null && g.elapsed < 90 && !g.escaped && g.best == 9999, "actual 0.1.4 snapshot migrates: " + parts[0]);
            check(g.snapshot().startsWith("44423135"), "migration rewrites current schema on next save");
            int arrows = field(g, "arrowStep");
            for (int i = 0; i < arrows; i++) check(GameConfig.ARROW_TIMES[i] <= g.elapsed, "migration skips past teaching arrows");
            tick(g, .025f); check(TroopGame.restore(g.snapshot(), 9999) != null, "migrated save remains playable and saveable"); migrated++;
        }
        check(migrated >= 4, "migration includes ready-to-play, outward party, picked-up party and later world");
    }
    static void previews() throws Exception {
        TroopGame g = fresh(); g.mainCount = 36; rescue(g, 1, 6, 1070); arrow(g, 2, 880);
        g.update(.001f);
        shot(g, "点兵三国-箭雨预计损失9人-v0.1.5"); g.dispatch();
        shot(g, "点兵三国-分兵后预计损失6人-v0.1.5");
        g = pursuit(); tick(g, 1.5f); shot(g, "点兵三国-追击第一阶-v0.1.5");
        g = pursuit(); g.elapsed = 210; tick(g, 1.4f); shot(g, "点兵三国-追击第三阶-v0.1.5");
        g.mainCount = 0; g.partyCount = 0; g.partyActive = false; g.update(.025f); shot(g, "点兵三国-追击结算-v0.1.5");
        check(Canvas.overflows == 0, "arrow previews and all pursuit states fit the design viewport");
    }
    public static void main(String[] args) throws Exception {
        int before = checks;
        arrowRules(); milestones(); playability(); savesAndPause(); previews();
        System.out.println("PASS " + (checks - before) + " pursuit checks; percentage damage, visible-route inputs, idle defeat, pause, save and 0.1.4 migration");
    }
}
