package tv.wanban.apps.ironoutpost;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.KeyEvent;

/**
 * 铁甲据点 v3 —— Roguelike 房间制
 *
 * 一局 6 房间：[0]清敌(教学) → [1..4]门选择 → [5]Boss
 * 3 命 Lite，每清一房回 1 命（上限 maxLives）
 * 敌人 4 种 + Boss，精英掉道具
 * 11 种三选一升级，同一升级只出现一次
 */
public class IronOutpostGame {

    // ==================== 视口 / 地图 ====================
    private static final int VIEW_W = 1280;
    private static final int VIEW_H = 720;
    private static final int COLS = 26;
    private static final int ROWS = 15;
    private static final int TILE = 48;
    private static final int MAP_X = 16;
    private static final int MAP_Y = 0;
    private static final int MAP_W = COLS * TILE;
    private static final int MAP_H = ROWS * TILE;

    // ==================== 地形 ====================
    private static final byte T_EMPTY = 0;
    private static final byte T_BRICK = 1;
    private static final byte T_STEEL = 2;

    // ==================== 方向 ====================
    private static final int UP = 0, RIGHT = 1, DOWN = 2, LEFT = 3;
    private static final int[] DX = {0, 1, 0, -1};
    private static final int[] DY = {-1, 0, 1, 0};

    // ==================== 容量上限 ====================
    private static final int MAX_TANKS     = 8;
    private static final int MAX_BULLETS   = 32;
    private static final int MAX_PARTICLES = 64;
    private static final int MAX_PROPS     = 4;
    private static final int MAX_POINTS    = 2;
    private static final int MAX_ROOMS     = 6;

    // ==================== 状态 ====================
    private static final int STATE_TITLE       = 0;
    private static final int STATE_PLAYING     = 1;
    private static final int STATE_ROOM_CLEAR  = 2;
    private static final int STATE_UPGRADE     = 3;
    private static final int STATE_TRANSITION  = 4;
    private static final int STATE_GAME_OVER   = 5;
    private static final int STATE_WIN         = 6;

    // ==================== 房间类型 ====================
    private static final int ROOM_CLEAR = 0;
    private static final int ROOM_POINT = 1;
    private static final int ROOM_ELITE = 2;
    private static final int ROOM_BOSS  = 3;

    private static final String[] ROOM_NAMES = {"清敌", "据点", "精英", "Boss"};
    private static final String[] ROOM_DESCS = {
        "消灭所有敌人", "占领 2 个据点", "击败精英坦克", "击败 Boss"
    };

    // ==================== 敌人类型 ====================
    private static final int ENEMY_NORMAL = 0;
    private static final int ENEMY_FAST   = 1;
    private static final int ENEMY_ARMOR  = 2;
    private static final int ENEMY_ELITE  = 3;
    private static final int ENEMY_BOSS   = 4;

    // ==================== 升级 ====================
    private static final int UPG_COUNT = 11;
    private static final int UPG_PIERCE       = 0;
    private static final int UPG_DOUBLE       = 1;
    private static final int UPG_TRIPLE       = 2;
    private static final int UPG_FIRE_RATE    = 3;
    private static final int UPG_MAX_LIVES    = 4;
    private static final int UPG_SHIELD_START = 5;
    private static final int UPG_BOUNCE       = 6;
    private static final int UPG_SPEED        = 7;
    private static final int UPG_CAPTURE      = 8;
    private static final int UPG_MAGNET       = 9;
    private static final int UPG_BOMB         = 10;

    private static final String[] UPG_NAMES = {
        "穿透弹", "双发", "三向散弹", "射速 +25%", "命上限 +1",
        "开局护盾", "反弹弹", "移速 +20%", "占点加速", "磁力", "炸弹"
    };
    private static final String[] UPG_DESCS = {
        "子弹穿透 1 个敌人", "每次开火 2 颗子弹", "三向扇形射击", "开火冷却缩短", "最大命数 +1",
        "每房开局无敌 3 秒", "子弹碰墙反弹 1 次", "移动速度提升", "占点时间 -30%", "自动吸 3 格内道具", "每房 1 次全屏清敌"
    };

    // ==================== 道具 ====================
    private static final int PROP_SPEED  = 0;
    private static final int PROP_SHIELD = 1;
    private static final int PROP_DOUBLE = 2;
    private static final int PROP_BOMB   = 3;
    private static final float PROP_LIFE = 14f;
    private static final float PROP_SPEED_DUR  = 10f;
    private static final float PROP_SHIELD_DUR = 6f;
    private static final float PROP_DOUBLE_DUR = 12f;

    // ==================== 玩家参数 ====================
    private static final float TANK_SPEED     = 4.0f;
    private static final float BULLET_SPEED   = 820f;
    private static final float PLAYER_FIRE_CD = 0.32f;
    private static final float RESPAWN_DELAY  = 1.6f;
    private static final float SHIELD_TIME    = 1.0f;

    // ==================== 敌人参数 ====================
    private static final float ENEMY_SPEED_BASE = 2.2f;
    private static final float ENEMY_SPEED_GAIN = 0.15f;
    private static final float ENEMY_SPEED_MAX  = 3.5f;
    private static final float ENEMY_FIRE_BASE  = 1.80f;
    private static final float ENEMY_FIRE_GAIN  = 0.10f;
    private static final float ENEMY_FIRE_MIN   = 0.90f;

    // ==================== 据点 ====================
    private static final float POINT_RADIUS     = 50f;
    private static final float PLAYER_CAPTURE_T = 2.0f;
    private static final float ENEMY_CAPTURE_T  = 3.0f;

    private static final int[][] POINT_CANDIDATES = {{4, 7}, {21, 7}, {12, 3}};

    private static final int PLAYER_SPAWN_C = 12;
    private static final int PLAYER_SPAWN_R = 13;
    private static final int[] ENEMY_SPAWN_C = {2, 12, 23};

    // ==================== 连击 ====================
    private static final float COMBO_WINDOW = 3.0f;
    private static final int   COMBO_MAX    = 5;

    // ==================== 配色 ====================
    private static final int C_PLAYER      = 0xFF4EC3F0;
    private static final int C_PLAYER_DARK = 0xFF1B6F8E;
    private static final int C_ENEMY       = 0xFFE8703A;
    private static final int C_ENEMY_DARK  = 0xFF8C3A15;
    private static final int C_ENEMY_FAST  = 0xFFF2C14A;
    private static final int C_ENEMY_ARMOR = 0xFFB84A4A;
    private static final int C_ENEMY_ELITE = 0xFFA85AE0;
    private static final int C_BOSS        = 0xFFFF3A6A;
    private static final int C_BULLET_P    = 0xFFFFF2A0;
    private static final int C_BULLET_E    = 0xFFFF8A4A;
    private static final int C_PARTICLE    = 0xFFFFC24A;
    private static final int C_TEXT        = 0xFFE8F0FF;
    private static final int C_TEXT_DIM    = 0xFF7E93B0;
    private static final int C_PROP_SPEED  = 0xFF9CE86B;
    private static final int C_PROP_SHIELD = 0xFF6BC8E8;
    private static final int C_PROP_DOUBLE = 0xFFE8B84A;
    private static final int C_PROP_BOMB   = 0xFFE86B6B;

    private static final Typeface TF_BOLD = Typeface.create("sans-serif", Typeface.BOLD);
    private static final Typeface TF_NORM = Typeface.create("sans-serif", Typeface.NORMAL);

