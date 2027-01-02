package tv.wanban.apps.hextd;

import android.graphics.Canvas;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;

public final class HexTdApp implements GameApp {
    private final HexTdGame game;

    public HexTdApp(AppContext ctx) {
        this.game = new HexTdGame(ctx);
    }

    @Override public void start(long now) { game.start(now); }
    @Override public void draw(Canvas canvas, long now) { game.draw(canvas, now); }
    @Override public boolean onKeyDown(String action, long now) { return game.onKeyDown(action, now); }
    @Override public boolean onKeyUp(String action, long now) { return game.onKeyUp(action, now); }
    @Override public void pause(long now) { game.pause(now); }
    @Override public void resume(long now) { game.resume(now); }
    @Override public void stop() { game.stop(); }
}