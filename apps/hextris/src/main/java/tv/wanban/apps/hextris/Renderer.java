package tv.wanban.apps.hextris;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import tv.wanban.sdk.AppPalette;

final class Renderer {
    static final float CX = GameCore.CX;
    static final float CY = GameCore.CY;
    static final float INNER_A = GameCore.INNER_APOTHEM;
    static final float OUTER_A = GameCore.OUTER_APOTHEM;
    static final float LAYER_T = GameCore.LAYER_THICK;
    static final float COS30 = GameCore.COS30;
    static final float TAN30 = 0.57735026f;

    static final int[] COLORS = {
            0xFFFF6B6B,
            0xFF4ECDC4,
            0xFFFFD166,
            0xFF06D6A0,
            0xFFA78BFA,
            0xFFFF9F68,
    };

    static final String[] PANEL_BUTTONS = {"继续游戏", "最高分", "操作说明", "重新开始"};
    static final String[] HELP_LINES = {
            "左右方向：切换下落轨道",
            "OK：加速下落 / 开始",
            "相邻三边同色：自动消除",
            "每条边 9 层，堆满再落失败",
            "返回：打开面板 / 暂停",
            "菜单键：面板辅助入口"
    };

    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint webPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint hexFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path hexPath = new Path();

    final float[] webBuf = new float[320];
    final float[] fallBuf = new float[GameCore.MAX_BLOCKS * 4];
    final float[] slotBuf = new float[GameCore.SLOT_COUNT * GameCore.LAYERS * 4];
    final RectF panelRect = new RectF();
    final RectF buttonRect = new RectF();

    final StringBuilder sb = new StringBuilder();
    String scoreText = "0";
    String bestText = "HIGH SCORE  0";
    String stateText = "";
    int lastScore = -1;
    int lastBest = -1;
    int lastState = -1;

    Renderer() {
        textPaint.setColor(AppPalette.TEXT_PRIMARY);
        textPaint.setTextSize(28f);
        textPaint.setTextAlign(Paint.Align.CENTER);

        webPaint.setStyle(Paint.Style.STROKE);
        webPaint.setStrokeWidth(2.5f);
        webPaint.setColor(0x22FFFFFF);

        hexFillPaint.setStyle(Paint.Style.FILL);
        hexFillPaint.setColor(0xFF0B0F14);

        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeCap(Paint.Cap.BUTT);

        paint.setStyle(Paint.Style.FILL);
    }

    void render(Canvas c, GameCore core, boolean panelOpen, int panelPage, int panelIndex) {
        c.drawColor(AppPalette.BACKGROUND);
        drawWeb(c);
        drawSlots(c, core);
        drawFalling(c, core);
        drawHud(c, core);
        if (panelOpen) {
            drawPanel(c, core, panelPage, panelIndex);
        }
    }

    private void drawWeb(Canvas c) {
        // 内圈小六边形深色填充
        buildHexPath(INNER_A);
        c.drawPath(hexPath, hexFillPaint);

        int n = 0;
        // 9 层同心六边形环（含内圈、外圈）
        for (int l = 0; l <= GameCore.LAYERS; l++) {
            float a = INNER_A + l * LAYER_T;
            float r = a / COS30;
            for (int i = 0; i < 6; i++) {
                double a1 = Math.toRadians(-120 + i * 60);
                double a2 = Math.toRadians(-120 + (i + 1) * 60);
                webBuf[n++] = CX + r * (float) Math.cos(a1);
                webBuf[n++] = CY + r * (float) Math.sin(a1);
                webBuf[n++] = CX + r * (float) Math.cos(a2);
                webBuf[n++] = CY + r * (float) Math.sin(a2);
            }
        }
        // 6 条辐条
        float rIn = INNER_A / COS30;
        float rOut = OUTER_A / COS30;
        for (int i = 0; i < 6; i++) {
            double ang = Math.toRadians(-120 + i * 60);
            float cs = (float) Math.cos(ang);
            float sn = (float) Math.sin(ang);
            webBuf[n++] = CX + rIn * cs;
            webBuf[n++] = CY + rIn * sn;
            webBuf[n++] = CX + rOut * cs;
            webBuf[n++] = CY + rOut * sn;
        }
        c.drawLines(webBuf, 0, n, webPaint);
    }

