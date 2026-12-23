package tv.wanban.apps.ironoutpost;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.KeyEvent;

/**
 * 铁甲据点 v2 —— 全屏据点争夺
 *
 * 相对 v1 的改动：
 *  - 地图 15×15 → 26×15 全屏（1248×720），HUD 半透明叠加
 *  - 随机地图生成（固定块形状 + 随机位置 + 关键区域清空）
 *  - 敌人 AI 主动抢点（占点 > 追玩家 > 走向未占领据点）
 *  - 难度随关卡递增（速度 / 射速 / 数量，均有上限）
 *  - 道具系统（速度 / 护盾 / 双发 / 炸弹）
 *  - 连击系统（3 秒窗口，最高 ×5 倍得分）
 */
public class IronOutpostGame {

    // ==================== 视口 / 地图（全屏） ====================
    private static final int VIEW_W = 1280;
    private static final int VIEW_H = 720;

    private static final int COLS = 26;
    private static final int ROWS = 15;
    private static final int TILE = 48;
    private static final int MAP_X = 16;              // 居中留 16px 边距
    private static final int MAP_Y = 0;
    private static final int MAP_W = COLS * TILE;     // 1248
    private static final int MAP_H = ROWS * TILE;     // 720

    // ==================== 地形枚举 ====================
    private static final byte T_EMPTY = 0;
    private static final byte T_BRICK = 1;
    private static final byte T_STEEL = 2;

    // ==================== 方向 ====================
    private static final int UP = 0, RIGHT = 1, DOWN = 2, LEFT = 3;
    private static final int[] DX = {0, 1, 0, -1};
    private static final int[] DY = {-1, 0, 1, 0};

    // ==================== 容量上限 ====================
    private static final int MAX_TANKS     = 6;
    private static final int MAX_BULLETS   = 24;
    private static final int MAX_PARTICLES = 64;
    private static final int MAX_PROPS     = 4;
    private static final int MAX_POINTS    = 3;

    // ==================== 玩家参数（不变） ====================
    private static final float TANK_SPEED     = 4.0f;   // 玩家：每格 250ms
    private static final float BULLET_SPEED   = 820f;
    private static final float PLAYER_FIRE_CD = 0.32f;
    private static final float RESPAWN_DELAY  = 1.6f;
    private static final float SHIELD_TIME    = 2.2f;

    // ==================== 敌人参数（难度递增） ====================
    private static final float ENEMY_SPEED_BASE = 2.2f;   // 第 1 关
    private static final float ENEMY_SPEED_GAIN = 0.15f;  // 每关 +0.15
    private static final float ENEMY_SPEED_MAX  = 3.5f;   // 封顶

    private static final float ENEMY_FIRE_BASE  = 1.80f;  // 第 1 关射速间隔
    private static final float ENEMY_FIRE_GAIN  = 0.08f;  // 每关 -0.08
    private static final float ENEMY_FIRE_MIN   = 0.80f;  // 封顶

    private static final float SPAWN_INTERVAL = 2.6f;
    private static final int   MAX_ENEMY_ALIVE_BASE = 4;

    // ==================== 据点参数 ====================
    private static final float POINT_RADIUS     = 50f;
    private static final float PLAYER_CAPTURE_T = 2.0f;   // 玩家占点 2 秒
    private static final float ENEMY_CAPTURE_T  = 3.5f;   // 敌人占点 3.5 秒

    // 据点位置（全屏布局）
    private static final int[] POINT_COL = {3, 22, 12};
    private static final int[] POINT_ROW = {7, 7, 3};

    private static final int PLAYER_SPAWN_C = 12;
    private static final int PLAYER_SPAWN_R = 13;
    private static final int[] ENEMY_SPAWN_C = {2, 12, 23};

    // ==================== 道具参数 ====================
    private static final int PROP_SPEED  = 0;
    private static final int PROP_SHIELD = 1;
    private static final int PROP_DOUBLE = 2;
    private static final int PROP_BOMB   = 3;

    private static final float PROP_LIFE      = 14f;   // 道具存在 14 秒
    private static final float PROP_SPEED_DUR = 10f;
    private static final float PROP_SHIELD_DUR = 6f;
    private static final float PROP_DOUBLE_DUR = 12f;

