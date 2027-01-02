package tv.wanban.apps.hexwar;

import android.graphics.Canvas;

import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputEvent;
import tv.wanban.sdk.InputTarget;

/**
 * 远征小队 · DEX 小应用入口（SDK v1）。
 *
 * <p>清单 id {@code tv.wanban.hexwar}，入口类即本类。玩法本体在 {@link HexWarGame}，
 * 本类只做 SDK v1 生命周期和归一化输入的适配。
 */
public final class MyGameApp implements GameApp, InputTarget {
    private final HexWarGame game;

    public MyGameApp(AppContext ctx) {
        this.game = new HexWarGame(ctx);
    }

    @Override public void start(long now) {
        game.reset(now);
    }

    @Override public void draw(Canvas canvas, long now) {
        game.frame(canvas, now);
    }

    @Override public boolean onKeyDown(String action, long now) {
        return game.onKeyDown(action, now);
    }

    @Override public boolean onKeyUp(String action, long now) {
        return game.onKeyUp(action, now);
    }

    @Override public void pause(long now) {
        game.onPause(now);
    }

    @Override public void resume(long now) {
        game.onResume(now);
    }

    @Override public void stop() {
        game.onStop();
    }

    @Override public boolean onInput(InputEvent event) {
        return game.onInput(event);
    }

    @Override public void releaseInputs() { game.releaseInputs(); }
}
