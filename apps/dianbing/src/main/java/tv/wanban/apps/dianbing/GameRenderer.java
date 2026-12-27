package tv.wanban.apps.dianbing;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

public final class GameRenderer {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();

    private final String[] numText = new String[46];
    private final String[] plusText = new String[46];
    private final String[] minusText = new String[46];
    private final String[] remnantText = new String[46];
    private final String[] cooldownText = new String[61];

    public GameRenderer() {
        for (int i = 0; i < 46; i++) {
            numText[i] = String.valueOf(i);
            plusText[i] = "+" + i;
            minusText[i] = "-" + i;
            remnantText[i] = "残部 +" + i;
        }
        for (int i = 0; i < 61; i++) {
            cooldownText[i] = "冷却 " + i + " 秒";
        }
    }

    public void render(Canvas c, TroopGame g, long now) {
        c.drawColor(GameConfig.BG);

        // 合围预警 / 合围进行中：5 道亮红
        boolean alert = g.sweepActive || g.sweepWarning();

        p.setStyle(Paint.Style.FILL);
        p.setColor(alert ? GameConfig.LANE_ALERT : GameConfig.LANE_BG);
        for (int i = 0; i < GameConfig.LANES; i++) {
            float y = GameConfig.LANE_Y[i];
            c.drawRect(0f, y - 55f, 1280f, y + 55f, p);
        }

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(alert ? 3f : 2f);
        p.setColor(alert ? GameConfig.ENEMY : GameConfig.LINE);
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
        c.drawText(g.bestText, 820f, 48f, tp);

        tp.setColor(GameConfig.GOLD);
        c.drawText(g.remnantText, 1030f, 48f, tp);

        // 状态提示：集结/冷却/合围预警
        if (g.statusText.length() > 0) {
            rect.set(500f, 82f, 780f, 112f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(GameConfig.HUD_BG);
            c.drawRoundRect(rect, 8f, 8f, p);

            tp.setColor(GameConfig.GOLD);
            tp.setTextAlign(Paint.Align.CENTER);
            tp.setTextSize(22f);
            c.drawText(g.statusText, 640f, 104f, tp);
        }

        // 树林
        for (int i = 0; i < g.bushCount; i++) {
            drawBush(c, g.bushes[i]);
        }

        // 敌队
        for (int i = 0; i < g.enemyCount; i++) {
            drawEnemy(c, g.enemies[i]);
        }

        // 我方
        for (int i = 0; i < g.squadCount; i++) {
            drawSquad(c, g.squads[i]);
        }

        // 飘字
        for (int i = 0; i < g.textCount; i++) {
            drawFloatText(c, g.texts[i]);
        }

        if (g.over) {
            drawOver(c, g);
        }
    }

    private void drawBush(Canvas c, TroopGame.Bush b) {
        float y = GameConfig.LANE_Y[b.lane];

        if (b.type == 0) {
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
        float badgeX = Math.min(e.x, 1240f);

        // 敌队已经红色，只显示数字；敌将用更大角标 + 金边 + 大旗区分
        drawBadge(
                c,
                badgeX,
                y,
                numText[idx],
                e.general ? 76f : 58f,
                GameConfig.ENEMY_DARK,
                e.general,
                e.general ? 32f : 30f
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
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        c.drawCircle(x, y - 16f, 9f, p);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(4f);
        p.setColor(color);
        c.drawLine(x, y - 7f, x, y + 16f, p);
        c.drawLine(x - 13f, y + 2f, x + 13f, y + 2f, p);
        c.drawLine(x, y + 16f, x - 10f, y + 32f, p);
        c.drawLine(x, y + 16f, x + 10f, y + 32f, p);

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
        rect.set(x - width / 2f, y - 62f, x + width / 2f, y - 28f);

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
        c.drawText(label, x, y - 36f, tp);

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
                s = "归队";
                color = GameConfig.GOLD;
                break;
            case TroopGame.KIND_COMMANDER:
                s = "主将";
                color = GameConfig.GOLD;
                break;
            case TroopGame.KIND_SPLIT:
                s = "拆队";
                color = GameConfig.SQUAD;
                break;
            case TroopGame.KIND_GATHER:
                s = "集结 15s";
                color = GameConfig.GOLD;
                break;
            case TroopGame.KIND_COOLDOWN:
                s = cooldownText[Math.min(60, Math.max(0, t.value))];
                color = GameConfig.TEXT_DIM;
                break;
            case TroopGame.KIND_MINIMUM:
                s = "已是最少队数";
                color = GameConfig.TEXT;
                break;
            case TroopGame.KIND_REMNANT:
                s = remnantText[Math.min(45, Math.max(0, t.value))];
                color = GameConfig.MINUS;
                break;
            default:
                s = "";
                color = GameConfig.TEXT;
                break;
        }

        float alpha = Math.max(0f, Math.min(1f, t.life / t.maxLife));
        float up = (t.maxLife - t.life) * 30f;

        tp.setColor(color);
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(26f);
        tp.setAlpha((int) (255 * alpha));
        c.drawText(s, t.x, t.y - up, tp);
        tp.setAlpha(255);
    }

    private void drawOver(Canvas c, TroopGame g) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(GameConfig.SCRIM);
        c.drawRect(0f, 0f, 1280f, 720f, p);

        rect.set(340f, 220f, 940f, 500f);
        p.setColor(GameConfig.PANEL);
        c.drawRoundRect(rect, 16f, 16f, p);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3f);
        p.setColor(GameConfig.GOLD);
        c.drawRoundRect(rect, 16f, 16f, p);
        p.setStyle(Paint.Style.FILL);

        tp.setColor(GameConfig.TEXT);
        tp.setTextAlign(Paint.Align.CENTER);

        tp.setTextSize(48f);
        c.drawText("本局结束", 640f, 290f, tp);

        tp.setTextSize(34f);
        c.drawText(g.scoreText, 640f, 350f, tp);
        c.drawText(g.bestText, 640f, 400f, tp);

        tp.setTextSize(28f);
        tp.setColor(GameConfig.TEXT_DIM);
        c.drawText("按 OK 重开", 640f, 460f, tp);
    }
}
