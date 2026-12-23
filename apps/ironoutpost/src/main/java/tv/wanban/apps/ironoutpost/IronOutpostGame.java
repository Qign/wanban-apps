package tv.wanban.apps.ironoutpost;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.KeyEvent;

/**
 * 铁甲据点 —— 据点争夺模式
 * 按《玩伴 TV 小应用 DEX 性能开发规范 v1.0》编写
 */
public class IronOutpostGame {

    // ==================== 视口 / 地图 ====================
    private static final int VIEW_W = 1280;
    private static final int VIEW_H = 720;
    private static final int COLS = 15;
    private static final int ROWS = 15;
    private static final int TILE = 48;
    private static final int MAP_X = 280;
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
    private static final int MAX_TANKS      = 6;
    private static final int MAX_BULLETS    = 24;
    private static final int MAX_PARTICLES  = 64;
    private static final int MAX_ENEMY_ALIVE = 4;
    private static final int MAX_POINTS     = 3;

    // ==================== 速度参数（遥控器友好） ====================
    private static final float TANK_SPEED       = 4.0f;   // 玩家：每格 250ms
    private static final float ENEMY_SPEED_BASE = 2.2f;   // 敌人：每格 454ms
    private static final float ENEMY_SPEED_MAX  = 3.0f;   // 上限
    private static final float ENEMY_SPEED_GAIN = 0.12f;  // 每关增益

    private static final float BULLET_SPEED   = 820f;
    private static final float PLAYER_FIRE_CD = 0.32f;
    private static final float ENEMY_FIRE_CD  = 1.60f;
    private static final float SPAWN_INTERVAL = 2.6f;
    private static final float RESPAWN_DELAY  = 1.6f;
    private static final float SHIELD_TIME    = 2.2f;

    // ==================== 据点参数 ====================
    private static final float CAPTURE_TIME  = 3.0f;   // 占领耗时
    private static final float POINT_RADIUS  = 50f;    // 半径约 1 格

    // 据点位置：左、右、上
    private static final int[] POINT_COL = {2, 12, 7};
    private static final int[] POINT_ROW = {7, 7, 2};

    private static final int PLAYER_SPAWN_C = 7;
    private static final int PLAYER_SPAWN_R = 12;
    private static final int[] ENEMY_SPAWN_C = {0, 7, 14};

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

    private static final Typeface TF_BOLD = Typeface.create("sans-serif", Typeface.BOLD);
    private static final Typeface TF_NORM = Typeface.create("sans-serif", Typeface.NORMAL);

    // ==================== 地图模板 ====================
    private static final String[] MAP_TEMPLATE = {
        "...............",
        "...............",
        "..BB.......BB..",
        "..BB.......BB..",
        "...............",
        "BB..SS...SS..BB",
        "...............",
        "...............",
        "BB..SS...SS..BB",
        "...............",
        "..BB..BBB..BB..",
        "..BB..B.B..BB..",
        "...............",
        "...............",
        "..............."
    };

