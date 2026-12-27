package tv.wanban.apps.embertrain;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import java.util.Random;

import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;

/**
 * 玩伴 TV · 余烬列车
 * 按 v2 UI 设计稿实现：顶部降温倒计时、左侧物资竖列（危险阈值常驻）、
 * 右上车厢日志、右下设备与作用同行；独立火光/废土配色，不沿用大厅配色。
 * 交互：上下选择，OK 确认；事件 A/B 上下排列；返回键由宿主弹暂停。
 */
public final class EmberTrainApp implements GameApp {

    private static final String ACT_UP = "move.up";
    private static final String ACT_DOWN = "move.down";
    private static final String ACT_CONFIRM = "confirm";

    // 配色（与 FigCraft v2 设计稿一致）
    private static final int BG = 0xFF0B0A09;
    private static final int PANEL = 0xFF161310;
    private static final int CARD = 0xFF1F1A15;
    private static final int FOCUS_BG = 0xFF2A221A;
    private static final int DANGER_BG = 0xFF2B1A18;
    private static final int DIVIDER = 0xFF3A2E23;
    private static final int MARK = 0xFF4A3B2C;
    private static final int TEXT = 0xFFF5EDE0;
    private static final int TEXT_SUB = 0xFFC2B5A3;
    private static final int TEXT_MUTED = 0xFF8A7C6B;
    private static final int TEXT_DIM = 0xFF5C5247;
    private static final int FLARE = 0xFFFF8A3D;
    private static final int FLARE_LIGHT = 0xFFFFB35C;
    private static final int DANGER = 0xFFE5484D;
    private static final int GOOD = 0xFF7BD89B;
    private static final int SCRIM = 0xB80B0A09;

    // 画布坐标（设计稿 1920×1080 × 2/3 = 1280×720）
    private static final int SAFE_X = 64;
    private static final int BAR_Y = 36;
    private static final int BAR_H = 80;
    private static final int MAIN_Y = 132;
    private static final int RES_X = 64;
    private static final int RES_W = 280;
    private static final int RES_STEP = 77;
    private static final int RES_H = 69;
    private static final int MAIN_X = 368;
    private static final int MAIN_W = 848;
    private static final int FAC_STEP = 77;
    private static final int FAC_H = 69;
    private static final float DAY_SECONDS = 5f;

    private static final String[] FACILITY_NAMES = {
            "火炉", "探索站台", "卧铺车厢", "修理台", "信号塔"
    };
    private static final String[] FACILITY_ACTIONS = {
            "添燃料", "探索", "收留（每 2 天多耗 1 食物）", "修理", "修复信号 · 发车"
    };
    private static final String[] FACILITY_EFFECTS = {
            "燃料 -1  ·  温度 +2  ·  分数 +1",
            "燃料 -1 食物 -1  ·  触发 A/B 事件",
            "食物 -2  ·  乘员 +1  ·  分数 +2",
            "零件 -1 燃料 -1  ·  分数 +5",
            "零件 -2  ·  定位下一站  ·  胜利结算"
    };

    private static final String[] RESOURCE_NAMES = {
            "燃料", "食物", "零件", "乘员", "温度", "分数"
    };
    private static final String[] RESOURCE_LIMITS = {
            "危险 ≤ 2", "危险 ≤ 2", "危险 ≤ 1", "每2天耗 2 食物", "危险 ≤ 3", ""
    };
    private static final int[] DANGER_THRESHOLDS = {2, 2, 1, -1, 3, -1};

    private static final String START_LOG = "你在黑暗中醒来。火炉快熄了。";

    private static final class EventSpec {
        final String title;
        final String story;
        final String aLabel;
        final String aEffect;
        final String bLabel;
        final String bEffect;
        // 顺序：燃料、食物、零件、乘员、温度、分数
        final int[] aDelta;
        final int[] bDelta;

        EventSpec(String title, String story,
                  String aLabel, String aEffect, int[] aDelta,
                  String bLabel, String bEffect, int[] bDelta) {
            this.title = title;
            this.story = story;
            this.aLabel = aLabel;
            this.aEffect = aEffect;
            this.aDelta = aDelta;
            this.bLabel = bLabel;
            this.bEffect = bEffect;
            this.bDelta = bDelta;
        }
    }

