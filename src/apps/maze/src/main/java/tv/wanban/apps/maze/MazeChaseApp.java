package tv.wanban.apps.maze;

import android.graphics.Canvas;
import android.view.KeyEvent;

import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;
import tv.wanban.sdk.InputEvent;
import tv.wanban.sdk.InputTarget;

/**
 * 迷宫追逐 · DEX 小应用入口（SDK v1）。
 *
 * <p>清单 id {@code tv.wanban.maze}，入口类即本类。玩法本体在 {@link MazeChaseGame}，
 * 本类只做 SDK v1 生命周期 / 语义动作 token 到游戏内部按键码的适配。
 */
public final class MazeChaseApp implements GameApp, InputTarget {
    private final AppContext ctx;
    private final MazeChaseGame game = new MazeChaseGame();

    public MazeChaseApp(AppContext ctx) {
        this.ctx = ctx;
    }

    @Override public void start(long now) { game.start(); }

    @Override public void draw(Canvas canvas, long now) { game.draw(canvas, now); }

    @Override public boolean onKeyDown(String action, long now) {
        int key = keyCode(action);
        return key >= 0 && game.onKey(key);
    }

    @Override public boolean onKeyUp(String action, long now) { return false; }

    @Override public boolean onInput(InputEvent event) {
        if (event == null || event.phase != InputEvent.DOWN) return false;
        return onKeyDown(event.action, event.timeMs);
    }

    @Override public void pause(long now) { }

    @Override public void resume(long now) { }

    @Override public void stop() { }

    private static int keyCode(String action) {
        if (InputActions.MOVE_UP.equals(action)) return KeyEvent.KEYCODE_DPAD_UP;
        if (InputActions.MOVE_DOWN.equals(action)) return KeyEvent.KEYCODE_DPAD_DOWN;
        if (InputActions.MOVE_LEFT.equals(action)) return KeyEvent.KEYCODE_DPAD_LEFT;
        if (InputActions.MOVE_RIGHT.equals(action)) return KeyEvent.KEYCODE_DPAD_RIGHT;
        if (InputActions.CONFIRM.equals(action)) return KeyEvent.KEYCODE_DPAD_CENTER;
        return -1;
    }
}
