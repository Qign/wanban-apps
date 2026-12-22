package tv.wanban.apps.plane;

import android.graphics.Canvas;
import android.view.KeyEvent;

import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;

/**
 * 飞机大战 · DEX 小应用入口（SDK v1）。
 *
 * <p>清单 id {@code tv.wanban.plane}，入口类即本类。玩法本体在 {@link PlaneWarsGame}，
 * 本类只做 SDK v1 生命周期 / 语义动作 token 到游戏内部状态与按键码的适配：
 * 方向键按下/抬起累计为移动向量，确认键对应炸弹与结算重开。
 */
public final class PlaneWarsApp implements GameApp {
    private final PlaneWarsGame game;
    private boolean up, down, left, right;
    private boolean paused;

    public PlaneWarsApp(AppContext ctx) {
        this.game = new PlaneWarsGame(ctx);
    }

    @Override public void start(long now) {
        clearHeld();
        paused = false;
        game.releaseInputs();
        game.start(now);
    }

    @Override public void draw(Canvas canvas, long now) {
        applyMovement();
        game.draw(canvas, now, !paused);
    }

    @Override public boolean onKeyDown(String action, long now) {
        if (hold(action, true)) {
            applyMovement();
            return true;
        }
        if (InputActions.CONFIRM.equals(action)) {
            return game.onKeyDown(KeyEvent.KEYCODE_DPAD_CENTER, now);
        }
        return false;
    }

    @Override public boolean onKeyUp(String action, long now) {
        if (hold(action, false)) {
            applyMovement();
            return true;
        }
        if (InputActions.CONFIRM.equals(action)) {
            return game.onKeyUp(KeyEvent.KEYCODE_DPAD_CENTER, now);
        }
        return false;
    }

    @Override public void pause(long now) {
        paused = true;
        clearHeld();
        game.releaseInputs();
    }

    @Override public void resume(long now) {
        paused = false;
    }

    @Override public void stop() {
        clearHeld();
        paused = true;
        game.releaseInputs();
    }

    private void clearHeld() {
        up = down = left = right = false;
    }

    private boolean hold(String action, boolean pressed) {
        if (InputActions.MOVE_UP.equals(action)) { up = pressed; return true; }
        if (InputActions.MOVE_DOWN.equals(action)) { down = pressed; return true; }
        if (InputActions.MOVE_LEFT.equals(action)) { left = pressed; return true; }
        if (InputActions.MOVE_RIGHT.equals(action)) { right = pressed; return true; }
        return false;
    }

    private void applyMovement() {
        float mx = (right ? 1 : 0) - (left ? 1 : 0);
        float my = (down ? 1 : 0) - (up ? 1 : 0);
        game.setMovement(mx, my);
    }
}
