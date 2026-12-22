package tv.wanban.apps.rhythmcatch;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * 节奏接物 · TV 版 · DEX 小应用
 * 原 HTML Canvas 版逐块移植到 Android Canvas + SDK v1 GameApp。
 * 内部坐标系沿用 1920×1080，draw 开头整体缩放 2/3 到 SDK 1280×720 设计视口。
 */
public final class RhythmCatchApp implements GameApp {

    // ===== 世界常量（沿用 HTML 版） =====
    private static final float W = 1920f, H = 1080f;
    private static final float M_X = 96f, M_Y = 54f;
    private static final float SAFE_L = M_X, SAFE_R = W - M_X;
    private static final float DESIGN_W = 1280f, DESIGN_H = 720f;
    private static final float GAME_DURATION = 60f;
    private static final int ENERGY_MAX = 100;

    // 玩家
    private static final float PLAYER_Y = 960f;
    private static final float PLAYER_W = 260f, PLAYER_H = 30f;
    private static final float PLAYER_SPEED = 1000f;

    // 成就
    private static final String[] ACH_IDS = {"score100", "combo20", "noBomb", "magnet5", "shock3", "allSpecials"};
    private static final String[] ACH_ICONS = {"百", "连", "盾", "磁", "冲", "集"};

    // 特殊音符键名/颜色
    private static final String[] SPECIAL_KEYS = {"lightning", "ice", "rainbow", "blackhole"};
    private static final String[] SPECIAL_NAMES = {"闪电", "冰晶", "彩虹", "黑洞"};
    private static final int[] SPECIAL_COLORS = {0xFFFFE066, 0xFF9FE8FF, 0xFFFF9DE2, 0xFFB388FF};

    private static final int ST_READY = 0, ST_PLAYING = 1, ST_PAUSED = 2, ST_GAMEOVER = 3;

    private enum ItemType { NORMAL, GOLD, BOMB, LIGHTNING, ICE, RAINBOW, BLACKHOLE }

    private static final class Item {
        float x, y, vy, r;
        ItemType type;
        boolean resolved;
        float spin;
    }

    private static final class Particle {
        float x, y, vx, vy, life, maxLife, size;
        int color;
    }

    private static final class TrailPoint {
        float x, y, life;
    }

    // ===== 宿主注入 =====
    private final AppContext ctx;
    private final Random rnd = new Random();

    // ===== 画笔 =====
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    // ===== 时间 =====
    private long lastNow = 0L;
    private float blinkT = 0f;

    // ===== 状态 =====
    private int state = ST_READY;
    private float gameTime = 0f;
    private float spawnTimer = 0.6f;

    private int score = 0, combo = 0, bestCombo = 0, lives = 3, energy = 0;
    private int highScore = 0;
    private boolean left = false, right = false;

    private float playerX = W / 2f;

    private final List<Item> items = new ArrayList<Item>();
    private final List<Particle> particles = new ArrayList<Particle>();
    private final List<TrailPoint> trail = new ArrayList<TrailPoint>();

    // 磁力
    private boolean magnetActive = false;
    private float magnetTimeLeft = 0f, magnetCooldown = 0f;
    // 特殊状态
    private float doubleTime = 0f, slowTime = 0f, bombFreeze = 0f, blackholeTime = 0f;
    // 音符雨
    private float rainTimer = 0f, rainCooldown = 8f;

    // 里程碑
    private boolean milestone10 = false, milestone20 = false, milestone30 = false;
    private float edgePulse = 0f;

    // 屏幕效果
    private float shake = 0f, flash = 0f;

    // 本局统计
    private int bombsHit = 0, magnetGoldCount = 0, maxShockBombs = 0;
    private final Set<String> specialsCollected = new HashSet<String>();
    private String endReason = "time";

    // 持久化
    private final Set<String> unlocked = new HashSet<String>();
    private final Set<String> collectedSpecialsGlobal = new HashSet<String>();

    public RhythmCatchApp(AppContext ctx) {
        this.ctx = ctx;
        this.highScore = ctx.bestScore();
        this.unlocked.addAll(deserializeSet(ctx.saveGet("achievements")));
        this.collectedSpecialsGlobal.addAll(deserializeSet(ctx.saveGet("specials")));
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
    }

    // ===== 生命周期 =====

    @Override
    public void start(long now) {
        lastNow = now;
        highScore = ctx.bestScore();
        state = ST_READY;
    }

    @Override
    public void draw(Canvas c, long now) {
        if (lastNow == 0L) lastNow = now;
        float dt = Math.max(0f, Math.min(0.05f, (now - lastNow) / 1000f));
        lastNow = now;

        blinkT += dt;
        if (flash > 0f) flash = Math.max(0f, flash - dt * 1.6f);
        if (shake > 0f) shake = Math.max(0f, shake - 90f * dt);
        if (edgePulse > 0f) edgePulse = Math.max(0f, edgePulse - dt * 1.2f);

        updateParticles(dt);

        if (state == ST_PLAYING) {
            updateGame(dt);
        }

        c.save();
        c.scale(DESIGN_W / W, DESIGN_H / H);
        render(c);
        c.restore();
    }

    @Override
    public boolean onKeyDown(String action, long now) {
        if ("move.left".equals(action)) { left = true; return true; }
        if ("move.right".equals(action)) { right = true; return true; }
        if ("confirm".equals(action)) { onConfirm(); return true; }
        return false; // back 交给宿主（backPolicy=hall）
    }

    @Override
    public boolean onKeyUp(String action, long now) {
        if ("move.left".equals(action)) { left = false; return true; }
        if ("move.right".equals(action)) { right = false; return true; }
        return false;
    }

    @Override
    public void pause(long now) {
        if (state == ST_PLAYING) state = ST_PAUSED;
    }

    @Override
    public void resume(long now) {
        if (state == ST_PAUSED) {
            state = ST_PLAYING;
            lastNow = now; // 防止 dt 跳变
        }
    }

