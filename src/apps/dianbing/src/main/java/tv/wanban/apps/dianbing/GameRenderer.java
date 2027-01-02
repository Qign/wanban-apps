package tv.wanban.apps.dianbing;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

/** Lightweight visual feedback for the dispatch playtest; no runtime assets. */
public final class GameRenderer {
    public boolean showPreview = true;
    public boolean hasSavedRound;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final String[] numbers = new String[91];
    private final String[] additions = new String[91];
    private final String[] losses = new String[91];
    private final String[] victory = new String[91];
    private final String[] costly = new String[91];
    private final String[] defeat = new String[91];
    private final String[] draw = new String[91];
    private final String[] saved = new String[91];

    public GameRenderer() {
        for (int i = 0; i < numbers.length; i++) {
            numbers[i] = String.valueOf(i); additions[i] = "+" + i; losses[i] = "-" + i;
            victory[i] = "胜 +" + i; costly[i] = "胜 -" + i;
            defeat[i] = "败 -" + i; draw[i] = "平 -" + i;
            saved[i] = "救 " + i;
        }
    }
    public void render(Canvas c, TroopGame g) {
        c.drawColor(GameConfig.BG);
        for (int i = 0; i < GameConfig.LANES; i++) {
            float y = GameConfig.LANE_Y[i];
            fill(c, 0, y - 54, 1280, y + 54, GameConfig.LANE_BG);
            line(c, 0, y + 54, 1280, y + 54, GameConfig.LINE, 2f);
            label(c, numbers[i + 1], 24, y + 10, 20, GameConfig.TEXT_DIM, Paint.Align.LEFT);
        }
        line(c, GameConfig.SQUAD_X, 94, GameConfig.SQUAD_X, 632, GameConfig.LINE, 2f);
        for (TroopGame.Arrow a : g.arrows) if (a.alive) {
            float x = Math.min(a.x + 100f, 1180f), y = GameConfig.LANE_Y[a.lane];
            int color = a.resolved ? GameConfig.TEXT_DIM : GameConfig.ARROW;
            fill(c, a.x - 14, y - 50, a.x + 14, y + 50, GameConfig.ARROW_DARK);
            for (int i = 0; i < 4; i++) {
                float yy = y - 30 + i * 20;
                line(c, a.x + 9, yy - 10, a.x - 10, yy + 6, color, 3f);
                line(c, a.x - 10, yy + 6, a.x - 1, yy + 5, color, 2f);
            }
            label(c, a.resolved ? (a.loss == 0 ? "已避开" : "箭雨落下") : "箭雨 25%", x, y - 10, 23, color, Paint.Align.CENTER);
            label(c, a.resolved ? (a.loss == 0 ? "" : "−" + a.loss + " 人") : "预计 −" + TroopGame.arrowDamage(g.mainCount) + " 人",
                    x, y + 29, 24, color, Paint.Align.CENTER);
        }
        // Route feedback connects the source army and the selected rescue.
        TroopGame.Rescue target = g.dispatchTarget();
        if (target != null) {
            line(c, 420, g.mainY, Math.min(target.x, 1220), GameConfig.LANE_Y[target.lane],
                    GameConfig.LINE, 2f);
        }
        if (g.partyActive) {
            line(c, 400, g.mainY, g.partyX, g.partyY, GameConfig.SQUAD_DARK, 3f);
        }
        for (TroopGame.Rescue r : g.rescues) if (r.alive) {
            float x = Math.min(r.x, 1220f), y = GameConfig.LANE_Y[r.lane];
            for (int i = 0; i < 3; i++) soldier(c, r.x - i * 18, y + (i % 2) * 10, GameConfig.PLUS, .7f);
            badge(c, x, y - 21, r.count > GameConfig.TOTAL_CAP - g.total() ? saved[bound(r.count)] : additions[bound(r.count)], GameConfig.SQUAD_DARK,
                    r == target || r.reserved ? GameConfig.GOLD : GameConfig.PLUS, 82);
            if (r == target) label(c, "OK 救援", x, y + 47, 22, GameConfig.GOLD, Paint.Align.CENTER);
        }
        for (TroopGame.Enemy e : g.enemies) if (e.alive) {
            float x = Math.min(e.x, 1220), y = GameConfig.LANE_Y[e.lane];
            crowd(c, e.x, y, e.count, GameConfig.ENEMY);
            badge(c, x, y - 21, numbers[bound(e.count)], GameConfig.ENEMY_DARK,
                    e.gate ? GameConfig.GOLD : GameConfig.ENEMY, 72);
            if (showPreview && !e.resolved && e.x >= 435 && g.mainCount > 0) {
                int after = g.collisionAfter(g.mainCount, e.count), net = after - g.mainCount;
                String preview = g.mainCount > e.count ? (net >= 0 ? victory[bound(net)] : costly[bound(-net)])
                        : g.mainCount < e.count ? defeat[bound(-net)] : draw[bound(-net)];
                label(c, preview, x, y + 48, 23, g.mainCount > e.count ? GameConfig.PLUS : GameConfig.MINUS,
                        Paint.Align.CENTER);
            }
        }
        if (g.mainCount > 0) {
            crowd(c, GameConfig.SQUAD_X, g.mainY, g.mainCount, GameConfig.SQUAD);
            line(c, 413, g.mainY - 16, 413, g.mainY - 50, GameConfig.GOLD, 3);
            fill(c, 413, g.mainY - 50, 435, g.mainY - 37, GameConfig.GOLD);
            badge(c, GameConfig.SQUAD_X, g.mainY - 21, numbers[bound(g.mainCount)],
                    GameConfig.SQUAD_DARK, GameConfig.GOLD, 82);
        } else if (g.partyActive) {
            label(c, "等待归队", GameConfig.SQUAD_X, g.mainY + 8, 24, GameConfig.TEXT_DIM, Paint.Align.CENTER);
        }
        if (g.partyActive) {
            crowd(c, g.partyX, g.partyY, g.partyCount, GameConfig.SQUAD);
            badge(c, g.partyX, g.partyY - 21, numbers[bound(g.partyCount)],
                    GameConfig.SQUAD_DARK, GameConfig.GOLD, 82);
            label(c, g.partyPickedUp ? (g.missionAge >= 3.2f ? "带兵归队" : "救援集结") : "前往救援", g.partyX, g.partyY + 48,
                    22, GameConfig.GOLD, Paint.Align.CENTER);
        }
        for (TroopGame.FloatText t : g.texts) if (t.life > 0f) {
            label(c, t.kind == TroopGame.RESCUED ? saved[bound(t.value)]
                            : t.kind == TroopGame.PLUS ? additions[bound(t.value)] : losses[bound(t.value)],
                    Math.max(80, Math.min(1200, t.x + 85)), Math.max(120, t.y - (1 - t.life) * 25),
                    30, t.kind == TroopGame.MINUS ? GameConfig.MINUS : GameConfig.PLUS, Paint.Align.CENTER);
        }
        drawHud(c, g);
        if (!g.started) drawReady(c);
        else if (g.over) drawOver(c, g);
    }
    private void drawHud(Canvas c, TroopGame g) {
        fill(c, 0, 0, 1280, 88, GameConfig.HUD_BG);
        label(c, g.mainText, 28, 35, 29, GameConfig.TEXT, Paint.Align.LEFT);
        label(c, g.bannerUntil > g.elapsed ? g.bannerText : "点兵三国 0.1.5 · " + g.stageText, 680, 32, 22,
                g.bannerUntil > g.elapsed ? GameConfig.GOLD : GameConfig.TEXT_DIM, Paint.Align.CENTER);
        label(c, g.timeText, 1245, 35, 30, GameConfig.GOLD, Paint.Align.RIGHT);
        label(c, g.scoreText, 28, 73, 24, GameConfig.TEXT_DIM, Paint.Align.LEFT);
        if (g.partyActive) label(c, g.partyText, 680, 72, 25, GameConfig.GOLD, Paint.Align.CENTER);
        label(c, g.bestText, 1245, 72, 23, GameConfig.TEXT_DIM, Paint.Align.RIGHT);
        float progress = g.escaped ? ((g.elapsed - 90f) % 60f) / 60f : g.elapsed / GameConfig.ROUND_SECONDS;
        fill(c, 0, 88, 1280 * Math.min(1f, progress), 92, g.escaped ? GameConfig.ARROW : GameConfig.GOLD);
        fill(c, 0, 636, 1280, 720, GameConfig.HUD_BG);
        label(c, g.statusText, 640, 668, 27, GameConfig.GOLD, Paint.Align.CENTER);
        label(c, g.hintText, 640, 704, 23, GameConfig.TEXT_DIM, Paint.Align.CENTER);
    }
    private void drawReady(Canvas c) {
        fill(c, 0, 0, 1280, 720, GameConfig.SCRIM);
        panel(c);
        label(c, "收拢散兵 · 带队突围", 640, 230, 40, GameConfig.GOLD, Paint.Align.CENTER);
        label(c, "上下换道收兵 · 金框出现时 OK 派兵救援", 640, 289, 28, GameConfig.TEXT, Paint.Align.CENTER);
        label(c, "箭雨扣主队 25%：看预计损失，换道或派兵避险", 640, 335, 27, GameConfig.ARROW, Paint.Align.CENTER);
        label(c, "援队 4 秒归队；派出期间主队变弱，小心迎敌", 640, 381, 26, GameConfig.TEXT, Paint.Align.CENTER);
        label(c, "90 秒突围后进入追击战 · 挑战坚持时间与得分", 640, 427, 26, GameConfig.TEXT, Paint.Align.CENTER);
        label(c, hasSavedRound ? "已有进度：按返回，在暂停菜单继续已存突围" : "满编 45 人，多救的人护送撤离仍计分 · 返回暂停", 640, 469, 23, GameConfig.TEXT_DIM, Paint.Align.CENTER);
        label(c, hasSavedRound ? "按 OK 开始新局" : "按 OK 出发", 640, 523, 33, GameConfig.GOLD, Paint.Align.CENTER);
    }
    private void drawOver(Canvas c, TroopGame g) {
        fill(c, 0, 0, 1280, 720, GameConfig.SCRIM); panel(c);
        label(c, g.escaped ? "追击战结束" : "全军失散", 640, 236, 44, GameConfig.GOLD, Paint.Align.CENTER);
        label(c, "坚持 " + TroopGame.clock(g.elapsed) + " · " + g.stageName(), 640, 302, 34, GameConfig.TEXT, Paint.Align.CENTER);
        label(c, g.resultText, 640, 362, 27, GameConfig.TEXT_DIM, Paint.Align.CENTER);
        label(c, "本局 " + g.score() + " 分   最高 " + g.best + " 分", 640, 422, 30, GameConfig.TEXT, Paint.Align.CENTER);
        label(c, g.escaped ? "90 秒带出 " + g.breakoutCount + " 人 · 箭雨命中 " + g.arrowHits + " 次，损失 " + g.arrowLoss + " 人"
                : "看箭雨预警，试试换道或把握派兵时机", 640, 471, 24, GameConfig.TEXT_DIM, Paint.Align.CENTER);
        label(c, "按 OK 再试一次", 640, 529, 32, GameConfig.GOLD, Paint.Align.CENTER);
    }
    private void panel(Canvas c) {
        p.setStyle(Paint.Style.FILL); p.setColor(GameConfig.PANEL);
        rect.set(180, 165, 1100, 570); c.drawRoundRect(rect, 16, 16, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2); p.setColor(GameConfig.GOLD);
        c.drawRoundRect(rect, 16, 16, p); p.setStyle(Paint.Style.FILL);
    }
    private void crowd(Canvas c, float x, float y, int count, int color) {
        int shown = Math.min(count, 15);
        for (int i = shown - 1; i >= 0; i--) {
            soldier(c, x - (i / 3) * 24 - 18, y + (i % 3 - 1) * 13, color, .58f);
        }
        soldier(c, x, y, color, 1f);
    }
    private void soldier(Canvas c, float x, float y, int color, float scale) {
        p.setColor(color); p.setStyle(Paint.Style.FILL);
        c.drawCircle(x, y - 12 * scale, 6 * scale, p);
        line(c, x, y - 5 * scale, x, y + 12 * scale, color, 3 * scale);
        line(c, x - 8 * scale, y, x + 8 * scale, y, color, 3 * scale);
        line(c, x, y + 12 * scale, x - 7 * scale, y + 22 * scale, color, 3 * scale);
        line(c, x, y + 12 * scale, x + 7 * scale, y + 22 * scale, color, 3 * scale);
    }
    private void badge(Canvas c, float x, float y, String value, int bg, int border, float width) {
        rect.set(x - width / 2, y - 26, x + width / 2, y + 10);
        p.setColor(bg); p.setStyle(Paint.Style.FILL); c.drawRoundRect(rect, 8, 8, p);
        p.setColor(border); p.setStrokeWidth(2); p.setStyle(Paint.Style.STROKE); c.drawRoundRect(rect, 8, 8, p);
        p.setStyle(Paint.Style.FILL); label(c, value, x, y + 2, 29, GameConfig.TEXT, Paint.Align.CENTER);
    }
    private void fill(Canvas c, float l, float t, float r, float b, int color) {
        p.setColor(color); p.setStyle(Paint.Style.FILL); c.drawRect(l, t, r, b, p);
    }
    private void line(Canvas c, float x, float y, float xx, float yy, int color, float width) {
        p.setColor(color); p.setStrokeWidth(width); c.drawLine(x, y, xx, yy, p);
    }
    private void label(Canvas c, String s, float x, float y, float size, int color, Paint.Align align) {
        text.setColor(color); text.setTextSize(size); text.setTextAlign(align); c.drawText(s, x, y, text);
    }
    private static int bound(int value) { return Math.min(90, Math.max(0, value)); }
}
