package tv.wanban.apps.petrush;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.KeyEvent;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import tv.wanban.sdk.AppContext;

/**
 * 萌宠大暴走 v0.4 —— 无尽模式 + 双阶梯难度（盒子加密封顶 / 食物减产）
 * 剪纸风 / 3车道 / 无尽 / 纸箱组 / 小鱼干 / 无音效 / 无道具
 * 逻辑视口 1280x720，纯 Canvas 程序化绘制，无贴图
 */
public class PetRushGame {

    // ===== 视口与布局 =====
    private static final int W = 1280, H = 720;
    private static final int HUD_H = 80;
    private static final int LANE_COUNT = 3;
    private static final float[] LANE_Y = {245f, 405f, 565f};
    private static final float LEAD_X = 400f;          // 队首靠左
    private static final float FOLLOW_SPACING = 18f;   // 队伍间距

    // ===== 数值 =====
    private static final int MAX_TEAM = 20;
    private static final int MAX_OBSTACLES = 32;
    private static final int MAX_FISH = 16;
    private static final int MAX_PARTICLES = 80;
    private static final int BUF_SIZE = 128;
    private static final int BUF_MASK = BUF_SIZE - 1;

    // 盒子尺寸
    private static final float BOX_HALF = 28f;
    private static final float BOX_STEP = 56f;

    // 固定速度
    private static final float BASE_SPEED = 280f;

    // 碰撞判定半径（队首 / 跟随单位统一使用）
    private static final float HIT_X = 48f;
    private static final float HIT_Y = 52f;

    // ===== 剪纸色板 =====
    private static final int C_BG = 0xFFF5E6C8;
    private static final int C_LEAD = 0xFFFF8A3D;
    private static final int C_FOLLOW = 0xFFFFB74D;
    private static final int C_SHADOW = 0xFF5A3A22;
    private static final int C_BOX = 0xFFB98A5A;
    private static final int C_FISH = 0xFFFFD54F;
    private static final int C_HUD = 0xFF2A1A0E;
    private static final int C_ACCENT = 0xFFFF7043;
    private static final int C_WHITE = 0xFFFFFFFF;
    private static final int C_EYE = 0xFF2A1A0E;

    // ===== 状态 =====
    private static final int STATE_READY = 0;
    private static final int STATE_RUNNING = 1;
    private static final int STATE_PAUSED = 2;
    private static final int STATE_OVER = 3;
    private int state = STATE_READY;
    private boolean hostPaused;

    // ===== 绘制资源 =====
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private static final Typeface TF = Typeface.create("sans-serif", Typeface.BOLD);
    private final Path path = new Path();
    private final StringBuilder sb = new StringBuilder(32);
    private final float[] lineBuf = new float[256];

    private Bitmap bg;
    private boolean bgReady;

    // ===== 游戏字段 =====
    private long lastFrame;
    private float elapsed;
    private float speed = BASE_SPEED;
    private int teamSize = 1;
    private int score;
    private int bestScore;
    private int currentLane = 1;
    private float leadY = LANE_Y[1];
    private float targetLeadY = LANE_Y[1];
    private int pauseSel;

    // 队首历史 y
    private final float[] trail = new float[BUF_SIZE];
    private int trailHead;

    // 障碍（全部是盒子）
    private final float[] obsX = new float[MAX_OBSTACLES];
    private final int[] obsLane = new int[MAX_OBSTACLES];
    private int obsCount;

    // 小鱼干
    private final float[] fishX = new float[MAX_FISH];
    private final int[] fishLane = new int[MAX_FISH];
    private int fishCount;
    private int fishZig = 1;
    private int fishZigDir = 1;

    // 粒子
    private final float[] parX = new float[MAX_PARTICLES];
    private final float[] parY = new float[MAX_PARTICLES];
    private final float[] parVX = new float[MAX_PARTICLES];
    private final float[] parVY = new float[MAX_PARTICLES];
    private final float[] parLife = new float[MAX_PARTICLES];
    private int parCount;

