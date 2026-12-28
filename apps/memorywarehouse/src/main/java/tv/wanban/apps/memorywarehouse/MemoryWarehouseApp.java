package tv.wanban.apps.memorywarehouse;

import android.graphics.Canvas;
import android.graphics.Paint;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;

import static tv.wanban.sdk.AppPalette.*;

/**
 * 记忆仓库 v0.3。
 * 首页：方向记忆库（方向序列闪卡）/ 成语记忆库（答题模式）。
 * 返回键不声明 cancel，由宿主弹统一暂停面板。
 */
public final class MemoryWarehouseApp implements GameApp {

    // ---------- 页面 ----------
    private static final int PAGE_HOME = 0;
    private static final int PAGE_PLAY = 1;

    // ---------- 玩法模式 ----------
    private static final int MODE_SEQ = 0;         // 方向序列闪卡
    private static final int MODE_IDIOM_QUIZ = 1;  // 成语答题

    // ---------- 局内状态 ----------
    private static final int STATE_PLAY = 0;
    private static final int STATE_WIN = 1;
    private static final int STATE_LOSE = 2;

    // ---------- 闪卡输入阶段 ----------
    private static final int PHASE_SELECT = 0;
    private static final int PHASE_FLASH = 1;
    private static final int PHASE_INPUT = 2;

    // ---------- 常量 ----------
    private static final int WAREHOUSE = 4;
    private static final int SLOTS = 5;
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
    private static final String[] STAR_TEXT = {"☆☆☆", "★☆☆", "★★☆", "★★★"};

    // ---------- 方向记忆库内容 ----------
    private static final int DIR_COUNT = 12;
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

    // 答题模式
    private static final int QUIZ_PER_ROUND = 4;
    private static final int QUIZ_ROUNDS = 3;
    private static final int QUIZ_TOTAL = QUIZ_PER_ROUND * QUIZ_ROUNDS;
    private static final int QUIZ_OPTIONS = 4;
    private static final float QUIZ_TIME_PER_Q = 30f;

    // 答题临时（固定数组，零分配）
    private final String[] quizOptionText = new String[QUIZ_OPTIONS];
    private final int[] quizOptionValue = new int[QUIZ_OPTIONS];
    private int quizOptionCount = 0;
    private int quizAnswer = -1;
    private int quizFocus = 0;
    private int quizRound = 1;
    private int quizIndex = 0;
    private boolean quizAnswered = false;
    private boolean quizLastCorrect = false;
    private int quizCorrectCount = 0;
    private float quizTimeLeft = QUIZ_TIME_PER_Q;
    private float quizElapsed = 0f;
    private int lastQuizSec = 30;
    private String quizTimerText = "本题 30";
    private String quizStem = "";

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
    private int homeFocus = 0;   // 0 方向记忆库, 1 成语记忆库
    private int playMode = MODE_SEQ;

    // ---------- 局内状态（闪卡） ----------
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
    private String resultDetail = null;

    private boolean panelOpen = false;

    private long lastFrame = 0L;
    private float acc = 0f;

    // ---------- 星级 ----------
    private int bestDir = 0;
    private int bestIdiomQuiz = 0;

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
        bestIdiomQuiz = readBest("best_idiom_quiz");

        page = PAGE_HOME;
        homeFocus = 0;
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

    private int starsOf(int value, int mode) {
        if (mode == MODE_SEQ) {
            if (value >= 3000) return 3;
            if (value >= 1500) return 2;
            if (value >= 500) return 1;
        } else {
            // 答题模式：答对 80/题，满分约 960 + 核心加成 500 ≈ 1460
            if (value >= 1000) return 3;
            if (value >= 700) return 2;
            if (value >= 400) return 1;
        }
        return 0;
    }

    private void drawStars(Canvas canvas, float x, float y, int stars) {
        textMedium.setColor(ACCENT);
        int s = stars < 0 ? 0 : (Math.min(stars, 3));
        canvas.drawText(STAR_TEXT[s], x, y, textMedium);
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

        drawHomeCard(canvas, 0, 200f, "方向记忆库", "方向序列闪卡", bestDir, MODE_SEQ);
        drawHomeCard(canvas, 1, 470f, "成语记忆库", "答题模式", bestIdiomQuiz, MODE_IDIOM_QUIZ);

        textCenterSmall.setColor(TEXT_MUTED);
        canvas.drawText("上下选择 · OK 进入 · 菜单键说明 · 返回暂停", 640f, 680f, textCenterSmall);
    }