    @Override
    public void stop() {
        items.clear();
        particles.clear();
        trail.clear();
        left = right = false;
    }

    // ===== 确认键 =====

    private void onConfirm() {
        if (state == ST_READY || state == ST_GAMEOVER) {
            startGame();
        } else if (state == ST_PLAYING) {
            if (energy >= ENERGY_MAX) releaseShock();
            else activateMagnet();
        }
    }

    private void startGame() {
        score = 0; combo = 0; bestCombo = 0; lives = 3; energy = 0;
        gameTime = 0f; spawnTimer = 0.6f;
        playerX = W / 2f;
        items.clear(); particles.clear(); trail.clear();
        magnetActive = false; magnetTimeLeft = 0f; magnetCooldown = 0f;
        doubleTime = slowTime = bombFreeze = blackholeTime = 0f;
        rainTimer = 0f; rainCooldown = 8f;
        milestone10 = milestone20 = milestone30 = false;
        edgePulse = 0f;
        bombsHit = 0; magnetGoldCount = 0; maxShockBombs = 0;
        specialsCollected.clear();
        endReason = "time";
        shake = 0f; flash = 0f;
        state = ST_PLAYING;
    }

    private void endGame(String reason) {
        if (state == ST_GAMEOVER) return;
        endReason = reason;
        state = ST_GAMEOVER;
        magnetActive = false;

        if (score >= 100) unlock("score100");
        if (bestCombo >= 20) unlock("combo20");
        if ("time".equals(endReason) && bombsHit == 0) unlock("noBomb");
        if (magnetGoldCount >= 5) unlock("magnet5");
        if (maxShockBombs >= 3) unlock("shock3");
        boolean allFour = collectedSpecialsGlobal.contains("lightning")
                && collectedSpecialsGlobal.contains("ice")
                && collectedSpecialsGlobal.contains("rainbow")
                && collectedSpecialsGlobal.contains("blackhole");
        if (allFour) unlock("allSpecials");

        if (score > highScore) {
            highScore = score;
            ctx.submitScore(score);
        }
        saveProgress();
    }

    private void unlock(String id) {
        if (unlocked.add(id)) saveProgress();
    }

    private void saveProgress() {
        ctx.savePut("achievements", serializeSet(unlocked));
        ctx.savePut("specials", serializeSet(collectedSpecialsGlobal));
    }

    private static String serializeSet(Set<String> set) {
        StringBuilder sb = new StringBuilder();
        for (String s : set) {
            if (sb.length() > 0) sb.append(',');
            sb.append(s);
        }
        return sb.toString();
    }

    private static Set<String> deserializeSet(String s) {
        Set<String> set = new HashSet<String>();
        if (s != null && !s.isEmpty()) {
            for (String part : s.split(",")) {
                if (!part.isEmpty()) set.add(part);
            }
        }
        return set;
    }

    // ===== 概率/阶段 =====

    private int getStage(float t) {
        if (t < 20f) return 0;
        if (t < 40f) return 1;
        return 2;
    }

    private int getBPM(float t) {
        if (t < 20f) return 100;
        if (t < 40f) return 120;
        return 140;
    }

    private int getMult() {
        return Math.min(5, 1 + combo / 8);
    }

    private ItemType pickType() {
        int stage = getStage(gameTime);
        float r = rnd.nextFloat();

        if (r < 0.10f) {
            float sr = rnd.nextFloat();
            if (sr < 0.25f) return ItemType.LIGHTNING;
            if (sr < 0.50f) return ItemType.ICE;
            if (sr < 0.75f) return ItemType.RAINBOW;
            return ItemType.BLACKHOLE;
        }

        if (rainTimer > 0f) {
            float rr = rnd.nextFloat();
            if (rr < 0.70f) return ItemType.NORMAL;
            if (rr < 0.85f) return ItemType.GOLD;
            return ItemType.NORMAL;
        }

        r = (r - 0.10f) / 0.90f;
        if (stage == 0) {
            if (r < 0.78f) return ItemType.NORMAL;
            if (r < 0.90f) return ItemType.GOLD;
            return ItemType.BOMB;
        } else if (stage == 1) {
            if (r < 0.58f) return ItemType.NORMAL;
            if (r < 0.85f) return ItemType.GOLD;
            return ItemType.BOMB;
        } else {
            if (r < 0.52f) return ItemType.NORMAL;
            if (r < 0.68f) return ItemType.GOLD;
            return ItemType.BOMB;
        }
    }

    private void spawnItem() {
        ItemType type = pickType();
        float radius;
        if (type == ItemType.BOMB) radius = getStage(gameTime) == 2 ? 40f : 34f;
        else if (type == ItemType.GOLD || type == ItemType.NORMAL) radius = 36f;
        else radius = 38f;

        float minX = SAFE_L + radius + 10f;
        float maxX = SAFE_R - radius - 10f;
        float x = minX + rnd.nextFloat() * (maxX - minX);

        float vy = 540f;
        if (getStage(gameTime) == 2 && type == ItemType.BOMB) vy = 620f;

        Item it = new Item();
        it.x = x; it.y = -70f; it.vy = vy; it.r = radius;
        it.type = type; it.resolved = false;
        it.spin = rnd.nextFloat() * (float) Math.PI * 2f;
        items.add(it);
    }

    // ===== 接住处理 =====

    private void addEnergy(int v) {
        energy = Math.min(ENERGY_MAX, energy + v);
    }

