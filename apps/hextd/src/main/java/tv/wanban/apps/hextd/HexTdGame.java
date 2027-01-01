package tv.wanban.apps.hextd;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import java.util.Random;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.InputActions;

public final class HexTdGame {
    // ===== 棋盘 =====
    private static final int COLS = 14;
    private static final int ROWS = 8;
    private static final int TILE_COUNT = COLS * ROWS;
    private static final int TOTAL_WAVES = 15;
    private static final int MAX_LEVEL = 3;

    /** 设计稿 1920×1080 → 游戏画布 1280×720 的换算系数。 */
    private static final float U = 2f / 3f;
    private static final float HEX_R = 68f * U;

    // ===== 主将（每局随机一个强化主题） =====
    private static final int GENERAL_BLADE = 0;
    private static final int GENERAL_ARCHER = 1;
    private static final int GENERAL_SHIELD = 2;
    private static final float GENERAL_BLADE_DMG = 1.30f;
    private static final float GENERAL_BLADE_COST = 0.85f;
    private static final float GENERAL_ARCHER_RANGE = 0.5f;
    private static final float GENERAL_SHIELD_HP = 1.50f;
    private static final int GENERAL_SHIELD_GOLD = 20;
    private static final String[] GENERAL_HUD = {
            "将·刀 刀+30% 价-15%",
            "将·弓 射程+0.5格",
            "将·盾 耐久+50% 金+20"
    };
    private static final String[] GENERAL_RESULT = { "刀将", "弓将", "盾将" };
    private static final String[] GENERAL_INTEL = {
            "刀伤 +30% · 刀造价 -15%",
            "弓射程 +0.5 格",
            "盾耐久 +50% · 初始金 +20"
    };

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
    private static final int TERRAIN_WATER = 2;      // 水：不可建、陆军不可渡、水军可渡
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

    // ===== 布局（画布坐标，按设计稿 ×2/3） =====
    private static final float HUD_H = 96f * U;
    private static final float PANEL_X = 1300f * U;
    private static final float PANEL_Y = 176f * U;
    private static final float PANEL_W = 580f * U;
    private static final float PANEL_H = 696f * U;
    private static final float CELL_W = 168f * U;
    private static final float CELL_H = 112f * U;
    private static final float CELL_GAP = 12f * U;
    private static final float GRID_X0 = PANEL_X + 26f * U;
    private static final float GRID_Y0 = PANEL_Y + 270f * U;

    // ===== 数值（难度与节奏） =====
    private static final int START_GOLD = 240;
    private static final int START_ORE = 10;
    private static final int START_BASE_HP = 100;
    private static final float FARM_INTERVAL = 1.5f;
    private static final float MINE_INTERVAL = 2.0f;

    // ===== 怪物/特效容量 =====
    private static final int MAX_MONSTERS = 48;
    private static final int MAX_EFFECTS = 32;
    private static final float STEP = 1f / 60f;
    private static final int INF = 9999;
    private static final float[] MONSTER_RADIUS = { 12.8f, 15.2f, 18.6f };

    // ===== 调色板（玄铜沙盘） =====
    private static final int BG_TOP = 0xFF191511;
    private static final int BG_BOTTOM = 0xFF0B0A08;
    private static final int HUD_BG = 0xFF17140F;
    private static final int HUD_LINE = 0xFF3A2F1E;
    private static final int BRASS = 0xFFC9A257;
    private static final int BRASS_HI = 0xFFF2D08A;
    private static final int BRASS_DIM = 0xFF8C774D;
    private static final int BRASS_SOFT = 0xFFE8C173;
    private static final int TEXT = 0xFFEFE6D2;
    private static final int TEXT_SUB = 0xFFB3A88F;
    private static final int TEXT_MUTED = 0xFF7A6F5B;
    private static final int TEXT_FAINT = 0xFF6E6452;
    private static final int CRIMSON = 0xFFC9483B;
    private static final int CRIMSON_SOFT = 0xFFE0705F;
    private static final int JADE = 0xFF5FA684;
    private static final int AMBER = 0xFFE8A33C;
    private static final int VIOLET = 0xFF9A63C9;
    private static final int VIOLET_HI = 0xFFD5B4F2;
    private static final int WATER_UNIT = 0xFF5CA8DC;
    private static final int WATER_UNIT_HI = 0xFFB8E4FF;
    private static final int HP_LOW = 0xFFD9584A;

    private static final int T_NEUTRAL_FILL = 0xFF1D1A15, T_NEUTRAL_ST = 0xFF2A2419;
    private static final int T_OWNED_FILL = 0xFF1C2B28, T_OWNED_ST = 0xFF3D675C;
    private static final int T_FARM_FILL = 0xFF36432A, T_FARM_ST = 0xFF74884A, T_FARM_TXT = 0xFFE6EDD0;
    private static final int T_MINE_FILL = 0xFF44341F, T_MINE_ST = 0xFF9C7242, T_MINE_TXT = 0xFFF2DEC1;
    private static final int T_ARCHER_FILL = 0xFF1F3748, T_ARCHER_ST = 0xFF5687A8, T_ARCHER_TXT = 0xFFDCEBF6;
    private static final int T_BLADE_FILL = 0xFF4A2722, T_BLADE_ST = 0xFFA55247, T_BLADE_TXT = 0xFFF8DFD9;
    private static final int T_SHIELD_FILL = 0xFF383D42, T_SHIELD_ST = 0xFF8B959D, T_SHIELD_TXT = 0xFFEEF1F3;
    private static final int T_BASE_FILL = 0xFF5E481C, T_BASE_ST = 0xFFF2D08A, T_BASE_TXT = 0xFFFFF4DC;
    private static final int T_MTN_FILL = 0xFF2B2720, T_MTN_ST = 0xFF3A3328, T_MTN_TXT = 0xFF8A806C;
    private static final int T_WATER_FILL = 0xFF152E39, T_WATER_ST = 0xFF2A4E5E, T_WATER_TXT = 0xFF6FA3B8;
    private static final int T_FORBID_FILL = 0xFF332D21, T_FORBID_ST = 0xFF4A3F2B, T_FORBID_TXT = 0xFF97885F;
    private static final int T_ENTRY_FILL = 0xFF341E1A, T_ENTRY_ST = 0xFFC9483B, T_ENTRY_TXT = 0xFFF49A82;

    private static final int CELL_FARM_FILL = 0xFF232A19, CELL_FARM_ST = 0xFF44532B;
    private static final int CELL_MINE_FILL = 0xFF261E13, CELL_MINE_ST = 0xFF6B4D2A;
    private static final int CELL_ARCHER_FILL = 0xFF17242F, CELL_ARCHER_ST = 0xFF3B6482;
    private static final int CELL_SHIELD_FILL = 0xFF1D2125, CELL_SHIELD_ST = 0xFF48515B;
    private static final int CELL_BLADE_FILL = 0xFF291715, CELL_BLADE_ST = 0xFF753A31;
    private static final int CELL_ACTION_FILL = 0xFF221C14, CELL_ACTION_ST = 0xFF3A3021;

    // ===== 文案 =====
    private static final String[] PANEL_LABELS = {
            "田", "弓", "矿",
            "盾", "取消", "刀",
            "修复", "升级", "拆除"
    };
    private static final String[] LABELS_FARM = { "田1", "田2", "田3" };
    private static final String[] LABELS_MINE = { "矿1", "矿2", "矿3" };
    private static final String[] LABELS_ARCHER = { "弓1", "弓2", "弓3" };
    private static final String[] LABELS_BLADE = { "刀1", "刀2", "刀3" };
    private static final String[] LABELS_SHIELD = { "盾1", "盾2", "盾3" };
    private static final String[] CN_DIGITS = { "零", "一", "二", "三", "四", "五", "六", "七", "八", "九" };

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
    private static final String HINT_WATER_INCOMING = "水军来袭 · 可渡水";

    private static final int[] ND_R = { 0, 0, -1, -1, 1, 1 };
    private static final int[] ND_C_EVEN = { 1, -1, 0, -1, 0, -1 };
    private static final int[] ND_C_ODD = { 1, -1, 1, 0, 1, 0 };

    private final AppContext ctx;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gradPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint.FontMetrics fm = new Paint.FontMetrics();
    private final Path hexPath = new Path();
    private final Path diaPath = new Path();
    private final RectF tmpRect = new RectF();
    private final Random random = new Random();

    private final Typeface tfSerif = Typeface.create("serif", Typeface.BOLD);
    private final Typeface tfSansBold = Typeface.create("sans-serif", Typeface.BOLD);
    private final Typeface tfSans = Typeface.create("sans-serif", Typeface.NORMAL);

    private final LinearGradient bgShader;
    private final RadialGradient glowShader;
    private final LinearGradient focusShader;
    private final LinearGradient btnShader;
    private final DashPathEffect dashCursor;
    private final DashPathEffect dashRange;
    private final DashPathEffect dashEmpty;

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

    private final int[] distLand = new int[TILE_COUNT];
    private final int[] distWater = new int[TILE_COUNT];
    private final int[] bfsQueue = new int[TILE_COUNT];

