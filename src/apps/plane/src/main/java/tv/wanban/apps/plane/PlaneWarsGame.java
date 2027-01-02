package tv.wanban.apps.plane;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import java.io.*;
import java.util.zip.CRC32;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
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
    private static final int T_BASIC = 0, T_SCOUT = 1, T_HEAVY = 2, T_SHOOTER = 3, T_BOMBER = 4, T_BOSS = 5;
    private static final int PU_WEAPON = 0, PU_SHIELD = 1, PU_BOMB = 2, PU_LIFE = 3;

    // ===== 世界裁剪区 =====
    private static final int WORLD_L = 48, WORLD_T = 112, WORLD_R = 1232, WORLD_B = 650;

    // ===== 静态 Typeface =====
    private static final Typeface TF_BOLD = Typeface.create("sans-serif", Typeface.BOLD);
    private static final Typeface TF_NORMAL = Typeface.create("sans-serif", Typeface.NORMAL);

    // ===== 星星分组 =====
    private static final int NEAR_STAR_COUNT = 18;
    private static final int FAR_STAR_COUNT = 42;
    private static final float[] PLAYER_SHAPE={42,0,12,-12,-20,-34,-14,-8,-30,-8,-24,0,-30,8,-14,8,-20,34,12,12};
    private static final float[] HEAVY_SHAPE={40,0,18,-28,-18,-34,-32,-20,-25,0,-32,20,-18,34,18,28};
    private static final float[] SCOUT_SHAPE={48,0,-28,-21,-13,0,-28,21};
    private static final float[] SHOOTER_SHAPE={36,0,12,-14,-3,-31,-29,-31,-18,-12,-32,0,-18,12,-29,31,-3,31,12,14};
    private static final float[] BOMBER_SHAPE={32,0,0,-27,-26,0,0,27};

    // ===== 道具上限 =====
    private static final int MAX_BOMBS = 3;
    private static final int MAX_LIVES = 5;
    private static final int MAX_WEAPON = 5;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final FlightRandom random = new FlightRandom();
    private final Random visual = new Random(42);
    private final Path shape = new Path();
    private final ArrayList<Wreck> wrecks = new ArrayList<>();
    static final String SAVE_KEY = "flight.v2";
    static final long BOSS_INTERVAL = 120000;
    long flightTime, nextBoss = BOSS_INTERVAL, noticeUntil;
    int kills, maxCombo, bossKills, initialBest;
    boolean active, cleanupPending;
    private Enemy boss;
    private long laserAt, laserUntil, bossShot;
    private float laserY;
    private int bossTier;
    static final long SPREAD_DURATION = 30000;
    private long spreadUntil, nextFormation = 12000;
    private int formationIndex;
    private String notice = "";
    private long wallFrame = -1;
    static final class FlightRandom extends Random {
        long state = System.nanoTime() | 1;
        @Override protected int next(int bits) {
            state ^= state << 13; state ^= state >>> 7; state ^= state << 17;
            return (int)(state >>> (64 - bits));
        }
    }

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
    private long lastFrame, nextShot, nextEnemy, invulnerableUntil;
    private float movementX, movementY, shake;

    public PlaneWarsGame(AppContext ctx){
        this.ctx = ctx;
        best = ctx == null ? 0 : ctx.bestScore();
    }

    void setMovement(float mx, float my){ movementX = mx; movementY = my; }
    void releaseInputs(){ movementX = movementY = 0; }

    public void start(long now){
        best = ctx == null ? 0 : ctx.bestScore();
        initialBest = best;
        active = true; cleanupPending = false; flightTime = 0; nextBoss = BOSS_INTERVAL;
        kills = maxCombo = bossKills = 0; boss = null;
        laserAt = laserUntil = bossShot = noticeUntil = 0; notice = "";
        wrecks.clear();
        now = 0; wallFrame = -1;
        x = 180; y = 360;
        bossTier = 0; spreadUntil = 0; nextFormation = 12000; formationIndex = 0;
        score = 0; lives = 3; bombs = 3; weapon = 1;
        combo = 0; comboUntil = 0; shake = 0;
        over = false;
        bullets.clear(); enemies.clear(); enemyBullets.clear();
        powerUps.clear(); particles.clear(); floats.clear();
        releaseInputs();
        invulnerableUntil = now + 4000;
        lastFrame = nextShot = nextEnemy = now;
    }

    // ==================== 炸弹 ====================
    private void useBomb(long now){
        if(bombs <= 0) return;
        bombs--;
        shake = 22;
        for(int i = enemies.size() - 1; i >= 0; i--){
            Enemy e = enemies.get(i);
            if(e.type == T_BOSS) { e.hp -= Math.max(1, e.maxHp / 8); if(e.hp <= 0) defeatBoss(now); }
            else { addScore(baseScore(e.type)); kills++; spawnParticles(e.x,e.y,14,enemyColor(e.type)); enemies.remove(i); }
        }
        wrecks.clear();
        enemyBullets.clear();
        for(Enemy e:enemies) { e.burstLeft=0;e.burstAt=0; }
        saveBest();
        floats.add(new FloatText(x, y - 40, "BOMB!", now, now + 900, C_PU_BOMB));
    }

    // ==================== 主绘制 ====================
    void resetWallClock(long now) { wallFrame = now; releaseInputs(); }
    void tick(long wallNow, boolean running) {
        long delta = wallFrame < 0 ? 0 : Math.min(50, Math.max(0, wallNow - wallFrame));
        wallFrame = wallNow;
        if(running && active && !over) { flightTime += delta; update(flightTime); }
    }
    void draw(Canvas c, long wallNow, boolean running){
        ensureBg(); tick(wallNow, running);
        long now = flightTime;
        drawBackdrop(c);
        c.save(); c.clipRect(WORLD_L, WORLD_T, WORLD_R, WORLD_B);
        drawWorld(c, now); c.restore();
        p.setColor(0xFF0B1925); c.drawRect(0,0,1280,104,p); c.drawRect(0,660,1280,720,p);
        drawHud(c, now);
        text(c,"方向键  移动",48,700,24,C_MUTED,false);
        text(c,"自动射击",340,700,24,C_MUTED,false);
        text(c,"OK  炸弹",704,700,24,C_PU_BOMB,false);
        text(c,"返回  暂停 / 保留",986,700,24,C_UI,false);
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
            s.x = visual.nextFloat() * 1280;
            s.y = visual.nextFloat() * 720;
            s.speed = 45 + visual.nextFloat() * 30;
            s.r = 1.5f + visual.nextFloat() * 1.1f;
            nearStars[i] = s;
        }
        for(int i = 0; i < farStars.length; i++){
            Star s = new Star();
            s.x = visual.nextFloat() * 1280;
            s.y = visual.nextFloat() * 720;
            s.speed = 12 + visual.nextFloat() * 14;
            s.r = 0.8f + visual.nextFloat() * 0.6f;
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
        for(Star s : nearStars) if(s!=null)c.drawCircle(s.x, s.y, s.r, p);

        p.setColor(0x55FFFFFF);
        for(Star s : farStars) if(s!=null)c.drawCircle(s.x, s.y, s.r, p);
    }

    // ==================== 世界 ====================
    private void drawWorld(Canvas c, long now){
        c.save();
        // 修复：结束时不抖
        if(shake > 0 && !over){
            c.translate((visual.nextFloat() - .5f) * shake, (visual.nextFloat() - .5f) * shake);
        }

        drawHazards(c, now);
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

        plane(c,x,y,1.0f,col,false,0);
        if(inv) text(c,"护盾 " + String.format(java.util.Locale.ROOT,"%.1f",(invulnerableUntil-now)/1000f) + " 秒",
                Math.max(60,Math.min(1080,x-46)),Math.min(635,y+72),22,C_PLAYER,false);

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

    private void plane(Canvas c,float px,float py,float scale,int color,boolean enemy,int type) {
        float sign=enemy?-1:1;
        float[] points = type==T_HEAVY ? HEAVY_SHAPE : type==T_BOMBER ? BOMBER_SHAPE
                : type==T_SCOUT ? SCOUT_SHAPE : type==T_SHOOTER ? SHOOTER_SHAPE : PLAYER_SHAPE;
        shape.reset(); shape.moveTo(px+points[0]*scale*sign,py+points[1]*scale);
        for(int i=2;i<points.length;i+=2)shape.lineTo(px+points[i]*scale*sign,py+points[i+1]*scale);
        shape.close(); p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawPath(shape,p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);p.setColor(0xBBE4F4FF);c.drawPath(shape,p);p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF102B40);c.drawOval(px-9*scale,py-5*scale,px+13*scale,py+5*scale,p);
        p.setColor(C_PLAYER_BULLET);c.drawRect(px-16*scale,py-21*scale,px-7*scale,py-18*scale,p);
    }
    private void drawEnemy(Canvas c, Enemy e, long now){
        if(e.type==T_BOSS) {
            plane(c,e.x,e.y,2.5f,C_ENEMY_4,true,T_HEAVY);
            p.setColor(0xFF634390);
            c.drawRoundRect(e.x-28,e.y-69,e.x+54,e.y-45,6,6,p);
            c.drawRoundRect(e.x-28,e.y+45,e.x+54,e.y+69,6,6,p);
            p.setColor(0xFFFF8BCC);
            c.drawCircle(e.x-66,e.y-57,8,p);c.drawCircle(e.x-66,e.y+57,8,p);
            p.setColor(0xFF1A2844);c.drawRoundRect(e.x-54,e.y-19,e.x+12,e.y+19,6,6,p);
            p.setColor(0xFFFF8BCC);c.drawRect(e.x-76,e.y-4,e.x-45,e.y+4,p);
            p.setColor(0xFF203044);c.drawRoundRect(120,178,1160,190,6,6,p);
            p.setColor(C_ENEMY_4);c.drawRoundRect(120,178,120+1040f*e.hp/e.maxHp,190,6,6,p);
            text(c,"夜幕巡航舰  /  " + e.hp + " / " + e.maxHp,120,164,24,C_UI,true);
        } else {
            plane(c,e.x,e.y,e.type==T_SCOUT?.75f:.9f,enemyColor(e.type),true,e.type);
            if(e.type==T_HEAVY) { p.setColor(C_MUTED);c.drawRect(e.x-26,e.y-40,e.x-26+52f*e.hp/e.maxHp,e.y-35,p); }
            if(e.chargeUntil>now) {
                p.setColor(0xFFFFCA66);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);
                c.drawCircle(e.x-26,e.y,18,p);c.drawLine(e.x-26,e.y,e.aimX,e.aimY,p);p.setStyle(Paint.Style.FILL);
                String label=e.pattern==1?"三连点射":e.pattern==2?"扇形齐射":e.pattern==3?"交叉射击":"蓄力";
                text(c,label,Math.max(60,Math.min(1060,e.x-45)),Math.max(176,e.y-48),22,C_PU_BOMB,true);
            }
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
        float half=p.measureText(f.text)/2;
        c.drawText(f.text,Math.max(WORLD_L+half,Math.min(WORLD_R-half,f.x)),Math.max(138,Math.min(630,yy)),p);
        p.setTextAlign(Paint.Align.LEFT);
    }

    // ==================== HUD ====================
    static String clock(long ms) { long sec=Math.max(0,ms/1000); return String.format(java.util.Locale.ROOT,"%02d:%02d",sec/60,sec%60); }
    private void drawHud(Canvas c, long now){
        text(c,"飞机大战",48,52,28,C_UI,true);text(c,"∞ 无尽飞行",48,85,22,C_MUTED,false);
        text(c,"分数",252,39,21,C_MUTED,false); text(c,String.format(java.util.Locale.ROOT,"%,d",score),252,83,34,C_GOLD,true);
        text(c,"飞行时间",484,39,21,C_MUTED,false);text(c,clock(now),484,83,34,C_UI,true);
        text(c,now<spreadUntil?"扩散 "+((spreadUntil-now+999)/1000)+"秒":"火力",674,39,21,now<spreadUntil?C_PU_BOMB:C_MUTED,false);
        text(c,"Lv."+weapon,674,83,32,C_PLAYER_BULLET,true);
        text(c,"生命",840,39,21,C_MUTED,false);text(c,""+lives+" / 5",840,83,30,C_PLAYER,true);
        text(c,"炸弹  OK",1046,39,21,C_MUTED,false);text(c,""+bombs+" / 3",1046,83,30,C_PU_BOMB,true);
        if(combo>=2 && now<comboUntil)text(c,"连击 × " + combo,52,151,28,C_GOLD,true);
        if(boss==null)text(c,"下次 Boss  " + clock(nextBoss-now),930,150,23,C_MUTED,false);
        if(boss==null && nextBoss-now<=3000) {
            p.setColor(0xDD362039);c.drawRect(300,208,980,266,p);
            text(c,"警报  ·  夜幕巡航舰将至  " + Math.max(1,(nextBoss-now+999)/1000),358,247,28,C_ENEMY_5,true);
        }
        if(now<noticeUntil)text(c,notice,400,308,28,C_PLAYER_BULLET,true);
    }

    // ==================== 更新 ====================
    private void update(long now){
        float dt = Math.min(0.05f, Math.max(0, (now - lastFrame) / 1000f));
        lastFrame = now;

        if(shake > 0) shake = Math.max(0, shake - 40 * dt);

        for(Star s : nearStars){
            if(s==null)continue;
            s.x -= s.speed * dt;
            if(s.x < -4){
                s.x = 1284 + visual.nextFloat() * 40;
                s.y = visual.nextFloat() * 720;
            }
        }
        for(Star s : farStars){
            if(s==null)continue;
            s.x -= s.speed * dt;
            if(s.x < -4){
                s.x = 1284 + visual.nextFloat() * 40;
                s.y = visual.nextFloat() * 720;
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
        updateBoss(now, dt);
        if(over)return;
        if(now>=nextFormation) spawnFormation(now);
        if(now >= nextEnemy && enemies.size()<24) spawnEnemy(now);

        updateBullets(now, dt);
        updateEnemies(now, dt);
        updateWrecks(now);
        updateEnemyBullets(now, dt);
        updatePowerUps(now, dt);
        updateParticles(dt);

        for(int i = floats.size() - 1; i >= 0; i--){
            if(now > floats.get(i).until) floats.remove(i);
        }
    }

    private void shoot(long now){
        nextShot = now + Math.max(140, 320 - weapon * 30);
        if(now<spreadUntil && weapon==MAX_WEAPON) {
            for(int k=-2;k<=2;k++)bullets.add(new Bullet(x+35,y+k*7,520-Math.abs(k)*25,k*70));
        } else {
            // Upgrade damage and cadence, while keeping ordinary fire in one narrow lane.
            for(int k=0;k<weapon;k++)bullets.add(new Bullet(x+35,y+(k-(weapon-1)/2f)*6,460+weapon*10,0));
        }
    }

    private void spawnFormation(long now) {
        if(boss!=null || enemies.size()>21) {nextFormation=now+2000;return;}
        int pattern=formationIndex%3;formationIndex=(formationIndex+1)%3;
        float center=270+random.nextInt(181);
        for(int i=0;i<3;i++) {
            int attack=pattern==0?(i==1?2:1):pattern==1?1:(i==1?1:3);
            int type=attack==2?T_HEAVY:attack==1?T_SCOUT:T_SHOOTER;
            Enemy e=new Enemy(1290+i*38,center+(i-1)*140,type==T_HEAVY?5:3,type,110+difficulty()*8);
            e.pattern=attack;e.nextFire=now+900+i*180;enemies.add(e);
        }
        nextFormation=now+Math.max(6500,11500-difficulty()*1250);
    }

    private void enemyBullet(float ex,float ey,float angle,float speed) {
        if(enemyBullets.size()<240)enemyBullets.add(new EBullet(ex,ey,(float)Math.cos(angle)*speed,(float)Math.sin(angle)*speed));
    }
    private void fireEnemy(Enemy e,long now,float speed) {
        float angle=(float)Math.atan2(e.aimY-e.y,e.aimX-(e.x-26));
        if(e.pattern==1) {
            enemyBullet(e.x-26,e.y,angle,speed);e.burstLeft=2;e.burstAt=now+180;
        } else if(e.pattern==2) {
            for(int k=-2;k<=2;k++)enemyBullet(e.x-26,e.y,angle+k*.23f,speed);
        } else if(e.pattern==3) {
            for(int k=-1;k<=1;k++)enemyBullet(e.x-26,e.y,angle+k*.28f,speed);
        } else {
            for(int k=-1;k<=1;k++) {
                if(e.type==T_SCOUT && k!=0 || e.type==T_HEAVY && k==0)continue;
                enemyBullet(e.x-26,e.y,angle+k*.20f,speed);
            }
        }
    }

    private void spawnEnemy(long now){
        int lvl = difficulty();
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
        long base = Math.max(470, 1050 - lvl * 145);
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
                float hh = e.type==T_BOSS ? 76 : e.type == T_HEAVY ? 22 : e.type == T_SCOUT ? 10 : 19;
                if(Math.abs(b.x - e.x) < (e.type==T_BOSS?85:27) && Math.abs(b.y - e.y) < hh){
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
        if(e.type==T_BOSS) { defeatBoss(now); return; }
        enemies.remove(index); kills++;
        int base = baseScore(e.type);
        combo = now < comboUntil ? combo + 1 : 1;
        maxCombo = Math.max(maxCombo,combo);
        comboUntil = now + 2200;
        int gain = base + Math.min(combo - 1, 10) * 100;
        addScore(gain);
        spawnParticles(e.x, e.y, e.type == T_HEAVY ? 18 : 10, enemyColor(e.type));
        floats.add(new FloatText(e.x, e.y - 16, "+" + gain, now, now + 700, C_GOLD));
        if(e.type == T_BOMBER) bomberBurst(e, now);
        maybeDrop(e.x, e.y);
        saveBest();
    }

    private void updateEnemies(long now, float dt){
        int lvl = difficulty();
        float bulletSp = 1f + lvl * 0.12f;  // 子弹速度随难度增长

        for(int i = enemies.size() - 1; i >= 0; i--){
            Enemy e = enemies.get(i);
            if(e.type==T_BOSS)continue;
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

            if(e.type==T_SCOUT || e.type==T_SHOOTER || e.type==T_HEAVY) {
                float sp=(e.pattern!=0?245:e.type==T_SCOUT?200:e.type==T_SHOOTER?240:220)*bulletSp;
                if(e.burstLeft>0 && now>=e.burstAt) {
                    float angle=(float)Math.atan2(e.aimY-e.y,e.aimX-(e.x-26));
                    enemyBullet(e.x-26,e.y,angle,sp);e.burstLeft--;e.burstAt=e.burstLeft>0?now+180:0;
                }
                if(e.nextFire==0)e.nextFire=now+1200+random.nextInt(1000);
                if(e.chargeUntil!=0 && now>=e.chargeUntil) {
                    fireEnemy(e,now,sp);
                    e.chargeUntil=0;e.nextFire=now+(e.pattern!=0?Math.max(1100,1900-lvl*170):1700+random.nextInt(1000));
                } else if(e.chargeUntil==0 && e.burstLeft==0 && now>=e.nextFire && e.x<WORLD_R-60) {
                    e.chargeUntil=now+500; e.aimX=x;e.aimY=y;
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
            finish();
        }
    }

    private void bomberBurst(Enemy e,long now) { wrecks.add(new Wreck(e.x,e.y,now+600)); }
    private void updateWrecks(long now) {
        for(int i=wrecks.size()-1;i>=0;i--) { Wreck w=wrecks.get(i);
            if(now>=w.until) {
                if(now>=invulnerableUntil && Math.hypot(x-w.x,y-w.y)<84)hitPlayer(now);
                spawnParticles(w.x,w.y,18,C_ENEMY_5);wrecks.remove(i);
            }
        }
    }
    private void drawHazards(Canvas c,long now) {
        for(Wreck w:wrecks) {
            p.setColor(0x44FF2D55);c.drawCircle(w.x,w.y,84,p);
            p.setColor(C_ENEMY_5);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);c.drawCircle(w.x,w.y,84,p);p.setStyle(Paint.Style.FILL);
            text(c,"!",w.x-7,w.y+9,28,C_UI,true);
        }
        if(boss!=null && laserUntil>now && now>=laserAt-800) {
            boolean fire=now>=laserAt;
            p.setColor(fire?0xBBFF3B8D:0x33FFB020);c.drawRect(WORLD_L,laserY-32,boss.x-40,laserY+32,p);
            p.setColor(fire?C_UI:C_PU_BOMB);p.setStrokeWidth(fire?5:2);c.drawLine(WORLD_L,laserY,boss.x-40,laserY,p);
            if(!fire)text(c,"激光蓄力 · 离开光带",430,laserY-45,24,C_PU_BOMB,true);
        }
    }
    int difficulty() { return (int)Math.min(4,flightTime/90000); }
    static int baseScore(int type) { return type==T_HEAVY?4000:type==T_SHOOTER?1500:type==T_SCOUT?1200:type==T_BOMBER?1800:800; }
    private void addScore(int gain) { score=(int)Math.min(Integer.MAX_VALUE,(long)score+gain); }
    private int bossFanInterval() { return 1400-bossTier*150; }
    private int bossLaserDelay() { return 2600-bossTier*300; }
    private void updateBoss(long now,float dt) {
        if(now>=nextBoss) {
            nextBoss=((now/BOSS_INTERVAL)+1)*BOSS_INTERVAL;
            if(boss==null) {
                bossTier=(int)Math.min(3,Math.max(0,now/BOSS_INTERVAL-1));
                boss=new Enemy(1110,360,76+bossTier*14,T_BOSS,0);enemies.add(boss);
                bossShot=now+1000;laserAt=now+2400;laserUntil=laserAt+650;laserY=y;
            }
        }
        if(boss==null)return;
        if(now>=laserUntil) { laserY=y; laserAt=now+bossLaserDelay();laserUntil=laserAt+650; }
        if(now<laserAt-800) { laserY=y; boss.y=360+(float)Math.sin(now/1600.0)*130; }
        else boss.y=laserY;
        if(now>=laserAt && now<laserUntil && Math.abs(y-laserY)<48 && x<boss.x-30 && now>=invulnerableUntil)hitPlayer(now);
        if(now>=bossShot) {
            bossShot=now+bossFanInterval();float a=(float)Math.atan2(y-boss.y,x-boss.x);
            int wings=bossTier>=2?3:2;float speed=235+bossTier*15;
            for(int k=-wings;k<=wings;k++)enemyBullet(boss.x-82,boss.y,a+k*.19f,speed);
        }
        if(now>=invulnerableUntil && Math.abs(x-boss.x)<110 && Math.abs(y-boss.y)<85)hitPlayer(now);
    }
    private void defeatBoss(long now) {
        if(boss==null)return;
        Enemy defeated=boss;boss=null;enemies.remove(defeated);bossKills++;kills++;addScore(8000);saveBest();
        spawnParticles(defeated.x,defeated.y,36,C_ENEMY_4);
        laserAt=laserUntil=0;notice="Boss 击退 +8,000  ·  继续无尽飞行";noticeUntil=now+2600;
    }
    void finish() { over=true;active=false;shake=0;releaseInputs();saveBest();cleanupPending=!clearSave(); }
    boolean isOver() { return over; }
    int getScore() { return score; }
    int getBest() { return best; }
    int getLives() { return lives; }
    void bomb() { if(active&&!over)useBomb(flightTime); }
    private static final class Wreck { float x,y;long until; Wreck(float x,float y,long until){this.x=x;this.y=y;this.until=until;} }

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
                if(weapon<MAX_WEAPON) {
                    weapon++;floats.add(new FloatText(x,y-42,"火力 Lv"+weapon,now,now+900,C_PU_WEAPON));
                } else {
                    spreadUntil=now+SPREAD_DURATION;
                    floats.add(new FloatText(x,y-42,"扩散火力 30 秒",now,now+1200,C_PU_WEAPON));
                }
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
        addScore(200);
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


    private void saveBest(){
        if(score > best){
            best = score;
            if(ctx != null) ctx.submitScore(score);
        }
    }

    // ==================== 颜色 / 文案 / 通用 ====================
    private int enemyColor(int type){
        switch(type){
            case T_BOSS: return C_ENEMY_4;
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


    // Versioned bounded binary snapshot. Timers are on the simulation clock, never wall time.
    byte[] snapshot() throws IOException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);
        out.writeInt(0x504C0202);out.writeLong(random.state);
        out.writeLong(flightTime);
        out.writeLong(nextBoss);
        out.writeLong(noticeUntil);
        out.writeLong(nextShot);
        out.writeLong(nextEnemy);
        out.writeLong(invulnerableUntil);
        out.writeLong(comboUntil);
        out.writeLong(laserAt);
        out.writeLong(laserUntil);
        out.writeLong(bossShot);
        out.writeInt(score);
        out.writeInt(lives);
        out.writeInt(bombs);
        out.writeInt(weapon);
        out.writeInt(combo);
        out.writeInt(kills);
        out.writeInt(maxCombo);
        out.writeInt(bossKills);
        out.writeInt(initialBest);
        out.writeFloat(x);
        out.writeFloat(y);
        out.writeFloat(laserY);
        out.writeFloat(shake);
        out.writeUTF(notice);
        out.writeInt(enemies.size());
        for(Enemy e:enemies) {
            out.writeInt(e.type);out.writeInt(e.maxHp);out.writeInt(e.hp);
            out.writeFloat(e.x);out.writeFloat(e.y);out.writeFloat(e.speed);
            out.writeLong(e.nextFire);out.writeLong(e.chargeUntil);out.writeFloat(e.aimX);out.writeFloat(e.aimY);
        }
        out.writeInt(bullets.size());for(Bullet b:bullets){out.writeFloat(b.x);out.writeFloat(b.y);out.writeFloat(b.vx);out.writeFloat(b.vy);}
        out.writeInt(enemyBullets.size());for(EBullet b:enemyBullets){out.writeFloat(b.x);out.writeFloat(b.y);out.writeFloat(b.vx);out.writeFloat(b.vy);}
        out.writeInt(powerUps.size());for(PowerUp b:powerUps){out.writeFloat(b.x);out.writeFloat(b.y);out.writeInt(b.type);}
        out.writeInt(wrecks.size());for(Wreck w:wrecks){out.writeFloat(w.x);out.writeFloat(w.y);out.writeLong(w.until);}
        out.writeInt(particles.size());for(Particle b:particles){out.writeFloat(b.x);out.writeFloat(b.y);out.writeFloat(b.vx);out.writeFloat(b.vy);out.writeFloat(b.life);out.writeFloat(b.maxLife);out.writeFloat(b.size);out.writeInt(b.color);}
        out.writeInt(floats.size());for(FloatText f:floats){out.writeFloat(f.x);out.writeFloat(f.y);out.writeUTF(f.text);out.writeLong(f.born);out.writeLong(f.until);out.writeInt(f.color);}
        out.writeInt(bossTier);out.writeLong(spreadUntil);out.writeLong(nextFormation);out.writeInt(formationIndex);
        out.writeInt(enemies.size());for(Enemy e:enemies){out.writeInt(e.pattern);out.writeInt(e.burstLeft);out.writeLong(e.burstAt);}
        out.flush();CRC32 crc=new CRC32();crc.update(bytes.toByteArray());out.writeLong(crc.getValue());out.flush();return bytes.toByteArray();
    }
    private static int count(DataInputStream in,int limit)throws IOException {int n=in.readInt();if(n<0||n>limit)throw new IOException("count");return n;}
    private static float value(DataInputStream in)throws IOException {float n=in.readFloat();if(Float.isNaN(n)||Float.isInfinite(n)||Math.abs(n)>100000)throw new IOException("coordinate");return n;}
    private void restore(byte[] bytes)throws IOException {
        if(bytes.length<64||bytes.length>200000)throw new IOException("size");
        CRC32 crc=new CRC32();crc.update(bytes,0,bytes.length-8);
        DataInputStream tail=new DataInputStream(new ByteArrayInputStream(bytes,bytes.length-8,8));
        if(crc.getValue()!=tail.readLong())throw new IOException("checksum");
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(bytes,0,bytes.length-8));
        int format=in.readInt();
        if(format!=0x504C0200 && format!=0x504C0201 && format!=0x504C0202)throw new IOException("version");random.state=in.readLong();
        flightTime = in.readLong();
        nextBoss = in.readLong();
        noticeUntil = in.readLong();
        nextShot = in.readLong();
        nextEnemy = in.readLong();
        invulnerableUntil = in.readLong();
        comboUntil = in.readLong();
        laserAt = in.readLong();
        laserUntil = in.readLong();
        bossShot = in.readLong();
        score = in.readInt();
        lives = in.readInt();
        bombs = in.readInt();
        weapon = in.readInt();
        combo = in.readInt();
        kills = in.readInt();
        maxCombo = in.readInt();
        bossKills = in.readInt();
        initialBest = in.readInt();
        x = in.readFloat();
        y = in.readFloat();
        laserY = in.readFloat();
        shake = in.readFloat();
        if(flightTime<0 || flightTime>31536000000L || nextBoss<=flightTime || nextBoss-flightTime>180000 || lives<1||lives>5||bombs<0||bombs>3||weapon<1||weapon>5||score<0||combo<0||kills<0||maxCombo<0||bossKills<0||random.state==0 || !(!Float.isNaN(x) && !Float.isInfinite(x))||!(!Float.isNaN(y) && !Float.isInfinite(y))||x<70||x>1180||y<118||y>622 || !(!Float.isNaN(laserY) && !Float.isInfinite(laserY))||!(!Float.isNaN(shake) && !Float.isInfinite(shake)))throw new IOException("state");
        notice=in.readUTF();if(notice.length()>160)throw new IOException("notice");
        enemies.clear();boss=null;
        for(int n=count(in,32);n>0;n--) {
            int type=in.readInt(),max=in.readInt(),hp=in.readInt();float ex=value(in),ey=value(in),speed=value(in);
            if(type<0||type>5||max<1||max>500||hp<1||hp>max)throw new IOException("enemy");
            Enemy e=new Enemy(ex,ey,max,type,speed);e.hp=hp;e.nextFire=in.readLong();e.chargeUntil=in.readLong();e.aimX=value(in);e.aimY=value(in);enemies.add(e);
            if(type==T_BOSS){if(boss!=null)throw new IOException("duplicate boss");boss=e;}
        }
        bullets.clear();for(int n=count(in,256);n>0;n--)bullets.add(new Bullet(value(in),value(in),value(in),value(in)));
        enemyBullets.clear();for(int n=count(in,256);n>0;n--)enemyBullets.add(new EBullet(value(in),value(in),value(in),value(in)));
        powerUps.clear();for(int n=count(in,64);n>0;n--){float px=value(in),py=value(in);int type=in.readInt();if(type<0||type>3)throw new IOException("powerup");powerUps.add(new PowerUp(px,py,type));}
        wrecks.clear();for(int n=count(in,64);n>0;n--)wrecks.add(new Wreck(value(in),value(in),in.readLong()));
        particles.clear();for(int n=count(in,150);n>0;n--)particles.add(new Particle(value(in),value(in),value(in),value(in),value(in),value(in),value(in),in.readInt()));
        floats.clear();for(int n=count(in,128);n>0;n--){float fx=value(in),fy=value(in);String txt=in.readUTF();if(txt.length()>160)throw new IOException("text");floats.add(new FloatText(fx,fy,txt,in.readLong(),in.readLong(),in.readInt()));}
        if(format==0x504C0202) {
            bossTier=in.readInt();spreadUntil=in.readLong();nextFormation=in.readLong();formationIndex=in.readInt();
            if(spreadUntil<0 || spreadUntil-flightTime>SPREAD_DURATION || nextFormation<0 || nextFormation-flightTime>12000
                    || formationIndex<0 || formationIndex>2)throw new IOException("formation state");
            if(count(in,32)!=enemies.size())throw new IOException("formation count");
            for(Enemy e:enemies) {
                e.pattern=in.readInt();e.burstLeft=in.readInt();e.burstAt=in.readLong();
                if(e.pattern<0||e.pattern>3||e.burstLeft<0||e.burstLeft>2||e.burstAt<0||e.burstAt-flightTime>180
                        ||(e.burstLeft>0 && (e.pattern!=1 || e.burstAt==0)))throw new IOException("burst state");
            }
        } else if(format==0x504C0201) {
            bossTier=in.readInt();
            // Consume the removed stationary attack, without ever resuming its damage or marker.
            in.readLong();in.readLong();in.readLong();value(in);value(in);value(in);value(in);
            spreadUntil=0;nextFormation=flightTime+6000;formationIndex=0;
        } else {
            // 0.2.0 saves retain the live battlefield and attack timers. Future encounters use two-minute slots.
            nextBoss=(flightTime/BOSS_INTERVAL+1)*BOSS_INTERVAL;
            bossTier=(int)Math.min(3,Math.max(0,flightTime/BOSS_INTERVAL-1));
            spreadUntil=0;nextFormation=flightTime+6000;formationIndex=0;
        }
        if(bossTier<0||bossTier>3||nextBoss-flightTime>BOSS_INTERVAL)throw new IOException("boss state");
        if(in.available()!=0)throw new IOException("trailing data");
        active=true;over=false;lastFrame=flightTime;wallFrame=-1;releaseInputs();
    }
    static PlaneWarsGame load(AppContext ctx) {
        PlaneWarsGame game=new PlaneWarsGame(ctx);
        if(ctx==null)return game;
        try {
            String str=ctx.saveGet(SAVE_KEY);if(str==null||str.isEmpty())return game;
            if(str.length()>400000||(str.length()&1)!=0)throw new IOException("size");
            byte[] bytes=new byte[str.length()/2];for(int i=0;i<bytes.length;i++) {int a=Character.digit(str.charAt(i*2),16),b=Character.digit(str.charAt(i*2+1),16);if(a<0||b<0)throw new IOException("hex");bytes[i]=(byte)(a*16+b);}
            game.restore(bytes);return game;
        } catch(Exception error) {ctx.toast("保留进度无法读取，可重新出击");return new PlaneWarsGame(ctx);}
    }
    boolean save() {
        if(ctx==null)return false;
        if(!active||over)return true;
        try {
            byte[] bytes=snapshot();StringBuilder str=new StringBuilder(bytes.length*2);char[] hex="0123456789abcdef".toCharArray();
            for(byte b:bytes){str.append(hex[(b&255)>>>4]);str.append(hex[b&15]);}
            String encoded=str.toString();ctx.savePut(SAVE_KEY,encoded);return encoded.equals(ctx.saveGet(SAVE_KEY));
        }catch(Exception error){return false;}
    }
    boolean clearSave() {
        if(ctx==null)return true;
        try {ctx.saveRemove(SAVE_KEY);String str=ctx.saveGet(SAVE_KEY);return str==null||str.isEmpty();}catch(Exception error){return false;}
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
        long nextFire, chargeUntil;
        int pattern, burstLeft;
        long burstAt;
        float aimX, aimY;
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
