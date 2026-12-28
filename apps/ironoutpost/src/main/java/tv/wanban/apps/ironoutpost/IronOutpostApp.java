package tv.wanban.apps.ironoutpost;

import android.graphics.Canvas;
import android.view.KeyEvent;

import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;

/**
 * 铁甲据点 · DEX 小应用入口（SDK v1）。
 *
 * <p>清单 id {@code tv.wanban.ironoutpost}，入口类即本类。玩法本体在 {@link IronOutpostGame}，
 * 本类只做 SDK v1 生命周期 / 语义动作 token 到游戏内部状态与按键码的适配：
 * 方向键原样转发（游戏内单方向保持），确认键开火/菜单选择与结算重开，
 * 菜单键（InputActions.MENU）释放炸弹；暂停由宿主框架统一消费，返回键留给宿主返回栈。
 * 游戏结束那一帧把得分写入 bestscore 能力。
 */
public final class IronOutpostApp implements GameApp {
    private final AppContext ctx;
    private final IronOutpostGame game;
    private boolean wasOver;

    public IronOutpostApp(AppContext ctx) {
        this.ctx = ctx;
        this.game = new IronOutpostGame();
    }

    @Override public void start(long now) {
        wasOver = false;
        game.resetForStart();
    }

    @Override public void draw(Canvas canvas, long now) {
        game.draw(canvas, now);
        boolean over = game.isGameOver();
        if (over && !wasOver) {
            ctx.submitScore(game.scoreValue());
        }
        wasOver = over;
    }

    @Override public boolean onKeyDown(String action, long now) {
        if (InputActions.MOVE_UP.equals(action)) return game.onKeyDown(KeyEvent.KEYCODE_DPAD_UP);
        if (InputActions.MOVE_DOWN.equals(action)) return game.onKeyDown(KeyEvent.KEYCODE_DPAD_DOWN);
        if (InputActions.MOVE_LEFT.equals(action)) return game.onKeyDown(KeyEvent.KEYCODE_DPAD_LEFT);
        if (InputActions.MOVE_RIGHT.equals(action)) return game.onKeyDown(KeyEvent.KEYCODE_DPAD_RIGHT);
        if (InputActions.CONFIRM.equals(action)) return game.onKeyDown(KeyEvent.KEYCODE_DPAD_CENTER);
        if (InputActions.MENU.equals(action)) return game.onKeyDown(KeyEvent.KEYCODE_MENU);
        return false;
    }

    @Override public boolean onKeyUp(String action, long now) {
        if (InputActions.MOVE_UP.equals(action)) return game.onKeyUp(KeyEvent.KEYCODE_DPAD_UP);
        if (InputActions.MOVE_DOWN.equals(action)) return game.onKeyUp(KeyEvent.KEYCODE_DPAD_DOWN);
        if (InputActions.MOVE_LEFT.equals(action)) return game.onKeyUp(KeyEvent.KEYCODE_DPAD_LEFT);
        if (InputActions.MOVE_RIGHT.equals(action)) return game.onKeyUp(KeyEvent.KEYCODE_DPAD_RIGHT);
        if (InputActions.CONFIRM.equals(action)) return game.onKeyUp(KeyEvent.KEYCODE_DPAD_CENTER);
        return false;
    }

    @Override public void pause(long now) {
        game.setHostPaused(true);
    }

    @Override public void resume(long now) {
        game.setHostPaused(false);
    }

    @Override public void stop() {
        if (game.isGameOver()) {
            ctx.submitScore(game.scoreValue());
        }
        game.setHostPaused(true);
    }
}
