package tv.wanban.apps.zizhenmozhan;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.util.Random;

import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.AppPalette;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;

/**
 * 字阵：墨战
 * 玩伴 TV SDK v1 · 纯 Java · 固定 1280x720 设计坐标
 *
 * 操作：
 *   战斗中：← → 选兵字，OK 召唤，菜单键打开九宫格战术面板
 *   面板中：方向键切格，OK 执行，菜单键关闭
 *   返回键：未声明 cancel，由宿主弹出统一暂停面板
 */
public final class MozhanApp implements GameApp {

    private static final int W = 1280;
    private static final int H = 720;

    private static final int MAX_UNITS = 64;
    private static final int MAX_ENEMIES = 64;
    private static final int MAX_FLOATS = 16;

    private static final int STATE_PLAYING = 0;
    private static final int STATE_VICTORY = 1;
    private static final int STATE_DEFEAT = 2;

    private static final float STEP = 1f / 60f;

    private static final int[] COST = {30, 25, 40};
    private static final float[] A_HP = {120f, 65f, 85f};
    private static final float[] A_ATK = {10f, 14f, 18f};
    private static final float[] A_SPEED = {38f, 28f, 78f};
    private static final float[] A_RANGE = {44f, 150f, 46f};
    private static final float[] A_CD = {0.8f, 1.0f, 0.75f};

    private static final String[] ALLY_LABEL = {"盾", "弓", "骑"};
    private static final String[] ENEMY_LABEL = {"错", "乱", "蚀"};
    private static final String[] CARD_LABELS = {"盾 30", "弓 25", "骑 40"};

    // 3x3 九宫格：中心 4 固定“继续”
    private static final String[] PANEL_LABELS = {
            "", "火 40", "守 30",
            "急 25", "继续", "",
            "墨速 30", "墨限 25", "修营 20"
    };

    private final AppContext ctx;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final RectF cellRect = new RectF();
    private final Random rnd = new Random(20261230L);

    private final Unit[] allies = new Unit[MAX_UNITS];
    private final Unit[] enemies = new Unit[MAX_ENEMIES];
    private final FloatText[] floats = new FloatText[MAX_FLOATS];

    private long lastFrame;
    private float acc;

    private int state = STATE_PLAYING;
    private int level = 1;
    private int kills;
    private int targetKills;
    private int shards;
    private int score;
    private int best;

    private int rateLevel;
    private int maxLevel;

    private float baseHpMax = 1000f;
    private float baseHp = 1000f;
    private float inkMax = 100f;
    private float ink = 100f;
    private float inkRate = 4f;
    private float hasteTimer;

    private float spawnTimer;
    private float spawnInterval = 1.7f;
    private int spawnCount;

    private int selectedCard = 0;
    private boolean panelOpen;
    private int panelFocus = 4;
    private boolean confirmPressed;

    private String inkText = "墨 100/100";
    private String baseText = "营 1000/1000";
    private String shardText = "字片 0";
    private String scoreText = "分 0";
    private String levelText = "第 1 关  斩 0/10";
    private String bestText = "最高 0";

    private int lastInk = -1;
    private int lastInkMax = -1;
    private int lastBase = -1;
    private int lastShards = -1;
    private int lastScore = -1;
    private int lastKills = -1;
    private int lastLevel = -1;
    private int lastTarget = -1;
    private int lastBest = -1;

    private static final class Unit {
        boolean alive;
        int type;
        float x, y;
        float hp, maxHp;
        float atk, speed, range;
        float cooldown, attackTimer;
    }

    private static final class FloatText {
        float x, y, life;
        String text;
    }

    public MozhanApp(AppContext ctx) {
        this.ctx = ctx;

        p.setStyle(Paint.Style.FILL);
        tp.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        tp.setTextAlign(Paint.Align.LEFT);

        for (int i = 0; i < MAX_UNITS; i++) allies[i] = new Unit();
        for (int i = 0; i < MAX_ENEMIES; i++) enemies[i] = new Unit();
        for (int i = 0; i < MAX_FLOATS; i++) floats[i] = new FloatText();
    }

