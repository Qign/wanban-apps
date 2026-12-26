package tv.wanban.apps.dianbing;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

public final class GameRenderer {
    private static final String HINT_TEXT = "方向键上下 换道  ·  OK 轮换阵型";

    private String summaryText = "";
    private String bestLineText = "";
    private int summaryKills = -1;
    private int summaryGenerals = -1;
    private int summaryBest = -1;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();

    private final String[] numText = new String[46];
    private final String[] enemyText = new String[46];
    private final String[] generalText = new String[46];
    private final String[] plusText = new String[46];
    private final String[] minusText = new String[46];

    public GameRenderer() {
        for (int i = 0; i < 46; i++) {
            numText[i] = String.valueOf(i);
            enemyText[i] = "敌 " + i;
            generalText[i] = "敌将 " + i;
            plusText[i] = "+" + i;
            minusText[i] = "-" + i;
        }
    }

    public void render(Canvas c, TroopGame g, long now) {
        c.drawColor(GameConfig.BG);

        // 车道底
        p.setStyle(Paint.Style.FILL);
        p.setColor(GameConfig.LANE_BG);
        for (int i = 0; i < GameConfig.LANES; i++) {
            float y = GameConfig.LANE_Y[i];
            c.drawRect(0f, y - 55f, 1280f, y + 55f, p);
        }

        p.setColor(GameConfig.LINE);
        p.setStrokeWidth(2f);
        for (int i = 0; i < GameConfig.LANES; i++) {
            float y = GameConfig.LANE_Y[i] + 55f;
            c.drawLine(0f, y, 1280f, y, p);
        }

        // HUD
        p.setStyle(Paint.Style.FILL);
        p.setColor(GameConfig.HUD_BG);
        c.drawRect(0f, 0f, 1280f, 80f, p);

        tp.setColor(GameConfig.TEXT);
        tp.setTextAlign(Paint.Align.LEFT);
        tp.setTextSize(34f);
        c.drawText(g.totalText, 30f, 52f, tp);

        tp.setTextSize(30f);
        c.drawText(g.scoreText, 300f, 50f, tp);

        tp.setTextSize(28f);
        c.drawText(g.timeText, 600f, 48f, tp);
        c.drawText(g.bestText, 850f, 48f, tp);

        // 树林
        for (int i = 0; i < g.bushCount; i++) {
            drawBush(c, g.bushes[i]);
        }

        // 敌队
        for (int i = 0; i < g.enemyCount; i++) {
            drawEnemy(c, g.enemies[i]);
        }

        // 我方队伍
        for (int i = 0; i < g.squadCount; i++) {
            drawSquad(c, g.squads[i]);
        }

        // 飘字
        for (int i = 0; i < g.textCount; i++) {
            drawFloatText(c, g.texts[i]);
        }

        // 底部操作提示
        tp.setColor(GameConfig.TEXT_DIM);
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(22f);
        c.drawText(HINT_TEXT, 640f, 682f, tp);

        // 结束面板
        if (g.over) {
            drawOver(c, g);
        }
    }

