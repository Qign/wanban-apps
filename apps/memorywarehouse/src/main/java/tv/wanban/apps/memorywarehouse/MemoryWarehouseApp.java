package tv.wanban.apps.memorywarehouse;

import android.graphics.Canvas;
import android.graphics.Paint;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;

import static tv.wanban.sdk.AppPalette.*;

/**
 * 记忆仓库 MVP。
 * 首页选记忆库：方向记忆库 / 成语记忆库。
 * 方向记忆库：方向序列闪卡。
 * 成语记忆库：闪卡模式 / 答题模式。
 * 返回键不声明 cancel，由宿主弹统一暂停面板。
 */
public final class MemoryWarehouseApp implements GameApp {

    // ---------- 页面 ----------
    private static final int PAGE_HOME = 0;
    private static final int PAGE_IDIOM_MODE = 1;
    private static final int PAGE_PLAY = 2;

    // ---------- 玩法模式 ----------
    private static final int MODE_SEQ = 0;       // 方向序列闪卡
    private static final int MODE_IDIOM_FLASH = 1; // 成语闪卡
    private static final int MODE_IDIOM_QUIZ = 2;  // 成语答题

    // ---------- 局内状态 ----------
    private static final int STATE_PLAY = 0;
    private static final int STATE_WIN = 1;
    private static final int STATE_LOSE = 2;

    // ---------- 输入阶段 ----------
    private static final int PHASE_SELECT = 0;
    private static final int PHASE_FLASH = 1;
    private static final int PHASE_INPUT = 2;

    // ---------- 常量 ----------
    private static final int WAREHOUSE = 4;
    private static final int SLOTS = 5;          // 4 仓库 + 1 新知识/新题入口
    private static final int NEW_SLOT = 4;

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
    private static final String[] ARROW = {"↑", "↓", "←", "→"};

    // ---------- 方向记忆库内容 ----------
    private static final String[] DIR_NAMES = {
            "观察", "提问", "连接", "验证",
            "归纳", "类比", "复盘", "迁移",
            "记录", "拆解", "排序", "复用"
    };
    private static final int[][] DIR_SEQ = {
            {0, 0, 1}, {0, 1, 2}, {1, 0, 3}, {2, 3, 0},
            {0, 2, 1, 3}, {1, 3, 0, 2}, {2, 0, 3, 1}, {3, 1, 2, 0},
            {0, 3, 1}, {1, 2, 0}, {3, 0, 2}, {2, 1, 3}
    };
    private static final float[] DIR_DECAY = {
            1.2f, 1.5f, 1.8f, 1.4f,
            1.9f, 1.6f, 1.3f, 2.0f,
            1.1f, 1.7f, 1.5f, 1.8f
    };

    // ---------- 成语记忆库内容 ----------
    private static final int IDIOM_COUNT = 16;
    private static final String[] IDIOM_WORD = {
            "守株待兔", "刻舟求剑", "掩耳盗铃", "拔苗助长",
            "亡羊补牢", "画蛇添足", "井底之蛙", "对牛弹琴",
            "狐假虎威", "盲人摸象", "自相矛盾", "望梅止渴",
            "破釜沉舟", "卧薪尝胆", "三顾茅庐", "闻鸡起舞"
    };
    private static final String[] IDIOM_MEANING = {
            "死守经验，不知变通",
            "拘泥旧法，不看变化",
            "自己欺骗自己",
            "急于求成，反而坏事",
            "出错后及时补救",
            "多此一举，弄巧成拙",
            "眼界狭窄，见识短浅",
            "对不懂的人讲道理",
            "借别人威势吓唬人",
            "只凭局部乱猜整体",
            "前后说法互相冲突",
            "用空想安慰自己",
            "下定决心，不留退路",
            "忍辱负重，发愤图强",
            "诚心再三邀请人才",
            "抓紧时间，勤奋自励"
    };
    private static final int[][] IDIOM_SEQ = {
            {0, 0, 1}, {0, 1, 2}, {1, 0, 3}, {2, 3, 0},
            {0, 2, 1}, {1, 3, 0}, {2, 0, 3}, {3, 1, 2},
            {0, 3, 1}, {1, 2, 0}, {3, 0, 2}, {2, 1, 3},
            {0, 1, 3}, {1, 0, 2}, {2, 3, 1}, {3, 2, 0}
    };
    private static final float[] IDIOM_DECAY = {
            1.2f, 1.4f, 1.6f, 1.8f,
            1.3f, 1.5f, 1.7f, 1.9f,
            1.4f, 1.6f, 1.8f, 2.0f,
            1.5f, 1.7f, 1.9f, 1.6f
    };

