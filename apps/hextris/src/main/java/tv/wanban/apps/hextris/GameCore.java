package tv.wanban.apps.hextris;

import java.util.Random;

final class GameCore {
    static final int SLOT_COUNT = 6;
    static final int LAYERS = 9;
    static final int MAX_BLOCKS = 24;
    static final int MAX_CHAIN = 3;
    static final int COLOR_COUNT = 6;
    static final int MAX_BATCH = 4;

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
    static final float SPAWN_INTERVAL = 2.0f;  // 固定批次间隔 t

    // 几何：用 apothem（中心到边的距离）表示层半径
    static final float CX = 640f;
    static final float CY = 360f;
    static final float INNER_APOTHEM = 64f;    // 内圈小六边形
    static final float OUTER_APOTHEM = 280f;   // 外圈安全线
    static final float LAYER_THICK = (OUTER_APOTHEM - INNER_APOTHEM) / LAYERS; // 24
    static final float SPAWN_R = OUTER_APOTHEM + 70f;
    static final float COS30 = 0.8660254f;

    static final class Block {
        int baseSlot;   // 0..5，批次内相邻轨道
        float radius;   // apothem 距离，沿轨道向内减
        int color;
        boolean active;
    }

    final int[] grid = new int[SLOT_COUNT * LAYERS]; // -1 空，0..5 颜色
    final int[] slotCount = new int[SLOT_COUNT];
    final Block[] blocks = new Block[MAX_BLOCKS];
    final int[] spawnFree = new int[MAX_BATCH];
    int blockCount;

    int trackOffset;   // 左右键改变的全局轨道偏移；实际槽 = (baseSlot + trackOffset) % 6
    int batchIndex;
    float spawnTimer;
    int state;
    int score;
    int bestScore;
    int pendingSound;
    float gameOverTimer;

    final int[] matchIdx = new int[3];

    final Random rng = new Random(20261226L);

    GameCore() {
        for (int i = 0; i < MAX_BLOCKS; i++) {
            blocks[i] = new Block();
        }
        reset(0L);
    }

    void reset(long seed) {
        trackOffset = 0;
        batchIndex = 0;
        spawnTimer = 0f;
        state = STATE_READY;
        score = 0;
        pendingSound = SOUND_NONE;
        gameOverTimer = 0f;
        for (int s = 0; s < SLOT_COUNT; s++) {
            slotCount[s] = 0;
        }
        for (int i = 0; i < grid.length; i++) {
            grid[i] = -1;
        }
        for (int i = 0; i < MAX_BLOCKS; i++) {
            blocks[i].active = false;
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

    /** 左右键只切下落色块的轨道，蜘蛛网不动；同批块保持相邻。 */
    void rotateStep(int dir) {
        if (state != STATE_RUNNING) {
            return;
        }
        trackOffset = (trackOffset + dir + SLOT_COUNT) % SLOT_COUNT;
    }

    void update(float dt, boolean confirm) {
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

        float speed = confirm ? FAST_FALL : FALL_SPEED;

        spawnTimer -= dt;
        if (spawnTimer <= 0f) {
            if (spawnBatch()) {
                spawnTimer = SPAWN_INTERVAL;   // t 固定
            } else {
                spawnTimer = 0.2f;
            }
        }

        for (int i = 0; i < blockCount; i++) {
            Block b = blocks[i];
            if (!b.active) {
                continue;
            }
            b.radius -= speed * dt;

            int slot = (b.baseSlot + trackOffset) % SLOT_COUNT;
            float surface = INNER_APOTHEM + slotCount[slot] * LAYER_THICK;

            // 块内沿碰到当前堆叠外表面就落槽
            if (b.radius - LAYER_THICK * 0.5f <= surface) {
                landBlock(i, slot);
                if (state == STATE_GAME_OVER) {
                    return;
                }
            }
        }
    }

    /** 第 1 批 1 颗，之后每批 2、3、4 颗，封顶 4 颗；同批轨道相邻、同时下落。 */
    private boolean spawnBatch() {
        int batchSize = Math.min(MAX_BATCH, batchIndex + 1);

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
        b.active = false;
        while (blockCount > 0 && !blocks[blockCount - 1].active) {
            blockCount--;
        }
        pendingSound = SOUND_LAND;
        resolveMatches();
    }

    private void resolveMatches() {
        int chain = 0;
        while (chain < MAX_CHAIN) {
            if (!findMatch()) {
                break;
            }
            grid[matchIdx[0]] = -1;
            grid[matchIdx[1]] = -1;
            grid[matchIdx[2]] = -1;
            compressAll();
            chain++;
            score += 10 * chain;
            pendingSound = (chain >= 2) ? SOUND_CHAIN : SOUND_CLEAR;
        }
        if (score > bestScore) {
            bestScore = score;
        }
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