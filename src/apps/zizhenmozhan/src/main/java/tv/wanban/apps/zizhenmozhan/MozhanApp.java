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
 * 字阵：墨战 v0.4.0
 * 玩伴 TV SDK v1 · 纯 Java · 固定 1280x720 设计坐标
 *
 * 操作：
 *   开局界面：←→ 切换难度卡片，↑↓ 选择进度（继续游戏 / 新游戏 / 最高记录），OK 开始
 *   战斗中：← → 选兵字，OK 召唤，↑ 泼墨破阵，菜单键打开网格战术面板
 *   面板中：方向键切格，OK 执行，菜单键关闭（子页返回主面板）
 *   结算界面：OK 下一关 / 重开本关，偶数关前 ← → 选兵法、OK 领卷
 *   返回键：战斗中暂停，标题页交给宿主
 *
 * 玩法：
 *   单战线三轨错开 + 同字聚合 ×N（队首单血条，空了数量 -1）
 *   己方 4 兵字：盾 / 弓 / 骑 / 医；敌方小兵：盾 / 弓 / 骑；无属性敌将：篡 / 蚀
 *   兵种克制：盾克骑、骑克弓、弓克盾（±20%），医与无属性单位不参与克制
 *   三难度：普通 / 困难 / 噩梦，仅改数值；每难度独立记录继续进度与最高记录
 *   波次预告 + 敌将预警、技能冷却置灰、资源不足闪烁反馈
 *   网格战术面板：军令 / 强化 / 阵谱
 */
public final class MozhanApp implements GameApp {

    private static final int W = 1280;
    private static final int H = 720;

    private static final int MAX_UNITS = 64;
    private static final int MAX_ENEMIES = 64;
    private static final int MAX_FLOATS = 8;

    private static final int STATE_MENU = 0;
    private static final int STATE_PLAYING = 1;
    private static final int STATE_VICTORY = 2;
    private static final int STATE_DEFEAT = 3;
    private static final int STATE_SCROLL = 4;
    private static final int STATE_MAP = 5;
    private static final int OPT_CAMPAIGN = 3;
    private boolean campaign;
    private int mapFocus;
    private final int[] chapterCleared = new int[3];
    private final int[] chapterBest = new int[3];
    private final String[] chapterLabels = new String[3];
    private String mapProgress = "";
    private float rageTimer;
    private boolean rageTriggered, bossEnraged;

    // 第 2、4、6…关领卷，各管两关。存档绑定关段，跨段退出也不会沿用上一卷。
    private static final int ARMOR = 0, WIND = 1, SPRING = 2;
    private static final String[] SCROLL_KEYS = {"scroll_0", "scroll_1", "scroll_2"};
    private static final String[] SCROLL_NAMES = {"厚甲", "疾风", "墨泉"};
    private static final String[] SCROLL_EFFECTS = {"盾兵生命 +30%", "弓兵攻速 +25%", "自然回墨 +20%"};
    private static final String[] SCROLL_TIPS = {"盾盾盾 · 铁壁阵", "弓弓弓 · 万箭齐发", "盾弓骑 · 三军破阵"};
    private int scroll = -1, scrollFocus;
    private String scrollStatus = "", scrollPreview = "";

    private static final float DRAIN_WARNING = 4f;
    private static final String[] COUNTDOWN = {"", "1", "2", "3", "4"};
    private float drainTimer, drainNoticeTime;
    private String drainNotice = "";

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

    private String generalBanner() {
        if (campaign) return MozhanChapter.at(level).boss.equals("霸") ? "敌将：霸"
                : MozhanChapter.at(level).boss.equals("蚀") ? "敌将：蚀" : "敌将：篡";
        return nightBattle() ? "敌将：蚀" : "敌将：篡";
    }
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
    private static final String HINT_VICTORY = "胜利";
    private static final String HINT_DEFEAT = "主营被攻破";
    private static final String HINT_BOSS_DOWN = "击败敌将";
    private static final String FOOTER_BATTLE = "← → 选兵    OK 召唤    ↑ 破阵    菜单 战术    返回 暂停";
    private static final String[] LIB_ROW = {"坚盾", "强弓", "良医", "骁骑"};
    private static final String[] LIB_INFO = {
            "生命 +30%", "攻击 +30%    射程 +20%", "生命 +20%    治疗 +30%", "攻击 +25%    移速 +20%"
    };
    // 旧存档低三位顺序固定为盾、弓、医，骑兵使用第四位。
    private static final int[] UPGRADE_BIT = {0, 1, 3, 2};
    private static final int T_FIRE = 0, T_GUARD = 1, T_HASTE = 2;
    private static final int T_RATE = 3, T_MAX = 4, T_LIB = 5, T_HELP = 6;
    private static final String[] TILE_TITLE = {"火", "守", "急", "回墨速度", "墨量上限", "字库", "阵谱"};
    private static final String[] EFFECT = {"火攻敌军", "主营恢复 200 生命", "行军、攻击加速 8 秒"};
    private static final int[] PRICE = {40, 30, 25, 30, 25};
    private static final int PAGE_MAIN = 0, PAGE_LIB = 1, PAGE_HELP = 2, PAGE_PAUSE = 3;
    private static final String[] PAUSE_OPTIONS = {"继续战斗", "重新挑战", "战斗特效", "返回主菜单"};
    private static final int SURFACE = 0xff111e22, TILE = 0xff253439, MUTED = 0xffbec9c5;
    private final String[] tileStatus = new String[7];
    private String libPrice, stageLabel;
    private int pauseFocus;
    private boolean lite;

    private static final int WALL = 0, VOLLEY = 1, CHARGE = 2, CURE = 3, FORT = 4, ASSAULT = 5;
    private static final String[] TACTICS = {"铁壁阵", "万箭齐发", "铁骑冲锋", "妙手回春", "固若金汤", "三军破阵"};
    private static final String[] RECIPES = {"盾 盾 盾", "弓 弓 弓", "骑 骑 骑", "医 医 医", "盾 弓 医", "盾 弓 骑"};
    private static final String[] BENEFITS = {
            "全军减伤 40% · 交战 10 秒", "箭雨伤害全体敌军，空场时留一轮", "击退敌兵，敌将退距减半",
            "全军恢复 35% 生命", "全军减伤 25% 并回血 · 交战 10 秒", "全军攻击 +35% · 交战 10 秒"
    };
    private int penultimate = -1, previous = -1, lastTactic, tacticCount;
    private float wallTime, fortTime, assaultTime, sealTime, rainTime;
    private boolean engaged, pendingVolley;

