package com.example.hextris;

import android.graphics.Canvas;
import android.graphics.Paint;
import tv.wanban.sdk.AppPalette;

final class Renderer {
    static final float CX = 640f;
    static final float CY = 360f;
    static final float HEX_R = 140f;
    static final float BLOCK_R = 14f;
    static final float SLOT_SPACING = 34f;

    static final int[] COLORS = {
            0xFFFF6B6B,
            0xFF4ECDC4,
            0xFFFFE66D,
            0xFF95E1D3,
            0xFFA78BFA,
            0xFFFF9F68,
    };

    static final float[] DIR_COS = new float[6];
    static final float[] DIR_SIN = new float[6];

    static {
        for (int i = 0; i < 6; i++) {
            double a = Math.toRadians(i * 60);
            DIR_COS[i] = (float) Math.cos(a);
            DIR_SIN[i] = (float) Math.sin(a);
        }
    }

    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint hexPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    final float[] vertexX = new float[6];
    final float[] vertexY = new float[6];
    final float[] lineBuf = new float[6 * 4];
    final float[] slotX = new float[18];
    final float[] slotY = new float[18];
    final int[] slotColor = new int[18];

    final StringBuilder sb = new StringBuilder();

    String scoreText = "";
    String bestText = "";
    String stateText = "";
    int lastScore = -1;
    int lastBest = -1;
    int lastState = -1;

    Renderer() {
        textPaint.setColor(AppPalette.TEXT_PRIMARY);
        textPaint.setTextSize(32f);
        textPaint.setTextAlign(Paint.Align.LEFT);

        hexPaint.setColor(AppPalette.OUTLINE);
        hexPaint.setStrokeWidth(6f);
        hexPaint.setStyle(Paint.Style.STROKE);

        paint.setStyle(Paint.Style.FILL);
    }

    void render(Canvas c, GameCore core) {
        c.drawColor(AppPalette.BACKGROUND);
        drawField(c, core);
        drawSlots(c, core);
        drawFalling(c, core);
        drawHud(c, core);
    }

    private void drawField(Canvas c, GameCore core) {
        paint.setColor(AppPalette.SURFACE);
        c.drawCircle(CX, CY, HEX_R + 30f, paint);

        float angle = core.boardAngle;
        for (int i = 0; i < 6; i++) {
            double rad = Math.toRadians(angle - 30 + i * 60);
            vertexX[i] = CX + HEX_R * (float) Math.cos(rad);
            vertexY[i] = CY + HEX_R * (float) Math.sin(rad);
        }
        for (int i = 0; i < 6; i++) {
            int j = (i + 1) % 6;
            lineBuf[i * 4] = vertexX[i];
            lineBuf[i * 4 + 1] = vertexY[i];
            lineBuf[i * 4 + 2] = vertexX[j];
            lineBuf[i * 4 + 3] = vertexY[j];
        }
        c.drawLines(lineBuf, 0, 24, hexPaint);
    }

    private void drawSlots(Canvas c, GameCore core) {
        int n = 0;
        float angle = core.boardAngle;
        for (int s = 0; s < 6; s++) {
            int count = core.slotCount[s];
            if (count <= 0) {
                continue;
            }
            double dir = Math.toRadians(angle + s * 60);
            float mx = CX + HEX_R * (float) Math.cos(dir);
            float my = CY + HEX_R * (float) Math.sin(dir);
            float tx = -(float) Math.sin(dir);
            float ty = (float) Math.cos(dir);
            float base = -(count - 1) * 0.5f * SLOT_SPACING;
            for (int k = 0; k < count; k++) {
                float off = base + k * SLOT_SPACING;
                slotX[n] = mx + tx * off;
                slotY[n] = my + ty * off;
                slotColor[n] = core.slotColor[s * GameCore.SLOT_CAP + k];
                n++;
            }
        }
        for (int color = 0; color < GameCore.COLOR_COUNT; color++) {
            paint.setColor(COLORS[color]);
            for (int i = 0; i < n; i++) {
                if (slotColor[i] != color) {
                    continue;
                }
                c.drawCircle(slotX[i], slotY[i], BLOCK_R, paint);
            }
        }
    }

    private void drawFalling(Canvas c, GameCore core) {
        for (int color = 0; color < GameCore.COLOR_COUNT; color++) {
            paint.setColor(COLORS[color]);
            for (int i = 0; i < core.blockCount; i++) {
                GameCore.Block b = core.blocks[i];
                if (!b.active || b.color != color) {
                    continue;
                }
                float x = CX + b.radius * DIR_COS[b.dirIndex];
                float y = CY + b.radius * DIR_SIN[b.dirIndex];
                c.drawCircle(x, y, BLOCK_R, paint);
            }
        }
    }

    private void drawHud(Canvas c, GameCore core) {
        if (core.score != lastScore) {
            lastScore = core.score;
            sb.setLength(0);
            sb.append("分数 ").append(core.score);
            scoreText = sb.toString();
        }
        if (core.bestScore != lastBest) {
            lastBest = core.bestScore;
            sb.setLength(0);
            sb.append("最高 ").append(core.bestScore);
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

        textPaint.setColor(AppPalette.TEXT_PRIMARY);
        c.drawText(scoreText, 32f, 56f, textPaint);

        textPaint.setColor(AppPalette.TEXT_SECONDARY);
        c.drawText(bestText, 32f, 96f, textPaint);

        if (stateText.length() > 0) {
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(44f);
            textPaint.setColor(AppPalette.ACCENT);
            c.drawText(stateText, CX, CY - 180f, textPaint);
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setTextSize(32f);
        }
    }
}