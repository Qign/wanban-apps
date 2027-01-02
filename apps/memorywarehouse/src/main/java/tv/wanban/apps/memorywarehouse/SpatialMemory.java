package tv.wanban.apps.memorywarehouse;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Random;

/** Bounded, deterministic shelf and route rounds. No Android dependencies. */
final class SpatialMemory {
    static final String[] DIRECTIONS = {"上", "右", "下", "左"};
    static final String[] ACTIONS = {"move.up", "move.right", "move.down", "move.left"};
    int cols, rows;
    int[] items = new int[0], homes = new int[0], placed = new int[0];
    int item, lastCell;
    int[] route = new int[0], walked = new int[0];
    int steps, turns, shown, used;
    boolean controls;
    private long revealAt = -1;
    private int searchBudget;

    static SpatialMemory shelf(int difficulty, Random rng) {
        SpatialMemory s = new SpatialMemory();
        s.cols = difficulty == 2 ? 4 : 3; s.rows = difficulty == 2 ? 3 : 2;
        int count = difficulty == 0 ? 2 + rng.nextInt(2) : difficulty == 1 ? 4 + rng.nextInt(2) : 6 + rng.nextInt(3);
        int[] icons = new int[MemoryGame.ICON_NAMES.length], cells = new int[s.cells()];
        for (int i = 0; i < icons.length; i++) icons[i] = i;
        for (int i = 0; i < cells.length; i++) cells[i] = i;
        shuffle(icons, rng); shuffle(cells, rng);
        s.items = Arrays.copyOf(icons, count); s.homes = Arrays.copyOf(cells, count);
        s.placed = new int[count]; Arrays.fill(s.placed, -1); return s;
    }
    static SpatialMemory route(int difficulty, Random rng) {
        SpatialMemory s = new SpatialMemory();
        s.cols = difficulty == 0 ? 4 : difficulty == 1 ? 5 : 6; s.rows = difficulty == 0 ? 4 : 5;
        s.steps = difficulty == 0 ? 3 + rng.nextInt(3) : difficulty == 1 ? 6 + rng.nextInt(5) : 11 + rng.nextInt(5);
        s.turns = difficulty == 0 ? 1 : difficulty == 1 ? 2 + (s.steps - 6) / 2 : 5 + (s.steps - 11) / 2;
        s.route = new int[s.steps + 1]; s.walked = new int[s.steps + 1]; Arrays.fill(s.walked, -1);
        boolean found = false;
        for (int trial = 0; trial < 64 && !found; trial++) {
            s.route[0] = rng.nextInt(s.cells()); s.searchBudget = 12000;
            found = s.extend(rng, 0, -1, 0, 1L << s.route[0]);
        }
        if (!found) throw new IllegalStateException("route generation exhausted");
        s.walked[0] = s.route[0]; return s;
    }
    private boolean extend(Random rng, int depth, int previous, int bends, long visited) {
        if (--searchBudget < 0 || bends > turns || bends + steps - depth < turns) return false;
        if (depth == steps) return bends == turns;
        int[] order = {0, 1, 2, 3}; shuffle(order, rng);
        for (int direction : order) {
            int next = neighbor(route[depth], direction);
            if (next < 0 || (visited & (1L << next)) != 0) continue;
            route[depth + 1] = next;
            if (extend(rng, depth + 1, direction, bends + (previous < 0 || previous == direction ? 0 : 1), visited | (1L << next))) return true;
        }
        return false;
    }
    private static void shuffle(int[] values, Random rng) {
        for (int i = values.length - 1; i > 0; i--) { int j = rng.nextInt(i + 1), v = values[i]; values[i] = values[j]; values[j] = v; }
    }
    int cells() { return cols * rows; }
    int neighbor(int cell, int dir) {
        if (dir == 0) return cell >= cols ? cell - cols : -1;
        if (dir == 1) return cell % cols < cols - 1 ? cell + 1 : -1;
        if (dir == 2) return cell < cells() - cols ? cell + cols : -1;
        return cell % cols > 0 ? cell - 1 : -1;
    }
    int direction(int from, int to) {
        for (int d = 0; d < 4; d++) if (neighbor(from, d) == to) return d;
        return -1;
    }
    int occupant(int cell, boolean original) {
        int[] locations = original ? homes : placed;
        for (int i = 0; i < locations.length; i++) if (locations[i] == cell) return i;
        return -1;
    }
    int placedCount() { int n = 0; for (int cell : placed) if (cell >= 0) n++; return n; }
    int correctShelf() { int n = 0; for (int i = 0; i < homes.length; i++) if (homes[i] == placed[i]) n++; return n; }
    int correctRoute() {
        int n = 0;
        for (int i = 1; i <= used; i++) if (direction(route[i - 1], route[i]) == direction(walked[i - 1], walked[i])) n++;
        return n;
    }
    int firstDifference() {
        for (int i = 1; i <= used; i++) if (direction(route[i - 1], route[i]) != direction(walked[i - 1], walked[i])) return i;
        return 0;
    }
    void resetClock() { revealAt = -1; }
    boolean advance(long now) {
        if (shown >= steps) return false;
        if (revealAt < 0 || now < revealAt) { revealAt = now; return false; }
        if (now - revealAt < 650) return false;
        shown++; revealAt = now; return true;
    }
    void key(MemoryGame g, String key) {
        boolean ok = "confirm".equals(key);
        int dir = -1; for (int d = 0; d < 4; d++) if (ACTIONS[d].equals(key)) dir = d;
        if (g.screen == MemoryGame.SHELF_STUDY) {
            if (ok) { g.screen = MemoryGame.SHELF_PLACE; g.focus = 0; }
        } else if (g.screen == MemoryGame.SHELF_PLACE) {
            if (dir >= 0) {
                if (g.focus < cells()) {
                    int next = neighbor(g.focus, dir);
                    if (next >= 0) g.focus = lastCell = next;
                    else if (dir == 2) { lastCell = g.focus; g.focus = cells(); }
                } else if (dir == 0) g.focus = lastCell;
                else if (dir == 1) g.focus = Math.min(cells() + 2, g.focus + 1);
                else if (dir == 3) g.focus = Math.max(cells(), g.focus - 1);
            }
            if (!ok) return;
            if (g.focus == cells()) item = (item + items.length - 1) % items.length;
            else if (g.focus == cells() + 1) item = (item + 1) % items.length;
            else if (g.focus == cells() + 2) {
                if (placedCount() == items.length) g.screen = MemoryGame.RESULT;
                else g.notice = "还有物品没放好，放齐后再完成";
            } else {
                int other = occupant(g.focus, false);
                if (other >= 0 && other != item) { g.notice = "此格已有物品，请选空格或先调整那件物品"; return; }
                placed[item] = g.focus; lastCell = g.focus;
                for (int i = 1; i <= items.length; i++) {
                    int next = (item + i) % items.length;
                    if (placed[next] < 0) { item = next; return; }
                }
                g.focus = cells() + 2;
            }
        } else if (g.screen == MemoryGame.ROUTE_WATCH) {
            if (dir >= 0) g.focus = dir == 1 || dir == 2 ? 1 : 0;
            if (!ok) return;
            if (g.focus == 1) { shown = 0; resetClock(); }
            else if (shown == steps) { g.screen = MemoryGame.ROUTE_WALK; g.focus = 0; resetClock(); }
            else g.notice = "先看小猫走完路线，可以反复观察和重播";
        } else if (g.screen == MemoryGame.ROUTE_WALK) {
            if (controls) {
                if (dir >= 0) g.focus = Math.max(0, Math.min(2, g.focus + (dir == 0 || dir == 3 ? -1 : 1)));
                if (!ok) return;
                if (g.focus == 0) {
                    if (used > 0) { walked[used--] = -1; controls = false; g.focus = 0; }
                    else g.notice = "已经在起点了";
                } else if (g.focus == 1) {
                    if (used == steps) { controls = false; g.focus = 0; g.screen = MemoryGame.RESULT; }
                    else g.notice = "还没走满本轮步数，可以继续走或撤回";
                } else { controls = false; g.focus = 0; }
            } else if (ok) { controls = true; g.focus = used == steps ? 1 : 0; }
            else if (dir >= 0 && used < steps) {
                int next = neighbor(walked[used], dir);
                if (next < 0) { g.notice = "到场地边缘了，这次按键不计步"; return; }
                walked[++used] = next;
                if (used == steps) { controls = true; g.focus = 1; }
            }
        }
    }
    void write(DataOutputStream out) throws IOException {
        for (int v : new int[]{item, lastCell, shown, used}) out.writeInt(v);
        out.writeBoolean(controls);
        for (int v : placed) out.writeInt(v);
        for (int v : walked) out.writeInt(v);
    }
    void read(DataInputStream in) throws IOException {
        item = in.readInt(); lastCell = in.readInt(); shown = in.readInt(); used = in.readInt(); controls = in.readBoolean();
        for (int i = 0; i < placed.length; i++) placed[i] = in.readInt();
        for (int i = 0; i < walked.length; i++) walked[i] = in.readInt();
    }
    boolean valid(MemoryGame g) {
        boolean done = g.complete();
        if (g.questionIndex != 0 || g.reported && !done || g.reviewIndex < 0 || g.reviewIndex >= g.totalCount()) return false;
        if (g.mode == MemoryGame.SHELF) {
            if (g.screen != MemoryGame.SHELF_STUDY && g.screen != MemoryGame.SHELF_PLACE && !done) return false;
            if (g.focus < 0 || g.focus > (done ? 3 : g.screen == MemoryGame.SHELF_STUDY ? 0 : cells() + 2)) return false;
            if (item < 0 || item >= items.length || lastCell < 0 || lastCell >= cells() || shown != 0 || used != 0 || controls) return false;
            long mask = 0;
            for (int cell : placed) {
                if (cell < -1 || cell >= cells() || cell >= 0 && (mask & 1L << cell) != 0) return false;
                if (cell >= 0) mask |= 1L << cell;
            }
            return done ? placedCount() == items.length : g.screen != MemoryGame.SHELF_STUDY || placedCount() == 0;
        }
        if (g.screen != MemoryGame.ROUTE_WATCH && g.screen != MemoryGame.ROUTE_WALK && !done) return false;
        if (g.focus < 0 || g.focus > (done ? 3 : g.screen == MemoryGame.ROUTE_WATCH ? 1 : controls ? 2 : 0)) return false;
        if (item != 0 || lastCell != 0 || shown < 0 || shown > steps || used < 0 || used > steps || walked[0] != route[0]) return false;
        if (g.screen == MemoryGame.ROUTE_WATCH && (used != 0 || controls)) return false;
        if (g.screen != MemoryGame.ROUTE_WATCH && shown != steps || done && (used != steps || controls)) return false;
        for (int i = 1; i <= steps; i++) {
            if (i > used ? walked[i] != -1 : walked[i] < 0 || walked[i] >= cells() || direction(walked[i - 1], walked[i]) < 0) return false;
        }
        return true;
    }
}