    private final AppContext ctx;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    private final Unit[] allies = new Unit[MAX_UNITS];
    private final Unit[] enemies = new Unit[MAX_ENEMIES];
    private final FloatText[] floats = new FloatText[MAX_FLOATS];

    private final Unit[] formation = new Unit[Math.max(MAX_UNITS, MAX_ENEMIES)];
    private final String[] counts = new String[Math.max(MAX_UNITS, MAX_ENEMIES) + 1];
    private int combo, maxCombo, energy, casts;
    private float comboTime, sweepTime, hintTime;
    private String comboLabel = "", energyLabel = "破阵  0%", skillHint = "", summary = "";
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
    private int panelFocus = T_FIRE;
    private int libFocus;
    private boolean confirmPressed;

    private String inkText = "墨 100/100";
    private String baseText = "营 1000/1000";
    private String shardText = "字片 0";
    private String scoreText = "分 0";
    private String levelText = "第 1 关";

    private String waveText = "波 1/3  敌 0/6";
    private String bannerText = "";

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
        night = loadImage("night");
        eclipse = loadImage("eclipse");
        cards = loadImage("cards");
        troops = loadImage("troops");
        brush = loadImage("brush");
        rateLevel = clamp(loadInt("inkRateLevel", 0), 0, 10);
        maxLevel = clamp(loadInt("inkMaxLevel", 0), 0, 10);
        difficulty = clamp(loadInt("difficulty", DIFF_NORMAL), DIFF_NORMAL, DIFF_NIGHTMARE);
        unlockMask = loadInt("unlockMask", 0) & 0xf;
        lite = loadInt("lite", 0) == 1;
        shards = Math.max(0, loadInt("shards", 0));

