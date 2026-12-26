package tv.wanban.apps.hextris;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import tv.wanban.sdk.AppPalette;

final class Renderer {
    static final float CX = GameCore.CX;
    static final float CY = GameCore.CY;
    static final float INNER_R = GameCore.INNER_R;
    static final float OUTER_R = GameCore.OUTER_R;
    static final float SLOT_THICK = GameCore.SLOT_THICK;
    static final float INNER_APOTHEM = GameCore.INNER_APOTHEM;

    static final float SLOT_LEN = INNER_R * 0.82f;      // 槽内条的长度（切向）
    static final float SLOT_STROKE = SLOT_THICK - 4f;   // 槽内条的厚度（径向）
    static final float FALL_STROKE = INNER_R * 0.82f;   // 下落条的切向宽度
    static final float FALL_LEN = SLOT_THICK - 4f;      // 下落条的径向厚度

    static final int[] COLORS = {
            0xFFFF6B6B, // 珊瑚红
            0xFF4ECDC4, // 青
            0xFFFFD166, // 琥珀黄
            0xFF06D6A0, // 薄荷绿
            0xFFA78BFA, // 紫
            0xFFFF9F68, // 橙
    };

    static final float[] DIR_COS = new float[6];
    static final float[] DIR_SIN = new float[6];
    static final float[] TAN_X = new float[6];
    static final float[] TAN_Y = new float[6];

    static {
        for (int i = 0; i < 6; i++) {
            double rad = Math.toRadians(-90 + i * 60);
            DIR_COS[i] = (float) Math.cos(rad);
            DIR_SIN[i] = (float) Math.sin(rad);
            TAN_X[i] = -(float) Math.sin(rad);
            TAN_Y[i] = (float) Math.cos(rad);
        }
    }

    static final String[] PANEL_BUTTONS = {"继续游戏", "最高分", "操作说明", "重新开始"};
    static final String[] HELP_LINES = {
            "左右方向：旋转六边形",
            "OK：加速下落 / 开始",
            "相邻三边同色：自动消除",
            "返回：打开面板 / 暂停",
            "菜单键：面板辅助入口",
            "上下方向：面板内选择"
    };

    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint hexFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint hexStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    final float[] vertexX = new float[6];
    final float[] vertexY = new float[6];
    final float[] hexLineBuf = new float[6 * 4];
    final float[] fallBuf = new float[GameCore.MAX_BLOCKS * 4];
    final float[] slotBuf = new float[GameCore.SLOT_COUNT * GameCore.SLOT_CAP * 4];
    final RectF panelRect = new RectF();
    final RectF buttonRect = new RectF();

    final StringBuilder sb = new StringBuilder();
    String scoreText = "";
    String bestText = "";
    String stateText = "";
    int lastScore = -1;
    int lastBest = -1;
    int lastState = -1;

    Renderer() {
        textPaint.setColor(AppPalette.TEXT_PRIMARY);
        textPaint.setTextSize(28f);
        textPaint.setTextAlign(Paint.Align.LEFT);

        hexFillPaint.setStyle(Paint.Style.FILL);
        hexStrokePaint.setStyle(Paint.Style.STROKE);
        hexStrokePaint.setStrokeWidth(6f);
        hexStrokePaint.setColor(AppPalette.OUTLINE);

        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeCap(Paint.Cap.BUTT);
        linePaint.setStrokeJoin(Paint.Join.MITER);

        paint.setStyle(Paint.Style.FILL);
    }

    void render(Canvas c, GameCore core, boolean panelOpen, int panelPage, int panelIndex) {
        c.drawColor(AppPalette.BACKGROUND);
        drawBoard(c, core);
        drawSlots(c, core);
        drawFalling(c, core);
        drawHud(c, core);
        if (panelOpen) {
            drawPanel(c, core, panelPage, panelIndex);
        }
    }

    private void drawBoard(Canvas c, GameCore core) {
        // 外圈大六边形：深色场地 + 安全线描边
        float angle = core.boardAngle;
        buildHexVertices(angle, OUTER_R);
        hexFillPaint.setColor(AppPalette.SURFACE);
        drawHexFill(c, hexFillPaint);
        buildHexLines(angle, OUTER_R);
        c.drawLines(hexLineBuf, 0, 24, hexStrokePaint);

        // 内部小六边形：承接底座
        buildHexVertices(angle, INNER_R);
        hexFillPaint.setColor(0xFF0B0F14);
        drawHexFill(c, hexFillPaint);
        hexStrokePaint.setColor(AppPalette.PRIMARY);
        buildHexLines(angle, INNER_R);
        c.drawLines(hexLineBuf, 0, 24, hexStrokePaint);
    }