    private void drawBush(Canvas c, TroopGame.Bush b) {
        float y = GameConfig.LANE_Y[b.lane];

        if (b.type == 0) {
            // 粮草丛：圆 + 麦穗
            p.setStyle(Paint.Style.FILL);
            p.setColor(GameConfig.GREEN);
            c.drawCircle(b.x, y, 14f, p);

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3f);
            p.setColor(GameConfig.GOLD);
            c.drawLine(b.x - 5f, y - 8f, b.x - 5f, y + 6f, p);
            c.drawLine(b.x + 5f, y - 8f, b.x + 5f, y + 6f, p);
            p.setStyle(Paint.Style.FILL);
        } else if (b.type == 1) {
            // 荆棘丛：三角 + 尖刺
            p.setStyle(Paint.Style.FILL);
            p.setColor(GameConfig.BROWN);
            path.reset();
            path.moveTo(b.x, y - 16f);
            path.lineTo(b.x - 16f, y + 12f);
            path.lineTo(b.x + 16f, y + 12f);
            path.close();
            c.drawPath(path, p);

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3f);
            p.setColor(GameConfig.TEXT_DIM);
            c.drawLine(b.x - 6f, y - 2f, b.x - 6f, y + 10f, p);
            c.drawLine(b.x + 6f, y - 2f, b.x + 6f, y + 10f, p);
            p.setStyle(Paint.Style.FILL);
        } else {
            // 迷雾丛：椭圆 + ?
            p.setStyle(Paint.Style.FILL);
            p.setColor(GameConfig.MIST);
            rect.set(b.x - 18f, y - 12f, b.x + 18f, y + 12f);
            c.drawOval(rect, p);

            tp.setColor(GameConfig.TEXT);
            tp.setTextAlign(Paint.Align.CENTER);
            tp.setTextSize(22f);
            c.drawText("?", b.x, y + 8f, tp);
        }
    }

    private void drawEnemy(Canvas c, TroopGame.Enemy e) {
        float y = GameConfig.LANE_Y[e.lane];
        drawStick(c, e.x, y, GameConfig.ENEMY, false, e.general);

        int idx = Math.min(45, Math.max(0, e.count));
        String label = e.general ? generalText[idx] : enemyText[idx];
        float badgeX = Math.min(e.x, 1240f);

        drawBadge(
                c,
                badgeX,
                y,
                label,
                e.general ? 104f : 76f,
                GameConfig.ENEMY_DARK,
                e.general,
                e.general ? 26f : 30f
        );
    }

    private void drawSquad(Canvas c, TroopGame.Squad s) {
        float y = GameConfig.LANE_Y[s.lane];
        drawStick(c, GameConfig.SQUAD_X, y, GameConfig.SQUAD, s.commander, false);

        int idx = Math.min(45, Math.max(0, s.count));
        drawBadge(
                c,
                GameConfig.SQUAD_X,
                y,
                numText[idx],
                76f,
                GameConfig.SQUAD_DARK,
                s.commander,
                30f
        );
    }

    private void drawStick(Canvas c, float x, float y, int color, boolean commander, boolean general) {
        // 头
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        c.drawCircle(x, y - 16f, 9f, p);

        // 身体、手臂、腿
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(4f);
        p.setColor(color);
        c.drawLine(x, y - 7f, x, y + 16f, p);
        c.drawLine(x - 13f, y + 2f, x + 13f, y + 2f, p);
        c.drawLine(x, y + 16f, x - 10f, y + 32f, p);
        c.drawLine(x, y + 16f, x + 10f, y + 32f, p);

        // 主将帽子 + 光环 + 披风
        if (commander) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(4f);
            p.setColor(GameConfig.GOLD);

            c.drawLine(x - 11f, y - 25f, x + 11f, y - 25f, p);
            c.drawLine(x - 8f, y - 25f, x, y - 36f, p);
            c.drawLine(x + 8f, y - 25f, x, y - 36f, p);

            c.drawLine(x - 8f, y - 2f, x - 18f, y + 14f, p);

            p.setStrokeWidth(2f);
            c.drawCircle(x, y - 16f, 16f, p);
        }

        // 敌将大旗
        if (general) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(GameConfig.ENEMY);
            path.reset();
            path.moveTo(x + 14f, y - 28f);
            path.lineTo(x + 34f, y - 20f);
            path.lineTo(x + 14f, y - 12f);
            path.close();
            c.drawPath(path, p);

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3f);
            p.setColor(GameConfig.GOLD);
            c.drawLine(x + 14f, y - 28f, x + 14f, y + 10f, p);
        }

        p.setStyle(Paint.Style.FILL);
    }

    private void drawBadge(Canvas c, float x, float y, String label,
                           float width, int bgColor, boolean goldBorder, float textSize) {
        rect.set(x - width / 2f, y - 60f, x + width / 2f, y - 30f);

        p.setStyle(Paint.Style.FILL);
        p.setColor(bgColor);
        c.drawRoundRect(rect, 8f, 8f, p);

        if (goldBorder) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3f);
            p.setColor(GameConfig.GOLD);
            c.drawRoundRect(rect, 8f, 8f, p);
        }

        tp.setColor(GameConfig.TEXT);
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(textSize);
        c.drawText(label, x, y - 38f, tp);

        p.setStyle(Paint.Style.FILL);
    }

    private void drawFloatText(Canvas c, TroopGame.FloatText t) {
        String s;
        int color;

        switch (t.kind) {
            case TroopGame.KIND_PLUS:
                s = plusText[Math.min(45, Math.max(0, t.value))];
                color = GameConfig.PLUS;
                break;
            case TroopGame.KIND_MINUS:
                s = minusText[Math.min(45, Math.max(0, t.value))];
                color = GameConfig.MINUS;
                break;
            case TroopGame.KIND_MERGE:
                s = "合兵";
                color = GameConfig.GOLD;
                break;
            case TroopGame.KIND_COMMANDER:
                s = "主将";
                color = GameConfig.GOLD;
                break;
            case TroopGame.KIND_SPLIT:
                s = "分兵";
                color = GameConfig.SQUAD;
                break;
            default:
                s = "";
                color = GameConfig.TEXT;
                break;
        }

        float progress = 1f - t.life / t.maxLife;
        tp.setAlpha((int) (Math.max(0f, 1f - progress) * 255f));
        tp.setColor(color);
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(26f);
        c.drawText(s, t.x, t.y - progress * 34f, tp);
        tp.setAlpha(255);
    }

    /** 结算面板，游戏结束时由 render 绘制。 */
    private void drawOver(Canvas c, TroopGame g) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(GameConfig.SCRIM);
        c.drawRect(0f, 0f, 1280f, 720f, p);

        rect.set(340f, 190f, 940f, 530f);
        p.setColor(GameConfig.PANEL);
        c.drawRoundRect(rect, 18f, 18f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3f);
        p.setColor(GameConfig.GOLD);
        c.drawRoundRect(rect, 18f, 18f, p);
        p.setStyle(Paint.Style.FILL);

        tp.setTextAlign(Paint.Align.CENTER);
        tp.setColor(GameConfig.GOLD);
        tp.setTextSize(46f);
        c.drawText("全军覆没", 640f, 272f, tp);

        tp.setColor(GameConfig.TEXT);
        tp.setTextSize(30f);
        c.drawText(g.scoreText, 640f, 336f, tp);

        if (summaryKills != g.kills || summaryGenerals != g.generals || summaryBest != g.best) {
            summaryKills = g.kills;
            summaryGenerals = g.generals;
            summaryBest = g.best;
            summaryText = "歼敌 " + g.kills + "   斩将 " + g.generals;
            bestLineText = g.bestText;
        }
        tp.setTextSize(26f);
        tp.setColor(GameConfig.TEXT_DIM);
        c.drawText(summaryText, 640f, 390f, tp);
        c.drawText(bestLineText, 640f, 436f, tp);

        tp.setColor(GameConfig.GOLD);
        tp.setTextSize(26f);
        c.drawText("按 OK 再战", 640f, 494f, tp);
    }

    /** 暂停遮罩，由入口类在暂停时叠加绘制。 */
    public void drawPause(Canvas c) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(GameConfig.SCRIM);
        c.drawRect(0f, 0f, 1280f, 720f, p);

        rect.set(440f, 280f, 840f, 440f);
        p.setColor(GameConfig.PANEL);
        c.drawRoundRect(rect, 18f, 18f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3f);
        p.setColor(GameConfig.GOLD);
        c.drawRoundRect(rect, 18f, 18f, p);
        p.setStyle(Paint.Style.FILL);

        tp.setTextAlign(Paint.Align.CENTER);
        tp.setColor(GameConfig.GOLD);
        tp.setTextSize(42f);
        c.drawText("暂停", 640f, 355f, tp);
        tp.setColor(GameConfig.TEXT_DIM);
        tp.setTextSize(24f);
        c.drawText("按 OK / 暂停键继续", 640f, 408f, tp);
    }
}