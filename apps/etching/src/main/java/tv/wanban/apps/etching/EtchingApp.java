package tv.wanban.apps.etching;

import android.graphics.Canvas;
import android.graphics.Paint;
import java.util.Arrays;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.AppPalette;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;

/**
 * 蚀刻：流失的形状 MVP。
 * 单入口类，所有玩法在本类内完成；纯 Canvas 几何绘制。
 */
public final class EtchingApp implements GameApp {

    private static final int GRID_W = 32;
    private static final int GRID_H = 18;
    private static final int CELL = 40;

    private static final int SANDBOX_X = 4;
    private static final int SANDBOX_Y = 2;
    private static final int SANDBOX_W = 24;
    private static final int SANDBOX_H = 14;

    private static final byte CELL_EMPTY = 0;
    private static final byte CELL_SAND = 1;
    private static final byte CELL_SOLID = 2;

    private static final int TOOL_SOLID = 0;
    private static final int TOOL_FLOW = 1;

    private static final float ERODE_STEP = 0.2f;
    private static final float TIME_LIMIT = 60f;
    private static final int ERODE_PER_STEP = 2;
    private static final int INIT_SOLID = 6;
    private static final int INIT_FLOW = 6;

    private static final int TARGET_OFFSET_X = 10;
    private static final int TARGET_OFFSET_Y = 4;

    private static final String[] TARGET_SHAPE = {
            "..####..",
            "..#..#..",
            "..#..#..",
            "..#..#..",
            "..####..",
            "..#.....",
            "..#.....",
            "..####.."
    };

    private final AppContext ctx;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint targetPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint solidPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint flowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cursorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hudPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint smallPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint panelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final byte[] cells = new byte[GRID_W * GRID_H];
    private final byte[] flow = new byte[GRID_W * GRID_H];
    private final boolean[] target = new boolean[GRID_W * GRID_H];
    private final float[] gridLines = new float[(GRID_W + 1 + GRID_H + 1) * 4];

    private int cursorX = 10;
    private int cursorY = 6;
    private int tool = TOOL_SOLID;

    private int solidLeft;
    private int flowLeft;
    private int targetTotal;
    private int targetLost;
    private int nonTargetTotal;
    private int nonTargetLost;

    private int score;
    private int best;
    private boolean gameOver;
    private boolean win;
    private boolean scoreSubmitted;

    private long lastFrame;
    private float acc;
    private float elapsed;
    private long rng = 0x1234567L;

    private String timeText = "";
    private String toolText = "";
    private String statusText = "";
    private String scoreText = "";
    private String bestText = "";
    private float lastHudUpdate = -1f;

    public EtchingApp(AppContext ctx) {
        this.ctx = ctx;

        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(AppPalette.BACKGROUND);

        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(1f);
        gridPaint.setColor(AppPalette.OUTLINE);

        sandPaint.setStyle(Paint.Style.FILL);
        sandPaint.setColor(AppPalette.ACCENT);

        targetPaint.setStyle(Paint.Style.FILL);
        targetPaint.setColor(AppPalette.PRIMARY);
        targetPaint.setAlpha(70);

        solidPaint.setStyle(Paint.Style.FILL);
        solidPaint.setColor(AppPalette.SUCCESS);

        flowPaint.setStyle(Paint.Style.FILL);
        flowPaint.setColor(AppPalette.ERROR);

        cursorPaint.setStyle(Paint.Style.STROKE);
        cursorPaint.setStrokeWidth(3f);
        cursorPaint.setColor(AppPalette.TEXT_PRIMARY);

        hudPaint.setStyle(Paint.Style.FILL);
        hudPaint.setColor(AppPalette.TEXT_PRIMARY);
        hudPaint.setTextSize(24f);

        smallPaint.setStyle(Paint.Style.FILL);
        smallPaint.setColor(AppPalette.TEXT_SECONDARY);
        smallPaint.setTextSize(18f);

        titlePaint.setStyle(Paint.Style.FILL);
        titlePaint.setColor(AppPalette.TEXT_PRIMARY);
        titlePaint.setTextSize(40f);
        titlePaint.setTextAlign(Paint.Align.CENTER);

        panelPaint.setStyle(Paint.Style.FILL);
        panelPaint.setColor(AppPalette.SCRIM);

        buildGridLines();
    }

    private void buildGridLines() {
        int p = 0;
        for (int x = 0; x <= GRID_W; x++) {
            float px = x * CELL;
            gridLines[p++] = px;
            gridLines[p++] = 0f;
            gridLines[p++] = px;
            gridLines[p++] = GRID_H * CELL;
        }
        for (int y = 0; y <= GRID_H; y++) {
            float py = y * CELL;
            gridLines[p++] = 0f;
            gridLines[p++] = py;
            gridLines[p++] = GRID_W * CELL;
            gridLines[p++] = py;
        }
    }

