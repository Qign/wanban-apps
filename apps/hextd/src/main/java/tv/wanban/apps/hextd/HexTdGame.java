package tv.wanban.apps.hextd;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import java.util.Random;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.AppPalette;
import tv.wanban.sdk.InputActions;

public final class HexTdGame {
    // ===== 棋盘 =====
    private static final int COLS = 14;
    private static final int ROWS = 8;
    private static final int TILE_COUNT = COLS * ROWS;
    private static final float HEX_R = 48f;
    private static final int TOTAL_WAVES = 15;

    // ===== 格子类型 =====
    private static final int NEUTRAL = 0;
    private static final int OWNED_EMPTY = 1;
    private static final int FARM = 2;
    private static final int MINE = 3;
    private static final int ARCHER = 4;
    private static final int BLADE = 5;
    private static final int SHIELD = 6;
    private static final int BASE = 7;

    // ===== 地形 =====
    private static final int TERRAIN_NORMAL = 0;
    private static final int TERRAIN_MOUNTAIN = 1;   // 山：不可建、不可通行
    private static final int TERRAIN_WATER = 2;      // 水：不可建、可通行
    private static final int TERRAIN_FORBIDDEN = 3;  // 禁建：不可建、可通行

    // ===== 九宫格 =====
    // [田][弓][矿] / [盾][取消][刀] / [修复][升级][拆除]
    private static final int PANEL_CELLS = 9;
    private static final int PANEL_FARM = 0;
    private static final int PANEL_ARCHER = 1;
    private static final int PANEL_MINE = 2;
    private static final int PANEL_SHIELD = 3;
    private static final int PANEL_CANCEL = 4;
    private static final int PANEL_BLADE = 5;
    private static final int PANEL_REPAIR = 6;
    private static final int PANEL_UPGRADE = 7;
    private static final int PANEL_DEMOLISH = 8;
    // 修复单价：按缺失耐久比例计费，满损时恰好等于建造总投入（建造+升级）的 80%
    private static final float REPAIR_COST_RATE = 0.8f;

    private static final int PANEL_MODE_NONE = 0;
    private static final int PANEL_MODE_BUILD = 1;
    private static final int PANEL_MODE_BUILDING = 2;

    private static final float PANEL_X = 310f;
    private static final float PANEL_Y = 110f;
    private static final float PANEL_W = 660f;
    private static final float PANEL_H = 455f;
    private static final float CELL_W = 190f;
    private static final float CELL_H = 96f;
    private static final float CELL_GAP = 10f;
    private static final float GRID_X0 = PANEL_X + 35f;
    private static final float GRID_Y0 = PANEL_Y + 115f;

    // ===== 怪物/特效容量 =====
    private static final int MAX_MONSTERS = 48;
    private static final int MAX_EFFECTS = 32;
    private static final float STEP = 1f / 60f;
    private static final int INF = 9999;

    // ===== 颜色 =====
    private static final int COLOR_HP_BACK = 0xFF461414;
    private static final int COLOR_BUILDING_HP_BACK = 0xFF101A20;
    private static final int COLOR_HP_WARN = 0xFFFFC14D;
    private static final int COLOR_RANGE = 0x66FFC857;
    private static final int COLOR_MOUNTAIN = 0xFF4C463E;
    private static final int COLOR_WATER = 0xFF204C68;
    private static final int COLOR_FORBIDDEN = 0xFF5C543C;
    private static final int COLOR_PANEL_CELL = 0xFF2A3038;
    private static final int COLOR_PANEL_DISABLED = 0xFF1F2329;
    private static final int COLOR_ELITE = 0xFFFFA63D;
    private static final int COLOR_BOSS = 0xFFB060FF;

    private static final int[] MONSTER_RADIUS = { 9, 13, 18 };

    // ===== 文案 =====
    private static final String[] PANEL_LABELS = {
            "田", "弓", "矿",
            "盾", "取消", "刀",
            "修复", "升级", "拆除"
    };
    private static final String[] PANEL_SUBS = {
            "60金", "70金", "80金",
            "50金", "关闭", "60金",
            "满耐久", "升级", "拆除"
    };
    private static final String[] LABELS_FARM = { "田1", "田2", "田3" };
    private static final String[] LABELS_MINE = { "矿1", "矿2", "矿3" };
    private static final String[] LABELS_ARCHER = { "弓1", "弓2", "弓3" };
    private static final String[] LABELS_BLADE = { "刀1", "刀2", "刀3" };
    private static final String[] LABELS_SHIELD = { "盾1", "盾2", "盾3" };

    private static final String LABEL_BASE = "帅";
    private static final String LABEL_MOUNTAIN = "山";
    private static final String LABEL_WATER = "水";
    private static final String LABEL_FORBIDDEN = "禁";
    private static final String LABEL_ENTRY = "入";
    private static final String LABEL_EXPAND = "扩";

    private static final String HINT_NO_BUILD = "不可建造";
    private static final String HINT_NEED_ADJ = "需相邻领地";
    private static final String HINT_MONSTER = "怪物占据";
    private static final String HINT_NO_GOLD = "金币不足";
    private static final String HINT_NO_RES = "资源不足";
    private static final String HINT_MAX_LV = "已满级";
    private static final String HINT_EXPANDED = "已扩张";
    private static final String HINT_BUILT = "已建造";
    private static final String HINT_UPGRADED = "已升级";
    private static final String HINT_DEMOLISHED = "已拆除";
    private static final String HINT_REPAIRED = "已修复";
    private static final String HINT_BUILDING_LOST = "建筑被毁";
    private static final String HINT_BASE = "基地";

    private static final int[] ND_R = { 0, 0, -1, -1, 1, 1 };
    private static final int[] ND_C_EVEN = { 1, -1, 0, -1, 0, -1 };
    private static final int[] ND_C_ODD = { 1, -1, 1, 0, 1, 0 };

    private final AppContext ctx;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hudPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path hexPath = new Path();
    private final RectF tmpRect = new RectF();
    private final Random random = new Random();

    private final int[] kindColors = new int[8];

    // ===== 地图数据 =====
    private final int[] baseTerrain = new int[TILE_COUNT];
    private final int[] tileTerrain = new int[TILE_COUNT];
    private final int[] tileKind = new int[TILE_COUNT];
    private final int[] tileLevel = new int[TILE_COUNT];
    private final float[] tileHp = new float[TILE_COUNT];
    private final float[] tileMaxHp = new float[TILE_COUNT];
    private final float[] tileTimer = new float[TILE_COUNT];
    private final float[] tileCooldown = new float[TILE_COUNT];

    private final boolean[] entryMask = new boolean[TILE_COUNT];
    private final int[] entries = new int[3];

    private final int[] distField = new int[TILE_COUNT];
    private final int[] bfsQueue = new int[TILE_COUNT];

    private final float[] gridX = new float[TILE_COUNT];
    private final float[] gridY = new float[TILE_COUNT];
    private final float[] hexDx = new float[6];
    private final float[] hexDy = new float[6];

    // ===== 怪物池 =====
    private final boolean[] mAlive = new boolean[MAX_MONSTERS];
    private final float[] mx = new float[MAX_MONSTERS];
    private final float[] my = new float[MAX_MONSTERS];
    private final float[] mHp = new float[MAX_MONSTERS];
    private final float[] mMaxHp = new float[MAX_MONSTERS];
    private final float[] mSpeed = new float[MAX_MONSTERS];
    private final float[] mSlow = new float[MAX_MONSTERS];
    private final float[] mSlowMul = new float[MAX_MONSTERS];
    private final int[] mReward = new int[MAX_MONSTERS];
    private final int[] mTile = new int[MAX_MONSTERS];
    private final int[] mNextTile = new int[MAX_MONSTERS];
    private final int[] mKind = new int[MAX_MONSTERS];

