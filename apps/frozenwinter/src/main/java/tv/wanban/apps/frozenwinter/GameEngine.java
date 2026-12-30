package tv.wanban.apps.frozenwinter;

/** 纯逻辑：Simple 忠实版 + 手动行军 + 废料/燃料。不依赖 Canvas / AppContext。 */
public final class GameEngine {
    public static final int TOWN_COUNT = 12;
    public static final int COLS = 4;
    public static final int ROWS = 3;
    public static final int MAX_TURNS = 6;
    public static final int WIN_TOWNS = 8;
    public static final int INIT_TROOPS = 3;
    public static final int MAX_TROOPS = 12;
    public static final int COALITION_TOWNS = 6;

    public static final int INIT_SCRAP = 6;
    public static final int INIT_FUEL = 4;
    public static final int BUILD_COST = 3;
    public static final int BUILD_MAX_PER_TURN = 2;
    public static final int ATTACK_FUEL_BASE = 1;

    public static final int OWNER_PLAYER = 0;
    public static final int OWNER_AI1 = 1;
    public static final int OWNER_AI2 = 2;
    public static final int OWNER_COUNT = 3;

    public static final int[] TOWN_X = new int[TOWN_COUNT];
    public static final int[] TOWN_Y = new int[TOWN_COUNT];

    static {
        int[] xs = {200, 480, 760, 1040};
        int[] ys = {180, 360, 540};
        for (int i = 0; i < TOWN_COUNT; i++) {
            TOWN_X[i] = xs[i % COLS];
            TOWN_Y[i] = ys[i / COLS];
        }
    }

    private static final int[] INIT_OWNER = {0, 0, 1, 1, 0, 0, 1, 1, 2, 2, 2, 2};

    public final int[] owner = new int[TOWN_COUNT];
    public final int[] troops = new int[TOWN_COUNT];
    public final int[] scrap = new int[OWNER_COUNT];
    public final int[] fuel = new int[OWNER_COUNT];
    public final boolean[] builtAt = new boolean[TOWN_COUNT];

    public int turn;
    public int attacksLeft;
    public int attacksUsed;
    public int marchLeft;
    public int buildLeft;

    public int cursor;
    public int selected;
    public int marchFrom;
    public int phase;            // 0 玩家回合，1 AI 回合，2 游戏结束，3 行军模式
    public int winner;
    public boolean winter;
    public boolean coalition;

    public int aiIndex;

    public int logCount;
    public final int[] logFrom = new int[16];
    public final int[] logTo = new int[16];
    public final boolean[] logWin = new boolean[16];

    public void reset() {
        for (int i = 0; i < TOWN_COUNT; i++) {
            owner[i] = INIT_OWNER[i];
            troops[i] = INIT_TROOPS;
            builtAt[i] = false;
        }
        for (int o = 0; o < OWNER_COUNT; o++) {
            scrap[o] = INIT_SCRAP;
            fuel[o] = INIT_FUEL;
        }
        turn = 1;
        winter = false;
        attacksLeft = attacksPerTurn();
        attacksUsed = 0;
        marchLeft = 1;
        buildLeft = BUILD_MAX_PER_TURN;
        cursor = 4;
        selected = -1;
        marchFrom = -1;
        phase = 0;
        winner = -1;
        coalition = false;
        aiIndex = 0;
        logCount = 0;
    }

    public int attacksPerTurn() { return winter ? 3 : 2; }

    public static int row(int idx) { return idx / COLS; }
    public static int col(int idx) { return idx % COLS; }

    public static boolean adjacent(int a, int b) {
        if (a < 0 || a >= TOWN_COUNT || b < 0 || b >= TOWN_COUNT) return false;
        return Math.abs(row(a) - row(b)) + Math.abs(col(a) - col(b)) == 1;
    }

    public static int neighborAt(int idx, int dir) {
        int r = row(idx), c = col(idx);
        switch (dir) {
            case 0: if (r > 0) return (r - 1) * COLS + c; break;
            case 1: if (c < COLS - 1) return r * COLS + (c + 1); break;
            case 2: if (r < ROWS - 1) return (r + 1) * COLS + c; break;
            case 3: if (c > 0) return r * COLS + (c - 1); break;
        }
        return -1;
    }

