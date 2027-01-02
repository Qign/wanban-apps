package tv.wanban.apps.hexwar;

import java.util.Arrays;

/** Deterministic rules. No Android dependency, random turns, or rendering state. */
final class HexWarEngine {
    static final int COLS = 12, ROWS = 6, CELLS = COLS * ROWS, MAX_UNITS = 10;
    static final int PLAYER = 0, ENEMY = 1, WIN = 2, LOSE = 3;
    static final int PLAIN = 0, FOREST = 1, ROCK = 2, ROAD = 3;
    static final int SWORD = 0, ARCHER = 1, MAGE = 2;
    static final int WIPE = 0, DEFEND = 1, CAPTURE = 2;
    static final int EV_NONE = 0, EV_MOVE = 1, EV_HIT = 2, EV_TURN = 3, EV_END = 4;
    static final int INF = 10000;
    static final String[] NAMES = {"剑士", "弓手", "法师"};
    static final String[] TRAITS = {"重甲前锋 · 攻击后结束行动", "三格远射 · 保持安全距离", "法术破甲 · 无视护甲，树林仍有掩护"};
    static final String[] TITLES = {"河谷初阵", "石门隘口", "长弓交锋", "林间守望", "抢占烽台", "古堡决战"};
    static final String[] GOALS = {"消灭两名敌人，熟悉移动与攻击", "穿越石门，消灭守军", "利用弓手射程，消灭敌军", "守住烽台五回合，或消灭敌军", "第七回合结束前，占领金色烽台", "消灭四名守军，结束边境战役"};
    static final String[] TIPS = {"选中队员，再选亮色格移动。红色目标可直接攻击。", "山石无法通行；从中路接敌，也可利用两侧林地。", "弓手射程三格。先看敌人威胁，再决定落点。", "敌军踏上烽台即失败。剑士守前线，远程留后方。", "派一名队员踏上烽台即可获胜，避免只顾追击。", "剑士掩护、弓手远射、法师破甲，集中火力逐个击破。"};
    private static final String[][] MAPS = {
        {"..ff....ff..", "...f........", ".....r......", "rrrrrrrrrrrr", "...f..r..f..", "..ff....ff.."},
        {"..ff.#..ff..", ".....#......", ".....r......", "rrrrrrrrrrrr", ".....#..f...", "..ff.#..ff.."},
        {"..f.....ff..", "....rrr.....", "...rr.rr....", "rrrr...rrrrr", "...ff...f...", "..ff....ff.."},
        {"..fff...ff..", "...f....f...", "..fr...rr...", "rrrrrrrrrrrr", "...ff....f..", "..fff...ff.."},
        {"..ff.#..ff..", ".....#......", "...rrrrrr...", "rrrrr#rrrrrr", "...rrrrrr...", "..ff.#..ff.."},
        {"..ff..#..f..", "......#.....", "...rrrrrr...", "rrrrrrrrrrrr", "...f..#.....", "..ff..#..f.."}
    };
    private static final int[] DQ = {1, 1, 0, -1, -1, 0};
    private static final int[] DR = {0, -1, -1, 0, 1, 1};

    static final class Unit {
        int team, type, cell, hp, maxHp, atk, def, mov, range, origin;
        boolean alive, moved, acted;
        final int[] path = new int[CELLS];
        int pathLength;
        String hpText = "", stats = "";
        void updateText() {
            hpText = hp + "/" + maxHp;
            stats = "生命 " + hpText + "   攻 " + atk + "   甲 " + def + "   移 " + mov + "   射程 " + range;
        }
    }

    final byte[] terrain = new byte[CELLS];
    final Unit[] units = new Unit[MAX_UNITS];
    final int[] costs = new int[CELLS], previous = new int[CELLS];
    private final boolean[] visited = new boolean[CELLS];
    private final int[] aiCosts = new int[CELLS], aiPrevious = new int[CELLS];
    private final int[] goalCosts = new int[CELLS], scratch = new int[CELLS], scratchPrevious = new int[CELLS];
    int count, phase, level, turn, objective, goalCell, limit, kills, score;
    int enemyIndex, pendingEnemy = -1;
    int eventSerial, eventType, eventUnit = -1, eventTarget = -1, eventFrom = -1, eventTo = -1, eventDamage;
    String eventLine = "";

    HexWarEngine() { for (int i = 0; i < MAX_UNITS; i++) units[i] = new Unit(); }

