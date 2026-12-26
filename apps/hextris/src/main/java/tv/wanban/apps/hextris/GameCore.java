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

    static final class Block {
        int baseSlot;   // 随机基准轨道 0..5
        float radius;   // apothem 距离，沿轨道向内减
        int color;
        boolean active;
    }

    final int[] slotColor = new int[SLOT_COUNT * LAYERS];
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
            for (int k = 0; k < LAYERS; k++) {
                slotColor[s * LAYERS + k] = 0;
            }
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
                if (slotCount[slot] >= LAYERS) {
                    // 9 层已满还落：填充会超出外圈，失败
                    state = STATE_GAME_OVER;
                    pendingSound = SOUND_GAME_OVER;
                    return;
                }
                slotColor[slot * LAYERS + slotCount[slot]] = b.color;
                slotCount[slot]++;
                b.active = false;
                while (blockCount > 0 && !blocks[blockCount - 1].active) {
                    blockCount--;
                }
                pendingSound = SOUND_LAND;
                resolveMatches();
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

    private void resolveMatches() {
        int chain = 0;
        while (chain < MAX_CHAIN) {
            int found = findMatch();
            if (found < 0) {
                break;
            }
            for (int k = 0; k < 3; k++) {
                int s = (found + k) % SLOT_COUNT;
                if (slotCount[s] > 0) {
                    slotCount[s]--;
                }
            }
            chain++;
            score += 10 * chain;
            pendingSound = (chain >= 2) ? SOUND_CHAIN : SOUND_CLEAR;
        }
        if (score > bestScore) {
            bestScore = score;
        }
    }

    private int findMatch() {
        for (int start = 0; start < SLOT_COUNT; start++) {
            int c = topColor(start);
            if (c < 0) {
                continue;
            }
            if (topColor((start + 1) % SLOT_COUNT) == c
                    && topColor((start + 2) % SLOT_COUNT) == c) {
                return start;
            }
        }
        return -1;
    }

    private int topColor(int slot) {
        int n = slotCount[slot];
        if (n <= 0) {
            return -1;
        }
        return slotColor[slot * LAYERS + n - 1];
    }

    int consumeSound() {
        int s = pendingSound;
        pendingSound = SOUND_NONE;
        return s;
    }
}