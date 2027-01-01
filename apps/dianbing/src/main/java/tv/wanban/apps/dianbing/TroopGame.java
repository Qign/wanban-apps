package tv.wanban.apps.dianbing;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/** One controllable army and one temporary, autonomous rescue party. No SDK dependency. */
public final class TroopGame {
    public static final int PLUS = 0, MINUS = 1, RESCUED = 2;
    public static final class Enemy {
        public int count, lane;
        public float x, speed = GameConfig.ENEMY_SPEED;
        public boolean alive, resolved, gate;
    }
    public static final class Rescue {
        public int count, lane;
        public float x, speed = GameConfig.ENEMY_SPEED;
        public boolean alive, reserved;
    }
    public static final class FloatText {
        public float x, y, life;
        public int kind, value;
    }
    public static final class Arrow {
        public int lane, loss;
        public float x, speed = GameConfig.ENEMY_SPEED;
        public boolean alive, resolved;
    }
    public final Enemy[] enemies = new Enemy[GameConfig.MAX_ENEMIES];
    public final Rescue[] rescues = new Rescue[GameConfig.MAX_RESCUES];
    public final FloatText[] texts = new FloatText[GameConfig.MAX_TEXTS];
    public final Arrow[] arrows = new Arrow[GameConfig.MAX_ARROWS];
    public int mainCount, lane, partyCount, rescued, kills, sorties, best;
    public int breakoutCount, arrowHits, arrowLoss;
    public float mainY, elapsed, partyX, partyY, missionAge;
    public boolean started, over, escaped, partyActive, partyPickedUp;
    public String mainText = "", timeText = "", scoreText = "", bestText = "";
    public String statusText = "", hintText = "", resultText = "", partyText = "";
    public String stageText = "", bannerText = "";
    public float bannerUntil;
    private Rescue missionTarget;
    private float partyReturnX, partyReturnY, messageUntil, hudAt;
    private String message = "";
    private int openingStep, nextGroup;
    private int arrowStep, chaseWave;
    private float nextChase;
    private boolean gateSpawned, returning;

