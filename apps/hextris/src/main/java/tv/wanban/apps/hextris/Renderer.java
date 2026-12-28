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
    static final float FALL_RADIUS = 13f;

    /**
     * 6 种高区分度颜色：红 / 蓝 / 黄 / 绿 / 紫 / 白，色相彼此拉开，避免原先青与绿、红与橙相近的问题。
     */
    static final int[] COLORS = {
            0xFFFF3B30, // 红
            0xFF2F7BFF, // 蓝
            0xFFFFD60A, // 黄
            0xFF2ED573, // 绿
            0xFFC44DFF, // 紫
            0xFFF5F7FA, // 白
    };

    static final int PANEL_BUTTON_COUNT = 5;
    static final String[] PANEL_BUTTONS = {"继续游戏", "难度", "最高分", "操作说明", "重新开始"};
    static final String[] HELP_LINES = {
            "左右方向：旋转蛛网与已落色块",
            "开始前左右：切换难度（简单/一般/困难）",
            "简单每批 1 颗；一般最多 2 颗",
            "困难：1 颗 → 2 颗 → 3 颗",
            "OK：加速下落 / 开始",
            "横向/纵向/2+1 同色消除，每条边 9 层",
            "返回：打开面板 / 暂停"
    };
    static final float CHIP_LEFT = 28f;
    static final float CHIP_RIGHT = 208f;
    static final float CHIP_TOP = 78f;
    static final float CHIP_H = 44f;
    static final float CHIP_GAP = 10f;

    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint webPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint hexFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path hexPath = new Path();
    final Path[] cellPaths = new Path[GameCore.SLOT_COUNT * GameCore.LAYERS];

    final float[] webBuf = new float[320];
    final RectF panelRect = new RectF();
    final RectF buttonRect = new RectF();

    final StringBuilder sb = new StringBuilder();
    String scoreText = "0";
    String stateText = "";
    int lastScore = -1;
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

        paint.setStyle(Paint.Style.FILL);

        buildCellPaths();
    }

    void render(Canvas c, GameCore core, boolean panelOpen, int panelPage, int panelIndex) {
        c.drawColor(AppPalette.BACKGROUND);
        // 蛛网连同已落色块一起旋转；下落色块与 HUD 保持屏幕坐标不动
        c.save();
        c.translate(CX, CY);
        c.rotate(core.webRotation * 60f);
        c.translate(-CX, -CY);
        drawCenter(c);
        drawFilledCells(c, core);
        drawWebLines(c);
        c.restore();
        drawFalling(c, core);
        drawHud(c, core);
        drawDifficulty(c, core);
        if (panelOpen) {
            drawPanel(c, core, panelPage, panelIndex);
        }
    }

    private void buildCellPaths() {
        for (int s = 0; s < GameCore.SLOT_COUNT; s++) {
            double normal = Math.toRadians(-90 + s * 60);
            float nx = (float) Math.cos(normal);
            float ny = (float) Math.sin(normal);
            float tx = -ny;
            float ty = nx;
            for (int k = 0; k < GameCore.LAYERS; k++) {
                float a0 = INNER_A + k * LAYER_T;
                float a1 = a0 + LAYER_T;
                float h0 = a0 * TAN30;
                float h1 = a1 * TAN30;
                float cx0 = CX + a0 * nx;
                float cy0 = CY + a0 * ny;
                float cx1 = CX + a1 * nx;
                float cy1 = CY + a1 * ny;
                Path p = new Path();
                p.moveTo(cx0 - tx * h0, cy0 - ty * h0);
                p.lineTo(cx0 + tx * h0, cy0 + ty * h0);
                p.lineTo(cx1 + tx * h1, cy1 + ty * h1);
                p.lineTo(cx1 - tx * h1, cy1 - ty * h1);
                p.close();
                cellPaths[s * GameCore.LAYERS + k] = p;
            }
        }
    }

    private void drawCenter(Canvas c) {
        buildHexPath(INNER_A);
        c.drawPath(hexPath, hexFillPaint);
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

    private void drawFilledCells(Canvas c, GameCore core) {
        paint.setStyle(Paint.Style.FILL);
        for (int color = 0; color < GameCore.COLOR_COUNT; color++) {
            paint.setColor(COLORS[color]);
            for (int i = 0; i < GameCore.SLOT_COUNT * GameCore.LAYERS; i++) {
                if (core.grid[i] == color) {
                    c.drawPath(cellPaths[i], paint);
                }
            }
        }
    }

    private void drawWebLines(Canvas c) {
        int n = 0;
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

    private void drawFalling(Canvas c, GameCore core) {
        paint.setStyle(Paint.Style.FILL);
        for (int color = 0; color < GameCore.COLOR_COUNT; color++) {
            paint.setColor(COLORS[color]);
            for (int i = 0; i < core.blockCount; i++) {
                GameCore.Block b = core.blocks[i];
                if (!b.active || b.color != color) {
                    continue;
                }
                int slot = b.baseSlot;
                double normal = Math.toRadians(-90 + slot * 60);
                float nx = (float) Math.cos(normal);
                float ny = (float) Math.sin(normal);
                float x = CX + b.radius * nx;
                float y = CY + b.radius * ny;
                c.drawCircle(x, y, FALL_RADIUS, paint);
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
        if (core.state != lastState) {
            lastState = core.state;
            if (core.state == GameCore.STATE_READY) {
                stateText = "左右选难度  OK 开始";
            } else if (core.state == GameCore.STATE_GAME_OVER) {
                stateText = "左右选难度  OK 重开";
            } else {
                stateText = "";
            }
        }

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(32f);
        textPaint.setColor(AppPalette.TEXT_PRIMARY);
        c.drawText(scoreText, CX, CY + 11f, textPaint);

        if (stateText.length() > 0) {
            textPaint.setTextSize(36f);
            textPaint.setColor(AppPalette.ACCENT);
            c.drawText(stateText, CX, CY + OUTER_A + 44f, textPaint);
        }
    }

    /** 左上角难度指示：开始前/结束后可左右切换，游戏中仅高亮当前难度。 */
    private void drawDifficulty(Canvas c, GameCore core) {
        boolean selectable = core.state != GameCore.STATE_RUNNING;
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(22f);
        textPaint.setColor(AppPalette.TEXT_MUTED);
        c.drawText(selectable ? "难度（左右切换）" : "当前难度", CHIP_LEFT, 58f, textPaint);
        for (int i = 0; i < GameCore.DIFF_COUNT; i++) {
            float top = CHIP_TOP + i * (CHIP_H + CHIP_GAP);
            buttonRect.set(CHIP_LEFT, top, CHIP_RIGHT, top + CHIP_H);
            boolean selected = i == core.difficulty;
            if (selected) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(AppPalette.PRIMARY);
                c.drawRoundRect(buttonRect, 14f, 14f, paint);
            } else {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(AppPalette.SURFACE);
                c.drawRoundRect(buttonRect, 14f, 14f, paint);
                if (selectable) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2f);
                    paint.setColor(AppPalette.OUTLINE);
                    c.drawRoundRect(buttonRect, 14f, 14f, paint);
                    paint.setStyle(Paint.Style.FILL);
                }
            }
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(26f);
            textPaint.setColor(selected ? 0xFF10202A : AppPalette.TEXT_SECONDARY);
            c.drawText(GameCore.DIFF_NAMES[i], (CHIP_LEFT + CHIP_RIGHT) * 0.5f, top + 31f, textPaint);
        }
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
            for (int i = 0; i < PANEL_BUTTON_COUNT; i++) {
                float y = 210f + i * 72f;
                buttonRect.set(390f, y, 890f, y + 54f);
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
                if (i == 1) {
                    sb.setLength(0);
                    sb.append(PANEL_BUTTONS[i]).append("：").append(GameCore.DIFF_NAMES[core.difficulty]);
                    if (i == index) {
                        sb.append("  (OK/左右 切换)");
                    }
                    c.drawText(sb.toString(), 640f, y + 37f, textPaint);
                } else {
                    c.drawText(PANEL_BUTTONS[i], 640f, y + 37f, textPaint);
                }
            }
        } else if (page == 1) {
            textPaint.setTextSize(36f);
            textPaint.setColor(AppPalette.ACCENT);
            c.drawText(core.bestScore > 0 ? ("最高分  " + core.bestScore) : "暂无记录", 640f, 300f, textPaint);
            textPaint.setTextSize(28f);
            textPaint.setColor(AppPalette.TEXT_SECONDARY);
            c.drawText("OK / 返回 回菜单", 640f, 520f, textPaint);
        } else {
            textPaint.setTextSize(24f);
            textPaint.setColor(AppPalette.TEXT_PRIMARY);
            for (int i = 0; i < HELP_LINES.length; i++) {
                c.drawText(HELP_LINES[i], 640f, 235f + i * 40f, textPaint);
            }
            textPaint.setTextSize(26f);
            textPaint.setColor(AppPalette.TEXT_SECONDARY);
            c.drawText("OK / 返回 回菜单", 640f, 560f, textPaint);
        }

        textPaint.setTextSize(22f);
        textPaint.setColor(AppPalette.TEXT_MUTED);
        c.drawText("上下选择  OK 确认  返回 关闭/暂停", 640f, 650f, textPaint);
    }
}