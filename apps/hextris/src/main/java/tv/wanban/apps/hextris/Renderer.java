package tv.wanban.apps.hextris;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;

/** 夜色蛛网 v1 渲染：画板 1920×1080 设计稿按 2/3 映射到 1280×720 Canvas。 */
final class Renderer {
    static final float CX = GameCore.CX;
    static final float CY = GameCore.CY;
    static final float INNER_A = GameCore.INNER_APOTHEM;
    static final float OUTER_A = GameCore.OUTER_APOTHEM;
    static final float LAYER_T = GameCore.LAYER_THICK;
    static final float COS30 = GameCore.COS30;
    static final float TAN30 = 0.57735026f;

    // ---- 夜色蛛网调色板 ----
    static final int BG_TOP = 0xFF122029;
    static final int BG_BOT = 0xFF0D161B;
    static final int GAP = 0xFF0F181E;
    static final int WEB_SOFT = 0xFF1A2A32;
    static final int WEB_LINE = 0xFF2A4049;
    static final int CENTER_FILL = 0xFF0B1418;
    static final int RING = 0xFF2B4049;
    static final int SURF = 0xFF18262D;
    static final int ELEV = 0xFF1B2A32;
    static final int OUTLINE = 0xFF32474F;
    static final int ROW_BG = 0xFF16242B;
    static final int ROW_OUT = 0xFF2B3F48;
    static final int ROW_FOCUS_BG = 0xFF1E333B;
    static final int PILL_BG = 0xFF17262D;
    static final int PILL_OUT = 0xFF30464F;
    static final int PILL_DIS_BG = 0xFF132027;
    static final int PILL_DIS_OUT = 0xFF243740;
    static final int PILL_DIS_TXT = 0xFF5F737C;
    static final int TXT = 0xFFE4EAED;
    static final int TXT2 = 0xFFA9B9C0;
    static final int TXT3 = 0xFF7B8D95;
    static final int TEAL = 0xFF5FB6A8;
    static final int TEAL_HI = 0xFF7ACFC0;
    static final int TEAL_DK = 0xFF0E1B1E;
    static final int TEAL_STROKE = 0xFF8AD9CC;
    static final int TEAL_STROKE_HI = 0xFF9AE0D4;
    static final int AMBER = 0xFFD8A657;
    static final int SCORE_HOT = 0xFFF0C878;
    static final int KEY_BG = 0xFF20323B;
    static final int KEY_OUT = 0xFF3D5661;
    static final int KEY_TXT = 0xFFDDE8EB;
    static final int SCORE_HOT_AMBER = 0xD9D8A657;
    static final int SCRIM_COLOR = 0xBD081014;

    /** 色相与明度同时分层：保留柔和暗底，避免六色等亮而难辨。 */
    static final int[] COLORS = {
            0xFFCE765E, // 暖珊瑚：向橙红偏移，区别于莓紫
            0xFFD9B955, // 金黄：较亮但不用荧光黄
            0xFF4E9475, // 深松绿：降低明度，区别于金黄与浅蓝
            0xFF83B1D0, // 浅雾蓝：冷色高明度
            0xFF996AB5, // 莓紫：比浅蓝明显更深
            0xFFDDD6C4, // 暖米白：最亮的中性色
    };

    static final String[] DIFF_DESC = {
            "每批 1 颗，节奏最慢",
            "前 3 批单颗，第 4 批起双颗",
            "第 4 批双颗，第 7 批起三颗",
    };
    static final String[] RULES_TAG = {"横向", "纵向", "拐角"};
    static final String[] RULES_DESC = {"同层相邻 3 格同色", "同一条边相邻 3 层同色", "2+1 三格同色"};

    static final int PANEL_BUTTON_COUNT = 5;
    static final String[] PANEL_BUTTONS = {"继续游戏", "难度", "最高分", "操作说明", "重新开始"};

    // ---- 版式常量（Canvas 坐标） ----
    static final float LEFT = 64f;
    static final float CARD_X = 986.67f;
    static final float CARD_W = 229.33f;
    static final float BEST_Y = 48f;
    static final float BEST_H = 85.33f;
    static final float KEYS_Y = 529.33f;
    static final float KEYS_H = 141.33f;

    static final float PILL_W = 69.33f;
    static final float PILL_H = 36f;
    static final float PILL_GAP = 6.67f;
    static final float PILL_FONT = 17.33f;

    static final float CTA_Y = 590.67f;
    static final float CTA_W = 229.33f;
    static final float CTA_H = 50.67f;

