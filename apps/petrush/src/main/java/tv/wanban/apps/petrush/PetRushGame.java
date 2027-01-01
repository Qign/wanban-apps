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
 * 萌宠大暴走 0.1.6 —— 70秒连续换道、90秒高压箱阵、递减补给
 * 剪纸风 / 3车道 / 无尽 / 纸箱组 / 小鱼干 / 无音效 / 无道具
 * 逻辑视口 1280x720，纯 Canvas 程序化绘制，无贴图
 */
public class PetRushGame {

    // ===== 视口与布局 =====
    private static final int W = 1280, H = 720;
    private static final int HUD_H = 80;
    private static final int LANE_COUNT = 3;
    private static final float[] LANE_Y = {245f, 405f, 565f};
    private static final float LEAD_X = 400f;
    private static final float FOLLOW_SPACING = 18f;

    // ===== 数值 =====
    private static final int MAX_TEAM = 20;
    private static final int MAX_OBSTACLES = 64;
    private static final int MAX_FISH = 16;
    private static final int MAX_PARTICLES = 80;
    private static final int BUF_SIZE = 128;
    private static final int BUF_MASK = BUF_SIZE - 1;

    // 盒子尺寸
    private static final float BOX_HALF = 28f;
    private static final float BOX_STEP = 56f;

    // 固定速度
    private static final float BASE_SPEED = 280f;

    // 碰撞判定半径
    private static final float HIT_X = 48f;
    private static final float HIT_Y = 52f;

    // 食物收益递减门槛
    private static final int FISH_THRESHOLD = 12;

    // ===== 夜晚配色（剪纸色板 · 夜晚模式） =====
    private static final int C_BG = 0xFF14101C;            // 主背景 深紫黑
    private static final int C_HILL = 0xFF1E1828;          // 远景山丘
    private static final int C_LANE_A = 0xFF1A1422;        // 车道带 亮
    private static final int C_LANE_B = 0xFF15101C;        // 车道带 暗
    private static final int C_GRASS = 0xFF0F0B14;         // 近景草地
    private static final int C_HUD = 0xFF0A0810;           // HUD 条
    private static final int C_LEAD = 0xFFFF8A3D;          // 队首橙
    private static final int C_FOLLOW = 0xFFFFB74D;        // 跟随橙
    private static final int C_SHADOW = 0xFF3A2518;        // 投影
    private static final int C_BOX = 0xFF9C6B45;           // 纸箱棕
    private static final int C_FISH = 0xFFFFD54F;          // 鱼干黄
    private static final int C_ACCENT = 0xFFFF7043;        // 王冠红橙
    private static final int C_WHITE = 0xFFF0E8E0;         // 柔和白
    private static final int C_EYE = 0xFF14101C;           // 眼睛 = 背景色

    // 星星亮度三档
    private static final int C_STAR_1 = 0xFF3A3048;
    private static final int C_STAR_2 = 0xFF42384E;
    private static final int C_STAR_3 = 0xFF4A4058;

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
    private int fishStreak;               // 0 或 1：>= FISH_THRESHOLD 时的鱼干进度
    private int score;
    private int fishCollected, dodgeStreak, bestStreak;
    private float eatPulse, hitPulse, lanePulse, rewardPulse;
    private float pressurePulse;
    private int pressureLevel, lastSafeLane = 1;
    private float fishPopY, hitY;
    private int effectRng = 7391;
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
    // A group survives its boxes so a hit can never become a clean-pass reward.
    private final int[] obsGroup = new int[MAX_OBSTACLES];
    private final float[] groupEndX = new float[16];
    private final boolean[] groupActive = new boolean[16];
    private final boolean[] groupHit = new boolean[16];
    private int spawningGroup;

    // 小鱼干
    private final float[] fishX = new float[MAX_FISH];
    private final int[] fishLane = new int[MAX_FISH];
    private int fishCount;
    private int fishLastLane = -1;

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
    private String readyHint = "上下换道吃鱼干，连躲 5 组额外 +5 分";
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
            if (hitPulse > 0f) c.translate((hitPulse > 0.12f ? -3f : 3f), 0f);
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
    // 背景缓存（夜晚 + 星星）
    // =========================================================
    private void ensureBg() {
        if (bgReady) return;
        bgReady = true;
        bg = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas bc = new Canvas(bg);
        Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);