    private final float[] gridX = new float[TILE_COUNT];
    private final float[] gridY = new float[TILE_COUNT];
    private final float[] ux = new float[6];
    private final float[] uy = new float[6];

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
    private final boolean[] mIsWater = new boolean[MAX_MONSTERS];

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
    private int general;
    private boolean waveWaterAnnounced;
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
    private boolean newRecord;
    private boolean hintDanger;

    // ===== 面板状态 =====
    private boolean panelOpen;
    private int panelMode = PANEL_MODE_NONE;
    private int panelTargetIdx;
    private int panelFocus;
    private boolean panelDirty;
    private final boolean[] cellEnabled = new boolean[PANEL_CELLS];
    private final String[] panelSubs = new String[PANEL_CELLS];
    private String panelTitle = "建造";
    private String panelTag = "军令 · 建造";
    private String panelHeaderVal = "";
    private float panelHpRatio;
    private String panelDesc1 = "";
    private String panelDesc2 = "";
    private String panelDesc3 = "";

    // ===== 缓存字符串（只在数据变化时刷新，渲染循环内不拼接字符串） =====
    private String goldText = "";
    private String oreText = "";
    private String waveText = "";
    private String hpText = "";
    private String expandCostText = "";
    private String scoreText = "";
    private String bestText = "";
    private String stageText = "";
    private String generalText = "";
    private String generalResultText = "";
    private String hintText = "";
    private String rangeTagText = "";
    private int rangeCacheIdx = -1;
    private int rangeCacheKind = -1;
    private int rangeCacheLevel = -1;

    private String resultEyebrow = "";
    private String resultSub = "";
    private String resultStat1 = "";
    private String resultStat2 = "";
    private String resultStat3 = "";
    private String resultBestLine = "";
    private String resultBtnLabel = "再战一局";