    // ==================== 连击参数 ====================
    private static final float COMBO_WINDOW = 3.0f;
    private static final int   COMBO_MAX    = 5;

    // ==================== 配色 ====================
    private static final int C_PLAYER      = 0xFF4EC3F0;
    private static final int C_PLAYER_DARK = 0xFF1B6F8E;
    private static final int C_ENEMY       = 0xFFE8703A;
    private static final int C_ENEMY_DARK  = 0xFF8C3A15;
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

    private int score = 0;
    private int level = 1;
    private int lives = 3;
    private int enemyTotal = 8;
    private int enemySpawned = 0;
    private int spawnCursor = 0;
    private float spawnTimer = 1.2f;

    private boolean paused = false;
    private boolean gameOver = false;
    private float gameOverTimer = 0f;

    // 连击
    private int comboCount = 0;
    private float comboTimer = 0f;

    // 玩家临时增益
    private float speedBuff = 0f;
    private float doubleShotBuff = 0f;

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

    // BFS 预分配（用于地图连通性校验）
    private final boolean[][] bfsVisited = new boolean[ROWS][COLS];
    private final int[] bfsQueueC = new int[ROWS * COLS];
    private final int[] bfsQueueR = new int[ROWS * COLS];

    // ==================== HUD 字符串缓存 ====================
    private String scoreStr = "0";
    private String levelStr = "1";
    private String enemyStr = "0";
    private String livesStr = "3";
    private String comboStr = "";
    private String pointsStr = "0/3";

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
        restart();
    }

    // ==================== 生命周期 ====================

    private void restart() {
        score = 0;
        level = 1;
        lives = 3;
        gameOver = false;
        gameOverTimer = 0f;
        paused = false;
        heldDir = -1;
        confirmDown = false;
        comboCount = 0;
        comboTimer = 0f;
        speedBuff = 0f;
        doubleShotBuff = 0f;
        refreshHudStrings();
        resetLevel();
    }

    private void resetLevel() {
        generateMap(level * 7919 + 13);   // 每关不同种子
        terrainDirty = true;

        for (int i = 0; i < MAX_TANKS; i++) tanks[i].reset();
        for (int i = 0; i < MAX_BULLETS; i++) bullets[i].alive = false;
        for (int i = 0; i < MAX_PARTICLES; i++) particles[i].alive = false;
        for (int i = 0; i < MAX_PROPS; i++) props[i].alive = false;

        // 初始化据点
        for (int i = 0; i < MAX_POINTS; i++) {
            Point pt = points[i];
            pt.x = MAP_X + (POINT_COL[i] + 0.5f) * TILE;
            pt.y = MAP_Y + (POINT_ROW[i] + 0.5f) * TILE;
            pt.progress = 0f;
            pt.owner = -1;
            pt.playerIn = false;
            pt.enemyIn = false;
        }

        enemyTotal = enemyTotalForLevel(level);
        enemySpawned = 0;
        spawnCursor = 0;
        spawnTimer = 1.2f;

        player.respawnTimer = 0.4f;
        player.alive = false;
        player.fireCd = 0f;

        // 生成道具（2~3 个）
        int propCount = 2 + (level >= 4 ? 1 : 0);
        spawnProps(propCount);

        refreshHudStrings();
    }

    // ==================== 随机地图生成 ====================

    private void generateMap(int seed) {
        rngState = seed ^ (int) 0x5DEECE66DL;

        // 全清空
        for (int r = 0; r < ROWS; r++)
            for (int c = 0; c < COLS; c++)
                map[r][c] = T_EMPTY;

        // 随机放置墙块
        int attempts = 28 + level * 2;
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

        // 关键区域清空（保证连通）
        clearArea(PLAYER_SPAWN_C, PLAYER_SPAWN_R, 2);
        for (int i = 0; i < ENEMY_SPAWN_C.length; i++)
            clearArea(ENEMY_SPAWN_C[i], 0, 1);
        for (int i = 0; i < MAX_POINTS; i++)
            clearArea(POINT_COL[i], POINT_ROW[i], 2);

        // 连通性校验：从玩家出生点 BFS，确认 3 个据点和 3 个敌人出生点可达
        // 若不可达，再清一条主干道兜底
        if (!isMapConnected()) {
            clearCorridor();
        }
    }

    private void placeBlock(int cc, int cr, int w, int h, byte type) {
        for (int r = cr; r < cr + h && r < ROWS; r++) {
            for (int c = cc; c < cc + w && c < COLS; c++) {
                if (r >= 0 && c >= 0) map[r][c] = type;
            }
        }
    }

    private void clearArea(int pc, int pr, int radius) {
        for (int r = pr - radius; r <= pr + radius; r++)
            for (int c = pc - radius; c <= pc + radius; c++)
                if (r >= 0 && r < ROWS && c >= 0 && c < COLS) map[r][c] = T_EMPTY;
    }

    /** 兜底：沿中线清一条竖向通道 + 一条横向通道 */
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

        // 检查所有据点
        for (int i = 0; i < MAX_POINTS; i++) {
            if (!bfsVisited[POINT_ROW[i]][POINT_COL[i]]) return false;
        }
        // 检查所有敌人出生点
        for (int i = 0; i < ENEMY_SPAWN_C.length; i++) {
            if (!bfsVisited[0][ENEMY_SPAWN_C[i]]) return false;
        }
        return true;
    }

    // ==================== 道具生成 ====================

    private void spawnProps(int count) {
        for (int i = 0; i < count; i++) {
            Prop p = null;
            for (int k = 0; k < MAX_PROPS; k++) {
                if (!props[k].alive) { p = props[k]; break; }
            }
            if (p == null) return;

            // 随机找空地
            for (int tries = 0; tries < 40; tries++) {
                int c = 2 + (int) (rnd() * (COLS - 4));
                int r = 2 + (int) (rnd() * (ROWS - 4));
                if (map[r][c] != T_EMPTY) continue;
                // 避开据点
                boolean nearPoint = false;
                for (int j = 0; j < MAX_POINTS; j++) {
                    if (Math.abs(c - POINT_COL[j]) <= 1 && Math.abs(r - POINT_ROW[j]) <= 1) {
                        nearPoint = true; break;
                    }
                }
                if (nearPoint) continue;

                p.alive = true;
                p.type = (int) (rnd() * 4);
                p.x = MAP_X + (c + 0.5f) * TILE;
                p.y = MAP_Y + (r + 0.5f) * TILE;
                p.life = PROP_LIFE;
                break;
            }
        }
    }

    private void refreshHudStrings() {
        scoreStr = Integer.toString(score);
        levelStr = Integer.toString(level);
        enemyStr = Integer.toString(Math.max(0, enemyTotal - enemySpawned));
        livesStr = Integer.toString(Math.max(0, lives));
        int captured = 0;
        for (int i = 0; i < MAX_POINTS; i++) if (points[i].owner == 0) captured++;
        pointsStr = captured + "/" + MAX_POINTS;
        comboStr = comboCount >= 2 ? "×" + comboCount : "";
    }

    // ==================== 难度曲线 ====================

    private int enemyTotalForLevel(int lv) {
        int total = 8 + (lv - 1) * 2;
        return Math.min(24, total);
    }

    private int maxEnemyAlive() {
        return Math.min(5, MAX_ENEMY_ALIVE_BASE + (level - 1) / 3);
    }

    private float enemySpeed() {
        return Math.min(ENEMY_SPEED_MAX, ENEMY_SPEED_BASE + (level - 1) * ENEMY_SPEED_GAIN);
    }

    private float enemyFireCd() {
        return Math.max(ENEMY_FIRE_MIN, ENEMY_FIRE_BASE - (level - 1) * ENEMY_FIRE_GAIN);
    }

    // ==================== 输入 ====================

    public boolean onKeyDown(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP:    heldDir = UP;    return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:  heldDir = DOWN;  return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:  heldDir = LEFT;  return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: heldDir = RIGHT; return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_BUTTON_A:
                confirmDown = true;
                if (gameOver && gameOverTimer > 0.8f) restart();
                return true;
            case KeyEvent.KEYCODE_BACK:
                if (!gameOver) paused = !paused;
                return true;
        }
        return false;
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

        if (!gameOver) {
            if (!paused) step(dt);
        } else {
            gameOverTimer += dt;
        }

        if (terrainDirty) rebuildTerrain();

        c.drawBitmap(bgBitmap, 0, 0, null);
        c.drawBitmap(terrainBitmap, MAP_X, MAP_Y, null);

        drawPoints(c);
        drawProps(c);
        drawTanks(c);
        drawBullets(c);
        drawParticles(c);
        drawHud(c);

        if (paused) drawPauseOverlay(c);
        if (gameOver) drawGameOverOverlay(c);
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
        updateBuffs(dt);
        updateCombo(dt);
        updatePlayer(dt);
        updateEnemies(dt);
        updateBullets(dt);
        updateParticles(dt);
        updateSpawner(dt);
        updatePoints(dt);
        updateProps(dt);

        // 过关：所有据点归玩家
        if (allPointsCaptured()) {
            score += 200 + level * 50;
            level++;
            refreshHudStrings();
            resetLevel();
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
        return TANK_SPEED * (speedBuff > 0f ? 1.4f : 1.0f);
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
            int limit = doubleShotBuff > 0f ? 2 : 1;
            if (playerBullets < limit) {
                shoot(player);
                player.fireCd = PLAYER_FIRE_CD;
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
        player.shield = SHIELD_TIME;
    }

    // ---------- 敌人 ----------

    private void updateEnemies(float dt) {
        float espd = enemySpeed();
        for (int i = 1; i < MAX_TANKS; i++) {
            Tank t = tanks[i];
            if (!t.alive) continue;
            if (t.shield > 0f) t.shield -= dt;
            if (t.fireCd > 0f) t.fireCd -= dt;

            if (t.moving) {
                t.prog += espd * dt;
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
                    t.aiTimer = 0.8f + rnd() * 1.2f;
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
                shoot(t);
                t.fireCd = enemyFireCd() * (0.6f + rnd() * 0.8f);
            }
        }
    }

    /**
     * 敌人 AI 优先级：
     *  1. 已在玩家/中立据点内 → 向中心靠拢并占点（保持不动）
     *  2. 玩家在附近（<8 格）→ 追击玩家
     *  3. 向最近的未占领据点移动
     *  4. 所有据点归敌 → 随机移动
     */
    private int chooseEnemyDir(Tank t) {
        // 1. 检查是否已经在某个据点内
        for (int i = 0; i < MAX_POINTS; i++) {
            Point pt = points[i];
            if (inPoint(t, pt)) {
                if (pt.owner == 0) {
                    // 在玩家据点内 → 向中心靠拢夺回
                    return dirTowards(t, pt.x, pt.y);
                } else if (pt.owner == -1 && pt.progress < 0.9f) {
                    // 在未占领据点内 → 原地占点
                    return -1;  // 不移动，交给 progress 累加
                }
            }
        }

        // 2. 附近有玩家？
        if (player.alive) {
            float dx = player.px() - t.px();
            float dy = player.py() - t.py();
            float d2 = dx * dx + dy * dy;
            float range = 8f * TILE;
            if (d2 < range * range) {
                return dirTowards(t, player.px(), player.py());
            }
        }

        // 3. 向最近的未占领据点移动
        float targetX = -1, targetY = -1;
        float bestDist = Float.MAX_VALUE;
        for (int i = 0; i < MAX_POINTS; i++) {
            Point pt = points[i];
            if (pt.owner == 1) continue;   // 已经归敌
            float dx = pt.x - t.px();
            float dy = pt.y - t.py();
            float d = dx * dx + dy * dy;
            if (d < bestDist) { bestDist = d; targetX = pt.x; targetY = pt.y; }
        }
        if (targetX >= 0) {
            return dirTowards(t, targetX, targetY);
        }

        // 4. 所有据点归敌 → 随机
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
            float score = DX[d] * tdx + DY[d] * tdy;   // 点积
            score += rnd() * 0.3f;                      // 随机因子，避免死板
            if (score > bestScore) { bestScore = score; best = d; }
        }
        return best;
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

    private void updateSpawner(float dt) {
        if (enemySpawned >= enemyTotal) return;
        if (countEnemiesAlive() >= maxEnemyAlive()) return;
        spawnTimer -= dt;
        if (spawnTimer > 0f) return;

        for (int i = 0; i < 3; i++) {
            int c = ENEMY_SPAWN_C[(spawnCursor + i) % 3];
            if (canSpawnAt(c, 0)) {
                spawnEnemy(c, 0);
                spawnCursor = (spawnCursor + i + 1) % 3;
                break;
            }
        }
        spawnTimer = SPAWN_INTERVAL;
    }

    private boolean canSpawnAt(int c, int r) {
        if (map[r][c] != T_EMPTY) return false;
        for (int i = 0; i < MAX_TANKS; i++) {
            Tank o = tanks[i];
            if (!o.alive) continue;
            if (o.col == c && o.row == r) return false;
        }
        return true;
    }

    private void spawnEnemy(int c, int r) {
        for (int i = 1; i < MAX_TANKS; i++) {
            Tank t = tanks[i];
            if (!t.alive) {
                t.reset();
                t.isPlayer = false;
                t.alive = true;
                t.col = c;
                t.row = r;
                t.dir = DOWN;
                t.fireCd = 1.2f + rnd() * 1.4f;
                t.aiTimer = 0.8f + rnd() * 0.8f;
                enemySpawned++;
                refreshHudStrings();
                return;
            }
        }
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
        for (int i = 0; i < MAX_POINTS; i++) {
            Point pt = points[i];
            pt.playerIn = false;
            pt.enemyIn = false;

            if (player.alive && inPoint(player, pt)) pt.playerIn = true;
            for (int k = 1; k < MAX_TANKS; k++) {
                Tank t = tanks[k];
                if (t.alive && inPoint(t, pt)) { pt.enemyIn = true; break; }
            }

            float delta = 0f;
            if (pt.playerIn && !pt.enemyIn) delta = dt / PLAYER_CAPTURE_T;
            else if (pt.enemyIn && !pt.playerIn) delta = -dt / ENEMY_CAPTURE_T;

            pt.progress += delta;
            if (pt.progress > 1f) pt.progress = 1f;
            if (pt.progress < -1f) pt.progress = -1f;

            if (pt.progress >= 1f) pt.owner = 0;
            else if (pt.progress <= -1f) pt.owner = 1;
            else pt.owner = -1;
        }
        refreshHudStrings();
    }

    private boolean inPoint(Tank t, Point pt) {
        float dx = t.px() - pt.x;
        float dy = t.py() - pt.y;
        return dx * dx + dy * dy <= POINT_RADIUS * POINT_RADIUS;
    }

    private boolean allPointsCaptured() {
        for (int i = 0; i < MAX_POINTS; i++)
            if (points[i].owner != 0) return false;
        return true;
    }

    // ---------- 道具 ----------

    private void updateProps(float dt) {
        for (int i = 0; i < MAX_PROPS; i++) {
            Prop p = props[i];
            if (!p.alive) continue;
            p.life -= dt;
            if (p.life <= 0f) { p.alive = false; continue; }

            // 玩家拾取
            if (player.alive) {
                float dx = player.px() - p.x;
                float dy = player.py() - p.y;
                if (dx * dx + dy * dy < 32f * 32f) {
                    applyProp(p);
                    p.alive = false;
                }
            }
        }
    }

    private void applyProp(Prop p) {
        switch (p.type) {
            case PROP_SPEED:
                speedBuff = PROP_SPEED_DUR;
                score += 30;
                break;
            case PROP_SHIELD:
                player.shield = Math.max(player.shield, PROP_SHIELD_DUR);
                score += 30;
                break;
            case PROP_DOUBLE:
                doubleShotBuff = PROP_DOUBLE_DUR;
                score += 30;
                break;
            case PROP_BOMB:
                // 清所有敌人
                for (int i = 1; i < MAX_TANKS; i++) {
                    if (tanks[i].alive) {
                        hitTank(tanks[i]);
                    }
                }
                score += 50;
                break;
        }
        spawnExplosion(p.x, p.y, 8);
        refreshHudStrings();
    }

    // ---------- 子弹 ----------

    private void shoot(Tank t) {
        Bullet b = null;
        for (int i = 0; i < MAX_BULLETS; i++) {
            if (!bullets[i].alive) { b = bullets[i]; break; }
        }
        if (b == null) return;

        b.alive = true;
        b.dir = t.dir;
        b.fromPlayer = t.isPlayer;
        b.x = t.px() + DX[t.dir] * 26f;
        b.y = t.py() + DY[t.dir] * 26f;
        b.vx = DX[t.dir] * BULLET_SPEED;
        b.vy = DY[t.dir] * BULLET_SPEED;
        b.life = 3.0f;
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
                map[r][c] = T_EMPTY;
                terrainDirty = true;
                b.alive = false;
                spawnExplosion(nx, ny, 5);
                continue;
            }
            if (tile == T_STEEL) {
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
                    b.alive = false;
                    hitTank(t);
                    hit = true;
                    break;
                }
            }
            if (hit) continue;
        }
    }

    private void hitTank(Tank t) {
        t.alive = false;
        t.moving = false;
        t.prog = 0f;
        spawnExplosion(t.px(), t.py(), 12);

        if (t.isPlayer) {
            lives--;
            refreshHudStrings();
            if (lives <= 0) {
                gameOver = true;
                gameOverTimer = 0f;
            } else {
                player.respawnTimer = RESPAWN_DELAY;
            }
        } else {
            // 连击得分
            comboCount++;
            comboTimer = COMBO_WINDOW;
            if (comboCount > COMBO_MAX) comboCount = COMBO_MAX;
            score += 100 * comboCount;
            refreshHudStrings();
        }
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

    // ==================== 绘制 ====================

    private void drawPoints(Canvas c) {
        pFill.setStyle(Paint.Style.FILL);
        pFill.setShader(null);

        pFill.setColor(0x33FFFFFF);
        for (int i = 0; i < MAX_POINTS; i++)
            if (points[i].owner == -1) c.drawCircle(points[i].x, points[i].y, POINT_RADIUS, pFill);
        pFill.setColor(0x664EC3F0);
        for (int i = 0; i < MAX_POINTS; i++)
            if (points[i].owner == 0) c.drawCircle(points[i].x, points[i].y, POINT_RADIUS, pFill);
        pFill.setColor(0x66E8703A);
        for (int i = 0; i < MAX_POINTS; i++)
            if (points[i].owner == 1) c.drawCircle(points[i].x, points[i].y, POINT_RADIUS, pFill);

        pFill.setColor(0xAAFFFFFF);
        for (int i = 0; i < MAX_POINTS; i++)
            c.drawCircle(points[i].x, points[i].y, 5f, pFill);

        for (int i = 0; i < MAX_POINTS; i++) {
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

        // 按颜色分组绘制（4 种颜色 = 4 次 setColor）
        for (int type = 0; type < 4; type++) {
            int color = 0;
            switch (type) {
                case PROP_SPEED:  color = C_PROP_SPEED;  break;
                case PROP_SHIELD: color = C_PROP_SHIELD; break;
                case PROP_DOUBLE: color = C_PROP_DOUBLE; break;
                case PROP_BOMB:   color = C_PROP_BOMB;   break;
            }
            pFill.setColor(color);
            for (int i = 0; i < MAX_PROPS; i++) {
                Prop p = props[i];
                if (!p.alive || p.type != type) continue;
                // 闪烁（剩余 2 秒时）
                if (p.life < 2f && ((int) (p.life * 8) & 1) == 0) continue;
                c.drawRoundRect(p.x - 12f, p.y - 12f, p.x + 12f, p.y + 12f, 6f, 6f, pFill);
            }
        }

        // 道具图标用白色小方块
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
            // 速度 buff 光环
            if (speedBuff > 0f) {
                pStroke.setStyle(Paint.Style.STROKE);
                pStroke.setStrokeWidth(2f);
                pStroke.setColor(0x889CE86B);
                c.drawCircle(x, y, 29f, pStroke);
            }
        }

        pFill.setColor(C_ENEMY_DARK);
        for (int i = 1; i < MAX_TANKS; i++) {
            Tank t = tanks[i];
            if (!t.alive) continue;
            c.drawRoundRect(t.px() - 21f, t.py() - 21f, t.px() + 21f, t.py() + 21f, 8f, 8f, pFill);
        }
        pFill.setColor(C_ENEMY);
        for (int i = 1; i < MAX_TANKS; i++) {
            Tank t = tanks[i];
            if (!t.alive) continue;
            c.drawRoundRect(t.px() - 15f, t.py() - 15f, t.px() + 15f, t.py() + 15f, 6f, 6f, pFill);
        }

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
            barrelPtsE[idx++] = x + DX[t.dir] * 6f;
            barrelPtsE[idx++] = y + DY[t.dir] * 6f;
            barrelPtsE[idx++] = x + DX[t.dir] * 28f;
            barrelPtsE[idx++] = y + DY[t.dir] * 28f;
        }
        if (idx > 0) {
            pStroke.setColor(C_ENEMY_DARK);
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
            bulletPtsP[nP++] = b.x - DX[b.dir] * 12f;
            bulletPtsP[nP++] = b.y - DY[b.dir] * 12f;
            bulletPtsP[nP++] = b.x + DX[b.dir] * 12f;
            bulletPtsP[nP++] = b.y + DY[b.dir] * 12f;
        }
        if (nP > 0) {
            pStroke.setColor(C_BULLET_P);
            c.drawLines(bulletPtsP, 0, nP, pStroke);
        }

        int nE = 0;
        for (int i = 0; i < MAX_BULLETS; i++) {
            Bullet b = bullets[i];
            if (!b.alive || b.fromPlayer) continue;
            bulletPtsE[nE++] = b.x - DX[b.dir] * 12f;
            bulletPtsE[nE++] = b.y - DY[b.dir] * 12f;
            bulletPtsE[nE++] = b.x + DX[b.dir] * 12f;
            bulletPtsE[nE++] = b.y + DY[b.dir] * 12f;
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

    // ---------- HUD（全屏半透明叠加） ----------

    private void drawHud(Canvas c) {
        pText.setShader(null);
        pText.setTypeface(TF_BOLD);
        pText.setTextAlign(Paint.Align.LEFT);

        // 顶部半透明条
        pFill.setStyle(Paint.Style.FILL);
        pFill.setShader(null);
        pFill.setColor(0x88000000);
        c.drawRect(0, 0, VIEW_W, 52, pFill);

        // 左：分数 + 关卡
        pText.setColor(C_TEXT_DIM);
        pText.setTextSize(16f);
        c.drawText("分数", 20f, 22f, pText);
        pText.setColor(C_TEXT);
        pText.setTextSize(28f);
        c.drawText(scoreStr, 20f, 46f, pText);

        pText.setColor(C_TEXT_DIM);
        pText.setTextSize(16f);
        c.drawText("关卡", 200f, 22f, pText);
        pText.setColor(C_TEXT);
        pText.setTextSize(28f);
        c.drawText(levelStr, 200f, 46f, pText);

        // 中：据点进度（三个小方块）
        int captured = 0;
        for (int i = 0; i < MAX_POINTS; i++) {
            Point pt = points[i];
            float px = VIEW_W * 0.5f - 90f + i * 70f;
            float py = 26f;
            if (pt.owner == 0) {
                pFill.setColor(C_PLAYER);
            } else if (pt.owner == 1) {
                pFill.setColor(C_ENEMY);
            } else {
                pFill.setColor(0x55FFFFFF);
            }
            c.drawRoundRect(px - 14f, py - 14f, px + 14f, py + 14f, 4f, 4f, pFill);
            if (pt.owner == -1) {
                // 进度条
                float prog = pt.progress;
                if (prog > 0.001f) {
                    pFill.setColor(C_PLAYER);
                    c.drawRect(px - 14f, py + 16f, px - 14f + 28f * prog, py + 20f, pFill);
                } else if (prog < -0.001f) {
                    pFill.setColor(C_ENEMY);
                    c.drawRect(px + 14f + 28f * prog, py + 16f, px + 14f, py + 20f, pFill);
                }
            }
        }
        pText.setColor(C_TEXT_DIM);
        pText.setTextSize(14f);
        pText.setTextAlign(Paint.Align.CENTER);
        c.drawText("据点 " + pointsStr, VIEW_W * 0.5f, 50f, pText);
        pText.setTextAlign(Paint.Align.LEFT);

        // 右：剩余敌人 + 生命
        pText.setColor(C_TEXT_DIM);
        pText.setTextSize(16f);
        pText.setTextAlign(Paint.Align.RIGHT);
        c.drawText("敌人", VIEW_W - 20f, 22f, pText);
        pText.setColor(C_TEXT);
        pText.setTextSize(28f);
        c.drawText(enemyStr, VIEW_W - 20f, 46f, pText);

        pText.setColor(C_TEXT_DIM);
        pText.setTextSize(16f);
        pText.setTextAlign(Paint.Align.RIGHT);
        c.drawText("生命 " + livesStr, VIEW_W - 200f, 22f, pText);

        // 生命图标
        pFill.setColor(C_PLAYER);
        int n = Math.min(lives, 5);
        for (int i = 0; i < n; i++) {
            float x = VIEW_W - 200f - i * 26f;
            c.drawRoundRect(x - 20f, 30f, x - 2f, 46f, 3f, 3f, pFill);
        }
        pText.setTextAlign(Paint.Align.LEFT);

        // 连击显示（顶部中央偏下）
        if (comboCount >= 2) {
            pText.setTypeface(TF_BOLD);
            pText.setTextAlign(Paint.Align.CENTER);
            pText.setColor(0xFFFFD24A);
            pText.setTextSize(40f);
            c.drawText(comboStr + " 连击", VIEW_W * 0.5f, 100f, pText);
            pText.setTextAlign(Paint.Align.LEFT);
        }

        // 底部操作提示
        pFill.setColor(0x88000000);
        c.drawRect(0, VIEW_H - 40, VIEW_W, VIEW_H, pFill);
        pText.setTypeface(TF_NORM);
        pText.setColor(0xFF5A6E88);
        pText.setTextSize(15f);
        pText.setTextAlign(Paint.Align.CENTER);
        c.drawText("方向键 移动    确认键 开火    返回键 暂停", VIEW_W * 0.5f, VIEW_H - 14f, pText);
        pText.setTextAlign(Paint.Align.LEFT);
    }

    private void drawPauseOverlay(Canvas c) {
        c.drawColor(0xB0000000);
        pText.setShader(null);
        pText.setTypeface(TF_BOLD);
        pText.setTextAlign(Paint.Align.CENTER);
        pText.setColor(C_TEXT);
        pText.setTextSize(64f);
        c.drawText("已暂停", VIEW_W * 0.5f, VIEW_H * 0.5f - 20f, pText);
        pText.setColor(C_TEXT_DIM);
        pText.setTextSize(24f);
        c.drawText("按返回键继续", VIEW_W * 0.5f, VIEW_H * 0.5f + 50f, pText);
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
        c.drawText("到达关卡 " + levelStr, VIEW_W * 0.5f, VIEW_H * 0.5f + 70f, pText);
        if (gameOverTimer > 0.8f) {
            pText.setTextSize(24f);
            c.drawText("按确认键重新开始", VIEW_W * 0.5f, VIEW_H * 0.5f + 130f, pText);
        }
        pText.setTextAlign(Paint.Align.LEFT);
    }

    // ==================== 宿主适配 ====================

    public void resetForStart() {
        lastFrame = 0L;
        restart();
    }

    public int scoreValue() { return score; }
    public boolean isGameOver() { return gameOver; }

    public void setHostPaused(boolean value) {
        if (value) {
            paused = true;
            heldDir = -1;
            confirmDown = false;
        } else {
            paused = false;
            lastFrame = 0L;
        }
    }

    // ==================== 内部数据结构 ====================

    private static final class Tank {
        int col, row, dir;
        float prog;
        boolean moving, alive, isPlayer;
        float fireCd, aiTimer, shield, respawnTimer;

        float px() { return MAP_X + (col + 0.5f + DX[dir] * prog) * TILE; }
        float py() { return MAP_Y + (row + 0.5f + DY[dir] * prog) * TILE; }

        void reset() {
            col = 0; row = 0; dir = UP;
            prog = 0f;
            moving = false; alive = false;
            fireCd = 0f; aiTimer = 0f; shield = 0f; respawnTimer = 0f;
        }
    }

    private static final class Bullet {
        float x, y, vx, vy, life;
        int dir;
        boolean fromPlayer, alive;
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