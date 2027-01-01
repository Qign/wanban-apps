package tv.wanban.apps.dianbing;

/** One controllable army and one temporary, autonomous rescue party. No SDK dependency. */
public final class TroopGame {
    public static final int PLUS = 0, MINUS = 1, RESCUED = 2;
    public static final class Enemy {
        public int count, lane;
        public float x;
        public boolean alive, resolved, gate;
    }
    public static final class Rescue {
        public int count, lane;
        public float x;
        public boolean alive, reserved;
    }
    public static final class FloatText {
        public float x, y, life;
        public int kind, value;
    }
    public final Enemy[] enemies = new Enemy[GameConfig.MAX_ENEMIES];
    public final Rescue[] rescues = new Rescue[GameConfig.MAX_RESCUES];
    public final FloatText[] texts = new FloatText[GameConfig.MAX_TEXTS];
    public int mainCount, lane, partyCount, rescued, kills, sorties, best;
    public float mainY, elapsed, partyX, partyY, missionAge;
    public boolean started, over, escaped, partyActive, partyPickedUp;
    public String mainText = "", timeText = "", scoreText = "", bestText = "";
    public String statusText = "", hintText = "", resultText = "", partyText = "";
    private Rescue missionTarget;
    private float partyReturnX, partyReturnY, messageUntil, hudAt;
    private String message = "";
    private int openingStep, nextGroup;
    private boolean gateSpawned, returning;

    public TroopGame() {
        for (int i = 0; i < enemies.length; i++) enemies[i] = new Enemy();
        for (int i = 0; i < rescues.length; i++) rescues[i] = new Rescue();
        for (int i = 0; i < texts.length; i++) texts[i] = new FloatText();
    }
    public void reset(int savedBest) {
        mainCount = 1; lane = 2; mainY = GameConfig.LANE_Y[lane];
        partyCount = rescued = kills = sorties = 0;
        elapsed = missionAge = hudAt = 0f;
        started = over = escaped = partyActive = partyPickedUp = returning = false;
        gateSpawned = false; openingStep = nextGroup = 0;
        best = savedBest; missionTarget = null; message = ""; messageUntil = 0f;
        for (Enemy e : enemies) e.alive = false;
        for (Rescue r : rescues) r.alive = r.reserved = false;
        for (FloatText t : texts) t.life = 0f;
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
    public int score() { return rescued * 10 + kills * 15 + (escaped ? total() * 10 + 300 : 0); }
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
        elapsed += dt;
        mainY = approach(mainY, GameConfig.LANE_Y[lane], GameConfig.MOVE_SPEED * dt);
        spawnTimeline();
        for (Rescue r : rescues) if (r.alive) r.x -= GameConfig.ENEMY_SPEED * dt;
        updateParty(dt);
        // A detachment travels on a safe side route. Only the visible main army fights.
        for (Enemy e : enemies) {
            if (!e.alive) continue;
            float previous = e.x;
            e.x -= GameConfig.ENEMY_SPEED * dt;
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
        if (total() <= 0) finish(false);
        else if (elapsed >= GameConfig.ROUND_SECONDS) { returnParty(); finish(true); }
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
    private void finish(boolean success) {
        over = true; escaped = success;
        elapsed = Math.min(elapsed, GameConfig.ROUND_SECONDS);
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
            for (int i = 0; i < GameConfig.LANES; i++) spawnEnemy(i, 12 + ((i + 2) % 5) * 6, true);
            say("最后合围！看人数，选薄弱处突围");
        }
    }
    private void spawnRescue(int rescueLane, int count) {
        for (Rescue r : rescues) if (!r.alive && !r.reserved) {
            r.alive = true; r.reserved = false; r.lane = rescueLane;
            r.count = count; r.x = GameConfig.SPAWN_X; return;
        }
    }
    private void spawnEnemy(int enemyLane, int count, boolean gate) {
        for (Enemy e : enemies) if (!e.alive) {
            e.alive = true; e.resolved = false; e.gate = gate;
            e.lane = enemyLane; e.count = count; e.x = GameConfig.SPAWN_X; return;
        }
    }
    public void say(String text) { message = text; messageUntil = elapsed + 1.8f; hudAt = 0f; }
    private void floatText(float x, float y, int kind, int value) {
        FloatText slot = texts[0];
        for (FloatText t : texts) if (t.life < slot.life) slot = t;
        slot.x = x; slot.y = y; slot.kind = kind; slot.value = value; slot.life = 1f;
    }
    private void refreshHud() {
        mainText = "主队 " + mainCount + (partyActive ? "   外派 " + partyCount : "   总兵 " + total());
        timeText = "突围 " + Math.max(0, (int) Math.ceil(GameConfig.ROUND_SECONDS - elapsed)) + "s";
        scoreText = "救援 " + rescued + "   得分 " + score(); bestText = "最高 " + best;
        partyText = partyActive ? "援队 " + partyCount + " · "
                + Math.max(1, (int) Math.ceil(GameConfig.MISSION_SECONDS - missionAge)) + "s 归队" : "";
        Rescue target = dispatchTarget();
        if (partyActive) {
            statusText = mainCount == 0 ? "主队失散，坚持等援队归来" : "援队自动行动，继续控制主队避敌";
            hintText = partyPickedUp ? "救援成功！援队即将带兵归队" : "侧路安全 · 派出期间主队兵力减少";
        } else if (target != null) {
            statusText = "OK 派 " + dispatchCost() + " 人 → 第 " + (target.lane + 1) + " 路救援 " + target.count + " 人";
            hintText = "往返 4 秒 · 金框为派遣目标 · 也可亲自换道收兵";
        } else {
            statusText = mainCount < 4 ? "先沿中路收拢散兵，4 人起可派遣" : "上下换道 · 经过散兵直接收编 · OK 派兵救侧路";
            hintText = "集兵打强敌，派兵多救人；带更多士兵完成 90 秒突围";
        }
        if (total() >= GameConfig.TOTAL_CAP) hintText = "主力满编 45 人 · 继续救援可护送散兵撤离，仍计救援得分";
        if (messageUntil > elapsed) hintText = message;
    }
    private static float approach(float from, float to, float max) {
        return from < to ? Math.min(to, from + max) : Math.max(to, from - max);
    }
}