    // ------------------------------------------------------------
    // GameApp 生命周期
    // ------------------------------------------------------------

    @Override
    public void start(long now) {
        level = clamp(loadInt("level", 1), 1, 99);
        shards = Math.max(0, loadInt("shards", 0));
        rateLevel = clamp(loadInt("inkRateLevel", 0), 0, 10);
        maxLevel = clamp(loadInt("inkMaxLevel", 0), 0, 10);
        best = ctx.bestScore();

        inkRate = 4f + rateLevel * 0.6f;
        inkMax = 100f + maxLevel * 10f;

        score = 0;
        selectedCard = 0;
        panelOpen = false;
        panelFocus = 4;
        confirmPressed = false;

        resetBattleForLevel();
        refreshTexts();

        lastFrame = now;
        acc = 0f;
    }

    @Override
    public void draw(Canvas c, long now) {
        float dt = Math.min(0.05f, Math.max(0f, (now - lastFrame) / 1000f));
        lastFrame = now;

        // 输入标志在逻辑帧里消费，避免在 onKeyDown 里做重活
        if (confirmPressed) {
            confirmPressed = false;
            if (state == STATE_VICTORY) {
                nextLevel();
            } else if (state == STATE_DEFEAT) {
                restartLevel();
            } else if (panelOpen) {
                activateCell(panelFocus);
            } else {
                summonSelected();
            }
        }

        if (!panelOpen && state == STATE_PLAYING) {
            acc += dt;
            int steps = 0;
            while (acc >= STEP && steps < 3) {
                updateGame(STEP);
                acc -= STEP;
                steps++;
            }
            if (steps == 3) acc = 0f;
        } else {
            acc = 0f;
        }

        // 每帧完整重画
        c.drawColor(AppPalette.BACKGROUND);
        drawBattle(c);
        drawHud(c);

        if (state != STATE_PLAYING) {
            drawResult(c);
        }
        if (panelOpen) {
            drawPanel(c);
        }
    }

    @Override
    public boolean onKeyDown(String action, long now) {
        if (InputActions.MENU.equals(action)) {
            if (state == STATE_PLAYING) {
                panelOpen = !panelOpen;
                if (panelOpen) panelFocus = 4;
                confirmPressed = false;
                acc = 0f;
            }
            return true;
        }

        if (InputActions.CONFIRM.equals(action)) {
            confirmPressed = true;
            return true;
        }

        if (panelOpen) {
            if (InputActions.MOVE_UP.equals(action)) {
                movePanelFocus(0, -1);
                return true;
            }
            if (InputActions.MOVE_DOWN.equals(action)) {
                movePanelFocus(0, 1);
                return true;
            }
            if (InputActions.MOVE_LEFT.equals(action)) {
                movePanelFocus(-1, 0);
                return true;
            }
            if (InputActions.MOVE_RIGHT.equals(action)) {
                movePanelFocus(1, 0);
                return true;
            }
            return true; // 面板打开时吞掉其余玩法键
        }

        if (InputActions.MOVE_LEFT.equals(action)) {
            selectedCard = (selectedCard + 2) % 3;
            return true;
        }
        if (InputActions.MOVE_RIGHT.equals(action)) {
            selectedCard = (selectedCard + 1) % 3;
            return true;
        }
        if (InputActions.MOVE_UP.equals(action) || InputActions.MOVE_DOWN.equals(action)) {
            return true;
        }
        return false;
    }

    @Override
    public boolean onKeyUp(String action, long now) {
        return false;
    }

    @Override
    public void pause(long now) {
        confirmPressed = false;
        panelOpen = false;
        acc = 0f;
    }

    @Override
    public void resume(long now) {
        panelOpen = false;
        confirmPressed = false;
        lastFrame = now;
        acc = 0f;
    }

