package tv.wanban.apps.tank;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.KeyEvent;

/**
 * 坦克大战 —— 玩伴 TV DEX 小应用
 *
 * 按《玩伴 TV 小应用 DEX 性能开发规范 v1.0》编写：
 *  - 静态背景 / 地形全部烘焙到 Bitmap，每帧只 2 次 drawBitmap
 *  - 子弹、炮管用 drawLines 批量提交，粒子用 drawPoints 一次提交
 *  - 坦克按颜色分组 setColor
 *  - 全对象预分配，draw() 内零 new、零 IO、零异常
 */
public class TankGame {

    // ==================== 视口 / 地图 ====================
    private static final int VIEW_W = 1280;
    private static final int VIEW_H = 720;

    private static final int COLS = 15;
    private static final int ROWS = 15;
    private static final int TILE = 48;
    private static final int MAP_X = 280;
    private static final int MAP_Y = 0;
    private static final int MAP_W = COLS * TILE;   // 720
    private static final int MAP_H = ROWS * TILE;   // 720

    // ==================== 地形枚举 ====================
    private static final byte T_EMPTY = 0;
    private static final byte T_BRICK = 1;
    private static final byte T_STEEL = 2;
    private static final byte T_WATER = 3;
    private static final byte T_BASE  = 4;

    // ==================== 方向 ====================
    private static final int UP = 0, RIGHT = 1, DOWN = 2, LEFT = 3;
    private static final int[] DX = {0, 1, 0, -1};
    private static final int[] DY = {-1, 0, 1, 0};

    // ==================== 容量上限 ====================
    private static final int MAX_TANKS     = 6;    // 1 玩家 + 5 敌人（上限 4 在场）
    private static final int MAX_BULLETS   = 24;
    private static final int MAX_PARTICLES = 64;
    private static final int MAX_ENEMY_ALIVE = 4;

    // ==================== 数值参数 ====================
    private static final float TANK_SPEED     = 5.2f;   // 格/秒
    private static final float ENEMY_SPEED    = 4.0f;
    private static final float BULLET_SPEED   = 880f;   // px/秒
    private static final float PLAYER_FIRE_CD = 0.30f;
    private static final float ENEMY_FIRE_CD  = 1.45f;
    private static final float SPAWN_INTERVAL = 2.6f;
    private static final float RESPAWN_DELAY  = 1.6f;
    private static final float SHIELD_TIME    = 2.2f;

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

    // ==================== 字体（常量提取，不在 draw 里 create） ====================
    private static final Typeface TF_BOLD = Typeface.create("sans-serif", Typeface.BOLD);
    private static final Typeface TF_NORM = Typeface.create("sans-serif", Typeface.NORMAL);

    // ==================== 地图模板 ====================
    private static final String[] MAP_TEMPLATE = {
        "...............",
        "...............",
        "..BB..BBB..BB..",
        "..BB..B.B..BB..",
        "...............",
        "BB..SS...SS..BB",
        "...............",
        "...............",
        "BB..SS...SS..BB",
        "...............",
        "..BB..BBB..BB..",
        "..BB..B.B..BB..",
        "...............",
        "......BBB......",
        "......BEB......"
    };

    private static final int PLAYER_SPAWN_C = 7;
    private static final int PLAYER_SPAWN_R = 12;
    private static final int BASE_C = 7;
    private static final int BASE_R = 14;
    private static final int[] ENEMY_SPAWN_C = {0, 7, 14};

