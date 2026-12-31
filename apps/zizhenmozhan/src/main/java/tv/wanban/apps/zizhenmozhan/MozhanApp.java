package tv.wanban.apps.zizhenmozhan;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import java.io.IOException;
import java.io.InputStream;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.AppPalette;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;

/**
 * 字阵：墨战 v0.2.0
 * 玩伴 TV SDK v1 · 纯 Java · 固定 1280x720 设计坐标
 *
 * 操作：
 *   开局界面：←→ 切换难度卡片，↑↓ 选择进度（继续游戏 / 新游戏 / 最高记录），OK 开始
 *   战斗中：← → 选兵字，OK 召唤，↑ 泼墨破阵，菜单键打开网格战术面板
 *   面板中：方向键切格，OK 执行，菜单键关闭（子页返回主面板）
 *   结算界面：OK 下一关 / 重开本关，菜单键返回难度选择
 *   返回键：未声明 cancel，由宿主弹出统一暂停面板
 *
 * 玩法：
 *   单战线三轨错开 + 同字聚合 ×N（队首单血条，空了数量 -1）
 *   己方 4 兵字：盾 / 弓 / 骑 / 医；敌方小兵：盾 / 弓 / 骑；敌将：错 / 乱 / 篡（可无属性，也可带兵种属性）
 *   兵种克制：盾克骑、骑克弓、弓克盾（±20%），医与无属性单位不参与克制
 *   三难度：普通 / 困难 / 噩梦，仅改数值；每难度独立记录继续进度与最高记录
 *   波次预告 + 敌将预警、技能冷却置灰、资源不足闪烁反馈
 *   网格战术面板：可单格 / 合并大格，含 字库 / 说明 页
 */
public final class MozhanApp implements GameApp {

    private static final int W = 1280;
    private static final int H = 720;

    private static final int MAX_UNITS = 64;
    private static final int MAX_ENEMIES = 64;
    private static final int MAX_FLOATS = 16;

    private static final int STATE_MENU = 0;
    private static final int STATE_PLAYING = 1;
    private static final int STATE_VICTORY = 2;
    private static final int STATE_DEFEAT = 3;

    private static final float STEP = 1f / 60f;

    private static final int[] COST = {30, 25, 40, 35};

    private static final float[] A_HP = {130f, 65f, 85f, 80f};
    private static final float[] A_ATK = {10f, 14f, 18f, 0f};
    private static final float[] A_SPEED = {35f, 28f, 78f, 0f};
    private static final float[] A_RANGE = {44f, 150f, 46f, 180f};
    private static final float[] A_CD = {0.8f, 1.0f, 0.75f, 1.2f};
    private static final float[] A_HEAL = {0f, 0f, 0f, 12f};

    private static final float[] LANE_Y = {278f, 360f, 438f};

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
    private static final String[] BEST_KEYS = {"best_0", "best_1", "best_2"};
    private static final String[] CONT_KEYS = {"cont_0", "cont_1", "cont_2"};
    private static final String[] LVL_KEYS = {"lvl_0", "lvl_1", "lvl_2"};
    private static final float[] D_HP = {1f, 1.35f, 1.8f};
    private static final float[] D_ATK = {1f, 1.25f, 1.55f};
    private static final float[] D_SPEED = {1f, 1.08f, 1.16f};
    private static final float[] D_WAVE = {1f, 1.25f, 1.5f};
    private static final float[] D_SHARD = {1f, 1.3f, 1.6f};

    private static final int RUN_NEW = 0;
    private static final int RUN_CONTINUE = 1;
    private static final int RUN_BEST = 2;

    private static final int OPT_CONTINUE = 0;
    private static final int OPT_NEW = 1;
    private static final int OPT_BEST = 2;

    private static final String MENU_TITLE = "字阵：墨战";
    private static final String MENU_SUB = "选择难度与进度";
    private static final String MENU_NEW_LABEL = "第 1 关";
    private static final String MENU_CONT_FMT_A = "第 ";
    private static final String MENU_CONT_FMT_B = " 关";
    private static final String MENU_BEST_FMT_A = "第 ";
    private static final String MENU_BEST_FMT_B = " 关";
    private static final String MENU_BEST_CLEAR = "最高记录  已通关";
    private static final String MENU_FOOTER = "← → 切换难度   ↑ ↓ 选择进度   OK 开始";
    private static final String RESULT_VICTORY = "胜利";
    private static final String RESULT_DEFEAT = "失败";
    private static final String RESULT_NEXT = "OK 进入下一关";
    private static final String RESULT_RETRY = "OK 重开本关";
    private static final String RESULT_BACK = "菜单键 返回难度选择";

    // 敌将：无属性时显示 错/乱/篡 之一，有属性时显示 盾/弓/骑/医
    private static final String GENERAL_GLYPH = "篡";
    private static final String GENERAL_BANNER = "敌将：篡";
    private static final String BANNER_NEXT_1 = "下一波 1";
    private static final String BANNER_NEXT_2 = "下一波 2";
    private static final String BANNER_BOSS = "敌将将至";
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
    private static final String FOOTER_BATTLE = "← →  选兵      OK  召唤      ↑  泼墨破阵      菜单  战术";
    private static final String FOOTER_PANEL = "方向键 选择 · OK 确认 · 菜单键 关闭";
    private static final String FOOTER_LIB = "↑↓ 选择 · OK 解锁 · 菜单键 返回";
    private static final String FOOTER_HELP = "OK / 菜单键 返回";
    private static final String LIB_TITLE = "字库 / 墨阵";
    private static final String LIB_DONE = "已解锁";
    private static final String[] LIB_ROW = {
            "盾 + 盾 = 坚盾", "弓 + 弓 = 强弓", "医 + 医 = 良医", "返回"
    };
    private static final String[] LIB_INFO = {
            "30 字片  生命 +30%", "30 字片  攻击 +30% 射程 +20%",
            "30 字片  生命 +20% 治疗 +30%", ""
    };
    private static final String HELP_TITLE = "说明 · 字卡与兵种克制";
    private static final String[] HELP_LINES = {
            "字卡：屏幕下方 4 张兵卡，←→ 选择，OK 消耗墨汁召唤。",
            "兵种：盾近战肉盾、弓远程、骑突进、医治疗友军。",
            "克制：盾克骑、骑克弓、弓克盾；克制 +20%，被克 -20%。",
            "医不参与克制；技能「火」与无属性敌将不受克制影响。",
            "连克：3 秒内连续克制命中，加快蓄力。断连保留能量。",
            "满能量按 ↑ 泼墨破阵：清除小兵，敌将损失 25% 最大生命。",
            "同字同轨会聚合成 ×N，血条为队首单位的血条。",
            "局外字库可用字片解锁：坚盾、强弓、良医。"
    };