    private static final EventSpec[] EVENTS = new EventSpec[]{
            new EventSpec("废弃站台", "废弃站台传来金属摩擦声。\n风雪深处，似乎还有未熄的灯。",
                    "搜刮零件", "零件 +2 · 燃料 -1 · 分数 +3", new int[]{ -1, 0, 2, 0, 0, 3 },
                    "翻找食物", "食物 +3 · 温度 -1 · 分数 +2", new int[]{ 0, 3, 0, 0, -1, 2 }),
            new EventSpec("信号应答", "信号塔捕捉到微弱应答。\n电波里夹着断续的求救声。",
                    "补充燃料", "燃料 +2 · 食物 -1 · 分数 +2", new int[]{ 2, -1, 0, 0, 0, 2 },
                    "检修火炉", "温度 +2 · 零件 -1 · 分数 +1", new int[]{ 0, 0, -1, 0, 2, 1 }),
            new EventSpec("雪地人影", "雪地里有人影靠近。\n他怀里抱着一个空水壶。",
                    "收留乘员", "乘员 +1 · 食物 -2 · 分数 +4", new int[]{ 0, -2, 0, 1, 0, 4 },
                    "交换物资", "分数 +6 · 温度 -2", new int[]{ 0, 0, 0, 0, -2, 6 }),
            new EventSpec("塌方隧道", "隧道口塌了一半，铁轨还在冒烟。\n绕行要多烧一份燃料。",
                    "强行清障", "零件 +2 · 温度 -1 · 分数 +3", new int[]{ 0, 0, 2, 0, -1, 3 },
                    "绕行旧道", "燃料 -1 · 分数 +2", new int[]{ -1, 0, 0, 0, 0, 2 }),
            new EventSpec("旧货车厢", "翻倒的货车厢半埋在雪里。\n车门被冻得死紧。",
                    "拆取部件", "零件 +2 · 食物 -1 · 分数 +3", new int[]{ 0, -1, 2, 0, 0, 3 },
                    "搜寻补给", "食物 +3 · 燃料 -1 · 分数 +2", new int[]{ -1, 3, 0, 0, 0, 2 }),
            new EventSpec("冰封水箱", "站台水箱结了厚冰。\n凿开能取水，引火要烧燃料。",
                    "凿冰取水", "食物 +2 · 温度 -1 · 分数 +2", new int[]{ 0, 2, 0, 0, -1, 2 },
                    "引火融冰", "燃料 -1 · 温度 +1 · 分数 +2", new int[]{ -1, 0, 0, 0, 1, 2 }),
            new EventSpec("流浪乐手", "有人抱着旧手风琴站在风里。\n他说能帮列车修好线路。",
                    "邀请上车", "乘员 +1 · 食物 -2 · 分数 +4", new int[]{ 0, -2, 0, 1, 0, 4 },
                    "换取情报", "分数 +6 · 燃料 -1", new int[]{ -1, 0, 0, 0, 0, 6 }),
            new EventSpec("铁轨分岔", "前方铁轨分成两条。\n旧线有零件，主线更省时间。",
                    "走旧线", "零件 +1 · 温度 -1 · 分数 +4", new int[]{ 0, 0, 1, 0, -1, 4 },
                    "走主线", "燃料 -1 食物 -1 · 分数 +5", new int[]{ -1, -1, 0, 0, 0, 5 }),
            new EventSpec("电台残片", "雪堆里露出半截电台。\n拆了能换零件，修好能暖车厢。",
                    "拆解零件", "零件 +3 · 分数 +2", new int[]{ 0, 0, 3, 0, 0, 2 },
                    "修复电台", "燃料 -1 · 温度 +2 · 分数 +3", new int[]{ -1, 0, 0, 0, 2, 3 })
    };

    private final AppContext ctx;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tmpRect = new RectF();
    private final Random rng = new Random();
    private final int[] recentEvents = { -1, -1, -1 };

    // 游戏状态
    private int fuel;
    private int food;
    private int parts;
    private int crew;
    private int warmth;
    private int score;
    private int day;
    private int best;