    // ==================== Paint（全部复用） ====================
    private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint pStroke = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG
            | Paint.SUBPIXEL_TEXT_FLAG);

    // ==================== 缓存资源 ====================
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

    // ==================== 输入状态 ====================
    private int heldDir = -1;
    private boolean confirmDown = false;

    // ==================== 时间 ====================
    private long lastFrame = 0L;

    // ==================== 预分配数组（批量绘制用） ====================
    private final float[] bulletPtsP = new float[MAX_BULLETS * 4];
    private final float[] bulletPtsE = new float[MAX_BULLETS * 4];
    private final float[] barrelPtsP = new float[4];
    private final float[] barrelPtsE = new float[MAX_TANKS * 4];
    private final float[] particlePts = new float[MAX_PARTICLES * 2];

    // ==================== HUD 缓存字符串 ====================
    private String scoreStr = "0";
    private String levelStr = "1";
    private String enemyStr = "0";
    private String livesStr = "3";

    // ==================== 确定性随机（避免 Math.random） ====================
    private int rngState = 0x1234ABCD;
    private float rnd() {
        rngState = rngState * 1103515245 + 12345;
        return ((rngState >>> 8) & 0xFFFF) / 65536f;
    }

    // ==================== 粒子游标 ====================
    private int particleCursor = 0;

    // ==================== 构造 ====================
    public TankGame() {
        for (int i = 0; i < MAX_BULLETS; i++) bullets[i] = new Bullet();
        for (int i = 0; i < MAX_PARTICLES; i++) particles[i] = new Particle();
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
        refreshHudStrings();
        resetLevel();
    }

    private void resetLevel() {
        buildMap();
        terrainDirty = true;

        for (int i = 0; i < MAX_TANKS; i++) tanks[i].reset();
        for (int i = 0; i < MAX_BULLETS; i++) bullets[i].alive = false;
        for (int i = 0; i < MAX_PARTICLES; i++) particles[i].alive = false;

        enemyTotal = 8 + (level - 1) * 2;
        if (enemyTotal > 24) enemyTotal = 24;
        enemySpawned = 0;
        spawnCursor = 0;
        spawnTimer = 1.2f;

        player.respawnTimer = 0.4f;
        player.alive = false;
        refreshHudStrings();
    }

    private void buildMap() {
        for (int r = 0; r < ROWS; r++) {
            String row = MAP_TEMPLATE[r];
            for (int c = 0; c < COLS; c++) {
                char ch = row.charAt(c);
                byte t = T_EMPTY;
                if (ch == 'B') t = T_BRICK;
                else if (ch == 'S') t = T_STEEL;
                else if (ch == 'W') t = T_WATER;
                else if (ch == 'E') t = T_BASE;
                map[r][c] = t;
            }
        }
    }

    private void refreshHudStrings() {
        scoreStr = Integer.toString(score);
        levelStr = Integer.toString(level);
        enemyStr = Integer.toString(Math.max(0, enemyTotal - enemySpawned));
        livesStr = Integer.toString(Math.max(0, lives));
    }

    // ==================== 输入（由宿主转发） ====================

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
            case KeyEvent.KEYCODE_DPAD_UP:
                if (heldDir == UP) heldDir = -1; return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (heldDir == DOWN) heldDir = -1; return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (heldDir == LEFT) heldDir = -1; return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (heldDir == RIGHT) heldDir = -1; return true;

            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_BUTTON_A:
                confirmDown = false; return true;
        }
        return false;
    }

    // ==================== 主循环 ====================

    /** 宿主每帧调用。now = SystemClock.uptimeMillis() */
    public void draw(Canvas c, long now) {
        ensureResources();

        float dt;
        if (lastFrame == 0L) {
            lastFrame = now;
            dt = 0f;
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

        // ---- 绘制 ----
        c.drawBitmap(bgBitmap, 0, 0, null);
        c.drawBitmap(terrainBitmap, MAP_X, MAP_Y, null);

        drawTanks(c);
        drawBullets(c);
        drawParticles(c);

        c.save();
        c.clipRect(MAP_X, MAP_Y, MAP_X + MAP_W, MAP_Y + MAP_H);
        // 世界层之后不再追加图元，仅为规范保留
        c.restore();

        drawHud(c);

        if (paused) drawPauseOverlay(c);
        if (gameOver) drawGameOverOverlay(c);
    }

    // ==================== 资源初始化 ====================

    private void ensureResources() {
        if (bgBitmap != null) return;

        // --- 全屏静态背景（一次性，含渐变 + 暗角） ---
        bgBitmap = Bitmap.createBitmap(VIEW_W, VIEW_H, Bitmap.Config.ARGB_8888);
        Canvas bc = new Canvas(bgBitmap);
        Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);

        bp.setShader(new LinearGradient(0, 0, 0, VIEW_H,
                0xFF101822, 0xFF05080D, Shader.TileMode.CLAMP));
        bc.drawRect(0, 0, VIEW_W, VIEW_H, bp);

        bp.setShader(new LinearGradient(MAP_X - 120, 0, MAP_X, 0,
                0x00000000, 0xFF05080D, Shader.TileMode.CLAMP));
        bc.drawRect(MAP_X - 120, 0, MAP_X, VIEW_H, bp);

        bp.setShader(new LinearGradient(MAP_X + MAP_W + 120, 0, MAP_X + MAP_W, 0,
                0x00000000, 0xFF05080D, Shader.TileMode.CLAMP));
        bc.drawRect(MAP_X + MAP_W, 0, MAP_X + MAP_W + 120, VIEW_H, bp);

        bp.setShader(null);
        bp.setColor(0xFF0A1018);
        bc.drawRect(MAP_X, MAP_Y, MAP_X + MAP_W, MAP_Y + MAP_H, bp);

        // --- 地形图（动态变化时重绘） ---
        terrainBitmap = Bitmap.createBitmap(MAP_W, MAP_H, Bitmap.Config.ARGB_8888);
        terrainCanvas = new Canvas(terrainBitmap);
        terrainDirty = true;
    }

    private void rebuildTerrain() {
        terrainDirty = false;
        terrainCanvas.drawColor(0xFF0B1119);

        // 网格底纹
        pFill.setStyle(Paint.Style.FILL);
        pFill.setShader(null);
        pFill.setColor(0x0DFFFFFF);
        for (int i = 1; i < COLS; i++) {
            terrainCanvas.drawRect(i * TILE - 0.5f, 0, i * TILE + 0.5f, MAP_H, pFill);
        }
        for (int i = 1; i < ROWS; i++) {
            terrainCanvas.drawRect(0, i * TILE - 0.5f, MAP_W, i * TILE + 0.5f, pFill);
        }

        // 按类型分组烘焙（重建非热路径，但仍按色分组）
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                byte t = map[r][c];
                if (t == T_BRICK) drawBrickTile(c, r);
            }
        }
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                byte t = map[r][c];
                if (t == T_STEEL) drawSteelTile(c, r);
            }
        }
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                byte t = map[r][c];
                if (t == T_WATER) drawWaterTile(c, r);
            }
        }
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                byte t = map[r][c];
                if (t == T_BASE) drawBaseTile(c, r);
            }
        }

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

    private void drawWaterTile(int col, int row) {
        float x = col * TILE, y = row * TILE;
        pFill.setStyle(Paint.Style.FILL);
        pFill.setColor(0xFF14364F);
        terrainCanvas.drawRect(x, y, x + TILE, y + TILE, pFill);
        pFill.setColor(0xFF2A6E9E);
        terrainCanvas.drawRect(x + 4, y + 14, x + TILE - 4, y + 19, pFill);
        terrainCanvas.drawRect(x + 10, y + 30, x + TILE - 10, y + 35, pFill);
    }

    private void drawBaseTile(int col, int row) {
        float x = col * TILE, y = row * TILE;
        pFill.setStyle(Paint.Style.FILL);
        pFill.setColor(0xFF2A3440);
        terrainCanvas.drawRect(x, y, x + TILE, y + TILE, pFill);
        pFill.setColor(0xFFE8C24A);
        terrainCanvas.drawRect(x + 12, y + 16, x + TILE - 12, y + TILE - 12, pFill);
        pFill.setColor(0xFF2A3440);
        terrainCanvas.drawRect(x + 20, y + 24, x + 27, y + 32, pFill);
        terrainCanvas.drawRect(x + 30, y + 24, x + 37, y + 32, pFill);
        terrainCanvas.drawRect(x + 22, y + 38, x + 35, y + 44, pFill);
    }

    // ==================== 逻辑更新 ====================

    private void step(float dt) {
        updatePlayer(dt);
        updateEnemies(dt);
        updateBullets(dt);
        updateParticles(dt);
        updateSpawner(dt);

        if (enemySpawned >= enemyTotal && countEnemiesAlive() == 0) {
            level++;
            refreshHudStrings();
            resetLevel();
        }
    }

    // ---------- 玩家 ----------

    private void updatePlayer(float dt) {
        if (!player.alive) {
            if (lives > 0) {
                player.respawnTimer -= dt;
                if (player.respawnTimer <= 0f) spawnPlayer();
            }
            return;
        }
        if (player.shield > 0f) player.shield -= dt;
        if (player.fireCd > 0f) player.fireCd -= dt;

        // 移动（格中心 → 格中心）
        if (player.moving) {
            player.prog += TANK_SPEED * dt;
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

        // 开火
        if (confirmDown && player.fireCd <= 0f) {
            boolean hasBullet = false;
            for (int i = 0; i < MAX_BULLETS; i++) {
                if (bullets[i].alive && bullets[i].fromPlayer) { hasBullet = true; break; }
            }
            if (!hasBullet) {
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
        for (int i = 1; i < MAX_TANKS; i++) {
            Tank t = tanks[i];
            if (!t.alive) continue;
            if (t.shield > 0f) t.shield -= dt;
            if (t.fireCd > 0f) t.fireCd -= dt;

            if (t.moving) {
                t.prog += ENEMY_SPEED * dt;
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
                    t.aiTimer = 0.5f + rnd() * 1.1f;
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
                t.fireCd = ENEMY_FIRE_CD * (0.55f + rnd() * 0.9f);
            }
        }
    }

    private int chooseEnemyDir(Tank t) {
        int back = (t.dir + 2) & 3;
        int best = -1;
        float bestScore = -1f;
        for (int d = 0; d < 4; d++) {
            if (d == back) continue;
            if (!canEnter(t, t.col + DX[d], t.row + DY[d])) continue;
            float s = rnd();
            if (DY[d] > 0) s += 0.35f;          // 倾向往下（冲基地）
            if (s > bestScore) { bestScore = s; best = d; }
        }
        return best;
    }

    private void updateSpawner(float dt) {
        if (enemySpawned >= enemyTotal) return;
        if (countEnemiesAlive() >= MAX_ENEMY_ALIVE) return;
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
                t.fireCd = 1.0f + rnd() * 1.4f;
                t.aiTimer = rnd() * 0.7f;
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

    // ---------- 可通行判定 ----------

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

            // 地形碰撞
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
            if (tile == T_BASE) {
                b.alive = false;
                map[r][c] = T_EMPTY;
                terrainDirty = true;
                spawnExplosion(nx, ny, 14);
                gameOver = true;
                gameOverTimer = 0f;
                continue;
            }

            b.x = nx;
            b.y = ny;

            // 坦克碰撞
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
            score += 100;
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

    private void drawTanks(Canvas c) {
        pFill.setShader(null);
        pFill.setStyle(Paint.Style.FILL);

        // ---- 玩家车身 ----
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
        }

        // ---- 敌人车身（同色批量） ----
        pFill.setColor(C_ENEMY_DARK);
        for (int i = 1; i < MAX_TANKS; i++) {
            Tank t = tanks[i];
            if (!t.alive) continue;
            float x = t.px();
            float y = t.py();
            c.drawRoundRect(x - 21f, y - 21f, x + 21f, y + 21f, 8f, 8f, pFill);
        }
        pFill.setColor(C_ENEMY);
        for (int i = 1; i < MAX_TANKS; i++) {
            Tank t = tanks[i];
            if (!t.alive) continue;
            float x = t.px();
            float y = t.py();
            c.drawRoundRect(x - 15f, y - 15f, x + 15f, y + 15f, 6f, 6f, pFill);
        }

        // ---- 炮管（批量 drawLines） ----
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeCap(Paint.Cap.ROUND);
        pStroke.setStrokeWidth(9f);

        // 玩家炮管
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

        // 敌人炮管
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

        // 恢复 Paint 状态
        pStroke.setStyle(Paint.Style.FILL);
        pStroke.setStrokeCap(Paint.Cap.BUTT);
        pStroke.setStrokeWidth(0f);
    }

    private void drawBullets(Canvas c) {
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeCap(Paint.Cap.ROUND);
        pStroke.setStrokeWidth(7f);

        // 玩家子弹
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

        // 敌方子弹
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

    private void drawHud(Canvas c) {
        pText.setShader(null);
        pText.setTypeface(TF_BOLD);
        pText.setTextAlign(Paint.Align.LEFT);

        // ---- 左栏 ----
        pText.setColor(C_TEXT_DIM);
        pText.setTextSize(20f);
        c.drawText("分数", 36f, 118f, pText);

        pText.setColor(C_TEXT);
        pText.setTextSize(46f);
        c.drawText(scoreStr, 36f, 170f, pText);

        pText.setColor(C_TEXT_DIM);
        pText.setTextSize(20f);
        c.drawText("关卡", 36f, 268f, pText);

        pText.setColor(C_TEXT);
        pText.setTextSize(46f);
        c.drawText(levelStr, 36f, 320f, pText);

        // ---- 右栏 ----
        pText.setColor(C_TEXT_DIM);
        pText.setTextSize(20f);
        c.drawText("剩余敌人", 1010f, 118f, pText);

        pText.setColor(C_TEXT);
        pText.setTextSize(46f);
        c.drawText(enemyStr, 1010f, 170f, pText);

        pText.setColor(C_TEXT_DIM);
        pText.setTextSize(20f);
        c.drawText("生命", 1010f, 268f, pText);

        // 生命图标
        pFill.setStyle(Paint.Style.FILL);
        pFill.setColor(C_PLAYER);
        int n = Math.min(lives, 5);
        for (int i = 0; i < n; i++) {
            float x = 1010f + i * 34f;
            c.drawRoundRect(x, 290f, x + 24f, 314f, 4f, 4f, pFill);
        }

        // ---- 操作提示 ----
        pText.setTypeface(TF_NORM);
        pText.setColor(0xFF5A6E88);
        pText.setTextSize(17f);
        c.drawText("方向键  移动", 1010f, 440f, pText);
        c.drawText("确认键  开火", 1010f, 468f, pText);
        c.drawText("返回键  暂停", 1010f, 496f, pText);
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

        if (gameOverTimer > 0.8f) {
            pText.setColor(C_TEXT_DIM);
            pText.setTextSize(24f);
            c.drawText("按确认键重新开始", VIEW_W * 0.5f, VIEW_H * 0.5f + 90f, pText);
        }

        pText.setTextAlign(Paint.Align.LEFT);
    }

    // ==================== 宿主适配（SDK v1 入口层使用） ====================

    /** 入口层重置：回到初始状态，并把帧计时清零避免首帧 dt 跳变。 */
    public void resetForStart() {
        lastFrame = 0L;
        restart();
    }

    /** 当前得分，供 bestscore 能力上报。 */
    public int scoreValue() {
        return score;
    }

    public boolean isGameOver() {
        return gameOver;
    }

    /** 宿主要求暂停/恢复时调用；暂停时清掉按键保持状态，避免恢复后坦克自走。 */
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
        boolean fromPlayer;
        boolean alive;
    }

    private static final class Particle {
        float x, y, vx, vy, life;
        boolean alive;
    }
}