    // ---------------- 网格战术面板（类似手机桌面，可单格 / 合并大格） ----------------
    // 4 列 × 3 行基础格；字库占 1×2，继续占 4×1
    private static final float PANEL_W = 820f;
    private static final float PANEL_H = 520f;
    private static final float PANEL_X = (W - PANEL_W) * 0.5f;
    private static final float PANEL_Y = (H - PANEL_H) * 0.5f;
    private static final float GRID_PAD = 24f;
    private static final float GRID_X = PANEL_X + GRID_PAD;
    private static final float GRID_Y = PANEL_Y + GRID_PAD;
    private static final float BASE_W = 184f;
    private static final float BASE_H = 136f;
    private static final float GRID_GAP = 12f;

    private static final int T_FIRE = 0;
    private static final int T_GUARD = 1;
    private static final int T_HASTE = 2;
    private static final int T_LIB = 3;
    private static final int T_RATE = 4;
    private static final int T_MAX = 5;
    private static final int T_HELP = 6;
    private static final int T_CONTINUE = 7;
    private static final int TILE_COUNT = 8;

    private static final int[] TILE_COL = {0, 1, 2, 3, 0, 1, 2, 0};
    private static final int[] TILE_ROW = {0, 0, 0, 0, 1, 1, 1, 2};
    private static final int[] TILE_WS = {1, 1, 1, 1, 1, 1, 1, 4};
    private static final int[] TILE_HS = {1, 1, 1, 2, 1, 1, 1, 1};
    private static final String[] TILE_TITLE = {"火", "守", "急", "字库", "墨速", "墨限", "说明", "继续"};
    private static final String[] TILE_SUB = {
            "40 墨", "30 墨", "25 墨", "", "", "", "字卡与克制", "回到战场"
    };

    private static final int PAGE_MAIN = 0;
    private static final int PAGE_LIB = 1;
    private static final int PAGE_HELP = 2;

    private final AppContext ctx;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final RectF cellRect = new RectF();

    private final Unit[] allies = new Unit[MAX_UNITS];
    private final Unit[] enemies = new Unit[MAX_ENEMIES];
    private final FloatText[] floats = new FloatText[MAX_FLOATS];

    private final Unit[] formation = new Unit[Math.max(MAX_UNITS, MAX_ENEMIES)];
    private final String[] counts = new String[Math.max(MAX_UNITS, MAX_ENEMIES) + 1];
    private int combo, maxCombo, energy, casts;
    private float comboTime, sweepTime, hintTime;
    private String comboLabel = "", energyLabel = "破阵  0%", skillHint = "", summary = "";
    private final String[] NUM = new String[100];
    private final String[] cardLabels = new String[4];
    private final int[] bestByDiff = new int[3];
    private final int[] continueLevel = new int[3];
    private final int[] bestLevel = new int[3];
    private final String[] contLabel = new String[3];
    private final String[] bestLvlLabel = new String[3];

    private long lastFrame;
    private float acc;

    private int state = STATE_MENU;
    private int level = 1;
    private int kills;
    private int shards;
    private float shardAcc;
    private int score;
    private int best;
    private int difficulty = DIFF_NORMAL;
    private int runMode = RUN_NEW;
    private int unlockMask;
    private int rateLevel;
    private int maxLevel;

    private int menuDiff;
    private int menuOption;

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
    private int allySpawnCount;
    private boolean bossSpawned;
    private boolean bossAlive;
    private float counterFloatCd;
    private float cardFlash;
    private int flashCard = -1;

    private int selectedCard;
    private boolean panelOpen;
    private int panelPage = PAGE_MAIN;
    private int panelFocus = T_CONTINUE;
    private int libFocus = 3;
    private boolean confirmPressed;

    private String inkText = "墨 100/100";
    private String baseText = "营 1000/1000";
    private String shardText = "字片 0";
    private String scoreText = "分 0";
    private String levelText = "第 1 关";

    private String waveText = "波 1/3  敌 0/6";
    private String bannerText = "";
    private String shardTileText = "字片 0";
    private String rateSub = "30 字片 · 等级 0/10";
    private String maxSub = "25 字片 · 等级 0/10";

    private int lastInk = -1;
    private int lastInkMax = -1;
    private int lastBase = -1;
    private int lastShards = -1;
    private int lastScore = -1;
    private int lastLevel = -1;
    private int lastWave = -1;
    private int lastWaveSpawned = -1;
    private int lastWaveTotal = -1;

    private static final class Unit {
        boolean alive;
        boolean isBoss;
        int type; // 兵种属性：0盾/1弓/2骑/3医；-1 表示无属性（仅敌将）
        int lane;
        float x, y;
        float hp, maxHp;
        float atk, speed, range;
        float cooldown, attackTimer;
        float heal, healTimer;
        float hitX, hitY, strikeTime;

        void strike(Unit target, boolean ally) {
            hitX = target.x + (ally ? 16 : -16);
            hitY = target.y;
            strikeTime = .25f;
        }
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

        p.setFilterBitmap(true);
        for (int i = 0; i < counts.length; i++) counts[i] = "×" + i;
        for (int i = 0; i < NUM.length; i++) NUM[i] = Integer.toString(i);
        for (int i = 0; i < 3; i++) {
            contLabel[i] = MENU_CONT_FMT_A + "1" + MENU_CONT_FMT_B;
            bestLvlLabel[i] = MENU_BEST_FMT_A + "1" + MENU_BEST_FMT_B;
        }

        refreshCardLabels();
    }

    // ------------------------------------------------------------
    // GameApp 生命周期
    // ------------------------------------------------------------

