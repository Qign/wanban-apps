package tv.wanban.apps.hextris;

import java.util.Random;

final class GameCore {
    static final int SLOT_COUNT = 6;
    static final int LAYERS = 9;
    static final int MAX_BLOCKS = 12;
    static final int MAX_CHAIN = 3;
    static final int COLOR_COUNT = 6;

    static final int STATE_READY = 0;
    static final int STATE_RUNNING = 1;
    static final int STATE_GAME_OVER = 2;

    static final int SOUND_NONE = 0;
    static final int SOUND_CLEAR = 1;
    static final int SOUND_CHAIN = 2;
    static final int SOUND_GAME_OVER = 3;
    static final int SOUND_START = 4;
    static final int SOUND_LAND = 5;

    static final float FALL_SPEED = 90f;       // 固定落速，不随分数增加
    static final float FAST_FALL = 200f;       // 按住 OK 临时加速
    static final float SPAWN_INTERVAL = 1.20f;

    // 几何：用 apothem（中心到边的距离）表示层半径
    static final float CX = 640f;
    static final float CY = 360f;
    static final float INNER_APOTHEM = 64f;    // 内圈小六边形
    static final float OUTER_APOTHEM = 280f;   // 外圈安全线
    static final float LAYER_THICK = (OUTER_APOTHEM - INNER_APOTHEM) / LAYERS; // 24
    static final float SPAWN_R = OUTER_APOTHEM + 70f;
    static final float COS30 = 0.8660254f;

    private static final int[] DIR_S = {1, 0, 1, 1};
    private static final int[] DIR_K = {0, 1, 1, -1};

    static final class Block {
        int baseSlot;   // 随机基准轨道 0..5
        float radius;   // apothem 距离，沿轨道向内减
        int color;
        boolean active;
    }

    final int[] grid = new int[SLOT_COUNT * LAYERS]; // -1 空，0..5 颜色
    final int[] slotCount = new int[SLOT_COUNT];
    final Block[] blocks = new Block[MAX_BLOCKS];
    int blockCount;

    int trackOffset;   // 左右键改变的全局轨道偏移；实际槽 = (baseSlot + trackOffset) % 6
    float spawnTimer;
    int state;
    int score;
    int bestScore;
    int pendingSound;
    float gameOverTimer;

    private int matchIdx1;
    private int matchIdx2;
    private int matchIdx3;

    final Random rng = new Random(20261226L);

    GameCore() {
        for (int i = 0; i < MAX_BLOCKS; i++) {
            blocks[i] = new Block();
        }
        reset(0L);
    }

    void reset(long seed) {
        trackOffset = 0;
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
        }
    }

    /** 左右键只切下落色块的轨道，蜘蛛网不动。 */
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
            if (activeFallingCount() < maxActiveFalling()) {
                if (spawnBlock()) {
                    spawnTimer = SPAWN_INTERVAL;
                } else {
                    spawnTimer = 0.15f;
                }
            } else {
                spawnTimer = 0.10f;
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

    private int maxActiveFalling() {
        if (score >= 300) {
            return 3;
        }
        if (score >= 100) {
            return 2;
        }
        return 1;
    }

    private int activeFallingCount() {
        int n = 0;
        for (int i = 0; i < blockCount; i++) {
            if (blocks[i].active) {
                n++;
            }
        }
        return n;
    }

    private boolean spawnBlock() {
        int free = -1;
        for (int i = 0; i < blockCount; i++) {
            if (!blocks[i].active) {
                free = i;
                break;
            }
        }
        if (free < 0) {
            if (blockCount >= MAX_BLOCKS) {
                return false;
            }
            free = blockCount++;
        }

        int baseSlot = rng.nextInt(SLOT_COUNT);
        if (activeFallingCount() > 0) {
            for (int tries = 0; tries < SLOT_COUNT; tries++) {
                boolean used = false;
                for (int i = 0; i < blockCount; i++) {
                    Block b = blocks[i];
                    if (b.active && b.baseSlot == baseSlot) {
                        used = true;
                        break;
                    }
                }
                if (!used) {
                    break;
                }
                baseSlot = (baseSlot + 1) % SLOT_COUNT;
            }
        }

        Block b = blocks[free];
        b.active = true;
        b.baseSlot = baseSlot;
        b.radius = SPAWN_R;
        b.color = rng.nextInt(COLOR_COUNT);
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
            grid[matchIdx1] = -1;
            grid[matchIdx2] = -1;
            grid[matchIdx3] = -1;
            compressAll();
            chain++;
            score += 10 * chain;
            pendingSound = (chain >= 2) ? SOUND_CHAIN : SOUND_CLEAR;
        }
        if (score > bestScore) {
            bestScore = score;
        }
    }

    /** 任意相邻三格同色：同层环向、同边径向、跨层斜向。 */
    private boolean findMatch() {
        for (int s = 0; s < SLOT_COUNT; s++) {
            for (int k = 0; k < LAYERS; k++) {
                int idx = s * LAYERS + k;
                int c = grid[idx];
                if (c < 0) {
                    continue;
                }
                for (int d = 0; d < 4; d++) {
                    int s2 = (s + DIR_S[d]) % SLOT_COUNT;
                    int k2 = k + DIR_K[d];
                    int s3 = (s + 2 * DIR_S[d]) % SLOT_COUNT;
                    int k3 = k + 2 * DIR_K[d];
                    if (k2 < 0 || k2 >= LAYERS || k3 < 0 || k3 >= LAYERS) {
                        continue;
                    }
                    if (grid[s2 * LAYERS + k2] == c
                            && grid[s3 * LAYERS + k3] == c) {
                        matchIdx1 = idx;
                        matchIdx2 = s2 * LAYERS + k2;
                        matchIdx3 = s3 * LAYERS + k3;
                        return true;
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