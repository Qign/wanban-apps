package tv.wanban.apps.plane;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.KeyEvent;
import java.util.ArrayList;
import java.util.Random;

import tv.wanban.sdk.AppContext;

/** Neon minimal endless plane shooter: D-pad move, auto fire, OK bomb. */
public final class PlaneWarsGame {

    // ===== 角色色（霓虹极简） =====
    private static final int C_PLAYER = 0xFF3FE0FF;
    private static final int C_PLAYER_BULLET = 0xFFC8FF5C;
    private static final int C_ENEMY_1 = 0xFFFF4D5E;
    private static final int C_ENEMY_2 = 0xFFFF9F43;
    private static final int C_ENEMY_3 = 0xFF9AA5B8;
    private static final int C_ENEMY_4 = 0xFFB06BFF;
    private static final int C_ENEMY_5 = 0xFFFF2D55;
    private static final int C_ENEMY_BULLET = 0xFFFF3B8D;
    private static final int C_PU_WEAPON = 0xFFC8FF5C;
    private static final int C_PU_SHIELD = 0xFF3FE0FF;
    private static final int C_PU_BOMB = 0xFFFFB020;
    private static final int C_PU_LIFE = 0xFFFF5C7A;
    private static final int C_GOLD = 0xFFFFD84D;
    private static final int C_UI = 0xFFF2F6FF;
    private static final int C_MUTED = 0xFF8A94A8;
    private static final int C_SCRIM = 0xCC05070F;

    // ===== 敌人 / 道具类型 =====
    private static final int T_BASIC = 0, T_SCOUT = 1, T_HEAVY = 2, T_SHOOTER = 3, T_BOMBER = 4;
    private static final int PU_WEAPON = 0, PU_SHIELD = 1, PU_BOMB = 2, PU_LIFE = 3;

    // ===== 世界裁剪区 =====
    private static final int WORLD_L = 30, WORLD_T = 80, WORLD_R = 1250, WORLD_B = 660;

    // ===== 静态 Typeface =====
    private static final Typeface TF_BOLD = Typeface.create("sans-serif", Typeface.BOLD);
    private static final Typeface TF_NORMAL = Typeface.create("sans-serif", Typeface.NORMAL);

    // ===== 星星分组 =====
    private static final int NEAR_STAR_COUNT = 18;
    private static final int FAR_STAR_COUNT = 42;

    // ===== 道具上限 =====
    private static final int MAX_BOMBS = 3;
    private static final int MAX_LIVES = 5;
    private static final int MAX_WEAPON = 5;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Random random = new Random();

    private final ArrayList<Bullet> bullets = new ArrayList<>();
    private final ArrayList<Enemy> enemies = new ArrayList<>();
    private final ArrayList<EBullet> enemyBullets = new ArrayList<>();
    private final ArrayList<PowerUp> powerUps = new ArrayList<>();
    private final ArrayList<Particle> particles = new ArrayList<>();
    private final ArrayList<FloatText> floats = new ArrayList<>();
    private final Star[] nearStars = new Star[NEAR_STAR_COUNT];
    private final Star[] farStars = new Star[FAR_STAR_COUNT];
    private float[] bulletPts = new float[512];

    private Bitmap bgBitmap;
    private boolean bgReady;

    private final AppContext ctx;
    private float x = 180, y = 360;
    private int score, lives = 3, bombs = 3, best;
    private int weapon = 1, combo = 0;
    private long comboUntil;
    private boolean over;
    private long lastFrame, nextShot, nextEnemy, invulnerableUntil, startAt;
    private float movementX, movementY, shake;

    public PlaneWarsGame(AppContext ctx){
        this.ctx = ctx;
        best = ctx == null ? 0 : ctx.bestScore();
    }

    void setMovement(float mx, float my){ movementX = mx; movementY = my; }
    void releaseInputs(){ movementX = movementY = 0; }

    public void start(long now){
        if (ctx != null) {
            int visits = 0;
            try { visits = Integer.parseInt(ctx.saveGet("visits")); } catch (NumberFormatException ignored) { }
            visits = Math.max(0, Math.min(Integer.MAX_VALUE - 1, visits)) + 1;
            ctx.savePut("visits", String.valueOf(visits));
            ctx.toast("第" + visits + "次出击 · 方向键移动 · OK 炸弹 · 返回暂停");
        }
        best = ctx == null ? 0 : ctx.bestScore();
        x = 180; y = 360;
        score = 0; lives = 3; bombs = 3; weapon = 1;
        combo = 0; comboUntil = 0; shake = 0;
        over = false;
        bullets.clear(); enemies.clear(); enemyBullets.clear();
        powerUps.clear(); particles.clear(); floats.clear();
        releaseInputs();
        invulnerableUntil = now + 4000;
        lastFrame = nextShot = nextEnemy = startAt = now;
    }

