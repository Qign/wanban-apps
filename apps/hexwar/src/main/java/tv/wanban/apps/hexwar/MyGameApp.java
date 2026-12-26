package tv.wanban.apps.hexwar;

import android.graphics.Canvas;

import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputEvent;
import tv.wanban.sdk.InputTarget;

/**
 * 六角战棋 · DEX 小应用入口（SDK v1）。
 *
 * <p>清单 id {@code tv.wanban.hexwar}，入口类即本类。玩法本体在 {@link MyGame}，
 * 本类只做 SDK v1 生命周期与语义动作 token 到玩法回调的适配。
 */
public final class MyGameApp implements GameApp, InputTarget {
    private final MyGame game;

    public MyGameApp(AppContext ctx) {
        this.game = new MyGame(ctx);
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
        if (event == null) return false;
        if (event.phase == InputEvent.DOWN) return game.onKeyDown(event.action, event.timeMs);
        if (event.phase == InputEvent.UP) return game.onKeyUp(event.action, event.timeMs);
        return false;
    }
}
