package tv.wanban.apps.memorywarehouse;

import android.graphics.Canvas;
import android.graphics.Paint;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;

import static tv.wanban.sdk.AppPalette.*;

/**
 * 记忆仓库 MVP。
 * 只使用方向键、OK、菜单键；返回键不声明 cancel，由宿主弹统一暂停面板。
 */
public final class MemoryWarehouseApp implements GameApp {

    private static final int WAREHOUSE = 4;
    private static final int SLOTS = 5;          // 4 个仓库槽 + 1 个“新知识”入口
    private static final int NEW_SLOT = 4;

    private static final int STATE_PLAY = 0;
    private static final int STATE_WIN = 1;
    private static final int STATE_LOSE = 2;

    private static final int MODE_SELECT = 0;
    private static final int MODE_FLASH = 1;
    private static final int MODE_INPUT = 2;

    private static final float GAME_TIME = 75f;
    private static final float STEP = 1f / 60f;

    private static final float SLOT_X0 = 40f;
    private static final float SLOT_Y = 170f;
    private static final float SLOT_W = 216f;
    private static final float SLOT_H = 300f;
    private static final float SLOT_GAP = 20f;

    private static final String TITLE = "记忆仓库";
    private static final String SUBTITLE = "一边学习，一边遗忘";
    private static final String[] SLOT_LABELS = {
            "仓库 1", "仓库 2", "仓库 3", "仓库 4", "新知识"
    };
    private static final String[] NODE_NAMES = {
            "观察", "提问", "连接", "验证",
            "归纳", "类比", "复盘", "迁移",
            "记录", "拆解", "排序", "复用"
    };
    private static final int[][] NODE_SEQ = {
            {0, 0, 1},       // 观察：↑↑↓
            {0, 1, 2},       // 提问：↑↓←
            {1, 0, 3},       // 连接：↓↑→
            {2, 3, 0},       // 验证：←→↑
            {0, 2, 1, 3},    // 归纳：↑←↓→
            {1, 3, 0, 2},    // 类比：↓→↑←
            {2, 0, 3, 1},    // 复盘：←↑→↓
            {3, 1, 2, 0},    // 迁移：→↓←↑
            {0, 3, 1},       // 记录：↑→↓
            {1, 2, 0},       // 拆解：↓←↑
            {3, 0, 2},       // 排序：→↑←
            {2, 1, 3}        // 复用：←↓→
    };
    private static final float[] NODE_DECAY = {
            1.2f, 1.5f, 1.8f, 1.4f,
            1.9f, 1.6f, 1.3f, 2.0f,
            1.1f, 1.7f, 1.5f, 1.8f
    };
    private static final String[] ARROW = {"↑", "↓", "←", "→"};

    private static final String[] INSTRUCTION_LINES = {
            "目标：在75秒内守住记忆仓库。每个节点都会持续遗忘，",
            "稳定度归零就丢失并扣20核心；核心归零失败。",
            "左右选择槽位，OK学习或复习。学习新节点会先闪记方向序列，",
            "随后按相同方向输入；复习同理。输错会扣稳定度并短暂冷却。",
            "仓库最多4个节点，节点越多遗忘越快；别贪学，及时复习。",
            "撑到倒计时结束且核心大于0即胜利。菜单键说明，返回键暂停。"
    };

    private final AppContext ctx;

    private final Paint fill;
    private final Paint stroke;
    private final Paint text;
    private final Paint textSmall;
    private final Paint textMedium;
    private final Paint textBig;
    private final Paint textCenter;
    private final Paint textCenterSmall;
    private final Paint textCenterTitle;
    private final Paint textCenterBig;

    // 仓库状态
    private final int[] slotNode = new int[WAREHOUSE];
    private final float[] slotStability = new float[WAREHOUSE];

