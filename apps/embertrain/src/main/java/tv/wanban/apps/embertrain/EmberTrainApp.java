package tv.wanban.apps.embertrain;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;

/**
 * 玩伴 TV · 余烬列车 V2（故事驱动生存冒险）
 *
 * <p>UI 沿用本地 v2 设计稿骨架：顶部状态条、左侧危险阈值物资竖列、
 * 右上车厢日志、右下行动列表；独立火光/废土配色，不沿用大厅配色。
 * 玩法按 V2 重构：行动驱动时段、五幕事件链、节点探索、乘员分工、
 * 分部件修车、熄火抢救与多结局；中途存档经 save 能力落盘。
 *
 * <p>交互：上下选择、OK 确认；事件选项上下排列；返回键由宿主弹暂停。
 * 热路径零分配：所有字符串与排版缓存只在状态变更时刷新。
 */
public final class EmberTrainApp implements GameApp {

    private static final String ACT_UP = "move.up";
    private static final String ACT_DOWN = "move.down";
    private static final String ACT_CONFIRM = "confirm";
    private static final String SAVE_KEY = "journey";

    // 配色（与本地 v2 设计稿一致）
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
    private static final int ROW_STEP = 65;
    private static final int ROW_H = 59;
    private static final int SUB_STEP = 68;
    private static final int SUB_H = 61;

    private static final String[] RESOURCE_NAMES = {
            "燃料", "食物", "零件", "温度", "乘员", "士气"
    };
    private static final String[] RESOURCE_LIMITS = {
            "危险 ≤ 2", "危险 ≤ 2", "危险 ≤ 1", "危险 ≤ 3", "每时段耗 1 食物", "线索 0 · 车况 0/3"
    };
    private static final int[] DANGER_THRESHOLDS = {2, 2, 1, 3, -1, 3};

    private final AppContext ctx;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tmpRect = new RectF();
    private final EmberTrainState state = new EmberTrainState();

    private int lastVersion = -1;
    private int best;
    private boolean pendingConfirm;

    // 缓存文本，draw 内只读取，不拼接、不分配
    private final String[] resValues = new String[6];
    private final String[] resLimits = new String[6];
    private final boolean[] resDanger = new boolean[6];
    private final String[] rowNames = new String[7];
    private final String[] rowActions = new String[7];
    private final String[] rowEffects = new String[7];
    private final String[] rowStates = new String[7];
    private final boolean[] rowFocused = new boolean[7];
    private final boolean[] rowLocked = new boolean[7];
    private final boolean[] rowBad = new boolean[7];
    private final String[] eventLines = new String[3];
    private final String[] eventOptCache = new String[4];
    private final String[] eventEffCache = new String[4];
    private final boolean[] eventEnabledCache = new boolean[4];
    private final boolean[] eventFocused = new boolean[4];

    private String dayText = "";
    private String actText = "";
    private String barNote = "";
    private String bestText = "";
    private String logText = "";
    private String logCompact = "";
    private String hintText = "";
    private String sectionTitle = "";
    private String sectionHint = "";
    private String eventHead = "";
    private String eventCost = "";
    private String endLabel = "";
    private String endTitle = "";
    private String endLine1 = "";
    private String endLine2 = "";
    private String endReason = "";
    private String endScore = "";
    private String endBest = "";
    private String endTurn = "";
    private String endClues = "";
    private String saveTitle = "";
    private String saveHint = "";
    private int rowCount;
    private int eventCount;
    private float actRatio;

    public EmberTrainApp(AppContext ctx) {
        this.ctx = ctx;
        stroke.setStyle(Paint.Style.STROKE);
        text.setStyle(Paint.Style.FILL);
        text.setTextAlign(Paint.Align.LEFT);
    }

    @Override
    public void start(long now) {
        best = ctx.bestScore();
        String saved = ctx.saveGet(SAVE_KEY);
        state.savedData = saved;
        if (saved != null && saved.length() >= 30) {
            state.screen = EmberTrainState.SCREEN_SAVE;
            state.focus = 0;
            state.log = "上次旅程停在炉边，火光还在。";
            state.version++;
        } else {
            state.newGame();
        }
        syncCache();
    }

    @Override
    public void draw(Canvas c, long now) {
        if (pendingConfirm) {
            pendingConfirm = false;
            handleConfirm();
        }
        if (state.version != lastVersion) {
            syncCache();
        }
        render(c);
    }

