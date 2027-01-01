package tv.wanban.apps.dianbing;

/** Values for the 0.1.3 dispatch-and-return playtest. */
public final class GameConfig {
    private GameConfig() {}
    public static final int LANES = 5, TOTAL_CAP = 45;
    public static final int MAX_ENEMIES = 24, MAX_RESCUES = 16, MAX_TEXTS = 16;
    public static final float ROUND_SECONDS = 90f;
    public static final float ENEMY_SPEED = 280f, SQUAD_X = 400f, SPAWN_X = 1340f;
    public static final float MOVE_SPEED = 850f, PARTY_SPEED = 520f;
    public static final float MISSION_SECONDS = 4f, RETURN_SECONDS = .8f;
    public static final float[] LANE_Y = {140f, 250f, 360f, 470f, 580f};
    public static final int BG = 0xFF14110F, HUD_BG = 0xFF0F0D0B, LANE_BG = 0xFF1D1915;
    public static final int LINE = 0xFF3B332B, SQUAD = 0xFF2FBF9F, SQUAD_DARK = 0xFF12463D;
    public static final int ENEMY = 0xFFD9483B, ENEMY_DARK = 0xFF4A1B17;
    public static final int GOLD = 0xFFE0B84C, TEXT = 0xFFE8E0D0, TEXT_DIM = 0xFFB0A89A;
    public static final int PLUS = 0xFF6FE07A, MINUS = 0xFFE0645A;
    public static final int SCRIM = 0xE6000000, PANEL = 0xFF241E19;
}