    void reset(int stage) {
        level = Math.max(0, Math.min(5, stage));
        phase = PLAYER; turn = 1; count = 0; kills = score = 0;
        enemyIndex = 0; pendingEnemy = -1;
        objective = level == 3 ? DEFEND : level == 4 ? CAPTURE : WIPE;
        goalCell = objective == DEFEND ? cell(3, 3) : objective == CAPTURE ? cell(8, 2) : -1;
        limit = objective == DEFEND ? 5 : objective == CAPTURE ? 7 : 0;
        for (int i = 0; i < CELLS; i++) {
            char c = MAPS[level][i / COLS].charAt(i % COLS);
            terrain[i] = c == 'f' ? (byte) FOREST : c == '#' ? (byte) ROCK : c == 'r' ? (byte) ROAD : (byte) PLAIN;
        }
        for (Unit u : units) { u.alive = false; u.moved = u.acted = false; u.origin = -1; }
        spawn(PLAYER, SWORD, 3, 3);
        spawn(PLAYER, ARCHER, 2, 2);
        spawn(PLAYER, MAGE, 2, 4);
        if (level == 0) {
            spawn(ENEMY, SWORD, 6, 3); spawn(ENEMY, ARCHER, 7, 2);
        } else if (level == 3) {
            spawn(ENEMY, SWORD, 7, 3); spawn(ENEMY, ARCHER, 8, 1); spawn(ENEMY, MAGE, 8, 4);
        } else {
            spawn(ENEMY, SWORD, 7, 3); spawn(ENEMY, ARCHER, 8, 2); spawn(ENEMY, MAGE, 8, 4);
            if (level == 5) spawn(ENEMY, SWORD, 9, 3);
        }
        Arrays.fill(costs, INF); Arrays.fill(previous, -1);
        emit(EV_NONE, -1, -1, -1, -1, 0, GOALS[level]);
    }

    private void spawn(int team, int type, int col, int row) {
        Unit u = units[count++];
        u.team = team; u.type = type; u.cell = cell(col, row); u.alive = true;
        u.maxHp = type == SWORD ? 36 : type == ARCHER ? 24 : 22;
        u.atk = type == SWORD ? 13 : type == ARCHER ? 11 : 12;
        u.def = type == SWORD ? 5 : type == ARCHER ? 2 : 1;
        u.mov = 3; u.range = type == SWORD ? 1 : type == ARCHER ? 3 : 2;
        if (team == ENEMY) {
            // Four defenders in the finale trade individual strength for their extra action.
            u.maxHp -= level == 5 ? 10 : level < 2 ? 8 : 4;
            u.atk -= level < 2 || level == 5 ? 3 : 1;
        }
        u.hp = u.maxHp; u.pathLength = 1; u.path[0] = u.cell; u.updateText();
    }

    static int cell(int c, int r) { return c < 0 || c >= COLS || r < 0 || r >= ROWS ? -1 : r * COLS + c; }
    static int neighbor(int index, int direction) {
        if (index < 0 || index >= CELLS || direction < 0 || direction >= 6) return -1;
        int r = index / COLS, q = index % COLS - (r - (r & 1)) / 2;
        int nr = r + DR[direction], nq = q + DQ[direction];
        return cell(nq + (nr - (nr & 1)) / 2, nr);
    }
    static int distance(int a, int b) {
        if (a < 0 || a >= CELLS || b < 0 || b >= CELLS) return INF;
        int ar = a / COLS, br = b / COLS;
        int dq = a % COLS - (ar - (ar & 1)) / 2 - b % COLS + (br - (br & 1)) / 2;
        int dr = ar - br;
        return (Math.abs(dq) + Math.abs(dr) + Math.abs(dq + dr)) / 2;
    }
    int at(int index) {
        if (index < 0 || index >= CELLS) return -1;
        for (int i = 0; i < count; i++) if (units[i].alive && units[i].cell == index) return i;
        return -1;
    }
    int alive(int team) { int n = 0; for (int i = 0; i < count; i++) if (units[i].alive && units[i].team == team) n++; return n; }
    boolean valid(int id) { return id >= 0 && id < count && units[id].alive; }
    boolean canAct(int id) { return valid(id) && phase < WIN && units[id].team == phase && !units[id].acted; }
    int cover(int index) { return index >= 0 && index < CELLS && terrain[index] == FOREST ? 2 : 0; }

