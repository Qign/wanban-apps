package tv.wanban.apps.ironoutpost;

import java.util.Arrays;

/** One authored battlefield, three waves. No Android or rendering dependencies. */
final class DefenseEngine {
    static final int TITLE = 0, PLAY = 1, BREAK = 2, WON = 3, LOST = 4;
    static final int UP = 0, RIGHT = 1, DOWN = 2, LEFT = 3;
    static final int RUNNER = 0, HUNTER = 1, GUNNER = 2;
    static final int COLS = 25, ROWS = 13, TILE = 40, WIDTH = 1000, HEIGHT = 520;
    static final int CORE_COL = 12, CORE_ROW = 11, CORE_MAX = 8;
    static final float CORE_X = 500, CORE_Y = 460, PULSE_RADIUS = 180;
    static final int[] DX = {0, 1, 0, -1}, DY = {-1, 0, 1, 0};
    private static final int[] SPAWN_COLS = {3, 12, 21};
    static final int[] WAVE_COUNTS = {10, 13, 16};
    static final float[] SPAWN_GAPS = {4.0f, 3.8f, 3.4f};
    static final String[] WAVE_NAMES = {"试探进攻", "两翼压境", "守住最后一波"};
    static final String[] ENEMY_NAMES = {"突破车", "猎手", "炮车"};
    static final float PULSE_COOLDOWN = 18f;

    final byte[][] map = new byte[ROWS][COLS];
    final Enemy[] enemies = new Enemy[12];
    final Bullet[] bullets = new Bullet[96];
    final Spark[] sparks = new Spark[80];
    final int[] held = new int[4];
    final int[] coreField = new int[COLS * ROWS], playerField = new int[COLS * ROWS];
    private final int[] queue = new int[COLS * ROWS];
    int state = TITLE, wave, spawned, kills, deaths, score, coreHp = CORE_MAX, playerHp = 3;
    int supplies, coreHits, mapRevision, inputSequence, playerDir = UP, lastHitDir = UP;
    float px = CORE_X, py = 380, playerShield, respawn, fireCd, skillCd, pulseFx, flash;
    float waveTime, elapsed, spawnTimer, breakTimer, stateTime, coreShield, coreFlash;
    float supplyLeft, capture, overdrive, noticeLeft;
    boolean supplyAvailable, supplyResolved, paused;
    String notice = "";
    float pulseX, pulseY;
    private float pathTimer;
    private int nextId;

    static final class Enemy {
        boolean alive;
        int type, hp, dir, col, row, toCol, toRow, id;
        float x, y, fireCd, warn, stun, progress;
        boolean moving;
    }
    static final class Bullet {
        boolean alive, friendly, mortar;
        float x, y, vx, vy, life;
        int pierce, lastEnemy = -1;
    }
    static final class Spark {
        float x, y, vx, vy, life, maxLife;
        int color;
    }

    DefenseEngine() {
        for (int i = 0; i < enemies.length; i++) enemies[i] = new Enemy();
        for (int i = 0; i < bullets.length; i++) bullets[i] = new Bullet();
        for (int i = 0; i < sparks.length; i++) sparks[i] = new Spark();
        buildMap();
    }

    void reset() {
        state = PLAY; wave = spawned = kills = deaths = score = supplies = coreHits = 0;
        coreHp = CORE_MAX; playerHp = 3; px = CORE_X; py = 380; playerDir = UP;
        playerShield = 2; respawn = fireCd = skillCd = pulseFx = flash = 0;
        elapsed = stateTime = coreShield = coreFlash = overdrive = 0; nextId = 0;
        paused = false; releaseInputs();
        for (Enemy e : enemies) e.alive = false;
        for (Bullet b : bullets) b.alive = false;
        for (Spark s : sparks) s.life = 0;
        buildMap(); startWave();
    }

