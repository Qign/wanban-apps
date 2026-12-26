package tv.wanban.apps.dianbing;

import java.util.Random;

public final class TroopGame {
    public static final int KIND_PLUS = 0;
    public static final int KIND_MINUS = 1;
    public static final int KIND_MERGE = 2;
    public static final int KIND_COMMANDER = 3;
    public static final int KIND_SPLIT = 4;

    public static final class Squad {
        public int count;
        public int lane;
        public boolean commander;
        public long invulnUntil;
    }

    public static final class Enemy {
        public int count;
        public int lane;
        public float x;
        public boolean general;
    }

    public static final class Bush {
        public int lane;
        public float x;
        public int type;   // 0 粮草 1 荆棘 2 迷雾
        public boolean used;
    }

    public static final class FloatText {
        public float x;
        public float y;
        public float life;
        public float maxLife;
        public int kind;
        public int value;
    }

    public final Squad[] squads = new Squad[GameConfig.MAX_SQUADS];
    public int squadCount;

    public final Enemy[] enemies = new Enemy[GameConfig.MAX_ENEMIES];
    public int enemyCount;

    public final Bush[] bushes = new Bush[GameConfig.MAX_BUSHES];
    public int bushCount;

    public final FloatText[] texts = new FloatText[GameConfig.MAX_TEXTS];
    public int textCount;

    public boolean over;
    public float elapsed;
    public int collected;
    public int kills;
    public int generals;
    public int total;
    public int best;

    public String totalText = "";
    public String scoreText = "";
    public String timeText = "";
    public String bestText = "";

    private final Random rnd = new Random(20261226L);
    private final int[] tempLanes = new int[GameConfig.MAX_SQUADS];

    private float nextEnemyAt;
    private float nextBushAt;
    private float nextGeneralAt;

    private int lastTotal = -1;
    private int lastScore = -1;
    private int lastSec = -1;
    private int lastBest = -1;

    public TroopGame() {
        for (int i = 0; i < squads.length; i++) squads[i] = new Squad();
        for (int i = 0; i < enemies.length; i++) enemies[i] = new Enemy();
        for (int i = 0; i < bushes.length; i++) bushes[i] = new Bush();
        for (int i = 0; i < texts.length; i++) texts[i] = new FloatText();
    }

    public void reset(int savedBest) {
        best = savedBest;
        over = false;
        elapsed = 0f;
        collected = 0;
        kills = 0;
        generals = 0;
        total = 1;

        squadCount = 1;
        for (int i = 0; i < squads.length; i++) {
            Squad s = squads[i];
            s.count = 0;
            s.lane = 2;
            s.commander = false;
            s.invulnUntil = 0L;
        }
        squads[0].count = 1;
        squads[0].lane = 2;
        squads[0].commander = true;

        enemyCount = 0;
        bushCount = 0;
        textCount = 0;

        nextEnemyAt = 1.0f;
        nextBushAt = 0.5f;
        nextGeneralAt = 60f;

        lastTotal = -1;
        lastScore = -1;
        lastSec = -1;
        lastBest = -1;
        updateTexts();
    }

    public void update(float dt, long now) {
        if (over) return;

        elapsed += dt;

        if (elapsed >= nextEnemyAt) {
            spawnEnemy(false);
            nextEnemyAt = elapsed + GameConfig.ENEMY_INTERVAL[GameConfig.tier(elapsed)];
        }

        if (elapsed >= nextGeneralAt) {
            if (spawnEnemy(true)) {
                nextGeneralAt += 60f;
            } else {
                nextGeneralAt = elapsed + 2f;
            }
        }

        if (elapsed >= nextBushAt) {
            spawnBush();
            nextBushAt = elapsed + GameConfig.BUSH_INTERVAL[GameConfig.tier(elapsed)];
        }

        // 敌队移动与碰撞
        int i = 0;
        while (i < enemyCount) {
            Enemy e = enemies[i];
            e.x -= GameConfig.ENEMY_SPEED * dt;

            if (e.x < 250f || e.count <= 0) {
                removeEnemy(i);
                continue;
            }

            Squad s = squadAtLane(e.lane);
            if (s != null
                    && s.count > 0
                    && now >= s.invulnUntil
                    && e.x <= GameConfig.COLLIDE_RIGHT
                    && e.x >= GameConfig.COLLIDE_LEFT) {
                resolveCollision(s, e, now);
                if (e.count <= 0) {
                    removeEnemy(i);
                    continue;
                }
            }
            i++;
        }

        // 树林移动与触发
        i = 0;
        while (i < bushCount) {
            Bush b = bushes[i];
            b.x -= GameConfig.ENEMY_SPEED * dt;

            if (b.x < 250f) {
                removeBush(i);
                continue;
            }

            if (!b.used && b.x <= 430f) {
                Squad s = squadAtLane(b.lane);
                if (s != null && s.count > 0) {
                    applyBush(s, b);
                    b.used = true;
                } else if (b.x < 300f) {
                    b.used = true;
                }
            }
            i++;
        }

        // 飘字衰减
        i = 0;
        while (i < textCount) {
            FloatText t = texts[i];
            t.life -= dt;
            if (t.life <= 0f) {
                removeText(i);
            } else {
                i++;
            }
        }

        cleanupAndMerge();
        trySplit();
        recalcTotal();

        if (total <= 0) {
            over = true;
        }

        int sc = getScore();
        if (sc > best) best = sc;
        updateTexts();
    }