    // 答题模式：每轮题数
    private static final int QUIZ_PER_ROUND = 4;
    private static final int QUIZ_ROUNDS = 3;
    private static final int QUIZ_TOTAL = QUIZ_PER_ROUND * QUIZ_ROUNDS;
    private static final int QUIZ_OPTIONS = 4;

    // 当前题（固定数组，零分配）
    private final String[] quizOptionText = new String[QUIZ_OPTIONS];
    private final int[] quizOptionValue = new int[QUIZ_OPTIONS];
    private int quizOptionCount = 0;
    private int quizAnswer = -1;
    private int quizFocus = 0;
    private int quizRound = 1;
    private int quizIndex = 0;
    private String quizStem = "";
    private boolean quizAnswered = false;
    private float quizFeedback = 0f;
    private boolean quizLastCorrect = false;

    // ---------- SDK ----------
    private final AppContext ctx;

    // ---------- Paint ----------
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

    // ---------- 页面状态 ----------
    private int page = PAGE_HOME;
    private int homeFocus = 0;          // 0 方向记忆库, 1 成语记忆库
    private int idiomModeFocus = 0;     // 0 闪卡, 1 答题
    private int playMode = MODE_SEQ;

    // ---------- 局内状态 ----------
    private final int[] slotNode = new int[WAREHOUSE];
    private final float[] slotStability = new float[WAREHOUSE];

    private int focus = 0;
    private int phase = PHASE_SELECT;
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
    private String hintText = null;
    private float hintTimer = 0f;

    private boolean panelOpen = false;

    private long lastFrame = 0L;
    private float acc = 0f;

    // ---------- 星级 ----------
    private int bestDir = 0;
    private int bestIdiomFlash = 0;
    private int bestIdiomQuiz = 0;

    // ---------- 答题模式临时 ----------
    private int quizRoundDone = 0;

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
        bestDir = readBest("best_dir");
        bestIdiomFlash = readBest("best_idiom_flash");
        bestIdiomQuiz = readBest("best_idiom_quiz");