    private void buildHexPath(float apothem) {
        float r = apothem / COS30;
        hexPath.reset();
        for (int i = 0; i < 6; i++) {
            double ang = Math.toRadians(-120 + i * 60);
            float x = CX + r * (float) Math.cos(ang);
            float y = CY + r * (float) Math.sin(ang);
            if (i == 0) {
                hexPath.moveTo(x, y);
            } else {
                hexPath.lineTo(x, y);
            }
        }
        hexPath.close();
    }

    /** 填充色：固定边、按层从内向外叠；切向长度随层半径变化。 */
    private void drawSlots(Canvas c, GameCore core) {
        linePaint.setStrokeWidth(LAYER_T - 3f);
        for (int color = 0; color < GameCore.COLOR_COUNT; color++) {
            int m = 0;
            for (int s = 0; s < 6; s++) {
                int count = core.slotCount[s];
                if (count <= 0) {
                    continue;
                }
                double normal = Math.toRadians(-90 + s * 60);
                float nx = (float) Math.cos(normal);
                float ny = (float) Math.sin(normal);
                float tx = -ny;
                float ty = nx;
                for (int k = 0; k < count; k++) {
                    if (core.slotColor[s * GameCore.LAYERS + k] != color) {
                        continue;
                    }
                    float a = INNER_A + (k + 0.5f) * LAYER_T;
                    float mx = CX + a * nx;
                    float my = CY + a * ny;
                    float half = a * TAN30;
                    slotBuf[m * 4] = mx - tx * half;
                    slotBuf[m * 4 + 1] = my - ty * half;
                    slotBuf[m * 4 + 2] = mx + tx * half;
                    slotBuf[m * 4 + 3] = my + ty * half;
                    m++;
                }
            }
            if (m > 0) {
                linePaint.setColor(COLORS[color]);
                c.drawLines(slotBuf, 0, m * 4, linePaint);
            }
        }
    }

    /** 下落色块：沿固定蜘蛛网轨道从外圈外向内，左右键只切轨道。 */
    private void drawFalling(Canvas c, GameCore core) {
        linePaint.setStrokeWidth(LAYER_T - 4f);
        for (int color = 0; color < GameCore.COLOR_COUNT; color++) {
            int m = 0;
            for (int i = 0; i < core.blockCount; i++) {
                GameCore.Block b = core.blocks[i];
                if (!b.active || b.color != color) {
                    continue;
                }
                int slot = (b.baseSlot + core.trackOffset) % GameCore.SLOT_COUNT;
                double normal = Math.toRadians(-90 + slot * 60);
                float nx = (float) Math.cos(normal);
                float ny = (float) Math.sin(normal);
                float tx = -ny;
                float ty = nx;
                float a = b.radius;
                float mx = CX + a * nx;
                float my = CY + a * ny;
                float half = Math.max(10f, a * TAN30);
                fallBuf[m * 4] = mx - tx * half;
                fallBuf[m * 4 + 1] = my - ty * half;
                fallBuf[m * 4 + 2] = mx + tx * half;
                fallBuf[m * 4 + 3] = my + ty * half;
                m++;
            }
            if (m > 0) {
                linePaint.setColor(COLORS[color]);
                c.drawLines(fallBuf, 0, m * 4, linePaint);
            }
        }
    }