    static final float MENU_X = 433.33f;
    static final float MENU_Y = 208f;
    static final float MENU_W = 413.33f;
    static final float MENU_ROW_H = 50.67f;
    static final float MENU_GAP = 9.33f;
    static final float MPILL_W = 61.33f;
    static final float MPILL_H = 30.67f;
    static final float MPILL_GAP = 5.33f;
    static final float MPILL_X = MENU_X + MENU_W - 21.33f - (MPILL_W * 3f + MPILL_GAP * 2f);

    // ---- 下落圆角矩形 ----
    static final float TILE_W = 56f;
    static final float TILE_H = 24f;
    static final float TILE_R = 6.67f;
    static final float GLOSS_W = 46.67f;
    static final float GLOSS_H = 13.33f;
    static final float GLOSS_R = 3.33f;
    static final float GLOSS_DY = -2f;

    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint webPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path hexPath = new Path();
    final Path[] cellPaths = new Path[GameCore.SLOT_COUNT * GameCore.LAYERS];

    final float[] webBuf = new float[320];
    final RectF rectA = new RectF();
    final RectF tileRect = new RectF();
    final RectF glossRect = new RectF();

    final LinearGradient bgShader;
    final LinearGradient ctaShader;
    final LinearGradient[] pillShaders = new LinearGradient[GameCore.DIFF_COUNT];
    final LinearGradient[] menuPillShaders = new LinearGradient[GameCore.DIFF_COUNT];

    final StringBuilder sb = new StringBuilder();
    String scoreText = "0";
    int lastScore = -1;
    int lastGain = -1;
    String gainText = "";
    final String[] chainLabels = new String[19];

    Renderer() {
        bgShader = new LinearGradient(0f, 0f, 0f, 720f, BG_TOP, BG_BOT, Shader.TileMode.CLAMP);
        ctaShader = new LinearGradient(LEFT, 0f, LEFT + CTA_W, 0f, TEAL_HI, TEAL, Shader.TileMode.CLAMP);
        for (int i = 0; i < GameCore.DIFF_COUNT; i++) {
            float px = LEFT + i * (PILL_W + PILL_GAP);
            pillShaders[i] = new LinearGradient(px, 0f, px + PILL_W, 0f, TEAL_HI, TEAL, Shader.TileMode.CLAMP);
            float mx = MPILL_X + i * (MPILL_W + MPILL_GAP);
            menuPillShaders[i] = new LinearGradient(mx, 0f, mx + MPILL_W, 0f, TEAL_HI, TEAL, Shader.TileMode.CLAMP);
        }

        textPaint.setColor(TXT);
        textPaint.setTextSize(28f);
        textPaint.setTextAlign(Paint.Align.CENTER);

        webPaint.setStyle(Paint.Style.STROKE);

        paint.setStyle(Paint.Style.FILL);

        buildCellPaths();
        for (int i = 0; i < chainLabels.length; i++) chainLabels[i] = i + " 连锁";
    }

    void render(Canvas c, GameCore core, boolean panelOpen, int panelPage, int panelIndex) {
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(bgShader);
        c.drawRect(0f, 0f, 1280f, 720f, paint);
        paint.setShader(null);

        // 蛛网连同已落色块一起旋转；下落块与 HUD 保持屏幕坐标不动
        c.save();
        c.translate(CX, CY);
        c.rotate(core.webRotation * 60f + core.rotationOffset);
        c.translate(-CX, -CY);
        drawCenter(c);
        drawWebLines(c);
        drawDanger(c, core);
        drawFilledCells(c, core);
        drawLandingPreview(c, core);
        drawClearEffect(c, core);
        c.restore();

        drawFalling(c, core);
        drawCenterScore(c, core);
        drawSideHud(c, core);
        if (panelOpen) {
            drawPanel(c, core, panelPage, panelIndex);
        }
    }

    // ---------- 基础绘制 ----------

    private void fillRound(Canvas c, float l, float t, float r, float b, float rad, int color) {
        rectA.set(l, t, r, b);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(color);
        c.drawRoundRect(rectA, rad, rad, paint);
    }

    private void fillRoundShader(Canvas c, float l, float t, float r, float b, float rad, Shader shader) {
        rectA.set(l, t, r, b);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(shader);
        c.drawRoundRect(rectA, rad, rad, paint);
        paint.setShader(null);
    }