    public boolean onKeyDown(int key, long now){
        if(over){ if(confirm(key)) start(now); return true; }
        if(key >= KeyEvent.KEYCODE_DPAD_UP && key <= KeyEvent.KEYCODE_DPAD_RIGHT) return true;
        else if(confirm(key)) useBomb(now);
        else return false;
        return true;
    }

    public boolean onKeyUp(int key, long now){
        return key >= KeyEvent.KEYCODE_DPAD_UP && key <= KeyEvent.KEYCODE_DPAD_RIGHT || confirm(key);
    }

    // ==================== 炸弹 ====================
    private void useBomb(long now){
        if(bombs <= 0) return;
        bombs--;
        shake = 22;
        for(int i = enemies.size() - 1; i >= 0; i--){
            Enemy e = enemies.get(i);
            score += e.type == T_HEAVY ? 6000 : e.type == T_SHOOTER ? 2500 : 1000;
            spawnParticles(e.x, e.y, 14, enemyColor(e.type));
        }
        enemies.clear();
        enemyBullets.clear();
        saveBest();
        floats.add(new FloatText(x, y - 40, "BOMB!", now, now + 900, C_PU_BOMB));
    }

    // ==================== 主绘制 ====================
    void draw(Canvas c, long now, boolean running){
        ensureBg();
        drawBackdrop(c);

        p.setShader(null);
        p.setColor(0xB305070F);
        c.drawRect(0, 0, 1280, 78, p);

        if(running && !over) update(now);

        c.save();
        c.clipRect(WORLD_L, WORLD_T, WORLD_R, WORLD_B);
        drawWorld(c, now);
        c.restore();

        drawHud(c, now);
        text(c, "方向键 / WASD 移动 · 自动射击 · OK / Enter 炸弹 · P 暂停", 40, 692, 17, C_MUTED, false);
        if(over) overlay(c, "游戏结束", "本局 " + score + " · 最高 " + best + " · OK / Enter 重开");
    }

