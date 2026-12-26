package com.example.embertrain;

import android.graphics.Canvas;
import android.graphics.Paint;

import java.util.Random;

import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.AppPalette;
import tv.wanban.sdk.GameApp;

/**
 * 玩伴 TV · 余烬列车
 * 入口类只做生命周期适配，玩法全部在本类内完成。
 * 清单 entry: com.example.embertrain.EmberTrainApp
 */
public final class EmberTrainApp implements GameApp {

    private static final String ACT_UP = "move.up";
    private static final String ACT_DOWN = "move.down";
    private static final String ACT_LEFT = "move.left";
    private static final String ACT_RIGHT = "move.right";
    private static final String ACT_CONFIRM = "confirm";

    private static final String START_LOG = "永夜。列车停在无名站台。";
    private static final String GAME_OVER_LOG = "火炉熄灭，列车沉寂。";
    private static final String HINT_1 = "上下选择设施，确认执行";
    private static final String HINT_2 = "事件中左右选择，确认结算";
    private static final String HINT_3 = "返回键呼出暂停";

    private final AppContext ctx;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random rng = new Random(12345L);

    private final String[] facilityNames = {
            "火炉", "仓库", "卧铺车厢", "修理台", "信号塔"
    };

    private final String[] levelTexts = {
            "Lv0", "Lv1", "Lv2", "Lv3"
    };

    private final String[] facilityActions = {
            "添燃料 燃料-1 温度+2",
            "扩建仓库 零件-2",
            "收留乘员 食物-2 乘员+1",
            "修理列车 零件-1 燃料-1 分数+5",
            "探索站点 燃料-1 食物-1"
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

    private final int[] levels = new int[5];

    private int fuel;
    private int food;
    private int parts;
    private int crew;
    private int warmth;
    private int score;
    private int day;
    private int best;

    private int focus;
    private int eventType;
    private int eventChoice;
    private boolean eventActive;
    private boolean gameOver;
    private boolean pendingConfirm;

    private float tick;
    private long lastFrame;

    private String fuelText = "";
    private String foodText = "";
    private String partsText = "";
    private String crewText = "";
    private String warmthText = "";
    private String dayText = "";
    private String scoreText = "";
    private String bestText = "";
    private String logText = START_LOG;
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
        tick = 0f;
        pendingConfirm = false;
    }