    private void handleConfirm() {
        int before = state.version;
        if (state.screen == EmberTrainState.SCREEN_SAVE) {
            int pick = state.focus;
            if (pick == 0) {
                if (!state.deserialize(state.savedData)) state.newGame();
            } else {
                state.newGame();
            }
        } else {
            state.confirm();
        }
        if (state.version == before) return;

        // 存档只在主场景 / 非结局时写，状态变化才落盘
        if (state.gameOver) {
            ctx.saveRemove(SAVE_KEY);
            ctx.submitScore(state.score);
            best = ctx.bestScore();
        } else if (state.screen != EmberTrainState.SCREEN_EVENT
                && state.screen != EmberTrainState.SCREEN_SAVE) {
            ctx.savePut(SAVE_KEY, state.serialize());
        }
        syncCache();
    }

    // ---- 缓存刷新（仅状态变化时执行，允许字符串拼接） ----

    private void syncCache() {
        lastVersion = state.version;
        dayText = "第 " + state.turn + " 时段 · 无名站台";
        actText = state.actName();
        actRatio = state.gameOver ? 1f : (state.act + 1) / 6f;
        barNote = "每行动一次推进一时段 · 线索 " + state.clues
                + " · 车况 " + state.repairedCount + "/3";
        bestText = "最高 " + Math.max(best, state.score);

        resValues[0] = String.valueOf(state.fuel);
        resValues[1] = String.valueOf(state.food);
        resValues[2] = String.valueOf(state.parts);
        resValues[3] = state.crewCount() + " / 3";
        resValues[4] = state.warmth + " / 10";
        resValues[5] = state.morale + " / 10";
        for (int i = 0; i < 6; i++) {
            resLimits[i] = RESOURCE_LIMITS[i];
            int threshold = DANGER_THRESHOLDS[i];
            resDanger[i] = threshold >= 0 && valueAt(i) <= threshold;
        }
        resLimits[4] = "每时段耗 " + state.foodNeed() + " 食物";
        resLimits[5] = "线索 " + state.clues + " · 车况 " + state.repairedCount + "/3";
        resDanger[0] = state.fuel <= 2;
        resDanger[1] = state.food <= 2;
        resDanger[2] = state.parts <= 1;
        resDanger[3] = state.warmth <= 3;
        resDanger[4] = false;
        resDanger[5] = state.morale <= 3;

        logText = fit(state.log, MAIN_W - 38, 24);
        logCompact = fit(state.log, MAIN_W - 38, 22);
        hintText = fit(state.hint, MAIN_W - 38, 19);
        sectionHint = "上下选择   ·   OK 确认   ·   返回暂停";

        switch (state.screen) {
            case EmberTrainState.SCREEN_MAIN:
                sectionTitle = "行动";
                rowCount = EmberTrainState.MAIN_COUNT;
                for (int i = 0; i < rowCount; i++) {
                    rowNames[i] = fit(state.mainNames[i], 210, 24);
                    rowActions[i] = fit(state.mainActions[i], 400, 19);
                    rowEffects[i] = fit(state.mainEffects[i], 580, 18);
                    rowStates[i] = state.mainStates[i];
                    rowFocused[i] = i == state.focus;
                    rowLocked[i] = state.mainLocked[i];
                    rowBad[i] = state.mainDanger[i];
                }
                break;

            case EmberTrainState.SCREEN_NODE:
                sectionTitle = "探索节点";
                rowCount = EmberTrainState.NODE_COUNT + 1;
                for (int i = 0; i < EmberTrainState.NODE_COUNT; i++) {
                    rowNames[i] = fit(EmberTrainState.NODE_NAMES[i], 210, 24);
                    rowActions[i] = fit(state.nodeCost[i], 400, 19);
                    rowEffects[i] = fit(state.nodeYield[i], 580, 18);
                    rowStates[i] = state.nodeState[i];
                    rowFocused[i] = i == state.focus;
                    rowLocked[i] = state.nodeLocked[i];
                    rowBad[i] = false;
                }
                rowNames[5] = "返回";
                rowActions[5] = "回到主场景";
                rowEffects[5] = "不消耗时段";
                rowStates[5] = "";
                rowFocused[5] = state.focus == 5;
                rowLocked[5] = false;
                rowBad[5] = false;
                break;

            case EmberTrainState.SCREEN_CREW:
                sectionTitle = "乘员分工";
                rowCount = EmberTrainState.CREW_COUNT + 1;
                for (int i = 0; i < EmberTrainState.CREW_COUNT; i++) {
                    rowNames[i] = fit(EmTrainName(i), 210, 24);
                    rowActions[i] = fit(state.crewLine[i], 400, 19);
                    rowEffects[i] = fit(state.crewState[i], 580, 18);
                    rowStates[i] = state.crewJoined[i] ? "OK 切换派遣" : "未加入";
                    rowFocused[i] = i == state.focus;
                    rowLocked[i] = !state.crewJoined[i];
                    rowBad[i] = false;
                }
                rowNames[3] = "返回";
                rowActions[3] = "回到主场景";
                rowEffects[3] = "不消耗时段";
                rowStates[3] = "";
                rowFocused[3] = state.focus == 3;
                rowLocked[3] = false;
                rowBad[3] = false;
                break;

            case EmberTrainState.SCREEN_REPAIR:
                sectionTitle = "修车进度";
                rowCount = EmberTrainState.REPAIR_COUNT + 1;
                for (int i = 0; i < EmberTrainState.REPAIR_COUNT; i++) {
                    rowNames[i] = fit(EmberTrainState.REPAIR_NAMES[i], 210, 24);
                    rowActions[i] = fit(state.repairCost[i], 400, 19);
                    rowEffects[i] = fit("OK 执行修复 · 车况 +1", 580, 18);
                    rowStates[i] = state.repairState[i];
                    rowFocused[i] = i == state.focus;
                    rowLocked[i] = state.repairLocked[i];
                    rowBad[i] = "物资不足".equals(state.repairState[i]);
                }
                rowNames[3] = "返回";
                rowActions[3] = "回到主场景";
                rowEffects[3] = "不消耗时段";
                rowStates[3] = "";
                rowFocused[3] = state.focus == 3;
                rowLocked[3] = false;
                rowBad[3] = false;
                break;

            case EmberTrainState.SCREEN_EVENT:
                eventHead = fit("故事事件 · " + state.eventTitle, MAIN_W - 38, 22);
                eventCost = state.eventCost;
                String story = state.eventStory;
                for (int i = 0; i < 3; i++) eventLines[i] = "";
                if (story != null) {
                    int line = 0;
                    int from = 0;
                    while (line < 3 && from <= story.length()) {
                        int nl = story.indexOf('\n', from);
                        String part = nl < 0 ? story.substring(from) : story.substring(from, nl);
                        eventLines[line] = fit(part, MAIN_W - 38, 22);
                        line++;
                        if (nl < 0) break;
                        from = nl + 1;
                    }
                }
                eventCount = state.eventOptionCount;
                for (int i = 0; i < 4; i++) {
                    eventOptCache[i] = fit(state.eventOpt[i], MAIN_W - 160, 23);
                    eventEffCache[i] = fit(state.eventEff[i], MAIN_W - 160, 18);
                    eventEnabledCache[i] = state.eventEnabled[i];
                    eventFocused[i] = i == state.eventChoice;
                }
                break;

            case EmberTrainState.SCREEN_ENDING:
                endLabel = state.endingVictory ? "故事结局" : "旅程结束";
                endTitle = fit(state.endingTitle, 760, 40);
                int br = state.endingText.indexOf('\n');
                endLine1 = fit(br < 0 ? state.endingText : state.endingText.substring(0, br), 760, 21);
                endLine2 = fit(br < 0 ? "" : state.endingText.substring(br + 1), 760, 21);
                endReason = fit(state.endingReason, 760, 19);
                endScore = String.valueOf(state.score);
                endBest = String.valueOf(Math.max(best, state.score));
                endTurn = state.turn + " 时段";
                endClues = state.clues + " 碎片";
                break;

            case EmberTrainState.SCREEN_SAVE:
                sectionTitle = "行动";
                rowCount = 0;
                saveTitle = "发现上次旅程";
                saveHint = "火炉还留着余温，要从哪里继续？";
                break;

            default:
                break;
        }
    }