    @Override
    public void stop() {
        saveProgress();
    }

    // ------------------------------------------------------------
    // 逻辑更新
    // ------------------------------------------------------------

    private void updateGame(float dt) {
        if (state != STATE_PLAYING) return;

        ink += inkRate * dt;
        if (ink > inkMax) ink = inkMax;

        if (hasteTimer > 0f) {
            hasteTimer -= dt;
            if (hasteTimer < 0f) hasteTimer = 0f;
        }

        spawnTimer -= dt;
        if (spawnTimer <= 0f) {
            if (kills < targetKills) spawnEnemy();
            spawnTimer = spawnInterval;
        }

        updateAllies(dt);
        updateEnemies(dt);
        updateFloats(dt);
        checkEnd();
        refreshTextsIfNeeded();
    }

    private void updateAllies(float dt) {
        float hasteMul = hasteTimer > 0f ? 1.5f : 1f;
        float moveMul = hasteTimer > 0f ? 1.25f : 1f;

        for (int i = 0; i < MAX_UNITS; i++) {
            Unit u = allies[i];
            if (!u.alive) continue;

            u.attackTimer -= dt * hasteMul;
            if (u.attackTimer < 0f) u.attackTimer = 0f;

            Unit target = null;
            float bestDist = 99999f;
            for (int j = 0; j < MAX_ENEMIES; j++) {
                Unit e = enemies[j];
                if (!e.alive) continue;
                if (e.x < u.x - 20f) continue;
                float d = Math.abs(e.x - u.x);
                if (d < bestDist) {
                    bestDist = d;
                    target = e;
                }
            }

            if (target != null && bestDist <= u.range) {
                if (u.attackTimer <= 0f) {
                    damageEnemy(target, u.atk);
                    u.attackTimer = u.cooldown;
                }
            } else {
                u.x += u.speed * dt * moveMul;
                if (u.x > 1160f) u.x = 1160f;
            }
        }
    }

    private void updateEnemies(float dt) {
        for (int i = 0; i < MAX_ENEMIES; i++) {
            Unit e = enemies[i];
            if (!e.alive) continue;

            e.attackTimer -= dt;
            if (e.attackTimer < 0f) e.attackTimer = 0f;

            Unit target = null;
            float bestDist = 99999f;
            for (int j = 0; j < MAX_UNITS; j++) {
                Unit a = allies[j];
                if (!a.alive) continue;
                if (a.x > e.x + 20f) continue;
                float d = Math.abs(e.x - a.x);
                if (d < bestDist) {
                    bestDist = d;
                    target = a;
                }
            }

            if (target != null && bestDist <= e.range) {
                if (e.attackTimer <= 0f) {
                    target.hp -= e.atk;
                    if (target.hp <= 0f) target.alive = false;
                    e.attackTimer = e.cooldown;
                }
            } else if (e.x <= 160f) {
                if (e.attackTimer <= 0f) {
                    baseHp -= e.atk;
                    e.attackTimer = e.cooldown;
                    spawnFloat(90f, 300f, "击");
                }
            } else {
                e.x -= e.speed * dt;
                if (e.x < 140f) e.x = 140f;
            }
        }
    }

    private void updateFloats(float dt) {
        for (int i = 0; i < MAX_FLOATS; i++) {
            FloatText f = floats[i];
            if (f.life > 0f) {
                f.life -= dt;
                f.y -= 30f * dt;
            }
        }
    }

    private void checkEnd() {
        if (state != STATE_PLAYING) return;

        if (baseHp <= 0f) {
            baseHp = 0f;
            state = STATE_DEFEAT;
            best = Math.max(best, score);
            ctx.submitScore(score);
            ctx.toast("主营被攻破");
        } else if (kills >= targetKills) {
            state = STATE_VICTORY;
            best = Math.max(best, score);
            ctx.submitScore(score);
            ctx.toast("胜利");
        }
        refreshTextsIfNeeded();
    }