    private int focus = 0;
    private int mode = MODE_SELECT;
    private int state = STATE_PLAY;
    private int activeSlot = -1;
    private int activeNode = -1;
    private boolean activeIsLearning = false;
    private int inputPos = 0;
    private float flashRemain = 0f;
    private float cooldown = 0f;

    private float timeLeft = GAME_TIME;
    private int core = 100;
    private int score = 0;
    private int nextNode = 0;
    private int lastSec = 75;

    private String scoreText = "分数 0";
    private String timeText = "时间 75";
    private String coreText = "核心 100";
    private String bestText = "最高分 0";
    private String hintText = null;
    private float hintTimer = 0f;

    private int bestScore = 0;
    private boolean panelOpen = false;

    private long lastFrame = 0L;
    private float acc = 0f;

    public MemoryWarehouseApp(AppContext ctx) {
        this.ctx = ctx;

        fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setStyle(Paint.Style.FILL);

        stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(4f);

        text = new Paint(Paint.ANTI_ALIAS_FLAG);
        text.setStyle(Paint.Style.FILL);
        text.setTextAlign(Paint.Align.LEFT);
        text.setTextSize(22f);

        textSmall = new Paint(Paint.ANTI_ALIAS_FLAG);
        textSmall.setStyle(Paint.Style.FILL);
        textSmall.setTextAlign(Paint.Align.LEFT);
        textSmall.setTextSize(18f);

        textMedium = new Paint(Paint.ANTI_ALIAS_FLAG);
        textMedium.setStyle(Paint.Style.FILL);
        textMedium.setTextAlign(Paint.Align.LEFT);
        textMedium.setTextSize(30f);

        textBig = new Paint(Paint.ANTI_ALIAS_FLAG);
        textBig.setStyle(Paint.Style.FILL);
        textBig.setTextAlign(Paint.Align.LEFT);
        textBig.setTextSize(40f);

        textCenter = new Paint(Paint.ANTI_ALIAS_FLAG);
        textCenter.setStyle(Paint.Style.FILL);
        textCenter.setTextAlign(Paint.Align.CENTER);
        textCenter.setTextSize(24f);

        textCenterSmall = new Paint(Paint.ANTI_ALIAS_FLAG);
        textCenterSmall.setStyle(Paint.Style.FILL);
        textCenterSmall.setTextAlign(Paint.Align.CENTER);
        textCenterSmall.setTextSize(20f);

        textCenterTitle = new Paint(Paint.ANTI_ALIAS_FLAG);
        textCenterTitle.setStyle(Paint.Style.FILL);
        textCenterTitle.setTextAlign(Paint.Align.CENTER);
        textCenterTitle.setTextSize(36f);

        textCenterBig = new Paint(Paint.ANTI_ALIAS_FLAG);
        textCenterBig.setStyle(Paint.Style.FILL);
        textCenterBig.setTextAlign(Paint.Align.CENTER);
        textCenterBig.setTextSize(56f);
    }

    @Override
    public void start(long now) {
        bestScore = ctx.bestScore();
        resetGame(now);
    }

    private void resetGame(long now) {
        state = STATE_PLAY;
        mode = MODE_SELECT;
        focus = 0;
        activeSlot = -1;
        activeNode = -1;
        activeIsLearning = false;
        inputPos = 0;
        flashRemain = 0f;
        cooldown = 0f;

        timeLeft = GAME_TIME;
        core = 100;
        score = 0;
        nextNode = 0;
        lastSec = 75;

        for (int i = 0; i < WAREHOUSE; i++) {
            slotNode[i] = -1;
            slotStability[i] = 0f;
        }

        hintText = null;
        hintTimer = 0f;
        panelOpen = false;

        scoreText = "分数 0";
        timeText = "时间 75";
        coreText = "核心 100";
        bestText = "最高分 " + bestScore;

        lastFrame = now;
        acc = 0f;
    }