    private int idx(int x, int y) {
        return y * GRID_W + x;
    }

    private boolean insideSandbox(int x, int y) {
        return x >= SANDBOX_X && x < SANDBOX_X + SANDBOX_W
                && y >= SANDBOX_Y && y < SANDBOX_Y + SANDBOX_H;
    }

    private void resetGame(long now) {
        Arrays.fill(cells, CELL_EMPTY);
        Arrays.fill(flow, (byte) 0);
        Arrays.fill(target, false);

        for (int y = SANDBOX_Y; y < SANDBOX_Y + SANDBOX_H; y++) {
            for (int x = SANDBOX_X; x < SANDBOX_X + SANDBOX_W; x++) {
                cells[idx(x, y)] = CELL_SAND;
            }
        }

        targetTotal = 0;
        for (int ty = 0; ty < TARGET_SHAPE.length; ty++) {
            String row = TARGET_SHAPE[ty];
            for (int tx = 0; tx < row.length(); tx++) {
                if (row.charAt(tx) == '#') {
                    int gx = TARGET_OFFSET_X + tx;
                    int gy = TARGET_OFFSET_Y + ty;
                    if (insideSandbox(gx, gy)) {
                        target[idx(gx, gy)] = true;
                        targetTotal++;
                    }
                }
            }
        }

        nonTargetTotal = SANDBOX_W * SANDBOX_H - targetTotal;
        targetLost = 0;
        nonTargetLost = 0;
        solidLeft = INIT_SOLID;
        flowLeft = INIT_FLOW;

        cursorX = 10;
        cursorY = 6;
        tool = TOOL_SOLID;

        score = 0;
        gameOver = false;
        win = false;
        scoreSubmitted = false;

        elapsed = 0f;
        acc = 0f;
        lastFrame = now;
        rng = 0x1234567L;
        lastHudUpdate = -1f;

        best = ctx.bestScore();
        updateHudText(true);
    }

    private void updateHudText(boolean force) {
        if (!force && elapsed - lastHudUpdate < 0.5f) {
            return;
        }
        lastHudUpdate = elapsed;

        int timeLeft = (int) Math.ceil(Math.max(0f, TIME_LIMIT - elapsed));
        int targetAlive = targetTotal - targetLost;

        timeText = "时间 " + timeLeft + "s";
        toolText = "工具 "
                + (tool == TOOL_SOLID ? "固化钉" : "导流板")
                + "  固化:" + solidLeft
                + " 导流:" + flowLeft;
        statusText = "目标 " + targetAlive + "/" + targetTotal
                + "  清除 " + nonTargetLost + "/" + nonTargetTotal;
        scoreText = "分数 " + score;
        bestText = "最高 " + best;
    }

    @Override
    public void start(long now) {
        resetGame(now);
    }

    @Override
    public void draw(Canvas c, long now) {
        float dt = Math.min(0.05f, Math.max(0f, (now - lastFrame) / 1000f));
        lastFrame = now;

        if (!gameOver) {
            elapsed += dt;
            acc += dt;

            int steps = 0;
            while (acc >= ERODE_STEP && steps < 3 && !gameOver) {
                erodeStep();
                acc -= ERODE_STEP;
                steps++;

                if (targetLost * 100 > targetTotal * 20) {
                    finish(false);
                } else if (elapsed >= TIME_LIMIT) {
                    finishByTime();
                }
            }
            if (steps == 3) {
                acc = 0f;
            }
            if (!gameOver && elapsed >= TIME_LIMIT) {
                finishByTime();
            }
            updateHudText(false);
        }

        render(c);
    }

    private void erodeStep() {
        for (int i = 0; i < ERODE_PER_STEP; i++) {
            if (!pickAndErode()) {
                break;
            }
        }
    }

    private boolean pickAndErode() {
        int totalWeight = 0;

        for (int y = SANDBOX_Y; y < SANDBOX_Y + SANDBOX_H; y++) {
            for (int x = SANDBOX_X; x < SANDBOX_X + SANDBOX_W; x++) {
                int i = idx(x, y);
                if (cells[i] != CELL_SAND) {
                    continue;
                }
                if (!isEdge(x, y)) {
                    continue;
                }
                if (target[i] && isProtected(x, y)) {
                    continue;
                }
                totalWeight += weightOf(x, y, i);
            }
        }

        if (totalWeight <= 0) {
            return false;
        }

        rng = rng * 1103515245L + 12345L;
        int r = (int) ((rng >>> 16) & 0x7fffffffL) % totalWeight;
        int accW = 0;

        for (int y = SANDBOX_Y; y < SANDBOX_Y + SANDBOX_H; y++) {
            for (int x = SANDBOX_X; x < SANDBOX_X + SANDBOX_W; x++) {
                int i = idx(x, y);
                if (cells[i] != CELL_SAND) {
                    continue;
                }
                if (!isEdge(x, y)) {
                    continue;
                }
                if (target[i] && isProtected(x, y)) {
                    continue;
                }

                int w = weightOf(x, y, i);
                accW += w;
                if (r < accW) {
                    cells[i] = CELL_EMPTY;
                    if (target[i]) {
                        targetLost++;
                    } else {
                        nonTargetLost++;
                    }
                    return true;
                }
            }
        }

        return false;
    }