    // ==================== Paint ====================
    private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint pStroke = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG
            | Paint.SUBPIXEL_TEXT_FLAG);

    // ==================== 缓存 ====================
    private Bitmap bgBitmap;
    private Bitmap terrainBitmap;
    private Canvas terrainCanvas;
    private boolean terrainDirty = true;

    // ==================== 逻辑状态 ====================
    private final byte[][] map = new byte[ROWS][COLS];
    private final Tank player = new Tank();
    private final Tank[] tanks = new Tank[MAX_TANKS];
    private final Bullet[] bullets = new Bullet[MAX_BULLETS];
    private final Particle[] particles = new Particle[MAX_PARTICLES];
    private final Prop[] props = new Prop[MAX_PROPS];
    private final Point[] points = new Point[MAX_POINTS];

    private int state = STATE_TITLE;
    private int score = 0;
    private int lives = 3;
    private int maxLives = 3;

    // 房间
    private final int[] roomSequence = new int[MAX_ROOMS];
    private int currentRoom = 0;
    private int roomType = ROOM_CLEAR;

    // 门 / 升级选择
    private final int[] doorChoices = new int[2];
    private int doorChoiceIndex = 0;
    private final int[] upgradeChoices = new int[3];
    private int upgradeIndex = 0;
    private int upgradeChoiceCount = 0;

    // 过渡
    private float transitionTimer = 0f;

    // 连击
    private int comboCount = 0;
    private float comboTimer = 0f;

    // 玩家临时增益
    private float speedBuff = 0f;
    private float doubleShotBuff = 0f;

    // 玩家永久升级
    private boolean upgPierce = false;
    private boolean upgBounce = false;
    private boolean upgShieldStart = false;
    private boolean upgMagnet = false;
    private int upgDouble = 0;
    private int upgTriple = 0;
    private int upgBombPerRoom = 0;
    private float upgFireRateMul = 1f;
    private float upgSpeedMul = 1f;
    private float upgCaptureMul = 1f;
    private final boolean[] upgradeTaken = new boolean[UPG_COUNT];
    private int bombsLeft = 0;

    // 据点
    private final int[] pointCol = new int[MAX_POINTS];
    private final int[] pointRow = new int[MAX_POINTS];
    private int pointCount = 0;

    // 距离场
    private final int[] distToPoint = new int[MAX_POINTS * ROWS * COLS];

    // ==================== 输入 ====================
    private int heldDir = -1;
    private boolean confirmDown = false;

    // ==================== 时间 ====================
    private long lastFrame = 0L;

    // ==================== 预分配数组 ====================
    private final float[] bulletPtsP = new float[MAX_BULLETS * 4];
    private final float[] bulletPtsE = new float[MAX_BULLETS * 4];
    private final float[] barrelPtsP = new float[4];
    private final float[] barrelPtsE = new float[MAX_TANKS * 4];
    private final float[] particlePts = new float[MAX_PARTICLES * 2];

    // BFS 预分配
    private final boolean[][] bfsVisited = new boolean[ROWS][COLS];
    private final int[] bfsQueueC = new int[ROWS * COLS];
    private final int[] bfsQueueR = new int[ROWS * COLS];

    // ==================== HUD 字符串缓存 ====================
    private String scoreStr = "0";
    private String livesStr = "3";
    private String roomStr = "1/6";
    private String comboStr = "";
    private String pointStr = "0/2";

    // ==================== 确定性随机 ====================
    private int rngState = 0x1234ABCD;
    private float rnd() {
        rngState = rngState * 1103515245 + 12345;
        return ((rngState >>> 8) & 0xFFFF) / 65536f;
    }

    private int particleCursor = 0;

    // ==================== 构造 ====================
    public IronOutpostGame() {
        for (int i = 0; i < MAX_BULLETS; i++) bullets[i] = new Bullet();
        for (int i = 0; i < MAX_PARTICLES; i++) particles[i] = new Particle();
        for (int i = 0; i < MAX_PROPS; i++) props[i] = new Prop();
        for (int i = 0; i < MAX_POINTS; i++) points[i] = new Point();
        tanks[0] = player;
        player.isPlayer = true;
        for (int i = 1; i < MAX_TANKS; i++) tanks[i] = new Tank();
        // 初始状态 TITLE，等待确认键
        state = STATE_TITLE;
    }

    // ==================== 生命周期 ====================

    private void enterGame() {
        score = 0;
        lives = 3;
        maxLives = 3;
        currentRoom = 0;
        state = STATE_PLAYING;

        upgPierce = false;
        upgBounce = false;
        upgShieldStart = false;
        upgMagnet = false;
        upgDouble = 0;
        upgTriple = 0;
        upgBombPerRoom = 0;
        upgFireRateMul = 1f;
        upgSpeedMul = 1f;
        upgCaptureMul = 1f;
        for (int i = 0; i < UPG_COUNT; i++) upgradeTaken[i] = false;
        bombsLeft = 0;
        speedBuff = 0f;
        doubleShotBuff = 0f;
        comboCount = 0;
        comboTimer = 0f;

        roomSequence[0] = ROOM_CLEAR;
        roomSequence[5] = ROOM_BOSS;

        enterRoom(0);
    }

    private void enterRoom(int idx) {
        currentRoom = idx;
        roomType = roomSequence[idx];
        bombsLeft = upgBombPerRoom;

        // 地图
        int density;
        if (roomType == ROOM_BOSS) density = 18;
        else if (roomType == ROOM_POINT) density = 22;
        else if (roomType == ROOM_ELITE) density = 22;
        else density = 28;
        generateMap(idx * 7919 + 13 + roomType * 131, density);
        terrainDirty = true;

        // 清场
        for (int i = 0; i < MAX_TANKS; i++) tanks[i].reset();
        for (int i = 0; i < MAX_BULLETS; i++) bullets[i].alive = false;
        for (int i = 0; i < MAX_PARTICLES; i++) particles[i].alive = false;
        for (int i = 0; i < MAX_PROPS; i++) props[i].alive = false;
        pointCount = 0;

        // 按房间类型初始化
        if (roomType == ROOM_POINT) {
            initPoints(2);
            spawnEnemies(3);
            computeDistanceFields();
        } else if (roomType == ROOM_ELITE) {
            spawnEnemies(2);
            spawnElite();
        } else if (roomType == ROOM_BOSS) {
            spawnBoss();
        } else {
            int n = 3 + currentRoom;
            if (n > 6) n = 6;
            spawnEnemies(n);
        }

        // 玩家出生
        player.reset();
        player.isPlayer = true;
        player.alive = true;
        player.col = PLAYER_SPAWN_C;
        player.row = PLAYER_SPAWN_R;
        player.dir = UP;
        player.shield = upgShieldStart ? 3.0f : SHIELD_TIME;

        refreshHudStrings();
        state = STATE_PLAYING;
    }

    private void refreshHudStrings() {
        scoreStr = Integer.toString(score);
        livesStr = Integer.toString(Math.max(0, lives));
        roomStr = (currentRoom + 1) + "/" + MAX_ROOMS;
        comboStr = comboCount >= 2 ? "×" + comboCount : "";
        int captured = 0;
        for (int i = 0; i < pointCount; i++) if (points[i].owner == 0) captured++;
        pointStr = captured + "/" + pointCount;
    }

    // ==================== 地图生成 ====================

    private void generateMap(int seed, int attempts) {
        rngState = seed ^ (int) 0x5DEECE66DL;

        for (int r = 0; r < ROWS; r++)
            for (int c = 0; c < COLS; c++)
                map[r][c] = T_EMPTY;

        for (int a = 0; a < attempts; a++) {
            int shape = (int) (rnd() * 5);
            int cc = 2 + (int) (rnd() * (COLS - 5));
            int cr = 2 + (int) (rnd() * (ROWS - 5));
            byte type = rnd() < 0.15f ? T_STEEL : T_BRICK;

            switch (shape) {
                case 0: placeBlock(cc, cr, 2, 2, type); break;
                case 1: placeBlock(cc, cr, 3, 1, type); break;
                case 2: placeBlock(cc, cr, 1, 3, type); break;
                case 3: placeBlock(cc, cr, 2, 1, type);
                        placeBlock(cc, cr + 1, 1, 1, type); break;
                default: placeBlock(cc, cr, 3, 2, type); break;
            }
        }

        // 关键区域清空
        clearArea(PLAYER_SPAWN_C, PLAYER_SPAWN_R, 2);
        for (int i = 0; i < ENEMY_SPAWN_C.length; i++)
            clearArea(ENEMY_SPAWN_C[i], 0, 1);
        for (int i = 0; i < POINT_CANDIDATES.length; i++)
            clearArea(POINT_CANDIDATES[i][0], POINT_CANDIDATES[i][1], 2);

        if (!isMapConnected()) clearCorridor();
    }

    private void placeBlock(int cc, int cr, int w, int h, byte type) {
        for (int r = cr; r < cr + h && r < ROWS; r++)
            for (int c = cc; c < cc + w && c < COLS; c++)
                if (r >= 0 && c >= 0) map[r][c] = type;
    }

    private void clearArea(int pc, int pr, int radius) {
        for (int r = pr - radius; r <= pr + radius; r++)
            for (int c = pc - radius; c <= pc + radius; c++)
                if (r >= 0 && r < ROWS && c >= 0 && c < COLS) map[r][c] = T_EMPTY;
    }

    private void clearCorridor() {
        for (int r = 0; r < ROWS; r++) map[r][PLAYER_SPAWN_C] = T_EMPTY;
        for (int c = 0; c < COLS; c++) map[PLAYER_SPAWN_R - 2][c] = T_EMPTY;
    }

    private boolean isMapConnected() {
        for (int r = 0; r < ROWS; r++)
            for (int c = 0; c < COLS; c++)
                bfsVisited[r][c] = false;

        int head = 0, tail = 0;
        bfsQueueC[tail] = PLAYER_SPAWN_C;
        bfsQueueR[tail] = PLAYER_SPAWN_R;
        tail++;
        bfsVisited[PLAYER_SPAWN_R][PLAYER_SPAWN_C] = true;

        while (head < tail) {
            int c = bfsQueueC[head];
            int r = bfsQueueR[head];
            head++;
            for (int d = 0; d < 4; d++) {
                int nc = c + DX[d];
                int nr = r + DY[d];
                if (nc < 0 || nc >= COLS || nr < 0 || nr >= ROWS) continue;
                if (bfsVisited[nr][nc]) continue;
                if (map[nr][nc] != T_EMPTY) continue;
                bfsVisited[nr][nc] = true;
                bfsQueueC[tail] = nc;
                bfsQueueR[tail] = nr;
                tail++;
            }
        }

        for (int i = 0; i < MAX_POINTS; i++) {
            if (pointCount > i && !bfsVisited[pointRow[i]][pointCol[i]]) return false;
        }
        for (int i = 0; i < ENEMY_SPAWN_C.length; i++) {
            if (!bfsVisited[0][ENEMY_SPAWN_C[i]]) return false;
        }
        return true;
    }

    // ==================== 据点初始化 + 距离场 ====================

    private void initPoints(int count) {
        pointCount = count;
        for (int i = 0; i < count; i++) {
            int pick;
            boolean dup;
            int guard = 0;
            do {
                pick = (int) (rnd() * POINT_CANDIDATES.length);
                dup = false;
                for (int j = 0; j < i; j++) if (pointCol[j] == POINT_CANDIDATES[pick][0] && pointRow[j] == POINT_CANDIDATES[pick][1]) { dup = true; break; }
                guard++;
            } while (dup && guard < 20);

            pointCol[i] = POINT_CANDIDATES[pick][0];
            pointRow[i] = POINT_CANDIDATES[pick][1];

            Point pt = points[i];
            pt.x = MAP_X + (pointCol[i] + 0.5f) * TILE;
            pt.y = MAP_Y + (pointRow[i] + 0.5f) * TILE;
            pt.progress = 0f;
            pt.owner = -1;
            pt.playerIn = false;
            pt.enemyIn = false;
        }
    }

    private void computeDistanceFields() {
        for (int i = 0; i < pointCount; i++) {
            computeDistanceField(i, pointCol[i], pointRow[i]);
        }
    }

    private void computeDistanceField(int pointIdx, int startC, int startR) {
        int base = pointIdx * ROWS * COLS;
        for (int k = 0; k < ROWS * COLS; k++) distToPoint[base + k] = 9999;

        int head = 0, tail = 0;
        bfsQueueC[tail] = startC;
        bfsQueueR[tail] = startR;
        tail++;
        distToPoint[base + startR * COLS + startC] = 0;

        while (head < tail) {
            int c = bfsQueueC[head];
            int r = bfsQueueR[head];
            head++;
            int d = distToPoint[base + r * COLS + c];
            for (int dir = 0; dir < 4; dir++) {
                int nc = c + DX[dir];
                int nr = r + DY[dir];
                if (nc < 0 || nc >= COLS || nr < 0 || nr >= ROWS) continue;
                if (map[nr][nc] != T_EMPTY) continue;
                int idx = base + nr * COLS + nc;
                if (distToPoint[idx] <= d + 1) continue;
                distToPoint[idx] = d + 1;
                bfsQueueC[tail] = nc;
                bfsQueueR[tail] = nr;
                tail++;
            }
        }
    }

    // ==================== 敌人生成 ====================

    private void spawnEnemies(int count) {
        for (int i = 0; i < count; i++) {
            int type = pickEnemyType();
            spawnEnemyAt(type);
        }
    }

    private int pickEnemyType() {
        float r = rnd();
        if (r < 0.55f) return ENEMY_NORMAL;
        if (r < 0.78f) return ENEMY_FAST;
        return ENEMY_ARMOR;
    }

    private void spawnEnemyAt(int type) {
        for (int i = 1; i < MAX_TANKS; i++) {
            Tank t = tanks[i];
            if (!t.alive) {
                t.reset();
                t.isPlayer = false;
                t.alive = true;
                t.type = type;
                if (type == ENEMY_ARMOR) { t.hp = 3; t.maxHp = 3; }
                else { t.hp = 1; t.maxHp = 1; }

                for (int tries = 0; tries < 30; tries++) {
                    int c = ENEMY_SPAWN_C[(int) (rnd() * 3)];
                    int r = 0;
                    if (canSpawnAt(c, r)) {
                        t.col = c; t.row = r;
                        t.dir = DOWN;
                        t.fireCd = 1.2f + rnd() * 1.4f;
                        t.aiTimer = 0.5f + rnd() * 0.8f;
                        return;
                    }
                }
                return;
            }
        }
    }

    private void spawnElite() {
        for (int i = 1; i < MAX_TANKS; i++) {
            Tank t = tanks[i];
            if (!t.alive) {
                t.reset();
                t.isPlayer = false;
                t.alive = true;
                t.type = ENEMY_ELITE;
                t.hp = 5;
                t.maxHp = 5;
                t.shield = 2.0f;
                for (int tries = 0; tries < 30; tries++) {
                    int c = ENEMY_SPAWN_C[(int) (rnd() * 3)];
                    int r = 0;
                    if (canSpawnAt(c, r)) {
                        t.col = c; t.row = r;
                        t.dir = DOWN;
                        t.fireCd = 1.0f + rnd() * 0.8f;
                        t.aiTimer = 0.5f + rnd() * 0.8f;
                        return;
                    }
                }
                return;
            }
        }
    }

    private void spawnBoss() {
        for (int i = 1; i < MAX_TANKS; i++) {
            Tank t = tanks[i];
            if (!t.alive) {
                t.reset();
                t.isPlayer = false;
                t.alive = true;
                t.type = ENEMY_BOSS;
                t.hp = 12;
                t.maxHp = 12;
                t.col = 12;
                t.row = 2;
                t.dir = DOWN;
                t.fireCd = 1.5f;
                t.aiTimer = 1.0f;
                return;
            }
        }
    }

    private boolean canSpawnAt(int c, int r) {
        if (r < 0 || r >= ROWS || c < 0 || c >= COLS) return false;
        if (map[r][c] != T_EMPTY) return false;
        for (int i = 0; i < MAX_TANKS; i++) {
            Tank o = tanks[i];
            if (!o.alive) continue;
            if (o.col == c && o.row == r) return false;
        }
        return true;
    }

    // ==================== 输入 ====================

    public boolean onKeyDown(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP:
                if (state == STATE_PLAYING) heldDir = UP;
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (state == STATE_PLAYING) heldDir = DOWN;
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (state == STATE_ROOM_CLEAR) {
                    doorChoiceIndex = (doorChoiceIndex + 1) % 2;
                } else if (state == STATE_UPGRADE) {
                    upgradeIndex = (upgradeIndex + upgradeChoiceCount - 1) % upgradeChoiceCount;
                } else if (state == STATE_PLAYING) {
                    heldDir = LEFT;
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (state == STATE_ROOM_CLEAR) {
                    doorChoiceIndex = (doorChoiceIndex + 1) % 2;
                } else if (state == STATE_UPGRADE) {
                    upgradeIndex = (upgradeIndex + 1) % upgradeChoiceCount;
                } else if (state == STATE_PLAYING) {
                    heldDir = RIGHT;
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_BUTTON_A:
                confirmDown = true;
                handleConfirm();
                return true;
            case KeyEvent.KEYCODE_MENU:
                if (state == STATE_PLAYING) {
                    // 遥控器菜单键用作炸弹（如果有的话），否则无操作；返回键留给宿主返回栈
                    if (bombsLeft > 0) {
                        triggerBomb();
                        bombsLeft--;
                    }
                }
                return true;
        }
        return false;
    }

    private void handleConfirm() {
        switch (state) {
            case STATE_TITLE:
                enterGame();
                break;
            case STATE_ROOM_CLEAR:
                roomSequence[currentRoom + 1] = doorChoices[doorChoiceIndex];
                rollUpgradeChoices();
                break;
            case STATE_UPGRADE:
                applyUpgrade(upgradeChoices[upgradeIndex]);
                state = STATE_TRANSITION;
                transitionTimer = 0.15f;
                break;
            case STATE_GAME_OVER:
            case STATE_WIN:
                enterGame();
                break;
            case STATE_PLAYING:
                // 确认键在 PLAYING 时用于开火（由 updatePlayer 处理）
                break;
        }
    }

    public boolean onKeyUp(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP:    if (heldDir == UP)    heldDir = -1; return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:  if (heldDir == DOWN)  heldDir = -1; return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:  if (heldDir == LEFT)  heldDir = -1; return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: if (heldDir == RIGHT) heldDir = -1; return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_BUTTON_A:
                confirmDown = false; return true;
        }
        return false;
    }

    // ==================== 主循环 ====================

    public void draw(Canvas c, long now) {
        ensureResources();

        float dt;
        if (lastFrame == 0L) {
            lastFrame = now; dt = 0f;
        } else {
            dt = Math.min(0.05f, Math.max(0f, (now - lastFrame) / 1000f));
            lastFrame = now;
        }

        step(dt);

        if (terrainDirty) rebuildTerrain();

        // ---- 绘制 ----
        if (state == STATE_TITLE) {
            c.drawBitmap(bgBitmap, 0, 0, null);
            drawTitle(c);
            return;
        }
        if (state == STATE_TRANSITION) {
            c.drawBitmap(bgBitmap, 0, 0, null);
            drawTransition(c);
            return;
        }

        c.drawBitmap(bgBitmap, 0, 0, null);
        c.drawBitmap(terrainBitmap, MAP_X, MAP_Y, null);

        drawPoints(c);
        drawProps(c);
        drawTanks(c);
        drawBullets(c);
        drawParticles(c);
        drawHud(c);

        if (state == STATE_ROOM_CLEAR) drawRoomClearUI(c);
        else if (state == STATE_UPGRADE) drawUpgradeUI(c);
        else if (state == STATE_GAME_OVER) drawGameOverOverlay(c);
        else if (state == STATE_WIN) drawWinOverlay(c);
    }

    // ==================== 资源 ====================

    private void ensureResources() {
        if (bgBitmap != null) return;

        bgBitmap = Bitmap.createBitmap(VIEW_W, VIEW_H, Bitmap.Config.ARGB_8888);
        Canvas bc = new Canvas(bgBitmap);
        Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);

        bp.setShader(new LinearGradient(0, 0, 0, VIEW_H, 0xFF101822, 0xFF05080D, Shader.TileMode.CLAMP));
        bc.drawRect(0, 0, VIEW_W, VIEW_H, bp);
        bp.setShader(null);
        bp.setColor(0xFF0A1018);
        bc.drawRect(MAP_X, MAP_Y, MAP_X + MAP_W, MAP_Y + MAP_H, bp);

        terrainBitmap = Bitmap.createBitmap(MAP_W, MAP_H, Bitmap.Config.ARGB_8888);
        terrainCanvas = new Canvas(terrainBitmap);
        terrainDirty = true;
    }

    private void rebuildTerrain() {
        terrainDirty = false;
        terrainCanvas.drawColor(0xFF0B1119);

        pFill.setStyle(Paint.Style.FILL);
        pFill.setShader(null);
        pFill.setColor(0x0DFFFFFF);
        for (int i = 1; i < COLS; i++)
            terrainCanvas.drawRect(i * TILE - 0.5f, 0, i * TILE + 0.5f, MAP_H, pFill);
        for (int i = 1; i < ROWS; i++)
            terrainCanvas.drawRect(0, i * TILE - 0.5f, MAP_W, i * TILE + 0.5f, pFill);

        for (int r = 0; r < ROWS; r++)
            for (int c = 0; c < COLS; c++)
                if (map[r][c] == T_BRICK) drawBrickTile(c, r);
        for (int r = 0; r < ROWS; r++)
            for (int c = 0; c < COLS; c++)
                if (map[r][c] == T_STEEL) drawSteelTile(c, r);

        pFill.setStyle(Paint.Style.FILL);
        pFill.setShader(null);
    }

    private void drawBrickTile(int col, int row) {
        float x = col * TILE, y = row * TILE;
        float h = TILE * 0.5f;
        pFill.setStyle(Paint.Style.FILL);
        pFill.setColor(0xFF8A4A22);
        terrainCanvas.drawRect(x, y, x + TILE, y + TILE, pFill);
        pFill.setColor(0xFFC97A3E);
        terrainCanvas.drawRect(x + 2, y + 2, x + h - 2, y + h - 2, pFill);
        terrainCanvas.drawRect(x + h + 2, y + 2, x + TILE - 2, y + h - 2, pFill);
        terrainCanvas.drawRect(x + 2, y + h + 2, x + h - 2, y + TILE - 2, pFill);
        terrainCanvas.drawRect(x + h + 2, y + h + 2, x + TILE - 2, y + TILE - 2, pFill);
    }

    private void drawSteelTile(int col, int row) {
        float x = col * TILE, y = row * TILE;
        pFill.setStyle(Paint.Style.FILL);
        pFill.setColor(0xFF6E7681);
        terrainCanvas.drawRect(x, y, x + TILE, y + TILE, pFill);
        pFill.setColor(0xFF9AA3B0);
        terrainCanvas.drawRect(x + 3, y + 3, x + TILE - 3, y + TILE - 3, pFill);
        pFill.setColor(0xFF4A525C);
        terrainCanvas.drawRect(x + 13, y + 13, x + TILE - 13, y + TILE - 13, pFill);
    }

    // ==================== 逻辑 ====================

    private void step(float dt) {
        switch (state) {
            case STATE_PLAYING:
                updateBuffs(dt);
                updateCombo(dt);
                updatePlayer(dt);
                updateEnemies(dt);
                updateBullets(dt);
                updateParticles(dt);
                updateProps(dt);
                if (roomType == ROOM_POINT) updatePoints(dt);
                checkRoomClear();
                break;
            case STATE_TRANSITION:
                transitionTimer -= dt;
                if (transitionTimer <= 0f) enterRoom(currentRoom + 1);
                break;
            case STATE_GAME_OVER:
            case STATE_WIN:
                updateParticles(dt);
                break;
        }
    }

    private void updateBuffs(float dt) {
        if (speedBuff > 0f) speedBuff -= dt;
        if (doubleShotBuff > 0f) doubleShotBuff -= dt;
        if (player.shield > 0f) player.shield -= dt;
    }

    private void updateCombo(float dt) {
        if (comboTimer > 0f) {
            comboTimer -= dt;
            if (comboTimer <= 0f) {
                comboCount = 0;
                refreshHudStrings();
            }
        }
    }

    private float playerSpeed() {
        return TANK_SPEED * upgSpeedMul * (speedBuff > 0f ? 1.4f : 1.0f);
    }

    private void updatePlayer(float dt) {
        if (!player.alive) {
            if (lives > 0) {
                player.respawnTimer -= dt;
                if (player.respawnTimer <= 0f) spawnPlayer();
            }
            return;
        }
        if (player.fireCd > 0f) player.fireCd -= dt;

        float pspd = playerSpeed();
        if (player.moving) {
            player.prog += pspd * dt;
            if (player.prog >= 1f) {
                player.col += DX[player.dir];
                player.row += DY[player.dir];
                player.prog = 0f;
                player.moving = false;
            }
        }
        if (!player.moving && heldDir >= 0) {
            if (player.dir != heldDir) player.dir = heldDir;
            if (canEnter(player, player.col + DX[player.dir], player.row + DY[player.dir])) {
                player.moving = true;
            }
        }

        if (confirmDown && player.fireCd <= 0f) {
            int playerBullets = 0;
            for (int i = 0; i < MAX_BULLETS; i++)
                if (bullets[i].alive && bullets[i].fromPlayer) playerBullets++;
            int limit = 1 + upgDouble + (doubleShotBuff > 0f ? 1 : 0);
            if (playerBullets < limit) {
                if (upgTriple > 0) shootTriple(player);
                else shoot(player);
                player.fireCd = PLAYER_FIRE_CD / upgFireRateMul;
            }
        }
    }

    private void spawnPlayer() {
        player.reset();
        player.isPlayer = true;
        player.alive = true;
        player.col = PLAYER_SPAWN_C;
        player.row = PLAYER_SPAWN_R;
        player.dir = UP;
        player.shield = upgShieldStart ? 3.0f : SHIELD_TIME;
    }

    // ---------- 敌人 ----------

    private float enemySpeed() {
        return Math.min(ENEMY_SPEED_MAX, ENEMY_SPEED_BASE + currentRoom * ENEMY_SPEED_GAIN);
    }

    private float enemyFireCd() {
        return Math.max(ENEMY_FIRE_MIN, ENEMY_FIRE_BASE - currentRoom * ENEMY_FIRE_GAIN);
    }

    private void updateEnemies(float dt) {
        float baseSpeed = enemySpeed();
        for (int i = 1; i < MAX_TANKS; i++) {
            Tank t = tanks[i];
            if (!t.alive) continue;
            if (t.shield > 0f) t.shield -= dt;
            if (t.fireCd > 0f) t.fireCd -= dt;

            float spd = baseSpeed;
            if (t.type == ENEMY_FAST) spd = baseSpeed * 1.35f;
            else if (t.type == ENEMY_ARMOR) spd = baseSpeed * 0.85f;
            else if (t.type == ENEMY_BOSS) spd = 1.8f;
            else if (t.type == ENEMY_ELITE) spd = baseSpeed * 1.1f;

            if (t.moving) {
                t.prog += spd * dt;
                if (t.prog >= 1f) {
                    t.col += DX[t.dir];
                    t.row += DY[t.dir];
                    t.prog = 0f;
                    t.moving = false;
                }
            }
            if (!t.moving) {
                t.aiTimer -= dt;
                int want;
                if (t.aiTimer <= 0f || !canEnter(t, t.col + DX[t.dir], t.row + DY[t.dir])) {
                    want = chooseEnemyDir(t);
                    t.aiTimer = 0.3f + rnd() * 0.4f;
                } else {
                    want = t.dir;
                }
                if (want >= 0) {
                    t.dir = want;
                    if (canEnter(t, t.col + DX[t.dir], t.row + DY[t.dir])) {
                        t.moving = true;
                    }
                }
            }

            if (t.fireCd <= 0f) {
                if (t.type == ENEMY_BOSS) {
                    fireBoss(t);
                    t.fireCd = 1.2f + rnd() * 0.6f;
                } else if (t.type == ENEMY_ELITE) {
                    shoot(t);
                    t.fireCd = enemyFireCd() * 0.7f;
                } else {
                    shoot(t);
                    t.fireCd = enemyFireCd() * (0.6f + rnd() * 0.8f);
                }
            }
        }
    }

    private void fireBoss(Tank t) {
        // 轮换模式：单发 → 三向 → 追踪
        if (t.fireCd > 1.5f) {
            // 三向散射
            for (int d = 0; d < 4; d++) {
                if (d == ((t.dir + 2) & 3)) continue;
                Bullet b = obtainBullet();
                if (b == null) return;
                b.alive = true;
                b.dir = d;
                b.fromPlayer = false;
                b.x = t.px() + DX[d] * 26f;
                b.y = t.py() + DY[d] * 26f;
                b.vx = DX[d] * BULLET_SPEED * 0.85f;
                b.vy = DY[d] * BULLET_SPEED * 0.85f;
                b.life = 3.0f;
                b.bounced = false;
            }
        } else if (player.alive) {
            // 追踪：瞄准玩家
            float dx = player.px() - t.px();
            float dy = player.py() - t.py();
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len < 1f) len = 1f;
            Bullet b = obtainBullet();
            if (b == null) return;
            b.alive = true;
            b.dir = 0;
            b.fromPlayer = false;
            b.x = t.px();
            b.y = t.py();
            b.vx = dx / len * BULLET_SPEED * 0.75f;
            b.vy = dy / len * BULLET_SPEED * 0.75f;
            b.life = 3.0f;
            b.bounced = false;
        } else {
            shoot(t);
        }
    }

    private int chooseEnemyDir(Tank t) {
        // 1. 据点房，已在据点内
        if (roomType == ROOM_POINT) {
            for (int i = 0; i < pointCount; i++) {
                Point pt = points[i];
                if (inPoint(t, pt)) {
                    if (pt.owner == 0) return dirTowards(t, pt.x, pt.y);
                    if (pt.owner == -1) return -1;   // 原地占点
                }
            }
        }

        // 2. 玩家在 3 格内 → 追击
        if (player.alive) {
            float dx = player.px() - t.px();
            float dy = player.py() - t.py();
            float range = 3f * TILE;
            if (dx * dx + dy * dy < range * range) {
                return dirTowards(t, player.px(), player.py());
            }
        }

        // 3. 玩家正在占某据点 → 回防
        if (roomType == ROOM_POINT && player.alive) {
            for (int i = 0; i < pointCount; i++) {
                Point pt = points[i];
                if (pt.owner != 0 && pt.playerIn) {
                    int dir = dirByDistanceField(t, i);
                    if (dir >= 0) return dir;
                }
            }
        }

        // 4. 据点房，向最近未占领据点移动
        if (roomType == ROOM_POINT) {
            int bestPoint = -1;
            int bestDist = 9999;
            for (int i = 0; i < pointCount; i++) {
                if (points[i].owner == 1) continue;
                int d = distToPoint[i * ROWS * COLS + t.row * COLS + t.col];
                if (d < bestDist) { bestDist = d; bestPoint = i; }
            }
            if (bestPoint >= 0) {
                int dir = dirByDistanceField(t, bestPoint);
                if (dir >= 0) return dir;
            }
        }

        // 5. 追玩家
        if (player.alive) {
            return dirTowards(t, player.px(), player.py());
        }

        return randomDir(t);
    }

    private int dirTowards(Tank t, float tx, float ty) {
        int back = (t.dir + 2) & 3;
        int best = -1;
        float bestScore = -Float.MAX_VALUE;
        float tdx = tx - t.px();
        float tdy = ty - t.py();
        for (int d = 0; d < 4; d++) {
            if (d == back) continue;
            if (!canEnter(t, t.col + DX[d], t.row + DY[d])) continue;
            float score = DX[d] * tdx + DY[d] * tdy;
            score += rnd() * 0.3f;
            if (score > bestScore) { bestScore = score; best = d; }
        }
        return best;
    }

    private int dirByDistanceField(Tank t, int pointIdx) {
        int base = pointIdx * ROWS * COLS;
        int curDist = distToPoint[base + t.row * COLS + t.col];
        if (curDist >= 9999) return -1;

        int bestDir = -1;
        int bestNDist = curDist;
        int back = (t.dir + 2) & 3;
        for (int d = 0; d < 4; d++) {
            if (d == back && rnd() < 0.6f) continue;
            int nc = t.col + DX[d];
            int nr = t.row + DY[d];
            if (!canEnter(t, nc, nr)) continue;
            int nd = distToPoint[base + nr * COLS + nc];
            if (nd < bestNDist) { bestNDist = nd; bestDir = d; }
        }
        return bestDir;
    }

    private int randomDir(Tank t) {
        int back = (t.dir + 2) & 3;
        int best = -1;
        float bestScore = -1f;
        for (int d = 0; d < 4; d++) {
            if (d == back) continue;
            if (!canEnter(t, t.col + DX[d], t.row + DY[d])) continue;
            float s = rnd();
            if (s > bestScore) { bestScore = s; best = d; }
        }
        return best;
    }

    private int countEnemiesAlive() {
        int n = 0;
        for (int i = 1; i < MAX_TANKS; i++) if (tanks[i].alive) n++;
        return n;
    }

    private boolean canEnter(Tank self, int c, int r) {
        if (c < 0 || c >= COLS || r < 0 || r >= ROWS) return false;
        if (map[r][c] != T_EMPTY) return false;
        for (int i = 0; i < MAX_TANKS; i++) {
            Tank o = tanks[i];
            if (o == null || !o.alive || o == self) continue;
            if (o.col == c && o.row == r) return false;
            if (o.moving && o.col + DX[o.dir] == c && o.row + DY[o.dir] == r) return false;
        }
        return true;
    }

    // ---------- 据点 ----------

    private void updatePoints(float dt) {
        for (int i = 0; i < pointCount; i++) {
            Point pt = points[i];
            pt.playerIn = false;
            pt.enemyIn = false;

            if (player.alive && inPoint(player, pt)) pt.playerIn = true;
            for (int k = 1; k < MAX_TANKS; k++) {
                Tank t = tanks[k];
                if (t.alive && inPoint(t, pt)) { pt.enemyIn = true; break; }
            }

            float delta = 0f;
            if (pt.playerIn && !pt.enemyIn) delta = dt / (PLAYER_CAPTURE_T / upgCaptureMul);
            else if (pt.enemyIn && !pt.playerIn) delta = -dt / ENEMY_CAPTURE_T;

            pt.progress += delta;
            if (pt.progress > 1f) pt.progress = 1f;
            if (pt.progress < -1f) pt.progress = -1f;

            if (pt.progress >= 1f) pt.owner = 0;
            else if (pt.progress <= -1f) pt.owner = 1;
            else pt.owner = -1;
        }
    }

    private boolean inPoint(Tank t, Point pt) {
        float dx = t.px() - pt.x;
        float dy = t.py() - pt.y;
        return dx * dx + dy * dy <= POINT_RADIUS * POINT_RADIUS;
    }

    private boolean allPointsCaptured() {
        for (int i = 0; i < pointCount; i++) if (points[i].owner != 0) return false;
        return true;
    }

    // ---------- 道具 ----------

    private void updateProps(float dt) {
        for (int i = 0; i < MAX_PROPS; i++) {
            Prop p = props[i];
            if (!p.alive) continue;
            p.life -= dt;
            if (p.life <= 0f) { p.alive = false; continue; }

            if (player.alive) {
                float dx = player.px() - p.x;
                float dy = player.py() - p.y;
                float range = upgMagnet ? 3f * TILE : 32f;
                if (dx * dx + dy * dy < range * range) {
                    applyProp(p);
                    p.alive = false;
                }
            }
        }
    }

    private void spawnPropAt(float x, float y) {
        for (int i = 0; i < MAX_PROPS; i++) {
            Prop p = props[i];
            if (!p.alive) {
                p.alive = true;
                p.type = (int) (rnd() * 4);
                p.x = x;
                p.y = y;
                p.life = PROP_LIFE;
                return;
            }
        }
    }

    private void applyProp(Prop p) {
        switch (p.type) {
            case PROP_SPEED:  speedBuff = PROP_SPEED_DUR; score += 30; break;
            case PROP_SHIELD: player.shield = Math.max(player.shield, PROP_SHIELD_DUR); score += 30; break;
            case PROP_DOUBLE: doubleShotBuff = PROP_DOUBLE_DUR; score += 30; break;
            case PROP_BOMB:   triggerBomb(); score += 50; break;
        }
        spawnExplosion(p.x, p.y, 8);
        refreshHudStrings();
    }

    private void triggerBomb() {
        for (int i = 1; i < MAX_TANKS; i++) {
            Tank t = tanks[i];
            if (!t.alive) continue;
            if (t.type == ENEMY_BOSS) {
                t.hp -= 4;
                spawnExplosion(t.px(), t.py(), 6);
                if (t.hp <= 0) killTank(t);
            } else {
                killTank(t);
            }
        }
    }

    // ---------- 子弹 ----------

    private Bullet obtainBullet() {
        for (int i = 0; i < MAX_BULLETS; i++) {
            if (!bullets[i].alive) return bullets[i];
        }
        return null;
    }

    private void shoot(Tank t) {
        Bullet b = obtainBullet();
        if (b == null) return;
        b.alive = true;
        b.dir = t.dir;
        b.fromPlayer = t.isPlayer;
        b.x = t.px() + DX[t.dir] * 26f;
        b.y = t.py() + DY[t.dir] * 26f;
        b.vx = DX[t.dir] * BULLET_SPEED;
        b.vy = DY[t.dir] * BULLET_SPEED;
        b.life = 3.0f;
        b.bounced = false;
        b.pierce = upgPierce && t.isPlayer ? 1 : 0;
    }

    private void shootTriple(Tank t) {
        // 以当前方向为中心，左右各偏 30 度
        int d0 = t.dir;
        int[] dirs = {d0, (d0 + 1) & 3, (d0 + 3) & 3};
        for (int i = 0; i < 3; i++) {
            Bullet b = obtainBullet();
            if (b == null) return;
            int d = dirs[i];
            b.alive = true;
            b.dir = d;
            b.fromPlayer = t.isPlayer;
            b.x = t.px() + DX[d] * 26f;
            b.y = t.py() + DY[d] * 26f;
            b.vx = DX[d] * BULLET_SPEED;
            b.vy = DY[d] * BULLET_SPEED;
            b.life = 3.0f;
            b.bounced = false;
            b.pierce = upgPierce && t.isPlayer ? 1 : 0;
        }
    }

    private void updateBullets(float dt) {
        for (int i = 0; i < MAX_BULLETS; i++) {
            Bullet b = bullets[i];
            if (!b.alive) continue;

            b.life -= dt;
            if (b.life <= 0f) { b.alive = false; continue; }

            float nx = b.x + b.vx * dt;
            float ny = b.y + b.vy * dt;

            int c = (int) ((nx - MAP_X) / TILE);
            int r = (int) ((ny - MAP_Y) / TILE);
            if (c < 0 || c >= COLS || r < 0 || r >= ROWS) {
                b.alive = false;
                continue;
            }
            byte tile = map[r][c];
            if (tile == T_BRICK) {
                if (upgBounce && b.fromPlayer && !b.bounced) {
                    if (b.vx != 0) b.vx = -b.vx; else b.vy = -b.vy;
                    b.bounced = true;
                    b.x = nx - b.vx * dt;
                    b.y = ny - b.vy * dt;
                    continue;
                }
                map[r][c] = T_EMPTY;
                terrainDirty = true;
                b.alive = false;
                spawnExplosion(nx, ny, 5);
                continue;
            }
            if (tile == T_STEEL) {
                if (upgBounce && b.fromPlayer && !b.bounced) {
                    if (b.vx != 0) b.vx = -b.vx; else b.vy = -b.vy;
                    b.bounced = true;
                    b.x = nx - b.vx * dt;
                    b.y = ny - b.vy * dt;
                    continue;
                }
                b.alive = false;
                spawnExplosion(nx, ny, 3);
                continue;
            }

            b.x = nx;
            b.y = ny;

            boolean hit = false;
            for (int k = 0; k < MAX_TANKS; k++) {
                Tank t = tanks[k];
                if (!t.alive) continue;
                if (t.isPlayer == b.fromPlayer) continue;
                if (t.shield > 0f) continue;
                float dx = nx - t.px();
                float dy = ny - t.py();
                if (dx > -24f && dx < 24f && dy > -24f && dy < 24f) {
                    if (b.pierce > 0) {
                        b.pierce--;
                        hitTank(t);
                        // 子弹继续
                    } else {
                        b.alive = false;
                        hitTank(t);
                        hit = true;
                    }
                    break;
                }
            }
            if (hit) continue;
        }
    }

    private void hitTank(Tank t) {
        if (t.isPlayer) {
            t.alive = false;
            t.moving = false;
            t.prog = 0f;
            spawnExplosion(t.px(), t.py(), 12);
            lives--;
            refreshHudStrings();
            if (lives <= 0) {
                state = STATE_GAME_OVER;
            } else {
                player.respawnTimer = RESPAWN_DELAY;
            }
            return;
        }

        // 敌人
        t.hp--;
        if (t.hp > 0) {
            spawnExplosion(t.px(), t.py(), 3);
            return;
        }
        killTank(t);
    }

    private void killTank(Tank t) {
        if (!t.alive) return;
        t.alive = false;
        t.moving = false;
        t.prog = 0f;
        spawnExplosion(t.px(), t.py(), 12);

        if (t.type == ENEMY_ELITE) {
            spawnPropAt(t.px(), t.py());
        }

        comboCount++;
        comboTimer = COMBO_WINDOW;
        if (comboCount > COMBO_MAX) comboCount = COMBO_MAX;
        score += 100 * comboCount;
        refreshHudStrings();
    }

    // ---------- 粒子 ----------

    private void spawnExplosion(float x, float y, int count) {
        for (int i = 0; i < count; i++) {
            Particle p = obtainParticle();
            p.alive = true;
            p.x = x;
            p.y = y;
            float a = rnd() * 6.2831853f;
            float sp = 60f + rnd() * 190f;
            p.vx = (float) Math.cos(a) * sp;
            p.vy = (float) Math.sin(a) * sp;
            p.life = 0.30f + rnd() * 0.35f;
        }
    }

    private Particle obtainParticle() {
        for (int i = 0; i < MAX_PARTICLES; i++) {
            int idx = (particleCursor + i) % MAX_PARTICLES;
            if (!particles[idx].alive) {
                particleCursor = (idx + 1) % MAX_PARTICLES;
                return particles[idx];
            }
        }
        int idx = particleCursor;
        particleCursor = (particleCursor + 1) % MAX_PARTICLES;
        return particles[idx];
    }

    private void updateParticles(float dt) {
        for (int i = 0; i < MAX_PARTICLES; i++) {
            Particle p = particles[i];
            if (!p.alive) continue;
            p.life -= dt;
            if (p.life <= 0f) { p.alive = false; continue; }
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.vx *= 0.93f;
            p.vy *= 0.93f;
        }
    }

    // ---------- 房间清场 / 流程 ----------

    private void checkRoomClear() {
        boolean cleared;
        if (roomType == ROOM_POINT) cleared = allPointsCaptured();
        else cleared = countEnemiesAlive() == 0;

        if (!cleared) return;

        // 回血 Lite
        if (lives < maxLives) lives++;
        refreshHudStrings();

        if (currentRoom >= MAX_ROOMS - 1) {
            state = STATE_WIN;
            return;
        }

        // 生成门选择
        rollDoorChoices();
        doorChoiceIndex = 0;
        state = STATE_ROOM_CLEAR;
    }

    private void rollDoorChoices() {
        int a = pickRoomType();
        int b = pickRoomType();
        int guard = 0;
        while (b == a && guard < 10) { b = pickRoomType(); guard++; }
        doorChoices[0] = a;
        doorChoices[1] = b;
    }

    private int pickRoomType() {
        float r = rnd();
        if (r < 0.40f) return ROOM_CLEAR;
        if (r < 0.70f) return ROOM_POINT;
        return ROOM_ELITE;
    }

    private void rollUpgradeChoices() {
        int available = 0;
        for (int i = 0; i < UPG_COUNT; i++) if (!upgradeTaken[i]) available++;

        if (available == 0) {
            state = STATE_TRANSITION;
            transitionTimer = 0.15f;
            return;
        }

        upgradeChoiceCount = Math.min(3, available);
        int filled = 0;
        for (int tries = 0; tries < 200 && filled < upgradeChoiceCount; tries++) {
            int pick = (int) (rnd() * UPG_COUNT);
            if (upgradeTaken[pick]) continue;
            boolean dup = false;
            for (int i = 0; i < filled; i++) if (upgradeChoices[i] == pick) { dup = true; break; }
            if (dup) continue;
            upgradeChoices[filled++] = pick;
        }
        // 兜底：如果随机抽不满，直接顺序补齐
        for (int i = 0; i < UPG_COUNT && filled < upgradeChoiceCount; i++) {
            if (upgradeTaken[i]) continue;
            boolean dup = false;
            for (int k = 0; k < filled; k++) if (upgradeChoices[k] == i) { dup = true; break; }
            if (!dup) upgradeChoices[filled++] = i;
        }
        upgradeIndex = 0;
        state = STATE_UPGRADE;
    }

    private void applyUpgrade(int upg) {
        upgradeTaken[upg] = true;
        switch (upg) {
            case UPG_PIERCE:       upgPierce = true; break;
            case UPG_DOUBLE:       upgDouble = 1; break;
            case UPG_TRIPLE:       upgTriple = 1; break;
            case UPG_FIRE_RATE:    upgFireRateMul = Math.min(2.5f, upgFireRateMul * 1.25f); break;
            case UPG_MAX_LIVES:    maxLives = Math.min(5, maxLives + 1); lives++; break;
            case UPG_SHIELD_START: upgShieldStart = true; break;
            case UPG_BOUNCE:       upgBounce = true; break;
            case UPG_SPEED:        upgSpeedMul = Math.min(1.6f, upgSpeedMul * 1.2f); break;
            case UPG_CAPTURE:      upgCaptureMul = Math.min(2.0f, upgCaptureMul * 1.3f); break;
            case UPG_MAGNET:       upgMagnet = true; break;
            case UPG_BOMB:         upgBombPerRoom = 1; break;
        }
    }

    // ==================== 绘制 ====================

    private void drawPoints(Canvas c) {
        if (roomType != ROOM_POINT) return;
        pFill.setStyle(Paint.Style.FILL);
        pFill.setShader(null);

        pFill.setColor(0x33FFFFFF);
        for (int i = 0; i < pointCount; i++)
            if (points[i].owner == -1) c.drawCircle(points[i].x, points[i].y, POINT_RADIUS, pFill);
        pFill.setColor(0x664EC3F0);
        for (int i = 0; i < pointCount; i++)
            if (points[i].owner == 0) c.drawCircle(points[i].x, points[i].y, POINT_RADIUS, pFill);
        pFill.setColor(0x66E8703A);
        for (int i = 0; i < pointCount; i++)
            if (points[i].owner == 1) c.drawCircle(points[i].x, points[i].y, POINT_RADIUS, pFill);

        pFill.setColor(0xAAFFFFFF);
        for (int i = 0; i < pointCount; i++)
            c.drawCircle(points[i].x, points[i].y, 5f, pFill);

        for (int i = 0; i < pointCount; i++) {
            Point pt = points[i];
            if (pt.owner >= 0) continue;
            float barW = 84f, barH = 8f;
            float bx = pt.x - barW * 0.5f;
            float by = pt.y - POINT_RADIUS - 18f;
            pFill.setColor(0x88000000);
            c.drawRect(bx, by, bx + barW, by + barH, pFill);
            float prog = pt.progress;
            if (prog > 0.001f) {
                pFill.setColor(0xFF4EC3F0);
                c.drawRect(bx, by, bx + barW * prog, by + barH, pFill);
            } else if (prog < -0.001f) {
                pFill.setColor(0xFFE8703A);
                c.drawRect(bx + barW * (1f + prog), by, bx + barW, by + barH, pFill);
            }
        }
    }

    private void drawProps(Canvas c) {
        pFill.setStyle(Paint.Style.FILL);
        pFill.setShader(null);

        for (int type = 0; type < 4; type++) {
            int color;
            switch (type) {
                case PROP_SPEED:  color = C_PROP_SPEED;  break;
                case PROP_SHIELD: color = C_PROP_SHIELD; break;
                case PROP_DOUBLE: color = C_PROP_DOUBLE; break;
                default:          color = C_PROP_BOMB;   break;
            }
            pFill.setColor(color);
            for (int i = 0; i < MAX_PROPS; i++) {
                Prop p = props[i];
                if (!p.alive || p.type != type) continue;
                if (p.life < 2f && ((int) (p.life * 8) & 1) == 0) continue;
                c.drawRoundRect(p.x - 12f, p.y - 12f, p.x + 12f, p.y + 12f, 6f, 6f, pFill);
            }
        }

        pFill.setColor(0xFFFFFFFF);
        for (int i = 0; i < MAX_PROPS; i++) {
            Prop p = props[i];
            if (!p.alive) continue;
            if (p.life < 2f && ((int) (p.life * 8) & 1) == 0) continue;
            c.drawRect(p.x - 4f, p.y - 4f, p.x + 4f, p.y + 4f, pFill);
        }
    }

    private void drawTanks(Canvas c) {
        pFill.setShader(null);
        pFill.setStyle(Paint.Style.FILL);

        // 玩家
        if (player.alive) {
            float x = player.px();
            float y = player.py();
            pFill.setColor(C_PLAYER_DARK);
            c.drawRoundRect(x - 21f, y - 21f, x + 21f, y + 21f, 8f, 8f, pFill);
            pFill.setColor(C_PLAYER);
            c.drawRoundRect(x - 15f, y - 15f, x + 15f, y + 15f, 6f, 6f, pFill);
            if (player.shield > 0f) {
                pStroke.setStyle(Paint.Style.STROKE);
                pStroke.setStrokeWidth(3f);
                pStroke.setColor(0x88FFFFFF);
                c.drawCircle(x, y, 26f, pStroke);
            }
            if (speedBuff > 0f) {
                pStroke.setStyle(Paint.Style.STROKE);
                pStroke.setStrokeWidth(2f);
                pStroke.setColor(0x889CE86B);
                c.drawCircle(x, y, 29f, pStroke);
            }
        }

        // 敌人按类型分组
        for (int type = ENEMY_NORMAL; type <= ENEMY_BOSS; type++) {
            int outerColor, innerColor;
            switch (type) {
                case ENEMY_NORMAL: outerColor = C_ENEMY_DARK;    innerColor = C_ENEMY;        break;
                case ENEMY_FAST:   outerColor = 0xFF8C6B15;      innerColor = C_ENEMY_FAST;   break;
                case ENEMY_ARMOR:  outerColor = 0xFF5C2A2A;      innerColor = C_ENEMY_ARMOR;  break;
                case ENEMY_ELITE:  outerColor = 0xFF5A2A8C;      innerColor = C_ENEMY_ELITE;  break;
                default:           outerColor = 0xFF8C1A3A;      innerColor = C_BOSS;         break;
            }
            pFill.setColor(outerColor);
            for (int i = 1; i < MAX_TANKS; i++) {
                Tank t = tanks[i];
                if (!t.alive || t.type != type) continue;
                float sz = (type == ENEMY_BOSS) ? 28f : 21f;
                c.drawRoundRect(t.px() - sz, t.py() - sz, t.px() + sz, t.py() + sz, 8f, 8f, pFill);
            }
            pFill.setColor(innerColor);
            for (int i = 1; i < MAX_TANKS; i++) {
                Tank t = tanks[i];
                if (!t.alive || t.type != type) continue;
                float sz = (type == ENEMY_BOSS) ? 22f : 15f;
                c.drawRoundRect(t.px() - sz, t.py() - sz, t.px() + sz, t.py() + sz, 6f, 6f, pFill);
            }
        }

        // 炮管
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeCap(Paint.Cap.ROUND);
        pStroke.setStrokeWidth(9f);

        if (player.alive) {
            float x = player.px();
            float y = player.py();
            barrelPtsP[0] = x + DX[player.dir] * 6f;
            barrelPtsP[1] = y + DY[player.dir] * 6f;
            barrelPtsP[2] = x + DX[player.dir] * 28f;
            barrelPtsP[3] = y + DY[player.dir] * 28f;
            pStroke.setColor(C_PLAYER_DARK);
            c.drawLines(barrelPtsP, 0, 4, pStroke);
        }

        int idx = 0;
        for (int i = 1; i < MAX_TANKS; i++) {
            Tank t = tanks[i];
            if (!t.alive) continue;
            float x = t.px();
            float y = t.py();
            float len = (t.type == ENEMY_BOSS) ? 38f : 28f;
            barrelPtsE[idx++] = x + DX[t.dir] * 6f;
            barrelPtsE[idx++] = y + DY[t.dir] * 6f;
            barrelPtsE[idx++] = x + DX[t.dir] * len;
            barrelPtsE[idx++] = y + DY[t.dir] * len;
        }
        if (idx > 0) {
            pStroke.setColor(0xFF3A1A08);
            c.drawLines(barrelPtsE, 0, idx, pStroke);
        }

        pStroke.setStyle(Paint.Style.FILL);
        pStroke.setStrokeCap(Paint.Cap.BUTT);
        pStroke.setStrokeWidth(0f);
    }

    private void drawBullets(Canvas c) {
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeCap(Paint.Cap.ROUND);
        pStroke.setStrokeWidth(7f);

        int nP = 0;
        for (int i = 0; i < MAX_BULLETS; i++) {
            Bullet b = bullets[i];
            if (!b.alive || !b.fromPlayer) continue;
            float dx = b.vx > 1f ? 1f : (b.vx < -1f ? -1f : 0f);
            float dy = b.vy > 1f ? 1f : (b.vy < -1f ? -1f : 0f);
            bulletPtsP[nP++] = b.x - dx * 12f;
            bulletPtsP[nP++] = b.y - dy * 12f;
            bulletPtsP[nP++] = b.x + dx * 12f;
            bulletPtsP[nP++] = b.y + dy * 12f;
        }
        if (nP > 0) {
            pStroke.setColor(C_BULLET_P);
            c.drawLines(bulletPtsP, 0, nP, pStroke);
        }

        int nE = 0;
        for (int i = 0; i < MAX_BULLETS; i++) {
            Bullet b = bullets[i];
            if (!b.alive || b.fromPlayer) continue;
            float dx = b.vx > 1f ? 1f : (b.vx < -1f ? -1f : 0f);
            float dy = b.vy > 1f ? 1f : (b.vy < -1f ? -1f : 0f);
            bulletPtsE[nE++] = b.x - dx * 12f;
            bulletPtsE[nE++] = b.y - dy * 12f;
            bulletPtsE[nE++] = b.x + dx * 12f;
            bulletPtsE[nE++] = b.y + dy * 12f;
        }
        if (nE > 0) {
            pStroke.setColor(C_BULLET_E);
            c.drawLines(bulletPtsE, 0, nE, pStroke);
        }

        pStroke.setStyle(Paint.Style.FILL);
        pStroke.setStrokeCap(Paint.Cap.BUTT);
        pStroke.setStrokeWidth(0f);
    }

    private void drawParticles(Canvas c) {
        int idx = 0;
        for (int i = 0; i < MAX_PARTICLES; i++) {
            Particle p = particles[i];
            if (!p.alive) continue;
            particlePts[idx++] = p.x;
            particlePts[idx++] = p.y;
        }
        if (idx == 0) return;

        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeCap(Paint.Cap.ROUND);
        pStroke.setStrokeWidth(6f);
        pStroke.setColor(C_PARTICLE);
        c.drawPoints(particlePts, 0, idx, pStroke);

        pStroke.setStyle(Paint.Style.FILL);
        pStroke.setStrokeCap(Paint.Cap.BUTT);
        pStroke.setStrokeWidth(0f);
    }

    // ---------- HUD ----------

    private void drawHud(Canvas c) {
        pText.setShader(null);
        pText.setTypeface(TF_BOLD);
        pText.setTextAlign(Paint.Align.LEFT);

        pFill.setStyle(Paint.Style.FILL);
        pFill.setShader(null);
        pFill.setColor(0x88000000);
        c.drawRect(0, 0, VIEW_W, 52, pFill);

        // 左：分数
        pText.setColor(C_TEXT_DIM);
        pText.setTextSize(16f);
        c.drawText("分数", 20f, 22f, pText);
        pText.setColor(C_TEXT);
        pText.setTextSize(28f);
        c.drawText(scoreStr, 20f, 46f, pText);

        // 中：房间进度
        pText.setTextAlign(Paint.Align.CENTER);
        pText.setColor(C_TEXT_DIM);
        pText.setTextSize(16f);
        c.drawText("房间", VIEW_W * 0.5f - 30f, 22f, pText);
        pText.setColor(C_TEXT);
        pText.setTextSize(28f);
        c.drawText(roomStr, VIEW_W * 0.5f - 30f, 46f, pText);

        // 据点进度（仅据点房）
        if (roomType == ROOM_POINT) {
            pText.setColor(C_TEXT_DIM);
            pText.setTextSize(16f);
            c.drawText("据点", VIEW_W * 0.5f + 90f, 22f, pText);
            pText.setColor(C_PLAYER);
            pText.setTextSize(28f);
            c.drawText(pointStr, VIEW_W * 0.5f + 90f, 46f, pText);
        }

        // 右：命
        pText.setTextAlign(Paint.Align.RIGHT);
        pText.setColor(C_TEXT_DIM);
        pText.setTextSize(16f);
        c.drawText("生命", VIEW_W - 20f, 22f, pText);
        pText.setColor(C_TEXT);
        pText.setTextSize(28f);
        c.drawText(livesStr + "/" + maxLives, VIEW_W - 20f, 46f, pText);

        pFill.setColor(C_PLAYER);
        int n = Math.min(lives, 5);
        for (int i = 0; i < n; i++) {
            float x = VIEW_W - 200f + i * 26f;
            c.drawRoundRect(x - 20f, 30f, x - 2f, 46f, 3f, 3f, pFill);
        }

        // 连击
        if (comboCount >= 2) {
            pText.setTypeface(TF_BOLD);
            pText.setTextAlign(Paint.Align.CENTER);
            pText.setColor(0xFFFFD24A);
            pText.setTextSize(40f);
            c.drawText(comboStr + " 连击", VIEW_W * 0.5f, 100f, pText);
        }

        // Boss 血条
        if (roomType == ROOM_BOSS) {
            for (int i = 1; i < MAX_TANKS; i++) {
                Tank t = tanks[i];
                if (!t.alive || t.type != ENEMY_BOSS) continue;
                float barW = 400f, barH = 14f;
                float bx = VIEW_W * 0.5f - barW * 0.5f;
                float by = 64f;
                pFill.setColor(0x88000000);
                c.drawRect(bx, by, bx + barW, by + barH, pFill);
                float frac = (float) t.hp / t.maxHp;
                pFill.setColor(C_BOSS);
                c.drawRect(bx, by, bx + barW * frac, by + barH, pFill);
                break;
            }
        }

        // 底部操作提示
        pFill.setColor(0x88000000);
        c.drawRect(0, VIEW_H - 40, VIEW_W, VIEW_H, pFill);
        pText.setTypeface(TF_NORM);
        pText.setColor(0xFF5A6E88);
        pText.setTextSize(15f);
        pText.setTextAlign(Paint.Align.CENTER);
        String hint = "方向键 移动    确认键 开火";
        if (bombsLeft > 0) hint += "    菜单键 炸弹(" + bombsLeft + ")";
        c.drawText(hint, VIEW_W * 0.5f, VIEW_H - 14f, pText);
        pText.setTextAlign(Paint.Align.LEFT);
    }

    // ---------- 标题 ----------

    private void drawTitle(Canvas c) {
        pText.setShader(null);
        pText.setTypeface(TF_BOLD);
        pText.setTextAlign(Paint.Align.CENTER);

        pText.setColor(C_PLAYER);
        pText.setTextSize(88f);
        c.drawText("铁甲据点", VIEW_W * 0.5f, 240f, pText);

        pText.setColor(C_TEXT_DIM);
        pText.setTextSize(22f);
        c.drawText("ROGUELIKE 坦克据点争夺", VIEW_W * 0.5f, 290f, pText);

        pText.setColor(C_TEXT);
        pText.setTextSize(20f);
        c.drawText("6 房间 · 3 选 1 升级 · 随机地图", VIEW_W * 0.5f, 380f, pText);

        pText.setColor(C_TEXT_DIM);
        pText.setTextSize(18f);
        c.drawText("方向键 移动    确认键 开火/确认    菜单键 炸弹", VIEW_W * 0.5f, 480f, pText);

        pText.setColor(C_TEXT);
        pText.setTextSize(28f);
        c.drawText("按确认键开始", VIEW_W * 0.5f, 580f, pText);

        pText.setTextAlign(Paint.Align.LEFT);
    }

    // ---------- 门选择 UI ----------

    private void drawRoomClearUI(Canvas c) {
        c.drawColor(0xB0000000);

        pText.setShader(null);
        pText.setTypeface(TF_BOLD);
        pText.setTextAlign(Paint.Align.CENTER);

        pText.setColor(C_TEXT);
        pText.setTextSize(40f);
        c.drawText("选择下一个区域", VIEW_W * 0.5f, 180f, pText);

        float cardW = 300f, cardH = 180f;
        float gap = 40f;
        float totalW = cardW * 2 + gap;
        float startX = VIEW_W * 0.5f - totalW * 0.5f;
        float cardY = 240f;

        for (int i = 0; i < 2; i++) {
            float x = startX + i * (cardW + gap);
            boolean selected = (i == doorChoiceIndex);
            int type = doorChoices[i];

            pFill.setStyle(Paint.Style.FILL);
            pFill.setShader(null);
            pFill.setColor(selected ? 0xFF2A4A6A : 0xFF1A2A3A);
            c.drawRoundRect(x, cardY, x + cardW, cardY + cardH, 12f, 12f, pFill);

            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(selected ? 4f : 2f);
            pStroke.setColor(selected ? C_PLAYER : 0x55FFFFFF);
            c.drawRoundRect(x, cardY, x + cardW, cardY + cardH, 12f, 12f, pStroke);
            pStroke.setStyle(Paint.Style.FILL);
            pStroke.setStrokeWidth(0f);

            pText.setColor(C_TEXT);
            pText.setTextSize(34f);
            c.drawText(ROOM_NAMES[type], x + cardW * 0.5f, cardY + 70f, pText);

            pText.setColor(C_TEXT_DIM);
            pText.setTextSize(18f);
            c.drawText(ROOM_DESCS[type], x + cardW * 0.5f, cardY + 120f, pText);
        }

        pText.setColor(C_TEXT_DIM);
        pText.setTextSize(18f);
        c.drawText("方向键 选择    确认键 确认", VIEW_W * 0.5f, 500f, pText);

        pText.setTextAlign(Paint.Align.LEFT);
    }

    // ---------- 三选一 UI ----------

    private void drawUpgradeUI(Canvas c) {
        c.drawColor(0xB0000000);

        pText.setShader(null);
        pText.setTypeface(TF_BOLD);
        pText.setTextAlign(Paint.Align.CENTER);

        pText.setColor(C_TEXT);
        pText.setTextSize(40f);
        c.drawText("选择一个升级", VIEW_W * 0.5f, 160f, pText);

        int n = upgradeChoiceCount;
        float cardW = 280f, cardH = 220f;
        float gap = 30f;
        float totalW = cardW * n + gap * (n - 1);
        float startX = VIEW_W * 0.5f - totalW * 0.5f;
        float cardY = 220f;

        for (int i = 0; i < n; i++) {
            float x = startX + i * (cardW + gap);
            boolean selected = (i == upgradeIndex);
            int upg = upgradeChoices[i];

            pFill.setStyle(Paint.Style.FILL);
            pFill.setShader(null);
            pFill.setColor(selected ? 0xFF2A4A6A : 0xFF1A2A3A);
            c.drawRoundRect(x, cardY, x + cardW, cardY + cardH, 12f, 12f, pFill);

            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(selected ? 4f : 2f);
            pStroke.setColor(selected ? C_PLAYER : 0x55FFFFFF);
            c.drawRoundRect(x, cardY, x + cardW, cardY + cardH, 12f, 12f, pStroke);
            pStroke.setStyle(Paint.Style.FILL);
            pStroke.setStrokeWidth(0f);

            pText.setColor(C_TEXT);
            pText.setTextSize(28f);
            c.drawText(UPG_NAMES[upg], x + cardW * 0.5f, cardY + 80f, pText);

            pText.setColor(C_TEXT_DIM);
            pText.setTextSize(18f);
            c.drawText(UPG_DESCS[upg], x + cardW * 0.5f, cardY + 140f, pText);
        }

        pText.setColor(C_TEXT_DIM);
        pText.setTextSize(18f);
        c.drawText("方向键 选择    确认键 确认", VIEW_W * 0.5f, 520f, pText);

        pText.setTextAlign(Paint.Align.LEFT);
    }

    // ---------- 过渡 / 结束 ----------

    private void drawTransition(Canvas c) {
        c.drawColor(0xFF000000);
        pText.setShader(null);
        pText.setTypeface(TF_BOLD);
        pText.setTextAlign(Paint.Align.CENTER);
        pText.setColor(C_TEXT);
        pText.setTextSize(36f);
        c.drawText("进入房间 " + (currentRoom + 2) + "/" + MAX_ROOMS, VIEW_W * 0.5f, VIEW_H * 0.5f, pText);
        pText.setTextAlign(Paint.Align.LEFT);
    }

    private void drawGameOverOverlay(Canvas c) {
        c.drawColor(0xB8000000);
        pText.setShader(null);
        pText.setTypeface(TF_BOLD);
        pText.setTextAlign(Paint.Align.CENTER);
        pText.setColor(0xFFFF6A5A);
        pText.setTextSize(72f);
        c.drawText("游戏结束", VIEW_W * 0.5f, VIEW_H * 0.5f - 40f, pText);
        pText.setColor(C_TEXT);
        pText.setTextSize(34f);
        c.drawText("得分 " + scoreStr, VIEW_W * 0.5f, VIEW_H * 0.5f + 30f, pText);
        pText.setColor(C_TEXT_DIM);
        pText.setTextSize(22f);
        c.drawText("到达房间 " + roomStr, VIEW_W * 0.5f, VIEW_H * 0.5f + 70f, pText);
        pText.setTextSize(24f);
        c.drawText("按确认键再来一局", VIEW_W * 0.5f, VIEW_H * 0.5f + 130f, pText);
        pText.setTextAlign(Paint.Align.LEFT);
    }

    private void drawWinOverlay(Canvas c) {
        c.drawColor(0xB8000000);
        pText.setShader(null);
        pText.setTypeface(TF_BOLD);
        pText.setTextAlign(Paint.Align.CENTER);
        pText.setColor(0xFFFFD24A);
        pText.setTextSize(72f);
        c.drawText("通关！", VIEW_W * 0.5f, VIEW_H * 0.5f - 40f, pText);
        pText.setColor(C_TEXT);
        pText.setTextSize(34f);
        c.drawText("得分 " + scoreStr, VIEW_W * 0.5f, VIEW_H * 0.5f + 30f, pText);
        pText.setColor(C_TEXT_DIM);
        pText.setTextSize(22f);
        c.drawText("生命 " + livesStr, VIEW_W * 0.5f, VIEW_H * 0.5f + 70f, pText);
        pText.setTextSize(24f);
        c.drawText("按确认键再来一局", VIEW_W * 0.5f, VIEW_H * 0.5f + 130f, pText);
        pText.setTextAlign(Paint.Align.LEFT);
    }

    // ==================== 宿主适配 ====================

    public void resetForStart() {
        lastFrame = 0L;
        state = STATE_TITLE;
        score = 0;
    }

    public int scoreValue() { return score; }
    public boolean isGameOver() { return state == STATE_GAME_OVER || state == STATE_WIN; }

    public void setHostPaused(boolean value) {
        if (value) {
            heldDir = -1;
            confirmDown = false;
        } else {
            lastFrame = 0L;
        }
    }

    // ==================== 内部数据结构 ====================

    private static final class Tank {
        int col, row, dir;
        float prog;
        boolean moving, alive, isPlayer;
        float fireCd, aiTimer, shield, respawnTimer;
        int type, hp, maxHp;

        float px() { return MAP_X + (col + 0.5f + DX[dir] * prog) * TILE; }
        float py() { return MAP_Y + (row + 0.5f + DY[dir] * prog) * TILE; }

        void reset() {
            col = 0; row = 0; dir = UP;
            prog = 0f;
            moving = false; alive = false;
            fireCd = 0f; aiTimer = 0f; shield = 0f; respawnTimer = 0f;
            type = ENEMY_NORMAL; hp = 1; maxHp = 1;
        }
    }

    private static final class Bullet {
        float x, y, vx, vy, life;
        int dir;
        boolean fromPlayer, alive, bounced;
        int pierce;
    }

    private static final class Particle {
        float x, y, vx, vy, life;
        boolean alive;
    }

    private static final class Prop {
        float x, y, life;
        int type;
        boolean alive;
    }

    private static final class Point {
        float x, y;
        float progress;
        int owner;
        boolean playerIn, enemyIn;
    }
}