    @Override
    public void draw(Canvas canvas, long now) {
        float dt = Math.min(0.05f, Math.max(0f, (now - lastFrame) / 1000f));
        lastFrame = now;

        if (!panelOpen && state == STATE_PLAY) {
            acc += dt;
            int steps = 0;
            while (acc >= STEP && steps < 3) {
                update(STEP);
                acc -= STEP;
                steps++;
                if (state != STATE_PLAY) break;
            }
            if (steps == 3 || state != STATE_PLAY) acc = 0f;
        } else {
            acc = 0f;
        }

        render(canvas);
    }

    private void update(float dt) {
        if (timeLeft > 0f) {
            timeLeft -= dt;
            if (timeLeft <= 0f) {
                timeLeft = 0f;
                lastSec = 0;
                timeText = "时间 0";
                endGame(true);
                return;
            }
            int sec = (int) Math.ceil(timeLeft);
            if (sec != lastSec) {
                lastSec = sec;
                timeText = "时间 " + sec;
            }
        }

        if (cooldown > 0f) cooldown -= dt;
        if (hintTimer > 0f) hintTimer -= dt;

        if (mode == MODE_FLASH) {
            flashRemain -= dt;
            if (flashRemain <= 0f) {
                mode = MODE_INPUT;
                inputPos = 0;
            }
        }

        int count = 0;
        for (int i = 0; i < WAREHOUSE; i++) {
            if (slotNode[i] >= 0) count++;
        }
        float mult = 1f + 0.18f * count;

        for (int i = 0; i < WAREHOUSE; i++) {
            int node = slotNode[i];
            if (node < 0) continue;

            slotStability[i] -= NODE_DECAY[node] * mult * dt;
            if (slotStability[i] <= 0f) {
                forgetSlot(i);
                if (state != STATE_PLAY) return;
            }
        }
    }

    private void render(Canvas canvas) {
        canvas.drawColor(BACKGROUND);

        drawHud(canvas);
        drawSlots(canvas);

        if (mode == MODE_FLASH || mode == MODE_INPUT) {
            drawInputPanel(canvas);
        }

        if (hintTimer > 0f && hintText != null) {
            textCenterSmall.setColor(ACCENT);
            canvas.drawText(hintText, 640f, 620f, textCenterSmall);
        }

        drawBottomPrompt(canvas);

        if (panelOpen) {
            drawInstructionPanel(canvas);
        }

        if (state != STATE_PLAY) {
            drawResultPanel(canvas);
        }
    }

    private void drawHud(Canvas canvas) {
        textBig.setColor(TEXT_PRIMARY);
        canvas.drawText(TITLE, 48f, 64f, textBig);

        textSmall.setColor(TEXT_SECONDARY);
        canvas.drawText(SUBTITLE, 48f, 100f, textSmall);

        text.setColor(TEXT_PRIMARY);
        canvas.drawText(scoreText, 760f, 56f, text);
        canvas.drawText(timeText, 760f, 88f, text);
        canvas.drawText(coreText, 760f, 120f, text);

        textSmall.setColor(TEXT_MUTED);
        canvas.drawText(bestText, 1000f, 56f, textSmall);
    }