        boolean anyProgress = false;
        for (int d = 0; d < 3; d++) {
            continueLevel[d] = clamp(loadInt(CONT_KEYS[d], 0), 0, 99);
            bestLevel[d] = clamp(loadInt(LVL_KEYS[d], 0), 0, 99);
            bestByDiff[d] = Math.max(0, loadInt(BEST_KEYS[d], 0));
            chapterCleared[d] = clamp(loadInt("chapter_clear_" + d, 0), 0, MozhanChapter.COUNT);
            chapterBest[d] = Math.max(0, loadInt("chapter_best_" + d, 0));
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
        campaign = false;
        mapFocus = 0;
        level = 1;
        scroll = -1;
        selectedCard = 0;
        panelOpen = false;
        panelPage = PAGE_MAIN;
        panelFocus = T_FIRE;
        libFocus = 0;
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
            } else if (state == STATE_MAP) {
                startChapterBattle();
            } else if (state == STATE_SCROLL) {
                scroll = scrollFocus;
                if (runMode != RUN_BEST) {
                    ctx.savePut(scrollKey(), Integer.toString((level / 2) * 10 + scroll));
                }
                updateScrollStatus();
                state = STATE_PLAYING;
            } else if (state == STATE_VICTORY) {
                nextLevel();
            } else if (state == STATE_DEFEAT) {
                restartLevel();
            } else if (panelOpen) {
                if (panelPage == PAGE_PAUSE) {
                    activatePause();
                } else if (panelPage == PAGE_LIB) {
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
            while (acc >= STEP && steps < 3 && state == STATE_PLAYING) {
                updateGame(STEP);
                acc -= STEP;
                steps++;
            }
            if (steps == 3) acc = 0f;
        } else {
            acc = 0f;
        }

        if (state != STATE_MENU && field == null) c.drawColor(AppPalette.BACKGROUND);
        if (state == STATE_MENU) {
            drawMenu(c);
            return;
        }
        if (state == STATE_MAP) {
            drawChapterMap(c);
            return;
        }

        drawBattle(c);
        if (state == STATE_SCROLL) {
            drawScrolls(c);
            return;
        }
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
        boolean back = InputActions.CANCEL.equals(action);
        if (back && state == STATE_MENU) return false; // 标题页保留宿主退出入口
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

        if (back || InputActions.MENU.equals(action)) {
            if (state == STATE_MAP) {
                backToMenu();
                return true;
            }
            if (campaign && (state == STATE_VICTORY || state == STATE_DEFEAT || state == STATE_SCROLL)) {
                openChapterMap(level - 1);
                return true;
            }
            if (state == STATE_VICTORY || state == STATE_DEFEAT || state == STATE_SCROLL) {
                backToMenu();
                return true;
            }
            if (state == STATE_PLAYING) {
                if (panelOpen && (panelPage == PAGE_LIB || panelPage == PAGE_HELP)) {
                    int fromPage = panelPage;
                    panelPage = PAGE_MAIN;
                    panelFocus = (fromPage == PAGE_LIB) ? T_LIB : T_HELP;
                } else {
                    panelOpen = !panelOpen;
                    if (panelOpen) {
                        panelPage = back ? PAGE_PAUSE : PAGE_MAIN;
                        pauseFocus = 0;
                        panelFocus = T_FIRE;
                        refreshPanelTexts();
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

        if (state == STATE_MAP) {
            if (InputActions.MOVE_LEFT.equals(action)) mapFocus = Math.max(0, mapFocus - 1);
            if (InputActions.MOVE_RIGHT.equals(action)) mapFocus = Math.min(MozhanChapter.COUNT - 1, mapFocus + 1);
            return true;
        }

        if (state == STATE_SCROLL) {
            if (InputActions.MOVE_LEFT.equals(action)) scrollFocus = (scrollFocus + 2) % 3;
            if (InputActions.MOVE_RIGHT.equals(action)) scrollFocus = (scrollFocus + 1) % 3;
            return true;
        }

        if (state != STATE_PLAYING) {
            return true;
        }

        if (panelOpen) {
            if (panelPage == PAGE_PAUSE) {
                if (InputActions.MOVE_UP.equals(action)) pauseFocus = Math.max(0, pauseFocus - 1);
                if (InputActions.MOVE_DOWN.equals(action)) pauseFocus = Math.min(3, pauseFocus + 1);
                return true;
            }
            if (panelPage == PAGE_LIB) {
                if (InputActions.MOVE_UP.equals(action)) {
                    libFocus = Math.max(0, libFocus - 1);
                    return true;
                }
                if (InputActions.MOVE_DOWN.equals(action)) {
                    libFocus = Math.min(3, libFocus + 1);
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
        acc = 0f;
    }

    @Override
    public void resume(long now) {
        confirmPressed = false;
        lastFrame = now;
        acc = 0f;
    }

    @Override
    public void stop() {
        saveProgress();
        if (score > 0) ctx.submitScore(score);
    }

    @Override
    public void releaseInputs() {
        confirmPressed = false;
        acc = 0f;
    }

    // ------------------------------------------------------------
    // 开局菜单（3 难度卡片 × 进度）
    // ------------------------------------------------------------

    private int menuOptCount(int d) {
        int n = 2; // 章节战役 + 经典新游戏
        if (continueLevel[d] > 0) n++;
        if (bestLevel[d] > 0 && bestLevel[d] < 99) n++;
        return n;
    }

    private int menuOptType(int d, int idx) {
        if (idx == 0) return OPT_CAMPAIGN;
        int i = idx - 1;
        if (continueLevel[d] > 0) {
            if (i == 0) return OPT_CONTINUE;
            i--;
        }
        if (i == 0) return OPT_NEW;
        return OPT_BEST;
    }

    private String menuOptLabel(int d, int type) {
        if (type == OPT_CAMPAIGN) return chapterLabels[d];
        if (type == OPT_CONTINUE) return contLabel[d];
        if (type == OPT_BEST) return bestLvlLabel[d];
        return MENU_NEW_LABEL;
    }

    private void startFromMenu() {
        int d = menuDiff;
        int type = menuOptType(d, menuOption);
        if (type == OPT_CAMPAIGN) {
            campaign = true;
            difficulty = d;
            runMode = RUN_NEW;
            score = 0;
            best = chapterBest[d];
            scroll = -1;
            openChapterMap(Math.min(MozhanChapter.COUNT - 1, chapterCleared[d]));
            saveProgress();
            return;
        }
        campaign = false;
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
            ctx.saveRemove(SCROLL_KEYS[d]);
        }
        difficulty = d;
        level = clamp(lv, 1, 99);
        best = bestByDiff[d];
        score = 0;
        selectedCard = 0;

        // 最高记录独立试阵，不读写继续进度的兵法。旧档从当前关补领。
        int saved = type == OPT_CONTINUE ? loadInt(SCROLL_KEYS[d], -1) : -1;
        scroll = level >= 2 && saved / 10 == level / 2 && saved % 10 < 3 ? saved % 10 : -1;
        prepareStage();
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
        menuOption = campaign ? 0 : 1;
        refreshMenuTexts();
    }

    private String scrollKey() {
        return campaign ? "chapter_scroll_" + difficulty : SCROLL_KEYS[difficulty];
    }

    private void openChapterMap(int focus) {
        state = STATE_MAP;
        mapFocus = clamp(focus, 0, MozhanChapter.COUNT - 1);
        panelOpen = false;
        confirmPressed = false;
        acc = 0f;
        mapProgress = chapterCleared[difficulty] == MozhanChapter.COUNT
                ? "江南已平定 · 可重战任一关"
                : "已平定 " + chapterCleared[difficulty] + " / 6 关 · 逐关解锁";
    }

    private void startChapterBattle() {
        if (mapFocus > chapterCleared[difficulty]) {
            ctx.toast("先攻克上一关，再向前进军");
            return;
        }
        level = mapFocus + 1;
        score = 0;
        selectedCard = 0;
        int saved = loadInt(scrollKey(), -1);
        scroll = level >= 2 && saved >= 0 && saved / 10 == level / 2 && saved % 10 < 3
                ? saved % 10 : -1;
        prepareStage();
        refreshTexts();
        refreshPanelTexts();
    }

    private static final int BLACK = 0xff152126, RED = 0xffbc3321, BLUE = 0xff315f79;
    private static final int PAPER = 0xfffff3d8, GOLD = 0xffffc66d;
    private static final String[] OPTIONS = {"经典续战", "经典新局", "经典记录", "征战山河"};
    private static final String[] RECOMMEND = {"盾来袭 · 弓克盾", "弓来袭 · 骑克弓", "骑来袭 · 盾克骑"};
    private final Rect src = new Rect();
    private Bitmap title, field, night, eclipse, cards, troops, brush;

    private boolean nightBattle() {
        return campaign ? MozhanChapter.at(level).night : level % 2 == 0;
    }

    private Bitmap loadImage(String name) {
        try (InputStream in = ctx.openAsset(name + ".webp")) {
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
            int y = 373 + 68 * i;
            if (focus && brush != null) image(c, brush, 55, y - 38, 496, 76);
            else if (focus) box(c, 84, y - 34, 449, 68, RED);
            int color = focus ? PAPER : BLACK;
            label(c, focus ? "◆" : "◇", 128, y + 9, 24, color, Paint.Align.CENTER);
            label(c, OPTIONS[type], 160, y + 11, 30, color, Paint.Align.LEFT);
            label(c, menuOptLabel(menuDiff, type), 481, y + 10, 24, color, Paint.Align.RIGHT);
        }
    }

    private static final int[] MAP_Y = {250, 270, 246, 265, 245, 263};
    private static final String[] MAP_NUMBERS = {"一", "二", "三", "四", "五", "六"};

    private void drawChapterMap(Canvas c) {
        if (field != null) image(c, field, 0, 0, W, H);
        else c.drawColor(SURFACE);
        box(c, 0, 0, W, H, 0xed111e22);
        box(c, 76, 72, 7, 51, RED);
        label(c, "征 战 山 河", 108, 115, 40, PAPER, Paint.Align.LEFT);
        label(c, MozhanChapter.TITLE, 1184, 112, 32, GOLD, Paint.Align.RIGHT);
        label(c, mapProgress, 108, 163, 25, MUTED, Paint.Align.LEFT);
        label(c, DIFF_LABEL[difficulty], 1184, 163, 25, PAPER, Paint.Align.RIGHT);
        p.setStrokeWidth(3);
        for (int i = 0; i < MozhanChapter.COUNT - 1; i++) {
            p.setColor(i < chapterCleared[difficulty] ? 0xffa78f63 : 0xff405353);
            c.drawLine(140 + 200 * i, MAP_Y[i], 340 + 200 * i, MAP_Y[i + 1], p);
        }
        p.setStrokeWidth(1);
        for (int i = 0; i < MozhanChapter.COUNT; i++) {
            boolean focus = i == mapFocus;
            boolean cleared = i < chapterCleared[difficulty];
            boolean locked = i > chapterCleared[difficulty];
            int x = 140 + 200 * i, y = MAP_Y[i];
            if (focus) {
                box(c, x - 87, y - 51, 174, 153, GOLD);
                box(c, x - 84, y - 48, 168, 147, SURFACE);
            }
            p.setColor(locked ? 0xff35484a : focus ? RED : cleared ? 0xff567567 : TILE);
            c.drawCircle(x, y, 29, p);
            label(c, MAP_NUMBERS[i], x, y + 10, 29, locked ? MUTED : PAPER, Paint.Align.CENTER);
            label(c, MozhanChapter.STAGES[i].name, x, y + 61, 26, locked ? MUTED : PAPER, Paint.Align.CENTER);
            label(c, cleared ? "已平定" : locked ? "未解锁" : "待出征", x, y + 88, 20,
                    cleared ? GOLD : MUTED, Paint.Align.CENTER);
        }
        MozhanChapter.Stage stage = MozhanChapter.STAGES[mapFocus];
        box(c, 76, 403, 1128, 220, TILE);
        box(c, 76, 403, 6, 220, mapFocus > chapterCleared[difficulty] ? MUTED : RED);
        label(c, stage.heading, 108, 445, 31, PAPER, Paint.Align.LEFT);
        label(c, stage.rule, 108, 492, 25, GOLD, Paint.Align.LEFT);
        label(c, stage.briefing, 108, 537, 23, MUTED, Paint.Align.LEFT);
        label(c, stage.tip, 108, 584, 24, PAPER, Paint.Align.LEFT);
        label(c, mapFocus > chapterCleared[difficulty]
                ? "← → 查看战场      本关未解锁      返回 主菜单"
                : "← → 查看战场      OK 整军出战      返回 主菜单",
                640, 675, 25, GOLD, Paint.Align.CENTER);
    }


    // ------------------------------------------------------------
    // 逻辑更新
    // ------------------------------------------------------------

    // 预告和实际出兵共用序列，不受召唤次数影响。每三个小兵换一次兵种。
    private int incomingType() {
        if (campaign) return MozhanChapter.at(level).enemyType(wave, waveSpawned, waveTotal);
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
        if (drainTimer > 0f) {
            drainTimer = 0f;
            drainNotice = "破阵成功 · 夺墨中断";
            drainNoticeTime = 1.8f;
        }
        if (rageTimer > 0f) {
            rageTimer = 0f;
            drainNotice = "破阵成功 · 狂暴中断";
            drainNoticeTime = 1.8f;
        }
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
        sealTime = Math.max(0f, sealTime - dt);
        rainTime = Math.max(0f, rainTime - dt);
        engaged = false;
        ink += inkRate * (scroll == SPRING ? 1.2f : 1f) * dt;
        if (ink > inkMax) ink = inkMax;

        drainNoticeTime = Math.max(0f, drainNoticeTime - dt);
        if (drainTimer > 0f) {
            drainTimer = Math.max(0f, drainTimer - dt);
            if (drainTimer == 0f) {
                int lost = Math.min(30, (int) ink);
                ink -= lost;
                drainNotice = lost == 0 ? "夺墨落空" : "敌将夺走 " + lost + " 墨";
                drainNoticeTime = 1.8f;
            }
        }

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
        if (state != STATE_PLAYING) return;
        updateChapterBoss(dt);
        if (pendingVolley && aliveEnemyCount() > 0) {
            fireVolley();
            if (state != STATE_PLAYING) return;
        }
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

        // 行军、波次间隙不消耗成阵增益，也不免费回血。
        if (engaged) {
            if (fortTime > 0f) {
                for (Unit a : allies) {
                    if (a.alive) a.hp = Math.min(a.maxHp, a.hp + 3f * dt);
                }
            }
            wallTime = Math.max(0f, wallTime - dt);
            fortTime = Math.max(0f, fortTime - dt);
            assaultTime = Math.max(0f, assaultTime - dt);
        }
        updateFloats(dt);
        checkEnd();
        refreshTextsIfNeeded();
    }

    private void updateChapterBoss(float dt) {
        if (!campaign || level != MozhanChapter.COUNT || !bossAlive) return;
        for (Unit e : enemies) {
            if (!e.alive || !e.isBoss) continue;
            if (!rageTriggered && e.hp <= e.maxHp * .5f) {
                rageTriggered = true;
                rageTimer = DRAIN_WARNING;
                return;
            }
            if (rageTimer > 0f) {
                rageTimer = Math.max(0f, rageTimer - dt);
                if (rageTimer == 0f) {
                    bossEnraged = true;
                    e.atk *= 1.35f;
                    e.speed *= 1.2f;
                    drainNotice = "霸 · 狂暴生效，攻击与移速提升";
                    drainNoticeTime = 2.4f;
                }
            }
            return;
        }
    }

    private void updateWaves(float dt) {
        if (wavePrepTimer > 0f) {
            wavePrepTimer -= dt;
            if (wavePrepTimer <= 0f) {
                wavePrepTimer = 0f;
                waveSpawnTimer = 0f;
                // 第三波开场刷敌将，夜战只蓄力一次。
                if (wave == 2 && !bossSpawned) {
                    spawnBoss();
                    bossSpawned = true;
                    bossAlive = true;
                    if (nightBattle()) drainTimer = DRAIN_WARNING;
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
            if (bossSpawned && !bossAlive && state == STATE_PLAYING
                    && (!campaign || aliveEnemyCount() == 0)) {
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
                engaged = true;
                if (u.attackTimer <= 0f) {
                    u.strike(target, true);
                    damageEnemy(target, assaultTime > 0f ? u.atk * 1.35f : u.atk, u.type, true);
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
                engaged = true;
                if (e.attackTimer <= 0f) {
                    e.strike(target, false);
                    float mul = counterMul(e.type, target.type);
                    target.hp -= e.atk * mul * (wallTime > 0f ? .6f : fortTime > 0f ? .75f : 1f);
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
        recordSummon(selectedCard);
        spawnFloat(u.x, u.y - 46f, ALLY_LABEL[selectedCard]);
        refreshTextsIfNeeded();
    }

    // 未成阵时保留最近两次成功召唤。触发后消耗三字，不重复计数。
    private int previewTactic(int next) {
        if (penultimate == previous && previous == next) return next;
        if (penultimate == 0 && previous == 1) {
            if (next == 3) return FORT;
            if (next == 2) return ASSAULT;
        }
        return -1;
    }

    private void recordSummon(int type) {
        int id = previewTactic(type);
        if (id < 0) {
            penultimate = previous;
            previous = type;
            return;
        }
        penultimate = previous = -1;
        lastTactic = id;
        tacticCount++;
        sealTime = 1.6f;
        switch (id) {
            case WALL: wallTime = 10f; break;
            case FORT: fortTime = 10f; break;
            case ASSAULT: assaultTime = 10f; break;
            case CURE:
                for (Unit a : allies) {
                    if (a.alive) a.hp = Math.min(a.maxHp, a.hp + a.maxHp * .35f);
                }
                break;
            case CHARGE:
                for (Unit e : enemies) {
                    if (e.alive) e.x = Math.min(1180f, e.x + (e.isBoss ? 50 : 100));
                }
                break;
            case VOLLEY:
                if (aliveEnemyCount() == 0) pendingVolley = true;
                else fireVolley();
                break;
        }
    }

    private void fireVolley() {
        pendingVolley = false;
        rainTime = .45f;
        Unit boss = null;
        for (Unit e : enemies) {
            if (!e.alive) continue;
            if (e.isBoss) boss = e;
            else damageEnemy(e, 22f + 2f * level, -1, false);
        }
        if (boss != null) damageEnemy(boss, 22f + 2f * level, -1, false);
    }

    private void activatePause() {
        switch (pauseFocus) {
            case 0: panelOpen = false; break;
            case 1: restartLevel(); break;
            case 2:
                lite = !lite;
                ctx.savePut("lite", lite ? "1" : "0");
                break;
            case 3:
                saveProgress();
                if (campaign) openChapterMap(level - 1); else backToMenu();
                break;
        }
    }

    private void activateTile(int tile) {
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
            ctx.toast(tileStatus[tile]);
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
        if (!isLibEnabled(row)) {
            ctx.toast(unlocked(row) ? "已解锁" : libPrice);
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

    private boolean isTileEnabled(int tile) {
        if (tile <= T_HASTE) return ink >= PRICE[tile] && skillCd[tile] <= 0f;
        if (tile == T_RATE || tile == T_MAX)
            return shards >= PRICE[tile] && (tile == T_RATE ? rateLevel : maxLevel) < 10;
        return true;
    }

    private boolean isLibEnabled(int row) {
        return !unlocked(row) && shards >= 30;
    }

    private void nextLevel() {
        if (campaign) {
            openChapterMap(Math.min(MozhanChapter.COUNT - 1, level));
            return;
        }
        if (level == 99) {
            backToMenu();
            return;
        }
        level++;
        if (nightBattle()) scroll = -1;
        prepareStage();
        saveProgress();
        refreshTexts();
        refreshMenuTexts();
    }

    private void prepareStage() {
        resetBattleForLevel();
        if (level >= 2 && scroll < 0) {
            state = STATE_SCROLL;
            scrollFocus = 0;
            scrollPreview = "第 " + level + " 关  ·  " + (campaign ? MozhanChapter.at(level).name
                    : nightBattle() ? "月夜江南" : "落日山河")
                    + "     首波" + RECOMMEND[incomingType()];
        }
        updateScrollStatus();
    }

    private void updateScrollStatus() {
        int end = level % 2 == 0 ? level + 1 : level;
        if (campaign) end = Math.min(MozhanChapter.COUNT, end);
        scrollStatus = scroll < 0 ? "首战告捷后可领兵法"
                : SCROLL_NAMES[scroll] + "    " + SCROLL_EFFECTS[scroll] + "    至第 " + end + " 关";
    }

    private void restartLevel() {
        if (campaign) score = 0;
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
        if (campaign) {
            if (level > chapterCleared[d]) chapterCleared[d] = level;
            saveProgress();
            return;
        }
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
        previous = penultimate = -1;
        wallTime = fortTime = assaultTime = sealTime = rainTime = 0f;
        tacticCount = 0;
        pendingVolley = engaged = false;
        comboTime = sweepTime = hintTime = 0f;
        energyLabel = "破阵  0%";
        allySpawnCount = 0;
        bossSpawned = false;
        bossAlive = false;

        drainTimer = drainNoticeTime = 0f;
        rageTimer = 0f;
        rageTriggered = bossEnraged = false;
        for (int i = 0; i < 3; i++) skillCd[i] = 0f;

        spawnInterval = Math.max(0.55f, 1.7f - level * 0.06f);

        state = STATE_PLAYING;
        panelOpen = false;
        panelPage = PAGE_MAIN;
        confirmPressed = false;
        panelFocus = T_FIRE;
        acc = 0f;
    }

    // ------------------------------------------------------------
    // 生成 / 伤害 / 索敌
    // ------------------------------------------------------------

    private int waveTotalFor(int w) {
        float base = w == 1 ? 8f : 6f;
        if (campaign) base += MozhanChapter.at(level).extra;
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
            if (campaign && level == MozhanChapter.COUNT) e.maxHp *= 1.25f;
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
            if (campaign && level == 3 && type == 0) e.maxHp *= 1.25f;
            e.hp = e.maxHp;
            e.atk = eAtk * D_ATK[d];
            e.speed = eSpd * D_SPEED[d];
            if (campaign && level == 4 && type == 2) e.speed *= 1.2f;
            e.range = eRange;
            e.cooldown = 1f;
        }
    }

    private void spawnBoss() {
        // 无属性敌将不参与克制。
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
        if (type == 2 && unlocked(3)) {
            u.atk *= 1.25f;
            u.speed *= 1.2f;
        }
        if (type == 3 && unlocked(2)) {
            u.maxHp *= 1.2f;
            u.heal *= 1.3f;
        }

        if (type == 0 && scroll == ARMOR) u.maxHp *= 1.3f;
        if (type == 1 && scroll == WIND) u.cooldown /= 1.25f;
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
            drainTimer = 0f;
            rageTimer = 0f;
            score += 100;
            if (!campaign) finishVictory(HINT_BOSS_DOWN);
        }
    }

    private void commitScore() {
        summary = "成阵 " + tacticCount + " 次     最高连克 " + maxCombo + "     破阵 " + casts + " 次     得分 " + score;
        int[] records = campaign ? chapterBest : bestByDiff;
        if (score > records[difficulty]) {
            records[difficulty] = score;
            best = score;
            ctx.savePut(campaign ? "chapter_best_" + difficulty : BEST_KEYS[difficulty], Integer.toString(score));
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
        if (nightBattle() && night != null) image(c, night, 0, 0, W, H);
        else if (field != null) image(c, field, 0, 0, W, H);
        else box(c, 0, 0, W, 490, PAPER);
        if (campaign && level >= 3 && level <= 5) {
            box(c, 0, 0, W, 490, level == 3 ? 0x20205642 : level == 4 ? 0x207a4d20 : 0x30262c50);
        }
        drawArmy(c, enemies, false);
        drawBoss(c);
        drawArmy(c, allies, true);
        if (rainTime > 0 && !lite) {
            p.setColor(BLUE);
            p.setStrokeWidth(3);
            for (int i = 0; i < 8; i++) {
                float y = 170 + (1 - rainTime / .45f) * 235 + i % 3 * 18;
                float x = 340 + 100 * i + y * .25f;
                c.drawLine(x - 10, y - 40, x, y, p);
            }
        }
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
        int remaining = lite ? 2 : 6;
        for (Unit u : army) {
            if (!u.alive || u.strikeTime <= 0f) continue;
            if (remaining-- == 0) break;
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
        if (u.isBoss && nightBattle() && eclipse != null && !(campaign && level == 6)) {
            image(c, eclipse, x - h * .75f, foot - h, h * 1.5f, h);
        } else if (troops != null) {
            int row = ally ? 0 : 160;
            src.set(type * 240, row, type * 240 + 240, row + 160);
            r.set(x - h * .75f, foot - h, x + h * .75f, foot);
            p.setColor(0xffffffff);
            c.drawBitmap(troops, src, r, p);
        } else {
            label(c, u.isBoss ? (campaign ? MozhanChapter.at(level).boss : nightBattle() ? "蚀" : "篡") : ALLY_LABEL[type], x, foot - 18, 40,
                    ally ? RED : BLUE, Paint.Align.CENTER);
        }
        if (campaign && level == 6 && u.isBoss) {
            box(c, x - 27, foot - 70, 54, 50, bossEnraged ? RED : BLACK);
            label(c, "霸", x, foot - 32, 35, GOLD, Paint.Align.CENTER);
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
        int remaining = lite ? 3 : MAX_FLOATS;
        for (FloatText f : floats) {
            if (f.life <= 0f) continue;
            if (remaining-- == 0) break;
            int color = HINT_HEAL.equals(f.text) ? 0xff286451 : RED;
            p.setColor(color);
            c.drawCircle(f.x, f.y - 7, 15, p);
            label(c, f.text, f.x, f.y, 19, PAPER, Paint.Align.CENTER);
        }
    }

    private void drawHud(Canvas c) {
        boolean dark = nightBattle() && night != null;
        int textColor = dark ? PAPER : BLACK;
        label(c, baseText, 58, 57, 25, textColor, Paint.Align.LEFT);
        box(c, 58, 72, 260, 10, 0xffcfc5ac);
        box(c, 58, 72, 260 * baseHp / baseHpMax, 10, RED);
        label(c, levelText, 609, 69, 39, textColor, Paint.Align.CENTER);
        box(c, 699, 35, 60, 37, RED);
        label(c, DIFF_LABEL[difficulty], 729, 61, 21, PAPER, Paint.Align.CENTER);
        label(c, waveText, 1220, 57, 24, textColor, Paint.Align.RIGHT);
        for (int i = 0; i < 3; i++) box(c, 962 + i * 88, 72, 82, 10,
                dark ? (i <= wave ? 0xff94d5e9 : 0xff496577) : (i <= wave ? BLUE : 0xffcfc5ac));
        int threat = incomingType();
        float closest = Float.MAX_VALUE;
        for (Unit enemy : enemies) {
            if (enemy.alive && !enemy.isBoss && enemy.x < closest) {
                closest = enemy.x;
                threat = enemy.type;
            }
        }
        if (waveSpawned < waveTotal || closest != Float.MAX_VALUE) {
            label(c, RECOMMEND[threat], 1220, 116, 22, dark ? PAPER : BLUE, Paint.Align.RIGHT);
        } else if (bossAlive) {
            label(c, generalBanner(), 1220, 116, 22, dark ? GOLD : RED, Paint.Align.RIGHT);
        }
        if (comboTime > 0f) {
            label(c, comboLabel, 58, 120, 26, dark ? GOLD : RED, Paint.Align.LEFT);
            box(c, 58, 130, 160 * comboTime / 3, 4, dark ? GOLD : RED);
        }
        if (sweepTime > 0f) {
            float x = (1 - sweepTime / .72f) * 1720 - 220;
            p.setStrokeWidth(9);
            for (int i = 0; i < (lite ? 3 : 7); i++) {
                p.setColor(i % 3 == 0 ? RED : BLACK);
                c.drawLine(x - 240 + i * 12, 464 - i * 9, x + 70 + i * 11, 220 - i * 7, p);
            }
            p.setStrokeWidth(1);
        }
        String prompt = sweepTime > 0 ? "泼墨破阵" : hintTime > 0 ? skillHint
                : sealTime > 0 ? TACTICS[lastTactic] : bannerText;
        if (drainTimer > 0f || rageTimer > 0f || drainNoticeTime > 0f) {
            boolean warning = drainTimer > 0f || rageTimer > 0f;
            float warningTime = rageTimer > 0f ? rageTimer : drainTimer;
            box(c, 345, 101, 590, 76, SURFACE);
            if (warning) {
                box(c, 345, 101, 74, 76, RED);
                label(c, COUNTDOWN[clamp((int) Math.ceil(warningTime), 1, 4)], 382, 155, 44, PAPER, Paint.Align.CENTER);
                label(c, rageTimer > 0f ? "霸 · 半血狂暴" : campaign && level == 6 ? "霸 · 夺墨 30" : "蚀 · 夺墨 30",
                        443, 149, 31, GOLD, Paint.Align.LEFT);
                label(c, energy == 100 ? "↑ 破阵打断" : rageTimer > 0f ? "克制蓄力" : "先用墨出兵", 902, 149, 27, PAPER, Paint.Align.RIGHT);
                box(c, 419, 172, 516 * warningTime / DRAIN_WARNING, 5, GOLD);
            } else {
                label(c, drainNotice, 640, 150, 32, GOLD, Paint.Align.CENTER);
            }
        } else if (!prompt.isEmpty()) {
            if (brush != null) image(c, brush, 467, 103, 346, 62);
            else box(c, 485, 103, 310, 62, RED);
            label(c, prompt, 640, 144, 30, PAPER, Paint.Align.CENTER);
        }

        if (scroll >= 0) {
            box(c, 786, 35, 86, 37, SURFACE);
            label(c, SCROLL_NAMES[scroll], 829, 61, 22, GOLD, Paint.Align.CENTER);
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
            if (unlocked(UPGRADE_BIT[i])) {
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
        label(c, FOOTER_BATTLE, 1225, 685, 21, PAPER, Paint.Align.RIGHT);
        label(c, "阵序", 54, 686, 22, GOLD, Paint.Align.LEFT);
        label(c, penultimate < 0 ? "·" : ALLY_LABEL[penultimate], 132, 686, 24, PAPER, Paint.Align.CENTER);
        label(c, previous < 0 ? "·" : ALLY_LABEL[previous], 172, 686, 24, PAPER, Paint.Align.CENTER);
        int preview = previewTactic(selectedCard);
        label(c, preview >= 0 ? TACTICS[preview] : "菜单查看阵谱", 212, 686, 21,
                preview >= 0 ? GOLD : MUTED, Paint.Align.LEFT);
        if (wallTime > 0) drawBuff(c, "盾", 403, wallTime, GOLD);
        if (fortTime > 0) drawBuff(c, "愈", 495, fortTime, 0xff69c4ad);
        if (assaultTime > 0) drawBuff(c, "攻", 587, assaultTime, 0xffff856e);
    }

    private void drawBuff(Canvas c, String glyph, int x, float time, int color) {
        label(c, glyph, x, 685, 20, color, Paint.Align.LEFT);
        box(c, x + 25, 675, 48, 5, 0xff4e595a);
        box(c, x + 25, 675, time * 4.8f, 5, color);
    }


    // ------------------------------------------------------------
    // 两行分别放三个技能、四个强化与说明入口。缺资源时仍可聚焦查看原因。
    private void moveTileFocus(int dx, int dy) {
        boolean top = panelFocus < T_RATE;
        if (dy > 0 && top) panelFocus = panelFocus == T_HASTE ? T_HELP : panelFocus + T_RATE;
        if (dy < 0 && !top) panelFocus = panelFocus == T_HELP ? T_HASTE : Math.min(1, panelFocus - T_RATE);
        if (dx != 0) panelFocus = clamp(panelFocus + dx, top ? T_FIRE : T_RATE, top ? T_HASTE : T_HELP);
    }

    private void frame(Canvas c, int x, int y) {
        box(c, 0, 0, W, H, 0x99111b1e);
        box(c, x, y, W - x*2, H - y*2, SURFACE);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2);
        p.setColor(0xff816f51);
        c.drawRect(x + 9, y + 9, W - x - 9, H - y - 9, p);
        p.setStyle(Paint.Style.FILL);
        p.setStrokeWidth(1);
    }

    private void tile(Canvas c, int x, int y, int w, int h, boolean focus, boolean enabled) {
        if (focus) {
            box(c, x-5, y-5, w+10, h+10, GOLD);
            box(c, x-2, y-2, w+4, h+4, SURFACE);
        }
        box(c, x, y, w, h, enabled ? (focus ? RED : TILE) : 0xff19282b);
    }

    private void drawScrolls(Canvas c) {
        frame(c, 106, 62);
        label(c, "兵 法 三 选 一", 640, 143, 42, PAPER, Paint.Align.CENTER);
        label(c, scrollPreview, 640, 190, 25, GOLD, Paint.Align.CENTER);
        for (int i = 0; i < SCROLL_NAMES.length; i++) {
            boolean focus = scrollFocus == i;
            int x = 310 + 330 * i, y = focus ? 220 : 236;
            int paper = focus ? 0xffebdec0 : TILE;
            int ink = focus ? BLACK : PAPER;
            int edge = focus ? GOLD : 0xff88795f;
            box(c, x - 141, y, 282, 258, paper);
            for (int rod = 0; rod < 2; rod++) {
                int top = y + rod * 246;
                box(c, x - 156, top, 312, 12, edge);
                box(c, x - 148, top + 2, 296, 8, focus ? 0xff81502f : BLACK);
            }
            if (focus && brush != null) image(c, brush, x - 110, y + 35, 220, 74);
            label(c, SCROLL_NAMES[i], x, y + 87, 43, focus && brush != null ? PAPER : ink, Paint.Align.CENTER);
            label(c, SCROLL_EFFECTS[i], x, y + 149, 27, ink, Paint.Align.CENTER);
            box(c, x - 105, y + 173, 210, 1, edge);
            label(c, SCROLL_TIPS[i], x, y + 215, 22, focus ? RED : MUTED, Paint.Align.CENTER);
        }
        label(c, level % 2 == 0 && !(campaign && level == 6) ? "本关与下关生效，重试保留。可与永久强化叠加。" : "仅本关生效，重试保留。可与永久强化叠加。",
                640, 550, 23, MUTED, Paint.Align.CENTER);
        label(c, campaign ? "← → 选卷      OK 领卷出战      返回 山河图" : "← → 选卷      OK 领卷出战      返回 主菜单", 640, 608, 25, PAPER, Paint.Align.CENTER);
    }

    private void drawPanel(Canvas c) {
        if (panelPage == PAGE_PAUSE) {
            frame(c, 348, 82);
            label(c, "暂  战", 640, 166, 46, PAPER, Paint.Align.CENTER);
            label(c, stageLabel, 640, 210, 24, GOLD, Paint.Align.CENTER);
            for (int i = 0; i < 4; i++) {
                int y = 244 + i * 77;
                tile(c, 409, y, 462, 60, i == pauseFocus, true);
                label(c, campaign && i == 3 ? "返回山河图" : PAUSE_OPTIONS[i], 640, y+40, 27, PAPER, Paint.Align.CENTER);
                if (i == 2) label(c, lite ? "精简" : "标准", 844, y+39, 22, GOLD, Paint.Align.RIGHT);
            }
            label(c, scrollStatus, 640, 562, 22, GOLD, Paint.Align.CENTER);
            label(c, "↑ ↓ 选择     OK 确认     返回 继续", 640, 604, 21, MUTED, Paint.Align.CENTER);
            return;
        }
        frame(c, 165, 75);
        box(c, 208, 116, 7, 38, RED);
        String heading = panelPage == PAGE_MAIN ? "战术军令" : panelPage == PAGE_LIB ? "字库强化" : "六阵兵谱";
        label(c, heading, 232, 149, 38, PAPER, Paint.Align.LEFT);
        label(c, stageLabel, 430, 146, 22, MUTED, Paint.Align.LEFT);
        label(c, inkText, 908, 146, 24, GOLD, Paint.Align.RIGHT);
        label(c, shardText, 1070, 146, 24, GOLD, Paint.Align.RIGHT);
        box(c, 210, 177, 860, 1, 0xff806b4a);
        if (panelPage == PAGE_HELP) {
            for (int i = 0; i < RECIPES.length; i++) {
                int y = 220 + i * 45;
                label(c, RECIPES[i], 215, y, 23, GOLD, Paint.Align.LEFT);
                label(c, TACTICS[i], 382, y, 24, PAPER, Paint.Align.LEFT);
                label(c, BENEFITS[i], 570, y, 22, MUTED, Paint.Align.LEFT);
            }
            label(c, "连续召唤三字成阵，成阵后重新计数。同类效果刷新，减伤取最高。", 210, 502, 22, PAPER, Paint.Align.LEFT);
            label(c, "盾克骑 · 骑克弓 · 弓克盾     连克加快蓄力，满时按 ↑ 泼墨破阵", 210, 545, 22, GOLD, Paint.Align.LEFT);
        } else if (panelPage == PAGE_LIB) {
            for (int i = 0; i < LIB_ROW.length; i++) {
                int y = 202 + i * 86;
                tile(c, 210, y, 860, 68, i == libFocus, isLibEnabled(i));
                label(c, LIB_ROW[i], 244, y+45, 29, PAPER, Paint.Align.LEFT);
                label(c, LIB_INFO[i], 413, y+43, 23, MUTED, Paint.Align.LEFT);
                label(c, unlocked(i) ? "已解锁" : libPrice, 1035, y+43, 23, GOLD, Paint.Align.RIGHT);
            }
        } else {
            for (int i = 0; i < TILE_TITLE.length; i++) {
                boolean skill = i <= T_HASTE;
                int x = skill ? 210 + 294*i : 210 + 220*(i-T_RATE);
                int y = skill ? 210 : 377;
                boolean enabled = isTileEnabled(i);
                tile(c, x, y, skill ? 272 : 200, skill ? 139 : 104, i == panelFocus, enabled);
                int color = enabled ? PAPER : MUTED;
                label(c, TILE_TITLE[i], x+20, y+(skill ? 69 : 43), skill ? 53 : 26, color, Paint.Align.LEFT);
                if (skill) label(c, EFFECT[i], x+20, y+113, 22, color, Paint.Align.LEFT);
                label(c, tileStatus[i], x+(skill ? 252 : 20), y+(skill ? 57 : 82),
                        skill ? 24 : 20, i == panelFocus ? PAPER : GOLD, skill ? Paint.Align.RIGHT : Paint.Align.LEFT);
            }
            label(c, scrollStatus, 210, 536, 22, GOLD, Paint.Align.LEFT);
            label(c, nightBattle() ? "夺墨时，蓄满按 ↑ 打断" : "打开军令时战斗暂停", 1070, 536, 21, MUTED, Paint.Align.RIGHT);
        }
        box(c, 210, 561, 860, 1, 0xff806b4a);
        label(c, panelPage == PAGE_HELP ? "OK 返回军令" : "方向键 选择      OK 确认", 210, 605, 22, MUTED, Paint.Align.LEFT);
        label(c, panelPage == PAGE_MAIN ? "菜单 / 返回  继续战斗" : "菜单 / 返回  战术军令", 1070, 605, 22, GOLD, Paint.Align.RIGHT);
    }

    private void drawResult(Canvas c) {
        boolean won = state == STATE_VICTORY;
        frame(c, 255, 144);
        label(c, levelText, 640, 221, 25, MUTED, Paint.Align.CENTER);
        if (brush != null) image(c, brush, 481, 248, 318, 85);
        label(c, won ? RESULT_VICTORY : RESULT_DEFEAT, 640, 307, 48, PAPER, Paint.Align.CENTER);
        label(c, summary, 640, 383, 24, GOLD, Paint.Align.CENTER);
        box(c, 334, 414, 612, 1, 0xff806b4a);
        String action = level == 99 ? "全军凯旋    OK 返回主菜单" : nightBattle() ? RESULT_NEXT : "OK 选取兵法";
        if (campaign) action = level == MozhanChapter.COUNT ? "江南平定    OK 查看山河" : "OK 查看下一战";
        label(c, won ? action : RESULT_RETRY, 640, 471, 30, PAPER, Paint.Align.CENTER);
        label(c, campaign ? "返回 / 菜单键  回到山河图" : RESULT_BACK, 640, 521, 22, MUTED, Paint.Align.CENTER);
    }

    // 文本缓存 / 存档
    // ------------------------------------------------------------

    private void refreshCardLabels() {
        cardLabels[0] = unlocked(0) ? "坚盾 30" : "盾 30";
        cardLabels[1] = unlocked(1) ? "强弓 25" : "弓 25";
        cardLabels[2] = unlocked(3) ? "骁骑 40" : "骑 40";
        cardLabels[3] = unlocked(2) ? "良医 35" : "医 35";
    }

    private void refreshPanelTexts() {
        stageLabel = levelText + "    /    第 " + (wave + 1) + " 波";
        for (int i = 0; i <= T_HASTE; i++) {
            int seconds = (int) Math.ceil(skillCd[i]);
            tileStatus[i] = seconds > 0 ? "冷却 " + seconds + " 秒" : ink >= PRICE[i]
                    ? PRICE[i] + " 墨" : "差 " + (PRICE[i] - (int) ink) + " 墨";
        }
        for (int i = T_RATE; i <= T_MAX; i++) {
            int lv = i == T_RATE ? rateLevel : maxLevel;
            tileStatus[i] = lv >= 10 ? "已满级" : lv + " 级 · "
                    + (shards < PRICE[i] ? "差 " + (PRICE[i] - shards) : PRICE[i]) + " 字片";
        }
        tileStatus[T_LIB] = "解锁强化兵种";
        tileStatus[T_HELP] = "阵法与克制";
        libPrice = shards < 30 ? "差 " + (30 - shards) + " 字片" : "30 字片";
    }

    private void refreshMenuTexts() {
        for (int d = 0; d < 3; d++) {
            chapterLabels[d] = chapterCleared[d] + "/6 平定";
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
        if (campaign) levelText = MozhanChapter.at(level).name;
        waveText = "波次 " + (wave + 1) + "/3    出兵 " + waveSpawned + "/" + waveTotal;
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
            lastShards = shards;
        }
        if (score != lastScore) {
            scoreText = "分 " + score;
            lastScore = score;
        }
        if (level != lastLevel) {
            levelText = "第 " + level + " 关";
            if (campaign) levelText = MozhanChapter.at(level).name;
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
            bannerText = wavePrepTimer <= 1.5f ? generalBanner() : BANNER_BOSS;
        } else {
            bannerText = wavePrepTimer > 1f ? BANNER_NEXT_2 : BANNER_NEXT_1;
        }
    }

    private void saveProgress() {
        for (int d = 0; d < 3; d++) {
            ctx.savePut(CONT_KEYS[d], Integer.toString(continueLevel[d]));
            ctx.savePut(LVL_KEYS[d], Integer.toString(bestLevel[d]));
            ctx.savePut("chapter_clear_" + d, Integer.toString(chapterCleared[d]));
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
