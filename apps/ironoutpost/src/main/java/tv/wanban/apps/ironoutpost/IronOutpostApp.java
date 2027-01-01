package tv.wanban.apps.ironoutpost;

import android.graphics.Canvas;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;

/** SDK v1 entry; keeps the original application identity and host pause contract. */
public final class IronOutpostApp implements GameApp {
    private final AppContext ctx;
    final IronOutpostGame game = new IronOutpostGame();
    private boolean wasOver;
    public IronOutpostApp(AppContext ctx) { this.ctx = ctx; }
    @Override public void start(long now) { wasOver = false; game.resetForStart(); }
    @Override public void draw(Canvas canvas, long now) {
        game.draw(canvas, now);
        boolean over = game.isGameOver();
        if (over && !wasOver) ctx.submitScore(game.scoreValue());
        wasOver = over;
    }
    @Override public boolean onKeyDown(String action, long now) { return game.onAction(action, true); }
    @Override public boolean onKeyUp(String action, long now) { return game.onAction(action, false); }
    @Override public void pause(long now) { game.setHostPaused(true); }
    @Override public void resume(long now) { game.setHostPaused(false); }
    @Override public void stop() { if (game.isGameOver()) ctx.submitScore(game.scoreValue()); }
}
