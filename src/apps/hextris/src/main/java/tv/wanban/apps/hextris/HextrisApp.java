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
    private static final String SAVE_DIFFICULTY = "difficulty";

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
        core.setDifficulty(loadDifficulty());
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
                core.update(STEP, input.confirm);
                acc -= STEP;
                steps++;
            }
            if (steps == 3) {
                acc = 0f;
            }
        }

        int sound = core.consumeSound();
        if (sound == GameCore.SOUND_START) {
            ctx.playAudio("start.wav");
        } else if (sound == GameCore.SOUND_LAND) {
            ctx.playAudio("land.wav");
        } else if (sound == GameCore.SOUND_CLEAR) {
            ctx.playAudio("clear.wav");
        } else if (sound == GameCore.SOUND_CHAIN) {
            ctx.playAudio("chain.wav");
        } else if (sound == GameCore.SOUND_GAME_OVER) {
            ctx.playAudio("gameover.wav");
        }

        renderer.render(canvas, core, panelOpen, panelPage, panelIndex);

        if (core.state == GameCore.STATE_GAME_OVER && !scoreSubmitted) {
            ctx.submitScore(core.score);
            scoreSubmitted = true;
        }
    }

    @Override
    public boolean onKeyDown(String action, long now) {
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
                if (panelPage == PANEL_MAIN && panelIndex < Renderer.PANEL_BUTTON_COUNT - 1) {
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
                    changeDifficulty(1);
                } else if (panelIndex == 2) {
                    panelPage = PANEL_BEST;
                } else if (panelIndex == 3) {
                    panelPage = PANEL_HELP;
                } else if (panelIndex == 4) {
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
                if (panelPage == PANEL_MAIN && panelIndex == 1) {
                    changeDifficulty(InputActions.MOVE_RIGHT.equals(action) ? 1 : -1);
                }
                return true;
            }
            return false;
        }

        // 开始前 / 结束后左右键切换难度；游戏中左右键旋转蛛网与已落色块，下落色块保持屏幕轨道不动
        if (InputActions.MOVE_LEFT.equals(action)) {
            if (core.state == GameCore.STATE_RUNNING) {
                core.rotateStep(-1);
            } else {
                changeDifficulty(-1);
            }
            ctx.playAudio("rotate.wav");
            return true;
        }
        if (InputActions.MOVE_RIGHT.equals(action)) {
            if (core.state == GameCore.STATE_RUNNING) {
                core.rotateStep(1);
            } else {
                changeDifficulty(1);
            }
            ctx.playAudio("rotate.wav");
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

    private void changeDifficulty(int dir) {
        int next = (core.difficulty + dir + GameCore.DIFF_COUNT) % GameCore.DIFF_COUNT;
        if (next != core.difficulty) {
            core.setDifficulty(next);
            ctx.savePut(SAVE_DIFFICULTY, String.valueOf(core.difficulty));
        }
    }

    private int loadDifficulty() {
        String v = ctx.saveGet(SAVE_DIFFICULTY);
        if (v == null || v.length() == 0) {
            return GameCore.DIFF_NORMAL;
        }
        try {
            int parsed = Integer.parseInt(v);
            return Math.max(GameCore.DIFF_EASY, Math.min(GameCore.DIFF_HARD, parsed));
        } catch (NumberFormatException e) {
            return GameCore.DIFF_NORMAL;
        }
    }

    private void openPanel() {
        panelOpen = true;
        panelPage = PANEL_MAIN;
        panelIndex = 0;
        input.clear();
        ctx.playAudio("menu.wav");
    }

    @Override
    public boolean onKeyUp(String action, long now) {
        if (InputActions.CONFIRM.equals(action)) {
            input.confirm = false;
            return true;
        }
        if (InputActions.MOVE_LEFT.equals(action)
                || InputActions.MOVE_RIGHT.equals(action)
                || InputActions.MOVE_UP.equals(action)
                || InputActions.MOVE_DOWN.equals(action)) {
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