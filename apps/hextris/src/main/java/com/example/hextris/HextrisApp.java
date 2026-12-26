package com.example.hextris;

import android.graphics.Canvas;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;

public final class HextrisApp implements GameApp {
    private static final float STEP = 1f / 60f;

    private final AppContext ctx;
    private final GameCore core;
    private final Renderer renderer;
    private final InputState input;
    private long lastFrame;
    private float acc;
    private boolean scoreSubmitted;

    public HextrisApp(AppContext ctx) {
        this.ctx = ctx;
        this.core = new GameCore();
        this.renderer = new Renderer();
        this.input = new InputState();
    }

    @Override
    public void start(long now) {
        core.reset(now);
        input.clear();
        lastFrame = now;
        acc = 0f;
        scoreSubmitted = false;
        core.bestScore = ctx.bestScore();
    }

    @Override
    public void draw(Canvas canvas, long now) {
        float dt = Math.min(0.05f, Math.max(0f, (now - lastFrame) / 1000f));
        lastFrame = now;
        acc += dt;

        int steps = 0;
        while (acc >= STEP && steps < 3) {
            core.update(STEP, input.left, input.right, input.confirm);
            acc -= STEP;
            steps++;
        }
        if (steps == 3) {
            acc = 0f;
        }

        int sound = core.consumeSound();
        if (sound == GameCore.SOUND_START) {
            ctx.playAudio("start");
        } else if (sound == GameCore.SOUND_CLEAR) {
            ctx.playAudio("clear");
        } else if (sound == GameCore.SOUND_CHAIN) {
            ctx.playAudio("chain");
        } else if (sound == GameCore.SOUND_GAME_OVER) {
            ctx.playAudio("gameover");
        }

        renderer.render(canvas, core);

        if (core.state == GameCore.STATE_GAME_OVER && !scoreSubmitted) {
            ctx.submitScore(core.score);
            scoreSubmitted = true;
        }
    }

    @Override
    public boolean onKeyDown(String action, long now) {
        if (InputActions.MOVE_LEFT.equals(action)) {
            input.left = true;
            ctx.playAudio("rotate");
            return true;
        }
        if (InputActions.MOVE_RIGHT.equals(action)) {
            input.right = true;
            ctx.playAudio("rotate");
            return true;
        }
        if (InputActions.CONFIRM.equals(action)) {
            input.confirm = true;
            if (core.state == GameCore.STATE_READY) {
                core.startGame();
            } else if (core.state == GameCore.STATE_GAME_OVER) {
                core.reset(now);
                scoreSubmitted = false;
                core.startGame();
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean onKeyUp(String action, long now) {
        if (InputActions.MOVE_LEFT.equals(action)) {
            input.left = false;
            return true;
        }
        if (InputActions.MOVE_RIGHT.equals(action)) {
            input.right = false;
            return true;
        }
        if (InputActions.CONFIRM.equals(action)) {
            input.confirm = false;
            return true;
        }
        return false;
    }

    @Override
    public void pause(long now) {
        input.clear();
        acc = 0f;
    }

    @Override
    public void resume(long now) {
        lastFrame = now;
        acc = 0f;
    }

    @Override
    public void stop() {
        input.clear();
        if (core.score > 0) {
            ctx.submitScore(core.score);
        }
    }
}