    public TroopGame() {
        for (int i = 0; i < enemies.length; i++) enemies[i] = new Enemy();
        for (int i = 0; i < rescues.length; i++) rescues[i] = new Rescue();
        for (int i = 0; i < texts.length; i++) texts[i] = new FloatText();
        for (int i = 0; i < arrows.length; i++) arrows[i] = new Arrow();
    }
    public void reset(int savedBest) {
        mainCount = 1; lane = 2; mainY = GameConfig.LANE_Y[lane];
        partyCount = rescued = kills = sorties = 0;
        breakoutCount = arrowHits = arrowLoss = arrowStep = chaseWave = 0; nextChase = 90.5f;
        bannerUntil = 0f; bannerText = "";
        elapsed = missionAge = hudAt = 0f;
        partyX = partyY = partyReturnX = partyReturnY = 0f;
        started = over = escaped = partyActive = partyPickedUp = returning = false;
        gateSpawned = false; openingStep = nextGroup = 0;
        best = savedBest; missionTarget = null; message = ""; messageUntil = 0f;
        for (Enemy e : enemies) e.alive = false;
        for (Rescue r : rescues) r.alive = r.reserved = false;
        for (FloatText t : texts) t.life = 0f;
        for (Arrow a : arrows) a.alive = false;
        refreshHud();
    }
    public void confirm() {
        if (over) { reset(best); started = true; refreshHud(); }
        else if (!started) { started = true; refreshHud(); }
        else dispatch();
    }
    public void shift(int dir) {
        if (!started || over) return;
        lane = Math.max(0, Math.min(GameConfig.LANES - 1, lane + dir));
        hudAt = 0f;
    }
    public int total() { return mainCount + partyCount; }
    public int dispatchCost() { return Math.min(12, Math.max(3, (mainCount + 2) / 3)); }
    public int score() {
        return (int) Math.min(Integer.MAX_VALUE, rescued * 10L + kills * 15L + (long) elapsed * 2L
                + (escaped ? breakoutCount * 10L + 300L : 0L));
    }
    public int pursuitLevel() { return elapsed < 90f ? 0 : Math.min(3, 1 + (int) ((elapsed - 90f) / 60f)); }
    public float spawnSpeed() { return pursuitLevel() == 0 ? 280f : 280f + pursuitLevel() * 20f; }
    public float waveInterval() { return pursuitLevel() <= 1 ? 5f : pursuitLevel() == 2 ? 4.2f : 3.6f; }
    public String stageName() { return elapsed < 30f ? "收拢散兵" : elapsed < 90f ? "带队突围" : "追击 " + pursuitLevel() + " 阶"; }
    public static int arrowDamage(int count) { return count <= 0 ? 0 : (count + 3) / 4; }
    public float arrowEta(Arrow arrow) { return Math.max(0f, (arrow.x - GameConfig.SQUAD_X) / arrow.speed); }
    public static String clock(float seconds) {
        int time = Math.max(0, (int) seconds);
        return time / 60 + ":" + (time % 60 < 10 ? "0" : "") + time % 60;
    }
    /** Preview and resolution deliberately use exactly the same integer rules. */
    public int collisionAfter(int own, int enemy) {
        if (own > enemy) return Math.min(GameConfig.TOTAL_CAP - partyCount,
                own + Math.min(enemy, (own - enemy + 1) / 2) - (enemy + 9) / 10);
        if (own < enemy) return Math.max(0, own - Math.min(own, (enemy - own + 1) / 2) - (own + 9) / 10);
        return Math.max(0, own - (own * 15 + 99) / 100);
    }
    public Rescue dispatchTarget() {
        if (partyActive || mainCount <= dispatchCost() || !started || over) return null;
        Rescue bestTarget = null;
        float bestPriority = Float.MAX_VALUE;
        for (Rescue r : rescues) {
            if (!r.alive || r.reserved || r.lane == lane || r.x < 650f || r.x > 1180f) continue;
            float priority = Math.abs(r.lane - lane) * 1600f + r.x;
            if (priority < bestPriority) { bestPriority = priority; bestTarget = r; }
        }
        return bestTarget;
    }
    public boolean dispatch() {
        if (!started || over) return false;
        if (partyActive) { say("援队执行中，稍后自动归队"); return false; }
        if (mainCount <= dispatchCost()) { say("至少 4 人才能派兵，先收拢散兵"); return false; }
        Rescue target = dispatchTarget();
        if (target == null) { say("侧路散兵进入金框后，可按 OK 派兵"); return false; }
        partyCount = dispatchCost(); mainCount -= partyCount;
        partyActive = true; partyPickedUp = returning = false;
        partyX = GameConfig.SQUAD_X; partyY = mainY; missionAge = 0f;
        missionTarget = target; target.reserved = true; sorties++;
        messageUntil = 0f; hudAt = 0f; refreshHud();
        return true;
    }
    public void update(float dt) {
        if (!started || over || dt <= 0f) return;
        dt = Math.min(dt, .05f);
        int previousLevel = pursuitLevel();
        elapsed += dt;
        mainY = approach(mainY, GameConfig.LANE_Y[lane], GameConfig.MOVE_SPEED * dt);
        spawnTimeline();
        for (Rescue r : rescues) if (r.alive) r.x -= r.speed * dt;
        updateParty(dt);
        // A detachment travels on a safe side route. Only the visible main army fights.
        for (Enemy e : enemies) {
            if (!e.alive) continue;
            float previous = e.x;
            e.x -= e.speed * dt;
            if (!e.resolved && mainCount > 0 && Math.abs(mainY - GameConfig.LANE_Y[e.lane]) < 30f
                    && previous >= 370f && e.x <= 430f) {
                e.resolved = true;
                int before = mainCount;
                mainCount = collisionAfter(before, e.count);
                if (before > e.count) { kills++; e.alive = false; }
                floatText(GameConfig.SQUAD_X, mainY - 70f, mainCount >= before ? PLUS : MINUS,
                        Math.abs(mainCount - before));
                hudAt = 0f;
            }
            if (e.x < 240f) e.alive = false;
        }
        for (Arrow a : arrows) {
            if (!a.alive) continue;
            float previous = a.x; a.x -= a.speed * dt;
            if (!a.resolved && previous >= GameConfig.SQUAD_X && a.x <= GameConfig.SQUAD_X) {
                a.resolved = true;
                // Each row owns a full lane cell, including the space between lane centres.
                int physicalLane = Math.max(0, Math.min(4, Math.round((mainY - 140f) / 110f)));
                if (mainCount > 0 && physicalLane == a.lane) {
                    a.loss = arrowDamage(mainCount); mainCount -= a.loss;
                    arrowHits++; arrowLoss += a.loss;
                    floatText(GameConfig.SQUAD_X, mainY - 70f, MINUS, a.loss); hudAt = 0f;
                }
            }
            if (a.x < 240f) a.alive = false;
        }
        for (Rescue r : rescues) {
            if (!r.alive || r.reserved) continue;
            if (mainCount > 0 && r.x >= 365f && r.x <= 435f
                    && Math.abs(mainY - GameConfig.LANE_Y[r.lane]) < 30f) {
                int add = Math.min(r.count, GameConfig.TOTAL_CAP - total());
                mainCount += add; rescued += r.count; r.alive = false;
                floatText(GameConfig.SQUAD_X, mainY - 70f, add == r.count ? PLUS : RESCUED,
                        add == r.count ? add : r.count); hudAt = 0f;
            } else if (r.x < 240f) r.alive = false;
        }
        for (FloatText t : texts) if (t.life > 0f) t.life -= dt;
        if (total() <= 0) finish();
        else if (!escaped && elapsed >= GameConfig.ROUND_SECONDS) {
            escaped = true; breakoutCount = total();
            bannerText = "突围成功 · 进入追击战"; bannerUntil = elapsed + 3.2f;
            say("90 秒突围奖励已入账！继续换道，挑战生存纪录");
        } else if (escaped && pursuitLevel() > previousLevel) {
            bannerText = stageName() + (pursuitLevel() == 3 ? " · 强度封顶" : " · 追兵加紧");
            bannerUntil = elapsed + 2.5f;
        }
        if (score() > best) best = score();
        hudAt -= dt;
        if (hudAt <= 0f) { refreshHud(); hudAt = .1f; }
    }
    private void updateParty(float dt) {
        if (!partyActive) return;
        missionAge += dt;
        if (!partyPickedUp && missionTarget != null) {
            partyY = approach(partyY, GameConfig.LANE_Y[missionTarget.lane], GameConfig.MOVE_SPEED * dt);
            partyX = approach(partyX, missionTarget.x, GameConfig.PARTY_SPEED * dt);
            if (Math.abs(partyX - missionTarget.x) <= 25f
                    && Math.abs(partyY - GameConfig.LANE_Y[missionTarget.lane]) <= 20f) {
                int add = Math.min(missionTarget.count, GameConfig.TOTAL_CAP - total());
                partyCount += add; rescued += missionTarget.count; partyPickedUp = true;
                int saved = missionTarget.count;
                missionTarget.alive = missionTarget.reserved = false; missionTarget = null;
                floatText(partyX, partyY - 70f, add == saved ? PLUS : RESCUED,
                        add == saved ? add : saved); hudAt = 0f;
            }
        }
        if (missionAge >= GameConfig.MISSION_SECONDS - GameConfig.RETURN_SECONDS) {
            if (!returning) { returning = true; partyReturnX = partyX; partyReturnY = partyY; }
            float a = Math.min(1f, (missionAge - (GameConfig.MISSION_SECONDS - GameConfig.RETURN_SECONDS))
                    / GameConfig.RETURN_SECONDS);
            partyX = partyReturnX + (GameConfig.SQUAD_X - partyReturnX) * a;
            partyY = partyReturnY + (mainY - partyReturnY) * a;
            if (a >= .999f) returnParty();
        }
    }
    private void returnParty() {
        if (!partyActive) return;
        mainCount += partyCount;
        if (missionTarget != null) missionTarget.reserved = false;
        partyCount = 0; partyActive = false; missionTarget = null;
        partyPickedUp = returning = false;
        say("援队归队，兵力已合并"); hudAt = 0f;
    }
    private void finish() {
        over = true;
        if (score() > best) best = score();
        resultText = "救援 " + rescued + " 人   派遣 " + sorties + " 次   击溃 " + kills + " 队";
        refreshHud();
    }
    private void spawnTimeline() {
        // Fixed openings make the experiment easy to replay and compare.
        if (openingStep == 0 && elapsed >= .5f) { spawnRescue(2, 4); openingStep++; }
        if (openingStep == 1 && elapsed >= 3.5f) { spawnRescue(2, 4); openingStep++; }
        if (openingStep == 2 && elapsed >= 7f) { spawnRescue(0, 7); spawnRescue(4, 7); openingStep++; }
        if (openingStep == 3 && elapsed >= 7.6f) { spawnEnemy(2, 8, false); openingStep++; }
        if (openingStep == 4 && elapsed >= 9f) { spawnEnemy(1, 5, false); spawnEnemy(3, 5, false); openingStep++; }
        if (nextGroup < 8 && elapsed >= 14f + nextGroup * 8f) {
            int group = nextGroup++;
            int top = group % 2 == 0 ? 0 : 1;
            int bottom = group % 2 == 0 ? 4 : 3;
            spawnRescue(top, 5 + group % 4); spawnRescue(bottom, 7 + group % 3);
            spawnEnemy(2, 10 + group * 3, false);
            spawnEnemy(group % 2 == 0 ? 3 : 0, 6 + group * 2, false);
        }
        if (!gateSpawned && elapsed >= 82f) {
            gateSpawned = true;
            for (int i = 0; i < GameConfig.LANES; i++) if (i != 2) spawnEnemy(i, 12 + ((i + 2) % 5) * 6, true);
            spawnRescue(2, 4);
            say("突破合围！找到空当，90 秒后进入追击战");
        }
        if (arrowStep < GameConfig.ARROW_TIMES.length && elapsed >= GameConfig.ARROW_TIMES[arrowStep]) {
            int danger = GameConfig.ARROW_LANES[arrowStep++];
            spawnArrow(danger); spawnRescue((danger + 1) % 5, 6);
            if (arrowStep == 1) say("箭雨扣主队 25%！可换道躲开，也可派兵减少损失");
        }
        if (elapsed >= nextChase) {
            spawnChase();
            nextChase = elapsed + waveInterval() + (chaseWave % 6 == 0 ? 2f : 0f);
        }
    }
    private void spawnChase() {
        int wave = chaseWave++, pattern = wave % 6;
        int safe = (wave * 2 + wave / 6) % 5;
        if (pattern != 5) {
            // Authored rows always leave the safe lane empty; no player-tracking spawns.
            for (int offset = 1; offset <= 4; offset++) {
                int cell = (safe + offset) % 5;
                if ((pattern == 0 && offset == 3) || (pattern == 1 && offset == 4) || (pattern == 3 && offset == 2)) continue;
                if ((pattern == 1 && (offset == 1 || offset == 3)) || (pattern != 1 && offset == 2)) spawnArrow(cell);
                else spawnEnemy(cell, 43 + pursuitLevel() * 6 + offset % 3, false);
            }
        }
        // Two consecutive pressure rows have no rescue targets. A four-second party
        // cannot hide the army through the whole sequence; its main army must move.
        if (pattern < 3 || pattern == 5) spawnRescue(safe, pursuitLevel() == 1 ? 3 : 2);
        // Bigger optional rewards sit on a threatened lane, ahead of the danger row.
        if (pattern == 0 || pattern == 2 || pattern == 5)
            spawnRescue((safe + 2) % 5, pattern == 5 ? 5 : 6, GameConfig.SPAWN_X - 180f);
        if (pattern == 5) say("甩开一波追兵，抓紧收拢散兵");
    }
    private void spawnArrow(int arrowLane) {
        for (Arrow a : arrows) if (!a.alive) {
            a.alive = true; a.resolved = false; a.loss = 0;
            a.lane = arrowLane; a.x = GameConfig.SPAWN_X; a.speed = spawnSpeed(); return;
        }
    }
    private void spawnRescue(int rescueLane, int count) {
        spawnRescue(rescueLane, count, GameConfig.SPAWN_X);
    }
    private void spawnRescue(int rescueLane, int count, float x) {
        for (Rescue r : rescues) if (!r.alive && !r.reserved) {
            r.alive = true; r.reserved = false; r.lane = rescueLane;
            r.count = count; r.x = x; r.speed = spawnSpeed(); return;
        }
    }
    private void spawnEnemy(int enemyLane, int count, boolean gate) {
        for (Enemy e : enemies) if (!e.alive) {
            e.alive = true; e.resolved = false; e.gate = gate;
            e.lane = enemyLane; e.count = count; e.x = GameConfig.SPAWN_X; e.speed = spawnSpeed(); return;
        }
    }
    public void say(String text) { message = text; messageUntil = elapsed + 1.8f; hudAt = 0f; }
    /** Host save service stores a compact, versioned snapshot; no wall-clock timers. */
    public String snapshot() {
        if (!started || over || total() <= 0) return null;
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(0x44423135);
            out.writeInt(mainCount); out.writeInt(lane); out.writeFloat(mainY); out.writeFloat(elapsed);
            out.writeInt(partyCount); out.writeInt(rescued); out.writeInt(kills); out.writeInt(sorties);
            out.writeBoolean(partyActive); out.writeBoolean(partyPickedUp); out.writeBoolean(returning);
            out.writeFloat(partyX); out.writeFloat(partyY); out.writeFloat(missionAge);
            out.writeFloat(partyReturnX); out.writeFloat(partyReturnY);
            out.writeInt(openingStep); out.writeInt(nextGroup); out.writeBoolean(gateSpawned);
            out.writeInt(arrowStep); out.writeInt(chaseWave); out.writeFloat(nextChase);
            out.writeBoolean(escaped); out.writeInt(breakoutCount); out.writeInt(arrowHits); out.writeInt(arrowLoss);
            int target = -1;
            for (int i = 0; i < rescues.length; i++) if (rescues[i] == missionTarget) target = i;
            out.writeInt(target);
            for (Enemy e : enemies) {
                out.writeBoolean(e.alive);
                if (e.alive) { out.writeInt(e.count); out.writeInt(e.lane); out.writeFloat(e.x);
                    out.writeBoolean(e.resolved); out.writeBoolean(e.gate); out.writeFloat(e.speed); }
            }
            for (Rescue r : rescues) {
                out.writeBoolean(r.alive);
                if (r.alive) { out.writeInt(r.count); out.writeInt(r.lane); out.writeFloat(r.x); out.writeBoolean(r.reserved); out.writeFloat(r.speed); }
            }
            for (Arrow a : arrows) {
                out.writeBoolean(a.alive);
                if (a.alive) { out.writeInt(a.lane); out.writeFloat(a.x); out.writeFloat(a.speed); out.writeBoolean(a.resolved); out.writeInt(a.loss); }
            }
            out.flush();
            StringBuilder hex = new StringBuilder(bytes.size() * 2);
            for (byte b : bytes.toByteArray()) { hex.append(Character.forDigit((b & 255) >> 4, 16)); hex.append(Character.forDigit(b & 15, 16)); }
            return hex.toString();
        } catch (IOException impossible) { return null; }
    }
    public static TroopGame restore(String saved, int best) {
        if (saved == null || saved.length() > 16000 || saved.length() % 2 != 0) return null;
        try {
            byte[] bytes = new byte[saved.length() / 2];
            for (int i = 0; i < bytes.length; i++) {
                int a = Character.digit(saved.charAt(i * 2), 16), b = Character.digit(saved.charAt(i * 2 + 1), 16);
                if (a < 0 || b < 0) return null;
                bytes[i] = (byte) ((a << 4) | b);
            }
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes));
            int schema = in.readInt();
            if (schema != 0x44423134 && schema != 0x44423135) return null;
            boolean legacy = schema == 0x44423134;
            TroopGame g = new TroopGame(); g.reset(best);
            g.mainCount = in.readInt(); g.lane = in.readInt(); g.mainY = in.readFloat(); g.elapsed = in.readFloat();
            g.partyCount = in.readInt(); g.rescued = in.readInt(); g.kills = in.readInt(); g.sorties = in.readInt();
            g.partyActive = in.readBoolean(); g.partyPickedUp = in.readBoolean(); g.returning = in.readBoolean();
            g.partyX = in.readFloat(); g.partyY = in.readFloat(); g.missionAge = in.readFloat();
            g.partyReturnX = in.readFloat(); g.partyReturnY = in.readFloat();
            g.openingStep = in.readInt(); g.nextGroup = in.readInt(); g.gateSpawned = in.readBoolean();
            if (!legacy) {
                g.arrowStep = in.readInt(); g.chaseWave = in.readInt(); g.nextChase = in.readFloat();
                g.escaped = in.readBoolean(); g.breakoutCount = in.readInt(); g.arrowHits = in.readInt(); g.arrowLoss = in.readInt();
            } else {
                // Keep existing 0.1.4 rounds; skip old teaching events instead of spawning a backlog.
                while (g.arrowStep < GameConfig.ARROW_TIMES.length && g.elapsed >= GameConfig.ARROW_TIMES[g.arrowStep]) g.arrowStep++;
                if (!range(g.elapsed, 0, 89.99999f)) return null;
            }
            int target = in.readInt(), reserved = 0;
            for (Enemy e : g.enemies) {
                e.alive = in.readBoolean();
                if (e.alive) { e.count = in.readInt(); e.lane = in.readInt(); e.x = in.readFloat();
                    e.resolved = in.readBoolean(); e.gate = in.readBoolean();
                    if (!legacy) e.speed = in.readFloat();
                    if (e.count < 1 || e.count > 90 || e.lane < 0 || e.lane > 4 || !range(e.x, 200, 1340) || !range(e.speed, 280, 340)) return null; }
            }
            for (Rescue r : g.rescues) {
                r.alive = in.readBoolean();
                if (r.alive) { r.count = in.readInt(); r.lane = in.readInt(); r.x = in.readFloat(); r.reserved = in.readBoolean();
                    if (!legacy) r.speed = in.readFloat();
                    if (r.count < 1 || r.count > 90 || r.lane < 0 || r.lane > 4 || !range(r.x, -1400, 1340) || !range(r.speed, 280, 340)) return null;
                    if (r.reserved) reserved++; }
            }
            if (!legacy) for (Arrow a : g.arrows) {
                a.alive = in.readBoolean();
                if (a.alive) {
                    a.lane = in.readInt(); a.x = in.readFloat(); a.speed = in.readFloat(); a.resolved = in.readBoolean(); a.loss = in.readInt();
                    if (a.lane < 0 || a.lane > 4 || !range(a.x, 200, 1340) || !range(a.speed, 280, 340)
                            || a.loss < 0 || a.loss > 12 || (!a.resolved && a.loss != 0)) return null;
                }
            }
            if (in.available() != 0 || g.mainCount < 0 || g.partyCount < 0 || g.total() < 1 || g.total() > 45
                    || g.lane < 0 || g.lane > 4 || !range(g.mainY, 140, 580) || !range(g.elapsed, 0, 1000000f)
                    || g.rescued < 0 || g.rescued > 10000000 || g.kills < 0 || g.kills > 10000000 || g.sorties < 0 || g.sorties > 10000000
                    || g.openingStep < 0 || g.openingStep > 5 || g.nextGroup < 0 || g.nextGroup > 8
                    || g.arrowStep < 0 || g.arrowStep > 4 || g.chaseWave < 0 || g.chaseWave > 1000000 || !range(g.nextChase, 90f, 1000010f)
                    || g.escaped != (g.elapsed >= 90f) || g.breakoutCount < (g.escaped ? 1 : 0) || g.breakoutCount > (g.escaped ? 45 : 0)
                    || g.arrowHits < 0 || g.arrowHits > 10000000 || g.arrowLoss < g.arrowHits || g.arrowLoss > 120000000
                    || g.partyActive != (g.partyCount > 0) || target < -1 || target >= g.rescues.length
                    || !range(g.partyX, 0, 1340) || !range(g.partyY, 0, 620) || !range(g.missionAge, 0, 4.1f)
                    || !range(g.partyReturnX, 0, 1340) || !range(g.partyReturnY, 0, 620)) return null;
            if (g.partyActive && !g.partyPickedUp) {
                if (target < 0 || reserved != 1 || !g.rescues[target].alive || !g.rescues[target].reserved) return null;
                g.missionTarget = g.rescues[target];
            } else if (target != -1 || reserved != 0) return null;
            if (!g.partyActive && (g.partyPickedUp || g.returning)) return null;
            g.started = true; g.best = Math.max(best, g.score()); g.refreshHud();
            return g;
        } catch (IOException | RuntimeException corrupt) { return null; }
    }
    private static boolean range(float value, float min, float max) {
        return !Float.isNaN(value) && !Float.isInfinite(value) && value >= min && value <= max;
    }
    private void floatText(float x, float y, int kind, int value) {
        FloatText slot = texts[0];
        for (FloatText t : texts) if (t.life < slot.life) slot = t;
        slot.x = x; slot.y = y; slot.kind = kind; slot.value = value; slot.life = 1f;
    }
    private void refreshHud() {
        mainText = "主队 " + mainCount + (partyActive ? "   外派 " + partyCount : "   总兵 " + total());
        timeText = escaped ? "坚持 " + clock(elapsed) : "突围 " + Math.max(0, (int) Math.ceil(GameConfig.ROUND_SECONDS - elapsed)) + "s";
        stageText = stageName();
        scoreText = "救援 " + rescued + "   得分 " + score(); bestText = "最高 " + best;
        partyText = partyActive ? "援队 " + partyCount + " · "
                + (Math.round(Math.max(0f, GameConfig.MISSION_SECONDS - missionAge) * 10f) / 10f) + "s 归队" : "";
        Rescue target = dispatchTarget();
        if (partyActive) {
            statusText = mainCount == 0 ? "主队失散，坚持等援队归来" : "援队自动行动，继续控制主队避敌";
            hintText = partyPickedUp ? "救援成功！援队即将带兵归队" : "侧路安全 · 派出期间主队兵力减少";
        } else if (target != null) {
            statusText = "OK 派 " + dispatchCost() + " 人 → 第 " + (target.lane + 1) + " 路救援 " + target.count + " 人";
            hintText = "往返 4 秒 · 金框为派遣目标 · 也可亲自换道收兵";
        } else {
            statusText = mainCount < 4 ? (elapsed < 7f ? "先沿中路收拢散兵，4 人起可派遣" : "主队不足 4 人，暂不能派兵；先换道避险、收拢散兵")
                    : "上下换道 · 经过散兵直接收编 · OK 派兵救侧路";
            hintText = escaped ? "追兵人数超过主力上限 · 看清空当换道，挑战坚持时间" : "集兵打强敌，派兵多救人；90 秒突围后继续挑战";
        }
        if (total() >= GameConfig.TOTAL_CAP) hintText = "主力满编 45 人 · 继续救援可护送散兵撤离，仍计救援得分";
        if (messageUntil > elapsed) hintText = message;
    }
    private static float approach(float from, float to, float max) {
        return from < to ? Math.min(to, from + max) : Math.max(to, from - max);
    }
}