    private int focus;
    private int phase; // 0 点火 1 探索 2 收留 3 修车 4 信号 → 胜利
    private int eventType;
    private int eventChoice;
    private boolean eventActive;
    private boolean gameOver;
    private boolean victory;
    private boolean pendingConfirm;
    private boolean exploredOnce;
    private boolean repairedOnce;
    private int victoryBonus;

    private float tick;
    private long lastFrame;
    private int lastTimerSecond = -1;

    // 缓存文本，避免 draw 内拼接
    private final String[] resValues = new String[6];
    private final String[] resLimits = new String[6];
    private final boolean[] resDanger = new boolean[6];
    private final String[] facilityStates = new String[5];
    private final boolean[] facilityDanger = new boolean[5];
    private String dayText = "";
    private String timerText = "00:05";
    private String bestText = "";
    private String scoreText = "";
    private String logText = START_LOG;
    private String hintText = "";
    private String eventStory = "";
    private String eventTitle = "";
    private String eventCost = "";
    private String optionALabel = "";
    private String optionAEffect = "";
    private String optionBLabel = "";
    private String optionBEffect = "";
    private String endReason = "";

    public EmberTrainApp(AppContext ctx) {
        this.ctx = ctx;
        stroke.setStyle(Paint.Style.STROKE);
        text.setStyle(Paint.Style.FILL);
        text.setTextAlign(Paint.Align.LEFT);
    }

    @Override
    public void start(long now) {
        best = ctx.bestScore();
        resetGame();
        lastFrame = now;
    }

    private void resetGame() {
        fuel = 8;
        food = 10;
        parts = 3;
        crew = 1;
        warmth = 6;
        score = 0;
        day = 1;

        focus = 0;
        phase = 0;
        eventType = 0;
        eventChoice = 0;
        eventActive = false;
        gameOver = false;
        victory = false;
        pendingConfirm = false;
        exploredOnce = false;
        repairedOnce = false;
        victoryBonus = 0;
        recentEvents[0] = -1;
        recentEvents[1] = -1;
        recentEvents[2] = -1;

        tick = 0f;
        lastTimerSecond = -1;
        logText = START_LOG;
        hintText = "火炉快熄了：焦点已在火炉，按 OK 添燃料。";
        refreshText();
    }

    @Override
    public void draw(Canvas c, long now) {
        float dt = Math.min(0.05f, Math.max(0f, (now - lastFrame) / 1000f));
        lastFrame = now;

        update(dt);
        render(c);
    }

    private void update(float dt) {
        if (pendingConfirm) {
            pendingConfirm = false;
            handleConfirm();
        }
        if (gameOver) {
            updateTimer();
            return;
        }

        tick += dt;
        if (tick >= DAY_SECONDS) {
            tick -= DAY_SECONDS;
            day++;
            warmth--;
            consumeFood();
            checkGameOver();
            refreshText();
        }
        updateTimer();
    }

    private void updateTimer() {
        int sec = gameOver ? 0 : (int) Math.ceil(DAY_SECONDS - tick);
        if (sec != lastTimerSecond) {
            lastTimerSecond = sec;
            timerText = "00:0" + Math.max(0, Math.min(9, sec));
        }
    }

    private void consumeFood() {
        if (day % 2 != 0) {
            return;
        }
        int need = Math.max(1, crew / 2);
        if (food >= need) {
            food -= need;
            logText = "第 " + day + " 天：乘员消耗食物 " + need + "。";
        } else {
            food = 0;
            warmth--;
            logText = "食物耗尽，乘员挨饿，温度 -1。";
        }
    }

