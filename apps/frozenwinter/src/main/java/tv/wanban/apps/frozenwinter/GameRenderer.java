package tv.wanban.apps.frozenwinter;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import tv.wanban.sdk.AppPalette;

public final class GameRenderer {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rectF = new RectF();
    private final float[] linePts = new float[80];

    private final String[] troopText = new String[GameEngine.TOWN_COUNT];
    private final int[] cachedTroops = new int[GameEngine.TOWN_COUNT];

    private String hudTurn = "";
    private int cachedTurn = -1;
    private String hudActions = "";
    private int cachedActionsKey = -1;
    private String hudRes = "";
    private int cachedResKey = -1;
    private String hudScore = "";
    private int cachedScoreKey = -1;

    private static final int PANEL_W = 454, PANEL_H = 422;
    private static final int CELL_W = 131, CELL_H = 107, CELL_GAP = 11;
    private static final int PANEL_X = (1280 - PANEL_W) / 2;
    private static final int PANEL_Y = (720 - PANEL_H) / 2;

    private static final String[] PANEL_LABELS = {
        "", "结束回合", "重新开始",
        "造兵", "继续游戏", "行军",
        "", "取消", ""
    };

    public GameRenderer() {
        textPaint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < GameEngine.TOWN_COUNT; i++) {
            troopText[i] = "";
            cachedTroops[i] = -1;
        }
    }

    public void draw(Canvas c, long now, GameEngine engine, boolean panelOpen,
                     int panelFocus, boolean[] cellEnabled) {
        c.drawColor(AppPalette.BACKGROUND);
        textPaint.setTextAlign(Paint.Align.CENTER);

        drawConnections(c);
        drawTowns(c, engine);
        drawCursor(c, engine);
        drawHud(c, engine);
        if (panelOpen) drawPanel(c, panelFocus, cellEnabled);
        if (engine.phase == 2) drawGameOver(c, engine);
    }

    private void drawConnections(Canvas c) {
        paint.setColor(AppPalette.OUTLINE);
        paint.setStrokeWidth(3f);
        paint.setStyle(Paint.Style.STROKE);
        int n = 0;
        for (int i = 0; i < GameEngine.TOWN_COUNT; i++) {
            int col = GameEngine.col(i), row = GameEngine.row(i);
            if (col < GameEngine.COLS - 1) {
                linePts[n++] = GameEngine.TOWN_X[i];
                linePts[n++] = GameEngine.TOWN_Y[i];
                linePts[n++] = GameEngine.TOWN_X[i + 1];
                linePts[n++] = GameEngine.TOWN_Y[i];
            }
            if (row < GameEngine.ROWS - 1) {
                linePts[n++] = GameEngine.TOWN_X[i];
                linePts[n++] = GameEngine.TOWN_Y[i];
                linePts[n++] = GameEngine.TOWN_X[i];
                linePts[n++] = GameEngine.TOWN_Y[i + GameEngine.COLS];
            }
        }
        c.drawLines(linePts, 0, n, paint);
    }

    private void drawTowns(Canvas c, GameEngine engine) {
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < GameEngine.TOWN_COUNT; i++) {
            int own = engine.owner[i];
            int t = engine.troops[i];
            if (cachedTroops[i] != t) {
                cachedTroops[i] = t;
                troopText[i] = String.valueOf(t);
            }
            paint.setColor(ownerColor(own));
            float x = GameEngine.TOWN_X[i];
            float y = GameEngine.TOWN_Y[i];
            c.drawCircle(x, y, 24f, paint);
            textPaint.setColor(own == GameEngine.OWNER_PLAYER
                ? AppPalette.BACKGROUND : AppPalette.TEXT_PRIMARY);
            textPaint.setTextSize(22f);
            textPaint.setTextAlign(Paint.Align.CENTER);
            c.drawText(troopText[i], x, y + 7f, textPaint);
        }
    }

    private static int ownerColor(int own) {
        switch (own) {
            case GameEngine.OWNER_PLAYER: return AppPalette.PRIMARY;
            case GameEngine.OWNER_AI1: return AppPalette.ERROR;
            case GameEngine.OWNER_AI2: return AppPalette.ACCENT;
            default: return AppPalette.OUTLINE;
        }
    }

    private void drawCursor(Canvas c, GameEngine engine) {
        paint.setStyle(Paint.Style.STROKE);
        if (engine.phase == 3 && engine.marchFrom >= 0) {
            paint.setColor(AppPalette.SUCCESS);
            paint.setStrokeWidth(4f);
            c.drawCircle(GameEngine.TOWN_X[engine.marchFrom],
                         GameEngine.TOWN_Y[engine.marchFrom], 34f, paint);
        }
        if (engine.selected >= 0) {
            paint.setColor(AppPalette.ACCENT);
            paint.setStrokeWidth(4f);
            c.drawCircle(GameEngine.TOWN_X[engine.selected],
                         GameEngine.TOWN_Y[engine.selected], 34f, paint);
        }
        paint.setColor(AppPalette.TEXT_PRIMARY);
        paint.setStrokeWidth(3f);
        c.drawCircle(GameEngine.TOWN_X[engine.cursor],
                     GameEngine.TOWN_Y[engine.cursor], 30f, paint);
    }

    private void drawHud(Canvas c, GameEngine engine) {
        if (cachedTurn != engine.turn) {
            cachedTurn = engine.turn;
            hudTurn = "回合 " + engine.turn + "/" + GameEngine.MAX_TURNS;
        }
        int actionsKey = engine.attacksLeft * 1000 + engine.marchLeft * 100
                + engine.buildLeft * 10 + (engine.winter ? 1 : 0);
        if (cachedActionsKey != actionsKey) {
            cachedActionsKey = actionsKey;
            hudActions = "攻击 " + engine.attacksLeft + "/" + engine.attacksPerTurn()
                    + "  行军 " + engine.marchLeft + "/1"
                    + "  造兵 " + engine.buildLeft + "/" + GameEngine.BUILD_MAX_PER_TURN;
        }
        int resKey = engine.scrap[0] * 1000 + engine.fuel[0];
        if (cachedResKey != resKey) {
            cachedResKey = resKey;
            hudRes = "废料 " + engine.scrap[0] + "  燃料 " + engine.fuel[0];
        }
        int scoreKey = engine.countTowns(0) * 1000
                + engine.countTowns(1) * 10 + engine.countTowns(2);
        if (cachedScoreKey != scoreKey) {
            cachedScoreKey = scoreKey;
            hudScore = "我 " + engine.countTowns(0)
                    + "  敌 " + engine.countTowns(1)
                    + " / " + engine.countTowns(2);
        }
        textPaint.setColor(AppPalette.TEXT_PRIMARY);
        textPaint.setTextSize(22f);
        textPaint.setTextAlign(Paint.Align.LEFT);
        c.drawText(hudTurn, 32f, 40f, textPaint);
        c.drawText(hudActions, 32f, 72f, textPaint);
        c.drawText(hudRes, 32f, 104f, textPaint);

        textPaint.setTextAlign(Paint.Align.RIGHT);
        c.drawText(hudScore, 1248f, 40f, textPaint);
        if (engine.winter) {
            textPaint.setColor(AppPalette.ACCENT);
            c.drawText("冬季", 1248f, 72f, textPaint);
        }
    }

    private void drawPanel(Canvas c, int panelFocus, boolean[] cellEnabled) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(AppPalette.SCRIM);
        c.drawRect(0, 0, 1280, 720, paint);

        rectF.set(PANEL_X, PANEL_Y, PANEL_X + PANEL_W, PANEL_Y + PANEL_H);
        paint.setColor(AppPalette.SURFACE_ELEVATED);
        c.drawRoundRect(rectF, 10, 10, paint);

        for (int i = 0; i < 9; i++) {
            if (!cellEnabled[i]) continue;
            int col = i % 3, row = i / 3;
            float left = PANEL_X + col * (CELL_W + CELL_GAP) + CELL_GAP;
            float top = PANEL_Y + row * (CELL_H + CELL_GAP) + CELL_GAP;
            rectF.set(left, top, left + CELL_W, top + CELL_H);
            boolean focused = (i == panelFocus);
            paint.setColor(focused ? AppPalette.PRIMARY : AppPalette.SURFACE);
            c.drawRoundRect(rectF, 10, 10, paint);

            textPaint.setColor(focused ? AppPalette.BACKGROUND : AppPalette.TEXT_PRIMARY);
            textPaint.setTextSize(22f);
            textPaint.setTextAlign(Paint.Align.CENTER);
            c.drawText(PANEL_LABELS[i], left + CELL_W / 2f,
                       top + CELL_H / 2f + 8f, textPaint);
        }

        textPaint.setColor(AppPalette.TEXT_SECONDARY);
        textPaint.setTextSize(20f);
        textPaint.setTextAlign(Paint.Align.CENTER);
        c.drawText("方向键 选择 · OK 确认 · 返回 关闭", 640f,
                   PANEL_Y + PANEL_H - 16f, textPaint);
    }

    private void drawGameOver(Canvas c, GameEngine engine) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(AppPalette.SCRIM);
        c.drawRect(0, 0, 1280, 720, paint);

        boolean win = engine.winner == GameEngine.OWNER_PLAYER;
        textPaint.setColor(win ? AppPalette.SUCCESS : AppPalette.ERROR);
        textPaint.setTextSize(80f);
        textPaint.setTextAlign(Paint.Align.CENTER);
        c.drawText(win ? "胜利" : "失败", 640f, 340f, textPaint);

        textPaint.setColor(AppPalette.TEXT_SECONDARY);
        textPaint.setTextSize(28f);
        c.drawText("按 OK 重新开始", 640f, 420f, textPaint);
    }
}