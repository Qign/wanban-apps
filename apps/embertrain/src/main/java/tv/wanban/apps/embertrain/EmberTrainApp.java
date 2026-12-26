package tv.wanban.apps.embertrain;

import android.graphics.Canvas;
import android.graphics.Paint;

import java.util.Random;

import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.AppPalette;
import tv.wanban.sdk.GameApp;

/**
 * 玩伴 TV · 余烬列车 v0.2
 * 入口类只做生命周期适配。
 * 交互：上下选择，OK 确认；事件 A/B 上下排列，上下切换。
 */
public final class EmberTrainApp implements GameApp {

    private static final String ACT_UP = "move.up";
    private static final String ACT_DOWN = "move.down";
    private static final String ACT_CONFIRM = "confirm";

    private static final String START_LOG = "你在黑暗中醒来。火炉快熄了。";
    private static final String GAME_OVER_LOG = "火炉熄灭，列车沉寂。";
    private static final String LOCKED = "未解锁";
    private static final String UNLOCKED = "可执行";
    private static final String HINT = "上下选择，OK 确认，返回暂停";
    private static final String NO_EVENT_HINT = "选择设施，按 OK 执行。";

    private final AppContext ctx;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random rng = new Random(12345L);

    private final String[] facilityNames = {
            "火炉", "探索站台", "卧铺车厢", "修理台", "信号塔"
    };

    private final String[] facilityEffect = {
            "添燃料：燃料-1，温度+2",
            "探索：燃料-1 食物-1，触发事件",
            "收留：食物-2，乘员+1",
            "修理：零件-1 燃料-1，分数+5",
            "信号：零件-2，定位下一站"
    };

    private final String[] eventTexts = {
            "废弃站台传来金属摩擦声。",
            "信号塔捕捉到微弱应答。",
            "雪地里有人影靠近。"
    };

    private final String[] optionA = {
            "搜刮零件 零件+2 分数+3",
            "补充燃料 燃料+2 分数+2",
            "收留乘员 乘员+1 分数+4"
    };

    private final String[] optionB = {
            "翻找食物 食物+3 分数+2",
            "检修火炉 温度+2 分数+1",
            "交换物资 分数+6 温度-2"
    };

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
    private int phase; // 0 点火 1 探索 2 收留 3 修车 4 信号 5 出发
    private int eventType;
    private int eventChoice;
    private boolean eventActive;
    private boolean gameOver;
    private boolean pendingConfirm;
    private boolean exploredOnce;
    private boolean repairedOnce;
    private boolean signalFixed;

    private float tick;
    private long lastFrame;

    // 缓存文本，避免 draw 里拼接
    private String fuelText = "";
    private String foodText = "";
    private String partsText = "";
    private String crewText = "";
    private String warmthText = "";
    private String dayText = "";
    private String scoreText = "";
    private String bestText = "";
    private String logText = START_LOG;
    private String goalText = "";
    private String guideText = "";
    private String eventText = "";
    private String optionAText = "";
    private String optionBText = "";

    public EmberTrainApp(AppContext ctx) {
        this.ctx = ctx;
        this.paint.setTextAlign(Paint.Align.LEFT);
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
        pendingConfirm = false;
        exploredOnce = false;
        repairedOnce = false;
        signalFixed = false;

        tick = 0f;
        logText = START_LOG;
        eventText = "";
        optionAText = "";
        optionBText = "";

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
        if (gameOver) {
            if (pendingConfirm) {
                pendingConfirm = false;
                resetGame();
            }
            return;
        }

        if (pendingConfirm) {
            pendingConfirm = false;
            handleConfirm();
        }

        tick += dt;
        if (tick >= 5f) {
            tick -= 5f;
            day++;
            warmth--;
            checkGameOver();
            refreshText();
        }
    }

    private void handleConfirm() {
        if (eventActive) {
            resolveEvent();
            return;
        }

        if (!isFacilityUnlocked(focus)) {
            return;
        }

        switch (focus) {
            case 0:
                if (fuel >= 1) {
                    fuel--;
                    warmth = Math.min(10, warmth + 2);
                    score += 1;
                    logText = "你添了燃料，火炉更旺。";
                    checkPhase();
                } else {
                    logText = "燃料不足。";
                }
                break;

            case 1:
                if (fuel >= 1 && food >= 1) {
                    fuel--;
                    food--;
                    triggerExplore();
                    return;
                } else {
                    logText = "燃料或食物不足。";
                }
                break;

            case 2:
                if (food >= 2 && crew < 6) {
                    food -= 2;
                    crew++;
                    score += 2;
                    logText = "新的乘员加入。";
                    checkPhase();
                } else {
                    logText = "食物不足或乘员已满。";
                }
                break;

            case 3:
                if (parts >= 1 && fuel >= 1) {
                    parts--;
                    fuel--;
                    score += 5;
                    repairedOnce = true;
                    logText = "列车修复进度提升。";
                    checkPhase();
                } else {
                    logText = "零件或燃料不足。";
                }
                break;

            case 4:
                if (parts >= 2) {
                    parts -= 2;
                    score += 10;
                    signalFixed = true;
                    logText = "信号塔指向下一站。";
                    checkPhase();
                } else {
                    logText = "零件不足。";
                }
                break;

            default:
                break;
        }

        refreshText();
    }