    // ------------------------------------------------------------
    // 操作
    // ------------------------------------------------------------

    private void summonSelected() {
        int cost = COST[selectedCard];
        if (ink < cost) {
            ctx.toast("墨汁不足");
            return;
        }

        Unit u = findDeadAlly();
        if (u == null) {
            ctx.toast("字兵已满");
            return;
        }

        ink -= cost;
        setAlly(u, selectedCard);
        spawnFloat(u.x, u.y - 46f, ALLY_LABEL[selectedCard]);
        refreshTextsIfNeeded();
    }

    private void activateCell(int cell) {
        if (cell == 4) {
            panelOpen = false;
            return;
        }
        if (!isCellEnabled(cell)) {
            ctx.toast("资源不足");
            return;
        }

        if (cell == 1) {
            ink -= 40f;
            fireSkill();
        } else if (cell == 2) {
            ink -= 30f;
            baseHp = Math.min(baseHpMax, baseHp + 200f);
            spawnFloat(90f, 300f, "守");
        } else if (cell == 3) {
            ink -= 25f;
            hasteTimer = 8f;
            spawnFloat(640f, 300f, "急");
        } else if (cell == 6) {
            shards -= 30;
            rateLevel++;
            inkRate = 4f + rateLevel * 0.6f;
        } else if (cell == 7) {
            shards -= 25;
            maxLevel++;
            inkMax = 100f + maxLevel * 10f;
            if (ink > inkMax) ink = inkMax;
        } else if (cell == 8) {
            shards -= 20;
            baseHp = Math.min(baseHpMax, baseHp + 200f);
        }

        panelOpen = false;
        confirmPressed = false;
        checkEnd();
        refreshTexts();
    }

    private void fireSkill() {
        float dmg = 45f + level * 6f;
        for (int i = 0; i < MAX_ENEMIES; i++) {
            Unit e = enemies[i];
            if (e.alive && e.x > 200f) {
                damageEnemy(e, dmg);
            }
        }
        spawnFloat(640f, 260f, "火");
    }

    private void movePanelFocus(int dx, int dy) {
        int col = panelFocus % 3;
        int row = panelFocus / 3;
        while (true) {
            col += dx;
            row += dy;
            if (col < 0 || col > 2 || row < 0 || row > 2) return;
            int cell = row * 3 + col;
            if (isCellEnabled(cell)) {
                panelFocus = cell;
                return;
            }
        }
    }

    private boolean isCellEnabled(int cell) {
        switch (cell) {
            case 1: return ink >= 40f;
            case 2: return ink >= 30f;
            case 3: return ink >= 25f;
            case 4: return true;
            case 6: return shards >= 30 && rateLevel < 10;
            case 7: return shards >= 25 && maxLevel < 10;
            case 8: return shards >= 20 && baseHp < baseHpMax - 1f;
            default: return false;
        }
    }

    private void nextLevel() {
        level = Math.min(99, level + 1);
        resetBattleForLevel();
        saveProgress();
        refreshTexts();
    }

    private void restartLevel() {
        resetBattleForLevel();
        refreshTexts();
    }

    private void resetBattleForLevel() {
        for (int i = 0; i < MAX_UNITS; i++) allies[i].alive = false;
        for (int i = 0; i < MAX_ENEMIES; i++) enemies[i].alive = false;
        for (int i = 0; i < MAX_FLOATS; i++) floats[i].life = 0f;

        kills = 0;
        baseHp = baseHpMax;
        ink = inkMax;
        hasteTimer = 0f;
        spawnTimer = 0.4f;
        spawnCount = 0;

        targetKills = 8 + level * 2;
        spawnInterval = Math.max(0.55f, 1.7f - level * 0.06f);

        state = STATE_PLAYING;
        panelOpen = false;
        confirmPressed = false;
        panelFocus = 4;
        acc = 0f;
    }