    private void buildMap() {
        for (byte[] row : map) Arrays.fill(row, (byte) 0);
        // Three open approach lanes and two transverse routes. Bricks change sight lines.
        for (int c : new int[]{5, 6, 7, 10, 11, 13, 14, 17, 18, 19}) map[3][c] = 1;
        for (int c : new int[]{6, 7, 8, 9, 15, 16, 17, 18}) map[7][c] = 1;
        for (int r : new int[]{4, 5}) { map[r][7] = 2; map[r][17] = 2; }
        map[9][10] = map[9][11] = map[9][13] = map[9][14] = 1;
        map[10][10] = map[10][14] = map[11][10] = map[11][14] = 1;
        mapRevision++; pathTimer = 0; rebuildFields();
    }

    void press(int dir) { if (state == PLAY && !paused && held[dir] == 0) held[dir] = ++inputSequence; }
    void release(int dir) { held[dir] = 0; }
    void releaseInputs() { Arrays.fill(held, 0); inputSequence = 0; }
    int heldDir() {
        int best = -1, order = 0;
        for (int d = 0; d < 4; d++) if (held[d] > order) { order = held[d]; best = d; }
        return best;
    }
    void confirm() {
        if (paused) return;
        if (state == TITLE) reset();
        else if (state == PLAY) pulse();
        else if ((state == WON || state == LOST) && stateTime > 0.75f) reset();
    }
    void setPaused(boolean value) { paused = value; releaseInputs(); }

    void tick(float dt) {
        if (paused || dt <= 0) return;
        dt = Math.min(dt, 0.05f);
        if (state == TITLE) return;
        stateTime += dt;
        pulseFx = Math.max(0, pulseFx - dt); flash = Math.max(0, flash - dt);
        coreFlash = Math.max(0, coreFlash - dt); noticeLeft = Math.max(0, noticeLeft - dt);
        updateSparks(dt);
        if (state == WON || state == LOST) return;
        if (state == BREAK) {
            breakTimer -= dt;
            if (breakTimer <= 0) { wave++; startWave(); }
            return;
        }
        elapsed += dt; waveTime += dt;
        skillCd = Math.max(0, skillCd - dt);
        coreShield = Math.max(0, coreShield - dt);
        playerShield = Math.max(0, playerShield - dt); overdrive = Math.max(0, overdrive - dt);
        pathTimer -= dt;
        if (pathTimer <= 0) { rebuildFields(); pathTimer = 0.25f; }
        updatePlayer(dt); updateSpawns(dt); updateEnemies(dt);
        if (state != PLAY) return;
        updateBullets(dt);
        if (state != PLAY) return;
        updateSupply(dt);
        if (spawned == WAVE_COUNTS[wave] && aliveEnemies() == 0 && !hasMortar()) finishWave();
    }

    private void startWave() {
        state = PLAY; stateTime = waveTime = spawned = 0; spawnTimer = 2.5f;
        supplyAvailable = supplyResolved = false; capture = supplyLeft = 0;
        say("第 " + (wave + 1) + " 波 · " + WAVE_NAMES[wave], 3);
    }
    private void finishWave() {
        for (Bullet b : bullets) b.alive = false;
        supplyAvailable = false; capture = 0;
        score += 300 + coreHp * 40; releaseInputs();
        if (wave == 2) { state = WON; stateTime = 0; return; }
        state = BREAK; stateTime = 0; breakTimer = 7;
        playerHp = 3; respawn = 0; playerShield = 2; px = CORE_X; py = 380; playerDir = UP;
        skillCd = Math.max(0, skillCd - 7);
        say("防线守住了 · 战车已修复", 5);
    }
    void say(String text, float duration) { notice = text; noticeLeft = duration; }