    private String EmTrainName(int i) {
        return EmberTrainState.CREW_NAMES[i];
    }

    private int valueAt(int i) {
        switch (i) {
            case 0: return state.fuel;
            case 1: return state.food;
            case 2: return state.parts;
            case 3: return state.warmth;
            case 4: return state.crewCount();
            default: return state.morale;
        }
    }

    // ---- 绘制 ----

    private void render(Canvas c) {
        c.drawColor(BG);
        if (state.screen == EmberTrainState.SCREEN_ENDING) {
            drawTimeBar(c, true);
            c.drawColor(SCRIM);
            drawEndModal(c);
            return;
        }
        drawTimeBar(c, false);
        drawResources(c);
        switch (state.screen) {
            case EmberTrainState.SCREEN_EVENT:
                drawEventMain(c);
                break;
            case EmberTrainState.SCREEN_SAVE:
                drawSaveModal(c);
                break;
            default:
                drawNormalMain(c);
                break;
        }
    }

    private void drawTimeBar(Canvas c, boolean dimmed) {
        fillRound(c, SAFE_X, BAR_Y, 1152, BAR_H, 12, PANEL);

        int subText = dimmed ? TEXT_DIM : TEXT_MUTED;
        int flare = dimmed ? TEXT_MUTED : FLARE_LIGHT;

        drawText(c, "余烬列车", SAFE_X + 21, BAR_Y + 34, 24, flare);
        drawText(c, dayText, SAFE_X + 21, BAR_Y + 64, 16, subText);

        fillRect(c, SAFE_X + 373, BAR_Y + 16, 1, 48, DIVIDER);

        drawText(c, "当前幕", SAFE_X + 403, BAR_Y + 27, 16, subText);
        drawText(c, actText, SAFE_X + 403, BAR_Y + 65, 30,
                dimmed ? subText : (state.warmth <= 3 ? DANGER : FLARE));

        float barX = SAFE_X + 560;
        float barW = 373f;
        fillRound(c, barX, BAR_Y + 29, barW, 13, 7, 0xFF2A221A);
        if (actRatio > 0.01f) {
            fillRound(c, barX, BAR_Y + 29, barW * actRatio, 13, 7, dimmed ? MARK : FLARE);
        }
        drawText(c, barNote, barX, BAR_Y + 59, 16, subText);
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
        boolean compact = state.screen == EmberTrainState.SCREEN_NODE
                || state.screen == EmberTrainState.SCREEN_CREW
                || state.screen == EmberTrainState.SCREEN_REPAIR;
        float logH = compact ? 72 : 108;
        fillRound(c, MAIN_X, MAIN_Y, MAIN_W, logH, 12, CARD);
        drawText(c, "车厢日志", MAIN_X + 19, MAIN_Y + 22, 16, TEXT_MUTED);
        drawTextRight(c, dayText, MAIN_X + MAIN_W - 19, MAIN_Y + 22, 16, TEXT_MUTED);
        drawText(c, compact ? logCompact : logText,
                MAIN_X + 19, MAIN_Y + 56, compact ? 22 : 24, TEXT);
        if (!compact) {
            drawText(c, hintText, MAIN_X + 19, MAIN_Y + 90, 19, FLARE_LIGHT);
        }

        float headY = MAIN_Y + logH + 22;
        drawText(c, sectionTitle, MAIN_X, headY, 19, TEXT_SUB);
        drawTextRight(c, sectionHint, MAIN_X + MAIN_W, headY, 16, TEXT_MUTED);

        float startY = MAIN_Y + logH + 36;
        boolean sub = state.screen == EmberTrainState.SCREEN_CREW
                || state.screen == EmberTrainState.SCREEN_REPAIR;
        float step = sub ? SUB_STEP : ROW_STEP;
        float h = sub ? SUB_H : ROW_H;
        for (int i = 0; i < rowCount; i++) {
            float y = startY + i * step;
            drawRow(c, y, h, i);
        }
        if (compact) {
            drawText(c, hintText, MAIN_X, MAIN_Y + logH + 36 + rowCount * step + 10, 18, FLARE_LIGHT);
        }
    }