    public int getScore() {
        return collected + kills * 10 + generals * 50 + (int) elapsed;
    }

    public void shiftAll(int dir) {
        if (over || squadCount <= 0) return;

        int min = 99;
        int max = -1;
        for (int i = 0; i < squadCount; i++) {
            int lane = squads[i].lane;
            if (lane < min) min = lane;
            if (lane > max) max = lane;
        }

        if (dir < 0 && min <= 0) return;
        if (dir > 0 && max >= GameConfig.LANES - 1) return;

        for (int i = 0; i < squadCount; i++) {
            squads[i].lane += dir;
        }
    }

    public void rotateFormation() {
        if (over || squadCount < 2) return;

        for (int i = 0; i < squadCount; i++) {
            tempLanes[i] = squads[i].lane;
        }
        for (int i = 0; i < squadCount; i++) {
            squads[i].lane = tempLanes[(i + 1) % squadCount];
        }
    }

    private Squad squadAtLane(int lane) {
        for (int i = 0; i < squadCount; i++) {
            if (squads[i].lane == lane && squads[i].count > 0) {
                return squads[i];
            }
        }
        return null;
    }

    private void resolveCollision(Squad s, Enemy e, long now) {
        int A = s.count;
        int B = e.count;
        float ap = s.commander ? A * 1.1f : A;

        s.invulnUntil = now + GameConfig.INVULN_MS;

        if (ap > B) {
            int L = B / 3;
            int C = (int) Math.ceil(B * 0.1);

            int newA = A + L - C;
            if (newA < 0) newA = 0;
            if (newA > GameConfig.SQUAD_CAP) newA = GameConfig.SQUAD_CAP;

            s.count = newA;
            collected += L;
            kills++;
            if (e.general) generals++;
            e.count = 0;

            if (L > 0) addText(GameConfig.SQUAD_X, GameConfig.LANE_Y[s.lane] - 50f, KIND_PLUS, L);
            if (C > 0) addText(GameConfig.SQUAD_X + 30f, GameConfig.LANE_Y[s.lane] - 50f, KIND_MINUS, C);
        } else if (ap < B) {
            int L = A / 3;
            int C = (int) Math.ceil(A * 0.1);

            int newA = A - L - C;
            if (newA < 0) newA = 0;
            s.count = newA;

            int newB = B + L - C;
            if (newB < 0) newB = 0;
            if (newB > 25) newB = 25;
            e.count = newB;

            int lost = A - newA;
            if (lost > 0) addText(GameConfig.SQUAD_X, GameConfig.LANE_Y[s.lane] - 50f, KIND_MINUS, lost);
        } else {
            int lossA = (int) Math.ceil(A * 0.15);
            int lossB = (int) Math.ceil(B * 0.15);

            int newA = A - lossA;
            if (newA < 0) newA = 0;
            int newB = B - lossB;
            if (newB < 0) newB = 0;

            s.count = newA;
            e.count = newB;

            int lost = A - newA;
            if (lost > 0) addText(GameConfig.SQUAD_X, GameConfig.LANE_Y[s.lane] - 50f, KIND_MINUS, lost);
        }
    }

    private void applyBush(Squad s, Bush b) {
        int delta;
        if (b.type == 0) {
            delta = 2 + rnd.nextInt(3);          // +2 ~ +4
        } else if (b.type == 1) {
            delta = -(1 + rnd.nextInt(2));       // -1 ~ -2
        } else {
            delta = rnd.nextBoolean() ? 3 : -2;  // 迷雾 +3 / -2
        }
        addTroops(s, delta);
    }