    private void triggerExplore() {
        eventActive = true;
        eventType = rng.nextInt(3);
        eventChoice = 0;
        eventText = eventTexts[eventType];
        optionAText = optionA[eventType];
        optionBText = optionB[eventType];
        logText = "探索队出发。";
        refreshText();
    }

    private void resolveEvent() {
        int type = eventType;
        int choice = eventChoice;

        if (type == 0) {
            if (choice == 0) {
                parts += 2;
                score += 3;
                logText = "带回零件。";
            } else {
                food += 3;
                score += 2;
                logText = "带回食物。";
            }
        } else if (type == 1) {
            if (choice == 0) {
                fuel += 2;
                score += 2;
                logText = "补充了燃料。";
            } else {
                warmth = Math.min(10, warmth + 2);
                score += 1;
                logText = "火炉得到检修。";
            }
        } else {
            if (choice == 0) {
                crew++;
                score += 4;
                logText = "收留了新的乘员。";
            } else {
                score += 6;
                warmth = Math.max(0, warmth - 2);
                logText = "用体温换来了物资。";
            }
        }

        exploredOnce = true;
        eventActive = false;
        checkPhase();
        checkGameOver();
        refreshText();
    }

    private void checkPhase() {
        if (phase == 0 && warmth >= 8) {
            phase = 1;
            logText = "火炉稳定了。站台外传来风声。";
        } else if (phase == 1 && exploredOnce) {
            phase = 2;
            logText = "幸存者加入。卧铺车厢解锁。";
        } else if (phase == 2 && crew >= 4) {
            phase = 3;
            logText = "乘员多了。修理台解锁。";
        } else if (phase == 3 && repairedOnce) {
            phase = 4;
            logText = "列车修好了。信号塔解锁。";
        } else if (phase == 4 && signalFixed) {
            phase = 5;
            logText = "信号塔指向下一站。列车准备出发。";
        }
    }

    private void checkGameOver() {
        if (warmth <= 0 && !gameOver) {
            warmth = 0;
            gameOver = true;
            logText = GAME_OVER_LOG;
            ctx.submitScore(score);
            best = ctx.bestScore();
            refreshText();
        }
    }

    private boolean isFacilityUnlocked(int index) {
        switch (index) {
            case 0:
                return true;
            case 1:
                return phase >= 1;
            case 2:
                return phase >= 2;
            case 3:
                return phase >= 3;
            case 4:
                return phase >= 4;
            default:
                return false;
        }
    }

    private void moveFocus(int dir) {
        int len = facilityNames.length;
        for (int i = 0; i < len; i++) {
            focus = (focus + dir + len) % len;
            if (isFacilityUnlocked(focus)) {
                return;
            }
        }
    }

    private void refreshText() {
        fuelText = "燃料 " + fuel;
        foodText = "食物 " + food;
        partsText = "零件 " + parts;
        crewText = "乘员 " + crew;
        warmthText = "温度 " + warmth;
        dayText = "第 " + day + " 天";
        scoreText = "分数 " + score;
        bestText = "最高 " + best;

        if (gameOver) {
            goalText = "火炉熄灭";
            guideText = "按 OK 重开";
            return;
        }

        switch (phase) {
            case 0:
                goalText = "目标：添柴，让温度回到 8";
                guideText = "选中火炉，按 OK 添燃料。每次燃料-1，温度+2。";
                break;
            case 1:
                goalText = "目标：探索站台，找到幸存者";
                guideText = "选中探索站台，按 OK。会消耗燃料和食物，触发事件。";
                break;
            case 2:
                goalText = "目标：收留一名乘员";
                guideText = "选中卧铺车厢，按 OK。消耗食物2，乘员+1。";
                break;
            case 3:
                goalText = "目标：修理列车";
                guideText = "选中修理台，按 OK。消耗零件1燃料1，分数+5。";
                break;
            case 4:
                goalText = "目标：修复信号塔";
                guideText = "选中信号塔，按 OK。消耗零件2，定位下一站。";
                break;
            case 5:
                goalText = "目标：列车准备出发";
                guideText = "继续守夜，或按 OK 结算。";
                break;
            default:
                goalText = "";
                guideText = "";
                break;
        }
    }