    private void drawRow(Canvas c, float y, float h, int i) {
        boolean focused = rowFocused[i];
        boolean locked = rowLocked[i];
        if (focused) {
            strokeRound(c, MAIN_X - 2, y - 2, MAIN_W + 4, h + 4, 14, FLARE, 3);
            fillRound(c, MAIN_X, y, MAIN_W, h, 12, FOCUS_BG);
            fillRect(c, MAIN_X, y + 8, 5, h - 16, FLARE);
        } else {
            fillRound(c, MAIN_X, y, MAIN_W, h, 12, PANEL);
        }

        int nameColor = locked ? TEXT_DIM : (focused ? TEXT : TEXT_SUB);
        int actColor = locked ? TEXT_DIM : (focused ? FLARE_LIGHT : TEXT_SUB);
        int effColor = locked ? TEXT_DIM : (focused ? TEXT_SUB : TEXT_MUTED);
        int stateColor = locked ? TEXT_DIM : (rowBad[i] ? DANGER : (focused ? TEXT_SUB : TEXT_MUTED));

        drawText(c, rowNames[i], MAIN_X + 21, y + 34, 24, nameColor);
        drawText(c, rowActions[i], MAIN_X + 253, y + 23, 19, actColor);
        drawText(c, rowEffects[i], MAIN_X + 253, y + 47, 18, effColor);
        if (!rowStates[i].isEmpty()) {
            drawTextRight(c, rowStates[i], MAIN_X + MAIN_W - 19, y + 34, 16, stateColor);
        }
    }

