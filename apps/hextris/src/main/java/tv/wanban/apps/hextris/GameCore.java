package tv.wanban.apps.hextris;

import java.util.Random;

final class GameCore {
    static final int SLOT_COUNT = 6;
    static final int SLOT_CAP = 3;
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

    static final float ROT_SPEED = 130f;
    static final float FALL_SPEED = 105f;     // 固定下落速度，不随分数增加
    static final float FAST_FALL = 230f;      // 按住 OK 临时加速
    static final float SPAWN_INTERVAL = 1.20f;

    // 几何：中心 640,360；内部小六边形半径 110；外圈安全线半径 280
    static final float CX = 640f;
    static final float CY = 360f;
    static final float INNER_R = 110f;
    static final float OUTER_R = 280f;
    static final float APOTHEM_FACTOR = 0.8660254f;
    static final float INNER_APOTHEM = INNER_R * APOTHEM_FACTOR; // ≈95.26
    static final float SLOT_THICK = 32f;
    static final float SPAWN_R = OUTER_R + 40f;

    static final class Block {
        int dirIndex;   // 0..5，世界方向：-90 + i*60
        float radius;
        int color;
        boolean active;
    }

    final int[] slotColor = new int[SLOT_COUNT * SLOT_CAP];
    final int[] slotCount = new int[SLOT_COUNT];
    final Block[] blocks = new Block[MAX_BLOCKS];
    int blockCount;

    float boardAngle;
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
        boardAngle = 0f;
        spawnTimer = 0f;
        state = STATE_READY;
        score = 0;
        pendingSound = SOUND_NONE;
        gameOverTimer = 0f;
        for (int s = 0; s < SLOT_COUNT; s++) {
            slotCount[s] = 0;
            for (int k = 0; k < SLOT_CAP; k++) {
                slotColor[s * SLOT_CAP + k] = 0;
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

    void update(float dt, boolean left, boolean right, boolean confirm) {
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

        int dir = (right ? 1 : 0) - (left ? 1 : 0);
        if (dir != 0) {
            boardAngle += dir * ROT_SPEED * dt;
            boardAngle %= 360f;
            if (boardAngle < 0f) {
                boardAngle += 360f;
            }
        }

        // 落速恒定，不随分数增加；只通过并发条数增加难度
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

            int slot = computeSlot(b.dirIndex);
            float surfaceR = INNER_APOTHEM + slotCount[slot] * SLOT_THICK;

            // 块的径向中心碰到当前槽的外表面即判定落地
            if (b.radius - SLOT_THICK * 0.5f <= surfaceR) {
                landBlock(i, slot);
                if (state == STATE_GAME_OVER) {
                    return;
                }
                i--;
            }
        }
    }

    private int maxActiveFalling() {
        // 开始 1 条；分数高了只加并发条数，不加落速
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

        // 尽量避开当前已有下落块的方向，避免多条完全重叠
        int dirIndex = rng.nextInt(SLOT_COUNT);
        int active = activeFallingCount();
        if (active > 0) {
            for (int tries = 0; tries < SLOT_COUNT; tries++) {
                boolean used = false;
                for (int i = 0; i < blockCount; i++) {
                    Block b = blocks[i];
                    if (b.active && b.dirIndex == dirIndex) {
                        used = true;
                        break;
                    }
                }
                if (!used) {
                    break;
                }
                dirIndex = (dirIndex + 1) % SLOT_COUNT;
            }
        }

        Block b = blocks[free];
        b.active = true;
        b.dirIndex = dirIndex;
        b.radius = SPAWN_R;
        b.color = rng.nextInt(COLOR_COUNT);
        return true;
    }

    private void landBlock(int index, int slot) {
        Block b = blocks[index];
        if (slotCount[slot] >= SLOT_CAP) {
            state = STATE_GAME_OVER;
            pendingSound = SOUND_GAME_OVER;
            return;
        }
        slotColor[slot * SLOT_CAP + slotCount[slot]] = b.color;
        slotCount[slot]++;
        b.active = false;
        while (blockCount > 0 && !blocks[blockCount - 1].active) {
            blockCount--;
        }
        pendingSound = SOUND_LAND;
        resolveMatches();
    }

    private int computeSlot(int dirIndex) {
        // 世界方向：-90 + dirIndex*60；六边形边法线也以 -90 为 0 号边
        float worldAngle = -90f + dirIndex * 60f;
        float rel = worldAngle - boardAngle;
        rel = ((rel % 360f) + 360f) % 360f;
        int slot = (int) Math.round(rel / 60f);
        if (slot >= SLOT_COUNT) {
            slot -= SLOT_COUNT;
        }
        return slot;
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
        return slotColor[slot * SLOT_CAP + n - 1];
    }

    int consumeSound() {
        int s = pendingSound;
        pendingSound = SOUND_NONE;
        return s;
    }
}