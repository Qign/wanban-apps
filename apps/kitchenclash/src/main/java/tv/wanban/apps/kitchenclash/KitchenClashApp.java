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
 * 厨房大乱斗 · 0.2.0
 * 单人挑战（5 发随机靶子）+ 双人热座，随机地形/武器/风向，toast 轻提示。
 */
public final class KitchenClashApp implements GameApp {

    // ---------- 常量 ----------
    private static final int DESIGN_W = 1280;
    private static final int DESIGN_H = 720;
    private static final float STEP = 1f / 60f;

    private static final int CELL = 20;
    private static final int COLS = DESIGN_W / CELL; // 64
    private static final int ROWS = DESIGN_H / CELL; // 36
    private static final float GROUND_Y = 30f * CELL; // 600

    private static final int MODE_SOLO = 0;
    private static final int MODE_DUEL = 1;
    private static final int MODE_MOVE = 0;
    private static final int MODE_AIM = 1;

    private static final int STATE_MODE_SELECT = 0;
    private static final int STATE_TURN_START = 1;
    private static final int STATE_MOVE = 2;
    private static final int STATE_AIM = 3;
    private static final int STATE_FLY = 4;
    private static final int STATE_SETTLE = 5;
    private static final int STATE_MATCH_END = 6;
    private static final int STATE_SOLO_END = 7;

    private static final int WEAPON_PAN = 0;
    private static final int WEAPON_BEAN = 1;
    private static final int WEAPON_PEPPER = 2;
    private static final int WEAPON_COUNT = 3;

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

    private static final int SOLO_AMMO = 5;
    private static final int MAX_TARGETS = 3;
    private static final float TARGET_R = 24f;

    private static final int PLAT_MAX = 4;
    private static final int PLAT_H = 2;

    private static final String HINT_TEXT = "方向键移动  OK 瞄准  菜单键切换";
    private static final String SELECT_HINT = "左右切换  OK 确认";

    // 武器参数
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

    // ---------- 输入 ----------
    private boolean left, right, up, down;

    // ---------- 模式选择 ----------
    private int selectIndex;
    private long lastSelectTime;

    // ---------- 游戏状态 ----------
    private int gameMode;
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

    // 单人挑战
    private int ammo;
    private int score;
    private int bestScoreValue;

    // 玩家
    private final float[] px = new float[2];
    private final float[] py = new float[2];
    private final float[] pvx = new float[2];
    private final float[] pvy = new float[2];
    private final float[] hp = new float[2];
    private final boolean[] alive = new boolean[2];

    // 靶子
    private final float[] tx = new float[MAX_TARGETS];
    private final float[] ty = new float[MAX_TARGETS];
    private final boolean[] tAlive = new boolean[MAX_TARGETS];
    private final boolean[] tGold = new boolean[MAX_TARGETS];

    // 平台
    private final int[] platX = new int[PLAT_MAX];
    private final int[] platY = new int[PLAT_MAX];
    private final int[] platW = new int[PLAT_MAX];
    private int platCount;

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
    private String turnText = "";
    private String weaponText = "";
    private String angleText = "";
    private String powerText = "";
    private String windText = "";
    private String hpText0 = "";
    private String hpText1 = "";
    private String scoreText = "";
    private String ammoText = "";
    private String bestText = "";

    private float lastAimAngle = Float.NaN;
    private float lastAimPower = Float.NaN;
    private float lastHp0 = Float.NaN;
    private float lastHp1 = Float.NaN;
    private int lastScore = Integer.MIN_VALUE;
    private int lastAmmo = Integer.MIN_VALUE;
    private int lastBest = Integer.MIN_VALUE;

    private final Random rnd = new Random(20261226L);

    public KitchenClashApp(AppContext ctx) {
        this.ctx = ctx;
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(26f);
    }

    // =====================================================================
    // 生命周期
    // =====================================================================