    private void addTroops(Squad s, int delta) {
        if (delta > 0) {
            recalcTotal();
            int room = GameConfig.TOTAL_CAP - total;
            int add = Math.min(delta, room);
            if (add > 0) {
                s.count += add;
                collected += add;
                total += add;
                addText(GameConfig.SQUAD_X, GameConfig.LANE_Y[s.lane] - 50f, KIND_PLUS, add);
            }
        } else if (delta < 0) {
            int loss = Math.min(-delta, s.count);
            if (loss > 0) {
                s.count -= loss;
                addText(GameConfig.SQUAD_X, GameConfig.LANE_Y[s.lane] - 50f, KIND_MINUS, loss);
            }
        }
    }

    private void cleanupAndMerge() {
        // 移除归零队伍
        int i = 0;
        while (i < squadCount) {
            if (squads[i].count <= 0) {
                removeSquad(i);
            } else {
                i++;
            }
        }

        if (squadCount == 0) return;

        // 低人数队自动并入相邻/较多队
        boolean merged = true;
        int guard = 0;
        while (merged && squadCount > 1 && guard < 4) {
            merged = false;
            guard++;

            for (int a = 0; a < squadCount; a++) {
                Squad s = squads[a];
                if (s.count <= 2) {
                    int targetIdx = findMergeTarget(a);
                    if (targetIdx >= 0) {
                        Squad t = squads[targetIdx];
                        t.count += s.count;
                        t.commander = t.commander || s.commander;

                        addText(GameConfig.SQUAD_X, GameConfig.LANE_Y[t.lane] - 50f, KIND_MERGE, 0);
                        removeSquad(a);
                        merged = true;
                        break;
                    }
                }
            }
        }

        // 主将转移
        boolean hasCommander = false;
        for (int j = 0; j < squadCount; j++) {
            if (squads[j].commander) {
                hasCommander = true;
                break;
            }
        }

        if (!hasCommander && squadCount > 0) {
            int idx = 0;
            int max = -1;
            for (int j = 0; j < squadCount; j++) {
                if (squads[j].count > max) {
                    max = squads[j].count;
                    idx = j;
                }
            }
            squads[idx].commander = true;
            addText(GameConfig.SQUAD_X, GameConfig.LANE_Y[squads[idx].lane] - 50f, KIND_COMMANDER, 0);
        }

        recalcTotal();
    }

    private int findMergeTarget(int idx) {
        int bestIdx = -1;
        int bestScore = -100000;
        int lane = squads[idx].lane;

        for (int j = 0; j < squadCount; j++) {
            if (j == idx) continue;

            int d = Math.abs(squads[j].lane - lane);
            int score = (d <= 1 ? 100 : 0) - d * 10 + squads[j].count;
            if (score > bestScore) {
                bestScore = score;
                bestIdx = j;
            }
        }
        return bestIdx;
    }

    private void trySplit() {
        recalcTotal();

        int target = total >= 15 ? 3 : (total >= 6 ? 2 : 1);
        int guard = 0;

        while (squadCount < target && guard < 2) {
            guard++;

            int donor = -1;
            int max = -1;
            for (int i = 0; i < squadCount; i++) {
                if (squads[i].count > max) {
                    max = squads[i].count;
                    donor = i;
                }
            }
            if (donor < 0) return;

            int newCount = Math.max(3, total / target);
            if (squads[donor].count - newCount < 3) {
                newCount = squads[donor].count - 3;
                if (newCount < 3) return;
            }

            int lane = findEmptyLaneNear(squads[donor].lane);
            if (lane < 0) return;

            Squad ns = squads[squadCount];
            ns.count = newCount;
            ns.lane = lane;
            ns.commander = false;
            ns.invulnUntil = 0L;

            squads[donor].count -= newCount;
            squadCount++;

            addText(GameConfig.SQUAD_X, GameConfig.LANE_Y[lane] - 50f, KIND_SPLIT, 0);
            recalcTotal();
        }
    }

    private int findEmptyLaneNear(int lane) {
        int l = lane - 1;
        if (l >= 0 && !laneOccupied(l)) return l;

        l = lane + 1;
        if (l < GameConfig.LANES && !laneOccupied(l)) return l;

        for (int i = 0; i < GameConfig.LANES; i++) {
            if (!laneOccupied(i)) return i;
        }
        return -1;
    }

    private boolean laneOccupied(int lane) {
        for (int i = 0; i < squadCount; i++) {
            if (squads[i].lane == lane) return true;
        }
        return false;
    }

