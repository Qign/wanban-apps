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
 * 字阵：墨战 v0.1.1
 * 玩伴 TV SDK v1 · 纯 Java · 固定 1280x720 设计坐标
 *
 * 操作：
 *   战斗中：← → 选兵字，OK 召唤，菜单键打开九宫格战术面板
 *   面板中：方向键切格，OK 执行，菜单键关闭
 *   返回键：未声明 cancel，由宿主弹出统一暂停面板
 *
 * 第一批内容：
 *   单战线三轨错开 + 同字聚合 ×N
 *   4 兵字：盾 / 弓 / 骑 / 医
 *   3 波，第三波敌将“蚀”
 *   技能冷却：火 / 守 / 急
 *   局外合字：强弓 / 坚盾 / 良医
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

    private static final int ALLY_BUCKETS = 120;   // 3 lane * 4 type * 10 cell
    private static final int ENEMY_BUCKETS = 90;   // 3 lane * 3 type * 10 cell

    private static final int[] COST = {30, 25, 40, 35};

    private static final float[] A_HP = {130f, 65f, 85f, 80f};
    private static final float[] A_ATK = {10f, 14f, 18f, 0f};
    private static final float[] A_SPEED = {35f, 28f, 78f, 0f};
    private static final float[] A_RANGE = {44f, 150f, 46f, 180f};
    private static final float[] A_CD = {0.8f, 1.0f, 0.75f, 1.2f};
    private static final float[] A_HEAL = {0f, 0f, 0f, 12f};

    private static final float[] LANE_Y = {250f, 350f, 450f};

    private static final String[] ALLY_LABEL = {"盾", "弓", "骑", "医"};
    private static final String[] ENEMY_LABEL = {"错", "乱", "篡"};

    // 九宫格战术面板：0 合弓 / 1 火 / 2 守 / 3 急 / 4 继续 / 5 合盾 / 6 墨速 / 7 墨限 / 8 合医
    private static final String[] PANEL_LABELS = {
            "合弓 30", "火 40", "守 30",
            "急 25", "继续", "合盾 30",
            "墨速 30", "墨限 25", "合医 30"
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

    private final int[] aCount = new int[ALLY_BUCKETS];
    private final int[] aType = new int[ALLY_BUCKETS];
    private final int[] aLane = new int[ALLY_BUCKETS];
    private final float[] aSumX = new float[ALLY_BUCKETS];
    private final float[] aSumHp = new float[ALLY_BUCKETS];
    private final float[] aSumMaxHp = new float[ALLY_BUCKETS];

    private final int[] eCount = new int[ENEMY_BUCKETS];
    private final int[] eType = new int[ENEMY_BUCKETS];
    private final int[] eLane = new int[ENEMY_BUCKETS];
    private final float[] eSumX = new float[ENEMY_BUCKETS];
    private final float[] eSumHp = new float[ENEMY_BUCKETS];
    private final float[] eSumMaxHp = new float[ENEMY_BUCKETS];

    private final String[] NUM = new String[100];
    private final String[] cardLabels = new String[4];

    private long lastFrame;
    private float acc;

    private int state = STATE_PLAYING;
    private int level = 1;
    private int kills;
    private int shards;
    private int score;
    private int best;

    private int rateLevel;
    private int maxLevel;

    private boolean shieldUnlocked;
    private boolean bowUnlocked;
    private boolean medicUnlocked;

    private final float[] skillCd = new float[3]; // 火 / 守 / 急

    private float baseHpMax = 1000f;
    private float baseHp = 1000f;
    private float inkMax = 100f;
    private float ink = 100f;
    private float inkRate = 4f;
    private float hasteTimer;

    private int wave;
    private int waveSpawned;
    private int waveTotal;
    private float wavePrepTimer;
    private float waveSpawnTimer;
    private float spawnInterval = 1.7f;
    private int spawnCount;
    private boolean bossSpawned;
    private boolean bossAlive;

    private int selectedCard = 0;
    private boolean panelOpen;
    private int panelFocus = 4;
    private boolean confirmPressed;

    private String inkText = "墨 100/100";
    private String baseText = "营 1000/1000";
    private String shardText = "字片 0";
    private String scoreText = "分 0";
    private String levelText = "第 1 关";
    private String bestText = "最高 0";
    private String waveText = "波 1/3  敌 0/6";

    private int lastInk = -1;
    private int lastInkMax = -1;
    private int lastBase = -1;
    private int lastShards = -1;
    private int lastScore = -1;
    private int lastLevel = -1;
    private int lastBest = -1;
    private int lastWave = -1;
    private int lastWaveSpawned = -1;
    private int lastWaveTotal = -1;

    private static final class Unit {
        boolean alive;
        boolean isBoss;
        int type;
        int lane;
        float x, y;
        float hp, maxHp;
        float atk, speed, range;
        float cooldown, attackTimer;
        float heal, healTimer;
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

        for (int i = 0; i < NUM.length; i++) NUM[i] = Integer.toString(i);

        refreshCardLabels();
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

        shieldUnlocked = loadInt("shieldUnlocked", 0) == 1;
        bowUnlocked = loadInt("bowUnlocked", 0) == 1;
        medicUnlocked = loadInt("medicUnlocked", 0) == 1;

        best = ctx.bestScore();

        inkRate = 4f + rateLevel * 0.6f;
        inkMax = 100f + maxLevel * 10f;

        score = 0;
        selectedCard = 0;
        panelOpen = false;
        panelFocus = 4;
        confirmPressed = false;

        resetBattleForLevel();
        refreshCardLabels();
        refreshTexts();

        lastFrame = now;
        acc = 0f;
    }

    @Override
    public void draw(Canvas c, long now) {
        float dt = Math.min(0.05f, Math.max(0f, (now - lastFrame) / 1000f));
        lastFrame = now;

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
            return true;
        }

        if (InputActions.MOVE_LEFT.equals(action)) {
            selectedCard = (selectedCard + 3) % 4;
            return true;
        }
        if (InputActions.MOVE_RIGHT.equals(action)) {
            selectedCard = (selectedCard + 1) % 4;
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

        for (int i = 0; i < 3; i++) {
            if (skillCd[i] > 0f) {
                skillCd[i] -= dt;
                if (skillCd[i] < 0f) skillCd[i] = 0f;
            }
        }

        updateWaves(dt);
        updateAllies(dt);
        if (state != STATE_PLAYING) {
            refreshTextsIfNeeded();
            return;
        }

        updateEnemies(dt);
        if (state != STATE_PLAYING) {
            refreshTextsIfNeeded();
            return;
        }

        updateFloats(dt);
        checkEnd();
        refreshTextsIfNeeded();
    }

    private void updateWaves(float dt) {
        if (wavePrepTimer > 0f) {
            wavePrepTimer -= dt;
            if (wavePrepTimer <= 0f) waveSpawnTimer = 0f;
            return;
        }

        if (waveSpawned < waveTotal) {
            waveSpawnTimer -= dt;
            if (waveSpawnTimer <= 0f) {
                int lane = spawnCount % 3;
                int type = (spawnCount / 3) % 3;
                spawnEnemy(lane, type, false);
                spawnCount++;
                waveSpawned++;
                waveSpawnTimer = spawnInterval;

                if (wave == 2 && !bossSpawned && waveSpawned >= waveTotal / 2) {
                    spawnBoss();
                    bossSpawned = true;
                    bossAlive = true;
                }
            }
            return;
        }

        if (wave == 2) {
            if (bossSpawned && !bossAlive && state == STATE_PLAYING) {
                state = STATE_VICTORY;
                best = Math.max(best, score);
                ctx.submitScore(score);
                ctx.toast("胜利");
            }
        } else {
            if (aliveEnemyCount() == 0) {
                wave++;
                wavePrepTimer = 2f;
                waveSpawned = 0;
                waveTotal = wave == 1 ? 8 : 6;
                waveSpawnTimer = 0f;
                bossSpawned = false;
                bossAlive = false;
            }
        }
    }

    private void updateAllies(float dt) {
        float hasteMul = hasteTimer > 0f ? 1.5f : 1f;
        float moveMul = hasteTimer > 0f ? 1.25f : 1f;

        for (int i = 0; i < MAX_UNITS; i++) {
            Unit u = allies[i];
            if (!u.alive) continue;

            if (u.type == 3) {
                u.healTimer -= dt;
                if (u.healTimer <= 0f) {
                    healTarget(u);
                    u.healTimer = u.cooldown;
                }
                continue;
            }

            u.attackTimer -= dt * hasteMul;
            if (u.attackTimer < 0f) u.attackTimer = 0f;

            Unit target = null;
            float bestDist = 99999f;
            for (int j = 0; j < MAX_ENEMIES; j++) {
                Unit e = enemies[j];
                if (!e.alive) continue;
                if (!canHit(u, e)) continue;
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
                if (!canEnemyHit(e, a)) continue;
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
            ctx.toast("资源不足或冷却中");
            return;
        }

        switch (cell) {
            case 0:
                shards -= 30;
                bowUnlocked = true;
                break;
            case 1:
                ink -= 40f;
                skillCd[0] = 8f;
                fireSkill();
                break;
            case 2:
                ink -= 30f;
                skillCd[1] = 10f;
                baseHp = Math.min(baseHpMax, baseHp + 200f);
                spawnFloat(90f, 300f, "守");
                break;
            case 3:
                ink -= 25f;
                skillCd[2] = 12f;
                hasteTimer = 8f;
                spawnFloat(640f, 300f, "急");
                break;
            case 5:
                shards -= 30;
                shieldUnlocked = true;
                break;
            case 6:
                shards -= 30;
                rateLevel++;
                inkRate = 4f + rateLevel * 0.6f;
                break;
            case 7:
                shards -= 25;
                maxLevel++;
                inkMax = 100f + maxLevel * 10f;
                if (ink > inkMax) ink = inkMax;
                break;
            case 8:
                shards -= 30;
                medicUnlocked = true;
                break;
            default:
                break;
        }

        panelOpen = false;
        confirmPressed = false;
        refreshCardLabels();
        checkEnd();
        refreshTexts();
    }

    private void fireSkill() {
        float dmg = 45f + level * 6f;
        for (int i = 0; i < MAX_ENEMIES; i++) {
            Unit e = enemies[i];
            if (e.alive && e.x > 200f) {
                damageEnemy(e, dmg);
                if (state != STATE_PLAYING) break;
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
            case 0: return shards >= 30 && !bowUnlocked;
            case 1: return ink >= 40f && skillCd[0] <= 0f;
            case 2: return ink >= 30f && skillCd[1] <= 0f;
            case 3: return ink >= 25f && skillCd[2] <= 0f;
            case 4: return true;
            case 5: return shards >= 30 && !shieldUnlocked;
            case 6: return shards >= 30 && rateLevel < 10;
            case 7: return shards >= 25 && maxLevel < 10;
            case 8: return shards >= 30 && !medicUnlocked;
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

        wave = 0;
        waveTotal = 6;
        waveSpawned = 0;
        wavePrepTimer = 1f;
        waveSpawnTimer = 0f;
        spawnCount = 0;
        bossSpawned = false;
        bossAlive = false;

        for (int i = 0; i < 3; i++) skillCd[i] = 0f;

        spawnInterval = Math.max(0.55f, 1.7f - level * 0.06f);

        state = STATE_PLAYING;
        panelOpen = false;
        confirmPressed = false;
        panelFocus = 4;
        acc = 0f;
    }

    // ------------------------------------------------------------
    // 生成 / 伤害 / 索敌
    // ------------------------------------------------------------

    private void spawnEnemy(int lane, int type, boolean boss) {
        Unit e = findDeadEnemy();
        if (e == null) return;

        e.alive = true;
        e.isBoss = boss;
        e.lane = lane;
        e.type = type;
        e.x = boss ? 1150f : 1180f - lane * 18f;
        e.y = LANE_Y[lane];
        e.attackTimer = 0f;
        e.heal = 0f;
        e.healTimer = 0f;

        if (boss) {
            e.maxHp = 300f + level * 40f;
            e.hp = e.maxHp;
            e.atk = 10f + level * 2f;
            e.speed = 18f;
            e.range = 90f;
            e.cooldown = 1.2f;
        } else {
            e.maxHp = 32f + level * 8f + wave * 6f;
            e.hp = e.maxHp;
            e.atk = 4f + level * 1.1f;
            e.speed = 24f + level * 1.2f;
            e.range = 40f;
            e.cooldown = 1f;
        }
    }

    private void spawnBoss() {
        spawnEnemy(1, 2, true);
    }

    private void setAlly(Unit u, int type) {
        u.alive = true;
        u.isBoss = false;
        u.type = type;
        u.lane = type == 0 ? 1 : (type == 1 ? 0 : (type == 2 ? 2 : 1));
        u.x = 140f + (spawnCount % 3) * 18f;
        u.y = LANE_Y[u.lane];

        u.maxHp = A_HP[type];
        u.atk = A_ATK[type];
        u.speed = A_SPEED[type];
        u.range = A_RANGE[type];
        u.cooldown = A_CD[type];
        u.heal = A_HEAL[type];

        if (type == 0 && shieldUnlocked) {
            u.maxHp *= 1.3f;
        }
        if (type == 1 && bowUnlocked) {
            u.atk *= 1.3f;
            u.range *= 1.2f;
        }
        if (type == 3 && medicUnlocked) {
            u.maxHp *= 1.2f;
            u.heal *= 1.3f;
        }

        u.hp = u.maxHp;
        u.attackTimer = 0f;
        u.healTimer = 0f;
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

    private int aliveEnemyCount() {
        int n = 0;
        for (int i = 0; i < MAX_ENEMIES; i++) {
            if (enemies[i].alive) n++;
        }
        return n;
    }

    private boolean canHit(Unit a, Unit e) {
        if (a.lane == e.lane) return true;
        return a.type == 1 && Math.abs(a.lane - e.lane) == 1 && a.range >= 120f;
    }

    private boolean canEnemyHit(Unit e, Unit a) {
        if (e.isBoss) return Math.abs(a.x - e.x) <= e.range;
        return e.lane == a.lane;
    }

    private void healTarget(Unit healer) {
        Unit best = null;
        float bestRatio = 1f;

        for (int i = 0; i < MAX_UNITS; i++) {
            Unit a = allies[i];
            if (!a.alive || a == healer) continue;
            if (a.hp >= a.maxHp) continue;
            if (Math.abs(a.lane - healer.lane) > 1) continue;
            if (Math.abs(a.x - healer.x) > healer.range) continue;

            float ratio = a.hp / a.maxHp;
            if (ratio < bestRatio) {
                bestRatio = ratio;
                best = a;
            }
        }

        if (best != null) {
            best.hp += healer.heal;
            if (best.hp > best.maxHp) best.hp = best.maxHp;
            spawnFloat(best.x, best.y - 46f, "医");
        }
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

        if (e.isBoss) {
            bossAlive = false;
            score += 100;
            state = STATE_VICTORY;
            best = Math.max(best, score);
            ctx.submitScore(score);
            ctx.toast("击败敌将");
        }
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

        p.setColor(AppPalette.SURFACE);
        c.drawRect(0f, 520f, W, 560f, p);
        p.setColor(AppPalette.OUTLINE);
        c.drawRect(0f, 520f, W, 522f, p);

        p.setColor(AppPalette.SURFACE_ELEVATED);
        r.set(50f, 300f, 130f, 420f);
        c.drawRoundRect(r, 12f, 12f, p);

        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(48f);
        tp.setColor(AppPalette.PRIMARY);
        c.drawText("营", 90f, 382f, tp);

        p.setColor(AppPalette.SURFACE);
        r.set(1150f, 300f, 1220f, 420f);
        c.drawRoundRect(r, 12f, 12f, p);

        tp.setTextSize(28f);
        tp.setColor(AppPalette.ERROR);
        c.drawText("敌", 1185f, 382f, tp);

        drawAggregatedEnemies(c);
        drawBoss(c);
        drawAggregatedAllies(c);
        drawFloats(c);
    }

    private void drawAggregatedAllies(Canvas c) {
        for (int i = 0; i < ALLY_BUCKETS; i++) {
            aCount[i] = 0;
            aSumX[i] = 0f;
            aSumHp[i] = 0f;
            aSumMaxHp[i] = 0f;
        }

        for (int i = 0; i < MAX_UNITS; i++) {
            Unit u = allies[i];
            if (!u.alive) continue;

            int cell = clamp((int) (u.x / 120f), 0, 9);
            int b = u.lane * 40 + u.type * 10 + cell;

            aCount[b]++;
            aSumX[b] += u.x;
            aSumHp[b] += u.hp;
            aSumMaxHp[b] += u.maxHp;
            aType[b] = u.type;
            aLane[b] = u.lane;
        }

        for (int b = 0; b < ALLY_BUCKETS; b++) {
            int n = aCount[b];
            if (n == 0) continue;

            float x = aSumX[b] / n;
            float y = LANE_Y[aLane[b]];
            drawBucket(c, ALLY_LABEL[aType[b]], n, x, y, aSumHp[b], aSumMaxHp[b], true);
        }
    }

    private void drawAggregatedEnemies(Canvas c) {
        for (int i = 0; i < ENEMY_BUCKETS; i++) {
            eCount[i] = 0;
            eSumX[i] = 0f;
            eSumHp[i] = 0f;
            eSumMaxHp[i] = 0f;
        }

        for (int i = 0; i < MAX_ENEMIES; i++) {
            Unit e = enemies[i];
            if (!e.alive || e.isBoss) continue;

            int cell = clamp((int) (e.x / 120f), 0, 9);
            int b = e.lane * 30 + e.type * 10 + cell;

            eCount[b]++;
            eSumX[b] += e.x;
            eSumHp[b] += e.hp;
            eSumMaxHp[b] += e.maxHp;
            eType[b] = e.type;
            eLane[b] = e.lane;
        }

        for (int b = 0; b < ENEMY_BUCKETS; b++) {
            int n = eCount[b];
            if (n == 0) continue;

            float x = eSumX[b] / n;
            float y = LANE_Y[eLane[b]];
            drawBucket(c, ENEMY_LABEL[eType[b]], n, x, y, eSumHp[b], eSumMaxHp[b], false);
        }
    }

    private void drawBucket(Canvas c, String label, int n, float x, float y,
                            float hp, float maxHp, boolean ally) {
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(28f);
        tp.setColor(ally ? AppPalette.PRIMARY : AppPalette.ERROR);
        c.drawText(label, x, y, tp);

        if (n > 1 && n < NUM.length) {
            tp.setTextSize(18f);
            c.drawText("×", x + 18f, y + 10f, tp);
            c.drawText(NUM[n], x + 32f, y + 10f, tp);
        }

        p.setStyle(Paint.Style.FILL);
        p.setColor(AppPalette.OUTLINE);
        c.drawRect(x - 18f, y - 40f, x + 18f, y - 35f, p);

        float ratio = maxHp > 0f ? hp / maxHp : 0f;
        if (ratio < 0f) ratio = 0f;
        if (ratio > 1f) ratio = 1f;

        p.setColor(ally ? AppPalette.SUCCESS : AppPalette.ACCENT);
        c.drawRect(x - 18f, y - 40f, x - 18f + 36f * ratio, y - 35f, p);
    }

    private void drawBoss(Canvas c) {
        for (int i = 0; i < MAX_ENEMIES; i++) {
            Unit e = enemies[i];
            if (!e.alive || !e.isBoss) continue;

            tp.setTextAlign(Paint.Align.CENTER);
            tp.setTextSize(64f);
            tp.setColor(AppPalette.ERROR);
            c.drawText("蚀", e.x, e.y, tp);

            p.setStyle(Paint.Style.FILL);
            p.setColor(AppPalette.OUTLINE);
            c.drawRect(e.x - 44f, e.y - 78f, e.x + 44f, e.y - 70f, p);

            float ratio = e.maxHp > 0f ? e.hp / e.maxHp : 0f;
            if (ratio < 0f) ratio = 0f;
            if (ratio > 1f) ratio = 1f;

            p.setColor(AppPalette.ACCENT);
            c.drawRect(e.x - 44f, e.y - 78f, e.x - 44f + 88f * ratio, e.y - 70f, p);
        }
    }

    private void drawFloats(Canvas c) {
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
        c.drawText(waveText, 760f, 78f, tp);

        for (int i = 0; i < 4; i++) {
            float x = 40f + i * 170f;
            float y = 600f;
            float w = 150f;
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
            tp.setTextSize(22f);
            tp.setColor(i == selectedCard ? AppPalette.TEXT_PRIMARY : AppPalette.TEXT_SECONDARY);
            c.drawText(cardLabels[i], x + w / 2f, y + 42f, tp);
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

            if (i >= 1 && i <= 3) {
                int cd = (int) Math.ceil(skillCd[i - 1]);
                if (cd > 0) {
                    tp.setTextSize(16f);
                    tp.setColor(AppPalette.ACCENT);
                    c.drawText(NUM[Math.min(cd, NUM.length - 1)], x + 108f, y + 94f, tp);
                }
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

    private void refreshCardLabels() {
        cardLabels[0] = shieldUnlocked ? "坚盾 30" : "盾 30";
        cardLabels[1] = bowUnlocked ? "强弓 25" : "弓 25";
        cardLabels[2] = "骑 40";
        cardLabels[3] = medicUnlocked ? "良医 35" : "医 35";
    }

    private void refreshTexts() {
        inkText = "墨 " + (int) ink + "/" + (int) inkMax;
        baseText = "营 " + (int) Math.max(0f, baseHp) + "/" + (int) baseHpMax;
        shardText = "字片 " + shards;
        scoreText = "分 " + score;
        levelText = "第 " + level + " 关";
        bestText = "最高 " + best;
        waveText = "波 " + (wave + 1) + "/3  敌 " + waveSpawned + "/" + waveTotal;

        lastInk = (int) ink;
        lastInkMax = (int) inkMax;
        lastBase = (int) Math.max(0f, baseHp);
        lastShards = shards;
        lastScore = score;
        lastLevel = level;
        lastBest = best;
        lastWave = wave;
        lastWaveSpawned = waveSpawned;
        lastWaveTotal = waveTotal;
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
        if (level != lastLevel) {
            levelText = "第 " + level + " 关";
            lastLevel = level;
        }
        if (best != lastBest) {
            bestText = "最高 " + best;
            lastBest = best;
        }
        if (wave != lastWave || waveSpawned != lastWaveSpawned || waveTotal != lastWaveTotal) {
            waveText = "波 " + (wave + 1) + "/3  敌 " + waveSpawned + "/" + waveTotal;
            lastWave = wave;
            lastWaveSpawned = waveSpawned;
            lastWaveTotal = waveTotal;
        }
    }

    private void saveProgress() {
        ctx.savePut("level", Integer.toString(level));
        ctx.savePut("shards", Integer.toString(shards));
        ctx.savePut("inkRateLevel", Integer.toString(rateLevel));
        ctx.savePut("inkMaxLevel", Integer.toString(maxLevel));
        ctx.savePut("shieldUnlocked", shieldUnlocked ? "1" : "0");
        ctx.savePut("bowUnlocked", bowUnlocked ? "1" : "0");
        ctx.savePut("medicUnlocked", medicUnlocked ? "1" : "0");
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