        // 主背景
        bp.setColor(C_BG);
        bc.drawRect(0, 0, W, H, bp);

        // 星星：40 颗，只在 90~640 区域（避开 HUD 和草地）
        int starSeed = 987654321;
        for (int i = 0; i < 40; i++) {
            starSeed = starSeed * 1103515245 + 12345;
            float sx = ((starSeed >>> 16) & 0x7FFF) % W;
            starSeed = starSeed * 1103515245 + 12345;
            float sy = 90f + (((starSeed >>> 16) & 0x7FFF) % 550);
            int bright = i % 3;
            if (bright == 0) bp.setColor(C_STAR_1);
            else if (bright == 1) bp.setColor(C_STAR_2);
            else bp.setColor(C_STAR_3);
            float r = 1.4f + (i % 2) * 0.8f;
            bc.drawCircle(sx, sy, r, bp);
        }

        // 远景山丘
        bp.setColor(C_HILL);
        Path hill = new Path();
        hill.moveTo(0, 640);
        hill.quadTo(200, 520, 420, 600);
        hill.quadTo(640, 500, 860, 590);
        hill.quadTo(1080, 510, 1280, 600);
        hill.lineTo(1280, 720);
        hill.lineTo(0, 720);
        hill.close();
        bc.drawPath(hill, bp);

        // 三车道色带
        bp.setColor(C_LANE_A);
        bc.drawRect(0, 170, W, 320, bp);
        bp.setColor(C_LANE_B);
        bc.drawRect(0, 330, W, 480, bp);
        bp.setColor(C_LANE_A);
        bc.drawRect(0, 490, W, 640, bp);