    private void resetGame() {
        fuel = 10;
        food = 10;
        parts = 3;
        crew = 3;
        warmth = 8;
        score = 0;
        day = 1;
        focus = 0;
        eventType = 0;
        eventChoice = 0;
        eventActive = false;
        gameOver = false;
        pendingConfirm = false;
        tick = 0f;
        logText = START_LOG;
        eventText = "";
        optionAText = "";
        optionBText = "";

        for (int i = 0; i < levels.length; i++) {
            levels[i] = 0;
        }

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

        switch (focus) {
            case 0:
                if (fuel >= 1) {
                    fuel--;
                    warmth = Math.min(10, warmth + 2);
                    score += 1;
                    logText = "你添了燃料，火炉更旺。";
                } else {
                    logText = "燃料不足。";
                }
                break;
            case 1:
                if (parts >= 2 && levels[1] < 3) {
                    parts -= 2;
                    levels[1]++;
                    score += 2;
                    logText = "仓库扩建完成。";
                } else {
                    logText = "零件不足或已满级。";
                }
                break;
            case 2:
                if (food >= 2 && crew < 6) {
                    food -= 2;
                    crew++;
                    score += 2;
                    logText = "新的乘员加入。";
                } else {
                    logText = "食物不足或乘员已满。";
                }
                break;
            case 3:
                if (parts >= 1 && fuel >= 1) {
                    parts--;
                    fuel--;
                    score += 5;
                    logText = "列车修复进度提升。";
                } else {
                    logText = "零件或燃料不足。";
                }
                break;
            case 4:
                if (fuel >= 1 && food >= 1) {
                    fuel--;
                    food--;
                    triggerExplore();
                    return;
                } else {
                    logText = "燃料或食物不足。";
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

        eventActive = false;
        checkGameOver();
        refreshText();
    }

    private void checkGameOver() {
        if (warmth <= 0 && !gameOver) {
            warmth = 0;
            gameOver = true;
            logText = GAME_OVER_LOG;
            ctx.submitScore(score);
            best = ctx.bestScore();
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

        // 面板底色
        paint.setColor(AppPalette.SURFACE);
        c.drawRect(30f, 110f, 360f, 650f, paint);

        paint.setColor(AppPalette.SURFACE_ELEVATED);
        c.drawRect(380f, 110f, 900f, 650f, paint);

        paint.setColor(AppPalette.SURFACE);
        c.drawRect(920f, 110f, 1250f, 650f, paint);

        // 分隔线
        paint.setColor(AppPalette.OUTLINE);
        c.drawRect(360f, 110f, 362f, 650f, paint);
        c.drawRect(900f, 110f, 902f, 650f, paint);

        // 左侧设施列表
        paint.setTextSize(24f);
        for (int i = 0; i < facilityNames.length; i++) {
            float y = 170f + i * 72f;

            if (i == focus) {
                paint.setColor(AppPalette.SURFACE_ELEVATED);
                c.drawRect(40f, y - 34f, 340f, y + 10f, paint);
            }

            paint.setColor(i == focus ? AppPalette.PRIMARY : AppPalette.TEXT_SECONDARY);
            c.drawText(facilityNames[i], 60f, y, paint);

            paint.setColor(AppPalette.TEXT_MUTED);
            c.drawText(levelTexts[levels[i]], 260f, y, paint);
        }

        // 中间日志区
        paint.setColor(AppPalette.TEXT_PRIMARY);
        paint.setTextSize(32f);
        c.drawText("车厢日志", 410f, 150f, paint);

        paint.setTextSize(24f);
        paint.setColor(AppPalette.TEXT_SECONDARY);
        c.drawText(logText, 410f, 200f, paint);

        if (eventActive) {
            paint.setColor(AppPalette.TEXT_PRIMARY);
            c.drawText(eventText, 410f, 270f, paint);

            paint.setColor(eventChoice == 0 ? AppPalette.ACCENT : AppPalette.TEXT_SECONDARY);
            c.drawText("A", 410f, 350f, paint);
            c.drawText(optionAText, 440f, 350f, paint);

            paint.setColor(eventChoice == 1 ? AppPalette.ACCENT : AppPalette.TEXT_SECONDARY);
            c.drawText("B", 410f, 400f, paint);
            c.drawText(optionBText, 440f, 400f, paint);
        } else {
            paint.setColor(AppPalette.TEXT_MUTED);
            c.drawText("选择左侧设施，按确认执行。", 410f, 300f, paint);
        }

        // 右侧操作区
        paint.setColor(AppPalette.TEXT_PRIMARY);
        paint.setTextSize(28f);
        c.drawText("操作", 950f, 150f, paint);

        paint.setTextSize(20f);
        paint.setColor(AppPalette.TEXT_SECONDARY);
        c.drawText(facilityActions[focus], 950f, 210f, paint);

        paint.setColor(AppPalette.TEXT_MUTED);
        c.drawText(HINT_1, 950f, 300f, paint);
        c.drawText(HINT_2, 950f, 340f, paint);
        c.drawText(HINT_3, 950f, 380f, paint);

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
            c.drawText("按确认重开", 640f, 450f, paint);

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

        if (ACT_UP.equals(action)) {
            if (!eventActive) {
                focus = (focus + facilityNames.length - 1) % facilityNames.length;
            }
            return true;
        }

        if (ACT_DOWN.equals(action)) {
            if (!eventActive) {
                focus = (focus + 1) % facilityNames.length;
            }
            return true;
        }

        if (ACT_LEFT.equals(action) || ACT_RIGHT.equals(action)) {
            if (eventActive) {
                eventChoice = 1 - eventChoice;
            }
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