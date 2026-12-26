package tv.wanban.apps.hextris;

import java.util.Random;

final class GameCore {
    static final int SLOT_COUNT = 6;
    static final int SLOT_CAP = 3;
    static final int MAX_BLOCKS = 16;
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

    static final float ROT_SPEED = 120f;
    static final float BASE_FALL = 75f;
    static final float FAST_FALL = 190f;
    static final float SPAWN_BASE = 1.15f;
    static final float SPAWN_MIN = 0.70f;

    // 安全圈放大：六边形 230，槽位半径 265，落槽判定 290
    static final float INNER_R = 290f;
    static final float OUTER_R = 430f;

    static final class Block {
        int dirIndex;   // 0..5，世界方向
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
            spawnTimer = 0f;   // 下一帧只生成第一个块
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

        float speed = confirm ? FAST_FALL : baseFallSpeed();

        spawnTimer -= dt;
        if (spawnTimer <= 0f) {
            if (activeFallingCount() < maxActiveFalling()) {
                spawnBlock();
                spawnTimer = spawnInterval();
            } else {
                // 前一个没落完，不重复生成，稍后再检查
                spawnTimer = 0.08f;
            }
        }

        for (int i = 0; i < blockCount; i++) {
            Block b = blocks[i];
            if (!b.active) {
                continue;
            }
            b.radius -= speed * dt;
            if (b.radius <= INNER_R) {
                landBlock(i);
                if (state == STATE_GAME_OVER) {
                    return;
                }
                i--;
            }
        }
    }

    private float baseFallSpeed() {
        return BASE_FALL + Math.min(70f, score * 0.12f);
    }

    private float spawnInterval() {
        return Math.max(SPAWN_MIN, SPAWN_BASE - score * 0.0015f);
    }

    private int maxActiveFalling() {
        // 前期一次只落一个，分数高了才允许两个
        return score >= 200 ? 2 : 1;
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

    private void spawnBlock() {
        int slot = -1;
        for (int i = 0; i < blockCount; i++) {
            if (!blocks[i].active) {
                slot = i;
                break;
            }
        }
        if (slot < 0) {
            if (blockCount >= MAX_BLOCKS) {
                return;
            }
            slot = blockCount++;
        }
        Block b = blocks[slot];
        b.active = true;
        b.dirIndex = rng.nextInt(SLOT_COUNT);
        b.radius = OUTER_R;
        b.color = rng.nextInt(COLOR_COUNT);
    }

    private void landBlock(int index) {
        Block b = blocks[index];
        int slot = computeSlot(b.dirIndex);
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
        resolveMatches();
    }

    private int computeSlot(int dirIndex) {
        float worldAngle = dirIndex * 60f;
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