    public HexTdGame(AppContext ctx) {
        this.ctx = ctx;

        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        gradPaint.setStyle(Paint.Style.FILL);
        textPaint.setStyle(Paint.Style.FILL);
        textPaint.setAntiAlias(true);

        bgShader = new LinearGradient(0f, 0f, 0f, 720f, BG_TOP, BG_BOTTOM, Shader.TileMode.CLAMP);
        glowShader = new RadialGradient(640f, 560f * U, 780f * U, 0x8C241D12, 0x00241D12, Shader.TileMode.CLAMP);
        focusShader = new LinearGradient(0f, 0f, 0f, CELL_H, 0xFFF9DF9C, 0xFFD6AB5F, Shader.TileMode.CLAMP);
        btnShader = new LinearGradient(0f, 0f, 0f, 72f * U, 0xFFF9DE9A, 0xFFD6AB5F, Shader.TileMode.CLAMP);
        dashCursor = new DashPathEffect(new float[] { 8f * U, 6f * U }, 0f);
        dashRange = new DashPathEffect(new float[] { 14f * U, 10f * U }, 0f);
        dashEmpty = new DashPathEffect(new float[] { 6f * U, 6f * U }, 0f);

        hspace = (float) (Math.sqrt(3.0) * HEX_R);
        originX = (1280f - (COLS - 0.5f) * hspace) * 0.5f;
        originY = 200f * U;

        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                int idx = row * COLS + col;
                gridX[idx] = originX + col * hspace + ((row & 1) == 1 ? hspace * 0.5f : 0f);
                gridY[idx] = originY + row * 1.5f * HEX_R;
            }
        }
        for (int i = 0; i < 6; i++) {
            double angle = Math.toRadians(-90.0 + i * 60.0);
            ux[i] = (float) Math.cos(angle);
            uy[i] = (float) Math.sin(angle);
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

    // 每局随机地形：入口、山水位置都会变，且保证陆路/水路可达、入口邻水与足够可建空地
    private void generateTerrain() {
        for (int attempt = 0; attempt < 48; attempt++) {
            initRandomTerrain();
            computeDistFields();
            if (isMapPlayable()) return;
        }
        initClassicTerrain();
        computeDistFields();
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

        seedWaterChannel();
        placeObstacles(TERRAIN_MOUNTAIN, 6 + random.nextInt(4));
        placeObstacles(TERRAIN_WATER, 5 + random.nextInt(4));
    }

    /** 从随机入口附近朝基地方向种一条连贯水带，确保水军有真实分路而非换皮。 */
    private void seedWaterChannel() {
        int entry = entries[random.nextInt(3)];
        int nc = neighborCol(1, entry % COLS, random.nextInt(6));
        if (nc < 0 || nc >= COLS) return;
        int cur = idx(1, nc);
        if (!canPlaceObstacle(cur)) return;
        baseTerrain[cur] = TERRAIN_WATER;

        for (int step = 0; step < 4; step++) {
            int row = cur / COLS;
            int col = cur % COLS;
            int best = -1;
            int bestScore = -999;
            for (int d = 0; d < 6; d++) {
                int nr = row + ND_R[d];
                int ncc = neighborCol(row, col, d);
                if (nr < 1 || nr >= ROWS - 1 || ncc < 0 || ncc >= COLS) continue;
                int ni = idx(nr, ncc);
                if (!canPlaceObstacle(ni)) continue;
                int score = nr * 3 - Math.abs(ncc - COLS / 2) + random.nextInt(2);
                if (score > bestScore) {
                    bestScore = score;
                    best = ni;
                }
            }
            if (best < 0) break;
            baseTerrain[best] = TERRAIN_WATER;
            cur = best;
        }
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
            // 水优先成簇形成连贯水带，山保持偶发小簇
            boolean cluster = terrain == TERRAIN_WATER ? random.nextInt(3) != 0 : random.nextInt(3) == 0;
            if (cluster) {
                int tries = terrain == TERRAIN_WATER ? 2 : 1;
                for (int t = 0; t < tries; t++) {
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
    }

    private boolean isMapPlayable() {
        int normalTiles = 0;
        boolean entryNearWater = false;
        boolean waterShortcut = false;
        boolean realWaterRoute = false;
        for (int i = 0; i < TILE_COUNT; i++) {
            int t = baseTerrain[i];
            if (t == TERRAIN_MOUNTAIN) continue;
            if (distWater[i] == INF) return false;
            if (t != TERRAIN_WATER) {
                if (distLand[i] == INF) return false;
                if (t == TERRAIN_NORMAL) normalTiles++;
            } else if (distWater[i] < distLand[i]) {
                waterShortcut = true;
            }
        }
        for (int e = 0; e < 3; e++) {
            int entry = entries[e];
            if (distLand[entry] == INF || distWater[entry] == INF) return false;
            if (hasWaterNear(entry, 2)) entryNearWater = true;
            if (waterTilesOnRoute(entry) >= 3) realWaterRoute = true;
        }
        return normalTiles >= TILE_COUNT - 32 && entryNearWater && waterShortcut && realWaterRoute;
    }

    /** 追踪入口沿 distWater 的实际最短路径，统计经过的水格数。 */
    private int waterTilesOnRoute(int entry) {
        int cur = entry;
        int water = 0;
        for (int step = 0; step < TILE_COUNT && cur != baseIndex; step++) {
            if (baseTerrain[cur] == TERRAIN_WATER) water++;
            int next = chooseNextTile(cur, true);
            if (next < 0) break;
            cur = next;
        }
        return water;
    }

    private boolean hasWaterNear(int tile, int radius) {
        int row = tile / COLS;
        int col = tile % COLS;
        for (int dr = -radius; dr <= radius; dr++) {
            for (int dc = -radius; dc <= radius; dc++) {
                int nr = row + dr;
                int nc = col + dc;
                if (nr < 0 || nr >= ROWS || nc < 0 || nc >= COLS) continue;
                if (baseTerrain[idx(nr, nc)] == TERRAIN_WATER) return true;
            }
        }
        return false;
    }

    // 兜底地图：随机地形连续不合法时使用
    private void initClassicTerrain() {
        for (int i = 0; i < TILE_COUNT; i++) {
            baseTerrain[i] = TERRAIN_NORMAL;
            entryMask[i] = false;
        }

        // 山：不可通行、不可建
        setTerrain(2, 5, TERRAIN_MOUNTAIN);
        setTerrain(2, 6, TERRAIN_MOUNTAIN);
        setTerrain(3, 5, TERRAIN_MOUNTAIN);
        setTerrain(4, 9, TERRAIN_MOUNTAIN);
        setTerrain(4, 10, TERRAIN_MOUNTAIN);
        setTerrain(5, 10, TERRAIN_MOUNTAIN);

        // 水：不可建、陆军不可渡、水军可渡；左入口方向形成连贯水带作为捷径
        setTerrain(2, 2, TERRAIN_WATER);
        setTerrain(2, 3, TERRAIN_WATER);
        setTerrain(2, 4, TERRAIN_WATER);
        setTerrain(3, 4, TERRAIN_WATER);
        setTerrain(4, 4, TERRAIN_WATER);
        setTerrain(5, 4, TERRAIN_WATER);
        setTerrain(5, 5, TERRAIN_WATER);
        setTerrain(5, 6, TERRAIN_WATER);
        setTerrain(3, 12, TERRAIN_WATER);
        setTerrain(4, 12, TERRAIN_WATER);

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

    private void computeDistFields() {
        computeDistField(distLand, false);
        computeDistField(distWater, true);
    }

    /** 从帅旗反向 BFS：水军可渡水，陆军不可渡水；两者都不可穿山。 */
    private void computeDistField(int[] dist, boolean waterPassable) {
        for (int i = 0; i < TILE_COUNT; i++) {
            dist[i] = INF;
        }
        int head = 0;
        int tail = 0;
        dist[baseIndex] = 0;
        bfsQueue[tail++] = baseIndex;

        while (head < tail) {
            int cur = bfsQueue[head++];
            int row = cur / COLS;
            int col = cur % COLS;
            int curDist = dist[cur];

            for (int d = 0; d < 6; d++) {
                int nr = row + ND_R[d];
                int nc = neighborCol(row, col, d);
                if (nr < 0 || nr >= ROWS || nc < 0 || nc >= COLS) continue;
                int nb = nr * COLS + nc;
                int t = baseTerrain[nb];
                if (t == TERRAIN_MOUNTAIN) continue;
                if (!waterPassable && t == TERRAIN_WATER) continue;
                if (dist[nb] != INF) continue;
                dist[nb] = curDist + 1;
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
        int visits = 0;
        try { visits = Integer.parseInt(ctx.saveGet("visits")); } catch (NumberFormatException ignored) { }
        visits = Math.max(0, Math.min(Integer.MAX_VALUE - 1, visits)) + 1;
        ctx.savePut("visits", String.valueOf(visits));
        ctx.toast("第" + visits + "次出阵 · 方向键移动 · OK 扩张/建造/升级 · 返回暂停");
    }


    private void reset(long now) {
        // 仅每局开始/重开时定种子，地形与主将完全由 now 决定，热路径零分配
        random.setSeed(now);
        general = random.nextInt(3);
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
            mIsWater[i] = false;
            mSlow[i] = 0f;
            mSlowMul[i] = 0.55f;
        }
        for (int i = 0; i < MAX_EFFECTS; i++) {
            eTtl[i] = 0f;
        }

        gold = START_GOLD + (general == GENERAL_SHIELD ? GENERAL_SHIELD_GOLD : 0);
        ore = START_ORE;
        ownedCount = 1;
        expandCost = 80 + ownedCount * 12;
        baseHp = START_BASE_HP;
        wave = 1;
        waveTotal = waveTotalCount(1);
        waveRemaining = waveTotal;
        aliveMonsters = 0;
        kills = 0;
        spawnTimer = 1.0f;
        waveBreak = 0f;
        waveWaterAnnounced = false;

        cursorCol = COLS / 2;
        cursorRow = ROWS - 2;

        panelOpen = false;
        panelMode = PANEL_MODE_NONE;
        panelTargetIdx = 0;
        panelFocus = 0;
        panelDirty = false;
        panelDesc1 = "";
        panelDesc2 = "";
        panelDesc3 = "";

        hintText = "";
        hintTimer = 0f;
        hintDanger = false;
        acc = 0f;
        lastFrame = now;
        rangeCacheIdx = -1;
        rangeCacheKind = -1;
        rangeCacheLevel = -1;

        gameOver = false;
        victory = false;
        scoreSubmitted = false;
        resetRequested = false;
        newRecord = false;
        resultBestLine = "";
        hudDirty = true;

        bestScore = ctx.bestScore();
        refreshHud();
    }

    private int currentScore() {
        return kills * 10 + wave * 50 + (victory ? 1000 : 0);
    }

    private static String formatNum(int v) {
        if (v < 0) return "-" + formatNum(-v);
        if (v < 1000) return String.valueOf(v);
        String s = String.valueOf(v);
        StringBuilder sb = new StringBuilder(s.length() + 3);
        int n = s.length();
        for (int i = 0; i < n; i++) {
            if (i > 0 && (n - i) % 3 == 0) sb.append(',');
            sb.append(s.charAt(i));
        }
        return sb.toString();
    }

    private static String chineseNum(int n) {
        if (n <= 0) return CN_DIGITS[0];
        if (n < 10) return CN_DIGITS[n];
        if (n == 10) return "十";
        if (n < 20) return "十" + CN_DIGITS[n - 10];
        int tens = n / 10;
        int ones = n % 10;
        return CN_DIGITS[tens] + "十" + (ones == 0 ? "" : CN_DIGITS[ones]);
    }

    private void refreshHud() {
        goldText = String.valueOf(gold);
        oreText = String.valueOf(ore);
        waveText = String.valueOf(wave);
        hpText = baseHp + " / " + START_BASE_HP;
        scoreText = formatNum(currentScore());
        bestText = bestScore > 0 ? formatNum(bestScore) : "—";
        stageText = "北境沙盘 · 第" + chineseNum(wave) + "阵";
        generalText = GENERAL_HUD[general];
        generalResultText = GENERAL_RESULT[general];
        expandCostText = String.valueOf(expandCost);
        hudDirty = false;
    }

    private void hint(String s) {
        hintText = s;
        hintTimer = 1.6f;
        hintDanger = s == HINT_NO_GOLD || s == HINT_NO_RES || s == HINT_NO_BUILD
                || s == HINT_NEED_ADJ || s == HINT_MONSTER || s == HINT_MAX_LV
                || s == HINT_BUILDING_LOST || s == HINT_WATER_INCOMING;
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

    private boolean isGeneralTower(int kind) {
        return (general == GENERAL_BLADE && kind == BLADE)
                || (general == GENERAL_ARCHER && kind == ARCHER)
                || (general == GENERAL_SHIELD && kind == SHIELD);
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
            panelSubs[i] = "—";
        }
        panelSubs[PANEL_FARM] = buildCost(FARM) + " 金";
        panelSubs[PANEL_MINE] = buildCost(MINE) + " 金";
        panelSubs[PANEL_SHIELD] = buildCost(SHIELD) + " 金" + (general == GENERAL_SHIELD ? "·将" : "");
        panelSubs[PANEL_BLADE] = buildCost(BLADE) + " 金" + (general == GENERAL_BLADE ? "·将" : "");
        panelSubs[PANEL_ARCHER] = buildCost(ARCHER) + " 金" + (general == GENERAL_ARCHER ? "·将" : "");
        panelSubs[PANEL_CANCEL] = "关闭";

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
            int kind = tileKind[targetIdx];
            int level = tileLevel[targetIdx];
            cellEnabled[PANEL_CANCEL] = true;
            cellEnabled[PANEL_DEMOLISH] = true;
            panelSubs[PANEL_DEMOLISH] = "返还 " + demolishRefund(kind, level) + " 金";
            if (level < MAX_LEVEL) {
                cellEnabled[PANEL_UPGRADE] = true;
                panelSubs[PANEL_UPGRADE] = upgradeGold(level) + " 金 · " + upgradeOre(level) + " 铁";
            }
            if (tileHp[targetIdx] < tileMaxHp[targetIdx] - 0.5f) {
                cellEnabled[PANEL_REPAIR] = true;
                panelSubs[PANEL_REPAIR] = repairCost(targetIdx) + " 金";
            }
            panelTitle = "建筑操作";
        }
        panelTag = "军令 · " + panelTitle;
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

        // 先沿按键方向直线寻找下一个可用格
        int c = col + dx;
        int r = row + dy;
        while (c >= 0 && c <= 2 && r >= 0 && r <= 2) {
            int cell = r * 3 + c;
            if (cellEnabled[cell]) {
                panelFocus = cell;
                panelDirty = true;
                return;
            }
            c += dx;
            r += dy;
        }

        // 该方向走到头仍没有可用项：按阅读顺序循环到下一个 / 上一个可用格，
        // 保证面板里每个可用选项（例如满级时的「拆除」）都能用任意方向键切到。
        int step = dx != 0 ? (dx > 0 ? 1 : -1) : (dy > 0 ? 1 : -1);
        int cell = panelFocus;
        for (int k = 1; k <= PANEL_CELLS; k++) {
            cell = (cell + step + PANEL_CELLS) % PANEL_CELLS;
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
            case BLADE: return general == GENERAL_BLADE ? Math.round(60 * GENERAL_BLADE_COST) : 60;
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
        if (level >= MAX_LEVEL) {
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
            case SHIELD: return (150f + (level - 1) * 60f)
                    * (general == GENERAL_SHIELD ? GENERAL_SHIELD_HP : 1f);
            default: return 0f;
        }
    }

    private int farmYield(int level) {
        return 5 + (level - 1) * 2;
    }

    private int mineYield(int level) {
        return 3 + (level - 1) * 2;
    }

    private float towerRangeTiles(int kind, int level) {
        if (kind == ARCHER) return 2.0f + (level - 1) * 0.5f
                + (general == GENERAL_ARCHER ? GENERAL_ARCHER_RANGE : 0f);
        return 1.0f + (level - 1) * 0.2f;
    }

    private float towerDamage(int kind, int level) {
        if (kind == ARCHER) return 16f + (level - 1) * 7f;
        if (kind == BLADE) return (34f + (level - 1) * 15f)
                * (general == GENERAL_BLADE ? GENERAL_BLADE_DMG : 1f);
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
            if (hintTimer > 0f) hintTimer = Math.max(0f, hintTimer - dt);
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
        } else if (hintTimer > 0f) {
            hintTimer = Math.max(0f, hintTimer - dt);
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
                if (tileTimer[i] >= FARM_INTERVAL) {
                    tileTimer[i] -= FARM_INTERVAL;
                    gold += farmYield(tileLevel[i]);
                    hudDirty = true;
                }
            } else if (kind == MINE) {
                tileTimer[i] += dt;
                if (tileTimer[i] >= MINE_INTERVAL) {
                    tileTimer[i] -= MINE_INTERVAL;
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
            newRecord = sc > bestScore;
            ctx.submitScore(sc);
            if (sc > bestScore) bestScore = sc;
            scoreSubmitted = true;
            refreshResult();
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
        if (mIsWater[i]) {
            speed *= (tileTerrain[tile] == TERRAIN_WATER) ? 1.15f : 0.85f;
        }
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

            mNextTile[i] = chooseNextTile(next, mIsWater[i]);
        } else {
            mx[i] += dx / dist * step;
            my[i] += dy / dist * step;
        }
    }

    private int chooseNextTile(int tile, boolean isWater) {
        if (tile == baseIndex) return -1;
        int[] dist = isWater ? distWater : distLand;
        int curDist = dist[tile];
        int best = -1;
        int bestDist = curDist;

        int row = tile / COLS;
        int col = tile % COLS;

        for (int d = 0; d < 6; d++) {
            int nr = row + ND_R[d];
            int nc = neighborCol(row, col, d);
            if (nr < 0 || nr >= ROWS || nc < 0 || nc >= COLS) continue;
            int nb = nr * COLS + nc;
            int t = baseTerrain[nb];
            if (t == TERRAIN_MOUNTAIN) continue;
            if (!isWater && t == TERRAIN_WATER) continue;
            int nd = dist[nb];
            if (nd < bestDist) {
                bestDist = nd;
                best = nb;
            }
        }
        return best;
    }

    private float monsterAttackDps(int i) {
        float dps = 12f + wave * 1.8f;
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
        int c = 5 + w / 2;
        if (c > 14) c = 14;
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
                } else if (wave >= 8 && index > 0 && index % 4 == 3) {
                    kind = 1;
                }

                // 第 3 波起混入水军，Boss 固定走陆路；水军约占 25%~35%
                boolean isWater = wave >= 3 && kind != 2
                        && (index % 4 == 2 || (wave >= 7 && index % 5 == 4));
                if (spawnMonster(kind, isWater)) {
                    waveRemaining--;
                    spawnTimer = Math.max(0.5f, 1.7f - wave * 0.08f);
                    if (isWater && !waveWaterAnnounced) {
                        waveWaterAnnounced = true;
                        hint(HINT_WATER_INCOMING);
                    }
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
                waveWaterAnnounced = false;
                hudDirty = true;
            }
        }
    }

    private boolean spawnMonster(int kind, boolean isWater) {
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

        float hp = 40f + wave * 20f + wave * wave * 1.5f;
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
        if (isWater) {
            hp *= 0.82f;
            reward = Math.max(6, reward - 1);
        }

        if (speed < 16f) speed = 16f;
        if (speed > 55f) speed = 55f;

        mHp[slot] = hp;
        mMaxHp[slot] = hp;
        mSpeed[slot] = speed;
        mReward[slot] = reward;
        mKind[slot] = kind;
        mIsWater[slot] = isWater;
        mSlow[slot] = 0f;
        mSlowMul[slot] = 0.55f;

        mTile[slot] = entryIdx;
        mNextTile[slot] = chooseNextTile(entryIdx, isWater);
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
        return num2(v) + " 格";
    }

    private String buildingName(int kind) {
        switch (kind) {
            case FARM: return "农田";
            case MINE: return "矿场";
            case ARCHER: return "弓塔";
            case BLADE: return "刀塔";
            case SHIELD: return "盾塔";
            default: return "";
        }
    }

    private String buildingStatsDesc(int kind, int level) {
        if (kind == FARM) {
            return "产金 +" + farmYield(level) + " / " + num2(FARM_INTERVAL) + " 秒";
        }
        if (kind == MINE) {
            return "产铁 +" + mineYield(level) + " / 2.0 秒";
        }
        if (kind == ARCHER || kind == BLADE) {
            return "射程 " + rangeText(towerRangeTiles(kind, level))
                    + " · 伤害 " + (int) towerDamage(kind, level)
                    + " · 间隔 " + num2(towerCooldown(kind, level)) + " 秒";
        }
        if (kind == SHIELD) {
            int slowPct = (int) ((1f - towerSlowMul(kind, level)) * 100f);
            return "射程 " + rangeText(towerRangeTiles(kind, level))
                    + " · 伤害 " + (int) towerDamage(kind, level)
                    + " · 间隔 " + num2(towerCooldown(kind, level)) + " 秒 · 减速 " + slowPct + "%";
        }
        return "";
    }

    private void refreshPanelDesc() {
        panelDirty = false;
        int idx = panelTargetIdx;

        if (panelMode == PANEL_MODE_BUILD) {
            panelHeaderVal = "己方空地 · " + (char) ('A' + idx % COLS) + (idx / COLS + 1);
            panelHpRatio = 0f;
            if (panelFocus == PANEL_CANCEL) {
                panelDesc1 = "取消";
                panelDesc2 = "关闭面板，返回地图";
                panelDesc3 = "";
                return;
            }
            int kind = cellToKind(panelFocus);
            if (kind == NEUTRAL) {
                panelDesc1 = "选择要建造的建筑";
                panelDesc2 = "方向键选择，OK 确认";
                panelDesc3 = "";
                return;
            }
            panelDesc1 = buildingName(kind) + " · Lv1"
                    + (isGeneralTower(kind) ? " · " + GENERAL_RESULT[general] + "强化" : "");
            panelDesc2 = buildingStatsDesc(kind, 1);
            panelDesc3 = "建造 " + buildCost(kind) + " 金"
                    + (isGeneralTower(kind) ? " · " + GENERAL_INTEL[general] : "");
            return;
        }

        int kind = tileKind[idx];
        int level = tileLevel[idx];
        panelHeaderVal = Math.max(0, (int) tileHp[idx]) + " / " + (int) tileMaxHp[idx];
        panelHpRatio = tileMaxHp[idx] > 0f
                ? Math.max(0f, Math.min(1f, tileHp[idx] / tileMaxHp[idx])) : 0f;
        panelDesc1 = buildingName(kind) + " · Lv" + level
                + (isGeneralTower(kind) ? " · " + GENERAL_RESULT[general] + "强化" : "");
        panelDesc2 = buildingStatsDesc(kind, level);

        if (panelFocus == PANEL_CANCEL) {
            panelDesc3 = "关闭面板，返回地图";
        } else if (panelFocus == PANEL_UPGRADE) {
            if (level >= MAX_LEVEL) {
                panelDesc3 = "已满级";
            } else {
                panelDesc3 = "升级至 Lv" + (level + 1)
                        + "：金 " + upgradeGold(level) + " · 铁 " + upgradeOre(level)
                        + "（提升效果与耐久）";
            }
        } else if (panelFocus == PANEL_REPAIR) {
            if (tileHp[idx] >= tileMaxHp[idx] - 0.5f) {
                panelDesc3 = "耐久已满，无需修复";
            } else {
                panelDesc3 = "修复至满耐久 " + repairCost(idx)
                        + " 金（总投入的 80% × 缺失耐久）";
            }
        } else if (panelFocus == PANEL_DEMOLISH) {
            panelDesc3 = "拆除返还 " + demolishRefund(kind, level) + " 金";
        } else {
            panelDesc3 = "";
        }
    }

    private void refreshResult() {
        if (victory) {
            resultEyebrow = "战报 · " + generalResultText + " · 第" + chineseNum(TOTAL_WAVES) + "阵";
            resultSub = "守满" + chineseNum(TOTAL_WAVES) + "阵 · 疆土无恙";
            resultStat1 = String.valueOf(kills);
            resultStat2 = TOTAL_WAVES + " / " + TOTAL_WAVES;
            resultStat3 = formatNum(currentScore());
            resultBtnLabel = "再战一局";
        } else {
            resultEyebrow = "战报 · " + generalResultText + " · 第" + chineseNum(wave) + "阵";
            resultSub = "止步第" + chineseNum(wave) + "阵 · 帅旗已倒";
            resultStat1 = String.valueOf(kills);
            resultStat2 = String.valueOf(wave);
            resultStat3 = formatNum(currentScore());
            resultBtnLabel = "重整旗鼓";
        }
        resultBestLine = "最高战功 " + formatNum(bestScore);
    }

    // ===== 渲染 =====
    private void render(Canvas c) {
        bgPaint.setShader(bgShader);
        c.drawRect(0f, 0f, 1280f, 720f, bgPaint);
        glowPaint.setShader(glowShader);
        tmpRect.set(640f - 520f, 560f * U - 280f, 640f + 520f, 560f * U + 280f);
        c.drawOval(tmpRect, glowPaint);

        drawHud(c);
        drawFooter(c);
        drawBoard(c);

        // 面板直接覆盖棋盘右侧，棋盘保持原尺寸、不做缩放
        if (panelOpen) {
            drawPanel(c);
        }

        if (hintTimer > 0f && !gameOver) {
            drawHintPill(c);
        }

        if (gameOver) {
            drawResult(c);
        }
    }

    private void drawHud(Canvas c) {
        fillPaint.setColor(HUD_BG);
        c.drawRect(0f, 0f, 1280f, HUD_H, fillPaint);
        fillPaint.setColor(HUD_LINE);
        c.drawRect(0f, 94f * U, 1280f, HUD_H, fillPaint);

        // 兵印
        fillPaint.setColor(0xFF6A2A22);
        rect(c, fillPaint, 42f * U, 16f * U, 106f * U, 80f * U, 6f * U);
        strokePaint.setColor(CRIMSON_SOFT);
        strokePaint.setStrokeWidth(1.5f * U);
        strokePaint.setPathEffect(null);
        rect(c, strokePaint, 42f * U, 16f * U, 106f * U, 80f * U, 6f * U);
        strokePaint.setColor(0x73E0705F);
        strokePaint.setStrokeWidth(1f * U);
        rect(c, strokePaint, 46f * U, 20f * U, 102f * U, 76f * U, 3f * U);
        drawText(c, "兵", 74f * U, 47f * U, 34f * U, 0xFFFFE7DF, tfSerif, Paint.Align.CENTER);

        // 标题
        drawTextLs(c, "兵棋塔防", 126f * U, 39f * U, 34f * U, TEXT, tfSerif, Paint.Align.LEFT, 0.03f);
        int generalColor = general == GENERAL_BLADE ? T_BLADE_TXT
                : (general == GENERAL_ARCHER ? T_ARCHER_TXT : T_SHIELD_TXT);
        drawTextLs(c, generalText, 128f * U, 71f * U, 15f * U, generalColor, tfSansBold, Paint.Align.LEFT, 0.10f);

        // 军饷 / 铁矿
        drawTextLs(c, "军饷", 380f * U, 24f * U, 16f * U, BRASS_DIM, tfSans, Paint.Align.LEFT, 0.06f);
        drawText(c, goldText, 380f * U, 55f * U, 34f * U, BRASS_HI, tfSansBold, Paint.Align.LEFT);
        drawTextLs(c, "铁矿", 548f * U, 24f * U, 16f * U, BRASS_DIM, tfSans, Paint.Align.LEFT, 0.06f);
        drawText(c, oreText, 548f * U, 55f * U, 34f * U, 0xFFE3D5BC, tfSansBold, Paint.Align.LEFT);

        // 波次
        drawTextLs(c, "波次", 706f * U, 24f * U, 16f * U, BRASS_DIM, tfSans, Paint.Align.LEFT, 0.06f);
        drawText(c, waveText, 706f * U, 55f * U, 34f * U, TEXT, tfSansBold, Paint.Align.LEFT);
        drawText(c, "/ " + TOTAL_WAVES, 744f * U, 61f * U, 22f * U, 0xFF8C7F66, tfSansBold, Paint.Align.LEFT);
        for (int i = 0; i < TOTAL_WAVES; i++) {
            fillPaint.setColor(i < wave ? BRASS_HI : 0xFF33291B);
            float px = 706f * U + i * 12f * U;
            float py = 82f * U;
            rect(c, fillPaint, px, py, px + 8f * U, py + 5f * U, 2f * U);
        }

        // 帅旗耐久
        drawTextLs(c, "帅旗耐久", 1000f * U, 24f * U, 16f * U, BRASS_DIM, tfSans, Paint.Align.LEFT, 0.06f);
        drawText(c, hpText, 1000f * U, 55f * U, 32f * U, TEXT, tfSansBold, Paint.Align.LEFT);
        float hpRatio = Math.max(0f, Math.min(1f, baseHp / (float) START_BASE_HP));
        float hx = 1156f * U, hy = 49f * U, hw = 168f * U, hh = 12f * U;
        fillPaint.setColor(0xFF2C2318);
        rect(c, fillPaint, hx, hy, hx + hw, hy + hh, hh * 0.5f);
        if (hpRatio > 0f) {
            fillPaint.setColor(hpColor(hpRatio));
            rect(c, fillPaint, hx, hy, hx + hw * hpRatio, hy + hh, hh * 0.5f);
        }

        // 战功 / 最高
        drawTextLs(c, "战功", 1730f * U, 24f * U, 16f * U, BRASS_DIM, tfSansBold, Paint.Align.RIGHT, 0.06f);
        drawText(c, scoreText, 1730f * U, 55f * U, 34f * U, BRASS_HI, tfSansBold, Paint.Align.RIGHT);
        drawTextLs(c, "最高", 1878f * U, 24f * U, 16f * U, BRASS_DIM, tfSans, Paint.Align.RIGHT, 0.06f);
        drawText(c, bestText, 1878f * U, 57f * U, 28f * U, TEXT_SUB, tfSansBold, Paint.Align.RIGHT);
    }

    private void drawFooter(Canvas c) {
        fillPaint.setColor(0xCCC9A257);
        rect(c, fillPaint, 136f * U, 1030f * U, 139f * U, 1046f * U, 1.5f * U);
        drawTextLs(c, stageText, 148f * U, 1038f * U, 14f * U, TEXT_FAINT, tfSans, Paint.Align.LEFT, 0.14f);
        drawText(c, "方向键 移动   ·   OK 确认   ·   返回 暂停", 1786f * U, 1037f * U, 16f * U, TEXT_MUTED, tfSans, Paint.Align.RIGHT);
    }

    private void drawBoard(Canvas c) {
        int cidx = cursorIdx();
        int cursorKind = tileKind[cidx];

        // 1) 地块
        for (int r = 0; r < ROWS; r++) {
            for (int col = 0; col < COLS; col++) {
                int i = r * COLS + col;
                float x = gridX[i];
                float y = gridY[i];
                int fill;
                int stroke;
                float sw;
                int terrain = tileTerrain[i];
                if (terrain == TERRAIN_MOUNTAIN) {
                    fill = T_MTN_FILL; stroke = T_MTN_ST; sw = 2f * U;
                } else if (terrain == TERRAIN_WATER) {
                    fill = T_WATER_FILL; stroke = T_WATER_ST; sw = 2f * U;
                } else if (terrain == TERRAIN_FORBIDDEN) {
                    if (entryMask[i]) {
                        fill = T_ENTRY_FILL; stroke = T_ENTRY_ST; sw = 2.5f * U;
                    } else {
                        fill = T_FORBID_FILL; stroke = T_FORBID_ST; sw = 2f * U;
                    }
                } else {
                    switch (tileKind[i]) {
                        case OWNED_EMPTY: fill = T_OWNED_FILL; stroke = T_OWNED_ST; sw = 2f * U; break;
                        case FARM: fill = T_FARM_FILL; stroke = T_FARM_ST; sw = 2f * U; break;
                        case MINE: fill = T_MINE_FILL; stroke = T_MINE_ST; sw = 2f * U; break;
                        case ARCHER: fill = T_ARCHER_FILL; stroke = T_ARCHER_ST; sw = 2f * U; break;
                        case BLADE: fill = T_BLADE_FILL; stroke = T_BLADE_ST; sw = 2f * U; break;
                        case SHIELD: fill = T_SHIELD_FILL; stroke = T_SHIELD_ST; sw = 2f * U; break;
                        case BASE: fill = T_BASE_FILL; stroke = T_BASE_ST; sw = 3f * U; break;
                        default: fill = T_NEUTRAL_FILL; stroke = T_NEUTRAL_ST; sw = 2f * U; break;
                    }
                }
                fillPaint.setColor(fill);
                drawHex(c, x, y, HEX_R, fillPaint);
                strokePaint.setColor(stroke);
                strokePaint.setStrokeWidth(sw);
                strokePaint.setPathEffect(null);
                drawHex(c, x, y, HEX_R, strokePaint);
                if (tileKind[i] == BASE && terrain == TERRAIN_NORMAL) {
                    strokePaint.setColor(0x66F2D08A);
                    strokePaint.setStrokeWidth(1.2f * U);
                    drawHex(c, x, y, HEX_R - 13f * U, strokePaint);
                }
            }
        }

        // 2) 射程圈（铺在地块之上、文字之下）
        boolean showRange = isTowerKind(cursorKind) && (!panelOpen || panelMode == PANEL_MODE_BUILDING);
        float rangeRad = 0f;
        if (showRange) {
            int rk = cursorKind;
            int rl = tileLevel[cidx];
            if (rangeCacheIdx != cidx || rangeCacheKind != rk || rangeCacheLevel != rl) {
                rangeCacheIdx = cidx;
                rangeCacheKind = rk;
                rangeCacheLevel = rl;
                rangeTagText = "射程 " + rangeText(towerRangeTiles(rk, rl));
            }
            rangeRad = towerRangeTiles(rk, rl) * hspace;
            float cx = gridX[cidx];
            float cy = gridY[cidx];
            fillPaint.setColor(0x12C9A257);
            c.drawCircle(cx, cy, rangeRad, fillPaint);
            strokePaint.setColor(0xFFE8C173);
            strokePaint.setStrokeWidth(2.5f * U);
            strokePaint.setPathEffect(dashRange);
            c.drawCircle(cx, cy, rangeRad, strokePaint);
            strokePaint.setPathEffect(null);

            // 射程标签
            float tagCx = Math.max(60f, Math.min(1220f, cx));
            float tagCy = Math.max(88f, cy - rangeRad - 32f * U);
            float tw = 136f * U, th = 32f * U;
            fillPaint.setColor(0xFF1B1712);
            rect(c, fillPaint, tagCx - tw * 0.5f, tagCy - th * 0.5f, tagCx + tw * 0.5f, tagCy + th * 0.5f, th * 0.5f);
            strokePaint.setColor(BRASS);
            strokePaint.setStrokeWidth(1.2f * U);
            rect(c, strokePaint, tagCx - tw * 0.5f, tagCy - th * 0.5f, tagCx + tw * 0.5f, tagCy + th * 0.5f, th * 0.5f);
            drawText(c, rangeTagText, tagCx, tagCy, 16f * U, BRASS_HI, tfSansBold, Paint.Align.CENTER);
        }

        // 3) 地块文字、棋子、耐久条、己地标记
        for (int i = 0; i < TILE_COUNT; i++) {
            float x = gridX[i];
            float y = gridY[i];
            int terrain = tileTerrain[i];
            int kind = tileKind[i];
            if (entryMask[i]) {
                drawText(c, LABEL_ENTRY, x, y, 30f * U, T_ENTRY_TXT, tfSerif, Paint.Align.CENTER);
            } else if (terrain == TERRAIN_MOUNTAIN) {
                drawText(c, LABEL_MOUNTAIN, x, y, 28f * U, T_MTN_TXT, tfSerif, Paint.Align.CENTER);
            } else if (terrain == TERRAIN_WATER) {
                drawText(c, LABEL_WATER, x, y, 28f * U, T_WATER_TXT, tfSerif, Paint.Align.CENTER);
            } else if (terrain == TERRAIN_FORBIDDEN) {
                drawText(c, LABEL_FORBIDDEN, x, y, 28f * U, T_FORBID_TXT, tfSerif, Paint.Align.CENTER);
            } else if (kind == BASE) {
                drawText(c, LABEL_BASE, x, y, 46f * U, T_BASE_TXT, tfSerif, Paint.Align.CENTER);
            } else if (isBuildingKind(kind)) {
                drawText(c, levelLabel(kind, tileLevel[i]), x, y - 18f * U, 36f * U,
                        buildingLabelColor(kind), tfSerif, Paint.Align.CENTER);
                float ratio = tileMaxHp[i] > 0f ? tileHp[i] / tileMaxHp[i] : 0f;
                if (ratio < 0f) ratio = 0f;
                if (ratio > 1f) ratio = 1f;
                float bw = 64f * U, bh = 8f * U;
                float bx = x - bw * 0.5f, by = y + 20f * U;
                fillPaint.setColor(0xFF20140F);
                rect(c, fillPaint, bx, by, bx + bw, by + bh, bh * 0.5f);
                if (ratio > 0f) {
                    fillPaint.setColor(hpColor(ratio));
                    rect(c, fillPaint, bx, by, bx + bw * ratio, by + bh, bh * 0.5f);
                }
            } else if (kind == OWNED_EMPTY) {
                strokePaint.setColor(0xE66FA893);
                strokePaint.setStrokeWidth(2f * U);
                strokePaint.setPathEffect(null);
                diamondPath(x, y, 14f * 1.414f * U);
                c.drawPath(diaPath, strokePaint);
            }
        }

        // 4) 塔攻击线
        for (int i = 0; i < MAX_EFFECTS; i++) {
            if (eTtl[i] <= 0f) continue;
            strokePaint.setColor(0xEBF7DDA0);
            strokePaint.setStrokeWidth(3.5f * U);
            strokePaint.setPathEffect(null);
            c.drawLine(eX1[i], eY1[i], eX2[i], eY2[i], strokePaint);
            strokePaint.setColor(0xBFF7DDA0);
            strokePaint.setStrokeWidth(2f * U);
            c.drawCircle(eX2[i], eY2[i], 18f * U, strokePaint);
            fillPaint.setColor(0xFFFFF3D2);
            c.drawCircle(eX2[i], eY2[i], 5f * U, fillPaint);
        }

        // 5) 怪物
        for (int kind = 0; kind <= 2; kind++) {
            float mr = MONSTER_RADIUS[kind];
            for (int i = 0; i < MAX_MONSTERS; i++) {
                if (!mAlive[i] || mKind[i] != kind) continue;
                float x = mx[i];
                float y = my[i];
                boolean water = mIsWater[i];
                int body = water ? WATER_UNIT
                        : (kind == 0 ? 0xFFC9483B : kind == 1 ? AMBER : VIOLET);
                int hi = water ? WATER_UNIT_HI
                        : (kind == 0 ? 0xFFF08A6E : kind == 1 ? 0xFFFFD08A : VIOLET_HI);
                int hiCol = withAlpha(hi, 0.75f);
                if (kind != 0) {
                    strokePaint.setColor(kind == 1 ? 0xD9E8A33C : 0xE6C79AE8);
                    strokePaint.setStrokeWidth((kind == 1 ? 2f : 2.5f) * U);
                    strokePaint.setPathEffect(null);
                    c.drawCircle(x, y, mr + 11f * U, strokePaint);
                }
                fillPaint.setColor(0xFF0F0D0B);
                c.drawCircle(x, y, mr + 6f * U, fillPaint);
                fillPaint.setColor(body);
                c.drawCircle(x, y, mr, fillPaint);
                fillPaint.setColor(hiCol);
                c.drawCircle(x - mr * 0.34f, y - mr * 0.34f, mr * 0.36f, fillPaint);
                if (water) {
                    // 小舟弧底与水纹，和红色陆军区分
                    strokePaint.setColor(0xE6B8E4FF);
                    strokePaint.setStrokeWidth(1.8f * U);
                    strokePaint.setPathEffect(null);
                    c.drawArc(x - mr * 1.2f, y + mr * 0.45f, mr * 2.4f, mr * 0.95f, 0f, 180f, false, strokePaint);
                    c.drawLine(x - mr * 1.35f, y + mr * 1.45f, x + mr * 1.35f, y + mr * 1.45f, strokePaint);
                }

                float ratio = mMaxHp[i] > 0f ? mHp[i] / mMaxHp[i] : 0f;
                if (ratio < 0f) ratio = 0f;
                if (ratio > 1f) ratio = 1f;
                float bw = 44f * U, bh = 6f * U;
                float bx = x - bw * 0.5f, by = y - mr - 20f * U;
                fillPaint.setColor(0xFF251310);
                rect(c, fillPaint, bx, by, bx + bw, by + bh, bh * 0.5f);
                if (ratio > 0f) {
                    fillPaint.setColor(hpColor(ratio));
                    rect(c, fillPaint, bx, by, bx + bw * ratio, by + bh, bh * 0.5f);
                }
            }
        }

        // 6) 光标
        float ccx = gridX[cidx];
        float ccy = gridY[cidx];
        fillPaint.setColor(0x14F2D08A);
        drawHex(c, ccx, ccy, HEX_R, fillPaint);
        strokePaint.setColor(0x8CF2D08A);
        strokePaint.setStrokeWidth(1.6f * U);
        strokePaint.setPathEffect(dashCursor);
        drawHex(c, ccx, ccy, HEX_R + 11f * U, strokePaint);
        strokePaint.setPathEffect(null);
        strokePaint.setColor(BRASS_HI);
        strokePaint.setStrokeWidth(4f * U);
        drawHex(c, ccx, ccy, HEX_R, strokePaint);

        if (cursorKind == NEUTRAL && tileTerrain[cidx] == TERRAIN_NORMAL) {
            drawText(c, LABEL_EXPAND, ccx, ccy - 24f * U, 36f * U, BRASS_HI, tfSerif, Paint.Align.CENTER);
            drawText(c, expandCostText, ccx, ccy + 17f * U, 18f * U, BRASS_SOFT, tfSansBold, Paint.Align.CENTER);
        }
    }

    private void drawHintPill(Canvas c) {
        float size = 22f * U;
        textPaint.setTypeface(tfSansBold);
        textPaint.setTextSize(size);
        textPaint.setLetterSpacing(0f);
        float tw = textPaint.measureText(hintText);
        float w = tw + 60f;
        float h = 48f * U;
        float x = 640f - w * 0.5f;
        float y = 1002f * U;

        fillPaint.setColor(0xFF1B1712);
        rect(c, fillPaint, x, y, x + w, y + h, h * 0.5f);
        strokePaint.setColor(hintDanger ? 0xFF7E372E : 0xFF4A3C26);
        strokePaint.setStrokeWidth(1.5f * U);
        strokePaint.setPathEffect(null);
        rect(c, strokePaint, x, y, x + w, y + h, h * 0.5f);

        fillPaint.setColor(hintDanger ? CRIMSON_SOFT : BRASS_HI);
        diamondFill(c, x + 26f * U, y + h * 0.5f, 9f * 1.414f * U, fillPaint);
        drawText(c, hintText, x + 42f * U, y + h * 0.5f, size,
                hintDanger ? 0xFFF6A897 : BRASS_HI, tfSansBold, Paint.Align.LEFT);
    }

    private void drawPanel(Canvas c) {
        float px = PANEL_X;
        float py = PANEL_Y;
        float pw = PANEL_W;
        float ph = PANEL_H;

        // 面板底与描线
        fillPaint.setColor(0xFF1A1611);
        rect(c, fillPaint, px, py, px + pw, py + ph, 22f * U);
        strokePaint.setColor(0xFF403423);
        strokePaint.setStrokeWidth(1.5f * U);
        strokePaint.setPathEffect(null);
        rect(c, strokePaint, px, py, px + pw, py + ph, 22f * U);
        drawCornerBrackets(c, px, py, pw, ph, 12f * U, 26f * U, 3f * U, BRASS, 0.9f);

        // 标题区
        fillPaint.setColor(BRASS);
        diamondFill(c, px + 37f * U, py + 39f * U, 9f * 1.414f * U, fillPaint);
        drawTextLs(c, panelTag, px + 50f * U, py + 39f * U, 15f * U, BRASS, tfSansBold, Paint.Align.LEFT, 0.2f);
        drawTextLs(c, panelTitle, px + 30f * U, py + 82f * U, 38f * U, TEXT, tfSerif, Paint.Align.LEFT, 0.03f);
        if (panelMode == PANEL_MODE_BUILD) {
            drawTextLs(c, "目标", px + pw - 30f * U, py + 37f * U, 15f * U, BRASS_DIM, tfSans, Paint.Align.RIGHT, 0.05f);
            drawText(c, panelHeaderVal, px + pw - 30f * U, py + 72f * U, 23f * U, TEXT, tfSansBold, Paint.Align.RIGHT);
        } else {
            drawTextLs(c, "耐久", px + pw - 30f * U, py + 37f * U, 15f * U, BRASS_DIM, tfSans, Paint.Align.RIGHT, 0.05f);
            drawText(c, panelHeaderVal, px + pw - 30f * U, py + 65f * U, 26f * U, TEXT, tfSansBold, Paint.Align.RIGHT);
            float tx = px + 440f * U, ty = py + 92f * U, tw = 110f * U, th = 10f * U;
            fillPaint.setColor(0xFF2C2318);
            rect(c, fillPaint, tx, ty, tx + tw, ty + th, th * 0.5f);
            if (panelHpRatio > 0f) {
                fillPaint.setColor(hpColor(panelHpRatio));
                rect(c, fillPaint, tx, ty, tx + tw * panelHpRatio, ty + th, th * 0.5f);
            }
        }

        // 分隔与说明
        fillPaint.setColor(0xFF3A2F1E);
        c.drawRect(px + 28f * U, py + 120f * U, px + pw - 28f * U, py + 121f * U, fillPaint);
        drawText(c, panelDesc1, px + 30f * U, py + 145f * U, 22f * U, BRASS_HI, tfSansBold, Paint.Align.LEFT);
        drawText(c, panelDesc2, px + 30f * U, py + 184f * U, 19f * U, TEXT_SUB, tfSans, Paint.Align.LEFT);
        drawText(c, panelDesc3, px + 30f * U, py + 219f * U, 19f * U, BRASS_SOFT, tfSansBold, Paint.Align.LEFT);
        c.drawRect(px + 28f * U, py + 250f * U, px + pw - 28f * U, py + 251f * U, fillPaint);

        // 九宫格指令单元
        for (int cell = 0; cell < PANEL_CELLS; cell++) {
            float cx = GRID_X0 + (cell % 3) * (CELL_W + CELL_GAP);
            float cy = GRID_Y0 + (cell / 3) * (CELL_H + CELL_GAP);

            // 建造模式下第三行左侧保留一个虚线空位（对应建筑面板的「修复」格）
            if (panelMode == PANEL_MODE_BUILD && cell == PANEL_REPAIR) {
                strokePaint.setColor(0xFF3A3020);
                strokePaint.setStrokeWidth(1.5f * U);
                strokePaint.setPathEffect(dashEmpty);
                rect(c, strokePaint, cx, cy, cx + CELL_W, cy + CELL_H, 14f * U);
                strokePaint.setPathEffect(null);
                continue;
            }

            boolean enabled = cellEnabled[cell];
            boolean focus = enabled && cell == panelFocus;
            int labelCol;
            int subCol;
            if (!enabled) {
                fillPaint.setColor(0xFF14110C);
                rect(c, fillPaint, cx, cy, cx + CELL_W, cy + CELL_H, 14f * U);
                strokePaint.setColor(0xFF1F1A12);
                strokePaint.setStrokeWidth(1.2f * U);
                strokePaint.setPathEffect(null);
                rect(c, strokePaint, cx, cy, cx + CELL_W, cy + CELL_H, 14f * U);
                labelCol = 0xFF655C4A;
                subCol = 0xFF514838;
            } else if (focus) {
                fillPaint.setColor(0x1FF2D08A);
                rect(c, fillPaint, cx - 4f, cy - 4f, cx + CELL_W + 4f, cy + CELL_H + 4f, 18f * U);
                fillPaint.setColor(0x33F2D08A);
                rect(c, fillPaint, cx - 2f, cy - 2f, cx + CELL_W + 2f, cy + CELL_H + 2f, 16f * U);
                gradPaint.setShader(focusShader);
                c.save();
                c.translate(cx, cy);
                tmpRect.set(0f, 0f, CELL_W, CELL_H);
                c.drawRoundRect(tmpRect, 14f * U, 14f * U, gradPaint);
                c.restore();
                strokePaint.setColor(0xFFFFF3D2);
                strokePaint.setStrokeWidth(2.5f * U);
                strokePaint.setPathEffect(null);
                rect(c, strokePaint, cx, cy, cx + CELL_W, cy + CELL_H, 14f * U);
                labelCol = 0xFF1A140C;
                subCol = 0xFF4A3716;
            } else {
                fillPaint.setColor(cellFillColor(cell));
                rect(c, fillPaint, cx, cy, cx + CELL_W, cy + CELL_H, 14f * U);
                strokePaint.setColor(cellStrokeColor(cell));
                strokePaint.setStrokeWidth(1.5f * U);
                strokePaint.setPathEffect(null);
                rect(c, strokePaint, cx, cy, cx + CELL_W, cy + CELL_H, 14f * U);
                labelCol = TEXT;
                subCol = 0xFFD9B877;
            }

            String label = PANEL_LABELS[cell];
            boolean single = label.length() == 1;
            drawText(c, label, cx + CELL_W * 0.5f, cy + 40f * U, (single ? 36f : 28f) * U,
                    labelCol, single ? tfSerif : tfSansBold, Paint.Align.CENTER);
            drawText(c, panelSubs[cell], cx + CELL_W * 0.5f, cy + 82f * U, 17f * U,
                    subCol, tfSansBold, Paint.Align.CENTER);
        }

        drawTextLs(c, "方向键 选择 · OK 确认", px + 32f * U, py + 658f * U, 16f * U,
                TEXT_MUTED, tfSans, Paint.Align.LEFT, 0.06f);
        drawTextLs(c, "陆军绕水 · 水军穿水", px + pw - 32f * U, py + 658f * U, 15f * U,
                T_WATER_TXT, tfSans, Paint.Align.RIGHT, 0.04f);
    }

    private void drawStat(Canvas c, float x0, float y0, int i, String value, String label, boolean brass) {
        float sx = x0 + (170f + i * 260f) * U;
        drawText(c, value, sx, y0 + 329f * U, 58f * U, brass ? BRASS_HI : TEXT, tfSerif, Paint.Align.CENTER);
        drawTextLs(c, label, sx, y0 + 384f * U, 16f * U, TEXT_MUTED, tfSans, Paint.Align.CENTER, 0.19f);
    }

    private void drawResult(Canvas c) {
        fillPaint.setColor(0xCC060504);
        c.drawRect(0f, 0f, 1280f, 720f, fillPaint);

        float mw = 860f * U;
        float mh = 608f * U;
        float x0 = (1280f - mw) * 0.5f;
        float y0 = 236f * U;
        int accent = victory ? BRASS : 0xFFC27A6E;

        fillPaint.setColor(victory ? 0xFF1A1511 : 0xFF18120F);
        rect(c, fillPaint, x0, y0, x0 + mw, y0 + mh, 24f * U);
        strokePaint.setColor(victory ? 0xFF4A3A24 : 0xFF5A2C25);
        strokePaint.setStrokeWidth(1.5f * U);
        strokePaint.setPathEffect(null);
        rect(c, strokePaint, x0, y0, x0 + mw, y0 + mh, 24f * U);
        drawCornerBrackets(c, x0, y0, mw, mh, 14f * U, 26f * U, 3f * U, accent, 0.85f);

        float midX = x0 + mw * 0.5f;
        drawTextLs(c, resultEyebrow, midX, y0 + 50f * U, 16f * U,
                victory ? BRASS : 0xFFD08F82, tfSansBold, Paint.Align.CENTER, 0.25f);
        drawTextLs(c, victory ? "大捷" : "城破", midX, y0 + 128f * U, 96f * U,
                victory ? 0xFFF7DDA0 : 0xFFE0705F, tfSerif, Paint.Align.CENTER, 0.06f);

        if (victory) {
            float scx = x0 + 581f * U;
            float scy = y0 + 117f * U;
            c.save();
            c.rotate(-6f, scx, scy);
            fillPaint.setColor(0xFF7A2E25);
            rect(c, fillPaint, scx - 22f, scy - 22f, scx + 22f, scy + 22f, 6f * U);
            strokePaint.setColor(CRIMSON_SOFT);
            strokePaint.setStrokeWidth(1.5f * U);
            rect(c, strokePaint, scx - 22f, scy - 22f, scx + 22f, scy + 22f, 6f * U);
            strokePaint.setColor(0x73E0705F);
            strokePaint.setStrokeWidth(1f * U);
            rect(c, strokePaint, scx - 19.33f, scy - 19.33f, scx + 19.33f, scy + 19.33f, 3f * U);
            drawText(c, "捷", scx, scy, 38f * U, 0xFFFFE7DF, tfSerif, Paint.Align.CENTER);
            c.restore();
        }

        drawTextLs(c, resultSub, midX, y0 + 214f * U, 24f * U, TEXT_SUB, tfSans, Paint.Align.CENTER, 0.04f);

        // 装饰分隔线
        float ornY = y0 + 253f * U;
        fillPaint.setColor(0xFF4A3B25);
        c.drawRect(x0 + 250f * U, ornY, x0 + 400f * U, ornY + 1.5f * U, fillPaint);
        c.drawRect(x0 + 460f * U, ornY, x0 + 610f * U, ornY + 1.5f * U, fillPaint);
        fillPaint.setColor(accent);
        diamondFill(c, x0 + 430f * U, ornY + 0.75f * U, 11f * 1.414f * U, fillPaint);

        // 三项战报数据
        drawStat(c, x0, y0, 0, resultStat1, "歼敌", false);
        drawStat(c, x0, y0, 1, resultStat2, victory ? "守地" : "止步波次", false);
        drawStat(c, x0, y0, 2, resultStat3, "战功", true);

        if (victory && newRecord) {
            float pw = 148f * U, ph = 38f * U;
            float rx = x0 + (mw - pw) * 0.5f;
            float ry = y0 + 422f * U;
            fillPaint.setColor(0xFF332817);
            rect(c, fillPaint, rx, ry, rx + pw, ry + ph, ph * 0.5f);
            strokePaint.setColor(BRASS);
            strokePaint.setStrokeWidth(1.2f * U);
            strokePaint.setPathEffect(null);
            rect(c, strokePaint, rx, ry, rx + pw, ry + ph, ph * 0.5f);
            fillPaint.setColor(BRASS_HI);
            diamondFill(c, rx + 22f * U, ry + ph * 0.5f, 8f * 1.414f * U, fillPaint);
            drawTextLs(c, "新纪录", rx + 36f * U, ry + ph * 0.5f, 19f * U, BRASS_HI, tfSansBold, Paint.Align.LEFT, 0.1f);
        } else {
            drawTextLs(c, resultBestLine, midX, y0 + 440f * U, 18f * U, TEXT_MUTED, tfSans, Paint.Align.CENTER, 0.11f);
        }

        // 主按钮
        float bx = x0 + 210f * U;
        float by = y0 + 492f * U;
        float bw = 440f * U;
        float bh = 72f * U;
        float br = bh * 0.5f;
        fillPaint.setColor(0x26F2D08A);
        rect(c, fillPaint, bx - 4f, by - 4f, bx + bw + 4f, by + bh + 4f, br + 4f);
        fillPaint.setColor(0x40F2D08A);
        rect(c, fillPaint, bx - 2f, by - 2f, bx + bw + 2f, by + bh + 2f, br + 2f);
        gradPaint.setShader(btnShader);
        c.save();
        c.translate(bx, by);
        tmpRect.set(0f, 0f, bw, bh);
        c.drawRoundRect(tmpRect, br, br, gradPaint);
        c.restore();
        strokePaint.setColor(0xFFFFF1CE);
        strokePaint.setStrokeWidth(1.5f * U);
        rect(c, strokePaint, bx, by, bx + bw, by + bh, br);

        float kx = bx + 124f * U;
        float ky = by + 19f * U;
        float kw = 60f * U, kh = 34f * U;
        fillPaint.setColor(0xFF1B150D);
        rect(c, fillPaint, kx, ky, kx + kw, ky + kh, 8f * U);
        drawText(c, "OK", kx + kw * 0.5f, ky + kh * 0.5f, 18f * U, BRASS_HI, tfSansBold, Paint.Align.CENTER);
        drawText(c, resultBtnLabel, bx + 196f * U, by + 36f * U, 24f * U, 0xFF1B150D, tfSansBold, Paint.Align.LEFT);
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

    private int buildingLabelColor(int kind) {
        switch (kind) {
            case FARM: return T_FARM_TXT;
            case MINE: return T_MINE_TXT;
            case ARCHER: return T_ARCHER_TXT;
            case BLADE: return T_BLADE_TXT;
            case SHIELD: return T_SHIELD_TXT;
            default: return TEXT;
        }
    }

    private static int cellFillColor(int cell) {
        switch (cell) {
            case PANEL_FARM: return CELL_FARM_FILL;
            case PANEL_ARCHER: return CELL_ARCHER_FILL;
            case PANEL_MINE: return CELL_MINE_FILL;
            case PANEL_SHIELD: return CELL_SHIELD_FILL;
            case PANEL_BLADE: return CELL_BLADE_FILL;
            default: return CELL_ACTION_FILL;
        }
    }

    private static int cellStrokeColor(int cell) {
        switch (cell) {
            case PANEL_FARM: return CELL_FARM_ST;
            case PANEL_ARCHER: return CELL_ARCHER_ST;
            case PANEL_MINE: return CELL_MINE_ST;
            case PANEL_SHIELD: return CELL_SHIELD_ST;
            case PANEL_BLADE: return CELL_BLADE_ST;
            default: return CELL_ACTION_ST;
        }
    }

    private static int hpColor(float ratio) {
        if (ratio > 0.6f) return JADE;
        if (ratio > 0.3f) return AMBER;
        return HP_LOW;
    }

    private static int withAlpha(int color, float alpha) {
        int a = Math.round(((color >>> 24) & 0xFF) * alpha);
        return (color & 0x00FFFFFF) | (a << 24);
    }

    // ===== 绘制基础 =====

    private void drawText(Canvas c, String s, float x, float yCenter, float size, int color,
                          Typeface tf, Paint.Align align) {
        drawTextLs(c, s, x, yCenter, size, color, tf, align, 0f);
    }

    private void drawTextLs(Canvas c, String s, float x, float yCenter, float size, int color,
                            Typeface tf, Paint.Align align, float letterSpacingEm) {
        if (s == null || s.length() == 0) return;
        textPaint.setTypeface(tf);
        textPaint.setTextSize(size);
        textPaint.setColor(color);
        textPaint.setTextAlign(align);
        textPaint.setLetterSpacing(letterSpacingEm);
        textPaint.getFontMetrics(fm);
        c.drawText(s, x, yCenter - (fm.ascent + fm.descent) * 0.5f, textPaint);
    }

    private void rect(Canvas c, Paint p, float l, float t, float r, float b, float rad) {
        tmpRect.set(l, t, r, b);
        c.drawRoundRect(tmpRect, rad, rad, p);
    }

    private void hexPathAt(float cx, float cy, float radius) {
        hexPath.reset();
        hexPath.moveTo(cx + ux[0] * radius, cy + uy[0] * radius);
        for (int i = 1; i < 6; i++) {
            hexPath.lineTo(cx + ux[i] * radius, cy + uy[i] * radius);
        }
        hexPath.close();
    }

    private void drawHex(Canvas c, float cx, float cy, float radius, Paint p) {
        hexPathAt(cx, cy, radius);
        c.drawPath(hexPath, p);
    }

    private void diamondPath(float cx, float cy, float diag) {
        float h = diag * 0.5f;
        diaPath.reset();
        diaPath.moveTo(cx, cy - h);
        diaPath.lineTo(cx + h, cy);
        diaPath.lineTo(cx, cy + h);
        diaPath.lineTo(cx - h, cy);
        diaPath.close();
    }

    private void diamondFill(Canvas c, float cx, float cy, float diag, Paint p) {
        diamondPath(cx, cy, diag);
        c.drawPath(diaPath, p);
    }

    private void drawCornerBrackets(Canvas c, float x, float y, float w, float h,
                                    float inset, float len, float thick, int color, float alpha) {
        fillPaint.setColor(withAlpha(color, alpha));
        float r = thick * 0.5f;
        rect(c, fillPaint, x + inset, y + inset, x + inset + len, y + inset + thick, r);
        rect(c, fillPaint, x + inset, y + inset, x + inset + thick, y + inset + len, r);
        rect(c, fillPaint, x + w - inset - len, y + inset, x + w - inset, y + inset + thick, r);
        rect(c, fillPaint, x + w - inset - thick, y + inset, x + w - inset, y + inset + len, r);
        rect(c, fillPaint, x + inset, y + h - inset - thick, x + inset + len, y + h - inset, r);
        rect(c, fillPaint, x + inset, y + h - inset - len, x + inset + thick, y + h - inset, r);
        rect(c, fillPaint, x + w - inset - len, y + h - inset - thick, x + w - inset, y + h - inset, r);
        rect(c, fillPaint, x + w - inset - thick, y + h - inset - len, x + w - inset, y + h - inset, r);
    }
}
