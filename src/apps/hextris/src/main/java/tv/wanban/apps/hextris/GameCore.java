package tv.wanban.apps.hextris;

import java.util.Random;

final class GameCore {
    static final int SLOT_COUNT = 6;
    static final int LAYERS = 9;
    static final int MAX_BLOCKS = 24;
    static final int COLOR_COUNT = 6;
    static final int MAX_BATCH = 3;
    static final int SINGLE_BATCH_TURNS = 3;
    static final int DOUBLE_BATCH_TURNS = 6;
    static final float CLEAR_FLASH = 0.13f;
    static final float CLEAR_STEP = 0.28f;
    static final float LAND_TIME = 0.16f;

    /** 难度：简单每批 1 颗；一般最多 2 颗；困难按批次数 1→2→3 颗。 */
    static final int DIFF_EASY = 0;
    static final int DIFF_NORMAL = 1;
    static final int DIFF_HARD = 2;
    static final int DIFF_COUNT = 3;
    static final String[] DIFF_NAMES = {"简单", "一般", "困难"};

    static final int STATE_READY = 0;
    static final int STATE_RUNNING = 1;
    static final int STATE_GAME_OVER = 2;

    static final int SOUND_NONE = 0;
    static final int SOUND_CLEAR = 1;
    static final int SOUND_CHAIN = 2;
    static final int SOUND_GAME_OVER = 3;
    static final int SOUND_START = 4;
    static final int SOUND_LAND = 5;

    static final float FALL_SPEED = 150f;      // 固定落速，不随分数增加
    static final float FAST_FALL = 260f;       // 按住 OK 临时加速
    static final float SPAWN_HOLD = 1.0f;      // 每批生成后在外圈停留 1s 再下落
    static final float SPAWN_GAP = 0.15f;      // 前批落地后到下一批排队出现的间隔

    // 几何：用 apothem（中心到边的距离）表示层半径
    static final float CX = 640f;
    static final float CY = 360f;
    static final float INNER_APOTHEM = 64f;    // 内圈小六边形
    static final float OUTER_APOTHEM = 280f;   // 外圈安全线
    static final float LAYER_THICK = (OUTER_APOTHEM - INNER_APOTHEM) / LAYERS; // 24
    static final float SPAWN_R = OUTER_APOTHEM + 56f; // Keep the entire tile inside the 720px viewport.
    static final float COS30 = 0.8660254f;

    static final class Block {
        int baseSlot;   // 0..5，屏幕坐标下的相邻下落轨道
        float radius;   // apothem 距离，沿轨道向内减
        float hold;     // 本块在外圈停留的剩余时间
        int color;
        boolean active;
    }

    final int[] grid = new int[SLOT_COUNT * LAYERS]; // -1 空，0..5 颜色
    final int[] slotCount = new int[SLOT_COUNT];
    final Block[] blocks = new Block[MAX_BLOCKS];
    final int[] spawnFree = new int[MAX_BATCH];
    int blockCount;

    int difficulty = DIFF_NORMAL;
    int webRotation;   // 左右键旋转整个蛛网与已落色块；相对屏幕转过的 60° 步数
    int batchIndex;
    float spawnTimer;
    int state;
    int score;
    int bestScore;
    int pendingSound;
    float gameOverTimer;
    int gainAmount;    // 最近一次消除得分，用于蛛网中心的 "+20 消除" 提示
    float gainTimer;
    float rotationOffset; // Visual easing only; input and collision use webRotation immediately.
    float clock;
    final float[] landTimers = new float[SLOT_COUNT];
    final int[] collapseFrom = new int[SLOT_COUNT * LAYERS];
    boolean clearing;
    boolean clearRemoved;
    float clearTimer;
    int chainCount;
    int chainGain;

    final int[] matchIdx = new int[3];

    final Random rng = new Random(20261226L);

    GameCore() {
        for (int i = 0; i < MAX_BLOCKS; i++) {
            blocks[i] = new Block();
        }
        reset(0L);
    }

    void reset(long seed) {
        webRotation = 0;
        batchIndex = 0;
        spawnTimer = 0f;
        state = STATE_READY;
        score = 0;
        pendingSound = SOUND_NONE;
        gameOverTimer = 0f;
        gainAmount = 0;
        gainTimer = 0f;
        rotationOffset = 0f;
        clock = 0f;
        clearing = false;
        clearRemoved = false;
        clearTimer = 0f;
        chainCount = 0;
        chainGain = 0;
        for (int s = 0; s < SLOT_COUNT; s++) {
            slotCount[s] = 0;
            landTimers[s] = 0f;
        }
        for (int i = 0; i < grid.length; i++) {
            grid[i] = -1;
        }
        for (int i = 0; i < MAX_BLOCKS; i++) {
            blocks[i].active = false;
            blocks[i].hold = 0f;
        }
        blockCount = 0;
        rng.setSeed(seed == 0L ? 20261226L : seed);
    }

    void startGame() {
        if (state == STATE_READY) {
            state = STATE_RUNNING;
            pendingSound = SOUND_START;
            spawnTimer = 0f;
            batchIndex = 0;
        }
    }