    private int weightOf(int x, int y, int i) {
        int w = 1;
        if (!target[i] && hasFlowNeighbor(x, y)) {
            w += 4;
        }
        return w;
    }

    private boolean isEdge(int x, int y) {
        if (x <= 0 || x >= GRID_W - 1 || y <= 0 || y >= GRID_H - 1) {
            return true;
        }
        return cells[idx(x - 1, y)] == CELL_EMPTY
                || cells[idx(x + 1, y)] == CELL_EMPTY
                || cells[idx(x, y - 1)] == CELL_EMPTY
                || cells[idx(x, y + 1)] == CELL_EMPTY;
    }

    private boolean hasFlowNeighbor(int x, int y) {
        if (x > 0 && flow[idx(x - 1, y)] == 1) {
            return true;
        }
        if (x < GRID_W - 1 && flow[idx(x + 1, y)] == 1) {
            return true;
        }
        if (y > 0 && flow[idx(x, y - 1)] == 1) {
            return true;
        }
        return y < GRID_H - 1 && flow[idx(x, y + 1)] == 1;
    }

    private boolean isProtected(int x, int y) {
        int i = idx(x, y);
        if (cells[i] == CELL_SOLID) {
            return true;
        }
        if (x > 0 && cells[idx(x - 1, y)] == CELL_SOLID) {
            return true;
        }
        if (x < GRID_W - 1 && cells[idx(x + 1, y)] == CELL_SOLID) {
            return true;
        }
        if (y > 0 && cells[idx(x, y - 1)] == CELL_SOLID) {
            return true;
        }
        return y < GRID_H - 1 && cells[idx(x, y + 1)] == CELL_SOLID;
    }

    private void finishByTime() {
        int targetAlive = targetTotal - targetLost;
        boolean okTarget = targetAlive * 100 >= targetTotal * 90;
        boolean okClear = nonTargetLost * 100 >= nonTargetTotal * 80;
        finish(okTarget && okClear);
    }

    private void finish(boolean win) {
        if (gameOver) {
            return;
        }
        gameOver = true;
        this.win = win;

        int targetAlive = targetTotal - targetLost;
        score = targetAlive * 10
                + nonTargetLost * 2
                + (int) (Math.max(0f, TIME_LIMIT - elapsed) * 3);

        if (!scoreSubmitted) {
            ctx.submitScore(score);
            scoreSubmitted = true;
        }
        if (score > best) {
            best = score;
        }
        updateHudText(true);
    }