        page = PAGE_HOME;
        homeFocus = 0;
        idiomModeFocus = 0;
        panelOpen = false;
        lastFrame = now;
        acc = 0f;
    }

    private int readBest(String key) {
        String v = ctx.saveGet(key);
        if (v == null) return 0;
        try {
            return Integer.parseInt(v);
        } catch (Exception e) {
            return 0;
        }
    }

    private void writeBest(String key, int value) {
        ctx.savePut(key, Integer.toString(value));
    }

    private int starsOf(int score) {
        if (score >= 3000) return 3;
        if (score >= 1500) return 2;
        if (score >= 500) return 1;
        return 0;
    }

    private void drawStars(Canvas canvas, float x, float y, int stars) {
        textMedium.setColor(ACCENT);
        StringBuilder sb = new StringBuilder();
        // 避免每帧 new：这里仅在首页/模式页低频调用，可接受；
        // 若要严格零分配，可改成固定字符串数组。
        for (int i = 0; i < 3; i++) {
            sb.append(i < stars ? "★" : "☆");
        }
        canvas.drawText(sb.toString(), x, y, textMedium);
    }

    // ================= draw =================

    @Override
    public void draw(Canvas canvas, long now) {
        float dt = Math.min(0.05f, Math.max(0f, (now - lastFrame) / 1000f));
        lastFrame = now;

        if (page == PAGE_PLAY && !panelOpen && state == STATE_PLAY) {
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

        canvas.drawColor(BACKGROUND);

        if (page == PAGE_HOME) {
            renderHome(canvas);
        } else if (page == PAGE_IDIOM_MODE) {
            renderIdiomMode(canvas);
        } else {
            renderPlay(canvas);
        }

        if (panelOpen) {
            renderInstruction(canvas);
        }
    }

    private void renderHome(Canvas canvas) {
        textBig.setColor(TEXT_PRIMARY);
        canvas.drawText(TITLE, 48f, 64f, textBig);
        textSmall.setColor(TEXT_SECONDARY);
        canvas.drawText(SUBTITLE, 48f, 100f, textSmall);

        drawHomeCard(canvas, 0, 180f, "方向记忆库", "方向序列闪卡", bestDir);
        drawHomeCard(canvas, 1, 460f, "成语记忆库", "闪卡 / 答题", Math.max(bestIdiomFlash, bestIdiomQuiz));

        textCenterSmall.setColor(TEXT_MUTED);
        canvas.drawText("上下选择 · OK 进入 · 菜单键说明 · 返回暂停", 640f, 680f, textCenterSmall);
    }

    private void drawHomeCard(Canvas canvas, int index, float y, String name, String sub, int best) {
        float x = 340f;
        float w = 600f;
        float h = 220f;

        fill.setColor(SURFACE);
        canvas.drawRoundRect(x, y, x + w, y + h, 18f, 18f, fill);

        if (homeFocus == index) {
            stroke.setColor(PRIMARY);
            canvas.drawRoundRect(x - 2f, y - 2f, x + w + 2f, y + h + 2f, 20f, 20f, stroke);
        }

        textMedium.setColor(TEXT_PRIMARY);
        canvas.drawText(name, x + 32f, y + 70f, textMedium);

        textSmall.setColor(TEXT_SECONDARY);
        canvas.drawText(sub, x + 32f, y + 112f, textSmall);

        drawStars(canvas, x + 32f, y + 170f, starsOf(best));

        textSmall.setColor(TEXT_MUTED);
        canvas.drawText("最高分 " + best, x + 220f, y + 170f, textSmall);
    }

    private void renderIdiomMode(Canvas canvas) {
        textBig.setColor(TEXT_PRIMARY);
        canvas.drawText("成语记忆库", 48f, 64f, textBig);
        textSmall.setColor(TEXT_SECONDARY);
        canvas.drawText("选择模式", 48f, 100f, textSmall);

        drawModeCard(canvas, 0, 300f, "闪卡模式", "成语 + 方向序列闪记", bestIdiomFlash);
        drawModeCard(canvas, 1, 460f, "答题模式", "先学成语卡，再选答案", bestIdiomQuiz);

        textCenterSmall.setColor(TEXT_MUTED);
        canvas.drawText("上下选择 · OK 开始 · 返回键回首页/暂停", 640f, 680f, textCenterSmall);
    }

    private void drawModeCard(Canvas canvas, int index, float y, String name, String sub, int best) {
        float x = 340f;
        float w = 600f;
        float h = 130f;

        fill.setColor(SURFACE);
        canvas.drawRoundRect(x, y, x + w, y + h, 16f, 16f, fill);

        if (idiomModeFocus == index) {
            stroke.setColor(PRIMARY);
            canvas.drawRoundRect(x - 2f, y - 2f, x + w + 2f, y + h + 2f, 18f, 18f, stroke);
        }

        textMedium.setColor(TEXT_PRIMARY);
        canvas.drawText(name, x + 28f, y + 52f, textMedium);

        textSmall.setColor(TEXT_SECONDARY);
        canvas.drawText(sub, x + 28f, y + 92f, textSmall);

        drawStars(canvas, x + 430f, y + 70f, starsOf(best));
    }

    private void renderPlay(Canvas canvas) {
        drawHud(canvas);

        if (playMode == MODE_IDIOM_QUIZ) {
            renderQuiz(canvas);
        } else {
            drawSlots(canvas);
            if (phase == PHASE_FLASH || phase == PHASE_INPUT) {
                drawInputPanel(canvas);
            }
        }

        if (hintTimer > 0f && hintText != null) {
            textCenterSmall.setColor(ACCENT);
            canvas.drawText(hintText, 640f, 620f, textCenterSmall);
        }

        drawBottomPrompt(canvas);

        if (state != STATE_PLAY) {
            renderResult(canvas);
        }
    }

    private void drawHud(Canvas canvas) {
        textBig.setColor(TEXT_PRIMARY);
        canvas.drawText(playTitle(), 48f, 64f, textBig);

        text.setColor(TEXT_PRIMARY);
        canvas.drawText(scoreText, 760f, 56f, text);
        canvas.drawText(timeText, 760f, 88f, text);
        canvas.drawText(coreText, 760f, 120f, text);

        textSmall.setColor(TEXT_MUTED);
        if (playMode == MODE_IDIOM_QUIZ) {
            canvas.drawText("第 " + quizRound + " 轮 · 第 " + (quizIndex + 1) + " 题", 1000f, 56f, textSmall);
        }
    }

    private String playTitle() {
        if (playMode == MODE_SEQ) return "方向序列";
        if (playMode == MODE_IDIOM_FLASH) return "成语闪卡";
        return "成语答题";
    }

    // ---------- 方向/成语闪卡共用 ----------

    private void drawSlots(Canvas canvas) {
        for (int i = 0; i < SLOTS; i++) {
            float x = SLOT_X0 + i * (SLOT_W + SLOT_GAP);
            float y = SLOT_Y;

            fill.setColor(SURFACE);
            canvas.drawRoundRect(x, y, x + SLOT_W, y + SLOT_H, 16f, 16f, fill);

            if (state == STATE_PLAY && phase == PHASE_SELECT && focus == i) {
                stroke.setColor(PRIMARY);
                canvas.drawRoundRect(x - 2f, y - 2f, x + SLOT_W + 2f, y + SLOT_H + 2f, 18f, 18f, stroke);
            } else if (phase != PHASE_SELECT && activeSlot == i) {
                stroke.setColor(ACCENT);
                canvas.drawRoundRect(x - 2f, y - 2f, x + SLOT_W + 2f, y + SLOT_H + 2f, 18f, 18f, stroke);
            }

            textSmall.setColor(TEXT_MUTED);
            canvas.drawText(SLOT_LABELS[i], x + 20f, y + 34f, textSmall);

            if (i == NEW_SLOT) {
                textMedium.setColor(TEXT_PRIMARY);
                canvas.drawText(playMode == MODE_SEQ ? "学习新节点" : "学习新成语", x + 20f, y + 150f, textMedium);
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
                canvas.drawText(nodeName(node), x + 20f, y + 95f, textMedium);

                fill.setColor(OUTLINE);
                canvas.drawRoundRect(x + 20f, y + 210f, x + SLOT_W - 20f, y + 226f, 6f, 6f, fill);

                float w = (SLOT_W - 40f) * slotStability[i] / 100f;
                if (w > 0f) {
                    if (slotStability[i] > 60f) fill.setColor(SUCCESS);
                    else if (slotStability[i] > 30f) fill.setColor(ACCENT);
                    else fill.setColor(ERROR);
                    canvas.drawRoundRect(x + 20f, y + 210f, x + 20f + w, y + 226f, 6f, 6f, fill);
                }

                if (phase == PHASE_SELECT) {
                    int[] seq = seqOf(node);
                    textMedium.setColor(TEXT_SECONDARY);
                    for (int j = 0; j < seq.length; j++) {
                        canvas.drawText(ARROW[seq[j]], x + 20f + j * 38f, y + 278f, textMedium);
                    }
                }
            }
        }
    }

    private String nodeName(int node) {
        return playMode == MODE_SEQ ? DIR_NAMES[node] : IDIOM_WORD[node];
    }

    private int[] seqOf(int node) {
        return playMode == MODE_SEQ ? DIR_SEQ[node] : IDIOM_SEQ[node];
    }

    private float decayOf(int node) {
        return playMode == MODE_SEQ ? DIR_DECAY[node] : IDIOM_DECAY[node];
    }

    private void drawInputPanel(Canvas canvas) {
        fill.setColor(SCRIM);
        canvas.drawRect(0f, 0f, 1280f, 720f, fill);

        fill.setColor(SURFACE_ELEVATED);
        canvas.drawRoundRect(360f, 200f, 920f, 520f, 18f, 18f, fill);

        textCenterTitle.setColor(TEXT_PRIMARY);
        canvas.drawText(nodeName(activeNode), 640f, 260f, textCenterTitle);

        if (playMode == MODE_IDIOM_FLASH) {
            textCenterSmall.setColor(TEXT_SECONDARY);
            canvas.drawText(IDIOM_MEANING[activeNode], 640f, 300f, textCenterSmall);
        }

        if (phase == PHASE_FLASH) {
            textCenter.setColor(TEXT_SECONDARY);
            canvas.drawText("记住这个序列", 640f, 340f, textCenter);

            int[] seq = seqOf(activeNode);
            float start = 640f - (seq.length - 1) * 45f;
            textCenterBig.setColor(PRIMARY);
            for (int i = 0; i < seq.length; i++) {
                canvas.drawText(ARROW[seq[i]], start + i * 90f, 430f, textCenterBig);
            }

            float w = 260f * Math.max(0f, flashRemain / 1.5f);
            fill.setColor(OUTLINE);
            canvas.drawRoundRect(510f, 470f, 770f, 484f, 7f, 7f, fill);
            if (w > 0f) {
                fill.setColor(ACCENT);
                canvas.drawRoundRect(510f, 470f, 510f + w, 484f, 7f, 7f, fill);
            }
        } else {
            textCenter.setColor(TEXT_SECONDARY);
            canvas.drawText("按相同方向输入", 640f, 350f, textCenter);

            int[] seq = seqOf(activeNode);
            float start = 640f - (seq.length - 1) * 28f;
            for (int i = 0; i < seq.length; i++) {
                if (i < inputPos) {
                    fill.setColor(PRIMARY);
                    canvas.drawCircle(start + i * 56f, 430f, 14f, fill);
                } else {
                    stroke.setColor(OUTLINE);
                    canvas.drawCircle(start + i * 56f, 430f, 14f, stroke);
                }
            }
        }
    }

    // ---------- 成语答题 ----------

    private void renderQuiz(Canvas canvas) {
        // 题干
        fill.setColor(SURFACE);
        canvas.drawRoundRect(40f, 150f, 1240f, 260f, 16f, 16f, fill);

        textCenter.setColor(TEXT_PRIMARY);
        if (quizStem != null && quizStem.length() > 0) {
            canvas.drawText(quizStem, 640f, 215f, textCenter);
        } else {
            canvas.drawText("准备出题", 640f, 215f, textCenter);
        }

        // 选项 2x2
        float[] xs = {180f, 660f, 180f, 660f};
        float[] ys = {310f, 310f, 430f, 430f};
        float w = 440f;
        float h = 96f;

        for (int i = 0; i < QUIZ_OPTIONS; i++) {
            float x = xs[i];
            float y = ys[i];

            fill.setColor(SURFACE_ELEVATED);
            canvas.drawRoundRect(x, y, x + w, y + h, 14f, 14f, fill);

            if (quizFocus == i) {
                stroke.setColor(PRIMARY);
                canvas.drawRoundRect(x - 2f, y - 2f, x + w + 2f, y + h + 2f, 16f, 16f, stroke);
            }

            if (quizAnswered && i == quizAnswer) {
                stroke.setColor(SUCCESS);
                canvas.drawRoundRect(x - 2f, y - 2f, x + w + 2f, y + h + 2f, 16f, 16f, stroke);
            }

            textCenter.setColor(i < quizOptionCount ? TEXT_PRIMARY : TEXT_MUTED);
            String label = i < quizOptionCount ? quizOptionText[i] : "—";
            canvas.drawText(label, x + w / 2f, y + 58f, textCenter);
        }

        if (quizAnswered) {
            textCenterSmall.setColor(quizLastCorrect ? SUCCESS : ERROR);
            canvas.drawText(quizLastCorrect ? "答对，稳定度回补" : "答错，稳定度下降", 640f, 580f, textCenterSmall);
        }
    }

    private void prepareQuizQuestion() {
        int idx = (quizRound - 1) * QUIZ_PER_ROUND + quizIndex;
        if (idx >= IDIOM_COUNT) idx = idx % IDIOM_COUNT;

        quizAnswer = idx;
        quizStem = "哪句成语表示：" + IDIOM_MEANING[idx];
        quizFocus = 0;
        quizAnswered = false;
        quizFeedback = 0f;
        quizLastCorrect = false;

        // 固定 4 个选项：正确答案 + 3 个干扰项（按固定步长取，避免随机分配）
        int a = idx;
        int b = (idx + 3) % IDIOM_COUNT;
        int c = (idx + 7) % IDIOM_COUNT;
        int d = (idx + 11) % IDIOM_COUNT;

        quizOptionValue[0] = a;
        quizOptionValue[1] = b;
        quizOptionValue[2] = c;
        quizOptionValue[3] = d;

        // 正确答案固定在随机槽：用题号做一个简单轮换，避免总是第 1 个
        int correctSlot = (idx + quizRound) % QUIZ_OPTIONS;
        int other = 0;
        for (int i = 0; i < QUIZ_OPTIONS; i++) {
            if (i == correctSlot) {
                quizOptionText[i] = IDIOM_WORD[a];
            } else {
                int v = (other == 0) ? b : (other == 1 ? c : d);
                quizOptionText[i] = IDIOM_WORD[v];
                other++;
            }
        }
        quizOptionCount = QUIZ_OPTIONS;
        quizAnswer = correctSlot;
    }

    private void answerQuiz(int option) {
        if (quizAnswered) return;
        quizAnswered = true;
        quizLastCorrect = (option == quizAnswer);
        if (quizLastCorrect) {
            core = Math.min(100, core + 2);
            addScore(80);
            setHint("答对");
        } else {
            core -= 8;
            if (core < 0) core = 0;
            addScore(0);
            setHint("答错");
        }
        coreText = "核心 " + core;
        if (core <= 0) {
            endGame(false);
        }
    }

    private void nextQuizQuestion() {
        quizAnswered = false;
        quizIndex++;
        if (quizIndex >= QUIZ_PER_ROUND) {
            quizIndex = 0;
            quizRound++;
            if (quizRound > QUIZ_ROUNDS) {
                endGame(true);
                return;
            }
            // 新轮次：给一次回补机会
            for (int i = 0; i < WAREHOUSE; i++) {
                if (slotNode[i] >= 0) {
                    slotStability[i] = Math.min(100f, slotStability[i] + 10f);
                }
            }
        }
        prepareQuizQuestion();
    }

    // ---------- 底部提示与结果 ----------

    private void drawBottomPrompt(Canvas canvas) {
        textCenterSmall.setColor(TEXT_MUTED);
        if (playMode == MODE_IDIOM_QUIZ) {
            if (quizAnswered) {
                canvas.drawText("OK 下一题 · 返回暂停", 640f, 680f, textCenterSmall);
            } else {
                canvas.drawText("方向选择选项 · OK 确认 · 返回暂停", 640f, 680f, textCenterSmall);
            }
        } else if (phase == PHASE_SELECT) {
            canvas.drawText("左右选择 · OK 学习/复习 · 菜单键说明 · 返回暂停", 640f, 680f, textCenterSmall);
        } else if (phase == PHASE_FLASH) {
            canvas.drawText("记住序列，马上开始输入", 640f, 680f, textCenterSmall);
        } else {
            canvas.drawText("按方向键输入刚才的序列", 640f, 680f, textCenterSmall);
        }
    }

    private void renderResult(Canvas canvas) {
        fill.setColor(SCRIM);
        canvas.drawRect(0f, 0f, 1280f, 720f, fill);

        fill.setColor(SURFACE_ELEVATED);
        canvas.drawRoundRect(340f, 200f, 940f, 520f, 18f, 18f, fill);

        textCenterTitle.setColor(state == STATE_WIN ? SUCCESS : ERROR);
        canvas.drawText(state == STATE_WIN ? "胜利" : "失败", 640f, 280f, textCenterTitle);

        textCenter.setColor(TEXT_PRIMARY);
        canvas.drawText(scoreText, 640f, 350f, textCenter);

        textCenterSmall.setColor(TEXT_SECONDARY);
        canvas.drawText("按 OK 再来一局", 640f, 460f, textCenterSmall);
        canvas.drawText("按返回键回首页/暂停", 640f, 500f, textCenterSmall);
    }

    private void renderInstruction(Canvas canvas) {
        fill.setColor(SCRIM);
        canvas.drawRect(0f, 0f, 1280f, 720f, fill);

        fill.setColor(SURFACE_ELEVATED);
        canvas.drawRoundRect(150f, 80f, 1130f, 640f, 18f, 18f, fill);

        textCenterTitle.setColor(PRIMARY);
        canvas.drawText("玩法说明", 640f, 150f, textCenterTitle);

        text.setColor(TEXT_PRIMARY);
        canvas.drawText("首页选择记忆库：方向记忆库 / 成语记忆库。", 210f, 220f, text);
        canvas.drawText("方向记忆库：闪记方向序列，再按相同方向复现。", 210f, 262f, text);
        canvas.drawText("成语记忆库：闪卡模式记成语+方向序列；", 210f, 304f, text);
        canvas.drawText("答题模式先学成语卡，再在仓库槽里选正确成语。", 210f, 346f, text);
        canvas.drawText("答对回补稳定度，答错扣稳定度；稳定度归零会遗忘并扣核心。", 210f, 388f, text);
        canvas.drawText("核心归零失败；撑到倒计时结束或完成轮次即胜利。", 210f, 430f, text);
        canvas.drawText("左右选槽，上下选答案，OK 确认；菜单键开关说明，返回键暂停。", 210f, 472f, text);

        textCenterSmall.setColor(TEXT_MUTED);
        canvas.drawText("OK 关闭 · 菜单键开关说明", 640f, 600f, textCenterSmall);
    }

    // ================= update =================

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

        if (playMode == MODE_IDIOM_QUIZ) {
            if (quizAnswered) return;
            // 答题模式：核心缓慢下降，答对回补；时间到也胜利
            core -= 2f * dt;
            if (core < 0) core = 0;
            coreText = "核心 " + core;
            if (core <= 0) {
                endGame(false);
                return;
            }
            return;
        }

        if (phase == PHASE_FLASH) {
            flashRemain -= dt;
            if (flashRemain <= 0f) {
                phase = PHASE_INPUT;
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

            slotStability[i] -= decayOf(node) * mult * dt;
            if (slotStability[i] <= 0f) {
                forgetSlot(i);
                if (state != STATE_PLAY) return;
            }
        }
    }

    private void forgetSlot(int slot) {
        int node = slotNode[slot];
        if (node < 0) return;

        slotNode[slot] = -1;
        slotStability[slot] = 0f;
        core -= 20;
        if (core < 0) core = 0;
        coreText = "核心 " + core;
        setHint("遗忘了：" + nodeName(node));

        if (core <= 0) {
            endGame(false);
        }
    }

    // ================= input =================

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

        if (page == PAGE_HOME) {
            return handleHomeKey(action);
        }
        if (page == PAGE_IDIOM_MODE) {
            return handleIdiomModeKey(action);
        }
        return handlePlayKey(action, now);
    }

    private boolean handleHomeKey(String action) {
        if (InputActions.MOVE_UP.equals(action)) {
            if (homeFocus > 0) homeFocus--;
            return true;
        }
        if (InputActions.MOVE_DOWN.equals(action)) {
            if (homeFocus < 1) homeFocus++;
            return true;
        }
        if (InputActions.CONFIRM.equals(action)) {
            if (homeFocus == 0) {
                playMode = MODE_SEQ;
                startRound();
            } else {
                page = PAGE_IDIOM_MODE;
                idiomModeFocus = 0;
            }
            return true;
        }
        if (InputActions.MOVE_LEFT.equals(action) || InputActions.MOVE_RIGHT.equals(action)) {
            return true;
        }
        return false;
    }

    private boolean handleIdiomModeKey(String action) {
        if (InputActions.MOVE_UP.equals(action)) {
            if (idiomModeFocus > 0) idiomModeFocus--;
            return true;
        }
        if (InputActions.MOVE_DOWN.equals(action)) {
            if (idiomModeFocus < 1) idiomModeFocus++;
            return true;
        }
        if (InputActions.CONFIRM.equals(action)) {
            playMode = idiomModeFocus == 0 ? MODE_IDIOM_FLASH : MODE_IDIOM_QUIZ;
            startRound();
            return true;
        }
        if (InputActions.MOVE_LEFT.equals(action) || InputActions.MOVE_RIGHT.equals(action)) {
            return true;
        }
        return false;
    }

    private void startRound() {
        page = PAGE_PLAY;
        state = STATE_PLAY;
        phase = PHASE_SELECT;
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

        scoreText = "分数 0";
        timeText = "时间 75";
        coreText = "核心 100";

        quizRound = 1;
        quizIndex = 0;
        quizAnswered = false;
        if (playMode == MODE_IDIOM_QUIZ) {
            prepareQuizQuestion();
        }
    }

    private boolean handlePlayKey(String action, long now) {
        if (state != STATE_PLAY) {
            if (InputActions.CONFIRM.equals(action)) {
                startRound();
                return true;
            }
            return false;
        }

        if (playMode == MODE_IDIOM_QUIZ) {
            return handleQuizKey(action);
        }

        if (cooldown > 0f) return true;

        if (phase == PHASE_FLASH) return true;

        if (phase == PHASE_INPUT) {
            int d = dirOf(action);
            if (d >= 0) handleInput(d);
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

    private boolean handleQuizKey(String action) {
        if (quizAnswered) {
            if (InputActions.CONFIRM.equals(action)) {
                nextQuizQuestion();
                return true;
            }
            return true;
        }

        if (InputActions.MOVE_LEFT.equals(action)) {
            if (quizFocus % 2 == 1) quizFocus--;
            return true;
        }
        if (InputActions.MOVE_RIGHT.equals(action)) {
            if (quizFocus % 2 == 0) quizFocus++;
            return true;
        }
        if (InputActions.MOVE_UP.equals(action)) {
            if (quizFocus >= 2) quizFocus -= 2;
            return true;
        }
        if (InputActions.MOVE_DOWN.equals(action)) {
            if (quizFocus < 2) quizFocus += 2;
            return true;
        }
        if (InputActions.CONFIRM.equals(action)) {
            answerQuiz(quizFocus);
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
        phase = PHASE_FLASH;
        flashRemain = playMode == MODE_SEQ ? 1.5f : 1.8f;
        inputPos = 0;
    }

    private void startReview(int slot) {
        activeSlot = slot;
        activeNode = slotNode[slot];
        activeIsLearning = false;
        phase = PHASE_FLASH;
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
        int[] seq = seqOf(activeNode);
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

        phase = PHASE_SELECT;
        activeSlot = -1;
        inputPos = 0;
        cooldown = 0f;

        if (learning) {
            slotNode[slot] = node;
            slotStability[slot] = 70f;
            addScore(100);
            nextNode = (nextNode + 1) % (playMode == MODE_SEQ ? DIR_NAMES.length : IDIOM_COUNT);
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

        phase = PHASE_SELECT;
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

    private void addScore(int v) {
        score += v;
        scoreText = "分数 " + score;
    }

    private void endGame(boolean win) {
        if (state != STATE_PLAY) return;

        state = win ? STATE_WIN : STATE_LOSE;
        score += core * 5;
        scoreText = "分数 " + score;

        if (playMode == MODE_SEQ) {
            if (score > bestDir) {
                bestDir = score;
                writeBest("best_dir", bestDir);
            }
        } else if (playMode == MODE_IDIOM_FLASH) {
            if (score > bestIdiomFlash) {
                bestIdiomFlash = score;
                writeBest("best_idiom_flash", bestIdiomFlash);
            }
        } else {
            if (score > bestIdiomQuiz) {
                bestIdiomQuiz = score;
                writeBest("best_idiom_quiz", bestIdiomQuiz);
            }
        }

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
        // 最高分已在 endGame 写入 save/bestScore；无需额外处理。
    }
}