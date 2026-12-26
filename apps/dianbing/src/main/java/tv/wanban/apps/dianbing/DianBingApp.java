package tv.wanban.apps.dianbing;

import android.graphics.Canvas;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;

public final class DianBingApp implements GameApp {
    private final AppContext ctx;
    private final TroopGame game = new TroopGame();
    private final GameRenderer renderer = new GameRenderer();
    private long lastFrame;

    public DianBingApp(AppContext ctx) {
        this.ctx = ctx;
    }

    @Override
    public void start(long now) {
        game.reset(ctx.bestScore());
        lastFrame = now;
    }

    @Override
    public void draw(Canvas c, long now) {
        float dt = Math.min(0.05f, Math.max(0f, (now - lastFrame) / 1000f));
        lastFrame = now;

        game.update(dt, now);
        renderer.render(c, game, now);
    }

    @Override
    public boolean onKeyDown(String action, long now) {
        if (InputActions.MOVE_UP.equals(action)) {
            game.shiftAll(-1);
            return true;
        }
        if (InputActions.MOVE_DOWN.equals(action)) {
            game.shiftAll(1);
            return true;
        }
        if (InputActions.CONFIRM.equals(action)) {
            if (game.over) {
                game.restart();
            } else {
                game.rotateFormation();
            }
            return true;
        }
        if (InputActions.MENU.equals(action)) {
            game.manualMerge();
            return true;
        }
        return false;
    }

    @Override
    public boolean onKeyUp(String action, long now) {
        return false;
    }

    @Override
    public void pause(long now) {
        // 本作没有按住状态
    }

    @Override
    public void resume(long now) {
        lastFrame = now;
    }

    @Override
    public void stop() {
        if (game.best > 0) {
            ctx.submitScore(game.best);
        }
    }
}