    private void handleConfirm() {
        if (gameOver) {
            resetGame();
            return;
        }
        if (eventActive) {
            resolveEvent();
            return;
        }

        String reason = facilityIssue(focus);
        if (reason != null) {
            logText = reason + "，无法执行。";
            refreshText();
            return;
        }

        switch (focus) {
            case 0:
                fuel--;
                warmth = Math.min(10, warmth + 2);
                score += 1;
                logText = "你添了燃料，火炉更旺。";
                checkPhase();
                break;

            case 1:
                fuel--;
                food--;
                triggerExplore();
                return;

            case 2:
                food -= 2;
                crew = Math.min(6, crew + 1);
                score += 2;
                logText = "新的乘员加入，车厢多了一盏灯。";
                checkPhase();
                break;

            case 3:
                parts--;
                fuel--;
                score += 5;
                repairedOnce = true;
                logText = "修理台完成检修，列车稳了下来。";
                checkPhase();
                break;

            case 4:
                parts -= 2;
                score += 10;
                victoryBonus = warmth * 3 + crew * 3;
                score += victoryBonus;
                logText = "信号塔亮起，余烬列车驶向下一站。";
                endReason = "胜利加成 +" + victoryBonus + "（剩余温度 " + warmth + " · 乘员 " + crew + "）";
                gameOver = true;
                victory = true;
                ctx.submitScore(score);
                best = ctx.bestScore();
                break;

            default:
                break;
        }

        checkGameOver();
        refreshText();
    }

    private void triggerExplore() {
        eventActive = true;
        eventType = pickEvent();
        eventChoice = 0;
        EventSpec e = EVENTS[eventType];
        eventTitle = e.title;
        eventStory = e.story;
        optionALabel = e.aLabel;
        optionAEffect = e.aEffect;
        optionBLabel = e.bLabel;
        optionBEffect = e.bEffect;
        eventCost = "已消耗 燃料 1 · 食物 1";
        logText = "探索队出发，走入风雪。";
        refreshText();
    }

    private int pickEvent() {
        int candidate = rng.nextInt(EVENTS.length);
        for (int tries = 0; tries < 12; tries++) {
            boolean recent = false;
            for (int r : recentEvents) {
                if (r == candidate) {
                    recent = true;
                    break;
                }
            }
            if (!recent) {
                break;
            }
            candidate = rng.nextInt(EVENTS.length);
        }
        recentEvents[2] = recentEvents[1];
        recentEvents[1] = recentEvents[0];
        recentEvents[0] = candidate;
        return candidate;
    }

    private void resolveEvent() {
        EventSpec e = EVENTS[eventType];
        int[] delta = eventChoice == 0 ? e.aDelta : e.bDelta;
        applyDelta(delta);
        logText = "探索结束：" + (eventChoice == 0 ? e.aLabel : e.bLabel) + "。";
        exploredOnce = true;
        eventActive = false;
        checkPhase();
        checkGameOver();
        refreshText();
    }

    private void applyDelta(int[] d) {
        fuel = clamp(fuel + d[0], 0, 99);
        food = clamp(food + d[1], 0, 99);
        parts = clamp(parts + d[2], 0, 99);
        crew = clamp(crew + d[3], 1, 6);
        warmth = clamp(warmth + d[4], 0, 10);
        score = Math.max(0, score + d[5]);
    }

    private static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    private void checkPhase() {
        if (phase == 0 && warmth >= 8) {
            phase = 1;
            focus = 1;
            hintText = "火炉稳住了。站台外传来风声，去探索一次。";
        } else if (phase == 1 && exploredOnce) {
            phase = 2;
            focus = 2;
            hintText = "幸存者在等一位守夜人。收留乘员到 4 人。";
        } else if (phase == 2 && crew >= 4) {
            phase = 3;
            focus = 3;
            hintText = "乘员多了，修理台解锁。留意温度与零件。";
        } else if (phase == 3 && repairedOnce) {
            phase = 4;
            focus = 4;
            hintText = "列车修好了。修复信号塔，就能发车。";
        }
    }

    private void checkGameOver() {
        if (warmth <= 0 && !gameOver) {
            warmth = 0;
            gameOver = true;
            victory = false;
            endReason = "温度归零，未能等到发车";
            ctx.submitScore(score);
            best = ctx.bestScore();
        }
    }

    private boolean isFacilityUnlocked(int index) {
        return index == 0
                || (index == 1 && phase >= 1)
                || (index == 2 && phase >= 2)
                || (index == 3 && phase >= 3)
                || (index == 4 && phase >= 4);
    }

