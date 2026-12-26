package tv.wanban.apps.hextris;

import android.graphics.Canvas;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;

public final class HextrisApp implements GameApp {
    private static final float STEP = 1f / 60f;
    private static final int PANEL_MAIN = 0;
    private static final int PANEL_BEST = 1;
    private static final int PANEL_HELP = 2;

    private final AppContext ctx;
    private final GameCore core;
    private final Renderer renderer;
    private final InputState input;
    private long lastFrame;
    private float acc;
    private boolean scoreSubmitted;
    private boolean panelOpen;
    private int panelPage = PANEL_MAIN;
    private int panelIndex;

    public HextrisApp(AppContext ctx) {
        this.ctx = ctx;
        this.core = new GameCore();
        this.renderer = new Renderer();
        this.input = new InputState();
    }

    @Override
    public void start(long now) {
        core.reset(now);
        core.bestScore = ctx.bestScore();
        input.clear();
        lastFrame = now;
        acc = 0f;
        scoreSubmitted = false;
        panelOpen = false;
        panelPage = PANEL_MAIN;
        panelIndex = 0;
    }

    @Override
    public void draw(Canvas canvas, long now) {
        float dt = Math.min(0.05f, Math.max(0f, (now - lastFrame) / 1000f));
        lastFrame = now;
        acc += dt;

        if (!panelOpen) {
            int steps = 0;
            while (acc >= STEP && steps < 3) {
                core.update(STEP, input.left, input.right, input.confirm);
                acc -= STEP;
                steps++;
            }
            if (steps == 3) {
                acc = 0f;
            }
        }

        int sound = core.consumeSound();
        if (sound == GameCore.SOUND_START) {
            ctx.playAudio("start");
        } else if (sound == GameCore.SOUND_LAND) {
            ctx.playAudio("land");
        } else if (sound == GameCore.SOUND_CLEAR) {
            ctx.playAudio("clear");
        } else if (sound == GameCore.SOUND_CHAIN) {
            ctx.playAudio("chain");
        } else if (sound == GameCore.SOUND_GAME_OVER) {
            ctx.playAudio("gameover");
        }

        renderer.render(canvas, core, panelOpen, panelPage, panelIndex);

        if (core.state == GameCore.STATE_GAME_OVER && !scoreSubmitted) {
            ctx.submitScore(core.score);
            scoreSubmitted = true;
        }
    }

    @Override
    public boolean onKeyDown(String action, long now) {
        // 两段式返回：第一次开面板，主面板再按返回交宿主弹暂停
        if (InputActions.CANCEL.equals(action)) {
            if (!panelOpen) {
                openPanel();
                return true;
            }
            if (panelPage != PANEL_MAIN) {
                panelPage = PANEL_MAIN;
                return true;
            }
            return false;
        }

        // 菜单键作为辅助入口：声明了 menu 才会收到
        if (InputActions.MENU.equals(action)) {
            if (!panelOpen) {
                openPanel();
            } else if (panelPage != PANEL_MAIN) {
                panelPage = PANEL_MAIN;
            } else {
                panelOpen = false;
                input.clear();
            }
            return true;
        }

        if (panelOpen) {
            if (InputActions.MOVE_UP.equals(action)) {
                if (panelPage == PANEL_MAIN && panelIndex > 0) {
                    panelIndex--;
                }
                return true;
            }
            if (InputActions.MOVE_DOWN.equals(action)) {
                if (panelPage == PANEL_MAIN && panelIndex < Renderer.PANEL_BUTTONS.length - 1) {
                    panelIndex++;
                }
                return true;
            }
            if (InputActions.CONFIRM.equals(action)) {
                if (panelPage != PANEL_MAIN) {
                    panelPage = PANEL_MAIN;
                    return true;
                }
                if (panelIndex == 0) {
                    panelOpen = false;
                    input.clear();
                } else if (panelIndex == 1) {
                    panelPage = PANEL_BEST;
                } else if (panelIndex == 2) {
                    panelPage = PANEL_HELP;
                } else if (panelIndex == 3) {
                    panelOpen = false;
                    core.reset(now);
                    core.bestScore = ctx.bestScore();
                    scoreSubmitted = false;
                    input.clear();
                    core.startGame();
                }
                return true;
            }
            if (InputActions.MOVE_LEFT.equals(action) || InputActions.MOVE_RIGHT.equals(action)) {
                return true;
            }
            return false;
        }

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
        if (InputActions.MOVE_UP.equals(action) || InputActions.MOVE_DOWN.equals(action)) {
            return true;
        }
        if (InputActions.CONFIRM.equals(action)) {
            input.confirm = true;
            if (core.state == GameCore.STATE_READY) {
                core.startGame();
            } else if (core.state == GameCore.STATE_GAME_OVER) {
                core.reset(now);
                core.bestScore = ctx.bestScore();
                scoreSubmitted = false;
                core.startGame();
            }
            return true;
        }
        return false;
    }

    private void openPanel() {
        panelOpen = true;
        panelPage = PANEL_MAIN;
        panelIndex = 0;
        input.clear();
        ctx.playAudio("menu");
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
        if (InputActions.MOVE_UP.equals(action) || InputActions.MOVE_DOWN.equals(action)) {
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
        panelOpen = false;
        panelPage = PANEL_MAIN;
        panelIndex = 0;
        input.clear();
        lastFrame = now;
        acc = 0f;
    }

    @Override
    public void stop() {
        input.clear();
        if (!scoreSubmitted && core.score > 0) {
            ctx.submitScore(core.score);
        }
    }
}