    @Override
    public void start(long now) {
        clearHeld();
        selectIndex = 0;
        lastSelectTime = now - 1000L;
        gameMode = MODE_SOLO;
        state = STATE_MODE_SELECT;
        mode = MODE_MOVE;
        currentPlayer = 0;
        weapon = WEAPON_PAN;
        winner = -1;
        angle = 45f;
        power = 60f;
        lastFrame = now;
        acc = 0f;
        stateTime = 0f;
        lockTimer = 0f;
        inputLocked = false;
        wind = 0f;
        projCount = 0;
        ammo = SOLO_AMMO;
        score = 0;
        bestScoreValue = ctx.bestScore();
        rnd.setSeed(20261226L);

        lastAimAngle = Float.NaN;
        lastAimPower = Float.NaN;
        lastHp0 = Float.NaN;
        lastHp1 = Float.NaN;
        lastScore = Integer.MIN_VALUE;
        lastAmmo = Integer.MIN_VALUE;
        lastBest = Integer.MIN_VALUE;
        turnText = "";
        weaponText = "";
        angleText = "";
        powerText = "";
        windText = "";
        hpText0 = "";
        hpText1 = "";
        scoreText = "";
        ammoText = "";
        bestText = "";

        for (int i = 0; i < 2; i++) {
            alive[i] = false;
            hp[i] = 0f;
            pvx[i] = pvy[i] = 0f;
            px[i] = py[i] = 0f;
        }
        for (int i = 0; i < MAX_TARGETS; i++) {
            tAlive[i] = false;
            tGold[i] = false;
            tx[i] = ty[i] = 0f;
        }
        platCount = 0;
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
        if (state == STATE_MODE_SELECT) {
            if (InputActions.MOVE_LEFT.equals(action) || InputActions.MOVE_RIGHT.equals(action)) {
                if (now - lastSelectTime > 200L) {
                    selectIndex = 1 - selectIndex;
                    lastSelectTime = now;
                }
                return true;
            }
            if (InputActions.CONFIRM.equals(action)) {
                confirmMode();
                return true;
            }
            if (InputActions.MENU.equals(action)) return true;
            return false;
        }

        if (InputActions.MOVE_LEFT.equals(action)) { if (!inputLocked) left = true; return true; }
        if (InputActions.MOVE_RIGHT.equals(action)) { if (!inputLocked) right = true; return true; }
        if (InputActions.MOVE_UP.equals(action)) { if (!inputLocked) up = true; return true; }
        if (InputActions.MOVE_DOWN.equals(action)) { if (!inputLocked) down = true; return true; }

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
        clearHeld();
        acc = 0f;
    }

    @Override
    public void resume(long now) {
        clearHeld();
        lastFrame = now;
        acc = 0f;
    }

    @Override
    public void stop() {
        clearHeld();
    }

    private void clearHeld() {
        left = right = up = down = false;
    }

    // =====================================================================
    // 模式选择 / 开局
    // =====================================================================

    private void confirmMode() {
        gameMode = selectIndex == 0 ? MODE_SOLO : MODE_DUEL;
        initMatch();
        ctx.toast(gameMode == MODE_SOLO ? "单人挑战" : "双人对战");
    }

    private void initMatch() {
        clearHeld();
        randomizeTerrain();
        initPlayers();
        projCount = 0;
        winner = -1;
        angle = 45f;
        power = 60f;
        stateTime = 0f;

        if (gameMode == MODE_SOLO) {
            ammo = SOLO_AMMO;
            score = 0;
            spawnTargets();
        }

        rollWeapon();
        wind = (rnd.nextFloat() * 2f - 1f) * 60f;

        mode = MODE_MOVE;
        state = STATE_TURN_START;
        inputLocked = true;
        lockTimer = TURN_LOCK_SEC;
        refreshAll();
    }

    private void initPlayers() {
        for (int i = 0; i < 2; i++) {
            alive[i] = false;
            hp[i] = 0f;
            pvx[i] = pvy[i] = 0f;
            px[i] = py[i] = 0f;
        }
        if (gameMode == MODE_SOLO) {
            alive[0] = true;
            hp[0] = MAX_HP;
            px[0] = 120f + rnd.nextInt(160);
            py[0] = GROUND_Y - PLAYER_RADIUS;
            currentPlayer = 0;
        } else {
            alive[0] = alive[1] = true;
            hp[0] = hp[1] = MAX_HP;
            px[0] = 120f + rnd.nextInt(160);
            py[0] = GROUND_Y - PLAYER_RADIUS;
            px[1] = 1000f + rnd.nextInt(160);
            py[1] = GROUND_Y - PLAYER_RADIUS;
            currentPlayer = 0;
        }
    }