    // ------------------------------------------------------------
    // 生成 / 伤害
    // ------------------------------------------------------------

    private void spawnEnemy() {
        Unit e = findDeadEnemy();
        if (e == null) return;

        e.alive = true;
        e.type = spawnCount % 3;
        e.x = 1180f - (spawnCount % 3) * 18f;
        e.y = 420f;
        e.maxHp = 32f + level * 8f;
        e.hp = e.maxHp;
        e.atk = 4f + level * 1.1f;
        e.speed = 24f + level * 1.2f;
        e.range = 40f;
        e.cooldown = 1f;
        e.attackTimer = 0f;
        spawnCount++;
    }

    private void setAlly(Unit u, int type) {
        u.alive = true;
        u.type = type;
        u.x = 140f + (spawnCount % 3) * 18f;
        u.y = 330f;
        u.maxHp = A_HP[type];
        u.hp = u.maxHp;
        u.atk = A_ATK[type];
        u.speed = A_SPEED[type];
        u.range = A_RANGE[type];
        u.cooldown = A_CD[type];
        u.attackTimer = 0f;
        spawnCount++;
    }

    private Unit findDeadAlly() {
        for (int i = 0; i < MAX_UNITS; i++) {
            if (!allies[i].alive) return allies[i];
        }
        return null;
    }

    private Unit findDeadEnemy() {
        for (int i = 0; i < MAX_ENEMIES; i++) {
            if (!enemies[i].alive) return enemies[i];
        }
        return null;
    }

    private void damageEnemy(Unit e, float dmg) {
        if (!e.alive) return;
        e.hp -= dmg;
        if (e.hp <= 0f) {
            e.alive = false;
            onEnemyKilled(e);
        }
    }

    private void onEnemyKilled(Unit e) {
        kills++;
        shards++;
        score += 10 + level * 2;
        ink += 8f;
        if (ink > inkMax) ink = inkMax;
        spawnFloat(e.x, e.y - 36f, "斩");
    }

    private void spawnFloat(float x, float y, String text) {
        for (int i = 0; i < MAX_FLOATS; i++) {
            FloatText f = floats[i];
            if (f.life <= 0f) {
                f.x = x;
                f.y = y;
                f.text = text;
                f.life = 0.8f;
                return;
            }
        }
    }

    // ------------------------------------------------------------
    // 绘制
    // ------------------------------------------------------------

    private void drawBattle(Canvas c) {
        p.setStyle(Paint.Style.FILL);

        // 场地
        p.setColor(AppPalette.SURFACE);
        c.drawRect(0f, 520f, W, 560f, p);
        p.setColor(AppPalette.OUTLINE);
        c.drawRect(0f, 520f, W, 522f, p);

        // 主营
        p.setColor(AppPalette.SURFACE_ELEVATED);
        r.set(50f, 300f, 130f, 420f);
        c.drawRoundRect(r, 12f, 12f, p);

        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(48f);
        tp.setColor(AppPalette.PRIMARY);
        c.drawText("营", 90f, 382f, tp);

        // 敌营标识
        p.setColor(AppPalette.SURFACE);
        r.set(1150f, 300f, 1220f, 420f);
        c.drawRoundRect(r, 12f, 12f, p);

        tp.setTextSize(28f);
        tp.setColor(AppPalette.ERROR);
        c.drawText("敌", 1185f, 382f, tp);

        // 单位
        for (int i = 0; i < MAX_UNITS; i++) {
            drawUnit(c, allies[i], true);
        }
        for (int i = 0; i < MAX_ENEMIES; i++) {
            drawUnit(c, enemies[i], false);
        }

        // 飘字
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(20f);
        tp.setColor(AppPalette.ACCENT);
        for (int i = 0; i < MAX_FLOATS; i++) {
            FloatText f = floats[i];
            if (f.life > 0f) {
                c.drawText(f.text, f.x, f.y, tp);
            }
        }
    }