        // 近景草地
        bp.setColor(C_GRASS);
        bc.drawRect(0, 640, W, H, bp);
    }

    // =========================================================
    // 逻辑更新
    // =========================================================
    private void update(float dt) {
        elapsed += dt;
        speed = BASE_SPEED;
        eatPulse = Math.max(0f, eatPulse - dt);
        hitPulse = Math.max(0f, hitPulse - dt);
        lanePulse = Math.max(0f, lanePulse - dt);
        rewardPulse = Math.max(0f, rewardPulse - dt);
        pressurePulse = Math.max(0f, pressurePulse - dt);
        int level = getBoxLevel();
        if (level > pressureLevel) { pressureLevel = level; pressurePulse = 2f; }
        if (leadY != targetLeadY) lanePulse = 0.12f;
        for (int i = 0; i < groupActive.length; i++) {
            if (groupActive[i]) groupEndX[i] -= speed * dt;
        }

        float step = 900f * dt;
        if (leadY < targetLeadY) leadY = Math.min(targetLeadY, leadY + step);
        else if (leadY > targetLeadY) leadY = Math.max(targetLeadY, leadY - step);

        trailHead = (trailHead + 1) & BUF_MASK;
        trail[trailHead] = leadY;

        // 移动盒子
        for (int i = 0; i < obsCount; ) {
            obsX[i] -= speed * dt;
            if (obsX[i] < -100f) {
                obsX[i] = obsX[obsCount - 1];
                obsLane[i] = obsLane[obsCount - 1];
                obsGroup[i] = obsGroup[obsCount - 1];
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

        // 盒子生成
        obsTimer -= dt;
        if (obsTimer <= 0f) {
            int boxLevel = getBoxLevel();
            obsTimer = boxIntervalForLevel(boxLevel);
            spawnObstacleGroup(boxLevel);
        }

        // 食物生成
        fishTimer -= dt;
        if (fishTimer <= 0f) {
            int fishLevel = getFishLevel();
            fishTimer = fishIntervalForLevel(fishLevel);
            spawnFish();
        }

        checkCollisions();
        if (state == STATE_RUNNING) resolveGroups();
        updateParticles(dt);
    }

    private void resolveGroups() {
        for (int i = 0; i < groupActive.length; i++) {
            if (!groupActive[i] || groupEndX[i] >= LEAD_X - HIT_X) continue;
            groupActive[i] = false;
            if (!groupHit[i]) {
                dodgeStreak++;
                bestStreak = Math.max(bestStreak, dodgeStreak);
                if (dodgeStreak % 5 == 0) { score += 5; rewardPulse = 1.2f; }
            }
        }
    }

    /** Short warm-up, sustained switching at 70s, high-pressure chains at 90s. */
    private int getBoxLevel() {
        if (elapsed < 20f) return 0;
        if (elapsed < 45f) return 1;
        if (elapsed < 70f) return 2;
        if (elapsed < 90f) return 3;
        return 4;
    }

    private float boxIntervalForLevel(int level) {
        switch (level) {
            case 0: return 1.65f;
            case 1: return 1.35f;
            case 2: return 1.10f;
            case 3: return 0.90f;
            // Triple-box chains need a slightly longer group interval than
            // doubles. Adjacent safe lanes remain reachable at 20fps.
            default: return 1.0f;
        }
    }

    /** Supply tightens with the obstacle phase, rather than waiting until 135s. */
    private int getFishLevel() {
        return getBoxLevel();
    }

    private float fishIntervalForLevel(int level) {
        switch (level) {
            case 0: return 0.55f;
            case 1: return 0.85f;
            case 2: return 1.35f;
            case 3: return 2.10f;
            default: return 3.0f;
        }
    }

    private int fishCost() {
        if (elapsed >= 90f) return 3;
        if (elapsed >= 70f || teamSize >= FISH_THRESHOLD) return 2;
        return 1;
    }

    /** 按盒子档生成组型 */
    private void spawnObstacleGroup(int level) {
        spawningGroup = -1;
        for (int i = 0; i < groupActive.length; i++) {
            if (!groupActive[i]) { spawningGroup = i; break; }
        }
        // Never emit a partial pattern if a pool is exhausted.
        if (spawningGroup < 0 || obsCount > MAX_OBSTACLES - 6) return;
        groupActive[spawningGroup] = true;
        groupHit[spawningGroup] = false;
        groupEndX[spawningGroup] = 0f;
        int r = nextRand(100);
        int groupType;

        switch (level) {
            case 0:
                if (r < 70) groupType = 0;
                else if (r < 90) groupType = 1;
                else groupType = 3;
                break;
            case 1:
                if (r < 25) groupType = 0;
                else if (r < 50) groupType = 1;
                else if (r < 60) groupType = 2;
                else groupType = 3;
                break;
            case 2:
                groupType = r < 65 ? 3 : 5;
                break;
            case 3:
                groupType = 5;
                break;
            default:
                groupType = 6;
                break;
        }

        float startX = W + 60f;
        // From 45s onward, each group changes the safe lane. Keep transitions
        // adjacent so the tighter spacing never requires an impossible jump.
        int safeLane = level >= 2 ? (lastSafeLane == 1 ? nextRand(2) * 2 : 1) : nextRand(LANE_COUNT);
        lastSafeLane = safeLane;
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
                int skip = safeLane;
                for (int l = 0; l < LANE_COUNT; l++) {
                    if (l != skip) addBox(startX, l);
                }
                break;
            }
            case 4: {
                int skip = safeLane;
                for (int l = 0; l < LANE_COUNT; l++) {
                    if (l != skip) addBox(startX, l);
                }
                break;
            }
            case 5: {
                int skip = safeLane;
                for (int l = 0; l < LANE_COUNT; l++) {
                    if (l != skip) {
                        addBox(startX, l);
                        addBox(startX + BOX_STEP, l);
                    }
                }
                break;
            }
            case 6: {
                for (int l = 0; l < LANE_COUNT; l++) {
                    if (l == safeLane) continue;
                    for (int i = 0; i < 3; i++) addBox(startX + BOX_STEP * i, l);
                }
                break;
            }
        }
    }

    private void addBox(float x, int lane) {
        if (obsCount >= MAX_OBSTACLES) return;
        obsX[obsCount] = x;
        obsLane[obsCount] = lane;
        obsGroup[obsCount] = spawningGroup;
        groupEndX[spawningGroup] = Math.max(groupEndX[spawningGroup], x);
        obsCount++;
    }

    /**
     * 食物随机化：
     * - 70% 概率避免和上一颗同 lane（防止机械之字）
     * - 30% 概率允许连续同 lane（保留"2 连 3 连"随机性）
     */
    private void spawnFish() {
        if (fishCount >= MAX_FISH) return;
        int lane = nextRand(LANE_COUNT);
        if (lane == fishLastLane && nextRand(100) < 70) {
            // 重掷一次：从另外两条 lane 中随机
            int shift = 1 + nextRand(LANE_COUNT - 1);
            lane = (lane + shift) % LANE_COUNT;
        }
        fishX[fishCount] = W + 40f;
        fishLane[fishCount] = lane;
        fishCount++;
        fishLastLane = lane;
    }

    private void checkCollisions() {
        // Fish always scores; the visible phase-dependent cost controls recovery.
        for (int i = 0; i < fishCount; ) {
            float fy = LANE_Y[fishLane[i]];
            if (Math.abs(fishX[i] - LEAD_X) < HIT_X && Math.abs(fy - leadY) < HIT_Y) {
                if (teamSize < MAX_TEAM) {
                    fishStreak++;
                    if (fishStreak >= fishCost()) {
                        fishStreak = 0;
                        teamSize++;
                    }
                } else {
                    fishStreak = 0;
                }
                score++;
                fishCollected++;
                eatPulse = 0.45f;
                fishPopY = fy;
                spawnParticles(fishX[i], fy, 4);
                fishX[i] = fishX[fishCount - 1];
                fishLane[i] = fishLane[fishCount - 1];
                fishCount--;
            } else i++;
        }

        // 盒子：只判队首
        for (int i = 0; i < obsCount; ) {
            float oy = LANE_Y[obsLane[i]];
            if (Math.abs(obsX[i] - LEAD_X) < HIT_X && Math.abs(oy - leadY) < HIT_Y) {
                groupHit[obsGroup[i]] = true;
                dodgeStreak = 0;
                rewardPulse = 0f;
                hitPulse = 0.24f;
                hitY = oy;
                loseTeam(1);
                spawnParticles(obsX[i], oy, 6);
                obsX[i] = obsX[obsCount - 1];
                obsLane[i] = obsLane[obsCount - 1];
                obsGroup[i] = obsGroup[obsCount - 1];
                obsCount--;
                if (state != STATE_RUNNING) return;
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
            parVX[parCount] = (nextEffectRand(100) - 50) * 3f;
            parVY[parCount] = -100f - nextEffectRand(120);
            parLife[parCount] = 0.4f + nextEffectRand(30) / 100f;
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

    private int nextEffectRand(int bound) {
        effectRng = effectRng * 1103515245 + 12345;
        return ((effectRng >>> 16) & 0x7FFF) % bound;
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
            float x = fishX[i];
            c.drawOval(x - 16, y - 10, x + 12, y + 10, p);
            path.reset(); path.moveTo(x + 7, y); path.lineTo(x + 23, y - 12);
            path.lineTo(x + 23, y + 12); path.close(); c.drawPath(path, p);
        }

        // 跟随单位
        p.setColor(C_FOLLOW);
        for (int i = teamSize - 1; i >= 1; i--) {
            float fx = LEAD_X - i * FOLLOW_SPACING;
            float fy = trail[(trailHead - i) & BUF_MASK];
            c.drawCircle(fx, fy, 17f, p);
            path.reset(); path.moveTo(fx - 14, fy - 8); path.lineTo(fx - 11, fy - 26);
            path.lineTo(fx, fy - 14); path.lineTo(fx + 11, fy - 26);
            path.lineTo(fx + 14, fy - 8); path.close(); c.drawPath(path, p);
        }

        // 队首
        c.save();
        c.translate(LEAD_X, leadY - (eatPulse > 0f ? 8f * eatPulse / 0.45f : 0f));
        if (lanePulse > 0f) c.scale(0.9f, 1.08f);
        drawLeader(c, 0, 0);
        c.restore();

        // 粒子
        drawParticles(c);
        drawFeedback(c);
    }

    private void drawFeedback(Canvas c) {
        p.setTypeface(TF); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(28f);
        if (eatPulse > 0f) {
            p.setColor(C_FISH);
            c.drawText("+1", LEAD_X + 65, fishPopY - 45 - (0.45f - eatPulse) * 65, p);
        }
        if (hitPulse > 0f) {
            p.setColor(C_ACCENT);
            c.drawText("-1 猫", LEAD_X + 60, hitY - 65, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(4f);
            c.drawCircle(LEAD_X, hitY, 45f + (0.24f - hitPulse) * 80, p);
            p.setStyle(Paint.Style.FILL); p.setStrokeWidth(0f);
        }
        if (rewardPulse > 0f) {
            p.setColor(C_FISH); p.setTextSize(34f);
            c.drawText("漂亮！连躲奖励 +5", W / 2f, 170, p);
        }
        if (pressurePulse > 0f) {
            p.setColor(C_ACCENT); p.setTextSize(30f);
            String text = pressureLevel == 4 ? "90秒 · 高压箱阵！3条鱼补1只猫" :
                    pressureLevel == 3 ? "连续穿行！2条鱼补1只猫" :
                    pressureLevel == 2 ? "双路箱阵 · 看准空道" : "热身结束 · 箱阵升级";
            c.drawText(text, W / 2f, 122, p);
        }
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

        p.setColor(hitPulse > 0f ? C_WHITE : C_LEAD);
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
        int cost = fishCost();
        if (cost > 1 && teamSize < MAX_TEAM) {
            sb.append(" (").append(fishStreak).append('/').append(cost).append(')');
        } else if (teamSize == MAX_TEAM) {
            sb.append(" 满队");
        }
        c.drawText(sb.toString(), 30, 52, p);

        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(C_WHITE);
        sb.setLength(0);
        sb.append(scoreLabel).append(" ").append(score);
        c.drawText(sb.toString(), W / 2f, 52, p);

        p.setTextAlign(Paint.Align.RIGHT);
        p.setColor(C_FISH);
        sb.setLength(0);
        sb.append("连躲 ").append(dodgeStreak).append("  ").append(dodgeStreak % 5).append("/5");
        c.drawText(sb.toString(), W - 30, 52, p);
    }

    // =========================================================
    // 覆盖层
    // =========================================================
    private void drawReady(Canvas c) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x88000000);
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
        p.setColor(0xAA000000);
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
        p.setColor(0xAA000000);
        c.drawRect(0, 0, W, H, p);

        p.setTypeface(TF);
        p.setTextAlign(Paint.Align.CENTER);

        p.setTextSize(64f);
        p.setColor(C_LEAD);
        c.drawText(overTitle, W / 2f, 200, p);

        p.setTextSize(40f);
        p.setColor(C_WHITE);
        sb.setLength(0);
        sb.append(scoreLabel).append(" ").append(score);
        c.drawText(sb.toString(), W / 2f, 290, p);

        sb.setLength(0);
        sb.append(overFish).append(" ").append(fishCollected);
        c.drawText(sb.toString(), W / 2f, 355, p);

        sb.setLength(0);
        sb.append("最高连躲 ").append(bestStreak).append("  ·  ").append(timeLabel).append(" ").append((int) elapsed).append("秒");
        p.setTextSize(30f);
        c.drawText(sb.toString(), W / 2f, 420, p);

        sb.setLength(0);
        sb.append(overBest).append(" ").append(bestScore);
        c.drawText(sb.toString(), W / 2f, 480, p);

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
        fishStreak = 0;
        score = 0;
        fishCollected = dodgeStreak = bestStreak = 0;
        eatPulse = hitPulse = lanePulse = rewardPulse = 0f;
        pressurePulse = 0f;
        pressureLevel = 0;
        lastSafeLane = 1;
        effectRng = 7391;
        for (int i = 0; i < groupActive.length; i++) {
            groupActive[i] = groupHit[i] = false;
            groupEndX[i] = 0f;
        }
        currentLane = 1;
        leadY = LANE_Y[1];
        targetLeadY = LANE_Y[1];
        obsCount = 0;
        fishCount = 0;
        fishLastLane = -1;
        parCount = 0;
        obsTimer = 1.0f;
        fishTimer = 1.5f;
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