    // ===== 特效 =====
    private final float[] eX1 = new float[MAX_EFFECTS];
    private final float[] eY1 = new float[MAX_EFFECTS];
    private final float[] eX2 = new float[MAX_EFFECTS];
    private final float[] eY2 = new float[MAX_EFFECTS];
    private final float[] eTtl = new float[MAX_EFFECTS];

    private float hspace;
    private float originX;
    private float originY;
    private int baseIndex;
    private float baseX;
    private float baseY;

    // ===== 游戏状态 =====
    private int gold;
    private int ore;
    private int ownedCount;
    private int baseHp;
    private int wave;
    private int waveTotal;
    private int waveRemaining;
    private int aliveMonsters;
    private int kills;
    private int bestScore;
    private int expandCost;
    private int cursorCol;
    private int cursorRow;

    private float spawnTimer;
    private float waveBreak;
    private float hintTimer;
    private float acc;
    private long lastFrame;

    private boolean gameOver;
    private boolean victory;
    private boolean scoreSubmitted;
    private boolean resetRequested;
    private boolean hudDirty;

    // ===== 面板状态 =====
    private boolean panelOpen;
    private int panelMode = PANEL_MODE_NONE;
    private int panelTargetIdx;
    private int panelFocus;
    private boolean panelDirty;
    private final boolean[] cellEnabled = new boolean[PANEL_CELLS];
    private final String[] panelSubs = new String[PANEL_CELLS];
    private String panelTitle = "建造";
    private String panelDesc1 = "";
    private String panelDesc2 = "";

    // ===== 缓存字符串 =====
    private String goldText = "";
    private String oreText = "";
    private String waveText = "";
    private String hpText = "";
    private String expandText = "";
    private String expandCostText = "";
    private String scoreText = "";
    private String bestText = "";
    private String hintText = "";

    public HexTdGame(AppContext ctx) {
        this.ctx = ctx;

        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);
        hudPaint.setTextAlign(Paint.Align.LEFT);
        hudPaint.setFakeBoldText(true);

        kindColors[NEUTRAL] = Color.rgb(44, 50, 58);
        kindColors[OWNED_EMPTY] = Color.rgb(32, 84, 92);
        kindColors[FARM] = Color.rgb(70, 96, 44);
        kindColors[MINE] = Color.rgb(96, 78, 48);
        kindColors[ARCHER] = Color.rgb(42, 84, 124);
        kindColors[BLADE] = Color.rgb(120, 60, 52);
        kindColors[SHIELD] = Color.rgb(92, 96, 108);
        kindColors[BASE] = Color.rgb(130, 96, 32);

