package tv.wanban.apps.kitchenclash;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import java.util.Random;

import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.AppPalette;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;

/**
 * 厨房大乱斗 · 玩法验证版 0.1.1
 * 单遥控器热座，移动/发射双模式，三把武器参数。
 * 纯 Java + Canvas，热路径零分配。
 */
public final class KitchenClashApp implements GameApp {

    // ---------- 常量 ----------
    private static final int DESIGN_W = 1280;
    private static final int DESIGN_H = 720;
    private static final float STEP = 1f / 60f;

    private static final int CELL = 20;
    private static final int COLS = DESIGN_W / CELL; // 64
    private static final int ROWS = DESIGN_H / CELL; // 36

    private static final int MODE_MOVE = 0;
    private static final int MODE_AIM = 1;

    private static final int STATE_TURN_START = 0;
    private static final int STATE_MOVE = 1;
    private static final int STATE_AIM = 2;
    private static final int STATE_FLY = 3;
    private static final int STATE_SETTLE = 4;
    private static final int STATE_MATCH_END = 5;

    private static final int WEAPON_PAN = 0;
    private static final int WEAPON_BEAN = 1;
    private static final int WEAPON_PEPPER = 2;

    private static final float GRAVITY = 520f;
    private static final float WIND_SCALE = 18f;
    private static final float PLAYER_RADIUS = 16f;
    private static final float MAX_HP = 100f;

    private static final float AIM_MIN_ANGLE = -80f;
    private static final float AIM_MAX_ANGLE = 80f;
    private static final float AIM_MIN_POWER = 10f;
    private static final float AIM_MAX_POWER = 100f;
    private static final float ANGLE_STEP = 2f;
    private static final float POWER_STEP = 2f;

    private static final float TURN_LOCK_SEC = 0.8f;
    private static final float PROJ_OWNER_GRACE = 0.12f;

    // 武器参数：弹道/爆炸/击退/地形
    private static final float[] W_GRAVITY = { 520f, 80f, 0f };
    private static final float[] W_WIND = { 1f, 0.25f, 0f };
    private static final float[] W_RADIUS = { 52f, 22f, 0f };
    private static final float[] W_DAMAGE = { 38f, 14f, 10f };
    private static final float[] W_KNOCK = { 260f, 90f, 300f };
    private static final float[] W_TERRAIN = { 1f, 0.5f, 0f };
    private static final float[] W_PEPPER_RANGE = { 0f, 0f, 150f };
    private static final float[] W_PEPPER_HALF_ANGLE = { 0f, 0f, 28f };

    // ---------- 宿主 ----------
    private final AppContext ctx;

    // ---------- Paint / Path 复用 ----------
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path aimPath = new Path();
    private final RectF tmpRect = new RectF();

    // ---------- 输入状态 ----------
    private boolean left, right, up, down;

    // ---------- 游戏状态 ----------
    private int state;
    private int mode;
    private int currentPlayer;
    private int weapon;
    private int winner;

    private float angle;
    private float power;

    private long lastFrame;
    private float acc;
    private float stateTime;
    private float lockTimer;
    private boolean inputLocked;

    private float wind;

    // 玩家
    private final float[] px = new float[2];
    private final float[] py = new float[2];
    private final float[] pvx = new float[2];
    private final float[] pvy = new float[2];
    private final float[] hp = new float[2];
    private final boolean[] alive = new boolean[2];

    // 弹体
    private static final int MAX_PROJ = 8;
    private final float[] projX = new float[MAX_PROJ];
    private final float[] projY = new float[MAX_PROJ];
    private final float[] projVx = new float[MAX_PROJ];
    private final float[] projVy = new float[MAX_PROJ];
    private final float[] projGrace = new float[MAX_PROJ];
    private final int[] projWeapon = new int[MAX_PROJ];
    private final int[] projOwner = new int[MAX_PROJ];
    private int projCount;

    // 地形
    private final byte[] cells = new byte[COLS * ROWS];

    // 文本缓存
    private String hintText = "";
    private String turnText = "";
    private String weaponText = "";
    private String angleText = "";
    private String powerText = "";
    private String windText = "";
    private String hpText0 = "";
    private String hpText1 = "";

    // 字符串变化检测
    private float lastAimAngle = Float.NaN;
    private float lastAimPower = Float.NaN;
    private float lastHp0 = Float.NaN;
    private float lastHp1 = Float.NaN;

    private final Random rnd = new Random(20261225L);