    void setDifficulty(int diff) {
        difficulty = Math.max(DIFF_EASY, Math.min(DIFF_HARD, diff));
    }

    /** 左右键旋转整个蛛网与已落色块，下落色块保持屏幕轨道不动。 */
    void rotateStep(int dir) {
        if (state != STATE_RUNNING) {
            return;
        }
        webRotation = (webRotation + dir + SLOT_COUNT) % SLOT_COUNT;
        rotationOffset -= dir * 60f;
    }

    void update(float dt, boolean confirm) {
        clock = (clock + dt) % 100f;
        float turn = 720f * dt;
        rotationOffset = rotationOffset > 0f ? Math.max(0f, rotationOffset - turn)
                : Math.min(0f, rotationOffset + turn);
        for (int s = 0; s < SLOT_COUNT; s++) {
            landTimers[s] = Math.max(0f, landTimers[s] - dt);
        }
        if (gainTimer > 0f) {
            gainTimer = Math.max(0f, gainTimer - dt);
        }
        if (state == STATE_READY) {
            if (confirm) {
                startGame();
            }
            return;
        }
        if (state == STATE_GAME_OVER) {
            gameOverTimer += dt;
            return;
        }
        // Replay each clear and inward collapse before moving the next falling block.
        // Rotation remains available throughout; pause freezes this same simulation clock.
        if (clearing) {
            updateClear(dt);
            return;
        }

        float speed = confirm ? FAST_FALL : FALL_SPEED;

        // 前一批全部落地后，下一批才排队出现在最外圈；画面不暂停，期间仍可旋转蛛网
        if (blockCount == 0) {
            spawnTimer -= dt;
            if (spawnTimer <= 0f) {
                if (spawnBatch()) {
                    spawnTimer = SPAWN_GAP;
                } else {
                    spawnTimer = 0.2f;
                }
            }
            return;
        }

        for (int i = 0; i < blockCount; i++) {
            Block b = blocks[i];
            if (!b.active) {
                continue;
            }
            // 只让刚出现的这批块在外圈停留 1s；OK 加速不跳过停留
            if (b.hold > 0f) {
                b.hold -= dt;
                continue;
            }
            b.radius -= speed * dt;

            // 下落轨道按屏幕坐标固定，落槽时换算到旋转后的蛛网槽位
            int gridSlot = (b.baseSlot - webRotation + SLOT_COUNT) % SLOT_COUNT;
            float surface = INNER_APOTHEM + slotCount[gridSlot] * LAYER_THICK;

            // 块内沿碰到当前堆叠外表面就落槽
            if (b.radius - LAYER_THICK * 0.5f <= surface) {
                landBlock(i, gridSlot);
                if (state == STATE_GAME_OVER) {
                    return;
                }
                if (clearing) return;
            }
        }
    }

    /**
     * 每批颗数由难度决定（同批屏幕轨道相邻、同时下落）：
     * 简单恒为 1 颗；一般前 3 批 1 颗、之后 2 颗；困难前 3 批 1 颗、第 4~6 批 2 颗、之后 3 颗。
     */
    private boolean spawnBatch() {
        int batchSize;
        if (difficulty == DIFF_EASY) {
            batchSize = 1;
        } else if (difficulty == DIFF_NORMAL) {
            batchSize = batchIndex < SINGLE_BATCH_TURNS ? 1 : 2;
        } else if (batchIndex < SINGLE_BATCH_TURNS) {
            batchSize = 1;
        } else if (batchIndex < DOUBLE_BATCH_TURNS) {
            batchSize = 2;
        } else {
            batchSize = MAX_BATCH;
        }

        int count = 0;
        for (int i = 0; i < blockCount && count < batchSize; i++) {
            if (!blocks[i].active) {
                spawnFree[count++] = i;
            }
        }
        while (count < batchSize && blockCount < MAX_BLOCKS) {
            spawnFree[count++] = blockCount++;
        }
        if (count < batchSize) {
            return false;
        }

        int startSlot = rng.nextInt(SLOT_COUNT);
        // 尽量避开已有活跃块的轨道；实在避不开就允许重叠
        for (int tries = 0; tries < SLOT_COUNT; tries++) {
            boolean conflict = false;
            for (int k = 0; k < batchSize; k++) {
                int slot = (startSlot + k) % SLOT_COUNT;
                for (int i = 0; i < blockCount; i++) {
                    Block b = blocks[i];
                    if (b.active && b.baseSlot == slot) {
                        conflict = true;
                        break;
                    }
                }
                if (conflict) {
                    break;
                }
            }
            if (!conflict) {
                break;
            }
            startSlot = (startSlot + 1) % SLOT_COUNT;
        }

        for (int k = 0; k < batchSize; k++) {
            Block b = blocks[spawnFree[k]];
            b.active = true;
            b.baseSlot = (startSlot + k) % SLOT_COUNT;
            b.radius = SPAWN_R;
            b.hold = SPAWN_HOLD;
            b.color = rng.nextInt(COLOR_COUNT); // 同批位置相邻，颜色各自随机
        }
        batchIndex++;
        return true;
    }