    private void updatePlayer(float dt) {
        if (playerHp <= 0) {
            respawn -= dt;
            if (respawn <= 0) {
                px = CORE_X; py = 380; playerHp = 3; playerShield = 2.5f; playerDir = UP;
                say("战车返场 · 短暂无敌", 2);
            }
            return;
        }
        int dir = heldDir();
        if (dir >= 0) {
            playerDir = dir;
            float amount = 200 * dt, nx = px + DX[dir] * amount, ny = py + DY[dir] * amount;
            if (canStand(nx, ny, 13)) { px = nx; py = ny; }
            else {
                // Small corner assistance, never a quarter-second grid commitment.
                float axis = DX[dir] == 0 ? px : py;
                float center = ((int) (axis / TILE)) * TILE + 20;
                float nudge = Math.max(-amount, Math.min(amount, center - axis));
                float ax = DX[dir] == 0 ? px + nudge : px;
                float ay = DY[dir] == 0 ? py + nudge : py;
                if (Math.abs(center - axis) <= 9 && canStand(ax, ay, 13)
                        && canStand(ax + DX[dir] * amount, ay + DY[dir] * amount, 13)) {
                    px = ax + DX[dir] * amount; py = ay + DY[dir] * amount;
                }
            }
        }
        fireCd -= dt;
        if (fireCd <= 0) {
            shoot(px, py, playerDir, true, overdrive > 0);
            fireCd = overdrive > 0 ? 0.16f : 0.30f;
        }
    }

    boolean canStand(float x, float y, float radius) {
        if (x < radius || y < radius || x >= WIDTH - radius || y >= HEIGHT - radius) return false;
        if (Math.abs(x - CORE_X) < radius + 21 && Math.abs(y - CORE_Y) < radius + 21) return false;
        for (int r = (int) ((y - radius) / TILE); r <= (int) ((y + radius) / TILE); r++)
            for (int c = (int) ((x - radius) / TILE); c <= (int) ((x + radius) / TILE); c++)
                if (map[r][c] != 0) return false;
        return true;
    }

    private void updateSpawns(float dt) {
        if (spawned >= WAVE_COUNTS[wave]) return;
        spawnTimer -= dt;
        if (spawnTimer > 0) return;
        int type = typeFor(wave, spawned), lane = (spawned * 2 + wave) % 3;
        if (spawn(type, lane)) { spawned++; spawnTimer = SPAWN_GAPS[wave]; }
        else spawnTimer = 0.5f;
    }
    static int typeFor(int wave, int index) {
        if (wave == 0) return index < 3 ? RUNNER : (index == 5 || index == 9 ? GUNNER : index % 3 == 1 ? HUNTER : RUNNER);
        if (index % 4 == 2) return GUNNER;
        return index % 3 == 1 ? HUNTER : RUNNER;
    }
    boolean spawn(int type, int lane) {
        int c = SPAWN_COLS[lane]; float x = c * TILE + 20;
        for (Enemy e : enemies) if (e.alive && Math.abs(e.x - x) < 30 && e.y < 65) return false;
        for (Enemy e : enemies) if (!e.alive) {
            e.alive = true; e.type = type; e.hp = type == GUNNER ? 3 : type == HUNTER ? 2 : 1;
            e.col = e.toCol = c; e.row = e.toRow = 0; e.x = x; e.y = 20; e.dir = DOWN;
            e.id = nextId++; e.moving = false; e.progress = e.warn = e.stun = 0; e.fireCd = 2;
            return true;
        }
        return false;
    }
    int aliveEnemies() { int n = 0; for (Enemy e : enemies) if (e.alive) n++; return n; }
    private boolean hasMortar() { for (Bullet b : bullets) if (b.alive && b.mortar) return true; return false; }