    private void respawnPlayer(int p) {
        px[p] = 120f + rnd.nextInt(160);
        py[p] = GROUND_Y - PLAYER_RADIUS;
        pvx[p] = pvy[p] = 0f;
        hp[p] = MAX_HP;
        alive[p] = true;
    }

    // =====================================================================
    // 随机地形 / 靶子 / 武器
    // =====================================================================

    private void randomizeTerrain() {
        for (int i = 0; i < cells.length; i++) cells[i] = 0;

        // 底部固定台面
        for (int y = 30; y < ROWS; y++) {
            for (int x = 0; x < COLS; x++) {
                cells[y * COLS + x] = 1;
            }
        }

        platCount = 0;
        int tries = 0;
        while (platCount < 3 && tries < 200) {
            tries++;
            int w = 4 + rnd.nextInt(5); // 4..8
            int x = 4 + rnd.nextInt(COLS - w - 8);
            int y = 12 + rnd.nextInt(14); // 12..25

            boolean ok = true;
            for (int i = 0; i < platCount; i++) {
                if (x < platX[i] + platW[i] + 2 && x + w + 2 > platX[i]
                        && Math.abs(y - platY[i]) < 4) {
                    ok = false;
                    break;
                }
            }
            if (!ok) continue;

            platX[platCount] = x;
            platY[platCount] = y;
            platW[platCount] = w;
            platCount++;
        }

        for (int i = 0; i < platCount; i++) {
            fillRect(platX[i], platY[i], platW[i], PLAT_H);
        }
    }

    private void fillRect(int cx, int cy, int cw, int ch) {
        for (int y = cy; y < cy + ch && y < ROWS; y++) {
            for (int x = cx; x < cx + cw && x < COLS; x++) {
                if (x >= 0 && y >= 0) cells[y * COLS + x] = 1;
            }
        }
    }

    private void spawnTargets() {
        for (int i = 0; i < MAX_TARGETS; i++) {
            tAlive[i] = false;
            tGold[i] = false;
            tx[i] = ty[i] = 0f;
        }

        int placed = 0;
        int tries = 0;
        while (placed < MAX_TARGETS && tries < 200) {
            tries++;
            float cx, cy;
            if (platCount > 0 && rnd.nextBoolean()) {
                int p = rnd.nextInt(platCount);
                cx = (platX[p] + platW[p] * 0.5f) * CELL;
                cy = platY[p] * CELL - TARGET_R;
            } else {
                cx = 100f + rnd.nextInt(1080);
                cy = GROUND_Y - TARGET_R;
            }

            // 避开玩家
            float pdx = cx - px[0];
            float pdy = cy - py[0];
            if (pdx * pdx + pdy * pdy < 100f * 100f) continue;

            // 避开其它靶子
            boolean ok = true;
            for (int j = 0; j < placed; j++) {
                float dx = cx - tx[j];
                float dy = cy - ty[j];
                if (dx * dx + dy * dy < 80f * 80f) {
                    ok = false;
                    break;
                }
            }
            if (!ok) continue;

            tx[placed] = cx;
            ty[placed] = cy;
            tAlive[placed] = true;
            placed++;
        }

        if (placed > 0) {
            tGold[rnd.nextInt(placed)] = true;
        }
    }

    private void rollWeapon() {
        weapon = rnd.nextInt(WEAPON_COUNT);
        refreshWeaponText();
    }

    // =====================================================================
    // 状态切换
    // =====================================================================

    private void enterAim() {
        if (!alive[currentPlayer]) return;
        state = STATE_AIM;
        mode = MODE_AIM;
        stateTime = 0f;
        refreshAimText();
    }

    private void enterMove() {
        state = STATE_MOVE;
        mode = MODE_MOVE;
        stateTime = 0f;
    }

    private void fire() {
        if (!alive[currentPlayer]) return;

        if (gameMode == MODE_SOLO && ammo > 0) {
            ammo--;
            refreshScore();
        }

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
    }

    private void finishTurn() {
        state = STATE_SETTLE;
        stateTime = 0f;
        inputLocked = true;
        lockTimer = TURN_LOCK_SEC;
    }