    /** 返回不可执行原因；可执行返回 null。 */
    private String facilityIssue(int index) {
        if (!isFacilityUnlocked(index)) {
            return "未解锁";
        }
        switch (index) {
            case 0:
                return fuel < 1 ? "燃料不足" : null;
            case 1:
                if (fuel < 1) return "燃料不足";
                return food < 1 ? "食物不足" : null;
            case 2:
                if (food < 2) return "食物不足";
                return crew >= 6 ? "乘员已满" : null;
            case 3:
                if (parts < 1) return "零件不足";
                return fuel < 1 ? "燃料不足" : null;
            case 4:
                return parts < 2 ? "零件不足" : null;
            default:
                return "未解锁";
        }
    }

    private void moveFocus(int dir) {
        int len = FACILITY_NAMES.length;
        for (int i = 0; i < len; i++) {
            focus = (focus + dir + len) % len;
            if (isFacilityUnlocked(focus)) {
                return;
            }
        }
    }

    private void refreshText() {
        dayText = "第 " + day + " 天 · " + (victory ? "发车" : "永夜");
        scoreText = String.valueOf(score);
        bestText = "最高 " + Math.max(best, score);

        resValues[0] = String.valueOf(fuel);
        resValues[1] = String.valueOf(food);
        resValues[2] = String.valueOf(parts);
        resValues[3] = crew + " / 6";
        resValues[4] = warmth + " / 10";
        resValues[5] = String.valueOf(score);

        resLimits[0] = RESOURCE_LIMITS[0];
        resLimits[1] = RESOURCE_LIMITS[1];
        resLimits[2] = RESOURCE_LIMITS[2];
        resLimits[3] = "每2天耗 " + Math.max(1, crew / 2) + " 食物";
        resLimits[4] = RESOURCE_LIMITS[4];
        resLimits[5] = "最高 " + Math.max(best, score);

        resDanger[0] = fuel <= DANGER_THRESHOLDS[0];
        resDanger[1] = food <= DANGER_THRESHOLDS[1];
        resDanger[2] = parts <= DANGER_THRESHOLDS[2];
        resDanger[3] = false;
        resDanger[4] = warmth <= DANGER_THRESHOLDS[4];
        resDanger[5] = false;

        for (int i = 0; i < facilityStates.length; i++) {
            String issue = facilityIssue(i);
            facilityStates[i] = issue == null ? "可执行" : issue;
            facilityDanger[i] = issue != null && !"未解锁".equals(issue);
        }

        if (gameOver) {
            return;
        }
        if (eventActive) {
            hintText = "事件不可取消 · 焦点只在 A/B 之间，设施列表暂时退出";
            return;
        }
        // 情境提示：不锁死路线，只在危险时点出取舍
        if (warmth <= 3) {
            hintText = "温度告急：先添柴，还是趁零件够先修车？";
        } else if (fuel <= 2) {
            hintText = "燃料告急：添柴保温度，还是探索找补给？";
        } else if (food <= 2) {
            hintText = "食物告急：先补粮，再决定要不要收留乘员。";
        } else if (phase == 2 && crew < 4) {
            hintText = "还差 " + (4 - crew) + " 名乘员解锁修理台，收留会多耗食物。";
        } else if (phase == 4) {
            hintText = "零件够就修复信号塔，发车即可结算。";
        } else if (hintText.isEmpty()) {
            hintText = "上下选择设施，按 OK 执行。";
        }
    }

    // ---------------- 绘制 ----------------

    private void render(Canvas c) {
        c.drawColor(BG);
        if (gameOver) {
            drawTimeBar(c, true);
            c.drawColor(SCRIM);
            drawEndModal(c);
            return;
        }

        drawTimeBar(c, false);
        drawResources(c);
        if (eventActive) {
            drawEventMain(c);
        } else {
            drawNormalMain(c);
        }
    }