    private void drawSlots(Canvas canvas) {
        for (int i = 0; i < SLOTS; i++) {
            float x = SLOT_X0 + i * (SLOT_W + SLOT_GAP);
            float y = SLOT_Y;

            fill.setColor(SURFACE);
            canvas.drawRoundRect(x, y, x + SLOT_W, y + SLOT_H, 16f, 16f, fill);

            if (state == STATE_PLAY && mode == MODE_SELECT && focus == i) {
                stroke.setColor(PRIMARY);
                canvas.drawRoundRect(x - 2f, y - 2f, x + SLOT_W + 2f, y + SLOT_H + 2f, 18f, 18f, stroke);
            } else if (mode != MODE_SELECT && activeSlot == i) {
                stroke.setColor(ACCENT);
                canvas.drawRoundRect(x - 2f, y - 2f, x + SLOT_W + 2f, y + SLOT_H + 2f, 18f, 18f, stroke);
            }

            textSmall.setColor(TEXT_MUTED);
            canvas.drawText(SLOT_LABELS[i], x + 20f, y + 34f, textSmall);

            if (i == NEW_SLOT) {
                textMedium.setColor(TEXT_PRIMARY);
                canvas.drawText("学习新节点", x + 20f, y + 150f, textMedium);
                textSmall.setColor(TEXT_SECONDARY);
                canvas.drawText("按 OK 闪记", x + 20f, y + 200f, textSmall);
                continue;
            }

            int node = slotNode[i];
            if (node < 0) {
                text.setColor(TEXT_MUTED);
                canvas.drawText("空槽", x + 20f, y + 150f, text);
                textSmall.setColor(TEXT_SECONDARY);
                canvas.drawText("按 OK 学习", x + 20f, y + 200f, textSmall);
            } else {
                textMedium.setColor(TEXT_PRIMARY);
                canvas.drawText(NODE_NAMES[node], x + 20f, y + 95f, textMedium);

                fill.setColor(OUTLINE);
                canvas.drawRoundRect(x + 20f, y + 210f, x + SLOT_W - 20f, y + 226f, 6f, 6f, fill);

                float w = (SLOT_W - 40f) * slotStability[i] / 100f;
                if (w > 0f) {
                    if (slotStability[i] > 60f) fill.setColor(SUCCESS);
                    else if (slotStability[i] > 30f) fill.setColor(ACCENT);
                    else fill.setColor(ERROR);
                    canvas.drawRoundRect(x + 20f, y + 210f, x + 20f + w, y + 226f, 6f, 6f, fill);
                }

                if (mode == MODE_SELECT) {
                    int[] seq = NODE_SEQ[node];
                    textMedium.setColor(TEXT_SECONDARY);
                    for (int j = 0; j < seq.length; j++) {
                        canvas.drawText(ARROW[seq[j]], x + 20f + j * 38f, y + 278f, textMedium);
                    }
                }
            }
        }
    }

    private void drawInputPanel(Canvas canvas) {
        fill.setColor(SCRIM);
        canvas.drawRect(0f, 0f, 1280f, 720f, fill);

        fill.setColor(SURFACE_ELEVATED);
        canvas.drawRoundRect(380f, 210f, 900f, 510f, 18f, 18f, fill);

        textCenterTitle.setColor(TEXT_PRIMARY);
        canvas.drawText(NODE_NAMES[activeNode], 640f, 270f, textCenterTitle);

        if (mode == MODE_FLASH) {
            textCenter.setColor(TEXT_SECONDARY);
            canvas.drawText("记住这个序列", 640f, 320f, textCenter);

            int[] seq = NODE_SEQ[activeNode];
            float start = 640f - (seq.length - 1) * 45f;
            textCenterBig.setColor(PRIMARY);
            for (int i = 0; i < seq.length; i++) {
                canvas.drawText(ARROW[seq[i]], start + i * 90f, 420f, textCenterBig);
            }

            float w = 260f * Math.max(0f, flashRemain / 1.5f);
            fill.setColor(OUTLINE);
            canvas.drawRoundRect(510f, 465f, 770f, 479f, 7f, 7f, fill);
            if (w > 0f) {
                fill.setColor(ACCENT);
                canvas.drawRoundRect(510f, 465f, 510f + w, 479f, 7f, 7f, fill);
            }
        } else {
            textCenter.setColor(TEXT_SECONDARY);
            canvas.drawText("按相同方向输入", 640f, 320f, textCenter);

            int[] seq = NODE_SEQ[activeNode];
            float start = 640f - (seq.length - 1) * 28f;
            for (int i = 0; i < seq.length; i++) {
                if (i < inputPos) {
                    fill.setColor(PRIMARY);
                    canvas.drawCircle(start + i * 56f, 410f, 14f, fill);
                } else {
                    stroke.setColor(OUTLINE);
                    canvas.drawCircle(start + i * 56f, 410f, 14f, stroke);
                }
            }
        }
    }