    private void recalcTotal() {
        int sum = 0;
        for (int i = 0; i < squadCount; i++) {
            sum += squads[i].count;
        }
        total = sum;

        while (total > GameConfig.TOTAL_CAP) {
            int idx = 0;
            int max = -1;
            for (int i = 0; i < squadCount; i++) {
                if (squads[i].count > max) {
                    max = squads[i].count;
                    idx = i;
                }
            }
            if (max <= 0) break;
            squads[idx].count--;
            total--;
        }
    }

    private boolean spawnEnemy(boolean general) {
        if (enemyCount >= GameConfig.MAX_ENEMIES) return false;

        int start = rnd.nextInt(GameConfig.LANES);
        int lane = -1;

        for (int attempt = 0; attempt < GameConfig.LANES; attempt++) {
            int cand = (start + attempt) % GameConfig.LANES;
            if (!laneBusyForSpawn(cand)) {
                lane = cand;
                break;
            }
        }
        if (lane < 0) return false;

        int tier = GameConfig.tier(elapsed);
        int count;

        if (general) {
            count = Math.min(25, GameConfig.ENEMY_MAX[tier] + 2 + rnd.nextInt(3));
        } else {
            int min = GameConfig.ENEMY_MIN[tier];
            int max = GameConfig.ENEMY_MAX[tier];
            count = min + rnd.nextInt(max - min + 1);
        }

        Enemy e = enemies[enemyCount++];
        e.count = count;
        e.lane = lane;
        e.x = GameConfig.ENEMY_SPAWN_X;
        e.general = general;
        return true;
    }

    private void spawnBush() {
        if (bushCount >= GameConfig.MAX_BUSHES) return;

        int start = rnd.nextInt(GameConfig.LANES);
        int lane = -1;

        for (int attempt = 0; attempt < GameConfig.LANES; attempt++) {
            int cand = (start + attempt) % GameConfig.LANES;
            if (!laneBusyForSpawn(cand)) {
                lane = cand;
                break;
            }
        }
        if (lane < 0) return;

        Bush b = bushes[bushCount++];
        b.lane = lane;
        b.x = GameConfig.ENEMY_SPAWN_X;
        b.type = rnd.nextInt(3);
        b.used = false;
    }

    private boolean laneBusyForSpawn(int lane) {
        for (int i = 0; i < enemyCount; i++) {
            if (enemies[i].lane == lane && enemies[i].x > 1000f) return true;
        }
        for (int i = 0; i < bushCount; i++) {
            if (bushes[i].lane == lane && bushes[i].x > 1000f) return true;
        }
        return false;
    }

    private void removeSquad(int idx) {
        squadCount--;
        if (idx != squadCount) {
            Squad tmp = squads[idx];
            squads[idx] = squads[squadCount];
            squads[squadCount] = tmp;
        }
    }

    private void removeEnemy(int idx) {
        enemyCount--;
        if (idx != enemyCount) {
            Enemy tmp = enemies[idx];
            enemies[idx] = enemies[enemyCount];
            enemies[enemyCount] = tmp;
        }
    }

    private void removeBush(int idx) {
        bushCount--;
        if (idx != bushCount) {
            Bush tmp = bushes[idx];
            bushes[idx] = bushes[bushCount];
            bushes[bushCount] = tmp;
        }
    }

    private void removeText(int idx) {
        textCount--;
        if (idx != textCount) {
            FloatText tmp = texts[idx];
            texts[idx] = texts[textCount];
            texts[textCount] = tmp;
        }
    }

    public void addText(float x, float y, int kind, int value) {
        FloatText t;
        if (textCount < GameConfig.MAX_TEXTS) {
            t = texts[textCount++];
        } else {
            int idx = 0;
            float min = texts[0].life;
            for (int i = 1; i < GameConfig.MAX_TEXTS; i++) {
                if (texts[i].life < min) {
                    min = texts[i].life;
                    idx = i;
                }
            }
            t = texts[idx];
        }

        t.x = x;
        t.y = y;
        t.kind = kind;
        t.value = value;
        t.maxLife = 0.9f;
        t.life = t.maxLife;
    }

    private void updateTexts() {
        int sc = getScore();

        if (total != lastTotal) {
            totalText = "总兵 " + total;
            lastTotal = total;
        }
        if (sc != lastScore) {
            scoreText = "分数 " + sc;
            lastScore = sc;
        }
        int sec = (int) elapsed;
        if (sec != lastSec) {
            timeText = "存活 " + sec + "s";
            lastSec = sec;
        }
        if (best != lastBest) {
            bestText = "最高 " + best;
            lastBest = best;
        }
    }
}