    private void drawTimeBar(Canvas c, boolean dimmed) {
        fillRound(c, SAFE_X, BAR_Y, 1152, BAR_H, 12, PANEL);

        int subText = dimmed ? TEXT_DIM : TEXT_MUTED;
        int flare = dimmed ? TEXT_MUTED : FLARE_LIGHT;

        drawText(c, "余烬列车", SAFE_X + 21, BAR_Y + 34, 24, flare);
        drawText(c, dayText, SAFE_X + 21, BAR_Y + 64, 16, subText);

        fillRect(c, SAFE_X + 373, BAR_Y + 16, 1, 48, DIVIDER);

        if (dimmed) {
            drawText(c, "倒计时已停止", SAFE_X + 403, BAR_Y + 48, 19, subText);
        } else {
            drawText(c, "距下次降温", SAFE_X + 403, BAR_Y + 27, 16, subText);
            drawText(c, timerText, SAFE_X + 403, BAR_Y + 63, 32, warmth <= 3 ? DANGER : FLARE);

            float barX = SAFE_X + 560;
            float barW = 373f;
            fillRound(c, barX, BAR_Y + 29, barW, 13, 7, 0xFF2A221A);
            float ratio = Math.max(0f, Math.min(1f, (DAY_SECONDS - tick) / DAY_SECONDS));
            if (ratio > 0.01f) {
                fillRound(c, barX, BAR_Y + 29, barW * ratio, 13, 7, warmth <= 3 ? DANGER : FLARE);
            }
            drawText(c, "每过一天 温度 -1 · 归零则列车沉寂", barX, BAR_Y + 59, 16, subText);
        }
        drawTextRight(c, bestText, SAFE_X + 1120, BAR_Y + 43, 16, subText);
    }

    private void drawResources(Canvas c) {
        drawText(c, "物资", RES_X + 5, MAIN_Y + 16, 19, TEXT_SUB);

        for (int i = 0; i < RESOURCE_NAMES.length; i++) {
            float y = MAIN_Y + 35 + i * RES_STEP;
            boolean danger = resDanger[i];
            fillRound(c, RES_X, y, RES_W, RES_H, 12, danger ? DANGER_BG : PANEL);
            fillRect(c, RES_X, y + 11, 4, 48, danger ? DANGER : MARK);

            drawText(c, RESOURCE_NAMES[i], RES_X + 16, y + 21, 19, TEXT_SUB);
            drawText(c, resValues[i], RES_X + 16, y + 53, 29, danger ? DANGER : TEXT);
            if (danger) {
                drawText(c, "危险", RES_X + 155, y + 21, 16, DANGER);
            }
            if (!resLimits[i].isEmpty()) {
                drawText(c, resLimits[i], RES_X + 155, y + 52, 16, TEXT_MUTED);
            }
        }
    }

    private void drawNormalMain(Canvas c) {
        // 右上车厢日志
        fillRound(c, MAIN_X, MAIN_Y, MAIN_W, 108, 12, CARD);
        drawText(c, "车厢日志", MAIN_X + 19, MAIN_Y + 22, 16, TEXT_MUTED);
        drawTextRight(c, "第 " + day + " 天 · 无名站台", MAIN_X + MAIN_W - 19, MAIN_Y + 22, 16, TEXT_MUTED);
        drawText(c, fit(logText, MAIN_W - 38, 24), MAIN_X + 19, MAIN_Y + 56, 24, TEXT);
        drawText(c, fit(hintText, MAIN_W - 38, 19), MAIN_X + 19, MAIN_Y + 90, 19, FLARE_LIGHT);

        drawText(c, "设施与动作", MAIN_X, MAIN_Y + 130, 19, TEXT_SUB);
        drawTextRight(c, "上下选择   ·   OK 执行   ·   返回暂停", MAIN_X + MAIN_W, MAIN_Y + 130, 16, TEXT_MUTED);

        for (int i = 0; i < FACILITY_NAMES.length; i++) {
            float y = MAIN_Y + 144 + i * FAC_STEP;
            boolean focused = i == focus;
            boolean locked = !isFacilityUnlocked(i);
            boolean bad = facilityDanger[i];

            if (focused) {
                strokeRound(c, MAIN_X - 2, y - 2, MAIN_W + 4, FAC_H + 4, 14, FLARE, 3);
                fillRound(c, MAIN_X, y, MAIN_W, FAC_H, 12, FOCUS_BG);
                fillRect(c, MAIN_X, y + 10, 5, 49, FLARE);
            } else {
                fillRound(c, MAIN_X, y, MAIN_W, FAC_H, 12, PANEL);
            }

            int nameColor = locked ? TEXT_DIM : (focused ? TEXT : (bad ? TEXT_MUTED : TEXT_SUB));
            int actColor = locked ? TEXT_DIM : (focused ? FLARE_LIGHT : (bad ? TEXT_MUTED : TEXT_SUB));
            int effColor = locked ? TEXT_DIM : (focused ? TEXT_SUB : TEXT_MUTED);
            int stateColor = locked ? TEXT_DIM : (bad ? DANGER : (focused ? TEXT_SUB : TEXT_MUTED));

            drawText(c, FACILITY_NAMES[i], MAIN_X + 21, y + 38, 24, nameColor);
            drawText(c, FACILITY_ACTIONS[i], MAIN_X + 253, y + 26, 19, actColor);
            drawText(c, FACILITY_EFFECTS[i], MAIN_X + 253, y + 53, 19, effColor);
            drawTextRight(c, facilityStates[i], MAIN_X + MAIN_W - 19, y + 38, 16, stateColor);
        }
    }