    public int countTowns(int own) {
        int n = 0;
        for (int i = 0; i < TOWN_COUNT; i++) if (owner[i] == own) n++;
        return n;
    }

    private boolean hasEnemyNeighbor(int idx) {
        for (int d = 0; d < 4; d++) {
            int nb = neighborAt(idx, d);
            if (nb >= 0 && owner[nb] != owner[idx]) return true;
        }
        return false;
    }

    private int nearestFrontTown(int own, int from) {
        int best = -1, bestDist = 999;
        for (int i = 0; i < TOWN_COUNT; i++) {
            if (owner[i] == own && hasEnemyNeighbor(i)) {
                int dist = Math.abs(row(i) - row(from)) + Math.abs(col(i) - col(from));
                if (dist < bestDist) { bestDist = dist; best = i; }
            }
        }
        return best;
    }

    public void autoAdvance(int own) {
        for (int i = 0; i < TOWN_COUNT; i++) {
            if (owner[i] != own || troops[i] <= 1) continue;
            if (hasEnemyNeighbor(i)) continue;
            int front = nearestFrontTown(own, i);
            if (front >= 0 && troops[front] < MAX_TROOPS) {
                troops[front]++;
                troops[i]--;
            }
        }
    }

    /** 玩家第 N 次攻击的燃料消耗（冬季 ×0.5 向下取整）。 */
    public int playerAttackFuelCost() {
        int base = (attacksUsed + 1) * ATTACK_FUEL_BASE;
        if (winter) base = base / 2;
        return base;
    }

    public boolean canAttack(int from, int to) {
        if (phase != 0) return false;
        if (attacksLeft <= 0) return false;
        if (from < 0 || from >= TOWN_COUNT || to < 0 || to >= TOWN_COUNT) return false;
        if (owner[from] != OWNER_PLAYER || owner[to] == OWNER_PLAYER) return false;
        if (!adjacent(from, to) || troops[from] <= 0) return false;
        if (fuel[OWNER_PLAYER] < playerAttackFuelCost()) return false;
        return true;
    }

    public boolean attack(int from, int to) {
        if (!canAttack(from, to)) return false;
        int cost = playerAttackFuelCost();
        fuel[OWNER_PLAYER] -= cost;
        int atk = troops[from];
        int def = troops[to];
        boolean win = atk > def;
        if (win) {
            owner[to] = OWNER_PLAYER;
            troops[to] = atk - def;
            troops[from] = 0;
        } else {
            troops[from] = Math.max(0, atk - 1);
        }
        logAttack(from, to, win);
        attacksLeft--;
        attacksUsed++;
        checkVictory();
        updateCoalition();
        return win;
    }

    private void logAttack(int from, int to, boolean win) {
        if (logCount >= logFrom.length) return;
        logFrom[logCount] = from;
        logTo[logCount] = to;
        logWin[logCount] = win;
        logCount++;
    }

    public boolean buildTroop(int town) {
        if (phase != 0) return false;
        if (buildLeft <= 0) return false;
        if (town < 0 || town >= TOWN_COUNT) return false;
        if (builtAt[town]) return false;
        if (owner[town] != OWNER_PLAYER) return false;
        if (troops[town] >= MAX_TROOPS) return false;
        if (scrap[OWNER_PLAYER] < BUILD_COST) return false;
        scrap[OWNER_PLAYER] -= BUILD_COST;
        troops[town]++;
        builtAt[town] = true;
        buildLeft--;
        return true;
    }

    public boolean march(int from, int to) {
        if (marchLeft <= 0) return false;
        if (from < 0 || from >= TOWN_COUNT || to < 0 || to >= TOWN_COUNT) return false;
        if (owner[from] != OWNER_PLAYER || owner[to] != OWNER_PLAYER) return false;
        if (!adjacent(from, to)) return false;
        if (troops[from] <= 1 || troops[to] >= MAX_TROOPS) return false;
        troops[from]--;
        troops[to]++;
        marchLeft--;
        return true;
    }

