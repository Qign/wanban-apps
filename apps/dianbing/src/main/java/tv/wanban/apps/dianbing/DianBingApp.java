package tv.wanban.apps.dianbing;

import android.graphics.Canvas;

import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;

/**
 * 点兵三国 · DEX 小应用入口（SDK v1）。
 *
 * <p>玩法本体在 {@link TroopGame} / {@link GameRenderer}，本类负责 SDK v1 生命周期、
 * 语义动作到玩法的映射，以及 bestscore 能力提交：
 * 上下键整军换道、确认键轮换阵型（结算时重开）、暂停动作切换暂停。
 */
public final class DianBingApp implements GameApp {
    private final AppContext ctx;
    private final TroopGame game;
    private final GameRenderer renderer = new GameRenderer();
    private long lastNow = -1L;
    private boolean paused;
    private boolean wasOver;

    public DianBingApp(AppContext ctx) {
        this.ctx = ctx;
        this.game = new TroopGame();
    }

    @Override public void start(long now) {
        lastNow = now;
        paused = false;
        wasOver = false;
        game.reset(ctx.bestScore());
    }

    @Override public void draw(Canvas canvas, long now) {
        long dtMs = lastNow < 0L ? 0L : now - lastNow;
        lastNow = now;
        if (dtMs < 0L) dtMs = 0L;
        if (dtMs > 100L) dtMs = 100L;

        if (!paused) {
            game.update(dtMs / 1000f, now);
        }
        renderer.render(canvas, game, now);
        if (paused) renderer.drawPause(canvas);

        boolean over = game.over;
        if (over && !wasOver) {
            ctx.submitScore(game.getScore());
        }
        wasOver = over;
    }

    @Override public boolean onKeyDown(String action, long now) {
        if (InputActions.MOVE_UP.equals(action)) {
            if (!paused) game.shiftAll(-1);
            return true;
        }
        if (InputActions.MOVE_DOWN.equals(action)) {
            if (!paused) game.shiftAll(1);
            return true;
        }
        if (InputActions.CONFIRM.equals(action)) {
            if (paused) return true;
            if (game.over) {
                wasOver = false;
                game.reset(ctx.bestScore());
            } else {
                game.rotateFormation();
            }
            return true;
        }
        if (InputActions.PAUSE.equals(action) || InputActions.MENU.equals(action)) {
            paused = !paused;
            if (!paused) lastNow = now;
            return true;
        }
        return false;
    }

    @Override public boolean onKeyUp(String action, long now) {
        return false;
    }

    @Override public void pause(long now) {
        paused = true;
    }

    @Override public void resume(long now) {
        paused = false;
        lastNow = now;
    }

    @Override public void stop() {
        if (game.over) {
            ctx.submitScore(game.getScore());
        }
    }
}