    private void drawEventMain(Canvas c) {
        // 右上车厢日志（保持同一位置）
        fillRound(c, MAIN_X, MAIN_Y, MAIN_W, 64, 12, CARD);
        drawText(c, "车厢日志", MAIN_X + 19, MAIN_Y + 20, 16, TEXT_MUTED);
        drawText(c, fit(logText, MAIN_W - 38, 20), MAIN_X + 19, MAIN_Y + 46, 20, TEXT);

        // 事件卡
        float evY = MAIN_Y + 78;
        fillRound(c, MAIN_X, evY, MAIN_W, 141, 12, CARD);
        drawText(c, "探索事件 · " + eventTitle, MAIN_X + 19, evY + 30, 19, FLARE_LIGHT);
        drawTextRight(c, eventCost, MAIN_X + MAIN_W - 19, evY + 30, 16, TEXT_MUTED);
        int breakAt = eventStory.indexOf('\n');
        drawText(c, breakAt >= 0 ? eventStory.substring(0, breakAt) : eventStory,
                MAIN_X + 19, evY + 74, 24, TEXT);
        if (breakAt >= 0) {
            drawText(c, eventStory.substring(breakAt + 1), MAIN_X + 19, evY + 109, 24, TEXT);
        }

        // A / B 上下排列
        drawEventOption(c, MAIN_Y + 232, 0, eventChoice == 0);
        drawEventOption(c, MAIN_Y + 325, 1, eventChoice == 1);

        fillRound(c, MAIN_X, MAIN_Y + 424, MAIN_W, 48, 8, PANEL);
        drawText(c, "上下切换选项   ·   OK 结算   ·   返回暂停", MAIN_X + 19, MAIN_Y + 451, 19, TEXT_MUTED);
        drawText(c, hintText, MAIN_X, MAIN_Y + 490, 16, TEXT_MUTED);
    }

    private void drawEventOption(Canvas c, float y, int index, boolean focused) {
        String key = index == 0 ? "A" : "B";
        String label = index == 0 ? optionALabel : optionBLabel;
        String effect = index == 0 ? optionAEffect : optionBEffect;

        if (focused) {
            strokeRound(c, MAIN_X - 2, y - 2, MAIN_W + 4, 87, 14, FLARE, 3);
            fillRound(c, MAIN_X, y, MAIN_W, 83, 12, FOCUS_BG);
            fillRect(c, MAIN_X, y + 10, 5, 63, FLARE);
            drawText(c, ">", MAIN_X + 19, y + 47, 27, FLARE_LIGHT);
        } else {
            fillRound(c, MAIN_X, y, MAIN_W, 83, 12, PANEL);
        }
        drawText(c, key, MAIN_X + 53, y + 45, 21, focused ? FLARE_LIGHT : TEXT_MUTED);
        drawText(c, label, MAIN_X + 107, y + 29, 24, focused ? TEXT : TEXT_SUB);
        drawText(c, effect, MAIN_X + 107, y + 60, 19, focused ? TEXT_SUB : TEXT_MUTED);
        if (focused) {
            drawTextRight(c, "已选中", MAIN_X + MAIN_W - 19, y + 45, 16, FLARE_LIGHT);
        }
    }

