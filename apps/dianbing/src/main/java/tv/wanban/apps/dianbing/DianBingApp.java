package tv.wanban.apps.dianbing;

import android.graphics.Canvas;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;

public final class DianBingApp implements GameApp {
    private final AppContext ctx;
    final TroopGame game = new TroopGame();
    private final GameRenderer renderer = new GameRenderer();
    private long lastFrame;
    private boolean paused, confirmHeld;
    public DianBingApp(AppContext ctx) { this.ctx = ctx; }
    @Override public void start(long now) {
        game.reset(ctx.bestScore()); lastFrame = now; paused = confirmHeld = false;
    }
    @Override public void draw(Canvas canvas, long now) {
        float dt = Math.min(.05f, Math.max(0f, (now - lastFrame) / 1000f)); lastFrame = now;
        if (!paused) game.update(dt);
        renderer.render(canvas, game);
    }
    @Override public boolean onKeyDown(String action, long now) {
        if (paused) return false;
        if (InputActions.MOVE_UP.equals(action)) { game.shift(-1); return true; }
        if (InputActions.MOVE_DOWN.equals(action)) { game.shift(1); return true; }
        if (InputActions.CONFIRM.equals(action)) {
            if (!confirmHeld) { confirmHeld = true; game.confirm(); } return true;
        }
        return false;
    }
    @Override public boolean onKeyUp(String action, long now) {
        if (InputActions.CONFIRM.equals(action)) { confirmHeld = false; return true; } return false;
    }
    @Override public void pause(long now) { paused = true; confirmHeld = false; }
    @Override public void resume(long now) { paused = false; lastFrame = now; confirmHeld = false; }
    @Override public void stop() { if (game.best > 0) ctx.submitScore(game.best); }
}