    private void drawBottomPrompt(Canvas canvas) {
        textCenterSmall.setColor(TEXT_MUTED);
        if (mode == MODE_SELECT) {
            canvas.drawText("左右选择 · OK 学习/复习 · 菜单键说明 · 返回暂停", 640f, 680f, textCenterSmall);
        } else if (mode == MODE_FLASH) {
            canvas.drawText("记住序列，马上开始输入", 640f, 680f, textCenterSmall);
        } else {
            canvas.drawText("按方向键输入刚才的序列", 640f, 680f, textCenterSmall);
        }
    }

    private void drawInstructionPanel(Canvas canvas) {
        fill.setColor(SCRIM);
        canvas.drawRect(0f, 0f, 1280f, 720f, fill);

        fill.setColor(SURFACE_ELEVATED);
        canvas.drawRoundRect(150f, 90f, 1130f, 630f, 18f, 18f, fill);

        textCenterTitle.setColor(PRIMARY);
        canvas.drawText("玩法说明", 640f, 160f, textCenterTitle);

        text.setColor(TEXT_PRIMARY);
        for (int i = 0; i < INSTRUCTION_LINES.length; i++) {
            canvas.drawText(INSTRUCTION_LINES[i], 210f, 230f + i * 42f, text);
        }

        textCenterSmall.setColor(TEXT_MUTED);
        canvas.drawText("OK 关闭 · 菜单键开关说明", 640f, 590f, textCenterSmall);
    }

    private void drawResultPanel(Canvas canvas) {
        fill.setColor(SCRIM);
        canvas.drawRect(0f, 0f, 1280f, 720f, fill);

        fill.setColor(SURFACE_ELEVATED);
        canvas.drawRoundRect(340f, 200f, 940f, 520f, 18f, 18f, fill);

        textCenterTitle.setColor(state == STATE_WIN ? SUCCESS : ERROR);
        canvas.drawText(state == STATE_WIN ? "胜利" : "失败", 640f, 280f, textCenterTitle);

        textCenter.setColor(TEXT_PRIMARY);
        canvas.drawText(scoreText, 640f, 350f, textCenter);
        canvas.drawText(bestText, 640f, 390f, textCenter);

        textCenterSmall.setColor(TEXT_SECONDARY);
        canvas.drawText("按 OK 再来一局", 640f, 460f, textCenterSmall);
    }

    @Override
    public boolean onKeyDown(String action, long now) {
        if (InputActions.MENU.equals(action)) {
            panelOpen = !panelOpen;
            return true;
        }

        if (panelOpen) {
            if (InputActions.CONFIRM.equals(action)) {
                panelOpen = false;
            }
            return true;
        }

        if (state != STATE_PLAY) {
            if (InputActions.CONFIRM.equals(action)) {
                resetGame(now);
                return true;
            }
            return false;
        }

        if (cooldown > 0f) {
            return true;
        }

        if (mode == MODE_FLASH) {
            return true;
        }

        if (mode == MODE_INPUT) {
            int d = dirOf(action);
            if (d >= 0) {
                handleInput(d);
            }
            return true;
        }

        if (InputActions.MOVE_LEFT.equals(action)) {
            if (focus > 0) focus--;
            return true;
        }
        if (InputActions.MOVE_RIGHT.equals(action)) {
            if (focus < SLOTS - 1) focus++;
            return true;
        }
        if (InputActions.CONFIRM.equals(action)) {
            handleConfirm();
            return true;
        }
        if (InputActions.MOVE_UP.equals(action) || InputActions.MOVE_DOWN.equals(action)) {
            return true;
        }
        return false;
    }

    private void handleConfirm() {
        if (focus < WAREHOUSE) {
            if (slotNode[focus] < 0) {
                startLearning(focus);
            } else {
                startReview(focus);
            }
        } else {
            int empty = firstEmptySlot();
            if (empty >= 0) {
                startLearning(empty);
            } else {
                setHint("仓库已满，先复习或等遗忘");
            }
        }
    }