    private void drawHomeCard(Canvas canvas, int index, float y,
                              String name, String sub, int best, int mode) {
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

        drawStars(canvas, x + 32f, y + 170f, starsOf(best, mode));

        textSmall.setColor(TEXT_MUTED);
        canvas.drawText("最高分 " + best, x + 220f, y + 170f, textSmall);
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
        if (playMode == MODE_IDIOM_QUIZ) {
            canvas.drawText(quizTimerText, 760f, 88f, text);
        } else {
            canvas.drawText(timeText, 760f, 88f, text);
        }
        canvas.drawText(coreText, 760f, 120f, text);

        textSmall.setColor(TEXT_MUTED);
        if (playMode == MODE_IDIOM_QUIZ) {
            canvas.drawText("第 " + quizRound + " 轮 · 第 " + (quizIndex + 1) + " 题",
                    1000f, 56f, textSmall);
        }
    }

    private String playTitle() {
        return playMode == MODE_SEQ ? "方向序列" : "成语答题";
    }

    // ---------- 闪卡渲染 ----------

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
                canvas.drawText(DIR_NAMES[node], x + 20f, y + 95f, textMedium);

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
                    int[] seq = DIR_SEQ[node];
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
        canvas.drawRoundRect(360f, 200f, 920f, 520f, 18f, 18f, fill);

        textCenterTitle.setColor(TEXT_PRIMARY);
        canvas.drawText(DIR_NAMES[activeNode], 640f, 270f, textCenterTitle);

        if (phase == PHASE_FLASH) {
            textCenter.setColor(TEXT_SECONDARY);
            canvas.drawText("记住这个序列", 640f, 330f, textCenter);

            int[] seq = DIR_SEQ[activeNode];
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

            int[] seq = DIR_SEQ[activeNode];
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

    // ---------- 答题渲染 ----------

    private void renderQuiz(Canvas canvas) {
        fill.setColor(SURFACE);
        canvas.drawRoundRect(40f, 150f, 1240f, 260f, 16f, 16f, fill);

        textCenter.setColor(TEXT_PRIMARY);
        if (quizStem != null && quizStem.length() > 0) {
            canvas.drawText(quizStem, 640f, 215f, textCenter);
        } else {
            canvas.drawText("准备出题", 640f, 215f, textCenter);
        }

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
            String msg = quizLastCorrect ? "答对" : "答错或超时";
            canvas.drawText(msg, 640f, 580f, textCenterSmall);
        } else {
            // 本题倒计时进度条
            float w2 = 520f * Math.max(0f, quizTimeLeft / QUIZ_TIME_PER_Q);
            fill.setColor(OUTLINE);
            canvas.drawRoundRect(380f, 560f, 900f, 576f, 8f, 8f, fill);
            if (w2 > 0f) {
                fill.setColor(quizTimeLeft < 8f ? ERROR : (quizTimeLeft < 15f ? ACCENT : PRIMARY));
                canvas.drawRoundRect(380f, 560f, 380f + w2, 576f, 8f, 8f, fill);
            }
        }
    }