    private void render(Canvas c) {
        c.drawColor(AppPalette.BACKGROUND);

        // 顶部状态栏
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setColor(AppPalette.SURFACE);
        c.drawRect(0f, 0f, 1280f, 90f, paint);

        paint.setTextSize(24f);
        paint.setColor(AppPalette.TEXT_PRIMARY);
        c.drawText(fuelText, 40f, 55f, paint);
        c.drawText(foodText, 180f, 55f, paint);
        c.drawText(partsText, 320f, 55f, paint);
        c.drawText(crewText, 460f, 55f, paint);
        c.drawText(warmthText, 600f, 55f, paint);
        c.drawText(dayText, 740f, 55f, paint);
        c.drawText(scoreText, 880f, 55f, paint);
        c.drawText(bestText, 1040f, 55f, paint);

        // 三栏面板
        paint.setColor(AppPalette.SURFACE);
        c.drawRect(30f, 110f, 360f, 650f, paint);

        paint.setColor(AppPalette.SURFACE_ELEVATED);
        c.drawRect(380f, 110f, 900f, 650f, paint);

        paint.setColor(AppPalette.SURFACE);
        c.drawRect(920f, 110f, 1250f, 650f, paint);

        paint.setColor(AppPalette.OUTLINE);
        c.drawRect(360f, 110f, 362f, 650f, paint);
        c.drawRect(900f, 110f, 902f, 650f, paint);

        // 左侧设施
        paint.setTextSize(24f);
        for (int i = 0; i < facilityNames.length; i++) {
            float y = 170f + i * 72f;
            boolean unlocked = isFacilityUnlocked(i);

            if (i == focus) {
                paint.setColor(AppPalette.SURFACE_ELEVATED);
                c.drawRect(40f, y - 34f, 340f, y + 10f, paint);
            }

            paint.setColor(i == focus ? AppPalette.PRIMARY : AppPalette.TEXT_SECONDARY);
            c.drawText(facilityNames[i], 60f, y, paint);

            paint.setColor(unlocked ? AppPalette.TEXT_MUTED : AppPalette.ERROR);
            c.drawText(unlocked ? UNLOCKED : LOCKED, 260f, y, paint);
        }

        // 中间日志与引导
        paint.setColor(AppPalette.TEXT_PRIMARY);
        paint.setTextSize(32f);
        c.drawText("车厢日志", 410f, 150f, paint);

        paint.setTextSize(24f);
        paint.setColor(AppPalette.TEXT_SECONDARY);
        c.drawText(logText, 410f, 200f, paint);

        paint.setColor(AppPalette.ACCENT);
        c.drawText(goalText, 410f, 250f, paint);

        paint.setColor(AppPalette.TEXT_SECONDARY);
        c.drawText(guideText, 410f, 290f, paint);

        if (eventActive) {
            paint.setColor(AppPalette.TEXT_PRIMARY);
            c.drawText(eventText, 410f, 350f, paint);

            float yA = 430f;
            float yB = 490f;

            paint.setColor(eventChoice == 0 ? AppPalette.ACCENT : AppPalette.TEXT_SECONDARY);
            if (eventChoice == 0) {
                c.drawText(">", 410f, yA, paint);
            }
            c.drawText("A", 430f, yA, paint);
            c.drawText(optionAText, 460f, yA, paint);

            paint.setColor(eventChoice == 1 ? AppPalette.ACCENT : AppPalette.TEXT_SECONDARY);
            if (eventChoice == 1) {
                c.drawText(">", 410f, yB, paint);
            }
            c.drawText("B", 430f, yB, paint);
            c.drawText(optionBText, 460f, yB, paint);

            paint.setColor(AppPalette.TEXT_MUTED);
            c.drawText("上下切换选项，OK 结算", 410f, 560f, paint);
        } else {
            paint.setColor(AppPalette.TEXT_MUTED);
            c.drawText(NO_EVENT_HINT, 410f, 350f, paint);
        }

        // 右侧操作说明
        paint.setColor(AppPalette.TEXT_PRIMARY);
        paint.setTextSize(28f);
        c.drawText("操作", 950f, 150f, paint);

        paint.setTextSize(20f);
        paint.setColor(AppPalette.TEXT_SECONDARY);
        c.drawText(facilityEffect[focus], 950f, 210f, paint);

        paint.setColor(AppPalette.TEXT_MUTED);
        c.drawText("上下：选择", 950f, 300f, paint);
        c.drawText("OK：确认", 950f, 340f, paint);
        c.drawText("返回：暂停", 950f, 380f, paint);
        c.drawText(HINT, 950f, 440f, paint);

        // 结束覆盖层
        if (gameOver) {
            paint.setColor(AppPalette.SCRIM);
            c.drawRect(0f, 0f, 1280f, 720f, paint);

            paint.setTextAlign(Paint.Align.CENTER);
            paint.setColor(AppPalette.TEXT_PRIMARY);
            paint.setTextSize(48f);
            c.drawText("列车沉寂", 640f, 320f, paint);

            paint.setTextSize(32f);
            c.drawText(scoreText, 640f, 390f, paint);

            paint.setTextSize(24f);
            paint.setColor(AppPalette.TEXT_SECONDARY);
            c.drawText("按 OK 重开", 640f, 450f, paint);

            paint.setTextAlign(Paint.Align.LEFT);
        }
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