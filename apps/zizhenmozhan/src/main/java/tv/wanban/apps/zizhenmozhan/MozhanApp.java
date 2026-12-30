package tv.wanban.apps.zizhenmozhan;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.AppPalette;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;

/**
 * 字阵：墨战 v0.1.3
 * 玩伴 TV SDK v1 · 纯 Java · 固定 1280x720 设计坐标
 *
 * 操作：
 *   战斗中：← → 选兵字，OK 召唤，开局准备期 ↑ ↓ 切难度，菜单键打开九宫格战术面板
 *   面板中：方向键切格，OK 执行，菜单键关闭（字库页返回主面板）
 *   返回键：未声明 cancel，由宿主弹出统一暂停面板
 *
 * 玩法：
 *   单战线三轨错开 + 同字聚合 ×N（队首单血条，空了数量 -1）
 *   4 兵字：盾 / 弓 / 骑 / 医，敌字：盾 / 弓 / 骑 + 第三波敌将「蚀」
 *   兵种克制：盾克骑、骑克弓、弓克盾（±20%），医中性
 *   三难度：普通 / 困难 / 噩梦，仅改数值
 *   波次预告 + 敌将预警、技能冷却置灰、资源不足闪烁反馈
 *   局外字库：盾+盾=坚盾、弓+弓=强弓、医+医=良医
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
    private static final float CELL_W = 120f;

    private static final int[] COST = {30, 25, 40, 35};

    private static final float[] A_HP = {130f, 65f, 85f, 80f};
    private static final float[] A_ATK = {10f, 14f, 18f, 0f};
    private static final float[] A_SPEED = {35f, 28f, 78f, 0f};
    private static final float[] A_RANGE = {44f, 150f, 46f, 180f};
    private static final float[] A_CD = {0.8f, 1.0f, 0.75f, 1.2f};
    private static final float[] A_HEAL = {0f, 0f, 0f, 12f};

    private static final float[] LANE_Y = {250f, 350f, 450f};

    private static final String[] ALLY_LABEL = {"盾", "弓", "骑", "医"};
    private static final String[] ENEMY_LABEL = {"盾", "弓", "骑"};

    // 克制倍率矩阵：行 = 攻击方 0盾/1弓/2骑/3医，列 = 受击方 0盾/1弓/2骑/3医
    private static final float[] COUNTER_MUL = {
            1f,   0.8f, 1.2f, 1f,   // 盾 -> 弓 0.8，盾 -> 骑 1.2
            1.2f, 1f,   0.8f, 1f,   // 弓 -> 盾 1.2，弓 -> 骑 0.8
            0.8f, 1.2f, 1f,   1f,   // 骑 -> 盾 0.8，骑 -> 弓 1.2
            1f,   1f,   1f,   1f    // 医不参与克制
    };

    private static final int DIFF_NORMAL = 0;
    private static final int DIFF_HARD = 1;
    private static final int DIFF_NIGHTMARE = 2;
    private static final String[] DIFF_LABEL = {"普通", "困难", "噩梦"};
    private static final String[] DIFF_BANNER = {"↑↓ 难度：普通", "↑↓ 难度：困难", "↑↓ 难度：噩梦"};
    private static final String[] DIFF_CELL = {"难度 普通", "难度 困难", "难度 噩梦"};
    private static final String[] BEST_KEYS = {"best_0", "best_1", "best_2"};
    private static final float[] D_HP = {1f, 1.35f, 1.8f};
    private static final float[] D_ATK = {1f, 1.25f, 1.55f};
    private static final float[] D_SPEED = {1f, 1.08f, 1.16f};
    private static final float[] D_WAVE = {1f, 1.25f, 1.5f};
    private static final float[] D_SHARD = {1f, 1.3f, 1.6f};

    private static final String BANNER_NEXT_1 = "下一波 1";
    private static final String BANNER_NEXT_2 = "下一波 2";
    private static final String BANNER_BOSS = "敌将将至";
    private static final String BANNER_BOSS_NAME = "敌将：蚀";
    private static final String HINT_COUNTER = "克";
    private static final String HINT_KILL = "斩";
    private static final String HINT_BASE = "击";
    private static final String HINT_SKILL_FIRE = "火";
    private static final String HINT_SKILL_GUARD = "守";
    private static final String HINT_SKILL_HASTE = "急";
    private static final String HINT_HEAL = "医";
    private static final String HINT_INK = "墨汁不足";
    private static final String HINT_FULL = "字兵已满";
    private static final String HINT_DISABLED = "资源不足或冷却中";
    private static final String HINT_VICTORY = "胜利";
    private static final String HINT_DEFEAT = "主营被攻破";
    private static final String HINT_BOSS_DOWN = "击败敌将";
    private static final String FOOTER_BATTLE = "←→ 选兵  OK 召唤  菜单 战术";
    private static final String FOOTER_PANEL = "方向键 选择 · OK 确认 · 菜单键 关闭";
    private static final String FOOTER_LIB = "↑↓ 选择 · OK 解锁 · 菜单键 返回";
    private static final String LIB_TITLE = "字库 / 墨阵";
    private static final String LIB_DONE = "已解锁";
    private static final String[] LIB_ROW = {
            "盾 + 盾 = 坚盾", "弓 + 弓 = 强弓", "医 + 医 = 良医", "返回"
    };
    private static final String[] LIB_INFO = {
            "30 字片  生命 +30%", "30 字片  攻击 +30% 射程 +20%",
            "30 字片  生命 +20% 治疗 +30%", ""
    };
    private static final String[] PANEL_BASE_LABELS = {
            "火 40", "守 30", "急 25",
            "字库", "继续", "墨速 30",
            "墨限 25", DIFF_CELL[0], ""
    };

    // 九宫格战术面板：0 火 / 1 守 / 2 急 / 3 字库 / 4 继续 / 5 墨速 / 6 墨限 / 7 难度 / 8 空
    private static final int CELL_FIRE = 0;
    private static final int CELL_GUARD = 1;
    private static final int CELL_HASTE = 2;
    private static final int CELL_LIB = 3;
    private static final int CELL_CONTINUE = 4;
    private static final int CELL_RATE = 5;
    private static final int CELL_MAX = 6;
    private static final int CELL_DIFF = 7;

    private final AppContext ctx;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final RectF cellRect = new RectF();

    private final Unit[] allies = new Unit[MAX_UNITS];
    private final Unit[] enemies = new Unit[MAX_ENEMIES];
    private final FloatText[] floats = new FloatText[MAX_FLOATS];

    // 聚合桶：每帧清零复用，队首单位单独记血条（己方取 x 最大，敌方取 x 最小）
    private final int[] aCount = new int[ALLY_BUCKETS];
    private final int[] aType = new int[ALLY_BUCKETS];
    private final int[] aLane = new int[ALLY_BUCKETS];
    private final int[] aRep = new int[ALLY_BUCKETS];
    private final float[] aSumX = new float[ALLY_BUCKETS];

    private final int[] eCount = new int[ENEMY_BUCKETS];
    private final int[] eType = new int[ENEMY_BUCKETS];
    private final int[] eLane = new int[ENEMY_BUCKETS];
    private final int[] eRep = new int[ENEMY_BUCKETS];
    private final float[] eSumX = new float[ENEMY_BUCKETS];

    private final String[] NUM = new String[100];
    private final String[] cardLabels = new String[4];
    private final String[] panelLabels = new String[9];
    private final int[] bestByDiff = new int[3];

    private long lastFrame;
    private float acc;

    private int state = STATE_PLAYING;
    private int level = 1;
    private int kills;
    private int shards;
    private float shardAcc;
    private int score;
    private int best;
    private int difficulty = DIFF_NORMAL;
    private int unlockMask;
    private int rateLevel;
    private int maxLevel;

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
    private float counterFloatCd;
    private float cardFlash;
    private int flashCard = -1;

    private int selectedCard;
    private boolean panelOpen;
    private int panelPage; // 0 主面板 / 1 字库页
    private int panelFocus = 4;
    private int libFocus = 3;
    private boolean confirmPressed;

    private String inkText = "墨 100/100";
    private String baseText = "营 1000/1000";
    private String shardText = "字片 0";
    private String scoreText = "分 0";
    private String levelText = "第 1 关";
    private String bestText = "最高 0";
    private String waveText = "波 1/3  敌 0/6";
    private String diffText = "难度 普通";
    private String bannerText = "";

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
    private int lastDifficulty = -1;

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
        for (int i = 0; i < PANEL_BASE_LABELS.length; i++) panelLabels[i] = PANEL_BASE_LABELS[i];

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
        difficulty = clamp(loadInt("difficulty", DIFF_NORMAL), DIFF_NORMAL, DIFF_NIGHTMARE);
        unlockMask = loadInt("unlockMask", 0) & 0x7;

        for (int i = 0; i < 3; i++) bestByDiff[i] = Math.max(0, loadInt(BEST_KEYS[i], 0));
        best = bestByDiff[difficulty];

        inkRate = 4f + rateLevel * 0.6f;
        inkMax = 100f + maxLevel * 10f;

        score = 0;
        selectedCard = 0;
        panelOpen = false;
        panelPage = 0;
        panelFocus = 4;
        libFocus = 3;
        confirmPressed = false;

        resetBattleForLevel();
        refreshCardLabels();
        refreshPanelLabels();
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
                if (panelPage == 1) {
                    activateLib(libFocus);
                } else {
                    activateCell(panelFocus);
                }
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
        drawHud(c, now);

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
                if (panelOpen && panelPage == 1) {
                    panelPage = 0;
                    panelFocus = CELL_LIB;
                } else {
                    panelOpen = !panelOpen;
                    if (panelOpen) {
                        panelPage = 0;
                        panelFocus = CELL_CONTINUE;
                    }
                }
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
            if (panelPage == 1) {
                if (InputActions.MOVE_UP.equals(action)) {
                    moveLibFocus(-1);
                    return true;
                }
                if (InputActions.MOVE_DOWN.equals(action)) {
                    moveLibFocus(1);
                    return true;
                }
                return true;
            }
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

        if ((InputActions.MOVE_UP.equals(action) || InputActions.MOVE_DOWN.equals(action))
                && canSwitchDifficulty()) {
            cycleDifficulty(InputActions.MOVE_UP.equals(action) ? 2 : 1);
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
        return true;
    }

    @Override
    public boolean onKeyUp(String action, long now) {
        return false;
    }

    @Override
    public void pause(long now) {
        confirmPressed = false;
        panelOpen = false;
        panelPage = 0;
        acc = 0f;
    }

    @Override
    public void resume(long now) {
        panelOpen = false;
        panelPage = 0;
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
        if (counterFloatCd > 0f) {
            counterFloatCd -= dt;
            if (counterFloatCd < 0f) counterFloatCd = 0f;
        }
        if (cardFlash > 0f) {
            cardFlash -= dt;
            if (cardFlash < 0f) cardFlash = 0f;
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
            if (wavePrepTimer <= 0f) {
                wavePrepTimer = 0f;
                waveSpawnTimer = 0f;
                // 第三波开场刷敌将，与「敌将将至 / 敌将：蚀」预告对齐
                if (wave == 2 && !bossSpawned) {
                    spawnBoss();
                    bossSpawned = true;
                    bossAlive = true;
                }
            }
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
            }
            return;
        }

        if (wave == 2) {
            if (bossSpawned && !bossAlive && state == STATE_PLAYING) {
                state = STATE_VICTORY;
                commitScore();
                ctx.toast(HINT_VICTORY);
            }
        } else if (aliveEnemyCount() == 0) {
            wave++;
            wavePrepTimer = 2f;
            waveSpawned = 0;
            waveTotal = waveTotalFor(wave);
            waveSpawnTimer = 0f;
            bossSpawned = false;
            bossAlive = false;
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
                    damageEnemy(target, u.atk, u.type, true);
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
                    float mul = counterMul(e.type, target.type);
                    target.hp -= e.atk * mul;
                    if (mul > 1.02f) counterHint(target.x, target.y - 56f);
                    if (target.hp <= 0f) target.alive = false;
                    e.attackTimer = e.cooldown;
                }
            } else if (e.x <= 160f) {
                if (e.attackTimer <= 0f) {
                    baseHp -= e.atk;
                    e.attackTimer = e.cooldown;
                    spawnFloat(90f, 300f, HINT_BASE);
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
            commitScore();
            ctx.toast(HINT_DEFEAT);
        }
        refreshTextsIfNeeded();
    }

    // ------------------------------------------------------------
    // 操作
    // ------------------------------------------------------------

    private void summonSelected() {
        int cost = COST[selectedCard];
        if (ink < cost) {
            flashCard = selectedCard;
            cardFlash = 0.4f;
            ctx.toast(HINT_INK);
            return;
        }

        Unit u = findDeadAlly();
        if (u == null) {
            flashCard = selectedCard;
            cardFlash = 0.4f;
            ctx.toast(HINT_FULL);
            return;
        }

        ink -= cost;
        setAlly(u, selectedCard);
        spawnFloat(u.x, u.y - 46f, ALLY_LABEL[selectedCard]);
        refreshTextsIfNeeded();
    }

    private void activateCell(int cell) {
        if (cell == CELL_CONTINUE) {
            panelOpen = false;
            return;
        }
        if (cell == CELL_LIB) {
            panelPage = 1;
            libFocus = !unlocked(0) ? 0 : (!unlocked(1) ? 1 : (!unlocked(2) ? 2 : 3));
            return;
        }
        if (cell == CELL_DIFF) {
            if (canSwitchDifficulty()) cycleDifficulty(1);
            return;
        }
        if (!isCellEnabled(cell)) {
            ctx.toast(HINT_DISABLED);
            return;
        }

        switch (cell) {
            case CELL_FIRE:
                ink -= 40f;
                skillCd[0] = 8f;
                fireSkill();
                break;
            case CELL_GUARD:
                ink -= 30f;
                skillCd[1] = 10f;
                baseHp = Math.min(baseHpMax, baseHp + 200f);
                spawnFloat(90f, 300f, HINT_SKILL_GUARD);
                break;
            case CELL_HASTE:
                ink -= 25f;
                skillCd[2] = 12f;
                hasteTimer = 8f;
                spawnFloat(640f, 300f, HINT_SKILL_HASTE);
                break;
            case CELL_RATE:
                shards -= 30;
                rateLevel++;
                inkRate = 4f + rateLevel * 0.6f;
                break;
            case CELL_MAX:
                shards -= 25;
                maxLevel++;
                inkMax = 100f + maxLevel * 10f;
                if (ink > inkMax) ink = inkMax;
                break;
            default:
                break;
        }

        panelOpen = false;
        confirmPressed = false;
        refreshTexts();
    }

    private void activateLib(int row) {
        if (row == 3) {
            panelPage = 0;
            panelFocus = CELL_LIB;
            return;
        }
        if (!isLibEnabled(row)) {
            ctx.toast(HINT_DISABLED);
            return;
        }
        shards -= 30;
        unlockMask |= (1 << row);
        refreshCardLabels();
        panelPage = 0;
        panelFocus = CELL_LIB;
        confirmPressed = false;
        refreshTexts();
        saveProgress();
    }

    private void fireSkill() {
        float dmg = 45f + level * 6f;
        for (int i = 0; i < MAX_ENEMIES; i++) {
            Unit e = enemies[i];
            // 技能伤害中性，不吃兵种克制
            if (e.alive && e.x > 200f) {
                damageEnemy(e, dmg, 0, false);
                if (state != STATE_PLAYING) break;
            }
        }
        spawnFloat(640f, 260f, HINT_SKILL_FIRE);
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

    private void moveLibFocus(int dy) {
        int row = libFocus;
        while (true) {
            row += dy;
            if (row < 0 || row > 3) return;
            if (isLibEnabled(row)) {
                libFocus = row;
                return;
            }
        }
    }

    private boolean isCellEnabled(int cell) {
        switch (cell) {
            case CELL_FIRE: return ink >= 40f && skillCd[0] <= 0f;
            case CELL_GUARD: return ink >= 30f && skillCd[1] <= 0f;
            case CELL_HASTE: return ink >= 25f && skillCd[2] <= 0f;
            case CELL_LIB: return true;
            case CELL_CONTINUE: return true;
            case CELL_RATE: return shards >= 30 && rateLevel < 10;
            case CELL_MAX: return shards >= 25 && maxLevel < 10;
            case CELL_DIFF: return canSwitchDifficulty();
            default: return false;
        }
    }

    private boolean isLibEnabled(int row) {
        if (row == 3) return true;
        return row >= 0 && row <= 2 && !unlocked(row) && shards >= 30;
    }

    private boolean canSwitchDifficulty() {
        return state == STATE_PLAYING && wave == 0 && waveSpawned == 0 && wavePrepTimer > 0f;
    }

    private void cycleDifficulty(int delta) {
        difficulty = (difficulty + delta) % 3;
        waveTotal = waveTotalFor(0);
        best = bestByDiff[difficulty];
        refreshPanelLabels();
        refreshTexts();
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
        shardAcc = 0f;
        baseHp = baseHpMax;
        ink = inkMax;
        hasteTimer = 0f;
        counterFloatCd = 0f;
        cardFlash = 0f;
        flashCard = -1;

        wave = 0;
        waveTotal = waveTotalFor(0);
        waveSpawned = 0;
        wavePrepTimer = 5f; // 开局准备期：↑↓ 选难度
        waveSpawnTimer = 0f;
        spawnCount = 0;
        bossSpawned = false;
        bossAlive = false;

        for (int i = 0; i < 3; i++) skillCd[i] = 0f;

        spawnInterval = Math.max(0.55f, 1.7f - level * 0.06f);

        state = STATE_PLAYING;
        panelOpen = false;
        panelPage = 0;
        confirmPressed = false;
        panelFocus = CELL_CONTINUE;
        acc = 0f;
    }

    // ------------------------------------------------------------
    // 生成 / 伤害 / 索敌
    // ------------------------------------------------------------

    private int waveTotalFor(int w) {
        float base = w == 1 ? 8f : 6f;
        return clamp((int) (base * D_WAVE[difficulty]), 4, 18);
    }

    private float counterMul(int attacker, int defender) {
        return COUNTER_MUL[attacker * 4 + defender];
    }

    private boolean unlocked(int bit) {
        return (unlockMask & (1 << bit)) != 0;
    }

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

        int d = difficulty;
        if (boss) {
            e.maxHp = (300f + level * 40f) * D_HP[d];
            e.hp = e.maxHp;
            e.atk = (10f + level * 2f) * D_ATK[d];
            e.speed = 18f * D_SPEED[d];
            e.range = 90f;
            e.cooldown = 1.2f;
        } else {
            float eHp = 32f + level * 8f + wave * 6f;
            float eAtk = 4f + level * 1.1f;
            float eSpd = 24f + level * 1.2f;
            float eRange = 40f;
            if (type == 0) {
                eHp *= 1.25f;
                eSpd *= 0.85f;
            } else if (type == 1) {
                eHp *= 0.85f;
                eRange = 120f;
            } else {
                eHp *= 0.9f;
                eSpd *= 1.3f;
            }
            e.maxHp = eHp * D_HP[d];
            e.hp = e.maxHp;
            e.atk = eAtk * D_ATK[d];
            e.speed = eSpd * D_SPEED[d];
            e.range = eRange;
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

        if (type == 0 && unlocked(0)) {
            u.maxHp *= 1.3f;
        }
        if (type == 1 && unlocked(1)) {
            u.atk *= 1.3f;
            u.range *= 1.2f;
        }
        if (type == 3 && unlocked(2)) {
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
        // 单战线：不按 lane 隔离，只看推进方向和射程
        return e.x >= a.x - 20f;
    }

    private boolean canEnemyHit(Unit e, Unit a) {
        // 单战线：不按 lane 隔离（敌将同理）
        return a.x <= e.x + 20f;
    }

    private void healTarget(Unit healer) {
        Unit best = null;
        float bestRatio = 1f;

        for (int i = 0; i < MAX_UNITS; i++) {
            Unit a = allies[i];
            if (!a.alive || a == healer) continue;
            if (a.hp >= a.maxHp) continue;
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
            spawnFloat(best.x, best.y - 46f, HINT_HEAL);
        }
    }

    private void damageEnemy(Unit e, float dmg, int attackerType, boolean useCounter) {
        if (!e.alive) return;
        float mul = useCounter ? counterMul(attackerType, e.type) : 1f;
        e.hp -= dmg * mul;
        if (mul > 1.02f) counterHint(e.x, e.y - 56f);
        if (e.hp <= 0f) {
            e.alive = false;
            onEnemyKilled(e);
        }
    }

    private void counterHint(float x, float y) {
        if (counterFloatCd <= 0f) {
            spawnFloat(x, y, HINT_COUNTER);
            counterFloatCd = 0.5f;
        }
    }

    private void onEnemyKilled(Unit e) {
        kills++;
        shardAcc += D_SHARD[difficulty];
        while (shardAcc >= 1f) {
            shards++;
            shardAcc -= 1f;
        }
        score += 10 + level * 2;
        ink += 8f;
        if (ink > inkMax) ink = inkMax;
        spawnFloat(e.x, e.y - 36f, HINT_KILL);

        if (e.isBoss) {
            bossAlive = false;
            score += 100;
            state = STATE_VICTORY;
            commitScore();
            ctx.toast(HINT_BOSS_DOWN);
        }
    }

    private void commitScore() {
        if (score > bestByDiff[difficulty]) {
            bestByDiff[difficulty] = score;
            best = score;
            ctx.savePut(BEST_KEYS[difficulty], Integer.toString(score));
        }
        ctx.submitScore(score);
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
        }

        for (int i = 0; i < MAX_UNITS; i++) {
            Unit u = allies[i];
            if (!u.alive) continue;

            int cell = clamp((int) (u.x / CELL_W), 0, 9);
            int b = u.lane * 40 + u.type * 10 + cell;

            if (aCount[b] == 0 || u.x > allies[aRep[b]].x) aRep[b] = i;
            aCount[b]++;
            aSumX[b] += u.x;
            aType[b] = u.type;
            aLane[b] = u.lane;
        }

        for (int b = 0; b < ALLY_BUCKETS; b++) {
            int n = aCount[b];
            if (n == 0) continue;

            Unit rep = allies[aRep[b]];
            drawBucket(c, ALLY_LABEL[aType[b]], n, aSumX[b] / n,
                    LANE_Y[aLane[b]], rep.hp, rep.maxHp, true);
        }
    }

    private void drawAggregatedEnemies(Canvas c) {
        for (int i = 0; i < ENEMY_BUCKETS; i++) {
            eCount[i] = 0;
            eSumX[i] = 0f;
        }

        for (int i = 0; i < MAX_ENEMIES; i++) {
            Unit e = enemies[i];
            if (!e.alive || e.isBoss) continue;

            int cell = clamp((int) (e.x / CELL_W), 0, 9);
            int b = e.lane * 30 + e.type * 10 + cell;

            if (eCount[b] == 0 || e.x < enemies[eRep[b]].x) eRep[b] = i;
            eCount[b]++;
            eSumX[b] += e.x;
            eType[b] = e.type;
            eLane[b] = e.lane;
        }

        for (int b = 0; b < ENEMY_BUCKETS; b++) {
            int n = eCount[b];
            if (n == 0) continue;

            Unit rep = enemies[eRep[b]];
            drawBucket(c, ENEMY_LABEL[eType[b]], n, eSumX[b] / n,
                    LANE_Y[eLane[b]], rep.hp, rep.maxHp, false);
        }
    }

    private void drawBucket(Canvas c, String label, int n, float x, float y,
                            float hp, float maxHp, boolean ally) {
        float ty = ally ? y - 6f : y + 14f;
        float by = ally ? y - 46f : y - 26f;

        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(28f);
        tp.setColor(ally ? AppPalette.PRIMARY : AppPalette.ERROR);
        c.drawText(label, x, ty, tp);

        if (n > 1 && n < NUM.length) {
            tp.setTextSize(18f);
            c.drawText("×", x + 18f, ty + 10f, tp);
            c.drawText(NUM[n], x + 32f, ty + 10f, tp);
        }

        p.setStyle(Paint.Style.FILL);
        p.setColor(AppPalette.OUTLINE);
        c.drawRect(x - 18f, by, x + 18f, by + 5f, p);

        float ratio = maxHp > 0f ? hp / maxHp : 0f;
        if (ratio < 0f) ratio = 0f;
        if (ratio > 1f) ratio = 1f;

        p.setColor(ally ? AppPalette.SUCCESS : AppPalette.ACCENT);
        c.drawRect(x - 18f, by, x - 18f + 36f * ratio, by + 5f, p);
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

    private void drawHud(Canvas c, long now) {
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
        c.drawText(diffText, 300f, 78f, tp);
        c.drawText(bestText, 560f, 78f, tp);
        c.drawText(waveText, 760f, 78f, tp);

        if (bannerText.length() > 0) {
            boolean on = ((int) (now / 350L) & 1) == 0;
            boolean bossWarn = wave == 2 && wavePrepTimer > 0f && wavePrepTimer <= 1.5f;
            tp.setTextAlign(Paint.Align.CENTER);
            tp.setTextSize(34f);
            tp.setColor(bossWarn ? (on ? AppPalette.ERROR : AppPalette.ACCENT)
                    : (on ? AppPalette.ACCENT : AppPalette.PRIMARY));
            c.drawText(bannerText, 640f, 175f, tp);
        }

        for (int i = 0; i < 4; i++) {
            float x = 40f + i * 170f;
            float y = 600f;
            float w = 150f;
            float h = 66f;
            boolean flashing = cardFlash > 0f && i == flashCard;

            r.set(x, y, x + w, y + h);
            p.setColor(flashing && ((int) (now / 100L) & 1) == 0
                    ? AppPalette.ERROR_SOFT : AppPalette.SURFACE);
            c.drawRoundRect(r, 10f, 10f, p);

            if (i == selectedCard || flashing) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(4f);
                p.setColor(flashing ? AppPalette.ERROR : AppPalette.PRIMARY);
                c.drawRoundRect(r, 10f, 10f, p);
                p.setStyle(Paint.Style.FILL);
            }

            tp.setTextAlign(Paint.Align.CENTER);
            tp.setTextSize(22f);
            tp.setColor(flashing ? AppPalette.ERROR
                    : (i == selectedCard ? AppPalette.TEXT_PRIMARY : AppPalette.TEXT_SECONDARY));
            c.drawText(cardLabels[i], x + w / 2f, y + 42f, tp);
        }

        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(18f);
        tp.setColor(AppPalette.TEXT_MUTED);
        c.drawText(FOOTER_BATTLE, 640f, 696f, tp);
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

        if (panelPage == 1) {
            drawLibPanel(c, px, py, panelW, panelH);
            return;
        }

        for (int i = 0; i < 9; i++) {
            int col = i % 3;
            int row = i / 3;
            float x = px + 20f + col * 142f;
            float y = py + 40f + row * 118f;
            cellRect.set(x, y, x + 131f, y + 107f);

            boolean enabled = isCellEnabled(i);
            p.setStyle(Paint.Style.FILL);
            if (i == CELL_CONTINUE) {
                p.setColor(AppPalette.PRIMARY);
            } else {
                p.setColor(enabled ? AppPalette.SURFACE : AppPalette.BACKGROUND);
            }
            c.drawRoundRect(cellRect, 10f, 10f, p);

            if (!enabled && i != CELL_CONTINUE) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2f);
                p.setColor(AppPalette.OUTLINE);
                c.drawRoundRect(cellRect, 10f, 10f, p);
                p.setStyle(Paint.Style.FILL);
            }

            if (i == panelFocus) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(4f);
                p.setColor(AppPalette.PRIMARY);
                c.drawRoundRect(cellRect, 10f, 10f, p);
                p.setStyle(Paint.Style.FILL);
            }

            String label = panelLabels[i];
            if (label.length() > 0) {
                tp.setTextAlign(Paint.Align.CENTER);
                tp.setTextSize(20f);
                tp.setColor(i == CELL_CONTINUE ? AppPalette.BACKGROUND
                        : (enabled ? AppPalette.TEXT_PRIMARY : AppPalette.TEXT_MUTED));
                c.drawText(label, x + 65.5f, y + 62f, tp);
            }

            if (i >= CELL_FIRE && i <= CELL_HASTE) {
                int cd = (int) Math.ceil(skillCd[i - CELL_FIRE]);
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
        c.drawText(FOOTER_PANEL, 640f, py + panelH - 18f, tp);
    }

    private void drawLibPanel(Canvas c, float px, float py, float panelW, float panelH) {
        tp.setTextAlign(Paint.Align.LEFT);
        tp.setTextSize(24f);
        tp.setColor(AppPalette.TEXT_PRIMARY);
        c.drawText(LIB_TITLE, px + 20f, py + 42f, tp);

        tp.setTextAlign(Paint.Align.RIGHT);
        tp.setTextSize(18f);
        tp.setColor(AppPalette.TEXT_SECONDARY);
        c.drawText(shardText, px + panelW - 20f, py + 42f, tp);

        for (int i = 0; i < 4; i++) {
            float x = px + 20f;
            float y = py + 66f + i * 78f;
            cellRect.set(x, y, x + panelW - 40f, y + 68f);

            boolean enabled = isLibEnabled(i);
            boolean done = i < 3 && unlocked(i);
            p.setStyle(Paint.Style.FILL);
            p.setColor(done ? AppPalette.BACKGROUND
                    : (enabled ? AppPalette.SURFACE : AppPalette.BACKGROUND));
            c.drawRoundRect(cellRect, 8f, 8f, p);

            if (!enabled || done) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2f);
                p.setColor(AppPalette.OUTLINE);
                c.drawRoundRect(cellRect, 8f, 8f, p);
                p.setStyle(Paint.Style.FILL);
            }

            if (i == libFocus) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(4f);
                p.setColor(AppPalette.PRIMARY);
                c.drawRoundRect(cellRect, 8f, 8f, p);
                p.setStyle(Paint.Style.FILL);
            }

            tp.setTextAlign(Paint.Align.LEFT);
            tp.setTextSize(22f);
            tp.setColor(done || !enabled ? AppPalette.TEXT_MUTED : AppPalette.TEXT_PRIMARY);
            c.drawText(LIB_ROW[i], x + 14f, y + 30f, tp);

            tp.setTextSize(17f);
            tp.setColor(done ? AppPalette.SUCCESS
                    : (enabled ? AppPalette.ACCENT : AppPalette.TEXT_MUTED));
            if (done) {
                c.drawText(LIB_DONE, x + 14f, y + 56f, tp);
            } else if (i < 3) {
                c.drawText(LIB_INFO[i], x + 14f, y + 56f, tp);
            }
        }

        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(18f);
        tp.setColor(AppPalette.TEXT_SECONDARY);
        c.drawText(FOOTER_LIB, 640f, py + panelH - 18f, tp);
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
        c.drawText(state == STATE_VICTORY ? HINT_VICTORY : "失败", 640f, 340f, tp);

        tp.setTextSize(24f);
        tp.setColor(AppPalette.TEXT_PRIMARY);
        c.drawText(state == STATE_VICTORY ? "OK 进入下一关" : "OK 重开本关", 640f, 410f, tp);
    }

    // ------------------------------------------------------------
    // 文本缓存 / 存档
    // ------------------------------------------------------------

    private void refreshCardLabels() {
        cardLabels[0] = unlocked(0) ? "坚盾 30" : "盾 30";
        cardLabels[1] = unlocked(1) ? "强弓 25" : "弓 25";
        cardLabels[2] = "骑 40";
        cardLabels[3] = unlocked(2) ? "良医 35" : "医 35";
    }

    private void refreshPanelLabels() {
        panelLabels[CELL_DIFF] = DIFF_CELL[difficulty];
    }

    private void refreshTexts() {
        inkText = "墨 " + (int) ink + "/" + (int) inkMax;
        baseText = "营 " + (int) Math.max(0f, baseHp) + "/" + (int) baseHpMax;
        shardText = "字片 " + shards;
        scoreText = "分 " + score;
        levelText = "第 " + level + " 关";
        bestText = "最高 " + best;
        waveText = "波 " + (wave + 1) + "/3  敌 " + waveSpawned + "/" + waveTotal;
        diffText = "难度 " + DIFF_LABEL[difficulty];
        updateBanner();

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
        lastDifficulty = difficulty;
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
        if (difficulty != lastDifficulty) {
            diffText = "难度 " + DIFF_LABEL[difficulty];
            lastDifficulty = difficulty;
        }
        updateBanner();
    }

    private void updateBanner() {
        if (wavePrepTimer <= 0f || state != STATE_PLAYING) {
            bannerText = "";
            return;
        }
        if (wave == 0) {
            bannerText = DIFF_BANNER[difficulty];
        } else if (wave == 2) {
            bannerText = wavePrepTimer <= 1.5f ? BANNER_BOSS_NAME : BANNER_BOSS;
        } else {
            bannerText = wavePrepTimer > 1f ? BANNER_NEXT_2 : BANNER_NEXT_1;
        }
    }

    private void saveProgress() {
        ctx.savePut("level", Integer.toString(level));
        ctx.savePut("shards", Integer.toString(shards));
        ctx.savePut("inkRateLevel", Integer.toString(rateLevel));
        ctx.savePut("inkMaxLevel", Integer.toString(maxLevel));
        ctx.savePut("difficulty", Integer.toString(difficulty));
        ctx.savePut("unlockMask", Integer.toString(unlockMask));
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