    public KitchenClashApp(AppContext ctx) {
        this.ctx = ctx;
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(26f);
        initTerrain();
    }

    // =====================================================================
    // GameApp 生命周期
    // =====================================================================

    @Override
    public void start(long now) {
        left = right = up = down = false;
        state = STATE_TURN_START;
        mode = MODE_MOVE;
        currentPlayer = 0;
        weapon = WEAPON_PAN;
        winner = -1;
        angle = 45f;
        power = 60f;
        lastFrame = now;
        acc = 0f;
        stateTime = 0f;
        lockTimer = TURN_LOCK_SEC;
        inputLocked = true;
        wind = 0f;
        projCount = 0;
        rnd.setSeed(20261225L);

        lastAimAngle = Float.NaN;
        lastAimPower = Float.NaN;
        lastHp0 = Float.NaN;
        lastHp1 = Float.NaN;

        for (int i = 0; i < 2; i++) {
            alive[i] = true;
            hp[i] = MAX_HP;
            pvx[i] = pvy[i] = 0f;
        }
        px[0] = 220f; py[0] = 300f;
        px[1] = 1060f; py[1] = 300f;

        initTerrain();
        refreshTexts(true);
    }

    @Override
    public void draw(Canvas c, long now) {
        float dt = Math.min(0.05f, Math.max(0f, (now - lastFrame) / 1000f));
        lastFrame = now;
        acc += dt;
        int steps = 0;
        while (acc >= STEP && steps < 3) {
            update(STEP);
            acc -= STEP;
            steps++;
        }
        if (steps == 3) acc = 0f;

        render(c);
    }