    private void buildHexVertices(float angle, float radius) {
        for (int i = 0; i < 6; i++) {
            double rad = Math.toRadians(angle - 90 + i * 60);
            vertexX[i] = CX + radius * (float) Math.cos(rad);
            vertexY[i] = CY + radius * (float) Math.sin(rad);
        }
    }

    private void drawHexFill(Canvas c, Paint p) {
        c.save();
        // 用 6 个三角形拼六边形，避免 Path 分配；也可用 drawLines 粗描边，
        // 这里直接按顶点画三角形，热路径不 new Path。
        for (int i = 0; i < 6; i++) {
            int j = (i + 1) % 6;
            c.drawLine(CX, CY, vertexX[i], vertexY[i], p);
            c.drawLine(vertexX[i], vertexY[i], vertexX[j], vertexY[j], p);
        }
        c.restore();
    }

    private void buildHexLines(float angle, float radius) {
        for (int i = 0; i < 6; i++) {
            double rad = Math.toRadians(angle - 90 + i * 60);
            vertexX[i] = CX + radius * (float) Math.cos(rad);
            vertexY[i] = CY + radius * (float) Math.sin(rad);
        }
        for (int i = 0; i < 6; i++) {
            int j = (i + 1) % 6;
            hexLineBuf[i * 4] = vertexX[i];
            hexLineBuf[i * 4 + 1] = vertexY[i];
            hexLineBuf[i * 4 + 2] = vertexX[j];
            hexLineBuf[i * 4 + 3] = vertexY[j];
        }
    }

    /** 槽内条：沿边切向，按颜色分组批量提交。 */
    private void drawSlots(Canvas c, GameCore core) {
        float angle = core.boardAngle;
        linePaint.setStrokeWidth(SLOT_STROKE);
        for (int color = 0; color < GameCore.COLOR_COUNT; color++) {
            int m = 0;
            for (int s = 0; s < 6; s++) {
                int count = core.slotCount[s];
                if (count <= 0) {
                    continue;
                }
                double rad = Math.toRadians(angle - 90 + s * 60);
                float nx = (float) Math.cos(rad);
                float ny = (float) Math.sin(rad);
                float tx = -ny;
                float ty = nx;
                for (int k = 0; k < count; k++) {
                    if (core.slotColor[s * GameCore.SLOT_CAP + k] != color) {
                        continue;
                    }
                    float r = INNER_APOTHEM + (k + 0.5f) * SLOT_THICK;
                    float mx = CX + r * nx;
                    float my = CY + r * ny;
                    float half = SLOT_LEN * 0.5f;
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

    /** 下落条：径向矩形条，不是小球。 */
    private void drawFalling(Canvas c, GameCore core) {
        linePaint.setStrokeWidth(FALL_STROKE);
        for (int color = 0; color < GameCore.COLOR_COUNT; color++) {
            int m = 0;
            for (int i = 0; i < core.blockCount; i++) {
                GameCore.Block b = core.blocks[i];
                if (!b.active || b.color != color) {
                    continue;
                }
                float nx = DIR_COS[b.dirIndex];
                float ny = DIR_SIN[b.dirIndex];
                float r0 = b.radius - FALL_LEN * 0.5f;
                float r1 = b.radius + FALL_LEN * 0.5f;
                fallBuf[m * 4] = CX + r0 * nx;
                fallBuf[m * 4 + 1] = CY + r0 * ny;
                fallBuf[m * 4 + 2] = CX + r1 * nx;
                fallBuf[m * 4 + 3] = CY + r1 * ny;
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
            if (core.bestScore > 0) {
                sb.setLength(0);
                sb.append("HIGH SCORE  ").append(core.bestScore);
                bestText = sb.toString();
            } else {
                bestText = "HIGH SCORE  0";
            }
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

        // 中心小六边形内的分数，类似原版截图
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(40f);
        textPaint.setColor(AppPalette.TEXT_PRIMARY);
        c.drawText(scoreText, CX, CY + 14f, textPaint);

        // 顶部最高分
        textPaint.setTextSize(26f);
        textPaint.setColor(AppPalette.TEXT_SECONDARY);
        c.drawText(bestText, CX, 56f, textPaint);

        if (stateText.length() > 0) {
            textPaint.setTextSize(44f);
            textPaint.setColor(AppPalette.ACCENT);
            c.drawText(stateText, CX, CY - OUTER_R - 30f, textPaint);
        }
        textPaint.setTextAlign(Paint.Align.LEFT);
    }

    private void drawPanel(Canvas c, GameCore core, int page, int index) {
        paint.setStyle(Paint.Style.FILL);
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
        textPaint.setTextAlign(Paint.Align.LEFT);
    }
}