    /** Weighted Dijkstra; settle the least cost cell rather than first discovery. */
    void paths(int start, int moving, int[] out, int[] prev) {
        Arrays.fill(out, INF); Arrays.fill(prev, -1); Arrays.fill(visited, false);
        if (start < 0 || start >= CELLS) return;
        out[start] = 0;
        for (int scan = 0; scan < CELLS; scan++) {
            int current = -1, best = INF;
            for (int i = 0; i < CELLS; i++) if (!visited[i] && out[i] < best) { best = out[i]; current = i; }
            if (current < 0) break;
            visited[current] = true;
            for (int d = 0; d < 6; d++) {
                int next = neighbor(current, d);
                if (next < 0 || terrain[next] == ROCK) continue;
                int occupant = at(next);
                if (occupant >= 0 && occupant != moving && next != start) continue;
                int cost = best + (terrain[next] == FOREST ? 2 : 1);
                if (cost < out[next]) { out[next] = cost; prev[next] = current; }
            }
        }
    }
    void movement(int id) {
        Arrays.fill(costs, INF); Arrays.fill(previous, -1);
        if (valid(id)) paths(units[id].cell, id, costs, previous);
    }
    boolean canMove(int id, int dest) {
        if (!canAct(id) || units[id].moved || dest < 0 || dest >= CELLS || at(dest) >= 0 || terrain[dest] == ROCK) return false;
        movement(id);
        return costs[dest] <= units[id].mov;
    }
    boolean move(int id, int dest) {
        if (!canMove(id, dest)) return false;
        Unit u = units[id]; int from = u.cell;
        u.pathLength = 0;
        for (int step = dest; step >= 0 && u.pathLength < CELLS; step = previous[step]) {
            u.path[u.pathLength++] = step;
            if (step == from) break;
        }
        reverse(u.path, u.pathLength);
        u.origin = from; u.cell = dest; u.moved = true;
        emit(EV_MOVE, id, -1, from, dest, 0, NAMES[u.type] + "移动完成");
        checkObjective();
        return true;
    }
    boolean undo(int id) {
        if (phase != PLAYER || !canAct(id) || !units[id].moved || at(units[id].origin) >= 0) return false;
        Unit u = units[id]; int from = u.cell;
        reverse(u.path, u.pathLength);
        u.cell = u.origin; u.origin = -1; u.moved = false;
        emit(EV_MOVE, id, -1, from, u.cell, 0, "已撤回移动，重新选择落点");
        return true;
    }
    boolean canAttackFrom(int id, int target, int from) {
        return valid(id) && valid(target) && units[id].team != units[target].team && distance(from, units[target].cell) <= units[id].range;
    }
    boolean canAttack(int id, int target) { return canAct(id) && canAttackFrom(id, target, units[id].cell); }
    int damage(int id, int target) {
        if (!valid(id) || !valid(target)) return 0;
        Unit a = units[id], b = units[target];
        return Math.max(1, a.atk - (a.type == MAGE ? 0 : b.def) - cover(b.cell));
    }
    boolean attack(int id, int target) {
        if (!canAttack(id, target)) return false;
        Unit a = units[id], b = units[target]; int amount = damage(id, target);
        b.hp = Math.max(0, b.hp - amount); b.alive = b.hp > 0; b.updateText();
        a.acted = true;
        if (!b.alive && b.team == ENEMY) { kills++; score += 100; }
        emit(EV_HIT, id, target, a.cell, b.cell, amount, (a.team == PLAYER ? "我方" : "敌方") + NAMES[a.type] + "造成 " + amount + " 点伤害" + (b.alive ? "" : "，目标倒下"));
        checkObjective();
        if (phase == PLAYER && remaining() == 0) beginEnemy();
        return true;
    }
    boolean waitUnit(int id) {
        if (!canAct(id)) return false;
        units[id].acted = true;
        eventLine = NAMES[units[id].type] + "已待机";
        eventSerial++; eventType = EV_NONE;
        if (phase == PLAYER && remaining() == 0) beginEnemy();
        return true;
    }
    int remaining() {
        int n = 0; for (int i = 0; i < count; i++) if (units[i].alive && units[i].team == PLAYER && !units[i].acted) n++;
        return n;
    }
    int nextPlayer(int after) {
        for (int n = 1; n <= count; n++) { int i = (after + n + count) % count; if (units[i].alive && units[i].team == PLAYER && !units[i].acted) return i; }
        return -1;
    }
    void endTurn() {
        if (phase != PLAYER) return;
        for (int i = 0; i < count; i++) if (units[i].team == PLAYER) units[i].acted = true;
        beginEnemy();
    }
    private void beginEnemy() {
        if (phase >= WIN) return;
        phase = ENEMY; enemyIndex = 0; pendingEnemy = -1;
        // Preserve the last attack event so rendering can show the killing blow.
        eventLine = "敌方回合 · 观察移动与攻击";
    }