    @Override
    public boolean onKeyDown(String action, long now) {
        if (InputActions.MOVE_LEFT.equals(action)) { left = true; return true; }
        if (InputActions.MOVE_RIGHT.equals(action)) { right = true; return true; }
        if (InputActions.MOVE_UP.equals(action)) { up = true; return true; }
        if (InputActions.MOVE_DOWN.equals(action)) { down = true; return true; }

        if (InputActions.MENU.equals(action)) {
            if (!inputLocked) {
                if (state == STATE_MOVE) enterAim();
                else if (state == STATE_AIM) enterMove();
            }
            return true;
        }

        if (InputActions.CONFIRM.equals(action)) {
            if (!inputLocked) {
                if (state == STATE_MOVE) enterAim();
                else if (state == STATE_AIM) fire();
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean onKeyUp(String action, long now) {
        if (InputActions.MOVE_LEFT.equals(action)) { left = false; return true; }
        if (InputActions.MOVE_RIGHT.equals(action)) { right = false; return true; }
        if (InputActions.MOVE_UP.equals(action)) { up = false; return true; }
        if (InputActions.MOVE_DOWN.equals(action)) { down = false; return true; }
        if (InputActions.MENU.equals(action)) return true;
        if (InputActions.CONFIRM.equals(action)) return true;
        return false;
    }

    @Override
    public void pause(long now) {
        left = right = up = down = false;
        acc = 0f;
    }

    @Override
    public void resume(long now) {
        lastFrame = now;
        acc = 0f;
    }

    @Override
    public void stop() {
        left = right = up = down = false;
    }

    // =====================================================================
    // 状态切换
    // =====================================================================

    private void enterAim() {
        if (!alive[currentPlayer]) return;
        state = STATE_AIM;
        mode = MODE_AIM;
        stateTime = 0f;
        refreshTexts(false);
    }

    private void enterMove() {
        state = STATE_MOVE;
        mode = MODE_MOVE;
        stateTime = 0f;
        refreshTexts(false);
    }

    private void fire() {
        if (!alive[currentPlayer]) return;

        if (weapon == WEAPON_PEPPER) {
            applyPepper();
            finishTurn();
            return;
        }
        if (projCount >= MAX_PROJ) return;

        float rad = (float) Math.toRadians(angle);
        float speed = 180f + power * 4.2f;
        float dir = currentPlayer == 0 ? 1f : -1f;
        float vx = (float) Math.cos(rad) * speed * dir;
        float vy = -(float) Math.sin(rad) * speed;

        float len = (float) Math.sqrt(vx * vx + vy * vy);
        float ux = len > 0.001f ? vx / len : dir;
        float uy = len > 0.001f ? vy / len : 0f;
        float offset = PLAYER_RADIUS + 12f;
        float spawnX = px[currentPlayer] + ux * offset;
        float spawnY = py[currentPlayer] - 6f + uy * offset;

        // 若出生点在地形里，回退到玩家位置，靠 grace 避免立即自爆
        if (isSolidAt(spawnX, spawnY)) {
            spawnX = px[currentPlayer];
            spawnY = py[currentPlayer] - 6f;
        }

        int i = projCount++;
        projX[i] = spawnX;
        projY[i] = spawnY;
        projVx[i] = vx;
        projVy[i] = vy;
        projWeapon[i] = weapon;
        projOwner[i] = currentPlayer;
        projGrace[i] = PROJ_OWNER_GRACE;

        state = STATE_FLY;
        stateTime = 0f;
        refreshTexts(false);
    }

    private void finishTurn() {
        state = STATE_SETTLE;
        stateTime = 0f;
        inputLocked = true;
        lockTimer = TURN_LOCK_SEC;
    }

    private void nextTurn() {
        if (!alive[0] || !alive[1]) {
            winner = alive[0] ? 0 : (alive[1] ? 1 : -1);
            state = STATE_MATCH_END;
            stateTime = 0f;
            inputLocked = true;
            refreshTexts(false);
            return;
        }

        currentPlayer = 1 - currentPlayer;
        if (!alive[currentPlayer]) {
            currentPlayer = 1 - currentPlayer;
        }

        mode = MODE_MOVE;
        state = STATE_MOVE;
        stateTime = 0f;
        angle = 45f;
        power = 60f;
        wind = (rnd.nextFloat() * 2f - 1f) * 60f;
        inputLocked = false;
        lockTimer = 0f;
        refreshTexts(true);
    }

    // =====================================================================
    // 逻辑更新
    // =====================================================================

    private void update(float dt) {
        stateTime += dt;

        if (inputLocked) {
            lockTimer -= dt;
            if (lockTimer <= 0f) {
                inputLocked = false;
                lockTimer = 0f;
            }
        }

        switch (state) {
            case STATE_TURN_START:
                if (!inputLocked) {
                    state = STATE_MOVE;
                    mode = MODE_MOVE;
                    stateTime = 0f;
                    refreshTexts(true);
                }
                break;
            case STATE_MOVE:
                updateMove(dt);
                break;
            case STATE_AIM:
                updateAim();
                break;
            case STATE_FLY:
                updateFly(dt);
                break;
            case STATE_SETTLE:
                updateSettle(dt);
                break;
            case STATE_MATCH_END:
            default:
                break;
        }
    }

    private void updateMove(float dt) {
        int p = currentPlayer;
        if (!alive[p]) return;

        float vx = 0f;
        if (left) vx -= 260f;
        if (right) vx += 260f;

        float nx = px[p] + vx * dt;
        if (nx < PLAYER_RADIUS) nx = PLAYER_RADIUS;
        if (nx > DESIGN_W - PLAYER_RADIUS) nx = DESIGN_W - PLAYER_RADIUS;
        if (!isSolidAt(nx, py[p])) {
            px[p] = nx;
        }

        pvy[p] += GRAVITY * dt;
        float ny = py[p] + pvy[p] * dt;
        if (isSolidAt(px[p], ny + PLAYER_RADIUS)) {
            int row = (int) ((ny + PLAYER_RADIUS) / CELL);
            ny = row * CELL - PLAYER_RADIUS;
            pvy[p] = 0f;
        }
        py[p] = ny;

        if (py[p] > DESIGN_H + 40f) {
            alive[p] = false;
            hp[p] = 0f;
            finishTurn();
            return;
        }
        refreshHp();
    }

    private void updateAim() {
        int p = currentPlayer;
        if (!alive[p]) return;

        if (left) angle -= ANGLE_STEP;
        if (right) angle += ANGLE_STEP;
        if (up) power += POWER_STEP;
        if (down) power -= POWER_STEP;

        if (angle < AIM_MIN_ANGLE) angle = AIM_MIN_ANGLE;
        if (angle > AIM_MAX_ANGLE) angle = AIM_MAX_ANGLE;
        if (power < AIM_MIN_POWER) power = AIM_MIN_POWER;
        if (power > AIM_MAX_POWER) power = AIM_MAX_POWER;

        refreshAimText();
    }

    private void updateFly(float dt) {
        if (projCount <= 0) {
            finishTurn();
            return;
        }
        int i = 0;
        int w = projWeapon[i];
        float g = W_GRAVITY[w];
        float wf = wind * W_WIND[w] * WIND_SCALE;

        projVy[i] += g * dt;
        projVx[i] += wf * dt;
        projX[i] += projVx[i] * dt;
        projY[i] += projVy[i] * dt;

        if (projGrace[i] > 0f) {
            projGrace[i] -= dt;
            if (projGrace[i] < 0f) projGrace[i] = 0f;
        }

        // 出界
        if (projX[i] < -80f || projX[i] > DESIGN_W + 80f
                || projY[i] > DESIGN_H + 80f || projY[i] < -200f) {
            projCount = 0;
            finishTurn();
            return;
        }

        // 地形命中
        if (isSolidAt(projX[i], projY[i])) {
            explode(projX[i], projY[i], projWeapon[i], projOwner[i]);
            projCount = 0;
            finishTurn();
            return;
        }

        // 角色命中
        int owner = projOwner[i];
        float hitR = PLAYER_RADIUS + 6f;
        float hitR2 = hitR * hitR;
        for (int p = 0; p < 2; p++) {
            if (!alive[p]) continue;
            if (p == owner && projGrace[i] > 0f) continue;
            float dx = projX[i] - px[p];
            float dy = projY[i] - py[p];
            if (dx * dx + dy * dy <= hitR2) {
                explode(projX[i], projY[i], projWeapon[i], projOwner[i]);
                projCount = 0;
                finishTurn();
                return;
            }
        }
    }

    private void updateSettle(float dt) {
        for (int p = 0; p < 2; p++) {
            if (!alive[p]) continue;
            pvy[p] += GRAVITY * dt;
            pvx[p] *= 0.92f;
            float nx = px[p] + pvx[p] * dt;
            float ny = py[p] + pvy[p] * dt;
            if (!isSolidAt(nx, py[p])) px[p] = nx;
            if (isSolidAt(px[p], ny + PLAYER_RADIUS)) {
                int row = (int) ((ny + PLAYER_RADIUS) / CELL);
                ny = row * CELL - PLAYER_RADIUS;
                pvy[p] = 0f;
            }
            py[p] = ny;
            if (py[p] > DESIGN_H + 40f) {
                alive[p] = false;
                hp[p] = 0f;
            }
            if (hp[p] <= 0f) {
                hp[p] = 0f;
                alive[p] = false;
            }
        }
        refreshHp();

        if (!alive[0] || !alive[1]) {
            winner = alive[0] ? 0 : (alive[1] ? 1 : -1);
            state = STATE_MATCH_END;
            stateTime = 0f;
            inputLocked = true;
            refreshTexts(false);
            return;
        }

        if (stateTime >= 0.7f) {
            nextTurn();
        }
    }

    // =====================================================================
    // 武器结算
    // =====================================================================

    private void explode(float x, float y, int w, int owner) {
        float radius = W_RADIUS[w];
        float damage = W_DAMAGE[w];
        float knock = W_KNOCK[w];

        if (W_TERRAIN[w] > 0f) {
            carveCircle(x, y, radius * W_TERRAIN[w]);
        }

        for (int p = 0; p < 2; p++) {
            if (!alive[p]) continue;
            float dx = px[p] - x;
            float dy = py[p] - y;
            float dist = (float) Math.sqrt(dx * dx + dy * dy);
            if (dist <= radius + PLAYER_RADIUS) {
                float falloff = 1f - Math.min(1f, dist / (radius + PLAYER_RADIUS));
                hp[p] -= damage * (0.4f + 0.6f * falloff);
                if (hp[p] <= 0f) {
                    hp[p] = 0f;
                    alive[p] = false;
                }
                float len = Math.max(1f, dist);
                pvx[p] += dx / len * knock * falloff;
                pvy[p] -= 120f * falloff;
            }
        }
        refreshHp();
    }

    private void applyPepper() {
        int p = currentPlayer;
        float rad = (float) Math.toRadians(angle);
        float dir = p == 0 ? 1f : -1f;
        float cx = px[p];
        float cy = py[p] - 6f;
        float range = W_PEPPER_RANGE[WEAPON_PEPPER];
        float half = (float) Math.toRadians(W_PEPPER_HALF_ANGLE[WEAPON_PEPPER]);

        for (int t = 0; t < 2; t++) {
            if (!alive[t] || t == p) continue;
            float dx = px[t] - cx;
            float dy = py[t] - cy;
            float dist = (float) Math.sqrt(dx * dx + dy * dy);
            if (dist > range) continue;
            float ang = (float) Math.atan2(-dy, dx * dir);
            if (Math.abs(ang) <= half) {
                hp[t] -= W_DAMAGE[WEAPON_PEPPER];
                if (hp[t] <= 0f) { hp[t] = 0f; alive[t] = false; }
                float len = Math.max(1f, dist);
                pvx[t] += dx / len * W_KNOCK[WEAPON_PEPPER];
                pvy[t] -= 160f;
            }
        }
        refreshHp();
    }

    // =====================================================================
    // 地形
    // =====================================================================

    private void initTerrain() {
        for (int i = 0; i < cells.length; i++) cells[i] = 0;

        for (int y = 30; y < ROWS; y++) {
            for (int x = 0; x < COLS; x++) {
                cells[y * COLS + x] = 1;
            }
        }
        fillRect(10, 22, 20, 2);
        fillRect(34, 22, 20, 2);
        fillRect(22, 15, 20, 2);
    }

    private void fillRect(int cx, int cy, int cw, int ch) {
        for (int y = cy; y < cy + ch && y < ROWS; y++) {
            for (int x = cx; x < cx + cw && x < COLS; x++) {
                if (x >= 0 && y >= 0) cells[y * COLS + x] = 1;
            }
        }
    }

    private void carveCircle(float cx, float cy, float r) {
        int minX = Math.max(0, (int) ((cx - r) / CELL));
        int maxX = Math.min(COLS - 1, (int) ((cx + r) / CELL));
        int minY = Math.max(0, (int) ((cy - r) / CELL));
        int maxY = Math.min(ROWS - 1, (int) ((cy + r) / CELL));
        float r2 = r * r;
        for (int y = minY; y <= maxY; y++) {
            float dy = (y * CELL + CELL * 0.5f) - cy;
            for (int x = minX; x <= maxX; x++) {
                float dx = (x * CELL + CELL * 0.5f) - cx;
                if (dx * dx + dy * dy <= r2) {
                    cells[y * COLS + x] = 0;
                }
            }
        }
    }

    private boolean isSolidAt(float x, float y) {
        if (x < 0f || x >= DESIGN_W || y < 0f || y >= DESIGN_H) return false;
        int col = (int) (x / CELL);
        int row = (int) (y / CELL);
        if (col < 0 || col >= COLS || row < 0 || row >= ROWS) return false;
        return cells[row * COLS + col] != 0;
    }

    // =====================================================================
    // 渲染
    // =====================================================================

    private void render(Canvas c) {
        c.drawColor(AppPalette.BACKGROUND);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(AppPalette.SURFACE_ELEVATED);
        for (int y = 0; y < ROWS; y++) {
            int runStart = -1;
            for (int x = 0; x <= COLS; x++) {
                boolean solid = x < COLS && cells[y * COLS + x] != 0;
                if (solid && runStart < 0) {
                    runStart = x;
                } else if (!solid && runStart >= 0) {
                    tmpRect.set(runStart * CELL, y * CELL, x * CELL, (y + 1) * CELL);
                    c.drawRect(tmpRect, paint);
                    runStart = -1;
                }
            }
        }

        for (int p = 0; p < 2; p++) {
            if (!alive[p]) continue;
            paint.setColor(p == currentPlayer ? AppPalette.PRIMARY : AppPalette.TEXT_MUTED);
            c.drawCircle(px[p], py[p], PLAYER_RADIUS, paint);
            if (p == currentPlayer) {
                paint.setColor(AppPalette.ACCENT);
                c.drawCircle(px[p], py[p] - PLAYER_RADIUS - 10f, 5f, paint);
            }
        }

        if (projCount > 0) {
            paint.setColor(AppPalette.ACCENT);
            for (int i = 0; i < projCount; i++) {
                c.drawCircle(projX[i], projY[i], 7f, paint);
            }
        }

        if (state == STATE_AIM) {
            drawAimPreview(c);
        }

        drawHud(c);

        if (inputLocked && (state == STATE_TURN_START || state == STATE_SETTLE)) {
            paint.setColor(AppPalette.SCRIM);
            c.drawRect(0f, DESIGN_H * 0.5f - 60f, DESIGN_W, DESIGN_H * 0.5f + 60f, paint);
            textPaint.setColor(AppPalette.TEXT_PRIMARY);
            textPaint.setTextSize(44f);
            c.drawText(turnText, DESIGN_W * 0.5f, DESIGN_H * 0.5f + 14f, textPaint);
            textPaint.setTextSize(26f);
        }

        if (state == STATE_MATCH_END) {
            paint.setColor(AppPalette.SCRIM);
            c.drawRect(0f, 0f, DESIGN_W, DESIGN_H, paint);
            textPaint.setColor(AppPalette.TEXT_PRIMARY);
            textPaint.setTextSize(52f);
            c.drawText(winner == 0 ? "玩家 1 胜利" : "玩家 2 胜利",
                    DESIGN_W * 0.5f, DESIGN_H * 0.5f, textPaint);
            textPaint.setTextSize(26f);
            c.drawText("按返回键打开暂停", DESIGN_W * 0.5f, DESIGN_H * 0.5f + 50f, textPaint);
        }
    }

    private void drawAimPreview(Canvas c) {
        int p = currentPlayer;
        float rad = (float) Math.toRadians(angle);
        float speed = 180f + power * 4.2f;
        float dir = p == 0 ? 1f : -1f;
        float vx = (float) Math.cos(rad) * speed * dir;
        float vy = -(float) Math.sin(rad) * speed;
        float x = px[p];
        float y = py[p] - 6f;
        float g = W_GRAVITY[weapon];
        float wf = wind * W_WIND[weapon] * WIND_SCALE;

        aimPath.reset();
        aimPath.moveTo(x, y);
        float t = 0f;
        for (int i = 0; i < 28; i++) {
            t += 0.06f;
            float sx = x + vx * t + 0.5f * wf * t * t;
            float sy = y + vy * t + 0.5f * g * t * t;
            if (sx < 0f || sx > DESIGN_W || sy > DESIGN_H || sy < 0f) break;
            aimPath.lineTo(sx, sy);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setColor(AppPalette.ACCENT);
        c.drawPath(aimPath, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawHud(Canvas c) {
        textPaint.setColor(AppPalette.TEXT_PRIMARY);
        textPaint.setTextSize(24f);
        textPaint.setTextAlign(Paint.Align.LEFT);

        c.drawText(hpText0, 24f, 34f, textPaint);
        c.drawText(hpText1, 24f, 64f, textPaint);

        textPaint.setTextAlign(Paint.Align.RIGHT);
        c.drawText(weaponText, DESIGN_W - 24f, 34f, textPaint);
        c.drawText(windText, DESIGN_W - 24f, 64f, textPaint);

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(AppPalette.TEXT_SECONDARY);
        c.drawText(turnText, DESIGN_W * 0.5f, 34f, textPaint);

        if (state == STATE_MOVE) {
            textPaint.setColor(AppPalette.TEXT_MUTED);
            c.drawText(hintText, DESIGN_W * 0.5f, DESIGN_H - 28f, textPaint);
        } else if (state == STATE_AIM) {
            textPaint.setColor(AppPalette.TEXT_PRIMARY);
            c.drawText(angleText + "  " + powerText, DESIGN_W * 0.5f, DESIGN_H - 28f, textPaint);
        }
    }

    // =====================================================================
    // 文本缓存
    // =====================================================================

    private void refreshTexts(boolean newTurn) {
        refreshHp();
        refreshAimText();
        refreshWeaponText();
        refreshWindText();
        if (newTurn || turnText.isEmpty()) {
            turnText = "玩家 " + (currentPlayer + 1) + " 操作";
        }
        hintText = "方向键移动  OK 瞄准  菜单键切换";
    }

    private void refreshHp() {
        if (hp[0] != lastHp0) {
            lastHp0 = hp[0];
            hpText0 = "玩家1 HP " + (int) Math.max(0f, hp[0]);
        }
        if (hp[1] != lastHp1) {
            lastHp1 = hp[1];
            hpText1 = "玩家2 HP " + (int) Math.max(0f, hp[1]);
        }
    }

    private void refreshAimText() {
        if (angle != lastAimAngle) {
            lastAimAngle = angle;
            angleText = "角度 " + (int) angle + "°";
        }
        if (power != lastAimPower) {
            lastAimPower = power;
            powerText = "力度 " + (int) power + "%";
        }
    }

    private void refreshWeaponText() {
        if (weapon == WEAPON_PAN) weaponText = "平底锅";
        else if (weapon == WEAPON_BEAN) weaponText = "吸管豆";
        else weaponText = "胡椒粉";
    }

    private void refreshWindText() {
        windText = "风 " + (int) wind;
    }
}