package tv.wanban.apps.dianbing;

import android.graphics.Canvas;
import java.util.Random;

/** Production rules and host contract regression; graphics adapter is test-only. */
public final class DianBingChecks {
    static int checks;
    static void check(boolean yes, String reason) { checks++; if (!yes) throw new AssertionError(reason); }
    static TroopGame live() { TroopGame g = new TroopGame(); g.reset(0); g.confirm(); return g; }
    static TroopGame fresh() {
        TroopGame g = live();
        // Keep handcrafted collision/dispatch fixtures independent of scheduled pickups.
        try {
            for (String name : new String[]{"openingStep", "nextGroup"}) {
                java.lang.reflect.Field field = TroopGame.class.getDeclaredField(name); field.setAccessible(true);
                field.setInt(g, name.equals("openingStep") ? 5 : 8);
            }
            java.lang.reflect.Field gate = TroopGame.class.getDeclaredField("gateSpawned");
            gate.setAccessible(true); gate.setBoolean(g, true);
            java.lang.reflect.Field arrowStep = TroopGame.class.getDeclaredField("arrowStep");
            arrowStep.setAccessible(true); arrowStep.setInt(g, 4);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        return g;
    }
    static void tick(TroopGame g, float seconds) { for (int i = 0; i < Math.round(seconds / .025f); i++) g.update(.025f); }
    static void clean(TroopGame g) {
        for (TroopGame.Enemy e : g.enemies) e.alive = false;
        for (TroopGame.Rescue r : g.rescues) if (!r.reserved) r.alive = false;
        for (TroopGame.Arrow a : g.arrows) a.alive = false;
    }
    static TroopGame.Rescue rescue(TroopGame g, int lane, int count, float x) {
        for (TroopGame.Rescue r : g.rescues) if (!r.alive && !r.reserved) {
            r.alive = true; r.reserved = false; r.lane = lane; r.count = count; r.x = x; return r;
        }
        throw new AssertionError("rescue slot");
    }
    static TroopGame.Enemy enemy(TroopGame g, int lane, int count, float x) {
        for (TroopGame.Enemy e : g.enemies) if (!e.alive) {
            e.alive = true; e.resolved = false; e.gate = false; e.lane = lane; e.count = count; e.x = x; return e;
        }
        throw new AssertionError("enemy slot");
    }
    static void integrity(TroopGame g) {
        check(g.mainCount >= 0 && g.partyCount >= 0 && g.total() <= GameConfig.TOTAL_CAP, "troops bounded");
        check(g.lane >= 0 && g.lane < 5 && g.mainY >= 140 && g.mainY <= 580, "lane bounds");
        check(g.partyActive == (g.partyCount > 0), "one temporary party");
        check(!g.over || g.total() == 0, "only full army loss ends the run");
        int reserved = 0; for (TroopGame.Rescue r : g.rescues) if (r.reserved) reserved++;
        check(reserved <= 1 && (g.partyActive || reserved == 0), "reservations bounded and released");
    }
    static void rules() {
        TroopGame g = new TroopGame(); g.reset(19); tick(g, 3);
        check(g.elapsed == 0 && g.mainCount == 1 && g.best == 19, "ready waits for deliberate start");
        g.confirm(); tick(g, 7);
        check(g.mainCount == 9 && g.rescued == 8, "opening teaches visible direct recruitment");
        check(!g.partyActive, "recruitment never automatically splits troops");
        g = fresh(); g.mainCount = 18; TroopGame.Rescue r = rescue(g, 0, 7, 1000);
        check(g.dispatchTarget() == r && g.dispatchCost() == 6, "target and one-third preview");
        check(g.dispatch() && g.mainCount == 12 && g.partyCount == 6 && g.total() == 18, "dispatch conserves troops");
        check(!g.dispatch() && g.total() == 18 && g.sorties == 1, "only one party may be sent");
        g.shift(1); tick(g, 1.5f);
        check(g.partyPickedUp && g.rescued == 7 && g.total() == 25, "autonomous rescue adds actual troops once");
        tick(g, 2.6f);
        check(!g.partyActive && g.mainCount == 25 && g.lane == 3, "return follows main army after its lane changes");
        TroopGame held = fresh(); held.mainCount = 18;
        enemy(held, 2, 14, 420); held.update(.025f);
        g = fresh(); g.mainCount = 18; rescue(g, 0, 7, 1000); g.dispatch();
        enemy(g, 2, 14, 420); g.update(.025f);
        check(g.mainCount < held.mainCount && g.mainCount == 9, "dispatch exposes a real main-army combat cost");
        tick(g, 4.1f); check(g.rescued == 7 && g.mainCount == 22, "risky dispatch can still earn a later reward");
        g = fresh(); g.mainCount = 43; rescue(g, 4, 9, 1180); g.dispatch(); tick(g, 4.1f);
        check(g.mainCount == 45 && g.rescued == 9, "troop cap preserves army; excess rescued soldiers are escorted out and scored");
        for (int from = 0; from < 5; from++) for (int to = 0; to < 5; to++) if (from != to) {
            g = fresh(); g.mainCount = 15; g.lane = from; g.mainY = GameConfig.LANE_Y[from];
            rescue(g, to, 6, 650); check(g.dispatch(), "dispatch at latest permitted range"); tick(g, 4.1f);
            check(!g.partyActive && g.mainCount == 21 && g.rescued == 6, "all lane spans return with full reward");
        }
        g = fresh(); g.mainCount = 9; rescue(g, 0, 7, 1000); g.dispatch(); g.mainCount = 0;
        tick(g, 1); check(!g.over, "party remains a surviving army"); tick(g, 3.1f);
        check(g.mainCount == 10 && !g.partyActive && !g.over, "surviving party restores main army");
        g = fresh(); g.mainCount = 5; TroopGame.Enemy e = enemy(g, 2, 9, 420);
        int expected = g.collisionAfter(5, 9); g.update(.025f);
        check(g.mainCount == expected && e.resolved, "battle matches preview");
        e.x = 420; g.update(.025f); check(g.mainCount == expected, "same enemy cannot settle twice");
        g = fresh(); g.mainCount = 10; r = rescue(g, 2, 7, 420); g.update(.025f);
        check(g.mainCount == 17 && !r.alive && g.rescued == 7, "direct rescue exactly once");
        g.update(.025f); check(g.mainCount == 17, "no repeat pickup");
        for (int own = 1; own <= 45; own++) for (int their = 1; their <= 45; their++) {
            g = fresh(); g.mainCount = own; expected = g.collisionAfter(own, their);
            enemy(g, 2, their, 420); g.update(.025f);
            check(g.mainCount == expected, "exhaustive preview equals settlement"); integrity(g);
        }
        g = fresh(); g.elapsed = 89.99f; g.mainCount = 0; g.update(.025f);
        check(g.over && !g.escaped, "defeat wins priority over deadline success");
        g = fresh(); g.mainCount = 18; rescue(g, 0, 7, 1000); g.dispatch(); g.elapsed = 89.99f; g.update(.025f);
        check(!g.over && g.escaped && g.mainCount == 12 && g.partyActive && g.breakoutCount == 18,
                "90 seconds records milestone and preserves active rescue rather than ending or returning it");
        g.mainCount = g.partyCount = 0; g.partyActive = false; g.update(.025f);
        int saved = g.best; g.confirm();
        check(g.started && !g.over && g.mainCount == 1 && g.rescued == 0 && g.sorties == 0 && g.best == saved,
                "retry resets all round state and preserves record");
        g = fresh(); float y = g.mainY; g.shift(-1); check(g.mainY == y, "input does not teleport main army");
        g.update(.025f); check(g.mainY < y && g.mainY > GameConfig.LANE_Y[1], "movement has actual visible travel time");
    }
    static class Context implements tv.wanban.sdk.AppContext {
        int saved;
        java.util.Map<String, String> data = new java.util.HashMap<>();
        tv.wanban.sdk.PauseAction[] actions;
        tv.wanban.sdk.AppCallback<String> menu;
        tv.wanban.sdk.AppCallback<Integer> choice;
        String message;
        boolean capabilities = true;
        public boolean canIUse(String capability) { return capabilities; }
        public void setPauseActions(tv.wanban.sdk.PauseAction[] actions, int columns, tv.wanban.sdk.AppCallback<String> callback) {
            this.actions = actions; menu = callback;
        }
        public void showMessage(String title, String text) { message = title + text; }
        public void showChoice(String title, String[] options, int selected, tv.wanban.sdk.AppCallback<Integer> callback) { choice = callback; }
        boolean enabled(String id) { for (tv.wanban.sdk.PauseAction a : actions) if (id.equals(a.id)) return a.enabled; return false; }
        public int designWidth() { return 1280; } public int designHeight() { return 720; }
        public java.io.InputStream openAsset(String p) { return null; }
        public String saveGet(String k) { return data.get(k); } public void savePut(String k, String v) { data.put(k, v); }
        public void saveRemove(String k) { data.remove(k); } public int bestScore() { return saved; }
        public void submitScore(int s) { saved = Math.max(saved, s); } public void playAudio(String n) { }
    }
    static void lifecycle() {
        Context ctx = new Context(); DianBingApp app = new DianBingApp(ctx); Canvas canvas = new Canvas();
        app.start(1000); app.onKeyDown("confirm", 1000); app.game.mainCount = 18;
        rescue(app.game, 0, 7, 1000); app.onKeyDown("confirm", 1001);
        check(!app.game.partyActive, "held start OK cannot immediately dispatch");
        app.onKeyUp("confirm", 1002); app.onKeyDown("confirm", 1003);
        check(app.game.partyActive, "next distinct OK dispatches");
        app.pause(1010); float elapsed = app.game.elapsed, age = app.game.missionAge;
        for (int i = 0; i < 50; i++) app.draw(canvas, 1010 + i * 50);
        check(app.game.elapsed == elapsed && app.game.missionAge == age, "pause freezes mission and world even if draw is called");
        app.resume(100000); app.draw(canvas, 100025);
        check(app.game.elapsed < .03 && app.game.missionAge < .03, "resume never fast-forwards mission");
        app.stop(); check(ctx.saved >= 0, "best score API remains supported");
    }
    static tv.wanban.sdk.InputEvent key(int phase, String source, int device, int repeat) {
        return new tv.wanban.sdk.InputEvent("confirm", phase, source, 0, 0, repeat, 1000, device, 1);
    }
    static void hostContract() throws Exception {
        check(DianBingApp.class.getDeclaredMethod("onInput", tv.wanban.sdk.InputEvent.class) != null, "explicit latest input entry");
        check(DianBingApp.class.getDeclaredMethod("releaseInputs") != null, "explicit host clear-input entry");
        Context ctx = new Context(); DianBingApp a = new DianBingApp(ctx); Canvas c = new Canvas(); a.start(1000);
        check(!ctx.enabled("restore") && !ctx.enabled("restart"), "host owns restart; restore disabled without save");
        a.onInput(key(0, "remote", 7, 1)); check(!a.game.started, "repeat cannot start a round");
        a.onInput(key(0, "remote", 7, 0)); a.game.mainCount = 18; rescue(a.game, 0, 7, 1000);
        a.onInput(key(1, "remote", 8, 0)); a.onInput(key(0, "remote", 7, 0));
        check(!a.game.partyActive, "another device cannot release held confirm");
        a.onInput(key(1, "phone-pad", 7, 0)); a.onInput(key(0, "remote", 7, 0));
        check(!a.game.partyActive, "another source cannot release held confirm");
        a.releaseInputs(); a.onInput(key(0, "remote", 7, 2)); check(!a.game.partyActive, "repeat after clear does not dispatch");
        a.onInput(key(0, "gamepad", 9, 0)); check(a.game.partyActive, "device change plus clear permits a fresh press");
        a.draw(c, 1025); a.pause(1030); String snapshot = a.game.snapshot();
        ctx.menu.onResult("help", null); check(ctx.message.contains("4 秒"), "rules use host message UI");
        ctx.menu.onResult("stats", null); check(ctx.message.contains("外派 6 人"), "statistics use actual party state");
        ctx.menu.onResult("display", null); ctx.choice.onResult(1, null);
        check("off".equals(ctx.data.get(DianBingApp.PREVIEW)), "host choice persists display preference");
        tv.wanban.sdk.AppCallback<Integer> oldChoice = ctx.choice;
        tv.wanban.sdk.AppCallback<String> oldMenu = ctx.menu;
        a.stop(); oldChoice.onResult(0, null); oldMenu.onResult("restore", null);
        check("off".equals(ctx.data.get(DianBingApp.PREVIEW)), "stopped callbacks are discarded");
        check(ctx.actions.length == 0 && ctx.menu == null, "stop unregisters pause menu");
        DianBingApp b = new DianBingApp(ctx); b.start(50000);
        check(!b.game.started && ctx.enabled("restore"), "host restart/new instance waits on ready instead of auto-loading");
        b.draw(c, 50025); b.pause(50030); ctx.menu.onResult("restore", null);
        check(snapshot.equals(b.game.snapshot()) && !ctx.enabled("restore"), "explicit resume restores exact party/world snapshot");
        b.draw(c, 90000); check(snapshot.equals(b.game.snapshot()), "menu restore never unpauses the world");
        b.resume(100000); b.draw(c, 100025); check(b.game.elapsed < .06f, "restored round ignores time spent outside game");
        b.stop(); b.start(200000); oldChoice.onResult(0, null);
        check("off".equals(ctx.data.get(DianBingApp.PREVIEW)), "previous session callbacks cannot affect new session");
        b.onInput(key(0, "remote", 7, 0));
        check(b.game.started && b.game.mainCount == 1 && b.game.elapsed == 0, "OK on ready starts a genuinely new round");
        check(TroopGame.restore(ctx.data.get(DianBingApp.ROUND), 0).mainCount == 1, "new round replaces old progress immediately");
        b.game.mainCount = 20; b.game.elapsed = 89.99f; b.draw(c, 200025);
        check(!b.game.over && b.game.escaped && ctx.data.containsKey(DianBingApp.ROUND), "90-second checkpoint saves pursuit instead of finishing");
        check(ctx.saved == b.game.best, "checkpoint submits host best immediately");
        b.game.mainCount = 0; b.draw(c, 200050);
        check(b.game.over && !ctx.data.containsKey(DianBingApp.ROUND), "pursuit defeat removes resumable progress");
        check(ctx.data.get(DianBingApp.REPORT).contains("追击战结束") && ctx.saved == b.game.best, "pursuit ending records battle report and best");
        b.stop(); b.start(300000); b.onKeyDown("confirm", 300000); b.game.mainCount = 0; b.draw(c, 300025);
        check(b.game.over && !ctx.data.containsKey(DianBingApp.ROUND) && ctx.data.get(DianBingApp.REPORT).contains("全军失散"), "defeat also clears progress and stores report");
        b.stop(); ctx.data.put(DianBingApp.ROUND, "corrupt"); b.start(400000);
        check(!ctx.data.containsKey(DianBingApp.ROUND) && !ctx.enabled("restore"), "corrupt save recovers to ready");
        b.stop(); Context limited = new Context(); limited.capabilities = false;
        b = new DianBingApp(limited); b.start(0); b.onKeyDown("confirm", 0); b.draw(c, 25); b.pause(30); b.resume(1000); b.stop();
        check(limited.data.isEmpty(), "missing optional capabilities still permits basic play");
        TroopGame preview = TroopGame.restore(snapshot, 0);
        GameRenderer renderer = new GameRenderer(); renderer.hasSavedRound = true;
        TroopGame ready = new TroopGame(); ready.reset(0); renderer.render(c, ready); c.save("点兵三国-宿主续局入口-v0.1.5");
        renderer.showPreview = false; renderer.render(c, preview); c.save("点兵三国-关闭预判-v0.1.5");
    }
    static void saves() {
        check(new TroopGame().snapshot() == null, "ready is not an active save");
        for (String bad : new String[]{"", "0", "not-hex", "00000000", "44423134", "f".repeat(16002)})
            check(TroopGame.restore(bad, 0) == null, "malformed saves rejected");
        TroopGame g = fresh(); g.mainCount = 18; rescue(g, 0, 7, 1000); g.dispatch();
        for (int i = 0; i < 170; i++) {
            String s = g.snapshot(); TroopGame copy = TroopGame.restore(s, 9876);
            check(copy != null && s.equals(copy.snapshot()) && copy.best == 9876, "party departure, pickup and return save exactly");
            g.update(.025f); copy.update(.025f);
            check(g.snapshot().equals(copy.snapshot()), "restored mission continues identically");
        }
        String s = g.snapshot();
        check(TroopGame.restore(s + "00", 0) == null && TroopGame.restore(s.substring(0, s.length()-2), 0) == null, "trailing and truncated snapshots rejected");
        check(TroopGame.restore(s.substring(0, 8) + "7fffffff" + s.substring(16), 0) == null, "invalid soldier counts rejected");
        Random random = new Random(14014);
        for (int run = 0; run < 30; run++) {
            g = live(); TroopGame copy = TroopGame.restore(g.snapshot(), 0);
            for (int frame = 0; frame < 3700 && !g.over; frame++) {
                if (frame % 11 == 0) { int action = random.nextInt(3);
                    if (action == 2) { g.dispatch(); copy.dispatch(); }
                    else { g.shift(action == 0 ? -1 : 1); copy.shift(action == 0 ? -1 : 1); }
                }
                g.update(.025f); copy.update(.025f);
                check(java.util.Objects.equals(g.snapshot(), copy.snapshot()), "random save continuation is deterministic");
                check(g.over == copy.over && g.score() == copy.score() && g.total() == copy.total(), "restored ending matches original");
                if (!g.over && frame % 37 == 0) { copy = TroopGame.restore(g.snapshot(), 0); check(copy != null, "all random live states restorable"); }
            }
            check(g.over ? g.snapshot() == null && copy.over : copy.snapshot() != null, "ended rounds clear progress; live pursuit remains resumable");
        }
    }
    static int[] runPolicy(boolean useParty) {
        TroopGame g = live();
        while (!g.over && !g.escaped) {
            if (g.elapsed < 7) { while (g.lane < 2) g.shift(1); while (g.lane > 2) g.shift(-1); }
            else {
                if (useParty && g.dispatchTarget() != null) g.dispatch();
                int desired = g.lane; float nearest = Float.MAX_VALUE;
                for (TroopGame.Rescue r : g.rescues) if (r.alive && !r.reserved && r.x > 440 && r.x < nearest) {
                    nearest = r.x; desired = r.lane;
                }
                for (TroopGame.Enemy e : g.enemies) if (e.alive && !e.resolved && e.x > 435 && e.x < 700 && e.lane == desired
                        && g.collisionAfter(g.mainCount, e.count) < Math.max(1, g.mainCount - 3)) {
                    int safest = -1, best = -999;
                    for (int candidate = 0; candidate < 5; candidate++) {
                        int value = 100 - Math.abs(candidate - g.lane);
                        for (TroopGame.Enemy other : g.enemies) if (other.alive && !other.resolved && other.lane == candidate
                                && other.x > 350 && other.x < 730) value -= Math.max(0, g.mainCount - g.collisionAfter(g.mainCount, other.count)) * 20;
                        if (value > best) { best = value; safest = candidate; }
                    }
                    desired = safest;
                }
                for (TroopGame.Arrow a : g.arrows) if (a.alive && !a.resolved && a.lane == desired && a.x > 400 && a.x < 800) {
                    int safest = -1, best = -999;
                    for (int candidate = 0; candidate < 5; candidate++) {
                        int value = 100 - Math.abs(candidate - g.lane);
                        for (TroopGame.Arrow other : g.arrows) if (other.alive && !other.resolved && other.lane == candidate && other.x > 400 && other.x < 850) value -= 200;
                        for (TroopGame.Enemy e : g.enemies) if (e.alive && !e.resolved && e.lane == candidate && e.x > 400 && e.x < 850)
                            value -= Math.max(0, g.mainCount - g.collisionAfter(g.mainCount, e.count)) * 20;
                        if (value > best) { best = value; safest = candidate; }
                    }
                    desired = safest;
                }
                if (desired != g.lane) g.shift(desired > g.lane ? 1 : -1);
            }
            g.update(.025f); integrity(g);
        }
        return new int[]{g.escaped ? 1 : 0, g.rescued, g.total(), g.score(), g.sorties};
    }
    static void simulation() {
        int[] held = runPolicy(false), sent = runPolicy(true);
        System.out.println("POLICIES consolidated=" + java.util.Arrays.toString(held) + " dispatch=" + java.util.Arrays.toString(sent));
        check(held[0] == 1 && sent[0] == 1, "both consolidated and dispatch play reach first breakout");
        check(sent[1] > held[1] && sent[3] > held[3] && sent[4] > 0, "dispatch has observable rescue and score benefit");
        Random random = new Random(1337);
        for (int run = 0; run < 100; run++) {
            TroopGame g = live();
            for (int frame = 0; frame < 3700 && !g.over; frame++) {
                if (frame % 7 == 0) { int key = random.nextInt(4); if (key < 2) g.shift(key == 0 ? -1 : 1); else if (key == 2) g.dispatch(); }
                g.update(.025f); integrity(g);
            }
            check(g.over || g.escaped, "random run either loses or enters pursuit after 90 seconds");
        }
    }
    static void shot(TroopGame g, String name) throws Exception {
        Canvas c = new Canvas(); new GameRenderer().render(c, g); c.save(name);
    }
    static void previews() throws Exception {
        TroopGame g = new TroopGame(); g.reset(0); shot(g, "点兵三国-玩法说明-v0.1.5");
        g.confirm(); tick(g, 7.8f); shot(g, "点兵三国-派遣目标-v0.1.5");
        check(g.dispatch(), "opening permits dispatch preview"); tick(g, .5f); shot(g, "点兵三国-援队出发-v0.1.5");
        tick(g, 1.1f); shot(g, "点兵三国-侧路收兵-v0.1.5");
        tick(g, 2.5f); shot(g, "点兵三国-援队归来-v0.1.5");
        clean(g); g.mainCount = 30; g.elapsed = 89.99f; g.update(.025f); shot(g, "点兵三国-进入追击-v0.1.5");
        check(Canvas.overflows == 0, "all rendered labels stay within 1280x720");
    }
    public static void main(String[] args) throws Exception {
        rules(); lifecycle(); hostContract(); saves(); simulation(); previews();
        System.out.println("PASS " + checks + " checks; production rules, lifecycle, policies, random runs and previews");
    }
}