    private void drawHud(Canvas c, GameCore core) {
        if (core.score != lastScore) {
            lastScore = core.score;
            sb.setLength(0);
            sb.append(core.score);
            scoreText = sb.toString();
        }
        if (core.bestScore != lastBest) {
            lastBest = core.bestScore;
            sb.setLength(0);
            sb.append("HIGH SCORE  ").append(core.bestScore);
            bestText = sb.toString();
        }
        if (core.state != lastState) {
            lastState = core.state;
            if (core.state == GameCore.STATE_READY) {
                stateText = "按 OK 开始";
            } else if (core.state == GameCore.STATE_GAME_OVER) {
                stateText = "按 OK 重开";
            } else {
                stateText = "";
            }
        }

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(32f);
        textPaint.setColor(AppPalette.TEXT_PRIMARY);
        c.drawText(scoreText, CX, CY + 11f, textPaint);

        textPaint.setTextSize(24f);
        textPaint.setColor(AppPalette.TEXT_SECONDARY);
        c.drawText(bestText, CX, 52f, textPaint);

        if (stateText.length() > 0) {
            textPaint.setTextSize(40f);
            textPaint.setColor(AppPalette.ACCENT);
            c.drawText(stateText, CX, CY - OUTER_A - 40f, textPaint);
        }
    }

    private void drawPanel(Canvas c, GameCore core, int page, int index) {
        paint.setColor(AppPalette.SCRIM);
        c.drawRect(0f, 0f, 1280f, 720f, paint);

        panelRect.set(340f, 110f, 940f, 610f);
        paint.setColor(AppPalette.SURFACE_ELEVATED);
        c.drawRoundRect(panelRect, 24f, 24f, paint);

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(44f);
        textPaint.setColor(AppPalette.PRIMARY);
        if (page == 0) {
            c.drawText("菜单", 640f, 180f, textPaint);
        } else if (page == 1) {
            c.drawText("最高分", 640f, 180f, textPaint);
        } else {
            c.drawText("操作说明", 640f, 180f, textPaint);
        }

        if (page == 0) {
            for (int i = 0; i < PANEL_BUTTONS.length; i++) {
                float y = 230f + i * 78f;
                buttonRect.set(430f, y, 850f, y + 56f);
                if (i == index) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(4f);
                    paint.setColor(AppPalette.PRIMARY);
                    c.drawRoundRect(buttonRect, 16f, 16f, paint);
                    paint.setStyle(Paint.Style.FILL);
                } else {
                    paint.setColor(AppPalette.SURFACE);
                    c.drawRoundRect(buttonRect, 16f, 16f, paint);
                }
                textPaint.setTextSize(30f);
                textPaint.setColor(i == index ? AppPalette.PRIMARY : AppPalette.TEXT_PRIMARY);
                c.drawText(PANEL_BUTTONS[i], 640f, y + 38f, textPaint);
            }
        } else if (page == 1) {
            textPaint.setTextSize(36f);
            textPaint.setColor(AppPalette.ACCENT);
            c.drawText(core.bestScore > 0 ? ("最高分  " + core.bestScore) : "暂无记录", 640f, 300f, textPaint);
            textPaint.setTextSize(28f);
            textPaint.setColor(AppPalette.TEXT_SECONDARY);
            c.drawText("OK / 返回 回菜单", 640f, 520f, textPaint);
        } else {
            textPaint.setTextSize(26f);
            textPaint.setColor(AppPalette.TEXT_PRIMARY);
            for (int i = 0; i < HELP_LINES.length; i++) {
                c.drawText(HELP_LINES[i], 640f, 250f + i * 44f, textPaint);
            }
            textPaint.setTextSize(28f);
            textPaint.setColor(AppPalette.TEXT_SECONDARY);
            c.drawText("OK / 返回 回菜单", 640f, 560f, textPaint);
        }

        textPaint.setTextSize(22f);
        textPaint.setColor(AppPalette.TEXT_MUTED);
        c.drawText("上下选择  OK 确认  返回 关闭/暂停", 640f, 650f, textPaint);
    }
}