    private void landBlock(int index, int slot) {
        Block b = blocks[index];
        if (slotCount[slot] >= LAYERS) {
            state = STATE_GAME_OVER;
            pendingSound = SOUND_GAME_OVER;
            return;
        }
        grid[slot * LAYERS + slotCount[slot]] = b.color;
        slotCount[slot]++;
        landTimers[slot] = LAND_TIME;
        b.active = false;
        while (blockCount > 0 && !blocks[blockCount - 1].active) {
            blockCount--;
        }
        pendingSound = SOUND_LAND;
        resolveMatches();
    }

    private void resolveMatches() {
        chainCount = 0;
        chainGain = 0;
        beginClear();
    }

    private void beginClear() {
        clearing = findMatch();
        if (!clearing) return;
        clearRemoved = false;
        clearTimer = 0f;
    }

    private void updateClear(float dt) {
        clearTimer += dt;
        if (!clearRemoved && clearTimer >= CLEAR_FLASH) {
            for (int i = 0; i < 3; i++) grid[matchIdx[i]] = -1;
            compressAll();
            clearRemoved = true;
            chainCount++;
            chainGain += 10 * chainCount;
            score += 10 * chainCount;
            bestScore = Math.max(bestScore, score);
            gainAmount = chainGain;
            gainTimer = 1.1f;
            pendingSound = chainCount > 1 ? SOUND_CHAIN : SOUND_CLEAR;
        }
        if (clearTimer >= CLEAR_STEP) beginClear();
    }

    int landingSlot(Block block) {
        return (block.baseSlot - webRotation + SLOT_COUNT) % SLOT_COUNT;
    }

    int nextBatchSize() {
        if (difficulty == DIFF_EASY || batchIndex < SINGLE_BATCH_TURNS) return 1;
        return difficulty == DIFF_NORMAL || batchIndex < DOUBLE_BATCH_TURNS ? 2 : 3;
    }

    boolean batchUpgradeSoon() {
        return difficulty != DIFF_EASY && (batchIndex == SINGLE_BATCH_TURNS
                || (difficulty == DIFF_HARD && batchIndex == DOUBLE_BATCH_TURNS));
    }

    /**
     * 匹配规则：
     * 1) 横着吃：同一层相邻三条边同色
     * 2) 竖着吃：同一条边相邻三层同色
     * 3) 2+1：中心块横向连 1 块、纵向连 1 块，三块同色
     */
    private boolean findMatch() {
        // 横着吃
        for (int k = 0; k < LAYERS; k++) {
            for (int s = 0; s < SLOT_COUNT; s++) {
                int c = grid[s * LAYERS + k];
                if (c < 0) {
                    continue;
                }
                int s2 = (s + 1) % SLOT_COUNT;
                int s3 = (s + 2) % SLOT_COUNT;
                if (grid[s2 * LAYERS + k] == c && grid[s3 * LAYERS + k] == c) {
                    matchIdx[0] = s * LAYERS + k;
                    matchIdx[1] = s2 * LAYERS + k;
                    matchIdx[2] = s3 * LAYERS + k;
                    return true;
                }
            }
        }

        // 竖着吃
        for (int s = 0; s < SLOT_COUNT; s++) {
            int base = s * LAYERS;
            for (int k = 0; k <= LAYERS - 3; k++) {
                int c = grid[base + k];
                if (c < 0) {
                    continue;
                }
                if (grid[base + k + 1] == c && grid[base + k + 2] == c) {
                    matchIdx[0] = base + k;
                    matchIdx[1] = base + k + 1;
                    matchIdx[2] = base + k + 2;
                    return true;
                }
            }
        }

        // 2+1：中心块横连 1 块、竖连 1 块
        for (int s = 0; s < SLOT_COUNT; s++) {
            for (int k = 0; k < LAYERS; k++) {
                int c = grid[s * LAYERS + k];
                if (c < 0) {
                    continue;
                }
                for (int ds = -1; ds <= 1; ds += 2) {
                    int hs = (s + ds + SLOT_COUNT) % SLOT_COUNT;
                    if (grid[hs * LAYERS + k] != c) {
                        continue;
                    }
                    for (int dk = -1; dk <= 1; dk += 2) {
                        int vk = k + dk;
                        if (vk < 0 || vk >= LAYERS) {
                            continue;
                        }
                        if (grid[s * LAYERS + vk] == c) {
                            matchIdx[0] = s * LAYERS + k;
                            matchIdx[1] = hs * LAYERS + k;
                            matchIdx[2] = s * LAYERS + vk;
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    /** 每条边消除后向内压缩，保持从内向外连续堆叠。 */
    private void compressAll() {
        for (int s = 0; s < SLOT_COUNT; s++) {
            int base = s * LAYERS;
            int w = 0;
            for (int k = 0; k < LAYERS; k++) {
                int c = grid[base + k];
                if (c >= 0) {
                    collapseFrom[base + w] = k;
                    if (w != k) {
                        grid[base + w] = c;
                        grid[base + k] = -1;
                    }
                    w++;
                }
            }
            slotCount[s] = w;
        }
    }

    int consumeSound() {
        int s = pendingSound;
        pendingSound = SOUND_NONE;
        return s;
    }
}
