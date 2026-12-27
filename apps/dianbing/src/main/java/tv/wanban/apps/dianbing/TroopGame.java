package tv.wanban.apps.dianbing;

import java.util.Random;

public final class TroopGame {
    public static final int KIND_PLUS = 0;
    public static final int KIND_MINUS = 1;
    public static final int KIND_MERGE = 2;
    public static final int KIND_COMMANDER = 3;
    public static final int KIND_SPLIT = 4;
    public static final int KIND_GATHER = 5;
    public static final int KIND_COOLDOWN = 6;
    public static final int KIND_MINIMUM = 7;
    public static final int KIND_REMNANT = 8;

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
        public boolean sweep;
    }

    public static final class Bush {
        public int lane;
        public float x;
        public int type;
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
    public int remnant;
    public boolean sweepActive;

    public String totalText = "";
    public String scoreText = "";
    public String timeText = "";
    public String bestText = "";
    public String remnantText = "";
    public String statusText = "";

    private final Random rnd = new Random(20261226L);
    private final int[] tempLanes = new int[GameConfig.MAX_SQUADS];
    private final int[] sweepCounts = new int[GameConfig.LANES];

    private float nextEnemyAt;
    private float nextBushAt;
    private float nextGeneralAt;
    private float nextSweepAt;
    private float breatherUntil;

    private int sweepIndex;

    private float mergeLockUntil;
    private float mergeCooldownUntil;

    private int lastTotal = -1;
    private int lastScore = -1;
    private int lastSec = -1;
    private int lastBest = -1;
    private int lastRemnant = -1;
    private int lastStatusMode = -1;
    private int lastStatusSec = -1;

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
        remnant = 0;
        sweepActive = false;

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
        nextGeneralAt = 90f;   // 与 60/120 合围波错峰
        nextSweepAt = 60f;
        breatherUntil = 0f;

        sweepIndex = 0;
        mergeLockUntil = 0f;
        mergeCooldownUntil = 0f;

        lastTotal = -1;
        lastScore = -1;
        lastSec = -1;
        lastBest = -1;
        lastRemnant = -1;
        lastStatusMode = -1;
        lastStatusSec = -1;
        updateTexts();
    }

    public void restart() {
        reset(best);
    }

    public void update(float dt, long now) {
        if (over) return;

        elapsed += dt;

        // 合围波：每 60s 一波，5 道全出
        if (elapsed >= nextSweepAt) {
            spawnSweepWave();
            nextSweepAt += GameConfig.SWEEP_INTERVAL;
        }

        // 合围期间及合围结束 2s 喘息内，暂停生成普通敌队与树林；已存在的继续移动
        boolean spawningPaused = sweepActive || elapsed < breatherUntil;

        if (!spawningPaused && elapsed >= nextEnemyAt) {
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

        if (!spawningPaused && elapsed >= nextBushAt) {
            spawnBush();
            nextBushAt = elapsed + GameConfig.BUSH_INTERVAL[GameConfig.tier(elapsed)];
        }

        // 敌队移动与碰撞/漏过
        int i = 0;
        while (i < enemyCount) {
            Enemy e = enemies[i];
            e.x -= GameConfig.ENEMY_SPEED * dt;

            if (e.x < 250f || e.count <= 0) {
                // 合围队漏过左缘：不扣现有兵，计入合围残部，下一波加厚回来
                if (e.x < 250f && e.count > 0 && e.sweep) {
                    addRemnant(e.count, e.lane);
                }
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

        // 本波合围队全部离场（被击溃或漏过）后给 2s 喘息
        if (sweepActive) {
            boolean anySweep = false;
            for (int k = 0; k < enemyCount; k++) {
                if (enemies[k].sweep && enemies[k].count > 0) {
                    anySweep = true;
                    break;
                }
            }
            if (!anySweep) {
                sweepActive = false;
                breatherUntil = elapsed + GameConfig.SWEEP_BREATHER;
            }
        }

        // 树林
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

        // 飘字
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

    /** 菜单键手动集结：合并到最少队数且每队 ≤20；任何情况都必须给出飘字反馈。 */
    public void manualMerge() {
        if (over) return;
        recalcTotal();

        // 冷却中（从集结结束开始算 60s）
        if (elapsed >= mergeLockUntil && elapsed < mergeCooldownUntil) {
            addText(640f, 150f, KIND_COOLDOWN, (int) Math.ceil(mergeCooldownUntil - elapsed));
            return;
        }

        int min = minSquads(total);
        if (squadCount <= min || total <= 0) {
            addText(640f, 150f, KIND_MINIMUM, 0);
            return;
        }

        compactToSquads(min);
        if (elapsed + GameConfig.GATHER_LOCK > mergeLockUntil) {
            mergeLockUntil = elapsed + GameConfig.GATHER_LOCK;
        }
        mergeCooldownUntil = mergeLockUntil + GameConfig.GATHER_COOLDOWN;
        addText(640f, 150f, KIND_GATHER, 0);
    }

    /** 合围预警：合围前 3s。 */
    public boolean sweepWarning() {
        float left = nextSweepAt - elapsed;
        return !over && left > 0f && left <= GameConfig.SWEEP_WARNING;
    }

    private Squad squadAtLane(int lane) {
        for (int i = 0; i < squadCount; i++) {
            if (squads[i].lane == lane && squads[i].count > 0) {
                return squads[i];
            }
        }
        return null;
    }

    /**
     * 统一冲撞公式：
     * D = floor(|A' - B|)，L = ceil(D/2)（不超过败方人数），C = ceil(败方人数 × 0.1)。
     * 主将队判定值 A' = A × 1.1（只影响胜负比较，不改变收编/战损基数）。
     */
    private void resolveCollision(Squad s, Enemy e, long now) {
        int A = s.count;
        int B = e.count;
        int a10 = s.commander ? A * 11 : A * 10;
        int b10 = B * 10;

        s.invulnUntil = now + GameConfig.INVULN_MS;
        float fy = GameConfig.LANE_Y[s.lane] - 50f;

        if (a10 > b10) {
            // 我方胜：胜方收编 L、按败方人数战损 C；敌队溃散移除
            int D = (a10 - b10) / 10;
            int L = (D + 1) / 2;
            if (L > B) L = B;
            int C = (B + 9) / 10;

            int newA = A + L - C;
            if (newA < 0) newA = 0;
            if (newA > GameConfig.SQUAD_CAP) newA = GameConfig.SQUAD_CAP;

            s.count = newA;
            collected += L;
            kills++;
            if (e.general) generals++;
            e.count = 0;

            if (L > 0) addText(GameConfig.SQUAD_X, fy, KIND_PLUS, L);
            if (C > 0) addText(GameConfig.SQUAD_X + 30f, fy, KIND_MINUS, C);
        } else if (a10 < b10) {
            // 我方败：我方 A - L - C（最低 0，保留残部），敌队 B + L - C 继续前进
            int D = (b10 - a10) / 10;
            int L = (D + 1) / 2;
            if (L > A) L = A;
            int C = (A + 9) / 10;

            int newA = A - L - C;
            if (newA < 0) newA = 0;
            s.count = newA;

            int newB = B + L - C;
            if (newB < 0) newB = 0;
            if (newB > 45) newB = 45;
            e.count = newB;

            int lost = A - newA;
            if (lost > 0) addText(GameConfig.SQUAD_X, fy, KIND_MINUS, lost);
        } else {
            // 僵持：双方各损 ceil(人数 × 0.15)，不转移，敌队继续
            int lossA = (A * 15 + 99) / 100;
            int lossB = (B * 15 + 99) / 100;

            int newA = A - lossA;
            if (newA < 0) newA = 0;
            int newB = B - lossB;
            if (newB < 0) newB = 0;

            s.count = newA;
            e.count = newB;

            int lost = A - newA;
            if (lost > 0) addText(GameConfig.SQUAD_X, fy, KIND_MINUS, lost);
        }
    }

    private void addRemnant(int count, int lane) {
        int before = remnant;
        remnant += count;
        if (remnant > GameConfig.SWEEP_REMNANT_CAP) remnant = GameConfig.SWEEP_REMNANT_CAP;
        int added = remnant - before;
        if (added > 0) {
            addText(320f, GameConfig.LANE_Y[lane] - 50f, KIND_REMNANT, added);
        }
    }

    private void applyBush(Squad s, Bush b) {
        int delta;
        if (b.type == 0) {
            delta = 2 + rnd.nextInt(3);
        } else if (b.type == 1) {
            delta = -(1 + rnd.nextInt(2));
        } else {
            delta = rnd.nextBoolean() ? 3 : -2;
        }
        addTroops(s, delta);
    }

    private void addTroops(Squad s, int delta) {
        if (delta > 0) {
            recalcTotal();
            int roomTotal = GameConfig.TOTAL_CAP - total;
            int roomSquad = GameConfig.SQUAD_CAP - s.count;
            int add = Math.min(delta, Math.min(roomTotal, roomSquad));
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

    private int findLargestSquadIndex() {
        int idx = -1;
        int max = -1;
        for (int i = 0; i < squadCount; i++) {
            if (squads[i].count > max) {
                max = squads[i].count;
                idx = i;
            }
        }
        return idx;
    }

    private void cleanupAndMerge() {
        int i = 0;
        while (i < squadCount) {
            if (squads[i].count <= 0) {
                removeSquad(i);
            } else {
                i++;
            }
        }

        if (squadCount == 0) {
            recalcTotal();
            return;
        }

        // 主将阵亡后由人数最多的队接任
        boolean hasCommander = false;
        for (int j = 0; j < squadCount; j++) {
            if (squads[j].commander) {
                hasCommander = true;
                break;
            }
        }
        if (!hasCommander) {
            int idx = findLargestSquadIndex();
            if (idx >= 0) {
                squads[idx].commander = true;
                addText(GameConfig.SQUAD_X, GameConfig.LANE_Y[squads[idx].lane] - 50f, KIND_COMMANDER, 0);
            }
        }

        // 主将队低于 5 人：自动并入人数最多的队，主将随之转移
        for (int k = 0; k < squadCount; k++) {
            if (!squads[k].commander) continue;
            if (squads[k].count < GameConfig.COMMANDER_MIN && squadCount > 1) {
                int target = -1;
                int max = -1;
                for (int j = 0; j < squadCount; j++) {
                    if (j == k) continue;
                    if (squads[j].count > max) {
                        max = squads[j].count;
                        target = j;
                    }
                }
                if (target >= 0) {
                    Squad dst = squads[target];
                    int add = Math.min(squads[k].count, GameConfig.SQUAD_CAP - dst.count);
                    if (add > 0) dst.count += add;
                    dst.commander = true;
                    addText(GameConfig.SQUAD_X, GameConfig.LANE_Y[dst.lane] - 50f, KIND_COMMANDER, 0);
                    removeSquad(k);
                }
            }
            break;
        }
        ensureContiguousLanes();

        // 自动并队：≤4 的小队并入，但只在队数仍高于容量所需最少队数时执行
        int guard = 0;
        while (guard < 3) {
            guard++;
            recalcTotal();
            int minS = minSquads(total);
            if (squadCount <= minS) break;

            boolean hasLow = false;
            for (int j = 0; j < squadCount; j++) {
                if (squads[j].count <= GameConfig.AUTO_MERGE_MAX) {
                    hasLow = true;
                    break;
                }
            }
            if (!hasLow) break;

            compactToSquads(squadCount - 1);
            addText(640f, 150f, KIND_MERGE, 0);
        }

        ensureContiguousLanes();
        recalcTotal();
    }

    private int minSquads(int totalTroops) {
        if (totalTroops <= 0) return 0;
        int n = (totalTroops + GameConfig.SQUAD_CAP - 1) / GameConfig.SQUAD_CAP;
        if (n < 1) n = 1;
        if (n > GameConfig.MAX_SQUADS) n = GameConfig.MAX_SQUADS;
        return n;
    }

    private void sortSquadsByLane() {
        for (int i = 1; i < squadCount; i++) {
            Squad cur = squads[i];
            int j = i - 1;
            while (j >= 0 && squads[j].lane > cur.lane) {
                squads[j + 1] = squads[j];
                j--;
            }
            squads[j + 1] = cur;
        }
    }

    /** 队形必须车道连续：有队伍消失后，把剩余队伍收拢到连续车道块。 */
    private void ensureContiguousLanes() {
        if (squadCount <= 1) return;
        sortSquadsByLane();
        int min = squads[0].lane;
        int max = squads[squadCount - 1].lane;
        if (max - min + 1 == squadCount) return;

        int cmdLane = -1;
        for (int i = 0; i < squadCount; i++) {
            if (squads[i].commander) cmdLane = squads[i].lane;
        }

        int bestStart = 0;
        int bestCost = Integer.MAX_VALUE;
        for (int st = 0; st <= GameConfig.LANES - squadCount; st++) {
            int cost = 0;
            for (int i = 0; i < squadCount; i++) {
                cost += Math.abs(squads[i].lane - (st + i));
            }
            if (cmdLane >= 0 && (cmdLane < st || cmdLane > st + squadCount - 1)) {
                cost += 100;
            }
            if (cost < bestCost) {
                bestCost = cost;
                bestStart = st;
            }
        }
        for (int i = 0; i < squadCount; i++) {
            squads[i].lane = bestStart + i;
        }
    }

    private void compactToSquads(int target) {
        if (target <= 0) return;
        if (target >= squadCount) return;

        recalcTotal();
        int sum = total;
        int minLane = 99;
        int maxLane = -1;
        int cmdLane = -1;

        for (int i = 0; i < squadCount; i++) {
            Squad s = squads[i];
            if (s.lane < minLane) minLane = s.lane;
            if (s.lane > maxLane) maxLane = s.lane;
            if (s.commander) cmdLane = s.lane;
        }
        if (cmdLane < 0) cmdLane = minLane;

        int bestStart = minLane;
        int bestDist = 999;
        for (int st = minLane; st <= maxLane - target + 1; st++) {
            if (cmdLane < st || cmdLane > st + target - 1) continue;
            int center2 = st * 2 + target - 1;
            int dist = Math.abs(center2 - 4); // 5 道中心是 2
            if (dist < bestDist) {
                bestDist = dist;
                bestStart = st;
            }
        }

        if (bestDist == 999) {
            bestStart = cmdLane - target / 2;
            if (bestStart < 0) bestStart = 0;
            if (bestStart > GameConfig.LANES - target) bestStart = GameConfig.LANES - target;
        }

        int base = sum / target;
        int rem = sum % target;

        for (int i = 0; i < target; i++) {
            Squad s = squads[i];
            s.count = base + (i < rem ? 1 : 0);
            s.lane = bestStart + i;
            s.commander = (s.lane == cmdLane);
            s.invulnUntil = 0L;
        }

        squadCount = target;

        boolean hasCommander = false;
        for (int i = 0; i < squadCount; i++) {
            if (squads[i].commander) {
                hasCommander = true;
                break;
            }
        }
        if (!hasCommander && squadCount > 0) {
            int idx = 0;
            int best = 999;
            for (int i = 0; i < squadCount; i++) {
                int d = Math.abs(squads[i].lane - cmdLane);
                if (d < best) {
                    best = d;
                    idx = i;
                }
            }
            squads[idx].commander = true;
        }
    }

    private void trySplit() {
        recalcTotal();
        if (elapsed < mergeLockUntil) return;

        int tier = GameConfig.tier(elapsed);
        int target = total >= GameConfig.SPLIT_THREE[tier] ? 3
                : (total >= GameConfig.SPLIT_TWO[tier] ? 2 : 1);

        int guard = 0;
        while (squadCount < target && guard < 2) {
            guard++;

            int minLane = 99;
            int maxLane = -1;
            for (int i = 0; i < squadCount; i++) {
                int lane = squads[i].lane;
                if (lane < minLane) minLane = lane;
                if (lane > maxLane) maxLane = lane;
            }

            // 只能拆到当前连续队形的外侧相邻空道；拆完仍连续
            Squad bestDonor = null;
            int bestNewLane = -1;
            int bestCount = -1;

            if (minLane > 0) {
                Squad s = squadAtLane(minLane);
                if (s != null && s.count >= GameConfig.SPLIT_FLOOR * 2 && s.count > bestCount) {
                    bestCount = s.count;
                    bestDonor = s;
                    bestNewLane = minLane - 1;
                }
            }

            if (maxLane < GameConfig.LANES - 1) {
                Squad s = squadAtLane(maxLane);
                if (s != null && s.count >= GameConfig.SPLIT_FLOOR * 2 && s.count > bestCount) {
                    bestCount = s.count;
                    bestDonor = s;
                    bestNewLane = maxLane + 1;
                }
            }

            if (bestDonor == null) break;

            int desired = total / target;
            int maxNew = bestDonor.count - GameConfig.SPLIT_FLOOR;
            int newCount = Math.max(GameConfig.SPLIT_FLOOR, Math.min(desired, maxNew));
            if (newCount > maxNew) break;           // 拆完两队都要 ≥ 保底 5
            if (newCount < GameConfig.SPLIT_FLOOR) break;

            Squad ns = squads[squadCount++];
            ns.count = newCount;
            ns.lane = bestNewLane;
            ns.commander = false;
            ns.invulnUntil = 0L;

            bestDonor.count -= newCount;
            addText(GameConfig.SQUAD_X, GameConfig.LANE_Y[bestNewLane] - 50f, KIND_SPLIT, 0);
            recalcTotal();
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
        e.sweep = false;
        return true;
    }

    /**
     * 合围波：5 道全出。人数按连续递增序列随机排列到 5 道
     * （第 1 波 1–5、第 2 波 2–6、第 3 波 3–7、第 4 波 4–8，之后 4–8 封顶），
     * 再叠加「基础总兵力 + 残部」随机分配；总兵力封顶 40、残部累计上限 30。
     */
    private void spawnSweepWave() {
        int seqStart = sweepIndex + 1;
        if (seqStart > GameConfig.SWEEP_START_CAP) seqStart = GameConfig.SWEEP_START_CAP;
        sweepIndex++;

        int baseTotal = 0;
        for (int i = 0; i < GameConfig.LANES; i++) {
            sweepCounts[i] = seqStart + i;
            baseTotal += sweepCounts[i];
        }
        // Fisher-Yates 随机排列到 5 道
        for (int i = GameConfig.LANES - 1; i > 0; i--) {
            int j = rnd.nextInt(i + 1);
            int tmp = sweepCounts[i];
            sweepCounts[i] = sweepCounts[j];
            sweepCounts[j] = tmp;
        }

        int extra = Math.min(remnant, Math.max(0, GameConfig.SWEEP_TOTAL_CAP - baseTotal));
        for (int k = 0; k < extra; k++) {
            sweepCounts[rnd.nextInt(GameConfig.LANES)]++;
        }
        remnant = 0;

        sweepActive = true;
        ensureEnemyCapacity(GameConfig.LANES);

        for (int lane = 0; lane < GameConfig.LANES; lane++) {
            if (enemyCount >= GameConfig.MAX_ENEMIES) break;
            Enemy e = enemies[enemyCount++];
            e.count = Math.min(45, sweepCounts[lane]);
            e.lane = lane;
            e.x = GameConfig.ENEMY_SPAWN_X;
            e.general = false;
            e.sweep = true;
        }
    }

    private void ensureEnemyCapacity(int need) {
        while (enemyCount + need > GameConfig.MAX_ENEMIES) {
            int idx = -1;
            float minX = 1e9f;

            for (int i = 0; i < enemyCount; i++) {
                if (!enemies[i].sweep && enemies[i].x < minX) {
                    minX = enemies[i].x;
                    idx = i;
                }
            }
            if (idx < 0) return; // 不再挤掉合围队
            removeEnemy(idx);
        }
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

    private void recalcTotal() {
        int sum = 0;
        for (int i = 0; i < squadCount; i++) {
            sum += squads[i].count;
        }
        total = sum;

        while (total > GameConfig.TOTAL_CAP) {
            int idx = findLargestSquadIndex();
            if (idx < 0) break;
            if (squads[idx].count <= 0) break;
            squads[idx].count--;
            total--;
        }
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
        if (remnant != lastRemnant) {
            remnantText = "残部 " + remnant;
            lastRemnant = remnant;
        }

        int mode = 0;
        int statusSec = 0;

        if (elapsed < mergeLockUntil) {
            mode = 1;
            statusSec = (int) Math.ceil(mergeLockUntil - elapsed);
        } else if (nextSweepAt - elapsed > 0f
                && nextSweepAt - elapsed <= GameConfig.SWEEP_WARNING) {
            mode = 3;
            statusSec = (int) Math.ceil(nextSweepAt - elapsed);
        } else if (elapsed < mergeCooldownUntil) {
            mode = 2;
            statusSec = (int) Math.ceil(mergeCooldownUntil - elapsed);
        }

        if (mode != lastStatusMode || statusSec != lastStatusSec) {
            lastStatusMode = mode;
            lastStatusSec = statusSec;

            if (mode == 1) {
                statusText = "集结中 " + statusSec + "s";
            } else if (mode == 2) {
                statusText = "集结冷却 " + statusSec + "s";
            } else if (mode == 3) {
                statusText = "合围预警 " + statusSec + "s";
            } else {
                statusText = "";
            }
        }
    }
}
