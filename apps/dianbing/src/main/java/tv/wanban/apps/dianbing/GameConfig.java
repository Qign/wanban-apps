package tv.wanban.apps.dianbing;

public final class GameConfig {
    private GameConfig() {}

    public static final int LANES = 5;
    public static final int MAX_SQUADS = 3;
    public static final int MAX_ENEMIES = 24;
    public static final int MAX_BUSHES = 24;
    public static final int MAX_TEXTS = 16;

    public static final float ENEMY_SPEED = 280f;
    public static final float SQUAD_X = 400f;
    public static final float ENEMY_SPAWN_X = 1340f;
    public static final float COLLIDE_LEFT = 360f;
    public static final float COLLIDE_RIGHT = 430f;
    public static final long INVULN_MS = 500L;

    public static final int TOTAL_CAP = 45;
    public static final int SQUAD_CAP = 20;

    public static final float[] LANE_Y = { 140f, 250f, 360f, 470f, 580f };

    // 普通敌队档位
    public static final float[] ENEMY_INTERVAL = { 3.0f, 2.4f, 2.0f, 1.7f, 1.5f };
    public static final int[] ENEMY_MIN = { 3, 5, 8, 12, 15 };
    public static final int[] ENEMY_MAX = { 6, 10, 15, 20, 25 };
    public static final float[] BUSH_INTERVAL = { 1.6f, 1.8f, 2.0f, 2.3f, 2.6f };

    // 拆队阈值：随进程提高
    public static final int[] SPLIT_TWO = { 6, 8, 10, 12, 15 };
    public static final int[] SPLIT_THREE = { 15, 18, 22, 26, 30 };

    // 合围清扫
    public static final float SWEEP_INTERVAL = 60f;
    public static final float SWEEP_WARNING = 3f;
    public static final int MAX_SWEEP_TOTAL = 20;

    public static int tier(float elapsed) {
        if (elapsed < 30f) return 0;
        if (elapsed < 60f) return 1;
        if (elapsed < 90f) return 2;
        if (elapsed < 120f) return 3;
        return 4;
    }

    public static final int BG = 0xFF14110F;
    public static final int HUD_BG = 0xFF0F0D0B;
    public static final int LANE_BG = 0xFF1D1915;
    public static final int LINE = 0xFF3B332B;

    public static final int SQUAD = 0xFF2FBF9F;
    public static final int SQUAD_DARK = 0xFF12463D;
    public static final int ENEMY = 0xFFD9483B;
    public static final int ENEMY_DARK = 0xFF4A1B17;

    public static final int GOLD = 0xFFE0B84C;
    public static final int TEXT = 0xFFE8E0D0;
    public static final int TEXT_DIM = 0xFFB0A89A;

    public static final int GREEN = 0xFF5FBF6A;
    public static final int BROWN = 0xFF8A5A3A;
    public static final int MIST = 0xFF7D93A8;

    public static final int SCRIM = 0xCC000000;
    public static final int PANEL = 0xFF241E19;

    public static final int PLUS = 0xFF6FE07A;
    public static final int MINUS = 0xFFE0645A;
}