    private void handleCatch(Item it) {
        if (it.type == ItemType.BOMB) {
            lives--;
            bombsHit++;
            combo = 0;
            shake = 22f; flash = 0.45f;
            spawnParticles(it.x, it.y, 0xFFFF3B5C, 16);
            if (lives <= 0) { lives = 0; endGame("lives"); }
            return;
        }

        combo++;
        if (combo > bestCombo) bestCombo = combo;
        int mult = getMult();
        int bonus = doubleTime > 0f ? 2 : 1;

        if (it.type == ItemType.GOLD) {
            score += 3 * mult * bonus;
            addEnergy(10);
            spawnParticles(it.x, it.y, 0xFFFFD23F, 13);
        } else if (it.type == ItemType.NORMAL) {
            score += 1 * mult * bonus;
            addEnergy(5);
            spawnParticles(it.x, it.y, 0xFF38E8FF, 8);
        } else {
            score += 2 * mult * bonus;
            addEnergy(6);
            specialsCollected.add(specialKeyOf(it.type));
            collectedSpecialsGlobal.add(specialKeyOf(it.type));
            saveProgress();

            if (it.type == ItemType.LIGHTNING) {
                slowTime = Math.max(slowTime, 2.0f);
                spawnParticles(it.x, it.y, 0xFFFFE066, 14);
            } else if (it.type == ItemType.ICE) {
                bombFreeze = Math.max(bombFreeze, 1.5f);
                spawnParticles(it.x, it.y, 0xFF9FE8FF, 14);
            } else if (it.type == ItemType.RAINBOW) {
                doubleTime = Math.max(doubleTime, 10.0f);
                spawnParticles(it.x, it.y, 0xFFFF9DE2, 14);
            } else if (it.type == ItemType.BLACKHOLE) {
                blackholeTime = Math.max(blackholeTime, 2.0f);
                spawnParticles(it.x, it.y, 0xFFB388FF, 14);
            }
        }
        checkMilestone();
    }

    private static String specialKeyOf(ItemType t) {
        if (t == ItemType.LIGHTNING) return "lightning";
        if (t == ItemType.ICE) return "ice";
        if (t == ItemType.RAINBOW) return "rainbow";
        if (t == ItemType.BLACKHOLE) return "blackhole";
        return "";
    }

    private void checkMilestone() {
        if (combo >= 10 && !milestone10) {
            milestone10 = true; edgePulse = 1.0f;
            spawnParticles(playerX, PLAYER_Y - 20f, 0xFF7DF0FF, 16);
        }
        if (combo >= 20 && !milestone20) {
            milestone20 = true; edgePulse = 1.2f;
            spawnParticles(playerX, PLAYER_Y - 20f, 0xFFFFD23F, 22);
        }
        if (combo >= 30 && !milestone30) {
            milestone30 = true; edgePulse = 1.5f; shake = 14f;
            spawnParticles(playerX, PLAYER_Y - 20f, 0xFFFF9DE2, 28);
        }
    }

    // ===== 磁力 & 冲击波 =====

    private void activateMagnet() {
        if (magnetActive || magnetCooldown > 0f) return;
        magnetActive = true;
        magnetTimeLeft = 2.0f;
        magnetCooldown = 8.0f;
        spawnParticles(playerX, PLAYER_Y - 30f, 0xFF38E8FF, 12);
    }

    private void releaseShock() {
        if (energy < ENERGY_MAX) return;
        energy = 0;
        doubleTime = Math.max(doubleTime, 10.0f);
        shake = 26f; flash = 0.25f;

        int cleared = 0;
        for (int i = items.size() - 1; i >= 0; i--) {
            Item it = items.get(i);
            if (it.type == ItemType.BOMB && !it.resolved) {
                cleared++;
                score += 5;
                spawnParticles(it.x, it.y, 0xFFFF3B5C, 12);
                items.remove(i);
            }
        }
        if (cleared > maxShockBombs) maxShockBombs = cleared;

        for (int k = 0; k < 24; k++) {
            float a = (k / 24f) * (float) Math.PI * 2f;
            Particle p = new Particle();
            p.x = playerX; p.y = PLAYER_Y - 20f;
            p.vx = (float) Math.cos(a) * 620f;
            p.vy = (float) Math.sin(a) * 620f;
            p.life = p.maxLife = 0.55f;
            p.color = 0xFFFFD23F;
            p.size = 6f;
            particles.add(p);
        }
    }

    // ===== 粒子 =====

    private void spawnParticles(float x, float y, int color, int count) {
        for (int i = 0; i < count && particles.size() < 160; i++) {
            float a = rnd.nextFloat() * (float) Math.PI * 2f;
            float s = 140f + rnd.nextFloat() * 320f;
            float life = 0.45f + rnd.nextFloat() * 0.45f;
            Particle p = new Particle();
            p.x = x; p.y = y;
            p.vx = (float) Math.cos(a) * s;
            p.vy = (float) Math.sin(a) * s - 90f;
            p.life = p.maxLife = life;
            p.color = color;
            p.size = 3f + rnd.nextFloat() * 6f;
            particles.add(p);
        }
    }

    private void updateParticles(float dt) {
        for (int i = particles.size() - 1; i >= 0; i--) {
            Particle p = particles.get(i);
            p.life -= dt;
            if (p.life <= 0f) { particles.remove(i); continue; }
            p.vy += 520f * dt;
            p.vx *= (1f - 1.6f * dt);
            p.x += p.vx * dt;
            p.y += p.vy * dt;
        }
    }

    // ===== 游戏更新 =====

