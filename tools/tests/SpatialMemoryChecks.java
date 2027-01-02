package tv.wanban.apps.memorywarehouse;

import java.util.*;
import static tv.wanban.apps.memorywarehouse.MemoryWarehouseChecks.*;

/** Generated content, real remote actions, save validation and TV-size layout checks. */
public final class SpatialMemoryChecks {
    static void walk(MemoryGame g, int cell) {
        int direction = g.spatial.direction(g.spatial.walked[g.spatial.used], cell);
        require(direction >= 0, "walk target adjacent"); g.key(SpatialMemory.ACTIONS[direction]);
    }
    static void playback(MemoryGame g) {
        g.spatial.advance(0);
        for (int i = 1; i <= g.spatial.steps; i++) {
            require(g.spatial.advance(i * 650L), "playback reveals one step at a time"); restoreCheck(g);
        }
        g.focus = 0; g.key("confirm"); require(g.screen == MemoryGame.ROUTE_WALK, "start after watching");
    }
    static void place(MemoryGame g, int item, int target) {
        SpatialMemory s = g.spatial;
        g.focus = s.cells() + 1;
        while (s.item != item) g.key("confirm");
        g.key("move.up");
        while (g.focus / s.cols > target / s.cols) g.key("move.up");
        while (g.focus / s.cols < target / s.cols) g.key("move.down");
        while (g.focus % s.cols > target % s.cols) g.key("move.left");
        while (g.focus % s.cols < target % s.cols) g.key("move.right");
        g.key("confirm"); restoreCheck(g);
    }
    static void finishShelf(MemoryGame g) {
        g.focus = g.spatial.cells() + 2; g.key("confirm"); require(g.screen == MemoryGame.RESULT, "explicit shelf submit"); restoreCheck(g);
    }
    static void finishRoute(MemoryGame g) {
        require(g.spatial.controls && g.focus == 1, "full walk opens submit panel");
        g.key("confirm"); require(g.screen == MemoryGame.RESULT, "explicit route submit"); restoreCheck(g);
    }
    static void run() throws Exception {
        for (int d = 0; d < 3; d++) {
            Set<Integer> lengths = new HashSet<>(), counts = new HashSet<>(); Set<String> shelves = new HashSet<>(), routes = new HashSet<>();
            for (int seed = 0; seed < 240; seed++) {
                MemoryGame g = new MemoryGame(seed); g.begin(MemoryGame.SHELF, d, 0, seed * 7919L, false);
                SpatialMemory s = g.spatial;
                int low = d == 0 ? 2 : d == 1 ? 4 : 6, high = d == 0 ? 3 : d == 1 ? 5 : 8;
                require(s.items.length >= low && s.items.length <= high, "shelf difficulty count"); counts.add(s.items.length);
                Set<Integer> icons = new HashSet<>(), cells = new HashSet<>();
                for (int i = 0; i < s.items.length; i++) { require(icons.add(s.items[i]), "unique shelf objects"); require(cells.add(s.homes[i]), "unique shelf homes"); }
                shelves.add(Arrays.toString(s.items) + Arrays.toString(s.homes)); restoreCheck(g);
                g.key("confirm"); restoreCheck(g);
                g.focus = s.cells() + 2; g.key("confirm"); require(g.screen == MemoryGame.SHELF_PLACE, "cannot submit unfinished shelf");
                for (int i = 0; i < s.items.length; i++) place(g, i, s.homes[i]);
                require(g.screen == MemoryGame.SHELF_PLACE && s.placedCount() == s.items.length, "wait for final review before submitting");
                int empty = 0; while (s.occupant(empty, false) >= 0) empty++;
                place(g, 0, empty); require(s.placedCount() == s.items.length && s.placed[0] == empty, "move previously placed object");
                place(g, 0, s.homes[1]); require(s.placed[0] == empty && s.placed[1] == s.homes[1], "occupied cell never overwrites");
                if (seed % 2 == 0) place(g, 0, s.homes[0]);
                finishShelf(g);
                require(g.correctCount() == s.items.length - seed % 2, "partial shelf credit");
                require(g.score() == g.correctCount() * 1000 / s.items.length, "shelf accuracy score");
                String content = Arrays.toString(s.homes) + Arrays.toString(s.items);
                g.replay(); require(g.practice && content.equals(Arrays.toString(g.spatial.homes) + Arrays.toString(g.spatial.items)), "practice identical shelf");
                require(g.spatial.placedCount() == 0, "practice clears placements");

                g.begin(MemoryGame.ROUTE, d, 0, seed * 7919L, false); s = g.spatial;
                low = d == 0 ? 3 : d == 1 ? 6 : 11; high = d == 0 ? 5 : d == 1 ? 10 : 15;
                require(s.steps >= low && s.steps <= high, "route length per difficulty"); lengths.add(s.steps); routes.add(Arrays.toString(s.route));
                Set<Integer> visited = new HashSet<>(); int bends = 0, prev = -1;
                for (int i = 0; i <= s.steps; i++) {
                    require(s.route[i] >= 0 && s.route[i] < s.cells() && visited.add(s.route[i]), "valid self avoiding original path");
                    if (i > 0) { int dir = s.direction(s.route[i - 1], s.route[i]); require(dir >= 0, "no teleports or row wrapping"); if (prev >= 0 && prev != dir) bends++; prev = dir; }
                }
                require(bends == s.turns && (d != 0 || bends == 1), "controlled turn difficulty"); restoreCheck(g);
                g.key("confirm"); require(g.screen == MemoryGame.ROUTE_WATCH, "cannot skip demonstration");
                s.advance(0); s.advance(650); int shown = s.shown;
                s.resetClock(); s.advance(99999999); require(s.shown == shown, "pause clock reset avoids catchup");
                g.focus = 1; g.key("confirm"); require(s.shown == 0, "replay starts at origin"); playback(g); restoreCheck(g);
                for (int i = 1; i <= s.steps; i++) {
                    walk(g, s.route[i]); require(g.screen == MemoryGame.ROUTE_WALK, "no early correctness feedback"); restoreCheck(g);
                    if (i == 1) {
                        g.key("confirm"); restoreCheck(g); g.key("confirm");
                        require(s.used == 0 && !s.controls && s.walked[1] == -1, "OK panel undo removes last step"); restoreCheck(g);
                        walk(g, s.route[i]);
                    }
                }
                // Full route can still be corrected before submission.
                g.key("move.left"); g.key("confirm"); require(s.used == s.steps - 1 && !s.controls, "undo at full length");
                walk(g, s.route[s.steps]); finishRoute(g);
                require(g.score() == 1000 && g.stars() == 3 && s.firstDifference() == 0, "exact route gives full score");
                g.key("confirm"); require(g.screen == MemoryGame.REVIEW, "route comparison reachable");
                for (int i = 0; i < s.steps - 1; i++) g.key("move.right"); require(g.reviewIndex == s.steps - 1, "review each step"); restoreCheck(g);
                content = Arrays.toString(s.route); g.replay(); require(g.practice && content.equals(Arrays.toString(g.spatial.route)) && g.spatial.used == 0 && g.spatial.shown == 0, "practice same route from demonstration");
            }
            require(counts.size() == (d == 2 ? 3 : 2) && lengths.size() == (d == 0 ? 3 : 5), "all count and length variants generated");
            // Easy has only 208 legal 3-5 step, one-turn paths on a 4x4 board.
            // A sample of 240 rounds should cover half that space; longer modes have many more paths.
            require(shelves.size() > 200 && routes.size() >= (d == 0 ? 104 : 151), "varied reproducible content difficulty=" + d + " shelves=" + shelves.size() + " routes=" + routes.size());
        }
        edgeCases(); appFlows(); renderSpatial();
    }
    static void edgeCases() {
        for (int mode = MemoryGame.SHELF; mode <= MemoryGame.ROUTE; mode++) {
            MemoryGame g = new MemoryGame(2); g.begin(mode, 1, 0, 2, false);
            String snap = g.snapshot();
            for (int i = 0; i < snap.length(); i += 2) require(MemoryGame.restore(snap.substring(0, i), 1) == null, "truncated spatial save rejected");
            require(MemoryGame.restore(snap + "00", 1) == null, "trailing spatial bytes rejected");
            require(MemoryGame.restore("4d573230" + snap.substring(8), 1) == null, "new mode cannot use legacy format");
            g.spatial.used = 99; require(MemoryGame.restore(g.snapshot(), 1) == null, "invalid progress safely rejected");
            Set<String> keys = new HashSet<>(); for (int d = 0; d < 3; d++) { g.begin(mode, d, 0, 2, false); keys.add(g.bestKey()); }
            require(keys.size() == 3, "new records separated by difficulty");
        }
        MemoryGame g = new MemoryGame(31); g.begin(MemoryGame.ROUTE, 1, 0, 31, false); playback(g);
        SpatialMemory s = g.spatial;
        g.key("confirm"); g.key("move.right"); g.key("confirm"); require(g.screen == MemoryGame.ROUTE_WALK && s.used == 0, "partial route cannot be submitted");
        g.key("move.right"); g.key("confirm");
        int direction = -1; for (int d = 0; d < 4; d++) if (s.neighbor(s.walked[0], d) >= 0 && d != s.direction(s.route[0], s.route[1])) { direction = d; break; }
        require(direction >= 0, "alternative legal first step"); g.key(SpatialMemory.ACTIONS[direction]);
        while (s.used < s.steps) {
            int next = -1; for (int d = 0; d < 4; d++) { next = s.neighbor(s.walked[s.used], d); if (next >= 0) break; }
            walk(g, next);
        }
        int expected = 0; for (int i = 1; i <= s.steps; i++) if (s.direction(s.walked[i - 1], s.walked[i]) == s.direction(s.route[i - 1], s.route[i])) expected++;
        finishRoute(g); require(g.correctCount() == expected && s.firstDifference() == 1 && g.score() < 1000, "wrong routes get actual per direction partial credit");
        g.begin(MemoryGame.ROUTE, 0, 0, 17, false); playback(g); s = g.spatial;
        while (s.walked[s.used] % s.cols > 0 && s.used < s.steps - 1) g.key("move.left");
        if (!s.controls && s.walked[s.used] % s.cols == 0) { int before = s.used; g.key("move.left"); require(s.used == before, "boundary attempts do not count"); }
        g.begin(MemoryGame.SHELF, 0, 0, 17, false); g.key("confirm"); s = g.spatial;
        s.placed[0] = 0; s.placed[1] = 0; require(MemoryGame.restore(g.snapshot(), 1) == null, "duplicate placement saves rejected");
    }
    static void appFlows() {
        Host host = new Host(); MemoryWarehouseApp app = new MemoryWarehouseApp(host); app.start(++now);
        tap(app, "move.down"); require(app.game.mode == MemoryGame.SHELF, "shelf reachable from home");
        tap(app, "confirm"); tap(app, "confirm"); require(app.game.screen == MemoryGame.SHELF_PLACE, "shelf observation to placement");
        MemoryGame g = app.game; for (int i = 0; i < g.spatial.items.length; i++) place(g, i, g.spatial.homes[i]);
        g.focus = g.spatial.cells() + 2; tap(app, "confirm");
        require(host.submissions == 1 && "1000".equals(host.saves.get(g.bestKey())), "new mode records exactly once");
        g.focus = 1; tap(app, "confirm"); tap(app, "confirm");
        for (int i = 0; i < g.spatial.items.length; i++) place(g, i, g.spatial.homes[i]);
        g.focus = g.spatial.cells() + 2; tap(app, "confirm"); require(host.submissions == 1, "new mode practice does not score");
        g.home(); tap(app, "move.right"); require(g.mode == MemoryGame.ROUTE, "route home entry"); tap(app, "confirm");
        app.draw(canvas, ++now); int shown = g.spatial.shown;
        app.pause(++now); app.draw(canvas, now + 50000); require(g.spatial.shown == shown, "paused route does not advance");
        app.resume(now + 50001); app.draw(canvas, now + 100000); require(g.spatial.shown == shown, "resume starts fresh playback interval");
        tap(app, "menu"); app.draw(canvas, now + 200000); require(g.spatial.shown == shown, "help freezes playback"); tap(app, "confirm");
        for (int i = 0; i <= g.spatial.steps; i++) app.draw(canvas, (now += 650));
        tap(app, "confirm"); require(g.screen == MemoryGame.ROUTE_WALK, "real app route starts after playback");
        String action = SpatialMemory.ACTIONS[g.spatial.direction(g.spatial.route[0], g.spatial.route[1])];
        app.onKeyDown(action, ++now); app.onKeyDown(action, ++now); require(g.spatial.used == 1, "held direction only moves one cell"); app.onKeyUp(action, ++now);
        String saved = host.saves.get(MemoryWarehouseApp.SAVE_KEY); app.stop(); app.start(++now);
        require(app.game.hasSaved, "spatial continuation available after process recreation"); app.game.focus = 6; tap(app, "confirm");
        require(app.game.snapshot().equals(saved), "restore exact walked route and mode");
        g = app.game; for (int i = 2; i <= g.spatial.steps; i++) tap(app, SpatialMemory.ACTIONS[g.spatial.direction(g.spatial.route[i - 1], g.spatial.route[i])]);
        tap(app, "confirm"); require(host.submissions == 2 && !host.saves.containsKey(MemoryWarehouseApp.SAVE_KEY), "route completion clears save and scores once"); app.stop();
    }
    static void renderSpatial() throws Exception {
        MemoryRenderer renderer = new MemoryRenderer(); MemoryGame g = new MemoryGame(44);
        for (int d = 0; d < 3; d++) {
            g.mode = g.focus = MemoryGame.SHELF; g.screen = MemoryGame.HOME; g.difficulty = d; shot(g, renderer, "15-新玩法首页-" + d);
            g.begin(MemoryGame.SHELF, d, 0, 44, false); shot(g, renderer, "16-物品观察-" + d);
            g.key("confirm"); shot(g, renderer, "17-逐件归位-" + d);
            for (int i = 0; i < g.spatial.items.length; i++) place(g, i, g.spatial.homes[i]);
            shot(g, renderer, "18-归位待提交-" + d); finishShelf(g); shot(g, renderer, "19-归位结算-" + d);
            g.key("confirm"); for (int i = 0; i < g.totalCount(); i++) { g.reviewIndex = i; frame(g, renderer); }
            shot(g, renderer, "20-归位回顾-" + d);
            g.begin(MemoryGame.ROUTE, d, 0, 104, false); shot(g, renderer, "21-路线演示-" + d);
            g.spatial.shown = g.spatial.steps; shot(g, renderer, "22-完整路线观察-" + d);
            g.key("confirm"); shot(g, renderer, "23-自己重走-" + d);
            for (int i = 1; i <= g.spatial.steps; i++) { walk(g, g.spatial.route[i]); frame(g, renderer); }
            shot(g, renderer, "24-路线操作与提交-" + d); finishRoute(g); shot(g, renderer, "25-路线结算-" + d);
            g.key("confirm"); for (int i = 0; i < g.totalCount(); i++) { g.reviewIndex = i; frame(g, renderer); }
            shot(g, renderer, "26-路线对照回顾-" + d);
        }
        require(android.graphics.Canvas.overflows == 0, "spatial UI fits 1280x720");
    }
}