    private float obsTimer = 1.0f;
    private float fishTimer = 1.5f;
    private int rngState = 12345;

    // ===== 文案 =====
    private String titleText = "萌宠大暴走";
    private String teamLabel = "队伍";
    private String scoreLabel = "分数";
    private String timeLabel = "存活";
    private String readyStart = "按 OK 开始";
    private String readyHint = "上下键换道，躲开纸箱";
    private String pauseTitle = "暂停";
    private String[] pauseItems = {"继续", "重新开始", "返回主菜单"};
    private String overTitle = "本局结束";
    private String overTeam = "剩余队伍";
    private String overFish = "收集小鱼干";
    private String overBest = "最高分";
    private String overRestart = "按 OK 重新开始";

    public PetRushGame(AppContext ctx) {
        loadCopy(ctx);
    }

    private void loadCopy(AppContext ctx) {
        if (ctx == null) return;
        InputStream in = null;
        try {
            in = ctx.openAsset("petrush/strings.json");
            if (in == null) return;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[1024];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            JSONObject root = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));

            titleText = root.optString("title", titleText);
            JSONObject hud = root.optJSONObject("hud");
            if (hud != null) {
                teamLabel = hud.optString("team", teamLabel);
                scoreLabel = hud.optString("score", scoreLabel);
                timeLabel = hud.optString("time", timeLabel);
            }
            JSONObject ready = root.optJSONObject("ready");
            if (ready != null) {
                readyStart = ready.optString("start", readyStart);
                readyHint = ready.optString("hint", readyHint);
            }
            JSONObject pause = root.optJSONObject("pause");
            if (pause != null) {
                pauseTitle = pause.optString("title", pauseTitle);
                JSONArray items = pause.optJSONArray("items");
                if (items != null && items.length() > 0) {
                    String[] next = new String[items.length()];
                    for (int i = 0; i < items.length(); i++) {
                        next[i] = items.optString(i, pauseItems[Math.min(i, pauseItems.length - 1)]);
                    }
                    pauseItems = next;
                }
            }
            JSONObject over = root.optJSONObject("over");
            if (over != null) {
                overTitle = over.optString("title", overTitle);
                overTeam = over.optString("team", overTeam);
                overFish = over.optString("fish", overFish);
                overBest = over.optString("best", overBest);
                overRestart = over.optString("restart", overRestart);
            }
        } catch (Throwable ignored) {
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    // =========================================================
    // 主循环
    // =========================================================
    public void draw(Canvas c, long now) {
        try {
            ensureBg();
            if (!hostPaused) {
                if (lastFrame == 0L) lastFrame = now;
                float dt = Math.min(0.05f, Math.max(0f, (now - lastFrame) / 1000f));
                lastFrame = now;

                if (state == STATE_RUNNING) update(dt);
            }

            c.drawBitmap(bg, 0, 0, null);

            c.save();
            c.clipRect(0, HUD_H, W, H);
            drawWorld(c);
            c.restore();

            drawHud(c);

            if (state == STATE_READY) drawReady(c);
            else if (state == STATE_PAUSED) drawPause(c);
            else if (state == STATE_OVER) drawOver(c);
        } catch (Throwable t) {
        }
    }

    // =========================================================
    // 背景缓存
    // =========================================================
    private void ensureBg() {
        if (bgReady) return;
        bgReady = true;
        bg = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas bc = new Canvas(bg);
        Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);

        bp.setColor(C_BG);
        bc.drawRect(0, 0, W, H, bp);

        bp.setColor(0xFFE8D5A8);
        Path hill = new Path();
        hill.moveTo(0, 640);
        hill.quadTo(200, 520, 420, 600);
        hill.quadTo(640, 500, 860, 590);
        hill.quadTo(1080, 510, 1280, 600);
        hill.lineTo(1280, 720);
        hill.lineTo(0, 720);
        hill.close();
        bc.drawPath(hill, bp);

        bp.setColor(0xFFEADAB0);
        bc.drawRect(0, 170, W, 320, bp);
        bp.setColor(0xFFE0CC9C);
        bc.drawRect(0, 330, W, 480, bp);
        bp.setColor(0xFFEADAB0);
        bc.drawRect(0, 490, W, 640, bp);

        bp.setColor(0xFFD8C090);
        bc.drawRect(0, 640, W, H, bp);
    }

    // =========================================================
    // 逻辑更新
    // =========================================================
    private void update(float dt) {
        elapsed += dt;
        speed = BASE_SPEED;

        // 队首换道插值
        float step = 900f * dt;
        if (leadY < targetLeadY) leadY = Math.min(targetLeadY, leadY + step);
        else if (leadY > targetLeadY) leadY = Math.max(targetLeadY, leadY - step);

        // 记录轨迹
        trailHead = (trailHead + 1) & BUF_MASK;
        trail[trailHead] = leadY;

        // 移动盒子
        for (int i = 0; i < obsCount; ) {
            obsX[i] -= speed * dt;
            if (obsX[i] < -100f) {
                obsX[i] = obsX[obsCount - 1];
                obsLane[i] = obsLane[obsCount - 1];
                obsCount--;
            } else i++;
        }

        // 移动小鱼干
        for (int i = 0; i < fishCount; ) {
            fishX[i] -= speed * dt;
            if (fishX[i] < -100f) {
                fishX[i] = fishX[fishCount - 1];
                fishLane[i] = fishLane[fishCount - 1];
                fishCount--;
            } else i++;
        }

        // 生成盒子：30s 起每 30s 一档，120s 封顶
        obsTimer -= dt;
        if (obsTimer <= 0f) {
            int boxLevel = getBoxLevel();
            obsTimer = boxIntervalForLevel(boxLevel);
            spawnObstacleGroup(boxLevel);
        }

        // 生成小鱼干：45s 起每 30s 一档
        fishTimer -= dt;
        if (fishTimer <= 0f) {
            int fishLevel = getFishLevel();
            fishTimer = fishIntervalForLevel(fishLevel);
            spawnFish();
        }

        checkCollisions();
        updateParticles(dt);
    }

    /** 盒子难度档：30s 起，每 30s +1，120s 封顶 4 */
    private int getBoxLevel() {
        if (elapsed < 30f) return 0;
        int lv = 1 + (int) ((elapsed - 30f) / 30f);
        return lv > 4 ? 4 : lv;
    }

    /** 盒子生成间隔 */
    private float boxIntervalForLevel(int level) {
        switch (level) {
            case 0: return 1.5f;
            case 1: return 1.25f;
            case 2: return 1.0f;
            case 3: return 0.8f;
            default: return 0.7f;
        }
    }

    /** 食物难度档：45s 起，每 30s +1，135s 封顶 4 */
    private int getFishLevel() {
        if (elapsed < 45f) return 0;
        int lv = 1 + (int) ((elapsed - 45f) / 30f);
        return lv > 4 ? 4 : lv;
    }

    /** 食物生成间隔 */
    private float fishIntervalForLevel(int level) {
        switch (level) {
            case 0: return 0.55f;
            case 1: return 0.75f;
            case 2: return 1.0f;
            case 3: return 1.35f;
            default: return 1.8f;
        }
    }

    /**
     * 按盒子档位生成组型：
     * 0 单盒 | 1 双盒横排 | 2 三盒横排 | 3 双道纵排 | 4 满道纵排 | 5 双道横排
     */
    private void spawnObstacleGroup(int level) {
        int r = nextRand(100);
        int groupType;

        switch (level) {
            case 0:   // 0-30s：单盒为主
                if (r < 70) groupType = 0;
                else if (r < 90) groupType = 1;
                else groupType = 3;
                break;
            case 1:   // 30-60s：双盒开始
                if (r < 40) groupType = 0;
                else if (r < 70) groupType = 1;
                else if (r < 85) groupType = 2;
                else groupType = 3;
                break;
            case 2:   // 60-90s：三盒、纵排
                if (r < 25) groupType = 1;
                else if (r < 50) groupType = 2;
                else if (r < 80) groupType = 3;
                else groupType = 4;
                break;
            case 3:   // 90-120s：满道出现
                if (r < 20) groupType = 2;
                else if (r < 50) groupType = 3;
                else if (r < 80) groupType = 4;
                else groupType = 5;
                break;
            default:  // 120s+：满道 / 双道横排为主
                if (r < 20) groupType = 2;
                else if (r < 60) groupType = 4;
                else groupType = 5;
                break;
        }

        float startX = W + 60f;
        switch (groupType) {
            case 0:
                addBox(startX, nextRand(LANE_COUNT));
                break;
            case 1: {
                int lane = nextRand(LANE_COUNT);
                addBox(startX, lane);
                addBox(startX + BOX_STEP, lane);
                break;
            }
            case 2: {
                int lane = nextRand(LANE_COUNT);
                addBox(startX, lane);
                addBox(startX + BOX_STEP, lane);
                addBox(startX + BOX_STEP * 2, lane);
                break;
            }
            case 3: {
                int skip = nextRand(LANE_COUNT);
                for (int l = 0; l < LANE_COUNT; l++) {
                    if (l != skip) addBox(startX, l);
                }
                break;
            }
            case 4: {
                for (int l = 0; l < LANE_COUNT; l++) {
                    addBox(startX, l);
                }
                break;
            }
            case 5: {
                int skip = nextRand(LANE_COUNT);
                for (int l = 0; l < LANE_COUNT; l++) {
                    if (l != skip) {
                        addBox(startX, l);
                        addBox(startX + BOX_STEP, l);
                    }
                }
                break;
            }
        }
    }

    private void addBox(float x, int lane) {
        if (obsCount >= MAX_OBSTACLES) return;
        obsX[obsCount] = x;
        obsLane[obsCount] = lane;
        obsCount++;
    }

    private void spawnFish() {
        if (fishCount >= MAX_FISH) return;
        fishX[fishCount] = W + 40f;
        fishLane[fishCount] = fishZig;
        fishCount++;
        fishZig += fishZigDir;
        if (fishZig >= LANE_COUNT - 1) { fishZig = LANE_COUNT - 1; fishZigDir = -1; }
        if (fishZig <= 0) { fishZig = 0; fishZigDir = 1; }
    }

    private void checkCollisions() {
        // 小鱼干：仍只判定队首
        for (int i = 0; i < fishCount; ) {
            float fy = LANE_Y[fishLane[i]];
            if (Math.abs(fishX[i] - LEAD_X) < HIT_X && Math.abs(fy - leadY) < HIT_Y) {
                if (teamSize < MAX_TEAM) teamSize++;
                score++;
                spawnParticles(fishX[i], fy, 4);
                fishX[i] = fishX[fishCount - 1];
                fishLane[i] = fishLane[fishCount - 1];
                fishCount--;
            } else i++;
        }

        // 盒子：与整条队伍判定，每盒只吞 1 只并消失
        for (int i = 0; i < obsCount; ) {
            if (teamSize < 1) break;            // 队伍空了不再判定
            float ox = obsX[i];
            float oy = LANE_Y[obsLane[i]];
            boolean hit = false;
            float hitX = ox, hitY = oy;

            // 队首优先
            if (Math.abs(ox - LEAD_X) < HIT_X && Math.abs(oy - leadY) < HIT_Y) {
                hit = true;
                hitX = LEAD_X;
                hitY = leadY;
            } else {
                // 跟随单位
                for (int k = 1; k < teamSize; k++) {
                    float fx = LEAD_X - k * FOLLOW_SPACING;
                    float fy = trail[(trailHead - k) & BUF_MASK];
                    if (Math.abs(ox - fx) < HIT_X && Math.abs(oy - fy) < HIT_Y) {
                        hit = true;
                        hitX = fx;
                        hitY = fy;
                        break;
                    }
                }
            }

            if (hit) {
                loseTeam(1);
                spawnParticles(hitX, hitY, 6);
                obsX[i] = obsX[obsCount - 1];
                obsLane[i] = obsLane[obsCount - 1];
                obsCount--;
            } else i++;
        }
    }

    private void loseTeam(int amount) {
        teamSize -= amount;
        if (teamSize < 1) {
            teamSize = 0;
            endGame();
        }
    }

    private void endGame() {
        if (state != STATE_RUNNING) return;
        state = STATE_OVER;
        if (score > bestScore) bestScore = score;
    }

    private void spawnParticles(float x, float y, int count) {
        for (int i = 0; i < count; i++) {
            if (parCount >= MAX_PARTICLES) return;
            parX[parCount] = x;
            parY[parCount] = y;
            parVX[parCount] = (nextRand(100) - 50) * 3f;
            parVY[parCount] = -100f - nextRand(120);
            parLife[parCount] = 0.4f + nextRand(30) / 100f;
            parCount++;
        }
    }

    private void updateParticles(float dt) {
        for (int i = 0; i < parCount; ) {
            parX[i] += parVX[i] * dt;
            parY[i] += parVY[i] * dt;
            parLife[i] -= dt;
            if (parLife[i] <= 0f) {
                parX[i] = parX[parCount - 1];
                parY[i] = parY[parCount - 1];
                parVX[i] = parVX[parCount - 1];
                parVY[i] = parVY[parCount - 1];
                parLife[i] = parLife[parCount - 1];
                parCount--;
            } else i++;
        }
    }

    private int nextRand(int bound) {
        rngState = rngState * 1103515245 + 12345;
        int r = (rngState >>> 16) & 0x7FFF;
        return r % bound;
    }

    // =========================================================
    // 世界绘制
    // =========================================================
    private void drawWorld(Canvas c) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);

        // 纸箱：阴影层 + 主色层
        p.setColor(C_SHADOW);
        for (int i = 0; i < obsCount; i++) {
            float y = LANE_Y[obsLane[i]];
            c.drawRoundRect(obsX[i] - BOX_HALF, y - BOX_HALF + 4, obsX[i] + BOX_HALF, y + BOX_HALF + 4, 6, 6, p);
        }
        p.setColor(C_BOX);
        for (int i = 0; i < obsCount; i++) {
            float y = LANE_Y[obsLane[i]];
            c.drawRoundRect(obsX[i] - BOX_HALF, y - BOX_HALF, obsX[i] + BOX_HALF, y + BOX_HALF, 6, 6, p);
        }

        // 小鱼干
        p.setColor(C_FISH);
        for (int i = 0; i < fishCount; i++) {
            float y = LANE_Y[fishLane[i]];
            c.drawCircle(fishX[i], y, 14f, p);
        }

        // 跟随单位
        p.setColor(C_FOLLOW);
        for (int i = teamSize - 1; i >= 1; i--) {
            float fx = LEAD_X - i * FOLLOW_SPACING;
            float fy = trail[(trailHead - i) & BUF_MASK];
            c.drawCircle(fx, fy, 17f, p);
        }

        // 队首
        drawLeader(c, LEAD_X, leadY);

        // 粒子
        drawParticles(c);
    }

    private void drawLeader(Canvas c, float x, float y) {
        p.setColor(C_SHADOW);
        c.drawRoundRect(x - 34, y - 24 + 5, x + 34, y + 26 + 5, 20, 20, p);
        path.reset();
        path.moveTo(x - 28, y - 22 + 5);
        path.lineTo(x - 18, y - 46 + 5);
        path.lineTo(x - 6, y - 22 + 5);
        path.close();
        c.drawPath(path, p);
        path.reset();
        path.moveTo(x + 6, y - 22 + 5);
        path.lineTo(x + 18, y - 46 + 5);
        path.lineTo(x + 28, y - 22 + 5);
        path.close();
        c.drawPath(path, p);

        p.setColor(C_LEAD);
        c.drawRoundRect(x - 34, y - 24, x + 34, y + 26, 20, 20, p);
        path.reset();
        path.moveTo(x - 28, y - 22);
        path.lineTo(x - 18, y - 46);
        path.lineTo(x - 6, y - 22);
        path.close();
        c.drawPath(path, p);
        path.reset();
        path.moveTo(x + 6, y - 22);
        path.lineTo(x + 18, y - 46);
        path.lineTo(x + 28, y - 22);
        path.close();
        c.drawPath(path, p);

        p.setColor(C_EYE);
        c.drawCircle(x + 14, y - 6, 5f, p);
        c.drawCircle(x + 28, y - 6, 5f, p);

        p.setColor(C_ACCENT);
        path.reset();
        path.moveTo(x - 6, y - 46);
        path.lineTo(x - 2, y - 58);
        path.lineTo(x + 4, y - 48);
        path.lineTo(x + 10, y - 58);
        path.lineTo(x + 14, y - 46);
        path.close();
        c.drawPath(path, p);
    }

    private void drawParticles(Canvas c) {
        if (parCount == 0) return;
        int n = parCount * 2;
        if (lineBuf.length < n) return;
        int idx = 0;
        for (int i = 0; i < parCount; i++) {
            lineBuf[idx++] = parX[i];
            lineBuf[idx++] = parY[i];
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(6f);
        p.setColor(C_FISH);
        c.drawPoints(lineBuf, 0, n, p);
        p.setStyle(Paint.Style.FILL);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStrokeWidth(0f);
    }

    // =========================================================
    // HUD
    // =========================================================
    private void drawHud(Canvas c) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(C_HUD);
        c.drawRect(0, 0, W, HUD_H, p);

        p.setTypeface(TF);
        p.setTextSize(38f);

        p.setTextAlign(Paint.Align.LEFT);
        p.setColor(C_FISH);
        sb.setLength(0);
        sb.append(teamLabel).append(" ").append(teamSize);
        c.drawText(sb.toString(), 30, 52, p);

        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(C_WHITE);
        sb.setLength(0);
        sb.append(scoreLabel).append(" ").append(score);
        c.drawText(sb.toString(), W / 2f, 52, p);

        p.setTextAlign(Paint.Align.RIGHT);
        p.setColor(C_FISH);
        int sec = (int) elapsed;
        sb.setLength(0);
        sb.append(timeLabel).append(" ").append(sec);
        c.drawText(sb.toString(), W - 30, 52, p);
    }

    // =========================================================
    // 覆盖层
    // =========================================================
    private void drawReady(Canvas c) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xAA000000);
        c.drawRect(0, 0, W, H, p);

        p.setTypeface(TF);
        p.setTextAlign(Paint.Align.CENTER);

        p.setTextSize(72f);
        p.setColor(C_LEAD);
        c.drawText(titleText, W / 2f, 300, p);

        p.setTextSize(32f);
        p.setColor(C_WHITE);
        c.drawText(readyStart, W / 2f, 400, p);

        p.setTextSize(26f);
        p.setColor(C_FISH);
        c.drawText(readyHint, W / 2f, 460, p);
    }

    private void drawPause(Canvas c) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xCC000000);
        c.drawRect(0, 0, W, H, p);

        p.setTypeface(TF);
        p.setTextAlign(Paint.Align.CENTER);

        p.setTextSize(56f);
        p.setColor(C_LEAD);
        c.drawText(pauseTitle, W / 2f, 240, p);

        p.setTextSize(38f);
        for (int i = 0; i < pauseItems.length; i++) {
            p.setColor(i == pauseSel ? C_FISH : C_WHITE);
            c.drawText(pauseItems[i], W / 2f, 340 + i * 70, p);
        }
    }

    private void drawOver(Canvas c) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xCC000000);
        c.drawRect(0, 0, W, H, p);

        p.setTypeface(TF);
        p.setTextAlign(Paint.Align.CENTER);

        p.setTextSize(64f);
        p.setColor(C_LEAD);
        c.drawText(overTitle, W / 2f, 240, p);

        p.setTextSize(40f);
        p.setColor(C_WHITE);
        sb.setLength(0);
        sb.append(overTeam).append(" ").append(teamSize);
        c.drawText(sb.toString(), W / 2f, 340, p);

        sb.setLength(0);
        sb.append(overFish).append(" ").append(score);
        c.drawText(sb.toString(), W / 2f, 400, p);

        sb.setLength(0);
        sb.append(overBest).append(" ").append(bestScore);
        c.drawText(sb.toString(), W / 2f, 460, p);

        p.setTextSize(32f);
        p.setColor(C_FISH);
        c.drawText(overRestart, W / 2f, 560, p);
    }

    // =========================================================
    // 输入
    // =========================================================
    public boolean onKeyDown(int keyCode) {
        try {
            switch (state) {
                case STATE_READY:
                    if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
                        startGame();
                        return true;
                    }
                    break;
                case STATE_RUNNING:
                    if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                        if (currentLane > 0) { currentLane--; targetLeadY = LANE_Y[currentLane]; }
                        return true;
                    } else if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                        if (currentLane < LANE_COUNT - 1) { currentLane++; targetLeadY = LANE_Y[currentLane]; }
                        return true;
                    } else if (keyCode == KeyEvent.KEYCODE_BACK) {
                        state = STATE_PAUSED;
                        pauseSel = 0;
                        return true;
                    }
                    break;
                case STATE_PAUSED:
                    if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                        if (pauseSel > 0) pauseSel--;
                        return true;
                    } else if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                        if (pauseSel < pauseItems.length - 1) pauseSel++;
                        return true;
                    } else if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
                        if (pauseSel == 0) state = STATE_RUNNING;
                        else if (pauseSel == 1) startGame();
                        else state = STATE_READY;
                        return true;
                    } else if (keyCode == KeyEvent.KEYCODE_BACK) {
                        state = STATE_RUNNING;
                        return true;
                    }
                    break;
                case STATE_OVER:
                    if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
                        startGame();
                        return true;
                    } else if (keyCode == KeyEvent.KEYCODE_BACK) {
                        state = STATE_READY;
                        return true;
                    }
                    break;
            }
        } catch (Throwable t) {
        }
        return false;
    }

    private void startGame() {
        resetRound();
        state = STATE_RUNNING;
    }

    private void resetRound() {
        elapsed = 0f;
        speed = BASE_SPEED;
        teamSize = 1;
        score = 0;
        currentLane = 1;
        leadY = LANE_Y[1];
        targetLeadY = LANE_Y[1];
        obsCount = 0;
        fishCount = 0;
        parCount = 0;
        obsTimer = 1.0f;
        fishTimer = 1.5f;
        fishZig = 1;
        fishZigDir = 1;
        for (int i = 0; i < BUF_SIZE; i++) trail[i] = leadY;
        trailHead = 0;
        rngState = 12345;
        lastFrame = 0L;
    }

    // =========================================================
    // 宿主适配
    // =========================================================
    public void resetForStart(int savedBest) {
        if (savedBest > bestScore) bestScore = savedBest;
        resetRound();
        hostPaused = false;
        state = STATE_READY;
        pauseSel = 0;
    }

    public boolean isGameOver() {
        return state == STATE_OVER;
    }

    public int scoreValue() {
        return score;
    }

    public void setHostPaused(boolean value) {
        hostPaused = value;
        if (!value) lastFrame = 0L;
    }

    public void release() {
        if (bg != null && !bg.isRecycled()) {
            bg.recycle();
            bg = null;
        }
        bgReady = false;
    }
}