    private void updateGame(float dt) {
        gameTime += dt;
        if (gameTime >= GAME_DURATION) {
            gameTime = GAME_DURATION;
            endGame("time");
            return;
        }

        float dir = (right ? 1f : 0f) - (left ? 1f : 0f);
        if (dir != 0f) playerX += dir * PLAYER_SPEED * dt;

        float half = PLAYER_W / 2f;
        if (playerX < SAFE_L + half) playerX = SAFE_L + half;
        if (playerX > SAFE_R - half) playerX = SAFE_R - half;

        // 拖尾
        if (milestone20) {
            TrailPoint tp = new TrailPoint();
            tp.x = playerX; tp.y = PLAYER_Y; tp.life = 0.28f;
            trail.add(tp);
            if (trail.size() > 14) trail.remove(0);
        }
        for (int i = trail.size() - 1; i >= 0; i--) {
            trail.get(i).life -= dt;
            if (trail.get(i).life <= 0f) trail.remove(i);
        }

        if (magnetCooldown > 0f) magnetCooldown = Math.max(0f, magnetCooldown - dt);
        if (magnetActive) {
            magnetTimeLeft -= dt;
            if (magnetTimeLeft <= 0f) { magnetActive = false; magnetTimeLeft = 0f; }
        }
        if (doubleTime > 0f) doubleTime = Math.max(0f, doubleTime - dt);
        if (slowTime > 0f) slowTime = Math.max(0f, slowTime - dt);
        if (bombFreeze > 0f) bombFreeze = Math.max(0f, bombFreeze - dt);
        if (blackholeTime > 0f) blackholeTime = Math.max(0f, blackholeTime - dt);

        // 音符雨
        if (rainTimer > 0f) {
            rainTimer = Math.max(0f, rainTimer - dt);
        } else {
            rainCooldown -= dt;
            if (rainCooldown <= 0f && gameTime > 12f && gameTime < 52f) {
                rainTimer = 3.0f;
                rainCooldown = 14f + rnd.nextFloat() * 8f;
            }
        }

        // 生成
        spawnTimer -= dt;
        if (spawnTimer <= 0f) {
            spawnItem();
            float bpm = getBPM(gameTime);
            float interval = (60f / bpm) * 1.4f;
            if (rainTimer > 0f) interval *= 0.42f;
            spawnTimer += interval;
        }

        // 物品更新与判定
        float catchTop = PLAYER_Y - PLAYER_H / 2f;
        float catchBottom = PLAYER_Y + 32f;
        float speedMul = slowTime > 0f ? 0.5f : 1f;

        for (int j = items.size() - 1; j >= 0; j--) {
            Item it = items.get(j);
            boolean isFrozen = (it.type == ItemType.BOMB && bombFreeze > 0f);
            if (!isFrozen) it.y += it.vy * speedMul * dt;
            it.spin += dt * 2.4f * speedMul;

            if (magnetActive && it.type == ItemType.GOLD && !it.resolved) {
                float dx = playerX - it.x;
                float dist = Math.abs(dx);
                if (dist > 3f) {
                    float pull = 1200f * dt;
                    if (dx > 0f) it.x += Math.min(pull, dist);
                    else it.x -= Math.min(pull, dist);
                }
            }

            if (blackholeTime > 0f && it.type != ItemType.BOMB && !it.resolved) {
                float dx = playerX - it.x;
                float dist = Math.abs(dx);
                if (dist > 3f) {
                    float pull = 900f * dt;
                    if (dx > 0f) it.x += Math.min(pull, dist);
                    else it.x -= Math.min(pull, dist);
                }
            }

            if (!it.resolved && it.y + it.r >= catchTop) {
                float adx = Math.abs(it.x - playerX);
                float reach = PLAYER_W / 2f + it.r * 0.55f;
                if (adx <= reach) {
                    it.resolved = true;
                    if (it.type == ItemType.GOLD && magnetActive) magnetGoldCount++;
                    handleCatch(it);
                    items.remove(j);
                    if (state == ST_GAMEOVER) return;
                    continue;
                } else if (it.y >= catchBottom) {
                    it.resolved = true;
                    if (it.type != ItemType.BOMB) combo = 0;
                }
            }

            if (it.y - it.r > H + 80f) {
                if (!it.resolved && it.type != ItemType.BOMB) combo = 0;
                items.remove(j);
            }
        }
    }

    // ===== 渲染 =====

    private void render(Canvas c) {
        c.drawColor(0xFF05050F);
        drawBackgroundGrid(c);

        float sx = shake > 0.5f ? (rnd.nextFloat() - 0.5f) * shake : 0f;
        float sy = shake > 0.5f ? (rnd.nextFloat() - 0.5f) * shake : 0f;

        c.save();
        c.translate(sx, sy);

        // 判定线
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setColor(0x3838E8FF);
        paint.setPathEffect(new DashPathEffect(new float[]{16f, 20f}, 0f));
        c.drawLine(SAFE_L, PLAYER_Y + PLAYER_H / 2f + 6f, SAFE_R, PLAYER_Y + PLAYER_H / 2f + 6f, paint);
        paint.setPathEffect(null);

        drawPlayer(c);
        for (Item it : items) drawItem(c, it);
        drawParticles(c);

        c.restore();

        // 受击红闪
        if (flash > 0f) {
            c.drawColor(Color.argb((int) (flash * 0.35f * 255), 255, 40, 80));
        }
        // 里程碑边缘脉冲
        if (edgePulse > 0f) drawEdgePulse(c);
        // 慢速蓝色调
        if (slowTime > 0f) {
            c.drawColor(Color.argb(15, 80, 140, 255));
        }

        if (state != ST_READY) drawHUD(c);
        if (state == ST_READY) drawReady(c);
        else if (state == ST_GAMEOVER) drawGameOver(c);
        // PAUSED 由宿主暂停面板覆盖，应用保持冻结画面
    }