    @Override
    public void start(long now) {
        title = loadImage("title");
        field = loadImage("field");
        cards = loadImage("cards");
        troops = loadImage("troops");
        brush = loadImage("brush");
        rateLevel = clamp(loadInt("inkRateLevel", 0), 0, 10);
        maxLevel = clamp(loadInt("inkMaxLevel", 0), 0, 10);
        difficulty = clamp(loadInt("difficulty", DIFF_NORMAL), DIFF_NORMAL, DIFF_NIGHTMARE);
        unlockMask = loadInt("unlockMask", 0) & 0x7;
        shards = Math.max(0, loadInt("shards", 0));

        boolean anyProgress = false;
        for (int d = 0; d < 3; d++) {
            continueLevel[d] = clamp(loadInt(CONT_KEYS[d], 0), 0, 99);
            bestLevel[d] = clamp(loadInt(LVL_KEYS[d], 0), 0, 99);
            bestByDiff[d] = Math.max(0, loadInt(BEST_KEYS[d], 0));
            if (continueLevel[d] > 0 || bestLevel[d] > 0) anyProgress = true;
        }
        // 旧版存档迁移：老 key "level" 是上次停留的关卡
        if (!anyProgress) {
            int oldLevel = clamp(loadInt("level", 0), 0, 99);
            if (oldLevel > 1) {
                int d = difficulty;
                continueLevel[d] = oldLevel;
                bestLevel[d] = oldLevel - 1;
            }
        }

        inkRate = 4f + rateLevel * 0.6f;
        inkMax = 100f + maxLevel * 10f;
        best = bestByDiff[difficulty];

        score = 0;
        selectedCard = 0;
        panelOpen = false;
        panelPage = PAGE_MAIN;
        panelFocus = T_CONTINUE;
        libFocus = 3;
        confirmPressed = false;

        resetBattleForLevel();
        state = STATE_MENU;
        menuDiff = difficulty;
        menuOption = 0;

        refreshCardLabels();
        refreshPanelTexts();
        refreshMenuTexts();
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
            if (state == STATE_MENU) {
                startFromMenu();
            } else if (state == STATE_VICTORY) {
                nextLevel();
            } else if (state == STATE_DEFEAT) {
                restartLevel();
            } else if (panelOpen) {
                if (panelPage == PAGE_LIB) {
                    activateLib(libFocus);
                } else if (panelPage == PAGE_HELP) {
                    panelPage = PAGE_MAIN;
                    panelFocus = T_HELP;
                } else {
                    activateTile(panelFocus);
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
        if (state == STATE_MENU) {
            drawMenu(c);
            return;
        }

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
        if (state == STATE_MENU) {
            if (InputActions.MOVE_LEFT.equals(action)) {
                menuDiff = (menuDiff + 2) % 3;
                menuOption = 0;
                return true;
            }
            if (InputActions.MOVE_RIGHT.equals(action)) {
                menuDiff = (menuDiff + 1) % 3;
                menuOption = 0;
                return true;
            }
            if (InputActions.MOVE_UP.equals(action)) {
                if (menuOption > 0) menuOption--;
                return true;
            }
            if (InputActions.MOVE_DOWN.equals(action)) {
                if (menuOption < menuOptCount(menuDiff) - 1) menuOption++;
                return true;
            }
            if (InputActions.CONFIRM.equals(action)) {
                confirmPressed = true;
                return true;
            }
            return true;
        }

        if (InputActions.MENU.equals(action)) {
            if (state == STATE_VICTORY || state == STATE_DEFEAT) {
                backToMenu();
                return true;
            }
            if (state == STATE_PLAYING) {
                if (panelOpen && panelPage != PAGE_MAIN) {
                    int fromPage = panelPage;
                    panelPage = PAGE_MAIN;
                    panelFocus = (fromPage == PAGE_LIB) ? T_LIB : T_HELP;
                } else {
                    panelOpen = !panelOpen;
                    if (panelOpen) {
                        panelPage = PAGE_MAIN;
                        panelFocus = T_CONTINUE;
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

        if (state != STATE_PLAYING) {
            return true;
        }

        if (panelOpen) {
            if (panelPage == PAGE_LIB) {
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
            if (panelPage == PAGE_HELP) {
                return true;
            }
            if (InputActions.MOVE_UP.equals(action)) {
                moveTileFocus(0, -1);
                return true;
            }
            if (InputActions.MOVE_DOWN.equals(action)) {
                moveTileFocus(0, 1);
                return true;
            }
            if (InputActions.MOVE_LEFT.equals(action)) {
                moveTileFocus(-1, 0);
                return true;
            }
            if (InputActions.MOVE_RIGHT.equals(action)) {
                moveTileFocus(1, 0);
                return true;
            }
            return true;
        }

        if (InputActions.MOVE_UP.equals(action)) {
            unleash();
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
        panelPage = PAGE_MAIN;
        acc = 0f;
    }

    @Override
    public void resume(long now) {
        panelOpen = false;
        panelPage = PAGE_MAIN;
        confirmPressed = false;
        lastFrame = now;
        acc = 0f;
    }

    @Override
    public void stop() {
        saveProgress();
        if (score > 0) ctx.submitScore(score);
    }

    // ------------------------------------------------------------
    // 开局菜单（3 难度卡片 × 进度）
    // ------------------------------------------------------------

    private int menuOptCount(int d) {
        int n = 1; // 新游戏
        if (continueLevel[d] > 0) n++;
        if (bestLevel[d] > 0 && bestLevel[d] < 99) n++;
        return n;
    }

    private int menuOptType(int d, int idx) {
        int i = idx;
        if (continueLevel[d] > 0) {
            if (i == 0) return OPT_CONTINUE;
            i--;
        }
        if (i == 0) return OPT_NEW;
        return OPT_BEST;
    }

    private String menuOptLabel(int d, int type) {
        if (type == OPT_CONTINUE) return contLabel[d];
        if (type == OPT_BEST) return bestLvlLabel[d];
        return MENU_NEW_LABEL;
    }

    private void startFromMenu() {
        int d = menuDiff;
        int type = menuOptType(d, menuOption);
        int lv;
        if (type == OPT_CONTINUE) {
            lv = continueLevel[d];
            runMode = RUN_CONTINUE;
        } else if (type == OPT_BEST) {
            lv = bestLevel[d] + 1;
            runMode = RUN_BEST;
        } else {
            lv = 1;
            runMode = RUN_NEW;
            continueLevel[d] = 1; // 新游戏：覆盖继续进度
        }
        difficulty = d;
        level = clamp(lv, 1, 99);
        best = bestByDiff[d];
        score = 0;
        selectedCard = 0;

        resetBattleForLevel();
        state = STATE_PLAYING;
        menuOption = 0;

        refreshCardLabels();
        refreshPanelTexts();
        refreshMenuTexts();
        refreshTexts();
        saveProgress();
    }

    private void backToMenu() {
        state = STATE_MENU;
        panelOpen = false;
        panelPage = PAGE_MAIN;
        confirmPressed = false;
        acc = 0f;
        menuDiff = difficulty;
        menuOption = 0;
        refreshMenuTexts();
    }

    private static final int BLACK = 0xff152126, RED = 0xffbc3321, BLUE = 0xff315f79;
    private static final int PAPER = 0xfffff3d8, GOLD = 0xffffc66d;
    private static final String[] OPTIONS = {"继续游戏", "新游戏", "最高记录"};
    private static final String[] RECOMMEND = {"盾来袭 · 弓克盾", "弓来袭 · 骑克弓", "骑来袭 · 盾克骑"};
    private final Rect src = new Rect();
    private Bitmap title, field, cards, troops, brush;

    private Bitmap loadImage(String name) {
        try (InputStream in = ctx.openAsset(name + ".png")) {
            return BitmapFactory.decodeStream(in);
        } catch (IOException missing) {
            return null;
        }
    }

    private void label(Canvas c, String text, float x, float y, float size, int color, Paint.Align align) {
        tp.setTextSize(size);
        tp.setTextAlign(align);
        tp.setColor(color);
        c.drawText(text, x, y, tp);
    }

    private void box(Canvas c, float x, float y, float w, float h, int color) {
        p.setColor(color);
        c.drawRect(x, y, x + w, y + h, p);
    }

    private void image(Canvas c, Bitmap bitmap, float x, float y, float w, float h) {
        r.set(x, y, x + w, y + h);
        p.setColor(0xffffffff);
        c.drawBitmap(bitmap, null, r, p);
    }

    private void drawMenu(Canvas c) {
        p.setStyle(Paint.Style.FILL);
        if (title != null) image(c, title, 0, 0, W, H);
        else {
            c.drawColor(PAPER);
            label(c, MENU_TITLE, 300, 178, 64, BLACK, Paint.Align.CENTER);
            label(c, MENU_FOOTER, 300, 664, 20, BLACK, Paint.Align.CENTER);
        }
        label(c, "‹", 106, 299, 45, BLACK, Paint.Align.CENTER);
        label(c, "›", 502, 299, 45, BLACK, Paint.Align.CENTER);
        for (int i = 0; i < 3; i++) {
            int x = 181 + 121 * i;
            label(c, DIFF_LABEL[i], x, 299, 31, i == menuDiff ? BLACK : 0xff756f63, Paint.Align.CENTER);
            if (i == menuDiff) box(c, x - 34, 309, 68, 4, RED);
        }
        for (int i = 0; i < menuOptCount(menuDiff); i++) {
            int type = menuOptType(menuDiff, i);
            boolean focus = i == menuOption;
            int y = 383 + 76 * i;
            if (focus && brush != null) image(c, brush, 55, y - 38, 496, 76);
            else if (focus) box(c, 84, y - 34, 449, 68, RED);
            int color = focus ? PAPER : BLACK;
            label(c, focus ? "◆" : "◇", 128, y + 9, 24, color, Paint.Align.CENTER);
            label(c, OPTIONS[type], 160, y + 11, 30, color, Paint.Align.LEFT);
            label(c, menuOptLabel(menuDiff, type), 481, y + 10, 24, color, Paint.Align.RIGHT);
        }
    }


    // ------------------------------------------------------------
    // 逻辑更新
    // ------------------------------------------------------------

    // 预告和实际出兵共用序列，不受召唤次数影响。每三个小兵换一次兵种。
    private int incomingType() {
        return (level - 1 + wave + waveSpawned / 3) % 3;
    }

    private void registerCounter() {
        combo = comboTime > 0f ? combo + 1 : 1;
        comboTime = 3f;
        maxCombo = Math.max(maxCombo, combo);
        energy = Math.min(100, energy + (combo >= 5 ? 18 : combo >= 3 ? 14 : 10));
        comboLabel = "连克 ×" + combo;
        energyLabel = energy == 100 ? "↑ 泼墨破阵" : "破阵  " + energy + "%";
    }

    private void unleash() {
        if (energy < 100 || aliveEnemyCount() == 0) {
            skillHint = energy < 100 ? "克制命中可蓄力" : "等待敌军入场";
            hintTime = 1.2f;
            return;
        }
        hintTime = 0f;
        energy = 0;
        energyLabel = "破阵  0%";
        sweepTime = 0.72f;
        casts++;
        // 先结算小兵，再处理可能触发通关存档的敌将。技能本身不返还破阵能量。
        Unit boss = null;
        for (Unit enemy : enemies) {
            if (!enemy.alive) continue;
            if (enemy.isBoss) boss = enemy;
            else damageEnemy(enemy, enemy.maxHp, -1, false);
        }
        if (boss != null) damageEnemy(boss, boss.maxHp * 0.25f, -1, false);
        refreshTextsIfNeeded();
    }

    // 医兵跟在前排身后，避免主力推进后治疗永久落空。
    private void followFront(Unit healer, float dt) {
        float front = 140f;
        for (Unit ally : allies) {
            if (ally.alive && ally.type != 3) front = Math.max(front, ally.x);
        }
        float gap = Math.max(140f, front - 130f) - healer.x;
        healer.x += Math.max(-64f * dt, Math.min(64f * dt, gap));
    }

    private void updateGame(float dt) {
        if (state != STATE_PLAYING) return;

        comboTime = Math.max(0f, comboTime - dt);
        if (comboTime == 0f) combo = 0;
        sweepTime = Math.max(0f, sweepTime - dt);
        hintTime = Math.max(0f, hintTime - dt);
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
                // 第三波开场刷敌将，与「敌将将至 / 敌将：篡」预告对齐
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
                int type = incomingType();
                spawnEnemy(type == 0 ? 1 : type == 1 ? 0 : 2, type, false);
                waveSpawned++;
                waveSpawnTimer = spawnInterval;
            }
            return;
        }

        if (wave == 2) {
            if (bossSpawned && !bossAlive && state == STATE_PLAYING) {
                finishVictory(HINT_VICTORY);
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
                followFront(u, dt);
                u.healTimer -= dt;
                if (u.healTimer <= 0f) {
                    healTarget(u);
                    u.healTimer = u.cooldown;
                }
                continue;
            }

            u.strikeTime -= dt;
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
                    u.strike(target, true);
                    damageEnemy(target, u.atk, u.type, true);
                    if (state != STATE_PLAYING) return;
                    u.attackTimer = u.cooldown;
                }
            } else {
                // 远离交战区时快行，接敌后恢复兵种基础移速。
                float march = u.x < 480 && bestDist > 350 ? 1.65f : 1f;
                u.x += u.speed * dt * moveMul * march;
                if (u.x > 1110f) u.x = 1110f;
            }
        }
    }

    private void updateEnemies(float dt) {
        for (int i = 0; i < MAX_ENEMIES; i++) {
            Unit e = enemies[i];
            if (!e.alive) continue;

            e.strikeTime -= dt;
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
                    e.strike(target, false);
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
                float march = e.x > 800 && bestDist > 350 ? 1.65f : 1f;
                e.x -= e.speed * dt * march;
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

    private void activateTile(int tile) {
        if (tile == T_CONTINUE) {
            panelOpen = false;
            return;
        }
        if (tile == T_LIB) {
            panelPage = PAGE_LIB;
            libFocus = !unlocked(0) ? 0 : (!unlocked(1) ? 1 : (!unlocked(2) ? 2 : 3));
            return;
        }
        if (tile == T_HELP) {
            panelPage = PAGE_HELP;
            return;
        }
        if (!isTileEnabled(tile)) {
            ctx.toast(HINT_DISABLED);
            return;
        }

        switch (tile) {
            case T_FIRE:
                ink -= 40f;
                skillCd[0] = 8f;
                fireSkill();
                break;
            case T_GUARD:
                ink -= 30f;
                skillCd[1] = 10f;
                baseHp = Math.min(baseHpMax, baseHp + 200f);
                spawnFloat(90f, 300f, HINT_SKILL_GUARD);
                break;
            case T_HASTE:
                ink -= 25f;
                skillCd[2] = 12f;
                hasteTimer = 8f;
                spawnFloat(640f, 300f, HINT_SKILL_HASTE);
                break;
            case T_RATE:
                shards -= 30;
                rateLevel++;
                inkRate = 4f + rateLevel * 0.6f;
                break;
            case T_MAX:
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
        refreshPanelTexts();
        refreshTexts();
    }

    private void activateLib(int row) {
        if (row == 3) {
            panelPage = PAGE_MAIN;
            panelFocus = T_LIB;
            return;
        }
        if (!isLibEnabled(row)) {
            ctx.toast(HINT_DISABLED);
            return;
        }
        shards -= 30;
        unlockMask |= (1 << row);
        refreshCardLabels();
        panelPage = PAGE_MAIN;
        panelFocus = T_LIB;
        confirmPressed = false;
        refreshPanelTexts();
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

    private boolean isTileEnabled(int tile) {
        switch (tile) {
            case T_FIRE: return ink >= 40f && skillCd[0] <= 0f;
            case T_GUARD: return ink >= 30f && skillCd[1] <= 0f;
            case T_HASTE: return ink >= 25f && skillCd[2] <= 0f;
            case T_LIB: return true;
            case T_RATE: return shards >= 30 && rateLevel < 10;
            case T_MAX: return shards >= 25 && maxLevel < 10;
            case T_HELP: return true;
            case T_CONTINUE: return true;
            default: return false;
        }
    }

    private boolean isLibEnabled(int row) {
        if (row == 3) return true;
        return row >= 0 && row <= 2 && !unlocked(row) && shards >= 30;
    }

    private void nextLevel() {
        level = Math.min(99, level + 1);
        resetBattleForLevel();
        saveProgress();
        refreshTexts();
        refreshMenuTexts();
    }

    private void restartLevel() {
        resetBattleForLevel();
        refreshTexts();
    }

    private void finishVictory(String toast) {
        state = STATE_VICTORY;
        applyClearProgress();
        commitScore();
        refreshMenuTexts();
        ctx.toast(toast);
    }

    private void applyClearProgress() {
        int d = difficulty;
        if (runMode != RUN_BEST) {
            int next = Math.min(99, level + 1);
            if (next > continueLevel[d]) continueLevel[d] = next;
        }
        if (level > bestLevel[d]) bestLevel[d] = level;
        saveProgress();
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
        wavePrepTimer = 1f;
        waveSpawnTimer = 0f;
        combo = maxCombo = energy = casts = 0;
        comboTime = sweepTime = hintTime = 0f;
        energyLabel = "破阵  0%";
        allySpawnCount = 0;
        bossSpawned = false;
        bossAlive = false;

        for (int i = 0; i < 3; i++) skillCd[i] = 0f;

        spawnInterval = Math.max(0.55f, 1.7f - level * 0.06f);

        state = STATE_PLAYING;
        panelOpen = false;
        panelPage = PAGE_MAIN;
        confirmPressed = false;
        panelFocus = T_CONTINUE;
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
        // 无属性单位（type < 0）不参与克制
        if (attacker < 0 || defender < 0) return 1f;
        return COUNTER_MUL[attacker * 4 + defender];
    }

    private boolean unlocked(int bit) {
        return (unlockMask & (1 << bit)) != 0;
    }

    private void spawnEnemy(int lane, int type, boolean boss) {
        Unit e = findDeadEnemy();
        if (e == null) return;

        e.alive = true;
        e.strikeTime = 0;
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
            } else if (type == 2) {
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
        // 无属性敌将「篡」：不吃克制，也不克制任何兵种
        spawnEnemy(1, -1, true);
    }

    private void setAlly(Unit u, int type) {
        u.alive = true;
        u.strikeTime = 0;
        u.isBoss = false;
        u.type = type;
        u.lane = type == 0 ? 1 : (type == 1 ? 0 : (type == 2 ? 2 : 1));
        u.x = 140f + (allySpawnCount % 3) * 18f;
        u.y = type == 3 ? 431f : LANE_Y[u.lane];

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
        allySpawnCount++;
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
        if (mul > 1.02f) {
            registerCounter();
            counterHint(e.x, e.y - 56f);
        }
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
            finishVictory(HINT_BOSS_DOWN);
        }
    }

    private void commitScore() {
        summary = "最高连克 " + maxCombo + "    破阵 " + casts + " 次    得分 " + score;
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
    // 绘制：战场
    // ------------------------------------------------------------

    private void drawBattle(Canvas c) {
        p.setStyle(Paint.Style.FILL);
        if (field != null) image(c, field, 0, 0, W, H);
        else box(c, 0, 0, W, 490, PAPER);
        drawArmy(c, enemies, false);
        drawBoss(c);
        drawArmy(c, allies, true);
        drawStrikes(c, enemies, false);
        drawStrikes(c, allies, true);
        drawFloats(c);
    }

    // 按前后位置排序，队首代表一组。跨越固定格边界时不拆散贴在一起的字兵。
    private void drawArmy(Canvas c, Unit[] army, boolean ally) {
        int direction = ally ? 1 : -1;
        for (int type = 0; type < 4; type++) {
            int size = 0;
            for (Unit u : army) {
                if (!u.alive || u.isBoss || u.type != type) continue;
                int j = size++;
                while (j > 0 && (u.x - formation[j - 1].x) * direction > 0) {
                    formation[j] = formation[j - 1];
                    j--;
                }
                formation[j] = u;
            }
            int i = 0;
            while (i < size) {
                Unit head = formation[i++];
                int start = i - 1;
                while (i < size && Math.abs(formation[i].x - head.x) < 114) i++;
                drawBucket(c, head, i - start, head.x, ally);
            }
        }
    }

    private void drawStrikes(Canvas c, Unit[] army, boolean ally) {
        for (Unit u : army) {
            if (!u.alive || u.strikeTime <= 0f) continue;
            float progress = 1 - u.strikeTime / .25f;
            float dir = ally ? 1 : -1;
            float dx = u.hitX - u.x, dy = u.hitY - u.y;
            if (u.type == 1) {
                float x = u.x + dx * progress;
                float y = u.y + dy * progress - 116 * progress * (1 - progress);
                p.setStrokeWidth(3);
                p.setColor(ally ? RED : BLUE);
                c.drawLine(x - dx * .26f, y - (dy - 116 + 232 * progress) * .26f, x, y, p);
                p.setColor(BLACK);
                c.drawCircle(x, y, 4, p);
            } else {
                p.setStrokeWidth(4);
                p.setColor(ally ? 0xfff89836 : 0xff639ec1);
                c.drawLine(u.x, u.y + 15, u.hitX, u.hitY - 15, p);
                p.setColor(PAPER);
                c.drawLine(u.hitX - dir * 12, u.hitY - 21, u.hitX + dir * 12, u.hitY, p);
            }
        }
        p.setStrokeWidth(1);
    }

    private void drawBucket(Canvas c, Unit u, int n, float x, boolean ally) {
        int type = u.isBoss ? 3 : u.type;
        float h = u.isBoss ? 122 : (type == 2 ? 92 : 84);
        float dir = ally ? 1 : -1;
        // 双方在近战距离内仍要给盾牌、马头留出空间。
        x -= dir * (type == 2 ? 36 : 21);
        float foot = u.y + 42;
        float hit = u.attackTimer - u.cooldown + 0.17f;
        if (hit > 0) x += 10 * dir * (float) Math.sin(hit * 18);
        p.setColor(0x42131b1e);
        c.drawOval(x - 39, foot - 7, x + 39, foot + 2, p);
        if (troops != null) {
            int row = ally ? 0 : 160;
            src.set(type * 240, row, type * 240 + 240, row + 160);
            r.set(x - h * .75f, foot - h, x + h * .75f, foot);
            p.setColor(0xffffffff);
            c.drawBitmap(troops, src, r, p);
        } else {
            label(c, u.isBoss ? GENERAL_GLYPH : ALLY_LABEL[type], x, foot - 18, 40,
                    ally ? RED : BLUE, Paint.Align.CENTER);
        }
        float y = foot - h - 9;
        int color = ally ? RED : BLUE;
        float w = u.isBoss ? 100 : 52;
        box(c, x - w/2 - 1, y - 1, w + 2, 8, BLACK);
        box(c, x - w/2, y, w, 6, PAPER);
        box(c, x - w/2, y, w * u.hp / u.maxHp, 6, color);
        if (n > 1) {
            box(c, x + (ally ? -66 : 26), y - 9, 40, 23, BLACK);
            label(c, counts[n], x + (ally ? -46 : 46), y + 9, 17, PAPER, Paint.Align.CENTER);
        }
    }

    private void drawBoss(Canvas c) {
        for (Unit e : enemies) {
            if (e.alive && e.isBoss) drawBucket(c, e, 1, e.x, false);
        }
    }

    private void drawFloats(Canvas c) {
        for (FloatText f : floats) {
            if (f.life <= 0f) continue;
            int color = HINT_HEAL.equals(f.text) ? 0xff286451 : RED;
            p.setColor(color);
            c.drawCircle(f.x, f.y - 7, 15, p);
            label(c, f.text, f.x, f.y, 19, PAPER, Paint.Align.CENTER);
        }
    }

    private void drawHud(Canvas c) {
        label(c, baseText, 58, 57, 25, BLACK, Paint.Align.LEFT);
        box(c, 58, 72, 260, 10, 0xffcfc5ac);
        box(c, 58, 72, 260 * baseHp / baseHpMax, 10, RED);
        label(c, levelText, 609, 69, 39, BLACK, Paint.Align.CENTER);
        box(c, 699, 35, 60, 37, RED);
        label(c, DIFF_LABEL[difficulty], 729, 61, 21, PAPER, Paint.Align.CENTER);
        label(c, waveText, 1220, 57, 24, BLACK, Paint.Align.RIGHT);
        for (int i = 0; i < 3; i++) box(c, 962 + i * 88, 72, 82, 10, i <= wave ? BLUE : 0xffcfc5ac);
        int threat = incomingType();
        float closest = Float.MAX_VALUE;
        for (Unit enemy : enemies) {
            if (enemy.alive && !enemy.isBoss && enemy.x < closest) {
                closest = enemy.x;
                threat = enemy.type;
            }
        }
        if (waveSpawned < waveTotal || closest != Float.MAX_VALUE) {
            label(c, RECOMMEND[threat], 1220, 116, 22, BLUE, Paint.Align.RIGHT);
        } else if (bossAlive) {
            label(c, GENERAL_BANNER, 1220, 116, 22, RED, Paint.Align.RIGHT);
        }
        if (comboTime > 0f) {
            label(c, comboLabel, 58, 120, 26, RED, Paint.Align.LEFT);
            box(c, 58, 130, 160 * comboTime / 3, 4, RED);
        }
        if (sweepTime > 0f) {
            float x = (1 - sweepTime / .72f) * 1720 - 220;
            p.setStrokeWidth(9);
            for (int i = 0; i < 11; i++) {
                p.setColor(i % 3 == 0 ? RED : BLACK);
                c.drawLine(x - 240 + i * 12, 464 - i * 9, x + 70 + i * 11, 220 - i * 7, p);
            }
            p.setStrokeWidth(1);
        }
        String prompt = sweepTime > 0 ? "泼墨破阵" : hintTime > 0 ? skillHint : bannerText;
        if (!prompt.isEmpty()) {
            if (brush != null) image(c, brush, 467, 103, 346, 62);
            else box(c, 485, 103, 310, 62, RED);
            label(c, prompt, 640, 144, 30, PAPER, Paint.Align.CENTER);
        }

        label(c, inkText, 54, 567, 24, PAPER, Paint.Align.LEFT);
        box(c, 54, 585, 185, 11, 0xff4e595a);
        box(c, 54, 585, 185 * ink / inkMax, 11, GOLD);
        label(c, shardText, 54, 632, 20, GOLD, Paint.Align.LEFT);
        for (int i = 0; i < COST.length; i++) {
            boolean focus = selectedCard == i;
            int x = 276 + i * 184, y = focus ? 519 : 535;
            if (cards != null) {
                int row = focus ? 128 : 0;
                src.set(i * 208, row, i * 208 + 208, row + 128);
                r.set(x, y, x + 172, y + 106);
                p.setColor(0xffffffff);
                c.drawBitmap(cards, src, r, p);
            } else {
                box(c, x, y, 172, 106, focus ? RED : PAPER);
                label(c, cardLabels[i], x + 86, y + 62, 24, focus ? PAPER : BLACK, Paint.Align.CENTER);
            }
            if (i != 2 && unlocked(i == 3 ? 2 : i)) {
                box(c, x + 68, y + 3, 30, 28, BLACK);
                label(c, "升", x + 83, y + 25, 20, GOLD, Paint.Align.CENTER);
            }
            if (ink < COST[i]) box(c, x, y, 172, 106, focus ? 0x35131b20 : 0x60131b20);
            if (flashCard == i && cardFlash > 0f) box(c, x, y, 172, 106, 0x88f33416);
        }
        if (energy == 100) box(c, 1029, 524, 199, 48, RED);
        label(c, energyLabel, 1128, 558, 25, energy == 100 ? PAPER : GOLD, Paint.Align.CENTER);
        box(c, 1030, 582, 196, 12, 0xff4e595a);
        box(c, 1030, 582, 1.96f * energy, 12, GOLD);
        label(c, scoreText, 1128, 631, 21, PAPER, Paint.Align.CENTER);
        label(c, FOOTER_BATTLE, 640, 684, 21, PAPER, Paint.Align.CENTER);
    }


    // ------------------------------------------------------------
    // 绘制：网格战术面板
    // ------------------------------------------------------------

    private float tileX(int i) {
        return GRID_X + TILE_COL[i] * (BASE_W + GRID_GAP);
    }

    private float tileY(int i) {
        return GRID_Y + TILE_ROW[i] * (BASE_H + GRID_GAP);
    }

    private float tileW(int i) {
        return TILE_WS[i] * BASE_W + (TILE_WS[i] - 1) * GRID_GAP;
    }

    private float tileH(int i) {
        return TILE_HS[i] * BASE_H + (TILE_HS[i] - 1) * GRID_GAP;
    }

    private String tileSubText(int i) {
        if (i == T_RATE) return rateSub;
        if (i == T_MAX) return maxSub;
        return TILE_SUB[i];
    }

    private void moveTileFocus(int dx, int dy) {
        int cur = panelFocus;
        float cx0 = tileX(cur);
        float cy0 = tileY(cur);
        float cw = tileW(cur);
        float ch = tileH(cur);
        int best = -1;
        float bestScore = Float.MAX_VALUE;

        for (int i = 0; i < TILE_COUNT; i++) {
            if (i == cur) continue;
            float x0 = tileX(i);
            float y0 = tileY(i);
            float w = tileW(i);
            float h = tileH(i);
            float gap;
            float overlap;
            float perp;

            if (dx != 0) {
                boolean ok = dx > 0 ? (x0 >= cx0 + cw - 1f) : (x0 + w <= cx0 + 1f);
                if (!ok) continue;
                gap = dx > 0 ? (x0 - (cx0 + cw)) : (cx0 - (x0 + w));
                overlap = Math.min(cy0 + ch, y0 + h) - Math.max(cy0, y0);
                perp = Math.abs((y0 + h * 0.5f) - (cy0 + ch * 0.5f));
            } else {
                boolean ok = dy > 0 ? (y0 >= cy0 + ch - 1f) : (y0 + h <= cy0 + 1f);
                if (!ok) continue;
                gap = dy > 0 ? (y0 - (cy0 + ch)) : (cy0 - (y0 + h));
                overlap = Math.min(cx0 + cw, x0 + w) - Math.max(cx0, x0);
                perp = Math.abs((x0 + w * 0.5f) - (cx0 + cw * 0.5f));
            }
            if (overlap < 0f) overlap = 0f;
            float score = gap * 4f + perp - overlap * 0.25f;
            if (score < bestScore) {
                bestScore = score;
                best = i;
            }
        }
        if (best >= 0) panelFocus = best;
    }

    private void drawPanel(Canvas c) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(AppPalette.SCRIM);
        c.drawRect(0f, 0f, W, H, p);

        p.setColor(AppPalette.SURFACE_ELEVATED);
        r.set(PANEL_X, PANEL_Y, PANEL_X + PANEL_W, PANEL_Y + PANEL_H);
        c.drawRoundRect(r, 16f, 16f, p);

        if (panelPage == PAGE_LIB) {
            drawLibPanel(c);
            return;
        }
        if (panelPage == PAGE_HELP) {
            drawHelpPanel(c);
            return;
        }

        for (int i = 0; i < TILE_COUNT; i++) {
            float x = tileX(i);
            float y = tileY(i);
            float w = tileW(i);
            float h = tileH(i);
            cellRect.set(x, y, x + w, y + h);

            boolean enabled = isTileEnabled(i);
            boolean focused = i == panelFocus;
            boolean isContinue = i == T_CONTINUE;

            p.setStyle(Paint.Style.FILL);
            p.setColor(isContinue ? AppPalette.PRIMARY
                    : (enabled ? AppPalette.SURFACE : AppPalette.BACKGROUND));
            c.drawRoundRect(cellRect, 12f, 12f, p);

            if (!enabled && !isContinue) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2f);
                p.setColor(AppPalette.OUTLINE);
                c.drawRoundRect(cellRect, 12f, 12f, p);
                p.setStyle(Paint.Style.FILL);
            }
            if (focused) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(4f);
                p.setColor(isContinue ? AppPalette.TEXT_PRIMARY : AppPalette.PRIMARY);
                c.drawRoundRect(cellRect, 12f, 12f, p);
                p.setStyle(Paint.Style.FILL);
            }

            float cx = x + w * 0.5f;
            float cy = y + h * 0.5f;
            tp.setTextAlign(Paint.Align.CENTER);
            if (isContinue) {
                tp.setTextSize(30f);
                tp.setColor(AppPalette.BACKGROUND);
                c.drawText(TILE_TITLE[i], cx, cy + 2f, tp);
                tp.setTextSize(16f);
                c.drawText(TILE_SUB[i], cx, cy + 28f, tp);
            } else if (i == T_LIB) {
                tp.setTextSize(34f);
                tp.setColor(enabled ? AppPalette.TEXT_PRIMARY : AppPalette.TEXT_MUTED);
                c.drawText(TILE_TITLE[i], cx, cy - 2f, tp);
                tp.setTextSize(18f);
                tp.setColor(AppPalette.TEXT_SECONDARY);
                c.drawText(shardTileText, cx, cy + 30f, tp);
            } else {
                tp.setTextSize(26f);
                tp.setColor(enabled ? AppPalette.TEXT_PRIMARY : AppPalette.TEXT_MUTED);
                c.drawText(TILE_TITLE[i], cx, cy - 4f, tp);
                tp.setTextSize(16f);
                tp.setColor(enabled ? AppPalette.TEXT_SECONDARY : AppPalette.TEXT_MUTED);
                c.drawText(tileSubText(i), cx, cy + 26f, tp);
            }

            if (i >= T_FIRE && i <= T_HASTE) {
                int cd = (int) Math.ceil(skillCd[i - T_FIRE]);
                if (cd > 0) {
                    tp.setTextAlign(Paint.Align.LEFT);
                    tp.setTextSize(14f);
                    tp.setColor(AppPalette.TEXT_MUTED);
                    c.drawText("CD", x + 14f, y + h - 14f, tp);
                    tp.setTextAlign(Paint.Align.RIGHT);
                    tp.setTextSize(24f);
                    tp.setColor(AppPalette.ACCENT);
                    c.drawText(NUM[Math.min(cd, NUM.length - 1)], x + w - 14f, y + h - 12f, tp);
                }
            }
        }

        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(18f);
        tp.setColor(AppPalette.TEXT_SECONDARY);
        c.drawText(FOOTER_PANEL, W * 0.5f, PANEL_Y + PANEL_H - 20f, tp);
    }

    private void drawLibPanel(Canvas c) {
        tp.setTextAlign(Paint.Align.LEFT);
        tp.setTextSize(26f);
        tp.setColor(AppPalette.TEXT_PRIMARY);
        c.drawText(LIB_TITLE, PANEL_X + 32f, PANEL_Y + 46f, tp);

        tp.setTextAlign(Paint.Align.RIGHT);
        tp.setTextSize(18f);
        tp.setColor(AppPalette.TEXT_SECONDARY);
        c.drawText(shardTileText, PANEL_X + PANEL_W - 32f, PANEL_Y + 46f, tp);

        for (int i = 0; i < 4; i++) {
            float x = PANEL_X + 32f;
            float y = PANEL_Y + 72f + i * 94f;
            cellRect.set(x, y, x + PANEL_W - 64f, y + 82f);

            boolean enabled = isLibEnabled(i);
            boolean done = i < 3 && unlocked(i);

            p.setStyle(Paint.Style.FILL);
            p.setColor(done ? AppPalette.BACKGROUND
                    : (enabled ? AppPalette.SURFACE : AppPalette.BACKGROUND));
            c.drawRoundRect(cellRect, 10f, 10f, p);

            if (!enabled || done) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2f);
                p.setColor(AppPalette.OUTLINE);
                c.drawRoundRect(cellRect, 10f, 10f, p);
                p.setStyle(Paint.Style.FILL);
            }

            if (i == libFocus) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(4f);
                p.setColor(AppPalette.PRIMARY);
                c.drawRoundRect(cellRect, 10f, 10f, p);
                p.setStyle(Paint.Style.FILL);
            }

            tp.setTextAlign(Paint.Align.LEFT);
            tp.setTextSize(24f);
            tp.setColor(done || !enabled ? AppPalette.TEXT_MUTED : AppPalette.TEXT_PRIMARY);
            c.drawText(LIB_ROW[i], x + 18f, y + 34f, tp);

            if (i < 3) {
                tp.setTextSize(17f);
                tp.setColor(done || !enabled ? AppPalette.TEXT_MUTED : AppPalette.ACCENT);
                c.drawText(LIB_INFO[i], x + 18f, y + 64f, tp);
            }
            if (done) {
                tp.setTextAlign(Paint.Align.RIGHT);
                tp.setTextSize(20f);
                tp.setColor(AppPalette.SUCCESS);
                c.drawText(LIB_DONE, x + PANEL_W - 64f - 18f, y + 50f, tp);
            }
        }

        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(18f);
        tp.setColor(AppPalette.TEXT_SECONDARY);
        c.drawText(FOOTER_LIB, W * 0.5f, PANEL_Y + PANEL_H - 20f, tp);
    }

    private void drawHelpPanel(Canvas c) {
        tp.setTextAlign(Paint.Align.LEFT);
        tp.setTextSize(26f);
        tp.setColor(AppPalette.TEXT_PRIMARY);
        c.drawText(HELP_TITLE, PANEL_X + 32f, PANEL_Y + 50f, tp);

        tp.setTextSize(21f);
        for (int i = 0; i < HELP_LINES.length; i++) {
            tp.setColor(i == 0 ? AppPalette.TEXT_PRIMARY : AppPalette.TEXT_SECONDARY);
            c.drawText(HELP_LINES[i], PANEL_X + 32f, PANEL_Y + 102f + i * 48f, tp);
        }

        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(18f);
        tp.setColor(AppPalette.TEXT_SECONDARY);
        c.drawText(FOOTER_HELP, W * 0.5f, PANEL_Y + PANEL_H - 20f, tp);
    }

    private void drawResult(Canvas c) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(AppPalette.SCRIM);
        c.drawRect(0f, 0f, W, H, p);

        p.setColor(AppPalette.SURFACE_ELEVATED);
        r.set(420f, 240f, 860f, 480f);
        c.drawRoundRect(r, 16f, 16f, p);

        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(44f);
        tp.setColor(state == STATE_VICTORY ? AppPalette.SUCCESS : AppPalette.ERROR);
        c.drawText(state == STATE_VICTORY ? RESULT_VICTORY : RESULT_DEFEAT, 640f, 322f, tp);
        label(c, summary, 640, 356, 20, GOLD, Paint.Align.CENTER);

        tp.setTextSize(24f);
        tp.setColor(AppPalette.TEXT_PRIMARY);
        c.drawText(state == STATE_VICTORY ? RESULT_NEXT : RESULT_RETRY, 640f, 392f, tp);

        tp.setTextSize(18f);
        tp.setColor(AppPalette.TEXT_SECONDARY);
        c.drawText(RESULT_BACK, 640f, 440f, tp);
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

    private void refreshPanelTexts() {
        shardTileText = shardText;
        rateSub = rateLevel >= 10 ? "已满级" : ("30 字片 · 等级 " + rateLevel + "/10");
        maxSub = maxLevel >= 10 ? "已满级" : ("25 字片 · 等级 " + maxLevel + "/10");
    }

    private void refreshMenuTexts() {
        for (int d = 0; d < 3; d++) {
            contLabel[d] = MENU_CONT_FMT_A + continueLevel[d] + MENU_CONT_FMT_B;
            if (bestLevel[d] >= 99) {
                bestLvlLabel[d] = MENU_BEST_CLEAR;
            } else if (bestLevel[d] > 0) {
                bestLvlLabel[d] = MENU_BEST_FMT_A + (bestLevel[d] + 1) + MENU_BEST_FMT_B;
            } else {
                bestLvlLabel[d] = MENU_BEST_FMT_A + "1" + MENU_BEST_FMT_B;
            }
        }
    }

    private void refreshTexts() {
        inkText = "墨 " + (int) ink + "/" + (int) inkMax;
        baseText = "营 " + (int) Math.max(0f, baseHp) + "/" + (int) baseHpMax;
        shardText = "字片 " + shards;
        scoreText = "分 " + score;
        levelText = "第 " + level + " 关";
        waveText = "波次 " + (wave + 1) + "/3    出兵 " + waveSpawned + "/" + waveTotal;
        shardTileText = shardText;
        updateBanner();

        lastInk = (int) ink;
        lastInkMax = (int) inkMax;
        lastBase = (int) Math.max(0f, baseHp);
        lastShards = shards;
        lastScore = score;
        lastLevel = level;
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
            shardTileText = shardText;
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
        if (wave != lastWave || waveSpawned != lastWaveSpawned || waveTotal != lastWaveTotal) {
            waveText = "波次 " + (wave + 1) + "/3    出兵 " + waveSpawned + "/" + waveTotal;
            lastWave = wave;
            lastWaveSpawned = waveSpawned;
            lastWaveTotal = waveTotal;
        }
        updateBanner();
    }

    private void updateBanner() {
        if (wavePrepTimer <= 0f || state != STATE_PLAYING) {
            bannerText = "";
            return;
        }
        if (wave == 0) {
            bannerText = "";
        } else if (wave == 2) {
            bannerText = wavePrepTimer <= 1.5f ? GENERAL_BANNER : BANNER_BOSS;
        } else {
            bannerText = wavePrepTimer > 1f ? BANNER_NEXT_2 : BANNER_NEXT_1;
        }
    }

    private void saveProgress() {
        for (int d = 0; d < 3; d++) {
            ctx.savePut(CONT_KEYS[d], Integer.toString(continueLevel[d]));
            ctx.savePut(LVL_KEYS[d], Integer.toString(bestLevel[d]));
        }
        ctx.savePut("inkRateLevel", Integer.toString(rateLevel));
        ctx.savePut("inkMaxLevel", Integer.toString(maxLevel));
        ctx.savePut("difficulty", Integer.toString(difficulty));
        ctx.savePut("unlockMask", Integer.toString(unlockMask));
        ctx.savePut("shards", Integer.toString(shards));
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