    private void drawEndModal(Canvas c) {
        float x = 216f;
        float y = 140f;
        float w = 848f;
        float h = 440f;
        fillRound(c, x, y, w, h, 16, CARD);
        strokeRound(c, x, y, w, h, 16, victory ? FLARE : DANGER, 2);

        drawText(c, victory ? "发车成功" : "火炉熄灭", x + 43, y + 54, 19, victory ? GOOD : DANGER);
        drawText(c, victory ? "列车重新出发" : "列车沉寂", x + 43, y + 112, 43, victory ? FLARE_LIGHT : DANGER);
        drawText(c, victory ? "信号塔亮起，余烬列车驶向下一站" : "永夜吞没了无名站台",
                x + 43, y + 170, 21, TEXT_SUB);
        fillRect(c, x + 43, y + 200, w - 86, 1, DIVIDER);

        drawText(c, "本局分数", x + 43, y + 236, 16, TEXT_MUTED);
        drawText(c, scoreText, x + 43, y + 281, 37, TEXT);
        drawText(c, "最高分", x + 296, y + 236, 16, TEXT_MUTED);
        drawText(c, String.valueOf(Math.max(best, score)), x + 296, y + 281, 37, TEXT_SUB);
        drawText(c, "存活天数", x + 549, y + 236, 16, TEXT_MUTED);
        drawText(c, day + " 天", x + 549, y + 281, 37, TEXT);

        fillRound(c, x + 43, y + 318, w - 86, 56, 12, victory ? PANEL : DANGER_BG);
        drawText(c, fit(endReason, w - 134, 19), x + 67, y + 350, 19, victory ? GOOD : DANGER);

        fillRound(c, x + 312, y + 396, 224, 64, 8, FLARE);
        strokeRound(c, x + 312, y + 396, 224, 64, 8, TEXT, 2);
        drawTextCenter(c, victory ? "按 OK 再来一局" : "按 OK 重开", x + w / 2, y + 434, 21, BG);
    }

    private void fillRound(Canvas c, float x, float y, float w, float h, float r, int color) {
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(color);
        tmpRect.set(x, y, x + w, y + h);
        c.drawRoundRect(tmpRect, r, r, fill);
    }

    private void strokeRound(Canvas c, float x, float y, float w, float h, float r, int color, float width) {
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setColor(color);
        stroke.setStrokeWidth(width);
        tmpRect.set(x, y, x + w, y + h);
        c.drawRoundRect(tmpRect, r, r, stroke);
    }

    private void fillRect(Canvas c, float x, float y, float w, float h, int color) {
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(color);
        c.drawRect(x, y, x + w, y + h, fill);
    }

    private void drawText(Canvas c, String s, float x, float y, float size, int color) {
        text.setTextAlign(Paint.Align.LEFT);
        text.setTextSize(size);
        text.setColor(color);
        c.drawText(s, x, y, text);
    }

    private void drawTextRight(Canvas c, String s, float x, float y, float size, int color) {
        text.setTextAlign(Paint.Align.RIGHT);
        text.setTextSize(size);
        text.setColor(color);
        c.drawText(s, x, y, text);
    }

    private void drawTextCenter(Canvas c, String s, float x, float y, float size, int color) {
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(size);
        text.setColor(color);
        c.drawText(s, x, y, text);
    }

    private String fit(String s, float maxWidth, float size) {
        text.setTextSize(size);
        if (text.measureText(s) <= maxWidth) {
            return s;
        }
        int end = s.length();
        while (end > 0 && text.measureText(s.substring(0, end) + "…") > maxWidth) {
            end--;
        }
        return s.substring(0, end) + "…";
    }

    @Override
    public boolean onKeyDown(String action, long now) {
        if (ACT_CONFIRM.equals(action)) {
            pendingConfirm = true;
            return true;
        }
        if (gameOver) {
            return false;
        }
        if (eventActive) {
            if (ACT_UP.equals(action) || ACT_DOWN.equals(action)) {
                eventChoice = 1 - eventChoice;
                return true;
            }
            return false;
        }
        if (ACT_UP.equals(action)) {
            moveFocus(-1);
            return true;
        }
        if (ACT_DOWN.equals(action)) {
            moveFocus(1);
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
        pendingConfirm = false;
    }

    @Override
    public void resume(long now) {
        lastFrame = now;
        pendingConfirm = false;
    }

    @Override
    public void stop() {
        pendingConfirm = false;
        ctx.submitScore(score);
    }
}