    private void drawEventMain(Canvas c) {
        float evY = MAIN_Y;
        float evH = 152;
        fillRound(c, MAIN_X, evY, MAIN_W, evH, 12, CARD);
        drawText(c, eventHead, MAIN_X + 19, evY + 30, 22, FLARE_LIGHT);
        drawTextRight(c, eventCost, MAIN_X + MAIN_W - 19, evY + 30, 16, TEXT_MUTED);
        drawText(c, eventLines[0], MAIN_X + 19, evY + 70, 22, TEXT);
        drawText(c, eventLines[1], MAIN_X + 19, evY + 103, 22, TEXT);
        drawText(c, eventLines[2], MAIN_X + 19, evY + 136, 22, TEXT);

        float startY = MAIN_Y + 166;
        float step = eventCount >= 4 ? 68 : 80;
        float h = eventCount >= 4 ? 62 : 74;
        for (int i = 0; i < eventCount; i++) {
            drawEventOption(c, startY + i * step, h, i);
        }
        float footY = startY + eventCount * step + 12;
        if (footY > 696f) footY = 696f;
        fillRound(c, MAIN_X, footY, MAIN_W, 34, 8, PANEL);
        drawText(c, "上下切换选项   ·   OK 结算   ·   返回暂停", MAIN_X + 19, footY + 24, 18, TEXT_MUTED);
    }

    private void drawEventOption(Canvas c, float y, float h, int i) {
        String key = i == 0 ? "A" : (i == 1 ? "B" : (i == 2 ? "C" : "D"));
        boolean focused = eventFocused[i];
        boolean enabled = eventEnabledCache[i];
        if (focused) {
            strokeRound(c, MAIN_X - 2, y - 2, MAIN_W + 4, h + 4, 14, FLARE, 3);
            fillRound(c, MAIN_X, y, MAIN_W, h, 12, FOCUS_BG);
            fillRect(c, MAIN_X, y + 8, 5, h - 16, FLARE);
            drawText(c, ">", MAIN_X + 19, y + h / 2 + 8, 25, FLARE_LIGHT);
        } else {
            fillRound(c, MAIN_X, y, MAIN_W, h, 12, PANEL);
        }
        drawText(c, key, MAIN_X + 53, y + h / 2 + 6, 21, focused ? FLARE_LIGHT : TEXT_MUTED);
        drawText(c, eventOptCache[i], MAIN_X + 107, y + h / 2 - 4, 23,
                enabled ? (focused ? TEXT : TEXT_SUB) : TEXT_DIM);
        drawText(c, eventEffCache[i], MAIN_X + 107, y + h / 2 + 22, 18,
                enabled ? (focused ? TEXT_SUB : TEXT_MUTED) : TEXT_DIM);
        if (focused) {
            drawTextRight(c, enabled ? "已选中" : "不可选", MAIN_X + MAIN_W - 19, y + h / 2 + 6, 16,
                    enabled ? FLARE_LIGHT : DANGER);
        }
    }