    private void strokeRound(Canvas c, float l, float t, float r, float b, float rad, int color, float sw) {
        rectA.set(l, t, r, b);
        paint.setStyle(Paint.Style.STROKE);
        paint.setShader(null);
        paint.setStrokeWidth(sw);
        paint.setColor(color);
        c.drawRoundRect(rectA, rad, rad, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void text(Canvas c, String s, float x, float top, float h, float size, int color,
                      boolean bold, Paint.Align align) {
        textPaint.setTextSize(size);
        textPaint.setColor(color);
        textPaint.setFakeBoldText(bold);
        textPaint.setTextAlign(align);
        c.drawText(s, x, top + h * 0.5f + size * 0.35f, textPaint);
        textPaint.setFakeBoldText(false);
    }

    private void wrappedText(Canvas c, String s, float x, float top, float maxW, float lineH,
                             float size, int color, int maxLines) {
        textPaint.setTextSize(size);
        textPaint.setColor(color);
        textPaint.setFakeBoldText(false);
        textPaint.setTextAlign(Paint.Align.LEFT);
        int lines = 0;
        int start = 0;
        while (start < s.length() && lines < maxLines) {
            int end = start + 1;
            while (end <= s.length() && textPaint.measureText(s, start, end) <= maxW) {
                end++;
            }
            if (end > s.length()) {
                end = s.length();
            } else {
                end--; // 超出宽度的最后一个字符留给下一行
                if (end <= start) {
                    end = start + 1;
                }
            }
            c.drawText(s, start, end, x, top + lines * lineH + lineH * 0.5f + size * 0.35f, textPaint);
            start = end;
            lines++;
        }
    }

    private static int darken(int color, float t) {
        int r = (int) (((color >> 16) & 0xFF) * (1f - t));
        int g = (int) (((color >> 8) & 0xFF) * (1f - t));
        int b = (int) ((color & 0xFF) * (1f - t));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24);
    }

    // ---------- 蛛网与色块 ----------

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
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(CENTER_FILL);
        c.drawPath(hexPath, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.67f);
        paint.setColor(RING);
        c.drawPath(hexPath, paint);
        paint.setStyle(Paint.Style.FILL);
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

    private void drawWebLines(Canvas c) {
        // 内层网格：细而低对比，不与色块抢视线
        int n = 0;
        for (int l = 0; l < GameCore.LAYERS; l++) {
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
        webPaint.setColor(WEB_SOFT);
        webPaint.setStrokeWidth(1.1f);
        c.drawLines(webBuf, 0, n, webPaint);

        // 外圈安全线与 6 条径向边界线
        n = 0;
        float rOut = OUTER_A / COS30;
        for (int i = 0; i < 6; i++) {
            double a1 = Math.toRadians(-120 + i * 60);
            double a2 = Math.toRadians(-120 + (i + 1) * 60);
            webBuf[n++] = CX + rOut * (float) Math.cos(a1);
            webBuf[n++] = CY + rOut * (float) Math.sin(a1);
            webBuf[n++] = CX + rOut * (float) Math.cos(a2);
            webBuf[n++] = CY + rOut * (float) Math.sin(a2);
        }
        float rIn = INNER_A / COS30;
        for (int i = 0; i < 6; i++) {
            double ang = Math.toRadians(-120 + i * 60);
            float cs = (float) Math.cos(ang);
            float sn = (float) Math.sin(ang);
            webBuf[n++] = CX + rIn * cs;
            webBuf[n++] = CY + rIn * sn;
            webBuf[n++] = CX + rOut * cs;
            webBuf[n++] = CY + rOut * sn;
        }
        webPaint.setColor(WEB_LINE);
        webPaint.setStrokeWidth(1.6f);
        c.drawLines(webBuf, 0, n, webPaint);
    }

    private void drawFilledCells(Canvas c, GameCore core) {
        int total = GameCore.SLOT_COUNT * GameCore.LAYERS;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        for (int i = 0; i < total; i++) {
            int col = core.grid[i];
            if (col >= 0) {
                paint.setColor(COLORS[col]);
                drawAnimatedCell(c, core, i);
            }
        }
        // 深色缝隙分隔相邻色块，靠缝隙而不是发光描边
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(4f);
        paint.setColor(GAP);
        for (int i = 0; i < total; i++) {
            if (core.grid[i] >= 0) {
                drawAnimatedCell(c, core, i);
            }
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawAnimatedCell(Canvas c, GameCore core, int i) {
        int slot = i / GameCore.LAYERS;
        float shift = 0f;
        if (core.clearing && core.clearRemoved) {
            float left = Math.max(0f, (GameCore.CLEAR_STEP - core.clearTimer)
                    / (GameCore.CLEAR_STEP - GameCore.CLEAR_FLASH));
            shift = (core.collapseFrom[i] - i % GameCore.LAYERS) * LAYER_T * left * left;
        } else {
            float t = core.landTimers[slot] / GameCore.LAND_TIME;
            shift = -3f * (float) Math.sin(t * Math.PI);
        }
        double angle = Math.toRadians(-90 + slot * 60);
        c.save();
        c.translate(shift * (float) Math.cos(angle), shift * (float) Math.sin(angle));
        c.drawPath(cellPaths[i], paint);
        c.restore();
    }

    private void drawDanger(Canvas c, GameCore core) {
        float pulse = 0.65f + 0.35f * (float) Math.sin(core.clock * 5f);
        paint.setStyle(Paint.Style.FILL);
        for (int slot = 0; slot < GameCore.SLOT_COUNT; slot++) {
            int count = core.slotCount[slot];
            if (count < 7) continue;
            int color = count >= 8 ? 0xFFE1877D : AMBER;
            paint.setColor(withAlpha(color, (int) (pulse * 72f)));
            c.drawPath(cellPaths[slot * GameCore.LAYERS + 8], paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(count >= 8 ? 3f : 2f);
            paint.setColor(withAlpha(color, (int) (pulse * 230f)));
            c.drawPath(cellPaths[slot * GameCore.LAYERS + 8], paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    private void drawLandingPreview(Canvas c, GameCore core) {
        if (core.state != GameCore.STATE_RUNNING || core.clearing) return;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f);
        for (int i = 0; i < core.blockCount; i++) {
            GameCore.Block b = core.blocks[i];
            if (!b.active) continue;
            int slot = core.landingSlot(b);
            int layer = core.slotCount[slot];
            int cell = slot * GameCore.LAYERS + Math.min(layer, GameCore.LAYERS - 1);
            paint.setColor(layer >= GameCore.LAYERS ? 0xFFFFAAA0 : withAlpha(COLORS[b.color], 150));
            c.drawPath(cellPaths[cell], paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(withAlpha(COLORS[b.color], 28));
            c.drawPath(cellPaths[cell], paint);
            paint.setStyle(Paint.Style.STROKE);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawClearEffect(Canvas c, GameCore core) {
        if (!core.clearing || core.clearRemoved) return;
        float t = Math.min(1f, core.clearTimer / GameCore.CLEAR_FLASH);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(0xFFFFFFFF, (int) (70f + 150f * t)));
        for (int i = 0; i < 3; i++) c.drawPath(cellPaths[core.matchIdx[i]], paint);
    }

    private void drawFalling(Canvas c, GameCore core) {
        for (int i = 0; i < core.blockCount; i++) {
            GameCore.Block b = core.blocks[i];
            if (!b.active) {
                continue;
            }
            double ang = Math.toRadians(-90 + b.baseSlot * 60);
            float tx = CX + b.radius * (float) Math.cos(ang);
            float ty = CY + b.radius * (float) Math.sin(ang);
            int base = COLORS[b.color];

            c.save();
            c.translate(tx, ty);
            c.rotate(-90 + b.baseSlot * 60 + 90);

            tileRect.set(-TILE_W * 0.5f, -TILE_H * 0.5f, TILE_W * 0.5f, TILE_H * 0.5f);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            paint.setColor(base);
            c.drawRoundRect(tileRect, TILE_R, TILE_R, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.67f);
            paint.setColor(darken(base, 0.26f));
            c.drawRoundRect(tileRect, TILE_R, TILE_R, paint);
            paint.setStyle(Paint.Style.FILL);

            glossRect.set(-GLOSS_W * 0.5f, GLOSS_DY - GLOSS_H * 0.5f,
                    GLOSS_W * 0.5f, GLOSS_DY + GLOSS_H * 0.5f);
            paint.setColor(0x1AFFFFFF);
            c.drawRoundRect(glossRect, GLOSS_R, GLOSS_R, paint);
            c.restore();
        }
    }

    // ---------- HUD ----------

    private void drawCenterScore(Canvas c, GameCore core) {
        if (core.score != lastScore) {
            lastScore = core.score;
            scoreText = String.valueOf(core.score);
        }
        boolean hot = core.gainTimer > 0f && core.gainAmount > 0;
        text(c, "得分", CX, CY - 44f, 17.33f, 14.67f, TXT3, false, Paint.Align.CENTER);
        text(c, scoreText, CX, CY - 24f, 40f, 32f, hot ? SCORE_HOT : TXT, true, Paint.Align.CENTER);
        if (hot) {
            int alpha = (int) (Math.min(1f, core.gainTimer / 0.3f) * 255f);
            if (lastGain != core.gainAmount) {
                lastGain = core.gainAmount;
                gainText = "+" + core.gainAmount;
            }
            text(c, gainText, CX, CY + 14f, 22f, 20f, withAlpha(TEAL_HI, alpha), true, Paint.Align.CENTER);
            if (core.chainCount > 1) text(c, chainLabels[Math.min(18, core.chainCount)],
                    CX, CY + 38f, 20f, 16f, withAlpha(SCORE_HOT, alpha), true, Paint.Align.CENTER);
        }
    }

    private void drawSideHud(Canvas c, GameCore core) {
        if (core.state == GameCore.STATE_READY) {
            drawReadyHud(c, core);
        } else if (core.state == GameCore.STATE_RUNNING) {
            drawPlayingHud(c, core);
        } else {
            drawOverHud(c, core);
        }
        drawBestCard(c, core);
        drawKeysCard(c);
    }

    private void drawReadyHud(Canvas c, GameCore core) {
        text(c, "六边消消", LEFT, 48f, 48f, 37.33f, TXT, true, Paint.Align.LEFT);
        fillRound(c, LEFT, 100f, LEFT + 36f, 103.33f, 1.67f, TEAL);
        text(c, "三个同色相连即可消除", LEFT, 112f, 20f, 16f, TXT3, false, Paint.Align.LEFT);
        drawDifficultySection(c, core, 161.33f, 190.67f, true, "←  → 切换");
        drawCta(c, "按 OK 开始");
    }

    private void drawPlayingHud(Canvas c, GameCore core) {
        text(c, "六边消消", LEFT, 49.33f, 40f, 29.33f, TXT, true, Paint.Align.LEFT);
        fillRound(c, LEFT, 88f, LEFT + 30.67f, 90.67f, 1.33f, TEAL);
        drawDifficultySection(c, core, 142.67f, 172f, false, "返回菜单可改");
        if (core.batchUpgradeSoon()) {
            text(c, core.nextBatchSize() == 2 ? "下一批开始：双颗组合" : "下一批开始：三颗组合",
                    LEFT, 264f, 28f, 18f, SCORE_HOT, true, Paint.Align.LEFT);
        }
        text(c, "淡色框：当前落点", LEFT, 316f, 24f, 16f, TXT2, false, Paint.Align.LEFT);
        text(c, "边缘变亮：即将堆满", LEFT, 347f, 24f, 16f, TXT2, false, Paint.Align.LEFT);
        drawRulesCard(c);
    }

    private void drawOverHud(Canvas c, GameCore core) {
        text(c, "本局结束", LEFT, 49.33f, 44f, 34.67f, TXT, true, Paint.Align.LEFT);
        text(c, "蛛网已堆满", LEFT, 104f, 20f, 17.33f, TXT3, false, Paint.Align.LEFT);

        float sx = LEFT, sy = 145.33f, sw = 229.33f, sh = 117.33f;
        fillRound(c, sx, sy, sx + sw, sy + sh, 14.67f, SURF);
        strokeRound(c, sx, sy, sx + sw, sy + sh, 14.67f, OUTLINE, 1f);
        text(c, "本局得分", sx + 18.67f, sy + 13.33f, 20f, 16f, TXT3, false, Paint.Align.LEFT);
        text(c, String.valueOf(core.score), sx + 18.67f, sy + 34.67f, 54.67f, 45.33f, TXT, true, Paint.Align.LEFT);
        sb.setLength(0);
        sb.append("最高分 ").append(Math.max(0, core.bestScore));
        text(c, sb.toString(), sx + 18.67f, sy + 88f, 18.67f, 15.33f, TXT2, false, Paint.Align.LEFT);

        drawDifficultySection(c, core, 290.67f, 320f, true, "←  → 切换");
        drawCta(c, "按 OK 重开");
    }

    private void drawDifficultySection(Canvas c, GameCore core, float labelTop, float pillsY,
                                       boolean selectable, String hint) {
        text(c, selectable ? "难度" : "当前难度", LEFT, labelTop, 20f, 17.33f, TXT2, true, Paint.Align.LEFT);
        if (hint != null) {
            text(c, hint, LEFT + 3f * PILL_W + 2f * PILL_GAP, labelTop, 20f, 14.67f, TXT3, false, Paint.Align.RIGHT);
        }
        drawPills(c, LEFT, pillsY, PILL_W, PILL_H, PILL_GAP, PILL_FONT, core.difficulty, selectable, pillShaders);
        text(c, DIFF_DESC[core.difficulty], LEFT, pillsY + PILL_H + 10.67f, 21.33f, 16f, TXT3, false, Paint.Align.LEFT);
    }

    /** 横向三段胶囊，与 ← → 方向一致。 */
    private void drawPills(Canvas c, float x, float y, float w, float h, float gap, float font,
                           int selected, boolean selectable, LinearGradient[] shaders) {
        for (int i = 0; i < GameCore.DIFF_COUNT; i++) {
            float px = x + i * (w + gap);
            if (i == selected) {
                fillRoundShader(c, px, y, px + w, y + h, h * 0.5f, shaders[i]);
                strokeRound(c, px, y, px + w, y + h, h * 0.5f, TEAL_STROKE, 1f);
                text(c, GameCore.DIFF_NAMES[i], px + w * 0.5f, y, h, font, TEAL_DK, true, Paint.Align.CENTER);
            } else {
                int bg = selectable ? PILL_BG : PILL_DIS_BG;
                int so = selectable ? PILL_OUT : PILL_DIS_OUT;
                int tc = selectable ? TXT2 : PILL_DIS_TXT;
                fillRound(c, px, y, px + w, y + h, h * 0.5f, bg);
                strokeRound(c, px, y, px + w, y + h, h * 0.5f, so, 1f);
                text(c, GameCore.DIFF_NAMES[i], px + w * 0.5f, y, h, font, tc, false, Paint.Align.CENTER);
            }
        }
    }

    private void drawCta(Canvas c, String label) {
        fillRoundShader(c, LEFT, CTA_Y, LEFT + CTA_W, CTA_Y + CTA_H, CTA_H * 0.5f, ctaShader);
        strokeRound(c, LEFT, CTA_Y, LEFT + CTA_W, CTA_Y + CTA_H, CTA_H * 0.5f, TEAL_STROKE_HI, 1f);
        text(c, label, LEFT + CTA_W * 0.5f, CTA_Y, CTA_H, 20f, TEAL_DK, true, Paint.Align.CENTER);
    }

    private void drawRulesCard(Canvas c) {
        float x = LEFT, y = 526.67f, w = 229.33f, h = 142.67f;
        fillRound(c, x, y, x + w, y + h, 13.33f, SURF);
        strokeRound(c, x, y, x + w, y + h, 13.33f, OUTLINE, 1f);
        text(c, "消除规则", x + 18.67f, y + 10.67f, 18.67f, 16f, TXT3, false, Paint.Align.LEFT);
        for (int i = 0; i < RULES_TAG.length; i++) {
            float yy = y + 38.67f + i * 30.67f;
            float tw = 42.67f, th = 22.67f;
            fillRound(c, x + 18.67f, yy, x + 18.67f + tw, yy + th, 6.67f, 0xFF213640);
            strokeRound(c, x + 18.67f, yy, x + 18.67f + tw, yy + th, 6.67f, 0xFF35505B, 0.8f);
            text(c, RULES_TAG[i], x + 18.67f + tw * 0.5f, yy, th, 13.33f, TEAL_HI, true, Paint.Align.CENTER);
            text(c, RULES_DESC[i], x + 69.33f, yy, th, 14f, TXT2, false, Paint.Align.LEFT);
        }
    }

    private void drawBestCard(Canvas c, GameCore core) {
        float x = CARD_X, y = BEST_Y, w = CARD_W, h = BEST_H;
        fillRound(c, x, y, x + w, y + h, 13.33f, SURF);
        strokeRound(c, x, y, x + w, y + h, 13.33f, OUTLINE, 1f);
        fillRound(c, x, y + 17.33f, x + 2.67f, y + 68f, 1.33f, SCORE_HOT_AMBER);
        text(c, "最高分", x + 20f, y + 13.33f, 20f, 16f, TXT3, false, Paint.Align.LEFT);
        text(c, String.valueOf(Math.max(0, core.bestScore)), x + 20f, y + 33.33f, 42.67f, 36f, TXT, true, Paint.Align.LEFT);
    }

    private void drawKeysCard(Canvas c) {
        float x = CARD_X, y = KEYS_Y, w = CARD_W, h = KEYS_H;
        fillRound(c, x, y, x + w, y + h, 13.33f, SURF);
        strokeRound(c, x, y, x + w, y + h, 13.33f, OUTLINE, 1f);
        text(c, "操作", x + 18.67f, y + 10.67f, 18.67f, 16f, TXT3, false, Paint.Align.LEFT);

        float rowH = 26.67f;
        float ry = y + 38.67f;
        drawKeycap(c, "←", x + 18.67f, ry, 29.33f, rowH, 12.67f);
        drawKeycap(c, "→", x + 52f, ry, 29.33f, rowH, 12.67f);
        text(c, "旋转蛛网", x + 106.67f, ry, rowH, 16.67f, TXT2, false, Paint.Align.LEFT);

        ry += 33.33f;
        drawKeycap(c, "OK", x + 18.67f, ry, 29.33f, rowH, 12f);
        text(c, "加速下落", x + 106.67f, ry, rowH, 16.67f, TXT2, false, Paint.Align.LEFT);

        ry += 33.33f;
        drawKeycap(c, "返回", x + 18.67f, ry, 40f, rowH, 13.33f);
        text(c, "菜单 / 暂停", x + 106.67f, ry, rowH, 16.67f, TXT2, false, Paint.Align.LEFT);
    }

    private void drawKeycap(Canvas c, String label, float x, float y, float w, float h, float font) {
        fillRound(c, x, y, x + w, y + h, 6.67f, KEY_BG);
        strokeRound(c, x, y, x + w, y + h, 6.67f, KEY_OUT, 1f);
        fillRound(c, x + 4f, y + 2.33f, x + w - 4f, y + 2.33f + h * 0.32f, 4f, 0x0FFFFFFF);
        text(c, label, x + w * 0.5f, y, h, font, KEY_TXT, true, Paint.Align.CENTER);
    }

    // ---------- 暂停菜单 / 最高分 / 操作说明 ----------

    private void drawPanel(Canvas c, GameCore core, int page, int index) {
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(SCRIM_COLOR);
        c.drawRect(0f, 0f, 1280f, 720f, paint);

        if (page == 2) {
            drawHelpPanel(c);
            return;
        }

        float px = 400f, py = 124f, pw = 480f, ph = 472f;
        fillRound(c, px, py, px + pw, py + ph, 18.67f, ELEV);
        strokeRound(c, px, py, px + pw, py + ph, 18.67f, OUTLINE, 1.33f);
        text(c, page == 0 ? "暂停" : "最高分", 640f, py + 22.67f, 38.67f, 29.33f, TXT, true, Paint.Align.CENTER);

        if (page == 0) {
            drawMenuRows(c, core, index);
        } else {
            drawBestPage(c, core);
        }
        text(c, page == 0 ? "▲ ▼ 选择   OK 确认   ← → 切换难度   返回 关闭" : "OK / 返回 回菜单",
                640f, 560f, 18.67f, 14.67f, TXT3, false, Paint.Align.CENTER);
    }

    private void drawMenuRows(Canvas c, GameCore core, int index) {
        for (int i = 0; i < PANEL_BUTTON_COUNT; i++) {
            float y = MENU_Y + i * (MENU_ROW_H + MENU_GAP);
            boolean focused = i == index;
            fillRound(c, MENU_X, y, MENU_X + MENU_W, y + MENU_ROW_H, 12f, focused ? ROW_FOCUS_BG : ROW_BG);
            strokeRound(c, MENU_X, y, MENU_X + MENU_W, y + MENU_ROW_H, 12f,
                    focused ? TEAL : ROW_OUT, focused ? 2.33f : 1f);
            text(c, PANEL_BUTTONS[i], MENU_X + 26.67f, y, MENU_ROW_H, 18.67f,
                    focused ? TXT : TXT2, focused, Paint.Align.LEFT);
            if (i == 1) {
                drawMenuPills(c, y, core.difficulty);
            }
        }
    }

    private void drawMenuPills(Canvas c, float rowY, int selected) {
        float y = rowY + 10f;
        for (int j = 0; j < GameCore.DIFF_COUNT; j++) {
            float x = MPILL_X + j * (MPILL_W + MPILL_GAP);
            if (j == selected) {
                fillRoundShader(c, x, y, x + MPILL_W, y + MPILL_H, MPILL_H * 0.5f, menuPillShaders[j]);
                strokeRound(c, x, y, x + MPILL_W, y + MPILL_H, MPILL_H * 0.5f, TEAL_STROKE, 0.8f);
                text(c, GameCore.DIFF_NAMES[j], x + MPILL_W * 0.5f, y, MPILL_H, 14f, TEAL_DK, true, Paint.Align.CENTER);
            } else {
                fillRound(c, x, y, x + MPILL_W, y + MPILL_H, MPILL_H * 0.5f, 0xFF0F1B21);
                strokeRound(c, x, y, x + MPILL_W, y + MPILL_H, MPILL_H * 0.5f, 0xFF2E434C, 0.8f);
                text(c, GameCore.DIFF_NAMES[j], x + MPILL_W * 0.5f, y, MPILL_H, 14f, TXT2, false, Paint.Align.CENTER);
            }
        }
    }

    private void drawBestPage(Canvas c, GameCore core) {
        text(c, "历史最佳", 640f, 246f, 20f, 16f, TXT3, false, Paint.Align.CENTER);
        if (core.bestScore > 0) {
            text(c, String.valueOf(core.bestScore), 640f, 272f, 86f, 64f, TXT, true, Paint.Align.CENTER);
            text(c, "越往上堆越要留意同色三连的位置", 640f, 366f, 20f, 15.33f, TXT2, false, Paint.Align.CENTER);
        } else {
            text(c, "暂无记录", 640f, 284f, 48f, 32f, TXT3, false, Paint.Align.CENTER);
            text(c, "开始一局，刷新你的最高分", 640f, 350f, 20f, 15.33f, TXT2, false, Paint.Align.CENTER);
        }
    }

    private void drawHelpPanel(Canvas c) {
        float px = 320f, py = 84f, pw = 640f, ph = 540f;
        fillRound(c, px, py, px + pw, py + ph, 18.67f, ELEV);
        strokeRound(c, px, py, px + pw, py + ph, 18.67f, OUTLINE, 1.33f);
        text(c, "操作说明", 640f, 110.67f, 38.67f, 29.33f, TXT, true, Paint.Align.CENTER);

        float lx = 370.67f;
        text(c, "操作", lx, 165.33f, 18.67f, 14.67f, TXT3, true, Paint.Align.LEFT);

        String[][] rows = {
                {"←→", "旋转蛛网 · 未开始时切换难度"},
                {"OK", "加速下落 / 开始 / 重开"},
                {"返回", "打开菜单 / 暂停"},
                {"菜单", "打开 / 关闭菜单"},
        };
        float keyH = 26.67f;
        for (int i = 0; i < rows.length; i++) {
            float yy = 192f + i * 41.33f;
            String caps = rows[i][0];
            if ("←→".equals(caps)) {
                drawKeycap(c, "←", lx, yy, 29.33f, keyH, 12.67f);
                drawKeycap(c, "→", lx + 33.33f, yy, 29.33f, keyH, 12.67f);
            } else if ("OK".equals(caps)) {
                drawKeycap(c, "OK", lx, yy, 40f, keyH, 12f);
            } else if ("返回".equals(caps)) {
                drawKeycap(c, "返回", lx, yy, 42.67f, keyH, 13.33f);
            } else {
                drawKeycap(c, "菜单", lx, yy, 42.67f, keyH, 13.33f);
            }
            text(c, rows[i][1], lx + 85.33f, yy, keyH, 17.33f, TXT, false, Paint.Align.LEFT);
        }

        fillRound(c, lx, 366.67f, 909.33f, 367.67f, 0.5f, 0xFF2C414A);
        text(c, "难度", lx, 380f, 18.67f, 14.67f, TXT3, true, Paint.Align.LEFT);
        text(c, "← → 切换", 909.33f, 381.33f, 17.33f, 13.33f, TXT3, false, Paint.Align.RIGHT);

        String[][] cards = {
                {"简单", "每批 1 颗", "节奏最慢，适合熟悉六边形网格与消除规则"},
                {"一般", "最多 2 颗", "前三批单颗，第 4 批起双颗；落速不变"},
                {"困难", "最多 3 颗", "第 4 批双颗，第 7 批起三颗；落速不变"},
        };
        int[] accents = {0xFF7CBB6E, TEAL, 0xFFD4B45E};
        float cw = 181.33f, cg = 13.33f, cy = 406.67f, ch = 114.67f;
        for (int i = 0; i < cards.length; i++) {
            float cx = lx + i * (cw + cg);
            int accent = accents[i];
            fillRound(c, cx, cy, cx + cw, cy + ch, 13.33f, SURF);
            strokeRound(c, cx, cy, cx + cw, cy + ch, 13.33f, OUTLINE, 1f);
            fillRound(c, cx + 14.67f, cy + 16f, cx + 18.67f, cy + 36f, 2f, accent);
            text(c, cards[i][0], cx + 26.67f, cy + 13.33f, 25.33f, 18.67f, TXT, true, Paint.Align.LEFT);
            text(c, cards[i][1], cx + 14.67f, cy + 44f, 21.33f, 15.33f, accent, true, Paint.Align.LEFT);
            wrappedText(c, cards[i][2], cx + 14.67f, cy + 72f, cw - 29.33f, 17.33f, 13.33f, TXT2, 2);
        }

        text(c, "同色三连（横向 / 纵向 / 拐角 2+1）即可消除；每条边 9 层，堆满即无法落子",
                640f, 542.67f, 20f, 14.67f, TXT2, false, Paint.Align.CENTER);
        text(c, "OK / 返回 回菜单", 640f, 574.67f, 18.67f, 14.67f, TXT3, false, Paint.Align.CENTER);
    }
}
