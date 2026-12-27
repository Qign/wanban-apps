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
    // 地图
    private static final int COLS = 9;
    private static final int ROWS = 7;
    private static final int TILE_COUNT = COLS * ROWS;
    private static final float HEX_R = 44f;

    // 格子类型
    private static final int NEUTRAL = 0;
    private static final int OWNED_EMPTY = 1;
    private static final int FARM = 2;
    private static final int MINE = 3;
    private static final int ARCHER = 4;
    private static final int BLADE = 5;
    private static final int SHIELD = 6;
    private static final int BASE = 7;

    private static final int MAX_MONSTERS = 64;
    private static final int MAX_EFFECTS = 32;
    private static final float STEP = 1f / 60f;

    private static final int[] BUILD_KIND = { FARM, MINE, ARCHER, BLADE, SHIELD };
    private static final int[] BUILD_COST = { 60, 90, 70, 60, 50 };
    private static final String[] MENU_LABELS = {
            "田 60", "矿 90", "弓 70", "刀 60", "盾 50", "取消"
    };

    private static final int[] ND_R = { 0, 0, -1, -1, 1, 1 };
    private static final int[] ND_C_EVEN = { 1, -1, 0, -1, 0, -1 };
    private static final int[] ND_C_ODD = { 1, -1, 1, 0, 1, 0 };

    private static final String L_EMPTY = "地";
    private static final String L_FARM = "田";
    private static final String L_MINE = "矿";
    private static final String L_ARCHER = "弓";
    private static final String L_BLADE = "刀";
    private static final String L_SHIELD = "盾";
    private static final String L_BASE = "帅";
    private static final String L_EXPAND = "扩";

    private static final int HP_BACK_COLOR = 0xFF461414;

    private final AppContext ctx;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hudPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path hexPath = new Path();
    private final RectF tmpRect = new RectF();
    private final Random random = new Random(20261227L);

    private final int[] kindColors = new int[8];

    // 地图数据
    private final int[] tileKind = new int[TILE_COUNT];
    private final float[] tileTimer = new float[TILE_COUNT];
    private final float[] tileCooldown = new float[TILE_COUNT];
    private final float[] gridX = new float[TILE_COUNT];
    private final float[] gridY = new float[TILE_COUNT];
    private final float[] hexDx = new float[6];
    private final float[] hexDy = new float[6];

    // 怪物池
    private final boolean[] mAlive = new boolean[MAX_MONSTERS];
    private final float[] mx = new float[MAX_MONSTERS];
    private final float[] my = new float[MAX_MONSTERS];
    private final float[] mHp = new float[MAX_MONSTERS];
    private final float[] mMaxHp = new float[MAX_MONSTERS];
    private final float[] mSpeed = new float[MAX_MONSTERS];
    private final float[] mSlow = new float[MAX_MONSTERS];
    private final int[] mReward = new int[MAX_MONSTERS];

    // 攻击线特效
    private final float[] eX1 = new float[MAX_EFFECTS];
    private final float[] eY1 = new float[MAX_EFFECTS];
    private final float[] eX2 = new float[MAX_EFFECTS];
    private final float[] eY2 = new float[MAX_EFFECTS];
    private final float[] eTtl = new float[MAX_EFFECTS];

    private float hspace;
    private float originX;
    private float originY;
    private float spawnMinX;
    private float spawnMaxX;
    private int baseIndex;
    private float baseX;
    private float baseY;

    // 游戏状态
    private int gold;
    private int ownedCount;
    private int baseHp;
    private int wave;
    private int waveRemaining;
    private int kills;
    private int bestScore;
    private int expandCost;
    private int cursorCol;
    private int cursorRow;
    private int menuIndex;

    private float spawnTimer;
    private float waveBreak;
    private float hintTimer;
    private float acc;
    private long lastFrame;

    private boolean menuOpen;
    private boolean gameOver;
    private boolean hudDirty;
    private boolean scoreSubmitted;
    private boolean resetRequested;

    private String goldText = "";
    private String waveText = "";
    private String hpText = "";
    private String bestText = "";
    private String expandText = "";
    private String hintText = "";

    public HexTdGame(AppContext ctx) {
        this.ctx = ctx;

        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);
        hudPaint.setTextAlign(Paint.Align.LEFT);

        kindColors[NEUTRAL] = Color.rgb(44, 50, 58);
        kindColors[OWNED_EMPTY] = Color.rgb(32, 84, 92);
        kindColors[FARM] = Color.rgb(70, 96, 44);
        kindColors[MINE] = Color.rgb(96, 78, 48);
        kindColors[ARCHER] = Color.rgb(42, 84, 124);
        kindColors[BLADE] = Color.rgb(120, 60, 52);
        kindColors[SHIELD] = Color.rgb(92, 96, 108);
        kindColors[BASE] = Color.rgb(130, 96, 32);

        hspace = (float) (Math.sqrt(3.0) * HEX_R);
        originX = (1280f - (COLS * hspace + hspace * 0.5f)) * 0.5f;
        originY = 132f;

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
        spawnMinX = originX;
        spawnMaxX = originX + (COLS - 1) * hspace + hspace * 0.5f;
    }

    public void start(long now) {
        reset(now);
    }

    private void reset(long now) {
        for (int i = 0; i < TILE_COUNT; i++) {
            tileKind[i] = NEUTRAL;
            tileTimer[i] = 0f;
            tileCooldown[i] = 0f;
        }
        for (int i = 0; i < MAX_MONSTERS; i++) {
            mAlive[i] = false;
            mSlow[i] = 0f;
        }
        for (int i = 0; i < MAX_EFFECTS; i++) {
            eTtl[i] = 0f;
        }

        tileKind[baseIndex] = BASE;
        ownedCount = 1;
        gold = 300;
        baseHp = 100;
        wave = 1;
        waveRemaining = 6;
        kills = 0;
        spawnTimer = 1.0f;
        waveBreak = 0f;
        hintTimer = 0f;
        acc = 0f;
        lastFrame = now;
        cursorCol = COLS / 2;
        cursorRow = ROWS - 2;
        menuIndex = 0;
        menuOpen = false;
        gameOver = false;
        hudDirty = false;
        scoreSubmitted = false;
        resetRequested = false;
        hintText = "";
        bestScore = ctx.bestScore();
        refreshHud();
    }

    private int currentScore() {
        return kills * 10 + wave * 50;
    }

    private void refreshHud() {
        expandCost = 80 + ownedCount * 12;
        goldText = "金 " + gold;
        waveText = "波 " + wave;
        hpText = "城 " + baseHp;
        bestText = "最高 " + Math.max(bestScore, currentScore());
        expandText = "扩 " + expandCost;
        hudDirty = false;
    }

    private void hint(String s) {
        hintText = s;
        hintTimer = 1.6f;
    }

    private int cursorIdx() {
        return cursorRow * COLS + cursorCol;
    }

    private int neighborCol(int row, int col, int dir) {
        return col + ((row & 1) == 0 ? ND_C_EVEN[dir] : ND_C_ODD[dir]);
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

    public boolean onKeyDown(String action, long now) {
        if (InputActions.CONFIRM.equals(action)) {
            if (gameOver) {
                resetRequested = true;
                return true;
            }
            if (menuOpen) {
                confirmBuild();
                return true;
            }
            tryExpandOrOpen();
            return true;
        }

        if (menuOpen) {
            if (InputActions.MOVE_UP.equals(action)) {
                menuIndex = (menuIndex + 5) % 6;
                return true;
            }
            if (InputActions.MOVE_DOWN.equals(action)) {
                menuIndex = (menuIndex + 1) % 6;
                return true;
            }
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

    private void tryExpandOrOpen() {
        int idx = cursorIdx();
        int kind = tileKind[idx];

        if (kind == NEUTRAL) {
            if (!hasOwnedNeighbor(cursorCol, cursorRow)) {
                hint("需相邻领地");
                return;
            }
            int cost = 80 + ownedCount * 12;
            if (gold < cost) {
                hint("金币不足");
                return;
            }
            gold -= cost;
            tileKind[idx] = OWNED_EMPTY;
            ownedCount++;
            hudDirty = true;
            hint("已扩张");
        } else if (kind == OWNED_EMPTY) {
            menuOpen = true;
            menuIndex = 0;
        } else {
            hint("已占用");
        }
    }

    private void confirmBuild() {
        if (menuIndex == 5) {
            menuOpen = false;
            return;
        }
        int idx = cursorIdx();
        if (tileKind[idx] != OWNED_EMPTY) {
            menuOpen = false;
            return;
        }
        int cost = BUILD_COST[menuIndex];
        if (gold < cost) {
            hint("金币不足");
            return;
        }
        gold -= cost;
        tileKind[idx] = BUILD_KIND[menuIndex];
        tileTimer[idx] = 0f;
        tileCooldown[idx] = 0f;
        menuOpen = false;
        hudDirty = true;
        hint("已建造");
    }

    public boolean onKeyUp(String action, long now) {
        return false;
    }

    public void pause(long now) {
        menuOpen = false;
        hintTimer = 0f;
    }

    public void resume(long now) {
        menuOpen = false;
        hintTimer = 0f;
        lastFrame = now;
        acc = 0f;
    }

    public void stop() {
        ctx.submitScore(currentScore());
    }

    public void draw(Canvas canvas, long now) {
        if (resetRequested) {
            reset(now);
        }

        float dt = Math.min(0.05f, Math.max(0f, (now - lastFrame) / 1000f));
        lastFrame = now;

        if (!gameOver) {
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
                    gold += 6;
                    hudDirty = true;
                }
            } else if (kind == MINE) {
                tileTimer[i] += dt;
                if (tileTimer[i] >= 2.0f) {
                    tileTimer[i] -= 2.0f;
                    gold += 15;
                    hudDirty = true;
                }
            }
        }

        // 塔攻击
        for (int i = 0; i < TILE_COUNT; i++) {
            int kind = tileKind[i];
            if (kind != ARCHER && kind != BLADE && kind != SHIELD) continue;
            if (tileCooldown[i] > 0f) {
                tileCooldown[i] -= dt;
                continue;
            }
            fireTower(i, kind);
        }

        // 怪物移动 / 到达基地
        for (int i = 0; i < MAX_MONSTERS; i++) {
            if (!mAlive[i]) continue;
            if (mSlow[i] > 0f) mSlow[i] -= dt;

            float dx = baseX - mx[i];
            float dy = baseY - my[i];
            float dist2 = dx * dx + dy * dy;

            if (dist2 < 26f * 26f) {
                mAlive[i] = false;
                baseHp -= 10;
                hudDirty = true;
                if (baseHp <= 0) {
                    baseHp = 0;
                    gameOver = true;
                }
            } else {
                float dist = (float) Math.sqrt(dist2);
                float sp = mSpeed[i];
                if (mSlow[i] > 0f) sp *= 0.55f;
                mx[i] += dx / dist * sp * dt;
                my[i] += dy / dist * sp * dt;
            }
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

        if (hudDirty) {
            refreshHud();
        }
    }

    private void fireTower(int idx, int kind) {
        float range;
        float damage;
        float cooldown;
        boolean slow = false;

        if (kind == ARCHER) {
            range = 170f;
            damage = 16f;
            cooldown = 0.75f;
        } else if (kind == BLADE) {
            range = 85f;
            damage = 34f;
            cooldown = 0.55f;
        } else {
            range = 105f;
            damage = 10f;
            cooldown = 0.90f;
            slow = true;
        }

        float range2 = range * range;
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
            tileCooldown[idx] = 0f;
            return;
        }

        tileCooldown[idx] = cooldown;
        damageMonster(target, damage);
        if (slow && mAlive[target]) {
            mSlow[target] = 1.4f;
        }
        addEffect(gridX[idx], gridY[idx], mx[target], my[target]);
    }

    private void damageMonster(int idx, float dmg) {
        mHp[idx] -= dmg;
        if (mHp[idx] <= 0f && mAlive[idx]) {
            mAlive[idx] = false;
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

    private void updateSpawns(float dt) {
        if (waveRemaining > 0) {
            spawnTimer -= dt;
            if (spawnTimer <= 0f) {
                if (spawnMonster()) {
                    waveRemaining--;
                    spawnTimer = Math.max(0.6f, 2.0f - wave * 0.12f);
                    if (waveRemaining == 0) {
                        waveBreak = 3.0f;
                    }
                } else {
                    spawnTimer = 0.3f;
                }
            }
        } else {
            waveBreak -= dt;
            if (waveBreak <= 0f) {
                wave++;
                waveRemaining = 4 + wave * 2;
                waveBreak = 3.0f;
                spawnTimer = 1.0f;
                hudDirty = true;
            }
        }
    }

    private boolean spawnMonster() {
        int slot = -1;
        for (int i = 0; i < MAX_MONSTERS; i++) {
            if (!mAlive[i]) {
                slot = i;
                break;
            }
        }
        if (slot < 0) return false;

        mx[slot] = spawnMinX + random.nextFloat() * (spawnMaxX - spawnMinX);
        my[slot] = originY - 70f;
        float hp = 30f + wave * 14f;
        mHp[slot] = hp;
        mMaxHp[slot] = hp;
        mSpeed[slot] = Math.min(70f, 26f + wave * 2.2f);
        mReward[slot] = 8 + wave * 2;
        mSlow[slot] = 0f;
        mAlive[slot] = true;
        return true;
    }

    private void render(Canvas c) {
        c.drawColor(AppPalette.BACKGROUND);

        // 顶部 HUD
        fillPaint.setColor(AppPalette.SURFACE_ELEVATED);
        c.drawRect(0f, 0f, 1280f, 86f, fillPaint);

        hudPaint.setTextSize(28f);
        hudPaint.setTextAlign(Paint.Align.LEFT);
        hudPaint.setColor(AppPalette.ACCENT);
        c.drawText(goldText, 24f, 54f, hudPaint);
        hudPaint.setColor(AppPalette.TEXT_PRIMARY);
        c.drawText(waveText, 250f, 54f, hudPaint);
        c.drawText(hpText, 470f, 54f, hudPaint);
        c.drawText(bestText, 690f, 54f, hudPaint);
        c.drawText(expandText, 930f, 54f, hudPaint);

        // 六边形填充：按类型分组，减少 setColor
        for (int k = 0; k <= BASE; k++) {
            fillPaint.setColor(kindColors[k]);
            for (int i = 0; i < TILE_COUNT; i++) {
                if (tileKind[i] == k) {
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

        // 格子文字
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(AppPalette.TEXT_PRIMARY);
        textPaint.setTextSize(30f);
        for (int i = 0; i < TILE_COUNT; i++) {
            int kind = tileKind[i];
            if (kind == NEUTRAL) continue;
            String s = labelForKind(kind);
            if (s != null) {
                c.drawText(s, gridX[i], gridY[i] + 10f, textPaint);
            }
        }

        if (tileKind[cidx] == NEUTRAL) {
            textPaint.setColor(AppPalette.ACCENT);
            textPaint.setTextSize(26f);
            c.drawText(L_EXPAND, gridX[cidx], gridY[cidx] + 9f, textPaint);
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
        fillPaint.setColor(AppPalette.ERROR);
        for (int i = 0; i < MAX_MONSTERS; i++) {
            if (mAlive[i]) c.drawCircle(mx[i], my[i], 10f, fillPaint);
        }

        // 血条背景
        fillPaint.setColor(HP_BACK_COLOR);
        for (int i = 0; i < MAX_MONSTERS; i++) {
            if (!mAlive[i]) continue;
            tmpRect.set(mx[i] - 12f, my[i] - 18f, mx[i] + 12f, my[i] - 14f);
            c.drawRect(tmpRect, fillPaint);
        }

        // 血条
        fillPaint.setColor(AppPalette.SUCCESS);
        for (int i = 0; i < MAX_MONSTERS; i++) {
            if (!mAlive[i]) continue;
            float ratio = mMaxHp[i] > 0f ? mHp[i] / mMaxHp[i] : 0f;
            if (ratio < 0f) ratio = 0f;
            float w = 24f * ratio;
            tmpRect.set(mx[i] - 12f, my[i] - 18f, mx[i] - 12f + w, my[i] - 14f);
            c.drawRect(tmpRect, fillPaint);
        }

        // 建造菜单
        if (menuOpen) drawMenu(c);

        // 底部操作提示
        hudPaint.setColor(AppPalette.TEXT_SECONDARY);
        hudPaint.setTextSize(22f);
        hudPaint.setTextAlign(Paint.Align.LEFT);
        c.drawText("方向键移动  OK 扩张/建造  返回暂停", 24f, 700f, hudPaint);

        if (hintTimer > 0f) {
            textPaint.setColor(AppPalette.ACCENT);
            textPaint.setTextSize(28f);
            textPaint.setTextAlign(Paint.Align.CENTER);
            c.drawText(hintText, 640f, 650f, textPaint);
        }

        // 游戏结束
        if (gameOver) {
            fillPaint.setColor(AppPalette.SCRIM);
            c.drawRect(0f, 0f, 1280f, 720f, fillPaint);
            textPaint.setColor(AppPalette.TEXT_PRIMARY);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(48f);
            c.drawText("城破", 640f, 330f, textPaint);
            textPaint.setTextSize(28f);
            c.drawText("按 OK 重开", 640f, 390f, textPaint);
        }
    }

    private void drawMenu(Canvas c) {
        fillPaint.setColor(AppPalette.SURFACE_ELEVATED);
        tmpRect.set(996f, 150f, 1244f, 150f + 50f + 6 * 48f);
        c.drawRoundRect(tmpRect, 12f, 12f, fillPaint);

        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(AppPalette.TEXT_SECONDARY);
        textPaint.setTextSize(24f);
        c.drawText("建造", 1016f, 182f, textPaint);

        for (int i = 0; i < 6; i++) {
            float y = 196f + i * 48f;
            if (i == menuIndex) {
                fillPaint.setColor(AppPalette.PRIMARY);
                tmpRect.set(1006f, y, 1234f, y + 40f);
                c.drawRoundRect(tmpRect, 8f, 8f, fillPaint);
            }
            textPaint.setColor(i == menuIndex ? AppPalette.BACKGROUND : AppPalette.TEXT_PRIMARY);
            textPaint.setTextSize(26f);
            c.drawText(MENU_LABELS[i], 1020f, y + 29f, textPaint);
        }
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

    private String labelForKind(int kind) {
        switch (kind) {
            case OWNED_EMPTY: return L_EMPTY;
            case FARM: return L_FARM;
            case MINE: return L_MINE;
            case ARCHER: return L_ARCHER;
            case BLADE: return L_BLADE;
            case SHIELD: return L_SHIELD;
            case BASE: return L_BASE;
            default: return null;
        }
    }
}