        hspace = (float) (Math.sqrt(3.0) * HEX_R);
        originX = (1280f - (COLS - 0.5f) * hspace) * 0.5f;
        originY = 108f;

        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                int idx = row * COLS + col;
                gridX[idx] = originX + col * hspace + ((row & 1) == 1 ? hspace * 0.5f : 0f);
                gridY[idx] = originY + row * 1.5f * HEX_R;
            }
        }

        for (int i = 0; i < 6; i++) {
            double angle = Math.toRadians(-90.0 + i * 60.0);
            hexDx[i] = (float) (Math.cos(angle) * HEX_R);
            hexDy[i] = (float) (Math.sin(angle) * HEX_R);
        }

        baseIndex = (ROWS - 1) * COLS + COLS / 2;
        baseX = gridX[baseIndex];
        baseY = gridY[baseIndex];
    }

    private int idx(int row, int col) {
        return row * COLS + col;
    }

    private void setTerrain(int row, int col, int terrain) {
        if (row < 0 || row >= ROWS || col < 0 || col >= COLS) return;
        baseTerrain[idx(row, col)] = terrain;
    }

    // 每局随机地形：入口、山水位置都会变，且保证三路可达与足够可建空地
    private void generateTerrain() {
        for (int attempt = 0; attempt < 32; attempt++) {
            initRandomTerrain();
            computeDistField();
            if (isMapPlayable()) return;
        }
        initClassicTerrain();
        computeDistField();
    }

    private void initRandomTerrain() {
        for (int i = 0; i < TILE_COUNT; i++) {
            baseTerrain[i] = TERRAIN_NORMAL;
            entryMask[i] = false;
        }

        // 左 / 中 / 右三段各随机一个入口，保证彼此拉开距离
        entries[0] = idx(0, 1 + random.nextInt(3));
        entries[1] = idx(0, 5 + random.nextInt(4));
        entries[2] = idx(0, 10 + random.nextInt(3));
        for (int i = 0; i < 3; i++) {
            int e = entries[i];
            baseTerrain[e] = TERRAIN_FORBIDDEN;
            entryMask[e] = true;
            setTerrain(1, e % COLS, TERRAIN_FORBIDDEN);
        }

        placeObstacles(TERRAIN_MOUNTAIN, 6 + random.nextInt(4));
        placeObstacles(TERRAIN_WATER, 4 + random.nextInt(4));
    }

    private boolean canPlaceObstacle(int i) {
        if (baseTerrain[i] != TERRAIN_NORMAL || entryMask[i]) return false;
        int row = i / COLS;
        int col = i % COLS;
        if (row == 0 || row == ROWS - 1) return false;
        if (isBaseZone(i)) return false;
        for (int e = 0; e < 3; e++) {
            if (row == 1 && col == entries[e] % COLS) return false;
        }
        return true;
    }

    private boolean isBaseZone(int i) {
        if (i == baseIndex) return true;
        int row = i / COLS;
        int col = i % COLS;
        for (int d = 0; d < 6; d++) {
            int nr = row + ND_R[d];
            int nc = neighborCol(row, col, d);
            if (nr >= 0 && nr < ROWS && nc >= 0 && nc < COLS && idx(nr, nc) == baseIndex) return true;
        }
        return false;
    }

    private void placeObstacles(int terrain, int count) {
        int placed = 0;
        int guard = 0;
        while (placed < count && guard < count * 20) {
            guard++;
            int row = 1 + random.nextInt(ROWS - 2);
            int col = random.nextInt(COLS);
            int i = idx(row, col);
            if (!canPlaceObstacle(i)) continue;
            baseTerrain[i] = terrain;
            placed++;
            // 偶尔连带一格形成小簇，贴近原版山水地貌
            if (random.nextInt(3) == 0) {
                int d = random.nextInt(6);
                int nr = row + ND_R[d];
                int nc = neighborCol(row, col, d);
                if (nr >= 1 && nr <= ROWS - 2 && nc >= 0 && nc < COLS) {
                    int ni = idx(nr, nc);
                    if (canPlaceObstacle(ni)) {
                        baseTerrain[ni] = terrain;
                        placed++;
                    }
                }
            }
        }
    }

    private boolean isMapPlayable() {
        int normalTiles = 0;
        for (int i = 0; i < TILE_COUNT; i++) {
            if (baseTerrain[i] != TERRAIN_MOUNTAIN && distField[i] == INF) return false;
            if (baseTerrain[i] == TERRAIN_NORMAL) normalTiles++;
        }
        for (int i = 0; i < 3; i++) {
            if (distField[entries[i]] == INF) return false;
        }
        return normalTiles >= TILE_COUNT - 32;
    }

    // 兜底地图：随机地形连续不合法时使用
    private void initClassicTerrain() {
        for (int i = 0; i < TILE_COUNT; i++) {
            baseTerrain[i] = TERRAIN_NORMAL;
            entryMask[i] = false;
        }

        // 山：不可通行、不可建
        setTerrain(2, 4, TERRAIN_MOUNTAIN);
        setTerrain(2, 5, TERRAIN_MOUNTAIN);
        setTerrain(3, 4, TERRAIN_MOUNTAIN);
        setTerrain(4, 9, TERRAIN_MOUNTAIN);
        setTerrain(4, 10, TERRAIN_MOUNTAIN);
        setTerrain(5, 10, TERRAIN_MOUNTAIN);

        // 水：不可建、可通行
        setTerrain(3, 1, TERRAIN_WATER);
        setTerrain(4, 1, TERRAIN_WATER);
        setTerrain(3, 12, TERRAIN_WATER);
        setTerrain(4, 12, TERRAIN_WATER);
        setTerrain(5, 4, TERRAIN_WATER);
        setTerrain(5, 5, TERRAIN_WATER);

        // 三个入口 + 入口通道禁建
        entries[0] = idx(0, 2);
        entries[1] = idx(0, 7);
        entries[2] = idx(0, 11);
        for (int i = 0; i < 3; i++) {
            int e = entries[i];
            baseTerrain[e] = TERRAIN_FORBIDDEN;
            entryMask[e] = true;
        }
        setTerrain(1, 2, TERRAIN_FORBIDDEN);
        setTerrain(1, 7, TERRAIN_FORBIDDEN);
        setTerrain(1, 11, TERRAIN_FORBIDDEN);
    }

    private void computeDistField() {
        for (int i = 0; i < TILE_COUNT; i++) {
            distField[i] = INF;
        }
        int head = 0;
        int tail = 0;
        distField[baseIndex] = 0;
        bfsQueue[tail++] = baseIndex;

        while (head < tail) {
            int cur = bfsQueue[head++];
            int row = cur / COLS;
            int col = cur % COLS;
            int curDist = distField[cur];

            for (int d = 0; d < 6; d++) {
                int nr = row + ND_R[d];
                int nc = neighborCol(row, col, d);
                if (nr < 0 || nr >= ROWS || nc < 0 || nc >= COLS) continue;
                int nb = nr * COLS + nc;
                if (baseTerrain[nb] == TERRAIN_MOUNTAIN) continue;
                if (distField[nb] != INF) continue;
                distField[nb] = curDist + 1;
                bfsQueue[tail++] = nb;
            }
        }
    }

    private int neighborCol(int row, int col, int dir) {
        return col + ((row & 1) == 0 ? ND_C_EVEN[dir] : ND_C_ODD[dir]);
    }

    public void start(long now) {
        reset(now);
        // 操作提示只在进入游戏时借宿主 toast 弹一次，不再常驻底部
        ctx.toast("方向键移动 · OK 扩张/建造/升级 · 返回暂停");
    }

    private void reset(long now) {
        generateTerrain();
        for (int i = 0; i < TILE_COUNT; i++) {
            tileTerrain[i] = baseTerrain[i];
            tileKind[i] = NEUTRAL;
            tileLevel[i] = 0;
            tileHp[i] = 0f;
            tileMaxHp[i] = 0f;
            tileTimer[i] = 0f;
            tileCooldown[i] = 0f;
        }
        tileKind[baseIndex] = BASE;

        for (int i = 0; i < MAX_MONSTERS; i++) {
            mAlive[i] = false;
            mSlow[i] = 0f;
            mSlowMul[i] = 0.55f;
        }
        for (int i = 0; i < MAX_EFFECTS; i++) {
            eTtl[i] = 0f;
        }

        gold = 320;
        ore = 10;
        ownedCount = 1;
        expandCost = 80 + ownedCount * 12;
        baseHp = 100;
        wave = 1;
        waveTotal = waveTotalCount(1);
        waveRemaining = waveTotal;
        aliveMonsters = 0;
        kills = 0;
        spawnTimer = 1.0f;
        waveBreak = 0f;

        cursorCol = COLS / 2;
        cursorRow = ROWS - 2;

        panelOpen = false;
        panelMode = PANEL_MODE_NONE;
        panelTargetIdx = 0;
        panelFocus = 0;
        panelDirty = false;

        hintText = "";
        hintTimer = 0f;
        acc = 0f;
        lastFrame = now;

        gameOver = false;
        victory = false;
        scoreSubmitted = false;
        resetRequested = false;
        hudDirty = true;

        bestScore = ctx.bestScore();
        refreshHud();
    }

    private int currentScore() {
        return kills * 10 + wave * 50 + (victory ? 1000 : 0);
    }

    private void refreshHud() {
        goldText = "金 " + gold;
        oreText = "铁 " + ore;
        waveText = "波 " + wave + "/" + TOTAL_WAVES;
        hpText = "城 " + baseHp;
        expandText = "扩 " + expandCost;
        expandCostText = String.valueOf(expandCost);
        scoreText = "分 " + currentScore();
        bestText = bestScore > 0 ? "最高 " + bestScore : "";
        hudDirty = false;
    }

    private void hint(String s) {
        hintText = s;
        hintTimer = 1.6f;
    }

    private int cursorIdx() {
        return cursorRow * COLS + cursorCol;
    }

    private boolean hasOwnedNeighbor(int col, int row) {
        for (int d = 0; d < 6; d++) {
            int nr = row + ND_R[d];
            int nc = neighborCol(row, col, d);
            if (nr < 0 || nr >= ROWS || nc < 0 || nc >= COLS) continue;
            if (tileKind[nr * COLS + nc] != NEUTRAL) return true;
        }
        return false;
    }

    private boolean monsterOnTile(int tile) {
        for (int i = 0; i < MAX_MONSTERS; i++) {
            if (mAlive[i] && mTile[i] == tile) return true;
        }
        return false;
    }

    private boolean isBuildingKind(int kind) {
        return kind == FARM || kind == MINE || kind == ARCHER || kind == BLADE || kind == SHIELD;
    }

    private boolean isTowerKind(int kind) {
        return kind == ARCHER || kind == BLADE || kind == SHIELD;
    }

    private int cellToKind(int cell) {
        switch (cell) {
            case PANEL_FARM: return FARM;
            case PANEL_ARCHER: return ARCHER;
            case PANEL_MINE: return MINE;
            case PANEL_SHIELD: return SHIELD;
            case PANEL_BLADE: return BLADE;
            default: return NEUTRAL;
        }
    }

    // ===== 输入 =====
    public boolean onKeyDown(String action, long now) {
        if (gameOver) {
            if (InputActions.CONFIRM.equals(action)) {
                resetRequested = true;
            }
            return true;
        }

        if (panelOpen) {
            if (InputActions.MOVE_UP.equals(action)) { movePanelFocus(0, -1); return true; }
            if (InputActions.MOVE_DOWN.equals(action)) { movePanelFocus(0, 1); return true; }
            if (InputActions.MOVE_LEFT.equals(action)) { movePanelFocus(-1, 0); return true; }
            if (InputActions.MOVE_RIGHT.equals(action)) { movePanelFocus(1, 0); return true; }
            if (InputActions.CONFIRM.equals(action)) { activateCell(panelFocus); return true; }
            return true;
        }

        if (InputActions.CONFIRM.equals(action)) {
            tryExpandOrOpen();
            return true;
        }
        if (InputActions.MOVE_LEFT.equals(action)) {
            if (cursorCol > 0) cursorCol--;
            return true;
        }
        if (InputActions.MOVE_RIGHT.equals(action)) {
            if (cursorCol < COLS - 1) cursorCol++;
            return true;
        }
        if (InputActions.MOVE_UP.equals(action)) {
            if (cursorRow > 0) cursorRow--;
            return true;
        }
        if (InputActions.MOVE_DOWN.equals(action)) {
            if (cursorRow < ROWS - 1) cursorRow++;
            return true;
        }
        return false;
    }

    public boolean onKeyUp(String action, long now) {
        return false;
    }

    private void tryExpandOrOpen() {
        int idx = cursorIdx();
        int kind = tileKind[idx];

        if (kind == NEUTRAL) {
            if (tileTerrain[idx] != TERRAIN_NORMAL) {
                hint(HINT_NO_BUILD);
                return;
            }
            if (!hasOwnedNeighbor(cursorCol, cursorRow)) {
                hint(HINT_NEED_ADJ);
                return;
            }
            if (monsterOnTile(idx)) {
                hint(HINT_MONSTER);
                return;
            }
            if (gold < expandCost) {
                hint(HINT_NO_GOLD);
                return;
            }
            gold -= expandCost;
            tileKind[idx] = OWNED_EMPTY;
            ownedCount++;
            expandCost = 80 + ownedCount * 12;
            hudDirty = true;
            hint(HINT_EXPANDED);
        } else if (kind == OWNED_EMPTY) {
            if (monsterOnTile(idx)) {
                hint(HINT_MONSTER);
                return;
            }
            openPanel(idx, PANEL_MODE_BUILD);
        } else if (isBuildingKind(kind)) {
            openPanel(idx, PANEL_MODE_BUILDING);
        } else if (kind == BASE) {
            hint(HINT_BASE);
        }
    }

    private void openPanel(int targetIdx, int mode) {
        panelOpen = true;
        panelMode = mode;
        panelTargetIdx = targetIdx;
        panelDirty = true;

        for (int i = 0; i < PANEL_CELLS; i++) {
            cellEnabled[i] = false;
            panelSubs[i] = PANEL_SUBS[i];
        }
        // 默认落在正中「取消」，同时看得到当前建筑的功效属性
        panelFocus = PANEL_CANCEL;

        if (mode == PANEL_MODE_BUILD) {
            cellEnabled[PANEL_FARM] = true;
            cellEnabled[PANEL_ARCHER] = true;
            cellEnabled[PANEL_MINE] = true;
            cellEnabled[PANEL_SHIELD] = true;
            cellEnabled[PANEL_CANCEL] = true;
            cellEnabled[PANEL_BLADE] = true;
            panelTitle = "建造";
        } else {
            cellEnabled[PANEL_CANCEL] = true;
            cellEnabled[PANEL_DEMOLISH] = true;
            if (tileLevel[targetIdx] < 3) {
                cellEnabled[PANEL_UPGRADE] = true;
            }
            if (tileHp[targetIdx] < tileMaxHp[targetIdx] - 0.5f) {
                cellEnabled[PANEL_REPAIR] = true;
                panelSubs[PANEL_REPAIR] = repairCost(targetIdx) + "金";
            }
            panelTitle = "建筑操作";
        }
    }

    private void closePanel() {
        panelOpen = false;
        panelMode = PANEL_MODE_NONE;
        panelDirty = false;
        panelTargetIdx = 0;
        panelFocus = 0;
    }

    private void movePanelFocus(int dx, int dy) {
        if (!panelOpen) return;
        int col = panelFocus % 3;
        int row = panelFocus / 3;
        while (true) {
            col += dx;
            row += dy;
            if (col < 0 || col > 2 || row < 0 || row > 2) return;
            int cell = row * 3 + col;
            if (cellEnabled[cell]) {
                panelFocus = cell;
                panelDirty = true;
                return;
            }
        }
    }

    private void activateCell(int cell) {
        if (!panelOpen || !cellEnabled[cell]) return;

        if (cell == PANEL_CANCEL) {
            closePanel();
            return;
        }

        if (panelMode == PANEL_MODE_BUILD) {
            int kind = cellToKind(cell);
            if (kind == NEUTRAL) return;
            if (buildAt(panelTargetIdx, kind)) {
                closePanel();
            }
            return;
        }

        if (panelMode == PANEL_MODE_BUILDING) {
            if (cell == PANEL_UPGRADE) {
                if (upgradeBuilding(panelTargetIdx)) {
                    closePanel();
                }
            } else if (cell == PANEL_REPAIR) {
                if (repairBuilding(panelTargetIdx)) {
                    closePanel();
                }
            } else if (cell == PANEL_DEMOLISH) {
                demolishBuilding(panelTargetIdx);
                closePanel();
            }
        }
    }

    private int buildCost(int kind) {
        switch (kind) {
            case FARM: return 60;
            case MINE: return 80;
            case ARCHER: return 70;
            case BLADE: return 60;
            case SHIELD: return 50;
            default: return 0;
        }
    }

    private int upgradeGold(int level) {
        if (level == 1) return 80;
        if (level == 2) return 150;
        return 0;
    }

    private int upgradeOre(int level) {
        if (level == 1) return 5;
        if (level == 2) return 12;
        return 0;
    }

    private int investedGold(int kind, int level) {
        int invested = buildCost(kind);
        if (level >= 2) invested += 80;
        if (level >= 3) invested += 150;
        return invested;
    }

    private int demolishRefund(int kind, int level) {
        return investedGold(kind, level) / 2;
    }

    // 按缺失耐久比例计费，满损时 = 建造总投入 × 80%
    private int repairCost(int idx) {
        float maxHp = tileMaxHp[idx];
        if (maxHp <= 0f) return 0;
        float missingRatio = 1f - Math.max(0f, Math.min(maxHp, tileHp[idx])) / maxHp;
        return (int) Math.ceil(investedGold(tileKind[idx], tileLevel[idx]) * REPAIR_COST_RATE * missingRatio);
    }

    private boolean buildAt(int idx, int kind) {
        if (tileKind[idx] != OWNED_EMPTY) return false;
        if (monsterOnTile(idx)) {
            hint(HINT_MONSTER);
            return false;
        }
        int cost = buildCost(kind);
        if (gold < cost) {
            hint(HINT_NO_GOLD);
            return false;
        }
        gold -= cost;
        tileKind[idx] = kind;
        tileLevel[idx] = 1;
        tileMaxHp[idx] = tileMaxHpFor(kind, 1);
        tileHp[idx] = tileMaxHp[idx];
        tileTimer[idx] = 0f;
        tileCooldown[idx] = 0f;
        hudDirty = true;
        hint(HINT_BUILT);
        return true;
    }

    private boolean upgradeBuilding(int idx) {
        int kind = tileKind[idx];
        int level = tileLevel[idx];
        if (!isBuildingKind(kind)) return false;
        if (level >= 3) {
            hint(HINT_MAX_LV);
            return false;
        }
        int costG = upgradeGold(level);
        int costO = upgradeOre(level);
        if (gold < costG || ore < costO) {
            hint(HINT_NO_RES);
            return false;
        }
        gold -= costG;
        ore -= costO;
        tileLevel[idx] = level + 1;
        tileMaxHp[idx] = tileMaxHpFor(kind, level + 1);
        tileHp[idx] = tileMaxHp[idx];
        hudDirty = true;
        hint(HINT_UPGRADED);
        return true;
    }

    private boolean repairBuilding(int idx) {
        if (!isBuildingKind(tileKind[idx])) return false;
        if (tileHp[idx] >= tileMaxHp[idx] - 0.5f) return false;
        int cost = repairCost(idx);
        if (gold < cost) {
            hint(HINT_NO_GOLD);
            return false;
        }
        gold -= cost;
        tileHp[idx] = tileMaxHp[idx];
        hudDirty = true;
        hint(HINT_REPAIRED);
        return true;
    }

    private void demolishBuilding(int idx) {
        int kind = tileKind[idx];
        int level = tileLevel[idx];
        if (!isBuildingKind(kind)) return;
        gold += demolishRefund(kind, level);
        tileKind[idx] = OWNED_EMPTY;
        tileLevel[idx] = 0;
        tileHp[idx] = 0f;
        tileMaxHp[idx] = 0f;
        tileCooldown[idx] = 0f;
        tileTimer[idx] = 0f;
        hudDirty = true;
        hint(HINT_DEMOLISHED);
    }

    // ===== 属性 =====
    private float tileMaxHpFor(int kind, int level) {
        switch (kind) {
            case FARM: return 60f + (level - 1) * 25f;
            case MINE: return 80f + (level - 1) * 30f;
            case ARCHER: return 150f + (level - 1) * 60f;
            case BLADE: return 180f + (level - 1) * 70f;
            case SHIELD: return 150f + (level - 1) * 60f;
            default: return 0f;
        }
    }

    private int farmYield(int level) {
        return 6 + (level - 1) * 3;
    }

    private int mineYield(int level) {
        return 3 + (level - 1) * 2;
    }

    private float towerRangeTiles(int kind, int level) {
        if (kind == ARCHER) return 2.0f + (level - 1) * 0.5f;
        return 1.0f + (level - 1) * 0.2f;
    }

    private float towerDamage(int kind, int level) {
        if (kind == ARCHER) return 16f + (level - 1) * 7f;
        if (kind == BLADE) return 34f + (level - 1) * 15f;
        return 10f + (level - 1) * 5f;
    }

    private float towerCooldown(int kind, int level) {
        if (kind == ARCHER) return 0.75f - (level - 1) * 0.10f;
        if (kind == BLADE) return 0.55f - (level - 1) * 0.05f;
        return 0.90f - (level - 1) * 0.10f;
    }

    private float towerSlowMul(int kind, int level) {
        return 0.55f - (level - 1) * 0.10f;
    }

    private float towerSlowDuration(int kind, int level) {
        return 1.4f + (level - 1) * 0.4f;
    }

    // ===== 暂停/恢复 =====
    public void pause(long now) {
        panelOpen = false;
        panelMode = PANEL_MODE_NONE;
        panelDirty = false;
        hintTimer = 0f;
        acc = 0f;
    }

    public void resume(long now) {
        panelOpen = false;
        panelMode = PANEL_MODE_NONE;
        panelDirty = false;
        hintTimer = 0f;
        lastFrame = now;
        acc = 0f;
    }

    public void stop() {
        // 最高分在 gameOver 时提交；中途退出不刷分
    }

    // ===== 主循环 =====
    public void draw(Canvas canvas, long now) {
        if (resetRequested) {
            reset(now);
        }

        float dt = Math.min(0.05f, Math.max(0f, (now - lastFrame) / 1000f));
        lastFrame = now;

        if (panelOpen) {
            if (panelDirty) refreshPanelDesc();
        } else if (!gameOver) {
            acc += dt;
            int steps = 0;
            while (acc >= STEP && steps < 3) {
                update(STEP);
                acc -= STEP;
                steps++;
                if (gameOver) break;
            }
            if (steps == 3 || gameOver) acc = 0f;
        }

        if (hudDirty) refreshHud();
        render(canvas);
    }

    private void update(float dt) {
        if (hintTimer > 0f) hintTimer -= dt;

        // 生产机器
        for (int i = 0; i < TILE_COUNT; i++) {
            int kind = tileKind[i];
            if (kind == FARM) {
                tileTimer[i] += dt;
                if (tileTimer[i] >= 1.2f) {
                    tileTimer[i] -= 1.2f;
                    gold += farmYield(tileLevel[i]);
                    hudDirty = true;
                }
            } else if (kind == MINE) {
                tileTimer[i] += dt;
                if (tileTimer[i] >= 2.0f) {
                    tileTimer[i] -= 2.0f;
                    ore += mineYield(tileLevel[i]);
                    hudDirty = true;
                }
            }
        }

        // 塔攻击
        for (int i = 0; i < TILE_COUNT; i++) {
            int kind = tileKind[i];
            if (!isTowerKind(kind)) continue;
            if (tileCooldown[i] > 0f) {
                tileCooldown[i] -= dt;
                continue;
            }
            fireTower(i, kind);
        }

        // 怪物
        for (int i = 0; i < MAX_MONSTERS; i++) {
            if (!mAlive[i]) continue;
            updateMonster(i, dt);
            if (gameOver) break;
        }

        if (!gameOver) {
            updateSpawns(dt);
        }

        updateEffects(dt);

        if (gameOver && !scoreSubmitted) {
            int sc = currentScore();
            ctx.submitScore(sc);
            if (sc > bestScore) bestScore = sc;
            scoreSubmitted = true;
            hudDirty = true;
        }
    }

    private void fireTower(int idx, int kind) {
        int level = tileLevel[idx];
        float rangeTiles = towerRangeTiles(kind, level);
        float rangePx = rangeTiles * hspace;
        float range2 = rangePx * rangePx;

        int target = -1;
        float best = Float.MAX_VALUE;

        for (int m = 0; m < MAX_MONSTERS; m++) {
            if (!mAlive[m]) continue;
            float dx = mx[m] - gridX[idx];
            float dy = my[m] - gridY[idx];
            float d2 = dx * dx + dy * dy;
            if (d2 <= range2 && d2 < best) {
                best = d2;
                target = m;
            }
        }

        if (target < 0) {
            tileCooldown[idx] = 0.12f;
            return;
        }

        tileCooldown[idx] = towerCooldown(kind, level);
        float dmg = towerDamage(kind, level);
        damageMonster(target, dmg);

        if (kind == SHIELD && mAlive[target]) {
            mSlow[target] = towerSlowDuration(kind, level);
            mSlowMul[target] = towerSlowMul(kind, level);
        }

        addEffect(gridX[idx], gridY[idx], mx[target], my[target]);
    }

    private void damageMonster(int idx, float dmg) {
        if (!mAlive[idx]) return;
        mHp[idx] -= dmg;
        if (mHp[idx] <= 0f) {
            mAlive[idx] = false;
            aliveMonsters--;
            gold += mReward[idx];
            kills++;
            hudDirty = true;
        }
    }

    private void addEffect(float x1, float y1, float x2, float y2) {
        for (int i = 0; i < MAX_EFFECTS; i++) {
            if (eTtl[i] <= 0f) {
                eX1[i] = x1;
                eY1[i] = y1;
                eX2[i] = x2;
                eY2[i] = y2;
                eTtl[i] = 0.12f;
                return;
            }
        }
    }

    private void updateEffects(float dt) {
        for (int i = 0; i < MAX_EFFECTS; i++) {
            if (eTtl[i] > 0f) eTtl[i] -= dt;
        }
    }

    private void updateMonster(int i, float dt) {
        if (mSlow[i] > 0f) {
            mSlow[i] -= dt;
            if (mSlow[i] < 0f) mSlow[i] = 0f;
        }

        int tile = mTile[i];
        int kind = tileKind[tile];

        // 建筑阻挡并承受攻击
        if (isBuildingKind(kind)) {
            float dps = monsterAttackDps(i);
            tileHp[tile] -= dps * dt;
            if (tileHp[tile] <= 0f) {
                destroyBuilding(tile);
            }
            return;
        }

        if (tile == baseIndex) {
            arriveBase(i);
            return;
        }

        int next = mNextTile[i];
        if (next < 0) {
            next = baseIndex;
        }

        float tx = gridX[next];
        float ty = gridY[next];
        float dx = tx - mx[i];
        float dy = ty - my[i];
        float dist2 = dx * dx + dy * dy;

        float speed = mSpeed[i];
        if (mSlow[i] > 0f) speed *= mSlowMul[i];

        float step = speed * dt;
        float dist = (float) Math.sqrt(dist2);

        if (dist <= step + 1f) {
            mx[i] = tx;
            my[i] = ty;
            mTile[i] = next;

            if (next == baseIndex) {
                arriveBase(i);
                return;
            }

            mNextTile[i] = chooseNextTile(next);
        } else {
            mx[i] += dx / dist * step;
            my[i] += dy / dist * step;
        }
    }

    private int chooseNextTile(int tile) {
        if (tile == baseIndex) return -1;
        int curDist = distField[tile];
        int best = -1;
        int bestDist = curDist;

        int row = tile / COLS;
        int col = tile % COLS;

        for (int d = 0; d < 6; d++) {
            int nr = row + ND_R[d];
            int nc = neighborCol(row, col, d);
            if (nr < 0 || nr >= ROWS || nc < 0 || nc >= COLS) continue;
            int nb = nr * COLS + nc;
            if (baseTerrain[nb] == TERRAIN_MOUNTAIN) continue;
            int nd = distField[nb];
            if (nd < bestDist) {
                bestDist = nd;
                best = nb;
            }
        }
        return best;
    }

    private float monsterAttackDps(int i) {
        float dps = 10f + wave * 1.5f;
        int kind = mKind[i];
        if (kind == 1) dps *= 1.5f;
        else if (kind == 2) dps *= 3.0f;
        return dps;
    }

    private void destroyBuilding(int idx) {
        if (!isBuildingKind(tileKind[idx])) return;
        tileKind[idx] = OWNED_EMPTY;
        tileLevel[idx] = 0;
        tileHp[idx] = 0f;
        tileMaxHp[idx] = 0f;
        tileCooldown[idx] = 0f;
        tileTimer[idx] = 0f;
        hudDirty = true;
        hint(HINT_BUILDING_LOST);
    }

    private void arriveBase(int i) {
        int kind = mKind[i];
        int dmg = 10;
        if (kind == 1) dmg = 18;
        else if (kind == 2) dmg = 30;

        baseHp -= dmg;
        hudDirty = true;

        mAlive[i] = false;
        aliveMonsters--;

        if (baseHp <= 0) {
            baseHp = 0;
            gameOver = true;
            victory = false;
        }
    }

    private int waveTotalCount(int w) {
        int c = 4 + w / 2;
        if (c > 10) c = 10;
        return c;
    }

    private void updateSpawns(float dt) {
        if (waveRemaining > 0) {
            spawnTimer -= dt;
            if (spawnTimer <= 0f) {
                int index = waveTotal - waveRemaining;
                boolean bossWave = (wave % 10 == 0 || wave == TOTAL_WAVES);
                int kind = 0;
                if (bossWave && index == 0) {
                    kind = 2;
                } else if (wave % 5 == 0 && index == (bossWave ? 1 : 0)) {
                    kind = 1;
                }

                if (spawnMonster(kind)) {
                    waveRemaining--;
                    spawnTimer = Math.max(0.55f, 1.8f - wave * 0.08f);
                } else {
                    spawnTimer = 0.4f;
                }
            }
            return;
        }

        if (aliveMonsters > 0) return;

        if (waveBreak <= 0f) waveBreak = 2.2f;
        waveBreak -= dt;

        if (waveBreak <= 0f) {
            if (wave >= TOTAL_WAVES) {
                gameOver = true;
                victory = true;
                waveBreak = 0f;
                hudDirty = true;
            } else {
                wave++;
                waveTotal = waveTotalCount(wave);
                waveRemaining = waveTotal;
                spawnTimer = 0.6f;
                waveBreak = 0f;
                hudDirty = true;
            }
        }
    }

    private boolean spawnMonster(int kind) {
        int slot = -1;
        for (int i = 0; i < MAX_MONSTERS; i++) {
            if (!mAlive[i]) {
                slot = i;
                break;
            }
        }
        if (slot < 0) return false;

        int entryIdx;
        if (kind == 2) entryIdx = entries[1];
        else entryIdx = entries[random.nextInt(3)];

        float hp = 35f + wave * 18f + wave * wave * 1.2f;
        float speed = 26f + wave * 1.4f;
        int reward = 8 + wave * 2;

        if (kind == 1) {
            hp *= 2.5f;
            speed *= 0.9f;
            reward *= 2;
        } else if (kind == 2) {
            hp *= 6.0f;
            speed *= 0.65f;
            reward *= 5;
        }

        if (speed < 16f) speed = 16f;
        if (speed > 55f) speed = 55f;

        mHp[slot] = hp;
        mMaxHp[slot] = hp;
        mSpeed[slot] = speed;
        mReward[slot] = reward;
        mKind[slot] = kind;
        mSlow[slot] = 0f;
        mSlowMul[slot] = 0.55f;

        mTile[slot] = entryIdx;
        mNextTile[slot] = chooseNextTile(entryIdx);
        if (mNextTile[slot] < 0) mNextTile[slot] = baseIndex;
        mx[slot] = gridX[entryIdx];
        my[slot] = gridY[entryIdx];
        mAlive[slot] = true;
        aliveMonsters++;
        return true;
    }

    // ===== 面板文案 =====
    // 浮点最多保留 2 位小数并去掉尾随 0，避免 0.800000011920929 这类二进制误差
    private String num2(float v) {
        int scaled = Math.round(v * 100f);
        int whole = scaled / 100;
        int frac = scaled - whole * 100;
        if (frac == 0) return String.valueOf(whole);
        if (frac % 10 == 0) return whole + "." + (frac / 10);
        if (frac < 10) return whole + ".0" + frac;
        return whole + "." + frac;
    }

    private String rangeText(float v) {
        return num2(v) + "格";
    }

    private String buildingEffectDesc(int kind, int level) {
        if (kind == FARM) {
            return "田 Lv" + level + "  产金 +" + farmYield(level) + "/1.2秒";
        }
        if (kind == MINE) {
            return "矿 Lv" + level + "  产铁 +" + mineYield(level) + "/2.0秒";
        }
        if (kind == ARCHER) {
            return "弓塔 Lv" + level + "  射程" + rangeText(towerRangeTiles(kind, level))
                    + "  伤" + (int) towerDamage(kind, level) + "/" + num2(towerCooldown(kind, level)) + "秒";
        }
        if (kind == BLADE) {
            return "刀塔 Lv" + level + "  射程" + rangeText(towerRangeTiles(kind, level))
                    + "  伤" + (int) towerDamage(kind, level) + "/" + num2(towerCooldown(kind, level)) + "秒";
        }
        if (kind == SHIELD) {
            int slowPct = (int) ((1f - towerSlowMul(kind, level)) * 100f);
            return "盾塔 Lv" + level + "  射程" + rangeText(towerRangeTiles(kind, level))
                    + "  伤" + (int) towerDamage(kind, level) + "/" + num2(towerCooldown(kind, level))
                    + "秒  减速" + slowPct + "%";
        }
        return "";
    }

    private void refreshPanelDesc() {
        panelDirty = false;

        if (panelMode == PANEL_MODE_BUILD) {
            if (panelFocus == PANEL_CANCEL) {
                panelDesc1 = "取消";
                panelDesc2 = "关闭面板，返回地图";
                return;
            }
            int kind = cellToKind(panelFocus);
            if (kind == NEUTRAL) {
                panelDesc1 = "选择要建造的建筑";
                panelDesc2 = "方向键选择，OK确认";
                return;
            }
            panelDesc1 = buildingEffectDesc(kind, 1);
            panelDesc2 = "建造 " + buildCost(kind) + " 金";
            return;
        }

        if (panelMode == PANEL_MODE_BUILDING) {
            int idx = panelTargetIdx;
            int kind = tileKind[idx];
            int level = tileLevel[idx];

            // 默认焦点在「取消」：仍然展示该建筑的功效属性，满级后也能查看
            panelDesc1 = buildingEffectDesc(kind, level);

            if (panelFocus == PANEL_CANCEL) {
                panelDesc2 = "关闭面板，返回地图";
            } else if (panelFocus == PANEL_UPGRADE) {
                if (level >= 3) {
                    panelDesc2 = "已满级";
                } else {
                    panelDesc2 = "升级至 Lv" + (level + 1)
                            + "：金" + upgradeGold(level) + " 铁" + upgradeOre(level)
                            + "（提升效果与耐久）";
                }
            } else if (panelFocus == PANEL_REPAIR) {
                if (tileHp[idx] >= tileMaxHp[idx] - 0.5f) {
                    panelDesc2 = "耐久已满，无需修复";
                } else {
                    panelDesc2 = "修复至满耐久 " + repairCost(idx)
                            + " 金（总投入的 80% × 缺失耐久）";
                }
            } else if (panelFocus == PANEL_DEMOLISH) {
                panelDesc2 = "拆除返还 " + demolishRefund(kind, level) + " 金";
            } else {
                panelDesc2 = "";
            }
        }
    }

    // ===== 渲染 =====
    private void render(Canvas c) {
        c.drawColor(AppPalette.BACKGROUND);

        // 顶部 HUD
        fillPaint.setColor(AppPalette.SURFACE_ELEVATED);
        c.drawRect(0f, 0f, 1280f, 56f, fillPaint);

        hudPaint.setTextSize(24f);
        hudPaint.setColor(AppPalette.ACCENT);
        c.drawText(goldText, 24f, 38f, hudPaint);
        c.drawText(oreText, 180f, 38f, hudPaint);

        hudPaint.setColor(AppPalette.TEXT_PRIMARY);
        c.drawText(waveText, 330f, 38f, hudPaint);
        c.drawText(hpText, 500f, 38f, hudPaint);
        c.drawText(expandText, 660f, 38f, hudPaint);

        hudPaint.setColor(AppPalette.ACCENT);
        c.drawText(scoreText, 830f, 38f, hudPaint);

        if (bestText.length() > 0) {
            hudPaint.setColor(AppPalette.TEXT_SECONDARY);
            c.drawText(bestText, 1010f, 38f, hudPaint);
        }

        // 六边形填充：地形组
        fillPaint.setColor(COLOR_MOUNTAIN);
        for (int i = 0; i < TILE_COUNT; i++) {
            if (tileTerrain[i] == TERRAIN_MOUNTAIN) drawHex(c, gridX[i], gridY[i], fillPaint);
        }
        fillPaint.setColor(COLOR_WATER);
        for (int i = 0; i < TILE_COUNT; i++) {
            if (tileTerrain[i] == TERRAIN_WATER) drawHex(c, gridX[i], gridY[i], fillPaint);
        }
        fillPaint.setColor(COLOR_FORBIDDEN);
        for (int i = 0; i < TILE_COUNT; i++) {
            if (tileTerrain[i] == TERRAIN_FORBIDDEN) drawHex(c, gridX[i], gridY[i], fillPaint);
        }

        // 六边形填充：归属/建筑组（仅普通地形）
        for (int k = NEUTRAL; k <= BASE; k++) {
            fillPaint.setColor(kindColors[k]);
            for (int i = 0; i < TILE_COUNT; i++) {
                if (tileTerrain[i] == TERRAIN_NORMAL && tileKind[i] == k) {
                    drawHex(c, gridX[i], gridY[i], fillPaint);
                }
            }
        }

        // 网格描边
        strokePaint.setColor(AppPalette.OUTLINE);
        strokePaint.setStrokeWidth(2f);
        for (int i = 0; i < TILE_COUNT; i++) {
            drawHex(c, gridX[i], gridY[i], strokePaint);
        }

        // 光标
        int cidx = cursorIdx();
        strokePaint.setColor(AppPalette.PRIMARY);
        strokePaint.setStrokeWidth(4f);
        drawHex(c, gridX[cidx], gridY[cidx], strokePaint);

        // 选中塔时画射程圈
        int cursorKind = tileKind[cidx];
        if (isTowerKind(cursorKind)) {
            float rangePx = towerRangeTiles(cursorKind, tileLevel[cidx]) * hspace;
            strokePaint.setColor(COLOR_RANGE);
            strokePaint.setStrokeWidth(2f);
            c.drawCircle(gridX[cidx], gridY[cidx], rangePx, strokePaint);
        }

        // 地形文字
        textPaint.setTextSize(24f);
        textPaint.setColor(AppPalette.TEXT_SECONDARY);
        for (int i = 0; i < TILE_COUNT; i++) {
            int t = tileTerrain[i];
            if (t == TERRAIN_MOUNTAIN) {
                c.drawText(LABEL_MOUNTAIN, gridX[i], gridY[i] + 9f, textPaint);
            } else if (t == TERRAIN_WATER) {
                c.drawText(LABEL_WATER, gridX[i], gridY[i] + 9f, textPaint);
            } else if (t == TERRAIN_FORBIDDEN && !entryMask[i]) {
                c.drawText(LABEL_FORBIDDEN, gridX[i], gridY[i] + 9f, textPaint);
            }
        }

        // 入口文字
        textPaint.setColor(AppPalette.ACCENT);
        for (int i = 0; i < TILE_COUNT; i++) {
            if (entryMask[i]) {
                c.drawText(LABEL_ENTRY, gridX[i], gridY[i] + 9f, textPaint);
            }
        }

        // 建筑文字
        textPaint.setTextSize(30f);
        textPaint.setColor(AppPalette.TEXT_PRIMARY);
        for (int i = 0; i < TILE_COUNT; i++) {
            int k = tileKind[i];
            if (k == BASE) {
                c.drawText(LABEL_BASE, gridX[i], gridY[i] + 10f, textPaint);
            } else if (isBuildingKind(k)) {
                c.drawText(levelLabel(k, tileLevel[i]), gridX[i], gridY[i] + 10f, textPaint);
            }
        }

        // 建筑/防御塔血条（背景 + 按耐久比例着色）
        for (int i = 0; i < TILE_COUNT; i++) {
            if (!isBuildingKind(tileKind[i])) continue;
            tmpRect.set(gridX[i] - 26f, gridY[i] + 20f, gridX[i] + 26f, gridY[i] + 27f);
            fillPaint.setColor(COLOR_BUILDING_HP_BACK);
            c.drawRect(tmpRect, fillPaint);

            float ratio = tileMaxHp[i] > 0f ? tileHp[i] / tileMaxHp[i] : 0f;
            if (ratio < 0f) ratio = 0f;
            if (ratio > 1f) ratio = 1f;
            if (ratio > 0f) {
                fillPaint.setColor(ratio > 0.6f ? AppPalette.SUCCESS
                        : (ratio > 0.3f ? COLOR_HP_WARN : AppPalette.ERROR));
                tmpRect.set(gridX[i] - 26f, gridY[i] + 20f,
                        gridX[i] - 26f + 52f * ratio, gridY[i] + 27f);
                c.drawRect(tmpRect, fillPaint);
            }
        }

        // 光标在可扩张格上显示“扩”和价格
        if (cursorKind == NEUTRAL && tileTerrain[cidx] == TERRAIN_NORMAL) {
            textPaint.setColor(AppPalette.ACCENT);
            textPaint.setTextSize(28f);
            c.drawText(LABEL_EXPAND, gridX[cidx], gridY[cidx] + 8f, textPaint);
            textPaint.setTextSize(16f);
            c.drawText(expandCostText, gridX[cidx], gridY[cidx] + 32f, textPaint);
        }

        // 攻击线
        strokePaint.setColor(AppPalette.ACCENT);
        strokePaint.setStrokeWidth(3f);
        for (int i = 0; i < MAX_EFFECTS; i++) {
            if (eTtl[i] > 0f) {
                c.drawLine(eX1[i], eY1[i], eX2[i], eY2[i], strokePaint);
            }
        }

        // 怪物
        for (int kind = 0; kind <= 2; kind++) {
            if (kind == 0) fillPaint.setColor(AppPalette.ERROR);
            else if (kind == 1) fillPaint.setColor(COLOR_ELITE);
            else fillPaint.setColor(COLOR_BOSS);

            float r = MONSTER_RADIUS[kind];
            for (int i = 0; i < MAX_MONSTERS; i++) {
                if (mAlive[i] && mKind[i] == kind) {
                    c.drawCircle(mx[i], my[i], r, fillPaint);
                }
            }
        }

        // 血条背景
        fillPaint.setColor(COLOR_HP_BACK);
        for (int i = 0; i < MAX_MONSTERS; i++) {
            if (!mAlive[i]) continue;
            tmpRect.set(mx[i] - 12f, my[i] - 20f, mx[i] + 12f, my[i] - 16f);
            c.drawRect(tmpRect, fillPaint);
        }

        // 血条前景
        fillPaint.setColor(AppPalette.SUCCESS);
        for (int i = 0; i < MAX_MONSTERS; i++) {
            if (!mAlive[i]) continue;
            float ratio = mMaxHp[i] > 0f ? mHp[i] / mMaxHp[i] : 0f;
            if (ratio < 0f) ratio = 0f;
            if (ratio > 1f) ratio = 1f;
            float w = 24f * ratio;
            tmpRect.set(mx[i] - 12f, my[i] - 20f, mx[i] - 12f + w, my[i] - 16f);
            c.drawRect(tmpRect, fillPaint);
        }

        // 九宫格面板
        if (panelOpen) {
            drawPanel(c);
        }

        // 操作提示已改为进入游戏时宿主 toast 弹一次；这里只保留瞬时事件反馈
        if (hintTimer > 0f && !panelOpen && !gameOver) {
            textPaint.setTextSize(24f);
            textPaint.setColor(AppPalette.ACCENT);
            c.drawText(hintText, 640f, 684f, textPaint);
        }

        // 结算
        if (gameOver) {
            fillPaint.setColor(AppPalette.SCRIM);
            c.drawRect(0f, 0f, 1280f, 720f, fillPaint);

            textPaint.setTextSize(48f);
            textPaint.setColor(victory ? AppPalette.SUCCESS : AppPalette.ERROR);
            c.drawText(victory ? "通关" : "城破", 640f, 320f, textPaint);

            textPaint.setTextSize(28f);
            textPaint.setColor(AppPalette.TEXT_PRIMARY);
            c.drawText(scoreText, 640f, 378f, textPaint);

            textPaint.setTextSize(24f);
            textPaint.setColor(AppPalette.TEXT_SECONDARY);
            c.drawText("按 OK 重开", 640f, 430f, textPaint);
        }
    }

    private String levelLabel(int kind, int level) {
        int i = level - 1;
        if (i < 0) i = 0;
        if (i > 2) i = 2;
        switch (kind) {
            case FARM: return LABELS_FARM[i];
            case MINE: return LABELS_MINE[i];
            case ARCHER: return LABELS_ARCHER[i];
            case BLADE: return LABELS_BLADE[i];
            case SHIELD: return LABELS_SHIELD[i];
            default: return "";
        }
    }

    private void drawPanel(Canvas c) {
        // 面板底
        fillPaint.setColor(AppPalette.SURFACE_ELEVATED);
        tmpRect.set(PANEL_X, PANEL_Y, PANEL_X + PANEL_W, PANEL_Y + PANEL_H);
        c.drawRoundRect(tmpRect, 16f, 16f, fillPaint);

        strokePaint.setColor(AppPalette.OUTLINE);
        strokePaint.setStrokeWidth(2f);
        c.drawRoundRect(tmpRect, 16f, 16f, strokePaint);

        // 标题
        textPaint.setTextSize(28f);
        textPaint.setColor(AppPalette.ACCENT);
        c.drawText(panelTitle, PANEL_X + PANEL_W * 0.5f, PANEL_Y + 38f, textPaint);

        // 建筑模式在右上角显示当前耐久
        if (panelMode == PANEL_MODE_BUILDING && tileMaxHp[panelTargetIdx] > 0f) {
            textPaint.setTextSize(18f);
            textPaint.setColor(AppPalette.SUCCESS);
            textPaint.setTextAlign(Paint.Align.RIGHT);
            c.drawText("耐久 " + Math.max(0, (int) tileHp[panelTargetIdx])
                    + "/" + (int) tileMaxHp[panelTargetIdx],
                    PANEL_X + PANEL_W - 28f, PANEL_Y + 38f, textPaint);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(28f);
            textPaint.setColor(AppPalette.ACCENT);
        }

        // 说明
        hudPaint.setTextSize(18f);
        hudPaint.setColor(AppPalette.TEXT_SECONDARY);
        c.drawText(panelDesc1, PANEL_X + 28f, PANEL_Y + 70f, hudPaint);
        c.drawText(panelDesc2, PANEL_X + 28f, PANEL_Y + 96f, hudPaint);

        // 可用非焦点格背景
        fillPaint.setColor(COLOR_PANEL_CELL);
        for (int cell = 0; cell < PANEL_CELLS; cell++) {
            if (cell == PANEL_REPAIR) continue;
            if (cellEnabled[cell] && cell != panelFocus) {
                drawCellBg(c, cell);
            }
        }

        // 禁用格背景
        fillPaint.setColor(COLOR_PANEL_DISABLED);
        for (int cell = 0; cell < PANEL_CELLS; cell++) {
            if (cell == PANEL_REPAIR) continue;
            if (!cellEnabled[cell]) {
                drawCellBg(c, cell);
            }
        }

        // 焦点格背景
        fillPaint.setColor(AppPalette.PRIMARY);
        drawCellBg(c, panelFocus);

        // 禁用格文字
        textPaint.setColor(AppPalette.TEXT_MUTED);
        textPaint.setTextSize(32f);
        for (int cell = 0; cell < PANEL_CELLS; cell++) {
            if (cell == PANEL_REPAIR || cellEnabled[cell]) continue;
            drawCellLabel(c, cell, PANEL_LABELS[cell]);
        }
        textPaint.setTextSize(16f);
        for (int cell = 0; cell < PANEL_CELLS; cell++) {
            if (cell == PANEL_REPAIR || cellEnabled[cell]) continue;
            drawCellSub(c, cell, panelSubs[cell]);
        }

        // 可用非焦点格文字
        textPaint.setColor(AppPalette.TEXT_PRIMARY);
        textPaint.setTextSize(32f);
        for (int cell = 0; cell < PANEL_CELLS; cell++) {
            if (cell == PANEL_REPAIR || !cellEnabled[cell] || cell == panelFocus) continue;
            drawCellLabel(c, cell, PANEL_LABELS[cell]);
        }
        textPaint.setTextSize(16f);
        for (int cell = 0; cell < PANEL_CELLS; cell++) {
            if (cell == PANEL_REPAIR || !cellEnabled[cell] || cell == panelFocus) continue;
            drawCellSub(c, cell, panelSubs[cell]);
        }

        // 焦点格文字
        textPaint.setColor(AppPalette.BACKGROUND);
        textPaint.setTextSize(32f);
        drawCellLabel(c, panelFocus, PANEL_LABELS[panelFocus]);
        textPaint.setTextSize(16f);
        drawCellSub(c, panelFocus, panelSubs[panelFocus]);
    }

    private void drawCellBg(Canvas c, int cell) {
        int col = cell % 3;
        int row = cell / 3;
        float x = GRID_X0 + col * (CELL_W + CELL_GAP);
        float y = GRID_Y0 + row * (CELL_H + CELL_GAP);
        tmpRect.set(x, y, x + CELL_W, y + CELL_H);
        c.drawRoundRect(tmpRect, 10f, 10f, fillPaint);
    }

    private void drawCellLabel(Canvas c, int cell, String label) {
        if (label == null || label.length() == 0) return;
        int col = cell % 3;
        int row = cell / 3;
        float cx = GRID_X0 + col * (CELL_W + CELL_GAP) + CELL_W * 0.5f;
        float cy = GRID_Y0 + row * (CELL_H + CELL_GAP) + 52f;
        c.drawText(label, cx, cy, textPaint);
    }

    private void drawCellSub(Canvas c, int cell, String sub) {
        if (sub == null || sub.length() == 0) return;
        int col = cell % 3;
        int row = cell / 3;
        float cx = GRID_X0 + col * (CELL_W + CELL_GAP) + CELL_W * 0.5f;
        float cy = GRID_Y0 + row * (CELL_H + CELL_GAP) + 78f;
        c.drawText(sub, cx, cy, textPaint);
    }

    private void drawHex(Canvas c, float cx, float cy, Paint p) {
        hexPath.reset();
        hexPath.moveTo(cx + hexDx[0], cy + hexDy[0]);
        for (int i = 1; i < 6; i++) {
            hexPath.lineTo(cx + hexDx[i], cy + hexDy[i]);
        }
        hexPath.close();
        c.drawPath(hexPath, p);
    }
}