    public void checkVictory() {
        if (phase == 2) return;
        if (countTowns(OWNER_PLAYER) >= WIN_TOWNS) { phase = 2; winner = OWNER_PLAYER; }
    }

    private void updateCoalition() {
        if (!coalition && countTowns(OWNER_PLAYER) >= COALITION_TOWNS) coalition = true;
    }

    public void endPlayerTurn() {
        if (phase != 0) return;
        phase = 1;
        aiIndex = 0;
    }

    /** AI 每回合 4 步：AI1 造兵 → AI1 攻击 → AI2 造兵 → AI2 攻击。 */
    public boolean aiStep() {
        if (phase != 1) return false;
        int own = aiIndex < 2 ? OWNER_AI1 : OWNER_AI2;
        if ((aiIndex & 1) == 0) {
            aiBuild(own);
        } else {
            aiAttack(own);
            if (phase == 2) return false;
        }
        aiIndex++;
        return aiIndex < 4;
    }

    private void aiBuild(int own) {
        if (scrap[own] < BUILD_COST) return;
        int target = -1, minTroops = 999;
        for (int i = 0; i < TOWN_COUNT; i++) {
            if (owner[i] != own) continue;
            if (builtAt[i]) continue;
            if (troops[i] >= MAX_TROOPS) continue;
            if (!hasEnemyNeighbor(i)) continue;
            if (troops[i] < minTroops) { minTroops = troops[i]; target = i; }
        }
        if (target < 0) return;
        scrap[own] -= BUILD_COST;
        troops[target]++;
        builtAt[target] = true;
    }

    private void aiAttack(int own) {
        int cost = winter ? 0 : 1;
        if (fuel[own] < cost) return;
        int bestFrom = -1, bestTo = -1, bestScore = -999;
        for (int i = 0; i < TOWN_COUNT; i++) {
            if (owner[i] != own || troops[i] <= 0) continue;
            for (int d = 0; d < 4; d++) {
                int nb = neighborAt(i, d);
                if (nb < 0 || owner[nb] == own) continue;
                int adv = troops[i] - troops[nb];
                int score = adv;
                if (coalition && owner[nb] == OWNER_PLAYER) score += 100;
                if (score > bestScore) { bestScore = score; bestFrom = i; bestTo = nb; }
            }
        }
        if (bestFrom < 0 || bestScore <= 0) return;
        fuel[own] -= cost;
        int atk = troops[bestFrom];
        int def = troops[bestTo];
        owner[bestTo] = own;
        troops[bestTo] = atk - def;
        troops[bestFrom] = 0;
        logAttack(bestFrom, bestTo, true);
        if (countTowns(own) >= WIN_TOWNS) { phase = 2; winner = own; }
    }

    public void endAiTurn() {
        if (phase != 1) return;
        autoAdvance(OWNER_PLAYER);
        autoAdvance(OWNER_AI1);
        autoAdvance(OWNER_AI2);

        turn++;
        if (turn > MAX_TURNS) {
            phase = 2;
            int pc = countTowns(OWNER_PLAYER);
            int a1 = countTowns(OWNER_AI1);
            int a2 = countTowns(OWNER_AI2);
            if (pc >= a1 && pc >= a2) winner = OWNER_PLAYER;
            else if (a1 >= a2) winner = OWNER_AI1;
            else winner = OWNER_AI2;
            return;
        }
        winter = (turn % 2 == 0);
        settleIncome();
        attacksLeft = attacksPerTurn();
        attacksUsed = 0;
        marchLeft = 1;
        buildLeft = BUILD_MAX_PER_TURN;
        for (int i = 0; i < TOWN_COUNT; i++) builtAt[i] = false;
        phase = 0;
        selected = -1;
        marchFrom = -1;
    }

    private void settleIncome() {
        for (int o = 0; o < OWNER_COUNT; o++) {
            int towns = countTowns(o);
            scrap[o] += towns;
            int fuelIncome = Math.max(1, towns / 2);
            fuel[o] += fuelIncome;
        }
    }
}