    private void prepareQuizQuestion() {
        int idx = (quizRound - 1) * QUIZ_PER_ROUND + quizIndex;
        if (idx >= IDIOM_COUNT) idx = idx % IDIOM_COUNT;

        quizAnswer = idx;
        quizStem = "哪句成语表示：" + IDIOM_MEANING[idx];
        quizFocus = 0;
        quizAnswered = false;
        quizLastCorrect = false;
        quizTimeLeft = QUIZ_TIME_PER_Q;
        lastQuizSec = (int) QUIZ_TIME_PER_Q;
        quizTimerText = "本题 " + lastQuizSec;

        int a = idx;
        int b = (idx + 3) % IDIOM_COUNT;
        int c = (idx + 7) % IDIOM_COUNT;
        int d = (idx + 11) % IDIOM_COUNT;

        int correctSlot = (idx + quizRound) % QUIZ_OPTIONS;
        int other = 0;
        for (int i = 0; i < QUIZ_OPTIONS; i++) {
            if (i == correctSlot) {
                quizOptionValue[i] = a;
                quizOptionText[i] = IDIOM_WORD[a];
            } else {
                int v = (other == 0) ? b : (other == 1 ? c : d);
                quizOptionValue[i] = v;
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
            quizCorrectCount++;
            core = Math.min(100, core + 2);
            addScore(80);
            setHint("答对");
        } else {
            core -= 10;
            if (core < 0) core = 0;
            setHint(option < 0 ? "超时" : "答错");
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
        }
        prepareQuizQuestion();
    }

    // ---------- 底部提示 / 结果 ----------

    private void drawBottomPrompt(Canvas canvas) {
        textCenterSmall.setColor(TEXT_MUTED);
        if (playMode == MODE_IDIOM_QUIZ) {
            if (quizAnswered) {
                canvas.drawText("OK 下一题 · 返回暂停", 640f, 680f, textCenterSmall);
            } else {
                canvas.drawText("方向选择选项 · OK 确认 · 每题 30 秒 · 返回暂停",
                        640f, 680f, textCenterSmall);
            }
        } else if (phase == PHASE_SELECT) {
            canvas.drawText("左右选择 · OK 学习/复习 · 菜单键说明 · 返回暂停",
                    640f, 680f, textCenterSmall);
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
        canvas.drawRoundRect(340f, 180f, 940f, 540f, 18f, 18f, fill);

        textCenterTitle.setColor(state == STATE_WIN ? SUCCESS : ERROR);
        canvas.drawText(state == STATE_WIN ? "胜利" : "失败", 640f, 260f, textCenterTitle);

        textCenter.setColor(TEXT_PRIMARY);
        canvas.drawText(scoreText, 640f, 330f, textCenter);

        if (resultDetail != null) {
            textCenterSmall.setColor(TEXT_SECONDARY);
            canvas.drawText(resultDetail, 640f, 380f, textCenterSmall);
        }

        textCenterSmall.setColor(TEXT_SECONDARY);
        canvas.drawText("按 OK 再来一局", 640f, 460f, textCenterSmall);
        canvas.drawText("按返回键回大厅暂停", 640f, 500f, textCenterSmall);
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
        canvas.drawText("方向记忆库：闪记方向序列，再按相同方向复现；", 210f, 262f, text);
        canvas.drawText("仓库节点持续遗忘，稳定度归零会丢失并扣核心。", 210f, 304f, text);
        canvas.drawText("成语记忆库：每题 30 秒，方向选择选项，OK 确认。", 210f, 346f, text);
        canvas.drawText("答对回补核心，答错或超时扣核心；共 3 轮 12 题。", 210f, 388f, text);
        canvas.drawText("核心归零失败；方向模式撑到时间结束胜利，", 210f, 430f, text);
        canvas.drawText("答题模式答完 12 题胜利，并统计答题总耗时。", 210f, 472f, text);
        canvas.drawText("菜单键开关说明，返回键暂停。", 210f, 514f, text);

        textCenterSmall.setColor(TEXT_MUTED);
        canvas.drawText("OK 关闭 · 菜单键开关说明", 640f, 600f, textCenterSmall);
    }

    // ================= update =================

    private void update(float dt) {
        if (hintTimer > 0f) hintTimer -= dt;

        if (playMode == MODE_IDIOM_QUIZ) {
            if (quizAnswered) return;
            quizTimeLeft -= dt;
            quizElapsed += dt;
            if (quizTimeLeft <= 0f) {
                quizTimeLeft = 0f;
                lastQuizSec = 0;
                quizTimerText = "本题 0";
                answerQuiz(-1);
                return;
            }
            int sec = (int) Math.ceil(quizTimeLeft);
            if (sec != lastQuizSec) {
                lastQuizSec = sec;
                quizTimerText = "本题 " + sec;
            }
            return;
        }

        // 闪卡模式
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

            slotStability[i] -= DIR_DECAY[node] * mult * dt;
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
        setHint("遗忘了：" + DIR_NAMES[node]);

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
            playMode = (homeFocus == 0) ? MODE_SEQ : MODE_IDIOM_QUIZ;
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
        resultDetail = null;

        scoreText = "分数 0";
        timeText = "时间 75";
        coreText = "核心 100";

        quizRound = 1;
        quizIndex = 0;
        quizAnswered = false;
        quizLastCorrect = false;
        quizCorrectCount = 0;
        quizElapsed = 0f;
        quizTimeLeft = QUIZ_TIME_PER_Q;
        lastQuizSec = (int) QUIZ_TIME_PER_Q;
        quizTimerText = "本题 " + lastQuizSec;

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
        flashRemain = 1.5f;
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
        int[] seq = DIR_SEQ[activeNode];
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
            nextNode = (nextNode + 1) % DIR_COUNT;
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

        if (playMode == MODE_IDIOM_QUIZ) {
            int sec = (int) Math.ceil(quizElapsed);
            resultDetail = "答对 " + quizCorrectCount + "/" + QUIZ_TOTAL
                    + " · 用时 " + sec + " 秒";
            if (score > bestIdiomQuiz) {
                bestIdiomQuiz = score;
                writeBest("best_idiom_quiz", bestIdiomQuiz);
            }
        } else {
            resultDetail = null;
            if (score > bestDir) {
                bestDir = score;
                writeBest("best_dir", bestDir);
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
        // 最高分已在 endGame 写入 save/bestScore。
    }
}