    private void drawSaveModal(Canvas c) {
        drawNormalMain(c);
        c.drawColor(SCRIM);
        float x = 248f;
        float y = 190f;
        float w = 784f;
        float h = 340f;
        fillRound(c, x, y, w, h, 16, CARD);
        strokeRound(c, x, y, w, h, 16, FLARE, 2);
        drawText(c, saveTitle, x + 43, y + 56, 20, FLARE_LIGHT);
        drawText(c, saveHint, x + 43, y + 100, 23, TEXT_SUB);
        fillRect(c, x + 43, y + 126, w - 86, 1, DIVIDER);
        drawSaveOption(c, x + 43, y + 150, w - 86, 0, "继续上次旅程", "恢复火炉与故事进度");
        drawSaveOption(c, x + 43, y + 240, w - 86, 1, "重新点火", "从序幕开始新的一局");
    }

    private void drawSaveOption(Canvas c, float x, float y, float w, int i, String label, String effect) {
        boolean focused = state.focus == i;
        if (focused) {
            strokeRound(c, x - 2, y - 2, w + 4, 78, 14, FLARE, 3);
            fillRound(c, x, y, w, 74, 12, FOCUS_BG);
            fillRect(c, x, y + 10, 5, 54, FLARE);
        } else {
            fillRound(c, x, y, w, 74, 12, PANEL);
        }
        drawText(c, label, x + 28, y + 33, 24, focused ? TEXT : TEXT_SUB);
        drawText(c, effect, x + 28, y + 59, 18, focused ? TEXT_SUB : TEXT_MUTED);
        if (focused) drawTextRight(c, "按 OK", x + w - 20, y + 43, 18, FLARE_LIGHT);
    }

    private void drawEndModal(Canvas c) {
        float x = 216f;
        float y = 140f;
        float w = 848f;
        float h = 440f;
        fillRound(c, x, y, w, h, 16, CARD);
        strokeRound(c, x, y, w, h, 16, state.endingVictory ? FLARE : DANGER, 2);

        drawText(c, endLabel, x + 43, y + 50, 19, state.endingVictory ? GOOD : DANGER);
        drawText(c, endTitle, x + 43, y + 106, 40, state.endingVictory ? FLARE_LIGHT : DANGER);
        drawText(c, endLine1, x + 43, y + 156, 21, TEXT_SUB);
        drawText(c, endLine2, x + 43, y + 186, 21, TEXT_SUB);
        fillRect(c, x + 43, y + 206, w - 86, 1, DIVIDER);

        drawText(c, "本局分数", x + 43, y + 236, 16, TEXT_MUTED);
        drawText(c, endScore, x + 43, y + 278, 37, TEXT);
        drawText(c, "最高分", x + 250, y + 236, 16, TEXT_MUTED);
        drawText(c, endBest, x + 250, y + 278, 37, TEXT_SUB);
        drawText(c, "存活时长", x + 448, y + 236, 16, TEXT_MUTED);
        drawText(c, endTurn, x + 448, y + 278, 33, TEXT);
        drawText(c, "真相碎片", x + 650, y + 236, 16, TEXT_MUTED);
        drawText(c, endClues, x + 650, y + 278, 30, TEXT);

        fillRound(c, x + 43, y + 302, w - 86, 48, 12,
                state.endingVictory ? PANEL : DANGER_BG);
        drawText(c, endReason, x + 67, y + 332, 19, state.endingVictory ? GOOD : DANGER);

        fillRound(c, x + 312, y + 364, 224, 56, 8, FLARE);
        strokeRound(c, x + 312, y + 364, 224, 56, 8, TEXT, 2);
        drawTextCenter(c, "按 OK 再来一局", x + w / 2, y + 399, 21, BG);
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
        if (s == null) return "";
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
        if (state.screen == EmberTrainState.SCREEN_ENDING) {
            return false;
        }
        if (state.screen == EmberTrainState.SCREEN_SAVE) {
            if (ACT_UP.equals(action) || ACT_DOWN.equals(action)) {
                state.moveFocus(ACT_UP.equals(action) ? -1 : 1);
                return true;
            }
            return false;
        }
        if (ACT_UP.equals(action)) {
            state.moveFocus(-1);
            return true;
        }
        if (ACT_DOWN.equals(action)) {
            state.moveFocus(1);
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
        pendingConfirm = false;
    }

    @Override
    public void stop() {
        pendingConfirm = false;
        if (state.gameOver) {
            ctx.submitScore(state.score);
        }
    }
}