    private void nextTurn() {
        clearHeld();

        if (gameMode == MODE_SOLO) {
            if (ammo <= 0) {
                state = STATE_SOLO_END;
                inputLocked = true;
                if (score > bestScoreValue) bestScoreValue = score;
                ctx.submitScore(score);
                refreshScore();
                ctx.toast("本局得分 " + score);
                return;
            }
            spawnTargets();
            rollWeapon();
            wind = (rnd.nextFloat() * 2f - 1f) * 60f;
            mode = MODE_MOVE;
            state = STATE_TURN_START;
            stateTime = 0f;
            inputLocked = true;
            lockTimer = TURN_LOCK_SEC;
            refreshAll();
            ctx.toast("剩余 " + ammo + " 发");
            return;
        }

        // 双人
        if (!alive[0] || !alive[1]) {
            winner = alive[0] ? 0 : (alive[1] ? 1 : -1);
            state = STATE_MATCH_END;
            stateTime = 0f;
            inputLocked = true;
            ctx.toast(winner == 0 ? "玩家 1 胜利" : "玩家 2 胜利");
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
        rollWeapon();
        refreshAll();
        ctx.toast("轮到玩家 " + (currentPlayer + 1));
    }

    // =====================================================================
    // 更新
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
                    refreshTurnText();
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
            if (gameMode == MODE_SOLO) {
                respawnPlayer(p);
            } else {
                alive[p] = false;
                hp[p] = 0f;
                finishTurn();
                return;
            }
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

        if (projX[i] < -80f || projX[i] > DESIGN_W + 80f
                || projY[i] > DESIGN_H + 80f || projY[i] < -200f) {
            projCount = 0;
            finishTurn();
            return;
        }

        // 单人：靶子命中
        if (gameMode == MODE_SOLO) {
            float hitR = TARGET_R + 6f;
            float hitR2 = hitR * hitR;
            for (int t = 0; t < MAX_TARGETS; t++) {
                if (!tAlive[t]) continue;
                float dx = projX[i] - tx[t];
                float dy = projY[i] - ty[t];
                if (dx * dx + dy * dy <= hitR2) {
                    explode(projX[i], projY[i], projWeapon[i], projOwner[i]);
                    projCount = 0;
                    finishTurn();
                    return;
                }
            }
        }

        // 地形命中
        if (isSolidAt(projX[i], projY[i])) {
            explode(projX[i], projY[i], projWeapon[i], projOwner[i]);
            projCount = 0;
            finishTurn();
            return;
        }

        // 双人：角色命中
        if (gameMode == MODE_DUEL) {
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
                if (gameMode == MODE_SOLO) {
                    respawnPlayer(p);
                } else {
                    alive[p] = false;
                    hp[p] = 0f;
                }
            }

            if (gameMode == MODE_DUEL && hp[p] <= 0f) {
                hp[p] = 0f;
                alive[p] = false;
            }
        }
        refreshHp();