    private void drawUnit(Canvas c, Unit u, boolean ally) {
        if (!u.alive) return;

        String label = ally ? ALLY_LABEL[u.type] : ENEMY_LABEL[u.type];

        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(28f);
        tp.setColor(ally ? AppPalette.PRIMARY : AppPalette.ERROR);
        c.drawText(label, u.x, u.y, tp);

        p.setStyle(Paint.Style.FILL);
        p.setColor(AppPalette.OUTLINE);
        c.drawRect(u.x - 18f, u.y - 40f, u.x + 18f, u.y - 35f, p);

        float ratio = u.maxHp > 0f ? u.hp / u.maxHp : 0f;
        if (ratio < 0f) ratio = 0f;
        if (ratio > 1f) ratio = 1f;

        p.setColor(ally ? AppPalette.SUCCESS : AppPalette.ACCENT);
        c.drawRect(u.x - 18f, u.y - 40f, u.x - 18f + 36f * ratio, u.y - 35f, p);
    }

    private void drawHud(Canvas c) {
        p.setStyle(Paint.Style.FILL);

        tp.setTextAlign(Paint.Align.LEFT);
        tp.setTextSize(24f);
        tp.setColor(AppPalette.TEXT_PRIMARY);
        c.drawText(inkText, 30f, 40f, tp);
        c.drawText(baseText, 300f, 40f, tp);
        c.drawText(shardText, 560f, 40f, tp);
        c.drawText(scoreText, 760f, 40f, tp);

        tp.setTextSize(22f);
        tp.setColor(AppPalette.TEXT_SECONDARY);
        c.drawText(levelText, 30f, 78f, tp);
        c.drawText(bestText, 560f, 78f, tp);

        // 底部兵字卡
        for (int i = 0; i < 3; i++) {
            float x = 40f + i * 180f;
            float y = 600f;
            float w = 160f;
            float h = 66f;

            r.set(x, y, x + w, y + h);
            p.setColor(AppPalette.SURFACE);
            c.drawRoundRect(r, 10f, 10f, p);

            if (i == selectedCard) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(4f);
                p.setColor(AppPalette.PRIMARY);
                c.drawRoundRect(r, 10f, 10f, p);
                p.setStyle(Paint.Style.FILL);
            }

            tp.setTextAlign(Paint.Align.CENTER);
            tp.setTextSize(24f);
            tp.setColor(i == selectedCard ? AppPalette.TEXT_PRIMARY : AppPalette.TEXT_SECONDARY);
            c.drawText(CARD_LABELS[i], x + w / 2f, y + 42f, tp);
        }

        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(18f);
        tp.setColor(AppPalette.TEXT_MUTED);
        c.drawText("←→ 选兵  OK 召唤  菜单 战术", 640f, 696f, tp);
    }

    private void drawPanel(Canvas c) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(AppPalette.SCRIM);
        c.drawRect(0f, 0f, W, H, p);

        float panelW = 454f;
        float panelH = 422f;
        float px = (W - panelW) / 2f;
        float py = (H - panelH) / 2f;

        p.setColor(AppPalette.SURFACE_ELEVATED);
        r.set(px, py, px + panelW, py + panelH);
        c.drawRoundRect(r, 14f, 14f, p);

        for (int i = 0; i < 9; i++) {
            int col = i % 3;
            int row = i / 3;
            float x = px + 20f + col * 142f;
            float y = py + 40f + row * 118f;
            cellRect.set(x, y, x + 131f, y + 107f);

            boolean enabled = isCellEnabled(i);
            p.setStyle(Paint.Style.FILL);
            if (i == 4) {
                p.setColor(AppPalette.PRIMARY);
            } else {
                p.setColor(enabled ? AppPalette.SURFACE : AppPalette.BACKGROUND);
            }
            c.drawRoundRect(cellRect, 10f, 10f, p);

            if (i == panelFocus) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(4f);
                p.setColor(AppPalette.PRIMARY);
                c.drawRoundRect(cellRect, 10f, 10f, p);
                p.setStyle(Paint.Style.FILL);
            }

            String label = PANEL_LABELS[i];
            if (label.length() > 0) {
                tp.setTextAlign(Paint.Align.CENTER);
                tp.setTextSize(20f);
                tp.setColor(i == 4 ? AppPalette.BACKGROUND : (enabled ? AppPalette.TEXT_PRIMARY : AppPalette.TEXT_MUTED));
                c.drawText(label, x + 65.5f, y + 62f, tp);
            }
        }

        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(18f);
        tp.setColor(AppPalette.TEXT_SECONDARY);
        c.drawText("方向键 选择 · OK 确认 · 菜单键 关闭", 640f, py + panelH - 18f, tp);
    }

    private void drawResult(Canvas c) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(AppPalette.SCRIM);
        c.drawRect(0f, 0f, W, H, p);

        p.setColor(AppPalette.SURFACE_ELEVATED);
        r.set(440f, 260f, 840f, 460f);
        c.drawRoundRect(r, 16f, 16f, p);

        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(44f);
        tp.setColor(state == STATE_VICTORY ? AppPalette.SUCCESS : AppPalette.ERROR);
        c.drawText(state == STATE_VICTORY ? "胜利" : "失败", 640f, 340f, tp);

        tp.setTextSize(24f);
        tp.setColor(AppPalette.TEXT_PRIMARY);
        c.drawText(state == STATE_VICTORY ? "OK 进入下一关" : "OK 重开本关", 640f, 410f, tp);
    }

    // ------------------------------------------------------------
    // 文本缓存 / 存档
    // ------------------------------------------------------------

    private void refreshTexts() {
        inkText = "墨 " + (int) ink + "/" + (int) inkMax;
        baseText = "营 " + (int) Math.max(0f, baseHp) + "/" + (int) baseHpMax;
        shardText = "字片 " + shards;
        scoreText = "分 " + score;
        levelText = "第 " + level + " 关  斩 " + kills + "/" + targetKills;
        bestText = "最高 " + best;

        lastInk = (int) ink;
        lastInkMax = (int) inkMax;
        lastBase = (int) Math.max(0f, baseHp);
        lastShards = shards;
        lastScore = score;
        lastKills = kills;
        lastLevel = level;
        lastTarget = targetKills;
        lastBest = best;
    }

    private void refreshTextsIfNeeded() {
        int ii = (int) ink;
        int im = (int) inkMax;
        int ib = (int) Math.max(0f, baseHp);

        if (ii != lastInk || im != lastInkMax) {
            inkText = "墨 " + ii + "/" + im;
            lastInk = ii;
            lastInkMax = im;
        }
        if (ib != lastBase) {
            baseText = "营 " + ib + "/" + (int) baseHpMax;
            lastBase = ib;
        }
        if (shards != lastShards) {
            shardText = "字片 " + shards;
            lastShards = shards;
        }
        if (score != lastScore) {
            scoreText = "分 " + score;
            lastScore = score;
        }
        if (level != lastLevel || kills != lastKills || targetKills != lastTarget) {
            levelText = "第 " + level + " 关  斩 " + kills + "/" + targetKills;
            lastLevel = level;
            lastKills = kills;
            lastTarget = targetKills;
        }
        if (best != lastBest) {
            bestText = "最高 " + best;
            lastBest = best;
        }
    }

    private void saveProgress() {
        ctx.savePut("level", Integer.toString(level));
        ctx.savePut("shards", Integer.toString(shards));
        ctx.savePut("inkRateLevel", Integer.toString(rateLevel));
        ctx.savePut("inkMaxLevel", Integer.toString(maxLevel));
        ctx.submitScore(score);
    }

    private int loadInt(String key, int def) {
        String s = ctx.saveGet(key);
        if (s == null) return def;
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static int clamp(int v, int min, int max) {
        return v < min ? min : (v > max ? max : v);
    }
}