    private int firstEmptySlot() {
        for (int i = 0; i < WAREHOUSE; i++) {
            if (slotNode[i] < 0) return i;
        }
        return -1;
    }

    private void startLearning(int slot) {
        activeSlot = slot;
        activeNode = nextNode;
        activeIsLearning = true;
        mode = MODE_FLASH;
        flashRemain = 1.5f;
        inputPos = 0;
    }

    private void startReview(int slot) {
        activeSlot = slot;
        activeNode = slotNode[slot];
        activeIsLearning = false;
        mode = MODE_FLASH;
        flashRemain = 1.0f;
        inputPos = 0;
    }

    private int dirOf(String action) {
        if (InputActions.MOVE_UP.equals(action)) return 0;
        if (InputActions.MOVE_DOWN.equals(action)) return 1;
        if (InputActions.MOVE_LEFT.equals(action)) return 2;
        if (InputActions.MOVE_RIGHT.equals(action)) return 3;
        return -1;
    }

    private void handleInput(int d) {
        if (activeNode < 0) return;
        int[] seq = NODE_SEQ[activeNode];
        if (inputPos < 0 || inputPos >= seq.length) return;

        if (d == seq[inputPos]) {
            inputPos++;
            if (inputPos >= seq.length) {
                completeSuccess();
            }
        } else {
            failInput();
        }
    }

    private void completeSuccess() {
        int slot = activeSlot;
        int node = activeNode;
        boolean learning = activeIsLearning;

        mode = MODE_SELECT;
        activeSlot = -1;
        inputPos = 0;
        cooldown = 0f;

        if (learning) {
            slotNode[slot] = node;
            slotStability[slot] = 70f;
            addScore(100);
            nextNode = (nextNode + 1) % NODE_NAMES.length;
            focus = slot;
            setHint("学习成功");
        } else {
            slotStability[slot] = Math.min(100f, slotStability[slot] + 25f);
            addScore(30);
            focus = slot;
            setHint("复习成功");
        }
    }

    private void failInput() {
        int slot = activeSlot;
        boolean learning = activeIsLearning;

        mode = MODE_SELECT;
        activeSlot = -1;
        inputPos = 0;
        cooldown = 0.6f;

        if (!learning && slot >= 0 && slotNode[slot] >= 0) {
            slotStability[slot] -= 5f;
            if (slotStability[slot] <= 0f) {
                forgetSlot(slot);
            }
        }
        setHint("输入错误");
    }

    private void forgetSlot(int slot) {
        int node = slotNode[slot];
        if (node < 0) return;

        slotNode[slot] = -1;
        slotStability[slot] = 0f;
        core -= 20;
        if (core < 0) core = 0;
        coreText = "核心 " + core;
        setHint("遗忘了：" + NODE_NAMES[node]);

        if (core <= 0) {
            endGame(false);
        }
    }

    private void addScore(int v) {
        score += v;
        scoreText = "分数 " + score;
    }

    private void endGame(boolean win) {
        if (state != STATE_PLAY) return;

        state = win ? STATE_WIN : STATE_LOSE;
        score += core * 5;
        scoreText = "分数 " + score;

        if (score > bestScore) bestScore = score;
        bestText = "最高分 " + bestScore;
        ctx.submitScore(score);
    }

    private void setHint(String s) {
        hintText = s;
        hintTimer = 2f;
    }

    @Override
    public boolean onKeyUp(String action, long now) {
        return false;
    }

    @Override
    public void pause(long now) {
        acc = 0f;
    }

    @Override
    public void resume(long now) {
        panelOpen = false;
        lastFrame = now;
        acc = 0f;
    }

    @Override
    public void stop() {
        // 分数已在 endGame 提交；这里无需额外落盘。
    }
}