    // ==================== 背景缓存 ====================
    private void ensureBg(){
        if(bgReady) return;
        bgReady = true;

        bgBitmap = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888);
        Canvas bc = new Canvas(bgBitmap);
        Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);

        bp.setShader(new LinearGradient(0, 0, 0, 720, 0xFF0D1326, 0xFF05070F, Shader.TileMode.CLAMP));
        bc.drawRect(0, 0, 1280, 720, bp);
        bp.setShader(null);

        bp.setColor(0x181A2A4D);
        bc.drawCircle(950, 180, 230, bp);
        bc.drawCircle(950, 180, 150, bp);
        bp.setColor(0x141A2A4D);
        bc.drawCircle(200, 560, 190, bp);

        bp.setShader(new RadialGradient(640, 360, 760,
                new int[]{0x00000000, 0x00000000, 0x70000000},
                new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        bc.drawRect(0, 0, 1280, 720, bp);
        bp.setShader(null);

        for(int i = 0; i < nearStars.length; i++){
            Star s = new Star();
            s.x = random.nextFloat() * 1280;
            s.y = random.nextFloat() * 720;
            s.speed = 45 + random.nextFloat() * 30;
            s.r = 1.5f + random.nextFloat() * 1.1f;
            nearStars[i] = s;
        }
        for(int i = 0; i < farStars.length; i++){
            Star s = new Star();
            s.x = random.nextFloat() * 1280;
            s.y = random.nextFloat() * 720;
            s.speed = 12 + random.nextFloat() * 14;
            s.r = 0.8f + random.nextFloat() * 0.6f;
            farStars[i] = s;
        }
    }

    private void drawBackdrop(Canvas c){
        if(bgBitmap != null) c.drawBitmap(bgBitmap, 0, 0, null);
        drawStars(c);
    }

    private void drawStars(Canvas c){
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);

        p.setColor(0x99FFFFFF);
        for(Star s : nearStars) c.drawCircle(s.x, s.y, s.r, p);

        p.setColor(0x55FFFFFF);
        for(Star s : farStars) c.drawCircle(s.x, s.y, s.r, p);
    }

    // ==================== 世界 ====================
    private void drawWorld(Canvas c, long now){
        c.save();
        // 修复：结束时不抖
        if(shake > 0 && !over){
            c.translate((random.nextFloat() - .5f) * shake, (random.nextFloat() - .5f) * shake);
        }

        for(PowerUp pu : powerUps) drawPowerUp(c, pu, now);
        drawPlayerBullets(c);
        for(Enemy e : enemies) drawEnemy(c, e, now);
        for(EBullet eb : enemyBullets) drawEnemyBullet(c, eb);

        for(Particle pt : particles){
            if(pt.life <= 0) continue;
            int a = (int)(255 * pt.life / pt.maxLife);
            if(a < 0) a = 0; if(a > 255) a = 255;
            p.setColor((pt.color & 0x00FFFFFF) | (a << 24));
            c.drawCircle(pt.x, pt.y, pt.size, p);
        }

        if(!over) drawPlayer(c, now);
        for(FloatText f : floats) drawFloat(c, f, now);

        c.restore();
    }

    private void drawPlayer(Canvas c, long now){
        boolean inv = now < invulnerableUntil;
        int col = inv ? 0x883FE0FF : C_PLAYER;

        float flick = 0.7f + 0.3f * (float)Math.sin(now / 45.0);
        p.setColor(0x553FE0FF);
        c.drawOval(x - 30 - 14 * flick, y - 6, x - 6, y + 6, p);

        p.setColor(0x1A3FE0FF);
        c.drawCircle(x + 2, y, 36, p);

        p.setColor(col);
        c.drawCircle(x + 26, y, 13, p);
        c.drawCircle(x - 6, y - 11, 9, p);
        c.drawCircle(x - 6, y + 11, 9, p);
        c.drawCircle(x - 2, y, 11, p);

        p.setColor(0xCCFFFFFF);
        c.drawCircle(x + 28, y - 4, 4, p);

        if(inv){
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2);
            float r = 30 + 4 * (float)Math.sin(now / 110.0);
            p.setColor(0xAA3FE0FF);
            c.drawCircle(x, y, r, p);
            p.setStyle(Paint.Style.FILL);
        }
    }

    private void drawPlayerBullets(Canvas c){
        int n = bullets.size();
        if(n == 0) return;
        int need = n * 4;
        if(bulletPts.length < need) bulletPts = new float[need];

        int idx = 0;
        for(int i = 0; i < n; i++){
            Bullet b = bullets.get(i);
            bulletPts[idx++] = b.x;
            bulletPts[idx++] = b.y;
            bulletPts[idx++] = b.x + 18;
            bulletPts[idx++] = b.y;
        }
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(6);
        p.setColor(C_PLAYER_BULLET);
        c.drawLines(bulletPts, 0, idx, p);

        idx = 0;
        for(int i = 0; i < n; i++){
            Bullet b = bullets.get(i);
            bulletPts[idx++] = b.x + 3;
            bulletPts[idx++] = b.y;
            bulletPts[idx++] = b.x + 15;
            bulletPts[idx++] = b.y;
        }
        p.setStrokeWidth(2);
        p.setColor(0xFFFFFFFF);
        c.drawLines(bulletPts, 0, idx, p);

        p.setStyle(Paint.Style.FILL);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStrokeWidth(0);
    }

    private void drawEnemy(Canvas c, Enemy e, long now){
        int col = enemyColor(e.type);
        switch(e.type){
            case T_SCOUT:
                p.setColor(col);
                c.drawRoundRect(e.x - 22, e.y - 8, e.x + 22, e.y + 8, 6, 6, p);
                break;
            case T_HEAVY:
                p.setColor(col);
                c.drawRoundRect(e.x - 26, e.y - 20, e.x + 26, e.y + 20, 8, 8, p);
                if(e.maxHp > 1){
                    p.setColor(0x66000000);
                    c.drawRect(e.x - 26, e.y - 31, e.x + 26, e.y - 25, p);
                    p.setColor(e.hp * 2 > e.maxHp ? C_PLAYER_BULLET : C_ENEMY_1);
                    c.drawRect(e.x - 26, e.y - 31, e.x - 26 + 52f * e.hp / e.maxHp, e.y - 25, p);
                }
                break;
            case T_SHOOTER:
                p.setColor(col);
                c.drawRoundRect(e.x - 26, e.y - 18, e.x + 26, e.y + 18, 10, 10, p);
                p.setColor(0x8CFFFFFF);
                c.drawCircle(e.x - 22, e.y, 5, p);
                break;
            case T_BOMBER:
                p.setColor(((now / 80) % 2 == 0) ? 0xFFFFFFFF : col);
                c.drawRoundRect(e.x - 18, e.y - 18, e.x + 18, e.y + 18, 4, 4, p);
                break;
            default:
                p.setColor(col);
                c.drawRoundRect(e.x - 24, e.y - 18, e.x + 24, e.y + 18, 8, 8, p);
        }
    }

    private void drawEnemyBullet(Canvas c, EBullet eb){
        p.setColor(C_ENEMY_BULLET);
        c.drawCircle(eb.x, eb.y, 7, p);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(eb.x, eb.y, 3, p);
    }

    private void drawPowerUp(Canvas c, PowerUp pu, long now){
        int col = puColor(pu.type);
        float pulse = 1f + 0.12f * (float)Math.sin(now / 140.0);
        float r = 16 * pulse;

        p.setColor((col & 0x00FFFFFF) | 0x33000000);
        c.drawCircle(pu.x, pu.y, r + 10, p);
        p.setColor(col);
        c.drawCircle(pu.x, pu.y, r, p);

        p.setColor(0xFF05070F);
        p.setTextSize(18);
        p.setTypeface(TF_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        c.drawText(puLabel(pu.type), pu.x, pu.y + 6, p);
        p.setTextAlign(Paint.Align.LEFT);
    }

    private void drawFloat(Canvas c, FloatText f, long now){
        if(now > f.until) return;
        float dur = f.until - f.born;
        float progress = dur <= 0 ? 1 : 1f - (f.until - now) / dur;
        float yy = f.y - progress * 36;
        int a = (int)(255 * Math.min(1f, (1f - progress) * 2f));
        if(a < 0) a = 0;
        p.setColor((f.color & 0x00FFFFFF) | (a << 24));
        p.setTextSize(20);
        p.setTypeface(TF_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        c.drawText(f.text, f.x, yy, p);
        p.setTextAlign(Paint.Align.LEFT);
    }

    // ==================== HUD ====================
    private void drawHud(Canvas c, long now){
        text(c, "飞机大战", 40, 54, 24, C_PLAYER, true);
        text(c, "分数 " + score + " · 最高 " + best, 230, 52, 20, C_GOLD, false);

        if(combo >= 2 && now < comboUntil){
            float s = 1f + 0.08f * (float)Math.sin(now / 90.0);
            text(c, "连击 x" + combo, 620, 52, 20 * s, C_ENEMY_2, true);
        }

        text(c, "生命", 900, 52, 17, C_MUTED, false);
        for(int i = 0; i < lives && i < MAX_LIVES; i++){
            p.setColor(C_PLAYER);
            c.drawCircle(955 + i * 24, 46, 7, p);
        }

        text(c, "炸弹", 1080, 52, 17, C_MUTED, false);
        for(int i = 0; i < bombs && i < MAX_BOMBS; i++){
            p.setColor(C_PU_BOMB);
            c.drawRoundRect(1135 + i * 22, 38, 1151 + i * 22, 52, 3, 3, p);
        }
    }

    // ==================== 更新 ====================
    private void update(long now){
        float dt = Math.min(0.05f, Math.max(0, (now - lastFrame) / 1000f));
        lastFrame = now;

        if(shake > 0) shake = Math.max(0, shake - 40 * dt);

        for(Star s : nearStars){
            s.x -= s.speed * dt;
            if(s.x < -4){
                s.x = 1284 + random.nextFloat() * 40;
                s.y = random.nextFloat() * 720;
            }
        }
        for(Star s : farStars){
            s.x -= s.speed * dt;
            if(s.x < -4){
                s.x = 1284 + random.nextFloat() * 40;
                s.y = random.nextFloat() * 720;
            }
        }

        float mx = movementX, my = movementY;
        float len = (float)Math.hypot(mx, my);
        if(len > 1){ mx /= len; my /= len; }
        x += mx * 245 * dt;
        y += my * 245 * dt;
        y = Math.max(118, Math.min(622, y));
        x = Math.max(70, Math.min(1180, x));

        if(now >= nextShot) shoot(now);
        if(now >= nextEnemy) spawnEnemy(now);

        updateBullets(now, dt);
        updateEnemies(now, dt);
        updateEnemyBullets(now, dt);
        updatePowerUps(now, dt);
        updateParticles(dt);

        for(int i = floats.size() - 1; i >= 0; i--){
            if(now > floats.get(i).until) floats.remove(i);
        }
    }

    private void shoot(long now){
        nextShot = now + Math.max(140, 320 - weapon * 30);
        switch(weapon){
            case 1:
                bullets.add(new Bullet(x + 35, y, 470, 0));
                break;
            case 2:
                bullets.add(new Bullet(x + 35, y - 9, 470, 0));
                bullets.add(new Bullet(x + 35, y + 9, 470, 0));
                break;
            case 3:
                bullets.add(new Bullet(x + 35, y, 490, 0));
                bullets.add(new Bullet(x + 32, y - 11, 470, -70));
                bullets.add(new Bullet(x + 32, y + 11, 470, 70));
                break;
            case 4:
                bullets.add(new Bullet(x + 35, y - 7, 500, 0));
                bullets.add(new Bullet(x + 35, y + 7, 500, 0));
                bullets.add(new Bullet(x + 32, y - 13, 470, -80));
                bullets.add(new Bullet(x + 32, y + 13, 470, 80));
                break;
            default:
                bullets.add(new Bullet(x + 35, y, 520, 0));
                bullets.add(new Bullet(x + 33, y - 9, 500, -45));
                bullets.add(new Bullet(x + 33, y + 9, 500, 45));
                bullets.add(new Bullet(x + 30, y - 15, 470, -110));
                bullets.add(new Bullet(x + 30, y + 15, 470, 110));
        }
    }

    private void spawnEnemy(long now){
        int lvl = Math.min(4, score / 6000);
        int roll = random.nextInt(100);
        int type;
        if(roll < 50) type = T_BASIC;
        else if(roll < 72) type = T_SCOUT;
        else if(roll < 84 && lvl >= 1) type = T_SHOOTER;
        else if(roll < 93 && lvl >= 2) type = T_HEAVY;
        else if(roll < 98 && lvl >= 1) type = T_BOMBER;
        else type = T_BASIC;

        if(type == T_SHOOTER && countType(T_SHOOTER) >= 3) type = T_SCOUT;

        float ey = 125 + random.nextInt(490);
        switch(type){
            case T_SCOUT:
                enemies.add(new Enemy(1290, ey, 1, T_SCOUT, 230 + random.nextInt(60)));
                break;
            case T_SHOOTER:
                enemies.add(new Enemy(1290, ey, 2, T_SHOOTER, 120 + random.nextInt(35)));
                break;
            case T_HEAVY:
                enemies.add(new Enemy(1290, ey, 4, T_HEAVY, 82 + random.nextInt(26)));
                break;
            case T_BOMBER:
                enemies.add(new Enemy(1290, ey, 1, T_BOMBER, 170 + random.nextInt(50)));
                break;
            default:
                enemies.add(new Enemy(1290, ey, 1, T_BASIC, 130 + random.nextInt(50)));
        }
        long base = Math.max(360, 1050 - lvl * 110 - score / 90);
        nextEnemy = now + base + random.nextInt(240);
    }

    private int countType(int type){
        int n = 0;
        for(Enemy e : enemies) if(e.type == type) n++;
        return n;
    }

    // ==================== 子弹 / 敌机 / 弹幕 / 道具 ====================
    private void updateBullets(long now, float dt){
        for(int i = bullets.size() - 1; i >= 0; i--){
            Bullet b = bullets.get(i);
            b.x += b.vx * dt;
            b.y += b.vy * dt;
            if(b.x > 1310 || b.y < WORLD_T - 20 || b.y > WORLD_B + 20){
                bullets.remove(i);
                continue;
            }
            for(int j = enemies.size() - 1; j >= 0; j--){
                Enemy e = enemies.get(j);
                float hh = e.type == T_HEAVY ? 22 : e.type == T_SCOUT ? 10 : 19;
                if(Math.abs(b.x - e.x) < 27 && Math.abs(b.y - e.y) < hh){
                    bullets.remove(i);
                    e.hp--;
                    if(e.hp <= 0) killEnemy(e, j, now);
                    else spawnParticles(b.x, b.y, 3, C_PLAYER_BULLET);
                    break;
                }
            }
        }
    }

    private void killEnemy(Enemy e, int index, long now){
        enemies.remove(index);
        int base = e.type == T_HEAVY ? 4000 : e.type == T_SHOOTER ? 1500
                : e.type == T_SCOUT ? 1200 : e.type == T_BOMBER ? 1800 : 800;
        combo = now < comboUntil ? combo + 1 : 1;
        comboUntil = now + 2200;
        int gain = base + Math.min(combo - 1, 10) * 100;
        score += gain;
        spawnParticles(e.x, e.y, e.type == T_HEAVY ? 18 : 10, enemyColor(e.type));
        floats.add(new FloatText(e.x, e.y - 16, "+" + gain, now, now + 700, C_GOLD));
        if(e.type == T_BOMBER) bomberBurst(e, now);
        maybeDrop(e.x, e.y);
        saveBest();
    }

    private void updateEnemies(long now, float dt){
        int lvl = Math.min(4, score / 6000);
        float bulletSp = 1f + lvl * 0.12f;  // 子弹速度随难度增长

        for(int i = enemies.size() - 1; i >= 0; i--){
            Enemy e = enemies.get(i);
            e.x -= e.speed * dt;

            // 敌机运动：BASIC 也加入轻微摆动，SCOUT/BOMBER 摆幅加大
            if(e.type == T_BASIC){
                e.y += (float)Math.sin(now / 300.0 + e.x / 100.0) * 28 * dt;
            }else if(e.type == T_SCOUT){
                e.y += (float)Math.sin(now / 240.0 + e.x / 80.0) * 80 * dt;
            }else if(e.type == T_BOMBER){
                e.y += (float)Math.sin(now / 180.0 + e.x / 60.0) * 60 * dt;
            }
            e.y = Math.max(WORLD_T + 26, Math.min(WORLD_B - 26, e.y));

            if(e.x < WORLD_L - 40){
                enemies.remove(i);
                continue;
            }

            // SCOUT：慢速瞄准弹
            if(e.type == T_SCOUT){
                if(e.nextFire == 0) e.nextFire = now + 1200 + random.nextInt(1000);
                if(now >= e.nextFire && e.x < WORLD_R - 60){
                    e.nextFire = now + 2000 + random.nextInt(1200);
                    float tx = x - e.x, ty = y - e.y;
                    float len = (float)Math.hypot(tx, ty);
                    if(len < 1) len = 1;
                    float sp = 200 * bulletSp;
                    enemyBullets.add(new EBullet(e.x - 20, e.y, tx / len * sp, ty / len * sp));
                }
            }
            // SHOOTER：三连散弹
            else if(e.type == T_SHOOTER){
                if(e.nextFire == 0) e.nextFire = now + 900 + random.nextInt(800);
                if(now >= e.nextFire && e.x < WORLD_R - 60){
                    e.nextFire = now + 1500 + random.nextInt(900);
                    float tx = x - e.x, ty = y - e.y;
                    float len = (float)Math.hypot(tx, ty);
                    if(len < 1) len = 1;
                    float baseAng = (float)Math.atan2(ty, tx);
                    float sp = 240 * bulletSp;
                    for(int k = -1; k <= 1; k++){
                        float ang = baseAng + k * 0.20f;
                        enemyBullets.add(new EBullet(e.x - 22, e.y,
                            (float)Math.cos(ang) * sp, (float)Math.sin(ang) * sp));
                    }
                }
            }
            // HEAVY：V 字双发
            else if(e.type == T_HEAVY){
                if(e.nextFire == 0) e.nextFire = now + 1500 + random.nextInt(1200);
                if(now >= e.nextFire && e.x < WORLD_R - 60){
                    e.nextFire = now + 2200 + random.nextInt(1200);
                    float tx = x - e.x, ty = y - e.y;
                    float len = (float)Math.hypot(tx, ty);
                    if(len < 1) len = 1;
                    float baseAng = (float)Math.atan2(ty, tx);
                    float sp = 220 * bulletSp;
                    for(int k = -1; k <= 1; k += 2){
                        float ang = baseAng + k * 0.18f;
                        enemyBullets.add(new EBullet(e.x - 26, e.y,
                            (float)Math.cos(ang) * sp, (float)Math.sin(ang) * sp));
                    }
                }
            }

            // 碰撞玩家
            if(now >= invulnerableUntil && Math.abs(e.x - x) < 34 && Math.abs(e.y - y) < 25){
                spawnParticles(e.x, e.y, 14, enemyColor(e.type));
                enemies.remove(i);
                hitPlayer(now);
            }
        }
    }

    private void updateEnemyBullets(long now, float dt){
        for(int i = enemyBullets.size() - 1; i >= 0; i--){
            EBullet b = enemyBullets.get(i);
            b.x += b.vx * dt;
            b.y += b.vy * dt;
            if(b.x < WORLD_L - 20 || b.x > 1320 || b.y < WORLD_T - 20 || b.y > WORLD_B + 20){
                enemyBullets.remove(i);
                continue;
            }
            if(now >= invulnerableUntil && Math.abs(b.x - x) < 20 && Math.abs(b.y - y) < 20){
                enemyBullets.remove(i);
                hitPlayer(now);
            }
        }
    }

    private void hitPlayer(long now){
        lives--;
        invulnerableUntil = now + 2200;
        shake = 18;
        combo = 0;
        comboUntil = 0;
        spawnParticles(x, y, 16, C_PLAYER);
        if(lives <= 0){
            lives = 0;
            over = true;
            shake = 0;          // 修复：结束时不抖
            releaseInputs();
            saveBest();
        }
    }

    private void bomberBurst(Enemy e, long now){
        int n = 8;
        for(int i = 0; i < n; i++){
            float ang = (float)(Math.PI * 2 * i / n);
            enemyBullets.add(new EBullet(e.x, e.y,
                    (float)Math.cos(ang) * 190, (float)Math.sin(ang) * 190));
        }
        floats.add(new FloatText(e.x, e.y - 30, "自爆!", now, now + 800, C_ENEMY_5));
    }

    // ==================== 道具（降低掉落 + 条件掉落） ====================
    private void maybeDrop(float ex, float ey){
        int roll = random.nextInt(100);
        if(roll >= 8) return;                  // 20% → 8%

        int type;
        if(roll < 3) type = PU_WEAPON;
        else if(roll < 5) type = PU_SHIELD;
        else if(roll < 6){
            // 炸弹满时转武器
            type = bombs >= MAX_BOMBS ? PU_WEAPON : PU_BOMB;
        }else{
            // 生命只在低血量时掉
            type = lives <= 2 ? PU_LIFE : PU_WEAPON;
        }

        float px = Math.max(WORLD_L + 40, Math.min(WORLD_R - 40, ex));
        float py = Math.max(WORLD_T + 30, Math.min(WORLD_B - 30, ey));
        powerUps.add(new PowerUp(px, py, type));
    }

    private void updatePowerUps(long now, float dt){
        for(int i = powerUps.size() - 1; i >= 0; i--){
            PowerUp pu = powerUps.get(i);
            pu.x -= 85 * dt;
            if(pu.x < WORLD_L - 20){
                powerUps.remove(i);
                continue;
            }
            if(Math.abs(pu.x - x) < 38 && Math.abs(pu.y - y) < 32){
                powerUps.remove(i);
                applyPowerUp(pu, now);
            }
        }
    }

    private void applyPowerUp(PowerUp pu, long now){
        switch(pu.type){
            case PU_WEAPON:
                weapon = Math.min(MAX_WEAPON, weapon + 1);
                floats.add(new FloatText(x, y - 42, "火力 Lv" + weapon, now, now + 900, C_PU_WEAPON));
                break;
            case PU_SHIELD:
                invulnerableUntil = Math.max(invulnerableUntil, now + 3000);  // 5s → 3s
                floats.add(new FloatText(x, y - 42, "护盾", now, now + 900, C_PU_SHIELD));
                break;
            case PU_BOMB:
                bombs = Math.min(MAX_BOMBS, bombs + 1);  // 5 → 3
                floats.add(new FloatText(x, y - 42, "炸弹 +1", now, now + 900, C_PU_BOMB));
                break;
            default:
                lives = Math.min(MAX_LIVES, lives + 1);
                floats.add(new FloatText(x, y - 42, "生命 +1", now, now + 900, C_PU_LIFE));
        }
        score += 200;
        saveBest();
    }

    private void spawnParticles(float sx, float sy, int count, int color){
        for(int i = 0; i < count; i++){
            float ang = random.nextFloat() * (float)Math.PI * 2;
            float sp = 40 + random.nextFloat() * 230;
            float life = 0.28f + random.nextFloat() * 0.42f;
            particles.add(new Particle(sx, sy,
                    (float)Math.cos(ang) * sp, (float)Math.sin(ang) * sp,
                    life, life, 1.4f + random.nextFloat() * 2.8f, color));
        }
        while(particles.size() > 150) particles.remove(0);
    }

    private void updateParticles(float dt){
        for(int i = particles.size() - 1; i >= 0; i--){
            Particle pt = particles.get(i);
            pt.x += pt.vx * dt;
            pt.y += pt.vy * dt;
            float drag = Math.max(0f, 1f - 3.5f * dt);
            pt.vx *= drag;
            pt.vy *= drag;
            pt.life -= dt;
            if(pt.life <= 0) particles.remove(i);
        }
    }

    private boolean confirm(int key){
        return key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER
                || key == KeyEvent.KEYCODE_BUTTON_A;
    }


    private void saveBest(){
        if(score > best){
            best = score;
            if(ctx != null) ctx.submitScore(score);
        }
    }

    // ==================== 颜色 / 文案 / 通用 ====================
    private int enemyColor(int type){
        switch(type){
            case T_SCOUT: return C_ENEMY_2;
            case T_HEAVY: return C_ENEMY_3;
            case T_SHOOTER: return C_ENEMY_4;
            case T_BOMBER: return C_ENEMY_5;
            default: return C_ENEMY_1;
        }
    }

    private int puColor(int type){
        switch(type){
            case PU_WEAPON: return C_PU_WEAPON;
            case PU_SHIELD: return C_PU_SHIELD;
            case PU_BOMB: return C_PU_BOMB;
            default: return C_PU_LIFE;
        }
    }

    private String puLabel(int type){
        switch(type){
            case PU_WEAPON: return "武";
            case PU_SHIELD: return "盾";
            case PU_BOMB: return "弹";
            default: return "命";
        }
    }

    private void text(Canvas c, String s, float x, float y, float size, int color, boolean bold){
        p.setShader(null);
        p.setColor(color);
        p.setTextSize(size);
        p.setTextAlign(Paint.Align.LEFT);
        p.setTypeface(bold ? TF_BOLD : TF_NORMAL);
        c.drawText(s, x, y, p);
    }

    private void overlay(Canvas c, String title, String sub){
        p.setShader(null);
        p.setColor(C_SCRIM);
        c.drawRoundRect(340, 250, 940, 470, 24, 24, p);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(36);
        p.setTypeface(TF_BOLD);
        p.setColor(C_UI);
        c.drawText(title, 640, 325, p);
        p.setTextSize(20);
        p.setTypeface(TF_NORMAL);
        p.setColor(C_PLAYER);
        c.drawText(sub, 640, 382, p);
        p.setTextAlign(Paint.Align.LEFT);
    }

    // ==================== 数据类 ====================
    private static final class Bullet{
        float x, y, vx, vy;
        Bullet(float x, float y, float vx, float vy){ this.x = x; this.y = y; this.vx = vx; this.vy = vy; }
    }

    private static final class Enemy{
        final int type, maxHp;
        float x, y, speed;
        int hp;
        long nextFire;
        Enemy(float x, float y, int hp, int type, float speed){
            this.x = x; this.y = y; this.hp = this.maxHp = hp; this.type = type; this.speed = speed;
        }
    }

    private static final class EBullet{
        float x, y, vx, vy;
        EBullet(float x, float y, float vx, float vy){ this.x = x; this.y = y; this.vx = vx; this.vy = vy; }
    }

    private static final class PowerUp{
        float x, y;
        final int type;
        PowerUp(float x, float y, int type){ this.x = x; this.y = y; this.type = type; }
    }

    private static final class Particle{
        float x, y, vx, vy, life, maxLife, size;
        final int color;
        Particle(float x, float y, float vx, float vy, float life, float maxLife, float size, int color){
            this.x = x; this.y = y; this.vx = vx; this.vy = vy;
            this.life = life; this.maxLife = maxLife; this.size = size; this.color = color;
        }
    }

    private static final class FloatText{
        final float x, y;
        final String text;
        final long born, until;
        final int color;
        FloatText(float x, float y, String text, long born, long until, int color){
            this.x = x; this.y = y; this.text = text; this.born = born; this.until = until; this.color = color;
        }
    }

    private static final class Star{
        float x, y, speed, r;
    }
}