    private void drawBackgroundGrid(Canvas c) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f);
        paint.setColor(0x225050B4);
        for (float x = 0; x <= W; x += 120f) c.drawLine(x, 0, x, H, paint);
        for (float y = 0; y <= H; y += 120f) c.drawLine(0, y, W, y, paint);
    }

    private void drawEdgePulse(Canvas c) {
        int ea = (int) (edgePulse * 0.8f * 255);
        if (ea <= 0) return;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, 0, 0, 120f,
                Color.argb(ea, 125, 240, 255), Color.argb(0, 125, 240, 255), Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, 120f, paint);
        paint.setShader(new LinearGradient(0, H - 120f, 0, H,
                Color.argb(0, 125, 240, 255), Color.argb(ea, 125, 240, 255), Shader.TileMode.CLAMP));
        c.drawRect(0, H - 120f, W, H, paint);
        paint.setShader(new LinearGradient(0, 0, 120f, 0,
                Color.argb(ea, 125, 240, 255), Color.argb(0, 125, 240, 255), Shader.TileMode.CLAMP));
        c.drawRect(0, 0, 120f, H, paint);
        paint.setShader(new LinearGradient(W - 120f, 0, W, 0,
                Color.argb(0, 125, 240, 255), Color.argb(ea, 125, 240, 255), Shader.TileMode.CLAMP));
        c.drawRect(W - 120f, 0, W, H, paint);
        paint.setShader(null);
    }

    private void drawPlayer(Canvas c) {
        float px = playerX, py = PLAYER_Y, pw = PLAYER_W, ph = PLAYER_H;

        // 拖尾
        if (milestone20 && trail.size() > 1) {
            int color = milestone30 ? 0xFFFF9DE2 : 0xFF7DF0FF;
            for (TrailPoint tr : trail) {
                float a = Math.max(0f, tr.life / 0.28f);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(color);
                paint.setAlpha((int) (a * 0.25f * 255));
                c.drawCircle(tr.x, tr.y, 30f * a, paint);
            }
            paint.setAlpha(255);
        }

        // 光晕
        int glowR = milestone30 ? 255 : 56;
        int glowG = milestone30 ? 157 : 232;
        int glowB = milestone30 ? 226 : 255;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(px, py, pw * 0.85f,
                new int[]{Color.argb(89, glowR, glowG, glowB), Color.argb(0, glowR, glowG, glowB)},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        rect.set(px - pw * 0.75f, py - 75f, px + pw * 0.75f, py + 75f);
        c.drawOval(rect, paint);
        paint.setShader(null);

        // 磁力环
        if (magnetActive) {
            float pulse = 0.5f + 0.5f * (float) Math.sin(blinkT * 22f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(5f);
            paint.setColor(Color.argb((int) ((0.45f + pulse * 0.4f) * 255), 255, 210, 63));
            c.drawCircle(px, py - 20f, 115f + pulse * 28f, paint);
            paint.setStrokeWidth(14f);
            paint.setColor(Color.argb(46, 255, 210, 63));
            c.drawCircle(px, py - 20f, 115f + pulse * 28f, paint);
        }

        // 黑洞环
        if (blackholeTime > 0f) {
            float bp = 0.5f + 0.5f * (float) Math.sin(blinkT * 14f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(4f);
            paint.setColor(Color.argb((int) ((0.5f + bp * 0.35f) * 255), 179, 136, 255));
            c.drawCircle(px, py - 20f, 90f + bp * 20f, paint);
        }

        // 主体
        paint.setStyle(Paint.Style.FILL);
        int c0, c1, c2;
        if (milestone30) { c0 = 0xFFFFF0FB; c1 = 0xFFFF9DE2; c2 = 0xFF993A7A; }
        else if (milestone20) { c0 = 0xFFFFFBE0; c1 = 0xFFFFD23F; c2 = 0xFF997A1A; }
        else { c0 = 0xFFC9FBFF; c1 = 0xFF38E8FF; c2 = 0xFF147A99; }

        paint.setShader(new LinearGradient(0, py - ph / 2f, 0, py + ph / 2f,
                new int[]{c0, c1, c2}, new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        rect.set(px - pw / 2f, py - ph / 2f, px + pw / 2f, py + ph / 2f);
        c.drawRoundRect(rect, ph / 2f, ph / 2f, paint);
        paint.setShader(null);

        // 高光
        paint.setColor(0x80FFFFFF);
        rect.set(px - pw / 2f + 10f, py - ph / 2f + 4f, px + pw / 2f - 10f, py - ph / 2f + 4f + ph * 0.34f);
        c.drawRoundRect(rect, ph * 0.17f, ph * 0.17f, paint);
    }

    private void drawItem(Canvas c, Item it) {
        float x = it.x, y = it.y, r = it.r;

        int main, glow;
        switch (it.type) {
            case BOMB: main = 0xFFFF3B5C; glow = 0x61FF3B5C; break;
            case GOLD: main = 0xFFFFD23F; glow = 0x6BFFD23F; break;
            case NORMAL: main = 0xFF2EE6FF; glow = 0x5C2EE6FF; break;
            case LIGHTNING: main = 0xFFFFE066; glow = 0x73FFE066; break;
            case ICE: main = 0xFF9FE8FF; glow = 0x739FE8FF; break;
            case RAINBOW: main = 0xFFFF9DE2; glow = 0x73FF9DE2; break;
            default: main = 0xFFB388FF; glow = 0x80B388FF;
        }
        if (it.type == ItemType.BOMB && bombFreeze > 0f) {
            main = 0xFF6FA8FF;
            glow = 0x806FA8FF;
        }

        // 光晕
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(x, y, r * 2.5f,
                new int[]{glow, 0x00000000}, new float[]{0.16f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r * 2.5f, paint);
        paint.setShader(null);

        // 主体
        paint.setShader(new RadialGradient(x - r * 0.32f, y - r * 0.38f, r * 1.5f,
                new int[]{0xFFFFFFFF, main, darken(main, 0.4f)},
                new float[]{0f, 0.4f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, paint);
        paint.setShader(null);

        // 图标
        drawItemIcon(c, it, x, y, r, main);

        // 高光点
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xBFFFFFFF);
        c.drawCircle(x - r * 0.34f, y - r * 0.4f, r * 0.16f, paint);
    }

    private void drawItemIcon(Canvas c, Item it, float x, float y, float r, int main) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);

        switch (it.type) {
            case BOMB: {
                paint.setColor(0xF2FFDCE6);
                paint.setStrokeWidth(5f);
                float s = r * 0.36f;
                c.drawLine(x - s, y - s, x + s, y + s, paint);
                c.drawLine(x + s, y - s, x - s, y + s, paint);
                if (bombFreeze > 0f) {
                    paint.setColor(0xE6C8F0FF);
                    paint.setStrokeWidth(3f);
                    c.drawCircle(x, y, r + 6f, paint);
                }
                break;
            }
            case GOLD: {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xE6FFFFFF);
                Path p = new Path();
                for (int i = 0; i < 8; i++) {
                    float a = i * (float) Math.PI / 4f - (float) Math.PI / 2f;
                    float rr = (i % 2 == 0) ? r * 0.55f : r * 0.20f;
                    float px = x + (float) Math.cos(a) * rr;
                    float py = y + (float) Math.sin(a) * rr;
                    if (i == 0) p.moveTo(px, py); else p.lineTo(px, py);
                }
                p.close();
                c.drawPath(p, paint);
                break;
            }
            case NORMAL: {
                paint.setColor(0x8CFFFFFF);
                paint.setStrokeWidth(3f);
                c.drawCircle(x, y, r * 0.55f, paint);
                break;
            }
            case LIGHTNING: {
                paint.setColor(0xFFFFFBE0);
                paint.setStrokeWidth(5f);
                Path p = new Path();
                p.moveTo(x - r * 0.18f, y - r * 0.55f);
                p.lineTo(x + r * 0.10f, y - r * 0.05f);
                p.lineTo(x - r * 0.12f, y + r * 0.05f);
                p.lineTo(x + r * 0.20f, y + r * 0.55f);
                c.drawPath(p, paint);
                break;
            }
            case ICE: {
                paint.setColor(0xFFFFFFFF);
                paint.setStrokeWidth(4f);
                for (int i = 0; i < 6; i++) {
                    float a = i * (float) Math.PI / 3f;
                    c.drawLine(x, y,
                            x + (float) Math.cos(a) * r * 0.62f,
                            y + (float) Math.sin(a) * r * 0.62f, paint);
                }
                break;
            }
            case RAINBOW: {
                paint.setStyle(Paint.Style.FILL);
                int[] colors = {0xFFFF5B7A, 0xFFFFD23F, 0xFF7DF0FF, 0xFFB388FF};
                for (int i = 0; i < 4; i++) {
                    paint.setColor(colors[i]);
                    float a = i * (float) Math.PI / 2f;
                    c.drawCircle(x + (float) Math.cos(a) * r * 0.28f,
                            y + (float) Math.sin(a) * r * 0.28f, r * 0.22f, paint);
                }
                break;
            }
            case BLACKHOLE: {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFF1A0B2E);
                c.drawCircle(x, y, r * 0.55f, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setColor(0xB3FFFFFF);
                paint.setStrokeWidth(3f);
                c.drawArc(new RectF(x - r * 0.72f, y - r * 0.72f, x + r * 0.72f, y + r * 0.72f),
                        (float) Math.toDegrees(it.spin),
                        (float) Math.toDegrees(Math.PI * 1.3f), false, paint);
                c.drawArc(new RectF(x - r * 0.9f, y - r * 0.9f, x + r * 0.9f, y + r * 0.9f),
                        (float) Math.toDegrees(-it.spin),
                        (float) Math.toDegrees(Math.PI * 0.8f), false, paint);
                break;
            }
            default:
        }
    }

    private void drawParticles(Canvas c) {
        paint.setStyle(Paint.Style.FILL);
        for (Particle p : particles) {
            float a = Math.max(0f, p.life / p.maxLife);
            paint.setColor(p.color);
            paint.setAlpha((int) (a * 255));
            c.drawCircle(p.x, p.y, Math.max(0.5f, p.size * a), paint);
        }
        paint.setAlpha(255);
    }

    private void drawHUD(Canvas c) {
        textPaint.setTextAlign(Paint.Align.LEFT);

        // 得分
        textPaint.setTextSize(24f);
        textPaint.setColor(0xBFA0DCFF);
        c.drawText("得分", SAFE_L, M_Y + 36f, textPaint);

        textPaint.setTextSize(60f);
        textPaint.setColor(0xFFEAFCFF);
        c.drawText(String.valueOf(score), SAFE_L, M_Y + 96f, textPaint);

        if (doubleTime > 0f) {
            textPaint.setTextSize(30f);
            textPaint.setColor(0xFFFF9DE2);
            c.drawText("×2 双倍 " + fmt1(doubleTime) + "s", SAFE_L + 160f, M_Y + 96f, textPaint);
        }

        // 连击
        textPaint.setTextSize(30f);
        if (combo > 1) {
            int mult = getMult();
            textPaint.setColor(mult > 1 ? 0xFFFFD23F : 0xD9B4EBFF);
            c.drawText("连击 " + combo + (mult > 1 ? "  ×" + mult : ""), SAFE_L, M_Y + 146f, textPaint);
        } else {
            textPaint.setColor(0x807896B4);
            c.drawText("连击 0", SAFE_L, M_Y + 146f, textPaint);
        }

        // 生命
        float lifeY = M_Y + 196f;
        textPaint.setTextSize(24f);
        textPaint.setColor(0xBFA0DCFF);
        c.drawText("生命", SAFE_L, lifeY + 8f, textPaint);
        for (int i = 0; i < 3; i++) {
            float lx = SAFE_L + 78f + i * 38f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(i < lives ? 0xFFFF5B7A : 0x2EFF5B7A);
            c.drawCircle(lx, lifeY, 12f, paint);
        }

        // 倒计时
        float remain = Math.max(0f, GAME_DURATION - gameTime);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(64f);
        textPaint.setColor(remain <= 10f ? 0xFFFF5B7A : 0xFFEAFCFF);
        c.drawText(Math.round(Math.ceil(remain)) + "s", W / 2f, M_Y + 70f, textPaint);

        textPaint.setTextSize(22f);
        textPaint.setColor(0xA6A0DCFF);
        int stage = getStage(gameTime);
        String stageName = stage == 0 ? "热身" : (stage == 1 ? "黄金时刻" : "炸弹潮");
        c.drawText("剩余时间 · " + stageName, W / 2f, M_Y + 104f, textPaint);

        if (rainTimer > 0f) {
            textPaint.setTextSize(28f);
            textPaint.setColor(0xFFFFD23F);
            c.drawText("♪ 音符雨 ♪", W / 2f, M_Y + 148f, textPaint);
        }

        // 最高分
        textPaint.setTextAlign(Paint.Align.RIGHT);
        textPaint.setTextSize(26f);
        textPaint.setColor(0xB3A0DCFF);
        c.drawText("最高分", W - M_X, M_Y + 36f, textPaint);

        textPaint.setTextSize(44f);
        textPaint.setColor(0xFFFFD23F);
        c.drawText(String.valueOf(highScore), W - M_X, M_Y + 84f, textPaint);

        // 底部双条
        float barW = 320f, barH = 18f, gap = 40f;
        float totalW = barW * 2f + gap;
        float bx1 = W / 2f - totalW / 2f;
        float bx2 = bx1 + barW + gap;
        float by = H - M_Y - 28f;

        // 能量条
        fillRoundRect(c, bx1, by, barW, barH, barH / 2f, 0x1AFFFFFF);
        float eRatio = Math.max(0f, Math.min(1f, energy / (float) ENERGY_MAX));
        if (eRatio > 0.01f) {
            fillRoundRect(c, bx1, by, barW * eRatio, barH, barH / 2f,
                    energy >= ENERGY_MAX ? 0xFFFFD23F : 0xFFFF9DE2);
        }
        if (energy >= ENERGY_MAX) {
            float ep = 0.5f + 0.5f * (float) Math.sin(blinkT * 16f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3f);
            paint.setColor(Color.argb((int) ((0.5f + ep * 0.5f) * 255), 255, 210, 63));
            rect.set(bx1 - 3f, by - 3f, bx1 + barW + 3f, by + barH + 3f);
            c.drawRoundRect(rect, (barH + 6f) / 2f, (barH + 6f) / 2f, paint);
        }
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(22f);
        textPaint.setColor(energy >= ENERGY_MAX ? 0xFFFFD23F : 0xD9FF9DE2);
        String eLabel = energy >= ENERGY_MAX ? "必杀就绪！按确认释放" : "必杀能量";
        c.drawText(eLabel, bx1 + barW / 2f, by - 14f, textPaint);

        // 磁力条
        fillRoundRect(c, bx2, by, barW, barH, barH / 2f, 0x1AFFFFFF);
        float mRatio;
        if (magnetActive) mRatio = 1f;
        else if (magnetCooldown > 0f) mRatio = 1f - magnetCooldown / 8f;
        else mRatio = 1f;
        mRatio = Math.max(0f, Math.min(1f, mRatio));
        int mColor = magnetActive ? 0xFFFFD23F : (magnetCooldown > 0f ? 0xFF5A6A8A : 0xFF38E8FF);
        if (mRatio > 0.01f) fillRoundRect(c, bx2, by, barW * mRatio, barH, barH / 2f, mColor);
        String mLabel;
        if (magnetActive) mLabel = "磁力中";
        else if (magnetCooldown > 0f) mLabel = "磁力冷却 " + fmt1(magnetCooldown) + "s";
        else mLabel = "确认键：磁力就绪";
        textPaint.setColor(magnetActive ? 0xFFFFD23F : (magnetCooldown > 0f ? 0xB3A0B4D2 : 0xFF7DF0FF));
        c.drawText(mLabel, bx2 + barW / 2f, by - 14f, textPaint);

        // 状态提示
        float statusY = by - 52f;
        String statusText = null;
        int statusColor = 0xFF9FE8FF;
        if (slowTime > 0f) { statusText = "时间减速 " + fmt1(slowTime) + "s"; statusColor = 0xFFFFE066; }
        else if (bombFreeze > 0f) { statusText = "炸弹冻结 " + fmt1(bombFreeze) + "s"; statusColor = 0xFF9FE8FF; }
        else if (blackholeTime > 0f) { statusText = "黑洞吸附 " + fmt1(blackholeTime) + "s"; statusColor = 0xFFB388FF; }
        if (statusText != null) {
            textPaint.setTextSize(24f);
            textPaint.setColor(statusColor);
            c.drawText(statusText, W / 2f, statusY, textPaint);
        }
    }

    private void drawAchievementBadge(Canvas c, float x, float y, float size, int idx, boolean lit) {
        paint.setStyle(Paint.Style.FILL);
        if (lit) {
            paint.setShader(new RadialGradient(x - size * 0.2f, y - size * 0.2f, size,
                    new int[]{0xFFFFF6C8, 0xFFFFD23F, 0xFFA67A12},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        } else {
            paint.setShader(null);
            paint.setColor(0x8C3C4664);
        }
        c.drawCircle(x, y, size / 2f, paint);
        paint.setShader(null);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setColor(lit ? 0xE6FFF0B4 : 0x66788CB4);
        c.drawCircle(x, y, size / 2f, paint);

        paint.setStyle(Paint.Style.FILL);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(size * 0.42f);
        textPaint.setColor(lit ? 0xFF3A2600 : 0x88A0B4D2);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float baseline = y - (fm.ascent + fm.descent) / 2f;
        c.drawText(ACH_ICONS[idx], x, baseline, textPaint);
    }

    private void drawReady(Canvas c) {
        c.drawColor(0xD1050510);

        textPaint.setTextAlign(Paint.Align.CENTER);

        textPaint.setShader(new LinearGradient(W / 2f - 400f, 0, W / 2f + 400f, 0,
                new int[]{0xFF38E8FF, 0xFFB8F6FF, 0xFFFFD23F},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        textPaint.setTextSize(108f);
        c.drawText("节奏接物", W / 2f, 250f, textPaint);
        textPaint.setShader(null);

        textPaint.setTextSize(24f);
        textPaint.setColor(0xB396D2FF);
        c.drawText("RHYTHM CATCH · TV EDITION", W / 2f, 298f, textPaint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f);
        paint.setColor(0x5938E8FF);
        c.drawLine(W / 2f - 320f, 340f, W / 2f + 320f, 340f, paint);

        textPaint.setTextSize(34f);
        textPaint.setColor(0xFFDFF6FF);
        c.drawText("←  →   移动接物", W / 2f, 420f, textPaint);
        c.drawText("确认键   磁力 / 能量满时释放节拍冲击", W / 2f, 478f, textPaint);
        c.drawText("返回键   暂停（宿主暂停面板）", W / 2f, 536f, textPaint);

        textPaint.setTextSize(24f);
        textPaint.setColor(0xB3A0DCFF);
        c.drawText("普通 +1  ·  金色 +3  ·  炸弹扣命  ·  特殊音符触发增益", W / 2f, 600f, textPaint);
        c.drawText("20s 黄金时刻  ·  40s 炸弹潮  ·  随机音符雨", W / 2f, 640f, textPaint);

        textPaint.setTextSize(24f);
        textPaint.setColor(0xBFA0DCFF);
        c.drawText("成就", W / 2f, 710f, textPaint);

        float size = 64f, gap = 26f;
        float total = ACH_IDS.length * size + (ACH_IDS.length - 1) * gap;
        float startX = W / 2f - total / 2f + size / 2f;
        for (int i = 0; i < ACH_IDS.length; i++) {
            drawAchievementBadge(c, startX + i * (size + gap), 764f, size, i, unlocked.contains(ACH_IDS[i]));
        }

        if (highScore > 0) {
            textPaint.setTextSize(32f);
            textPaint.setColor(0xFFFFD23F);
            c.drawText("最高分  " + highScore, W / 2f, 850f, textPaint);
        }

        float pulse = 0.55f + 0.45f * (float) Math.sin(blinkT * 4f);
        textPaint.setTextSize(54f);
        textPaint.setColor(0xFF7DF0FF);
        textPaint.setAlpha((int) (pulse * 255));
        c.drawText("按确认键开始", W / 2f, 960f, textPaint);
        textPaint.setAlpha(255);
    }

    private void drawGameOver(Canvas c) {
        c.drawColor(0xD6050510);

        textPaint.setTextAlign(Paint.Align.CENTER);

        textPaint.setTextSize(86f);
        textPaint.setColor(0xFFFF5B7A);
        c.drawText("游戏结束", W / 2f, 250f, textPaint);

        textPaint.setTextSize(28f);
        textPaint.setColor(0xB3A0DCFF);
        c.drawText("本局得分", W / 2f, 340f, textPaint);

        textPaint.setTextSize(120f);
        textPaint.setColor(0xFFEAFCFF);
        c.drawText(String.valueOf(score), W / 2f, 460f, textPaint);

        textPaint.setTextSize(30f);
        textPaint.setColor(0xFFFFD23F);
        c.drawText("最高分  " + highScore, W / 2f, 540f, textPaint);

        textPaint.setTextSize(28f);
        textPaint.setColor(0xCCB4E6FF);
        c.drawText("最大连击  " + bestCombo, W / 2f, 590f, textPaint);

        // 本局特殊收集
        float sx = W / 2f - 210f;
        float sy = 660f;
        textPaint.setTextSize(22f);
        textPaint.setColor(0xB3A0DCFF);
        c.drawText("本局特殊音符", W / 2f, sy - 18f, textPaint);
        for (int i = 0; i < SPECIAL_KEYS.length; i++) {
            boolean lit = specialsCollected.contains(SPECIAL_KEYS[i]);
            float cx = sx + i * 140f + 70f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(lit ? SPECIAL_COLORS[i] : 0x80505A78);
            c.drawCircle(cx, sy + 34f, 28f, paint);
            textPaint.setTextSize(18f);
            textPaint.setColor(lit ? 0xFF1A0B2E : 0x88A0B4D2);
            c.drawText(SPECIAL_NAMES[i], cx, sy + 40f, textPaint);
        }

        textPaint.setTextSize(22f);
        textPaint.setColor(0xB3A0DCFF);
        c.drawText("成就进度", W / 2f, 780f, textPaint);

        float size = 52f, gap = 22f;
        float total = ACH_IDS.length * size + (ACH_IDS.length - 1) * gap;
        float startX = W / 2f - total / 2f + size / 2f;
        for (int i = 0; i < ACH_IDS.length; i++) {
            drawAchievementBadge(c, startX + i * (size + gap), 830f, size, i, unlocked.contains(ACH_IDS[i]));
        }

        float pulse = 0.55f + 0.45f * (float) Math.sin(blinkT * 4f);
        textPaint.setTextSize(44f);
        textPaint.setColor(0xFF7DF0FF);
        textPaint.setAlpha((int) (pulse * 255));
        c.drawText("按确认键重新开始", W / 2f, 960f, textPaint);
        textPaint.setAlpha(255);
    }

    // ===== 工具 =====

    private void fillRoundRect(Canvas c, float x, float y, float w, float h, float r, int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        rect.set(x, y, x + w, y + h);
        c.drawRoundRect(rect, r, r, paint);
    }

    private static int darken(int color, float f) {
        return Color.rgb(
                (int) (Color.red(color) * f),
                (int) (Color.green(color) * f),
                (int) (Color.blue(color) * f)
        );
    }

    private static String fmt1(float v) {
        int i = (int) (v * 10f + 0.5f);
        return (i / 10) + "." + (i % 10);
    }
}