    private void rebuildFields() {
        distanceField(coreField, CORE_COL, CORE_ROW);
        distanceField(playerField, Math.max(0, Math.min(COLS - 1, (int) px / TILE)),
                Math.max(0, Math.min(ROWS - 1, (int) py / TILE)));
    }
    private void distanceField(int[] field, int c, int r) {
        Arrays.fill(field, 9999); int head = 0, tail = 0;
        int start = r * COLS + c; field[start] = 0; queue[tail++] = start;
        while (head < tail) {
            int n = queue[head++], nc = n % COLS, nr = n / COLS;
            for (int d = 0; d < 4; d++) {
                int x = nc + DX[d], y = nr + DY[d];
                if (x < 0 || y < 0 || x >= COLS || y >= ROWS || map[y][x] != 0) continue;
                int k = y * COLS + x; if (field[k] != 9999) continue;
                field[k] = field[n] + 1; queue[tail++] = k;
            }
        }
    }
    private int pathDir(Enemy e, int[] field) {
        int best = -1, value = field[e.row * COLS + e.col];
        for (int i = 0; i < 4; i++) {
            int preferred = e.type == HUNTER ? e.id : DOWN;
            int d = (i + preferred) & 3, c = e.col + DX[d], r = e.row + DY[d];
            if (c < 0 || r < 0 || c >= COLS || r >= ROWS || map[r][c] != 0) continue;
            int n = field[r * COLS + c];
            if (n < value) { value = n; best = d; }
        }
        return best;
    }
    private void updateEnemies(float dt) {
        for (Enemy e : enemies) {
            if (!e.alive) continue;
            if (e.stun > 0) { e.stun -= dt; continue; }
            e.fireCd -= dt;
            if (e.type == GUNNER && !e.moving && e.row >= 3) {
                e.dir = DOWN;
                if (e.warn > 0) {
                    e.warn -= dt;
                    if (e.warn <= 0) { launchMortar(e); e.fireCd = 5; }
                } else if (e.fireCd <= 0) {
                    e.warn = 3.0f; say("炮车锁定核心 · 击毁可打断", 2.5f);
                }
                continue;
            }
            float targetX = e.type == HUNTER && playerHp > 0 ? px : CORE_X;
            float targetY = e.type == HUNTER && playerHp > 0 ? py : CORE_Y;
            int aim = alignedDir(e.x, e.y, targetX, targetY);
            boolean hunting = e.type == HUNTER && playerHp > 0 && distance(e.x, e.y, px, py) < 160 && aim >= 0;
            if (!e.moving && !hunting) {
                int d = pathDir(e, e.type == HUNTER && playerHp > 0 ? playerField : coreField);
                if (d >= 0) {
                    e.dir = d; e.toCol = e.col + DX[d]; e.toRow = e.row + DY[d];
                    e.moving = true; e.progress = 0;
                }
            }
            if (e.moving) {
                float speed = e.type == HUNTER ? 91 : e.type == RUNNER ? 55 + wave * 4 : 43;
                e.progress = Math.min(1, e.progress + speed * dt / TILE);
                e.x = (e.col + (e.toCol - e.col) * e.progress) * TILE + 20;
                e.y = (e.row + (e.toRow - e.row) * e.progress) * TILE + 20;
                if (e.progress >= 1) { e.col = e.toCol; e.row = e.toRow; e.moving = false; }
            } else if (hunting) e.dir = aim;
            if (distance(e.x, e.y, CORE_X, CORE_Y) < 36) {
                e.alive = false; burst(e.x, e.y, 0xFFFFAD66, 14); damageCore(e.x, e.y);
                if (state != PLAY) return;
                continue;
            }
            if (e.type == HUNTER && aim >= 0 && e.fireCd <= 0) {
                shoot(e.x, e.y, aim, false, false); e.fireCd = 1.9f;
            }
        }
    }
    private static int alignedDir(float x, float y, float tx, float ty) {
        if (Math.abs(tx - x) < 20) return ty > y ? DOWN : UP;
        if (Math.abs(ty - y) < 20) return tx > x ? RIGHT : LEFT;
        return -1;
    }
    static float distance(float x, float y, float tx, float ty) {
        float dx = x - tx, dy = y - ty; return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private Bullet obtainBullet() { for (Bullet b : bullets) if (!b.alive) return b; return null; }
    private void shoot(float x, float y, int dir, boolean friendly, boolean powered) {
        Bullet b = obtainBullet(); if (b == null) return;
        b.alive = true; b.friendly = friendly; b.mortar = false; b.pierce = powered ? 1 : 0; b.lastEnemy = -1;
        b.x = x + DX[dir] * 23; b.y = y + DY[dir] * 23;
        float speed = friendly ? 650 : 235;
        b.vx = DX[dir] * speed; b.vy = DY[dir] * speed; b.life = 5;
    }
    private void launchMortar(Enemy e) {
        Bullet b = obtainBullet(); if (b == null) return;
        b.alive = true; b.friendly = false; b.mortar = true; b.pierce = 0; b.lastEnemy = -1;
        b.x = e.x; b.y = e.y; b.vx = (CORE_X - e.x) / 2; b.vy = (CORE_Y - e.y) / 2; b.life = 2;
    }
    private void updateBullets(float dt) {
        for (Bullet b : bullets) {
            if (!b.alive) continue;
            b.life -= dt;
            if (b.mortar) {
                b.x += b.vx * dt; b.y += b.vy * dt;
                if (b.life <= 0) { b.alive = false; burst(CORE_X, CORE_Y, 0xFFFFAD66, 18); damageCore(b.x, b.y - 1); }
                if (state != PLAY) return;
                continue;
            }
            if (b.life <= 0) { b.alive = false; continue; }
            int steps = Math.max(1, (int) Math.ceil(Math.max(Math.abs(b.vx), Math.abs(b.vy)) * dt / 7));
            for (int step = 0; step < steps && b.alive; step++) {
                b.x += b.vx * dt / steps; b.y += b.vy * dt / steps;
                if (b.x < 0 || b.y < 0 || b.x >= WIDTH || b.y >= HEIGHT) { b.alive = false; break; }
                int c = (int) b.x / TILE, r = (int) b.y / TILE;
                if (map[r][c] != 0) {
                    if (map[r][c] == 1) { map[r][c] = 0; mapRevision++; pathTimer = 0; }
                    burst(b.x, b.y, 0xFFD6B88A, 5); b.alive = false; break;
                }
                if (!b.friendly && Math.abs(b.x - CORE_X) < 24 && Math.abs(b.y - CORE_Y) < 24) {
                    b.alive = false; damageCore(b.x - b.vx * 0.1f, b.y - b.vy * 0.1f);
                    if (state != PLAY) return;
                } else if (!b.friendly && playerHp > 0 && Math.abs(b.x - px) < 15 && Math.abs(b.y - py) < 15) {
                    b.alive = false; damagePlayer();
                } else if (b.friendly) {
                    for (Enemy e : enemies) if (e.alive && e.id != b.lastEnemy && Math.abs(b.x - e.x) < 18 && Math.abs(b.y - e.y) < 18) {
                        hitEnemy(e, 1); b.lastEnemy = e.id;
                        if (b.pierce-- <= 0) b.alive = false;
                        break;
                    }
                }
                if (!b.alive) break;
                for (Bullet other : bullets) if (other != b && other.alive && !other.mortar && other.friendly != b.friendly
                        && Math.abs(other.x - b.x) < 8 && Math.abs(other.y - b.y) < 8) {
                    b.alive = other.alive = false; burst(b.x, b.y, 0xFFFFE3A6, 3); break;
                }
            }
        }
    }
    void hitEnemy(Enemy e, int damage) {
        e.hp -= damage; burst(e.x, e.y, 0xFFFFB56C, e.hp <= 0 ? 14 : 4);
        if (e.hp <= 0) { e.alive = false; e.warn = 0; kills++; score += e.type == GUNNER ? 180 : 100; skillCd = Math.max(0, skillCd - 0.8f); }
    }
    void damagePlayer() {
        if (playerHp <= 0 || playerShield > 0 || state != PLAY) return;
        playerHp--; playerShield = 1.3f; flash = 0.25f;
        burst(px, py, 0xFF70DED5, 12);
        if (playerHp <= 0) {
            deaths++; respawn = 1.6f; score = Math.max(0, score - 150);
            overdrive = 0; releaseInputs();
            coreShield = 0; damageCore(px, py);
            if (state == PLAY) say("战车损毁 · 核心损失 1 格耐久", 2.5f);
        }
    }
    void damageCore(float fromX, float fromY) {
        if (state != PLAY || coreShield > 0) return;
        coreHp = Math.max(0, coreHp - 1); coreHits++; coreShield = 0.7f; coreFlash = 0.6f;
        float dx = fromX - CORE_X, dy = fromY - CORE_Y;
        lastHitDir = Math.abs(dx) > Math.abs(dy) ? (dx > 0 ? RIGHT : LEFT) : (dy > 0 ? DOWN : UP);
        if (coreHp <= 0) { state = LOST; stateTime = 0; releaseInputs(); say("核心失守", 5); }
        else say("核心受击 · 立刻回防", 2.3f);
    }

    boolean pulse() {
        if (state != PLAY || paused || playerHp <= 0) return false;
        if (skillCd > 0) { say("震荡充能中 · " + (int) Math.ceil(skillCd) + " 秒", 1.4f); return false; }
        skillCd = PULSE_COOLDOWN; pulseFx = 0.5f; pulseX = px; pulseY = py;
        int cleared = 0;
        for (Bullet b : bullets) if (b.alive && !b.friendly && distance(px, py, b.x, b.y) <= PULSE_RADIUS) { b.alive = false; cleared++; }
        for (Enemy e : enemies) if (e.alive && distance(px, py, e.x, e.y) <= PULSE_RADIUS) {
            e.warn = 0; e.fireCd = Math.max(e.fireCd, 2.5f); e.stun = 1.4f; hitEnemy(e, 1);
        }
        playerShield = Math.max(playerShield, 0.65f);
        say(cleared > 0 ? "震荡清弹 · 防线解围" : "震荡释放 · 近敌受创并眩晕", 2);
        return true;
    }

    float supplyX() { return wave == 1 ? 860 : 140; }
    float supplyY() { return 260; }
    boolean repairSupply() { return wave == 1; }
    private void updateSupply(float dt) {
        if (!supplyResolved && !supplyAvailable && waveTime >= 7) {
            supplyAvailable = true; supplyLeft = 30; capture = 0;
            say(repairSupply() ? "右翼维修站开放 · 抢占修复核心" : "左翼军械站开放 · 抢占强化火力", 3);
        }
        if (!supplyAvailable) return;
        supplyLeft -= dt;
        if (supplyLeft <= 0) { supplyAvailable = false; supplyResolved = true; capture = 0; say("补给已撤离 · 继续守住防线", 2); return; }
        boolean inside = playerHp > 0 && distance(px, py, supplyX(), supplyY()) < 38;
        boolean contested = false;
        for (Enemy e : enemies) if (e.alive && distance(e.x, e.y, supplyX(), supplyY()) < 58) contested = true;
        if (inside && !contested) capture += dt / 1.8f;
        else if (!inside) capture = Math.max(0, capture - dt * 0.5f);
        if (capture >= 1) {
            supplyAvailable = false; supplyResolved = true; supplies++; score += 250;
            if (repairSupply()) { coreHp = Math.min(CORE_MAX, coreHp + 3); playerHp = 3; say("维修完成 · 核心 +3，战车修复", 3); }
            else { overdrive = 20; fireCd = 0; say("贯穿速射 · 火力强化 20 秒", 3); }
            burst(supplyX(), supplyY(), 0xFF74E4BD, 20);
        }
    }

    private void burst(float x, float y, int color, int count) {
        int n = 0;
        for (Spark s : sparks) if (s.life <= 0) {
            float a = n * 2.39996f, speed = 28 + n % 5 * 18;
            s.x = x; s.y = y; s.vx = (float) Math.cos(a) * speed; s.vy = (float) Math.sin(a) * speed;
            s.life = s.maxLife = 0.25f + n % 4 * 0.08f; s.color = color; if (++n >= count) break;
        }
    }
    private void updateSparks(float dt) {
        for (Spark s : sparks) if (s.life > 0) { s.life -= dt; s.x += s.vx * dt; s.y += s.vy * dt; }
    }
}