    /** One visible move or attack per call; the controller schedules the interval. */
    void stepEnemy() {
        if (phase != ENEMY) return;
        if (pendingEnemy >= 0) {
            int id = pendingEnemy; pendingEnemy = -1;
            int target = bestTarget(id, units[id].cell);
            if (target >= 0) attack(id, target); else waitUnit(id);
            return;
        }
        while (enemyIndex < count && (!units[enemyIndex].alive || units[enemyIndex].team != ENEMY || units[enemyIndex].acted)) enemyIndex++;
        if (enemyIndex >= count) { finishEnemy(); return; }
        int id = enemyIndex++;
        Unit u = units[id];
        paths(u.cell, id, aiCosts, aiPrevious);
        Arrays.fill(goalCosts, INF);
        if (objective == DEFEND) {
            paths(goalCell, id, goalCosts, scratchPrevious);
        } else {
            for (int i = 0; i < count; i++) if (units[i].alive && units[i].team == PLAYER) {
                paths(units[i].cell, id, scratch, scratchPrevious);
                for (int c = 0; c < CELLS; c++) goalCosts[c] = Math.min(goalCosts[c], scratch[c]);
            }
        }
        int bestCell = u.cell, bestValue = Integer.MIN_VALUE;
        for (int c = 0; c < CELLS; c++) {
            if (aiCosts[c] > u.mov || (c != u.cell && at(c) >= 0)) continue;
            int target = bestTarget(id, c);
            int value = -Math.min(999, goalCosts[c]) * 12 + cover(c) * 2 - aiCosts[c];
            if (target >= 0) value = 1000 + damage(id, target) * 10 + (damage(id, target) >= units[target].hp ? 300 : 0)
                    + distance(c, units[target].cell) * (u.type == SWORD ? 0 : 5) + cover(c) * 3 - aiCosts[c];
            if (objective == DEFEND && c == goalCell) value = 100000;
            if (value > bestValue) { bestValue = value; bestCell = c; }
        }
        if (bestCell != u.cell && move(id, bestCell)) { if (phase == ENEMY) pendingEnemy = id; return; }
        int target = bestTarget(id, u.cell);
        if (target >= 0) attack(id, target); else waitUnit(id);
    }
    private int bestTarget(int id, int from) {
        int best = -1, value = Integer.MIN_VALUE;
        for (int i = 0; i < count; i++) if (canAttackFrom(id, i, from)) {
            int damage = damage(id, i), score = Math.min(damage, units[i].hp) * 10 + (damage >= units[i].hp ? 200 : 0) - units[i].hp;
            if (score > value) { value = score; best = i; }
        }
        return best;
    }
    private void finishEnemy() {
        checkObjective();
        if (phase != ENEMY) return;
        if (objective == DEFEND && turn >= limit) { finish(true, "烽台守住了"); return; }
        if (objective == CAPTURE && turn >= limit) { finish(false, "未能及时占领烽台"); return; }
        turn++; phase = PLAYER;
        for (int i = 0; i < count; i++) { units[i].acted = units[i].moved = false; units[i].origin = -1; }
        emit(EV_TURN, -1, -1, -1, -1, 0, "我方回合 · 队员行动已恢复");
    }
    private void checkObjective() {
        if (phase >= WIN) return;
        if (alive(PLAYER) == 0) { finish(false, "小队全员失去战斗力"); return; }
        int onGoal = at(goalCell);
        if (objective == CAPTURE && onGoal >= 0 && units[onGoal].team == PLAYER) { finish(true, "成功占领烽台"); return; }
        if (objective == DEFEND && onGoal >= 0 && units[onGoal].team == ENEMY) { finish(false, "烽台被敌军占领"); return; }
        if (objective != CAPTURE && alive(ENEMY) == 0) finish(true, "敌军已被全部击退");
    }
    private void finish(boolean won, String reason) {
        if (phase >= WIN) return;
        phase = won ? WIN : LOSE; pendingEnemy = -1;
        if (won) score += 500 + alive(PLAYER) * 100 + Math.max(0, 16 - turn) * 15;
        eventLine = reason;
        // Keep the final movement/hit available to the animator; phase is terminal immediately.
        eventSerial++;
    }
    private void emit(int type, int id, int target, int from, int to, int damage, String line) {
        eventType = type; eventUnit = id; eventTarget = target;
        eventFrom = from; eventTo = to; eventDamage = damage; eventLine = line; eventSerial++;
    }
    private static void reverse(int[] values, int length) {
        for (int i = 0; i < length / 2; i++) { int v = values[i]; values[i] = values[length - 1 - i]; values[length - 1 - i] = v; }
    }
}