    private void render(Canvas c) {
        c.drawColor(AppPalette.BACKGROUND);

        // 沙盘底
        fillPaint.setColor(AppPalette.SURFACE);
        c.drawRect(
                SANDBOX_X * CELL,
                SANDBOX_Y * CELL,
                (SANDBOX_X + SANDBOX_W) * CELL,
                (SANDBOX_Y + SANDBOX_H) * CELL,
                fillPaint
        );

        // 网格线
        c.drawLines(gridLines, gridPaint);

        // 顶部工具栏底
        fillPaint.setColor(AppPalette.SURFACE);
        c.drawRect(0f, 0f, 8f * CELL, 2f * CELL, fillPaint);

        // 工具按钮
        fillPaint.setColor(tool == TOOL_SOLID
                ? AppPalette.SURFACE_ELEVATED : AppPalette.SURFACE);
        c.drawRect(0f, 0f, 4f * CELL, 2f * CELL, fillPaint);

        fillPaint.setColor(tool == TOOL_FLOW
                ? AppPalette.SURFACE_ELEVATED : AppPalette.SURFACE);
        c.drawRect(4f * CELL, 0f, 8f * CELL, 2f * CELL, fillPaint);

        c.drawText("固化钉", 20f, 50f, hudPaint);
        c.drawText("导流板", 4f * CELL + 20f, 50f, hudPaint);

        // 沙格
        for (int y = SANDBOX_Y; y < SANDBOX_Y + SANDBOX_H; y++) {
            for (int x = SANDBOX_X; x < SANDBOX_X + SANDBOX_W; x++) {
                int i = idx(x, y);
                byte v = cells[i];
                float l = x * CELL + 1f;
                float t = y * CELL + 1f;
                float r = (x + 1) * CELL - 1f;
                float b = (y + 1) * CELL - 1f;

                if (v == CELL_SAND) {
                    c.drawRect(l, t, r, b, sandPaint);
                } else if (v == CELL_SOLID) {
                    c.drawRect(l, t, r, b, solidPaint);
                }
            }
        }

        // 目标剪影
        for (int y = SANDBOX_Y; y < SANDBOX_Y + SANDBOX_H; y++) {
            for (int x = SANDBOX_X; x < SANDBOX_X + SANDBOX_W; x++) {
                int i = idx(x, y);
                if (target[i]) {
                    c.drawRect(
                            x * CELL + 2f,
                            y * CELL + 2f,
                            (x + 1) * CELL - 2f,
                            (y + 1) * CELL - 2f,
                            targetPaint
                    );
                }
            }
        }

        // 导流板标记
        for (int y = SANDBOX_Y; y < SANDBOX_Y + SANDBOX_H; y++) {
            for (int x = SANDBOX_X; x < SANDBOX_X + SANDBOX_W; x++) {
                int i = idx(x, y);
                if (flow[i] == 1) {
                    c.drawRect(
                            x * CELL + 12f,
                            y * CELL + 12f,
                            (x + 1) * CELL - 12f,
                            (y + 1) * CELL - 12f,
                            flowPaint
                    );
                }
            }
        }

        // 光标
        if (cursorY < 2) {
            c.drawRect(
                    cursorX * CELL,
                    0f,
                    (cursorX + 1) * CELL,
                    2f * CELL,
                    cursorPaint
            );
        } else {
            c.drawRect(
                    cursorX * CELL,
                    cursorY * CELL,
                    (cursorX + 1) * CELL,
                    (cursorY + 1) * CELL,
                    cursorPaint
            );
        }

        // HUD
        c.drawText(timeText, 900f, 30f, hudPaint);
        c.drawText(toolText, 900f, 60f, smallPaint);
        c.drawText(bestText, 1120f, 30f, smallPaint);
        c.drawText(statusText, 24f, 700f, smallPaint);
        c.drawText(scoreText, 1120f, 700f, smallPaint);

        // 结算面板
        if (gameOver) {
            c.drawRect(0f, 0f, 1280f, 720f, panelPaint);
            c.drawText(win ? "雕刻完成" : "沙盘流失", 640f, 300f, titlePaint);
            c.drawText(scoreText, 480f, 380f, hudPaint);
            c.drawText(bestText, 480f, 420f, hudPaint);
            c.drawText("按确认重开，按返回暂停", 480f, 480f, smallPaint);
        }
    }

    private void moveCursor(int dx, int dy) {
        cursorX += dx;
        cursorY += dy;
        clampCursor();
    }

    private void clampCursor() {
        if (cursorY < 2) {
            cursorY = Math.max(0, Math.min(1, cursorY));
            cursorX = Math.max(0, Math.min(7, cursorX));
        } else {
            cursorY = Math.max(2, Math.min(GRID_H - 1, cursorY));
            cursorX = Math.max(0, Math.min(GRID_W - 1, cursorX));
        }
    }

    private void handleConfirm(long now) {
        if (gameOver) {
            resetGame(now);
            return;
        }

        if (cursorY < 2) {
            if (cursorX <= 3) {
                tool = TOOL_SOLID;
            } else {
                tool = TOOL_FLOW;
            }
            updateHudText(true);
            return;
        }

        int i = idx(cursorX, cursorY);
        if (cells[i] != CELL_SAND) {
            return;
        }

        if (tool == TOOL_SOLID) {
            if (!target[i] || solidLeft <= 0) {
                return;
            }
            cells[i] = CELL_SOLID;
            solidLeft--;
            updateHudText(true);
        } else {
            if (target[i] || flowLeft <= 0) {
                return;
            }
            cells[i] = CELL_EMPTY;
            flow[i] = 1;
            flowLeft--;
            nonTargetLost++;
            updateHudText(true);
        }
    }

    @Override
    public boolean onKeyDown(String action, long now) {
        if (InputActions.MOVE_LEFT.equals(action)) {
            moveCursor(-1, 0);
            return true;
        }
        if (InputActions.MOVE_RIGHT.equals(action)) {
            moveCursor(1, 0);
            return true;
        }
        if (InputActions.MOVE_UP.equals(action)) {
            moveCursor(0, -1);
            return true;
        }
        if (InputActions.MOVE_DOWN.equals(action)) {
            moveCursor(0, 1);
            return true;
        }
        if (InputActions.CONFIRM.equals(action)) {
            handleConfirm(now);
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
        // 本 MVP 不使用按住状态；无需清理。
    }

    @Override
    public void resume(long now) {
        lastFrame = now;
        acc = 0f;
    }

    @Override
    public void stop() {
        // 最高分已在游戏结束时提交；中途退出不提交。
    }
}