    // ==================== Paint ====================
    private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint pStroke = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG | Paint.SUBPIXEL_TEXT_FLAG);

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

    private int heldDir = -1;
    private boolean confirmDown = false;
    private long lastFrame = 0L;

    // ==================== 预分配数组 ====================
    private final float[] bulletPtsP = new float[MAX_BULLETS * 4];
    private final float[] bulletPtsE = new float[MAX_BULLETS * 4];
    private final float[] barrelPtsP = new float[4];
    private final float[] barrelPtsE = new float[MAX_TANKS * 4];
    private final float[] particlePts = new float[MAX_PARTICLES * 2];

    // ==================== HUD 缓存 ====================
    private String scoreStr = "0";
    private String levelStr = "1";
    private String enemyStr = "0";
    private String livesStr = "3";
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
        for (int i = 0; i < MAX_POINTS; i++) points[i] = new Point();
        tanks[0] = player;
        player.isPlayer = true;
        for (int i = 1; i < MAX_TANKS; i++) tanks[i] = new Tank();
        restart();
    }

    // ==================== 宿主（SDK v1）接入 ====================

    public void resetForStart() {
        restart();
        lastFrame = 0L;
    }

    public boolean isGameOver() {
        return gameOver;
    }

    public int scoreValue() {
        return score;
    }

    public void setHostPaused(boolean hostPaused) {
        paused = hostPaused;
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

        enemyTotal = 6 + (level - 1) * 2;
        if (enemyTotal > 16) enemyTotal = 16;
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
                map[r][c] = t;
            }
        }
        // 清空据点周围 ±1 格，保证据点内可通行
        for (int i = 0; i < MAX_POINTS; i++) {
            clearArea(POINT_COL[i], POINT_ROW[i], 1);
        }
        // 玩家出生点清空
        clearArea(PLAYER_SPAWN_C, PLAYER_SPAWN_R, 1);
        // 敌人出生点清空
        for (int i = 0; i < ENEMY_SPAWN_C.length; i++) {
            clearArea(ENEMY_SPAWN_C[i], 0, 1);
        }
    }

    private void clearArea(int pc, int pr, int radius) {
        for (int r = pr - radius; r <= pr + radius; r++) {
            for (int c = pc - radius; c <= pc + radius; c++) {
                if (r >= 0 && r < ROWS && c >= 0 && c < COLS) {
                    map[r][c] = T_EMPTY;
                }
            }
        }
    }

    private void refreshHudStrings() {
        scoreStr = Integer.toString(score);
        levelStr = Integer.toString(level);
        enemyStr = Integer.toString(Math.max(0, enemyTotal - enemySpawned));
        livesStr = Integer.toString(Math.max(0, lives));
        int captured = 0;
        for (int i = 0; i < MAX_POINTS; i++) {
            if (points[i].owner == 0) captured++;
        }
        pointsStr = captured + "/" + MAX_POINTS;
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

        c.drawBitmap(bgBitmap, 0, 0, null);
        c.drawBitmap(terrainBitmap, MAP_X, MAP_Y, null);

        drawPoints(c);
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

        bp.setShader(new LinearGradient(MAP_X - 120, 0, MAP_X, 0, 0x00000000, 0xFF05080D, Shader.TileMode.CLAMP));
        bc.drawRect(MAP_X - 120, 0, MAP_X, VIEW_H, bp);

        bp.setShader(new LinearGradient(MAP_X + MAP_W + 120, 0, MAP_X + MAP_W, 0, 0x00000000, 0xFF05080D, Shader.TileMode.CLAMP));
        bc.drawRect(MAP_X + MAP_W, 0, MAP_X + MAP_W + 120, VIEW_H, bp);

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
        for (int i = 1; i < COLS; i++) {
            terrainCanvas.drawRect(i * TILE - 0.5f, 0, i * TILE + 0.5f, MAP_H, pFill);
        }
        for (int i = 1; i < ROWS; i++) {
            terrainCanvas.drawRect(0, i * TILE - 0.5f, MAP_W, i * TILE + 0.5f, pFill);
        }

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
        updatePlayer(dt);
        updateEnemies(dt);
        updateBullets(dt);
        updateParticles(dt);
        updateSpawner(dt);
        updatePoints(dt);

        // 过关：所有据点归玩家
        if (allPointsCaptured()) {
            score += 200;
            level++;
            refreshHudStrings();
            resetLevel();
        }
    }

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

    private float enemySpeed() {
        return Math.min(ENEMY_SPEED_MAX, ENEMY_SPEED_BASE + (level - 1) * ENEMY_SPEED_GAIN);
    }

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
                    t.aiTimer = 0.8f + rnd() * 1.2f;   // 敌人停顿更长，给玩家反应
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
                t.fireCd = ENEMY_FIRE_CD * (0.6f + rnd() * 0.8f);
            }
        }
    }

    /** 敌人 AI：优先向未占领据点移动；若在玩家据点内，向中心靠拢夺回 */
    private int chooseEnemyDir(Tank t) {
        Point target = null;
        // 找最近的未占领据点
        float bestDist = Float.MAX_VALUE;
        for (int i = 0; i < MAX_POINTS; i++) {
            Point pt = points[i];
            if (pt.owner == 1) continue;
            float dx = pt.x - t.px();
            float dy = pt.y - t.py();
            float d = dx * dx + dy * dy;
            if (d < bestDist) { bestDist = d; target = pt; }
        }

        int back = (t.dir + 2) & 3;
        int best = -1;
        float bestScore = -1f;
        for (int d = 0; d < 4; d++) {
            if (d == back) continue;
            if (!canEnter(t, t.col + DX[d], t.row + DY[d])) continue;
            float s = rnd() * 0.4f;
            if (target != null) {
                float dx = DX[d] * TILE;
                float dy = DY[d] * TILE;
                float tdx = target.x - t.px();
                float tdy = target.y - t.py();
                if (dx * tdx + dy * tdy > 0) s += 0.6f;
            }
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
            if (pt.playerIn && !pt.enemyIn) delta = dt / CAPTURE_TIME;
            else if (pt.enemyIn && !pt.playerIn) delta = -dt / CAPTURE_TIME;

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
        for (int i = 0; i < MAX_POINTS; i++) {
            if (points[i].owner != 0) return false;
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

    private void drawPoints(Canvas c) {
        pFill.setStyle(Paint.Style.FILL);
        pFill.setShader(null);

        // 未占领底圈
        pFill.setColor(0x33FFFFFF);
        for (int i = 0; i < MAX_POINTS; i++) {
            if (points[i].owner == -1) c.drawCircle(points[i].x, points[i].y, POINT_RADIUS, pFill);
        }
        // 玩家据点
        pFill.setColor(0x664EC3F0);
        for (int i = 0; i < MAX_POINTS; i++) {
            if (points[i].owner == 0) c.drawCircle(points[i].x, points[i].y, POINT_RADIUS, pFill);
        }
        // 敌人据点
        pFill.setColor(0x66E8703A);
        for (int i = 0; i < MAX_POINTS; i++) {
            if (points[i].owner == 1) c.drawCircle(points[i].x, points[i].y, POINT_RADIUS, pFill);
        }

        // 中心标记
        pFill.setColor(0xAAFFFFFF);
        for (int i = 0; i < MAX_POINTS; i++) {
            c.drawCircle(points[i].x, points[i].y, 5f, pFill);
        }

        // 进度条（矩形，drawArc 成本高）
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

    private void drawHud(Canvas c) {
        pText.setShader(null);
        pText.setTypeface(TF_BOLD);
        pText.setTextAlign(Paint.Align.LEFT);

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

        // 据点进度（主目标）
        pText.setColor(C_TEXT_DIM);
        pText.setTextSize(20f);
        c.drawText("据点", 36f, 418f, pText);
        pText.setColor(C_PLAYER);
        pText.setTextSize(46f);
        c.drawText(pointsStr, 36f, 470f, pText);

        // 右栏
        pText.setColor(C_TEXT_DIM);
        pText.setTextSize(20f);
        c.drawText("剩余敌人", 1010f, 118f, pText);
        pText.setColor(C_TEXT);
        pText.setTextSize(46f);
        c.drawText(enemyStr, 1010f, 170f, pText);

        pText.setColor(C_TEXT_DIM);
        pText.setTextSize(20f);
        c.drawText("生命", 1010f, 268f, pText);
        pFill.setStyle(Paint.Style.FILL);
        pFill.setColor(C_PLAYER);
        int n = Math.min(lives, 5);
        for (int i = 0; i < n; i++) {
            float x = 1010f + i * 34f;
            c.drawRoundRect(x, 290f, x + 24f, 314f, 4f, 4f, pFill);
        }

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

    // ==================== 内部类 ====================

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

    private static final class Point {
        float x, y;
        float progress;   // -1 全敌, 0 中立, 1 全玩家
        int owner;        // -1 未占领, 0 玩家, 1 敌人
        boolean playerIn, enemyIn;
    }
}