        if (gameMode == MODE_DUEL) {
            if (!alive[0] || !alive[1]) {
                winner = alive[0] ? 0 : (alive[1] ? 1 : -1);
                state = STATE_MATCH_END;
                stateTime = 0f;
                inputLocked = true;
                ctx.toast(winner == 0 ? "玩家 1 胜利" : "玩家 2 胜利");
                return;
            }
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

        if (gameMode == MODE_SOLO) {
            // 玩家只击退不扣血
            int p = 0;
            if (alive[p]) {
                float dx = px[p] - x;
                float dy = py[p] - y;
                float dist = (float) Math.sqrt(dx * dx + dy * dy);
                if (dist <= radius + PLAYER_RADIUS) {
                    float falloff = 1f - Math.min(1f, dist / (radius + PLAYER_RADIUS));
                    float len = Math.max(1f, dist);
                    pvx[p] += dx / len * knock * falloff;
                    pvy[p] -= 120f * falloff;
                }
            }
            // 靶子
            for (int t = 0; t < MAX_TARGETS; t++) {
                if (!tAlive[t]) continue;
                float dx = tx[t] - x;
                float dy = ty[t] - y;
                float dist = (float) Math.sqrt(dx * dx + dy * dy);
                if (dist <= radius + TARGET_R) {
                    hitTarget(t);
                }
            }
            return;
        }

        // 双人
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

    private void hitTarget(int t) {
        if (!tAlive[t]) return;
        int gain = tGold[t] ? 300 : 100;
        score += gain;
        tAlive[t] = false;
        refreshScore();
        ctx.toast(tGold[t] ? "金靶 +300" : "命中 +100");
    }

    private void applyPepper() {
        int p = currentPlayer;
        float cx = px[p];
        float cy = py[p] - 6f;
        float range = W_PEPPER_RANGE[WEAPON_PEPPER];
        float half = W_PEPPER_HALF_ANGLE[WEAPON_PEPPER];

        if (gameMode == MODE_SOLO) {
            for (int t = 0; t < MAX_TARGETS; t++) {
                if (!tAlive[t]) continue;
                float dx = tx[t] - cx;
                float dy = ty[t] - cy;
                float dist = (float) Math.sqrt(dx * dx + dy * dy);
                if (dist > range) continue;
                float angDeg = (float) Math.toDegrees(Math.atan2(-dy, dx));
                if (Math.abs(angDeg - angle) <= half) {
                    hitTarget(t);
                }
            }
            return;
        }

        float dir = p == 0 ? 1f : -1f;
        float halfRad = (float) Math.toRadians(half);
        for (int t = 0; t < 2; t++) {
            if (!alive[t] || t == p) continue;
            float dx = px[t] - cx;
            float dy = py[t] - cy;
            float dist = (float) Math.sqrt(dx * dx + dy * dy);
            if (dist > range) continue;
            float ang = (float) Math.atan2(-dy, dx * dir);
            if (Math.abs(ang) <= halfRad) {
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
        if (state == STATE_MODE_SELECT) {
            renderModeSelect(c);
            return;
        }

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

        if (gameMode == MODE_SOLO) {
            drawTargets(c);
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

        if (state == STATE_SOLO_END) {
            paint.setColor(AppPalette.SCRIM);
            c.drawRect(0f, 0f, DESIGN_W, DESIGN_H, paint);
            textPaint.setColor(AppPalette.TEXT_PRIMARY);
            textPaint.setTextSize(52f);
            c.drawText("挑战结束", DESIGN_W * 0.5f, 280f, textPaint);
            textPaint.setColor(AppPalette.ACCENT);
            textPaint.setTextSize(44f);
            c.drawText(scoreText, DESIGN_W * 0.5f, 360f, textPaint);
            textPaint.setColor(AppPalette.TEXT_SECONDARY);
            textPaint.setTextSize(28f);
            if (bestText.length() > 0) {
                c.drawText(bestText, DESIGN_W * 0.5f, 410f, textPaint);
            }
            textPaint.setColor(AppPalette.TEXT_MUTED);
            textPaint.setTextSize(24f);
            c.drawText("按返回键打开暂停", DESIGN_W * 0.5f, 460f, textPaint);
        }
    }

    private void renderModeSelect(Canvas c) {
        c.drawColor(AppPalette.BACKGROUND);

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(AppPalette.TEXT_PRIMARY);
        textPaint.setTextSize(56f);
        c.drawText("厨房大乱斗", DESIGN_W * 0.5f, 200f, textPaint);

        textPaint.setColor(AppPalette.TEXT_SECONDARY);
        textPaint.setTextSize(28f);
        c.drawText("选择模式", DESIGN_W * 0.5f, 260f, textPaint);

        drawOption(c, 0, 340f, 320f, 280f, 110f, "单人挑战", "5 发随机靶子");
        drawOption(c, 1, 660f, 320f, 280f, 110f, "双人对战", "本地热座轮流");

        textPaint.setColor(AppPalette.TEXT_MUTED);
        textPaint.setTextSize(24f);
        c.drawText(SELECT_HINT, DESIGN_W * 0.5f, 680f, textPaint);
    }

    private void drawOption(Canvas c, int index, float x, float y, float w, float h,
                            String title, String sub) {
        boolean selected = selectIndex == index;
        tmpRect.set(x, y, x + w, y + h);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(selected ? AppPalette.SURFACE_ELEVATED : AppPalette.SURFACE);
        c.drawRect(tmpRect, paint);

        if (selected) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(4f);
            paint.setColor(AppPalette.ACCENT);
            c.drawRect(tmpRect, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(selected ? AppPalette.PRIMARY : AppPalette.TEXT_PRIMARY);
        textPaint.setTextSize(34f);
        c.drawText(title, x + w * 0.5f, y + 50f, textPaint);

        textPaint.setColor(AppPalette.TEXT_SECONDARY);
        textPaint.setTextSize(22f);
        c.drawText(sub, x + w * 0.5f, y + 85f, textPaint);
    }

    private void drawTargets(Canvas c) {
        paint.setStyle(Paint.Style.FILL);

        // 普通靶
        paint.setColor(AppPalette.ERROR);
        for (int t = 0; t < MAX_TARGETS; t++) {
            if (!tAlive[t] || tGold[t]) continue;
            c.drawCircle(tx[t], ty[t], TARGET_R, paint);
        }

        // 金靶：外圈 + 内圈
        for (int t = 0; t < MAX_TARGETS; t++) {
            if (!tAlive[t] || !tGold[t]) continue;
            paint.setColor(AppPalette.ACCENT);
            c.drawCircle(tx[t], ty[t], TARGET_R, paint);
            paint.setColor(AppPalette.BACKGROUND);
            c.drawCircle(tx[t], ty[t], TARGET_R * 0.45f, paint);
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
        textPaint.setTextSize(24f);

        if (gameMode == MODE_SOLO) {
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setColor(AppPalette.TEXT_PRIMARY);
            c.drawText(scoreText, 24f, 34f, textPaint);
            if (bestText.length() > 0) {
                textPaint.setColor(AppPalette.TEXT_SECONDARY);
                c.drawText(bestText, 24f, 64f, textPaint);
            }

            textPaint.setTextAlign(Paint.Align.RIGHT);
            textPaint.setColor(AppPalette.TEXT_PRIMARY);
            c.drawText(ammoText, DESIGN_W - 24f, 34f, textPaint);
            textPaint.setColor(AppPalette.TEXT_SECONDARY);
            c.drawText(windText, DESIGN_W - 24f, 64f, textPaint);
        } else {
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setColor(AppPalette.TEXT_PRIMARY);
            c.drawText(hpText0, 24f, 34f, textPaint);
            c.drawText(hpText1, 24f, 64f, textPaint);

            textPaint.setTextAlign(Paint.Align.RIGHT);
            c.drawText(weaponText, DESIGN_W - 24f, 34f, textPaint);
            c.drawText(windText, DESIGN_W - 24f, 64f, textPaint);
        }

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(AppPalette.TEXT_SECONDARY);
        c.drawText(turnText, DESIGN_W * 0.5f, 34f, textPaint);

        if (state == STATE_MOVE) {
            textPaint.setColor(AppPalette.TEXT_MUTED);
            c.drawText(HINT_TEXT, DESIGN_W * 0.5f, DESIGN_H - 28f, textPaint);
        } else if (state == STATE_AIM) {
            textPaint.setColor(AppPalette.TEXT_PRIMARY);
            c.drawText(angleText + "  " + powerText, DESIGN_W * 0.5f, DESIGN_H - 28f, textPaint);
        }
    }

    // =====================================================================
    // 文本缓存
    // =====================================================================

    private void refreshAll() {
        refreshHp();
        refreshAimText();
        refreshWeaponText();
        refreshWindText();
        refreshScore();
        refreshTurnText();
    }

    private void refreshTurnText() {
        if (gameMode == MODE_SOLO) {
            if (state == STATE_TURN_START) {
                turnText = "剩余 " + ammo + " 发";
            } else {
                turnText = "单人挑战";
            }
        } else {
            turnText = "玩家 " + (currentPlayer + 1) + " 操作";
        }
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

    private void refreshScore() {
        if (score != lastScore) {
            lastScore = score;
            scoreText = "得分 " + score;
        }
        if (ammo != lastAmmo) {
            lastAmmo = ammo;
            ammoText = "弹药 " + ammo + "/" + SOLO_AMMO;
        }
        if (bestScoreValue != lastBest) {
            lastBest = bestScoreValue;
            bestText = bestScoreValue > 0 ? "最高 " + bestScoreValue : "";
        }
    }
}