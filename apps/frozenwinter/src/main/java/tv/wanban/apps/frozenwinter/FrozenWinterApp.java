package tv.wanban.apps.frozenwinter;

import android.graphics.Canvas;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;

public final class FrozenWinterApp implements GameApp {
    private final AppContext ctx;
    private final GameEngine engine = new GameEngine();
    private final GameRenderer renderer = new GameRenderer();

    private long lastFrame;
    private float acc;
    private float aiTimer;

    private boolean panelOpen;
    private int panelFocus = 4;
    private final boolean[] cellEnabled = new boolean[9];

    private static final float STEP = 1f / 60f;
    private static final float AI_STEP_DELAY = 0.4f;

    public FrozenWinterApp(AppContext ctx) {
        this.ctx = ctx;
    }

    @Override public void start(long now) {
        engine.reset();
        lastFrame = now;
        acc = 0f;
        aiTimer = 0f;
        panelOpen = false;
        panelFocus = 4;
        for (int i = 0; i < 9; i++) cellEnabled[i] = false;
    }

    @Override public void draw(Canvas c, long now) {
        float dt = Math.min(0.05f, Math.max(0f, (now - lastFrame) / 1000f));
        lastFrame = now;
        acc += dt;
        int steps = 0;
        while (acc >= STEP && steps < 3) {
            update(STEP);
            acc -= STEP;
            steps++;
        }
        if (steps == 3) acc = 0f;
        renderer.draw(c, now, engine, panelOpen, panelFocus, cellEnabled);
    }

    private void update(float dt) {
        if (engine.phase == 1) {
            aiTimer += dt;
            if (aiTimer >= AI_STEP_DELAY) {
                aiTimer = 0f;
                if (!engine.aiStep()) engine.endAiTurn();
            }
        }
    }

    @Override public boolean onKeyDown(String action, long now) {
        if (engine.phase == 2) {
            if (InputActions.CONFIRM.equals(action)) {
                engine.reset();
                panelOpen = false;
                return true;
            }
            return false;
        }

        if (panelOpen) {
            if (InputActions.MOVE_UP.equals(action))    { movePanelFocus(0, -1); return true; }
            if (InputActions.MOVE_DOWN.equals(action))  { movePanelFocus(0,  1); return true; }
            if (InputActions.MOVE_LEFT.equals(action))  { movePanelFocus(-1, 0); return true; }
            if (InputActions.MOVE_RIGHT.equals(action)) { movePanelFocus( 1, 0); return true; }
            if (InputActions.CONFIRM.equals(action))    { activatePanel(); return true; }
            if (InputActions.CANCEL.equals(action))     { return false; }
            if (InputActions.MENU.equals(action))       { panelOpen = false; return true; }
            return true;
        }

        if (InputActions.CANCEL.equals(action)) {
            if (engine.phase == 3) { engine.phase = 0; engine.marchFrom = -1; return true; }
            if (engine.selected >= 0) { engine.selected = -1; return true; }
            openPanel();
            return true;
        }
        if (InputActions.MENU.equals(action)) {
            openPanel();
            return true;
        }

        if (engine.phase == 3) {
            if (InputActions.MOVE_UP.equals(action))    { moveCursor(0, -1); return true; }
            if (InputActions.MOVE_DOWN.equals(action))  { moveCursor(0,  1); return true; }
            if (InputActions.MOVE_LEFT.equals(action))  { moveCursor(-1, 0); return true; }
            if (InputActions.MOVE_RIGHT.equals(action)) { moveCursor( 1, 0); return true; }
            if (InputActions.CONFIRM.equals(action))    { doMarchConfirm(); return true; }
            return false;
        }

        if (engine.phase != 0) return false;

        if (InputActions.MOVE_UP.equals(action))    { moveCursor(0, -1); return true; }
        if (InputActions.MOVE_DOWN.equals(action))  { moveCursor(0,  1); return true; }
        if (InputActions.MOVE_LEFT.equals(action))  { moveCursor(-1, 0); return true; }
        if (InputActions.MOVE_RIGHT.equals(action)) { moveCursor( 1, 0); return true; }
        if (InputActions.CONFIRM.equals(action))    { doConfirm(); return true; }
        return false;
    }

    @Override public boolean onKeyUp(String action, long now) { return false; }

    @Override public void pause(long now) { }

    @Override public void resume(long now) {
        panelOpen = false;
        lastFrame = now;
        acc = 0f;
        aiTimer = 0f;
    }

    @Override public void stop() { }

    private void openPanel() {
        panelOpen = true;
        panelFocus = 4;
        for (int i = 0; i < 9; i++) cellEnabled[i] = false;
        cellEnabled[1] = true;   // 结束回合
        cellEnabled[2] = true;   // 重新开始
        cellEnabled[3] = true;   // 造兵
        cellEnabled[4] = true;   // 继续游戏
        cellEnabled[5] = true;   // 行军
        cellEnabled[7] = true;   // 取消选中
    }

    private void movePanelFocus(int dx, int dy) {
        int col = panelFocus % 3, row = panelFocus / 3;
        while (true) {
            col += dx;
            row += dy;
            if (col < 0 || col > 2 || row < 0 || row > 2) return;
            int cell = row * 3 + col;
            if (cellEnabled[cell]) { panelFocus = cell; return; }
        }
    }

    private void activatePanel() {
        switch (panelFocus) {
            case 4: panelOpen = false; break;
            case 1: panelOpen = false; engine.endPlayerTurn(); aiTimer = 0f; break;
            case 2: panelOpen = false; engine.reset(); break;
            case 3: panelOpen = false; doBuild(); break;
            case 5: panelOpen = false; engine.phase = 3; engine.marchFrom = -1; break;
            case 7: panelOpen = false; engine.selected = -1; break;
        }
    }

    private void doBuild() {
        int cur = engine.cursor;
        if (engine.buildTroop(cur)) {
            ctx.toast("造兵成功");
        } else {
            if (engine.owner[cur] != GameEngine.OWNER_PLAYER) {
                ctx.toast("只能在自己城造兵");
            } else if (engine.troops[cur] >= GameEngine.MAX_TROOPS) {
                ctx.toast("兵力已达上限");
            } else if (engine.builtAt[cur]) {
                ctx.toast("该城本回合已造过兵");
            } else if (engine.buildLeft <= 0) {
                ctx.toast("本回合造兵次数已用完");
            } else if (engine.scrap[GameEngine.OWNER_PLAYER] < GameEngine.BUILD_COST) {
                ctx.toast("废料不足");
            }
        }
    }

    private void moveCursor(int dx, int dy) {
        int r = GameEngine.row(engine.cursor) + dy;
        int c = GameEngine.col(engine.cursor) + dx;
        if (r < 0 || r >= GameEngine.ROWS || c < 0 || c >= GameEngine.COLS) return;
        engine.cursor = r * GameEngine.COLS + c;
    }

    private void doConfirm() {
        int cur = engine.cursor;
        if (engine.selected < 0) {
            if (engine.owner[cur] == GameEngine.OWNER_PLAYER && engine.troops[cur] > 0) {
                engine.selected = cur;
            }
        } else {
            if (GameEngine.adjacent(engine.selected, cur)
                    && engine.owner[cur] != GameEngine.OWNER_PLAYER) {
                if (engine.canAttack(engine.selected, cur)) {
                    engine.attack(engine.selected, cur);
                    engine.selected = -1;
                } else {
                    if (engine.fuel[GameEngine.OWNER_PLAYER] < engine.playerAttackFuelCost()) {
                        ctx.toast("燃料不足");
                    } else if (engine.attacksLeft <= 0) {
                        ctx.toast("本回合攻击次数已用完");
                    }
                    engine.selected = -1;
                }
            } else if (cur == engine.selected) {
                engine.selected = -1;
            } else if (engine.owner[cur] == GameEngine.OWNER_PLAYER
                    && engine.troops[cur] > 0) {
                engine.selected = cur;
            }
        }
    }

    private void doMarchConfirm() {
        int cur = engine.cursor;
        if (engine.marchFrom < 0) {
            if (engine.owner[cur] == GameEngine.OWNER_PLAYER && engine.troops[cur] > 1) {
                engine.marchFrom = cur;
            }
        } else {
            if (engine.march(engine.marchFrom, cur)) {
                engine.phase = 0;
                engine.marchFrom = -1;
            } else if (cur == engine.marchFrom) {
                engine.marchFrom = -1;
            }
        }
    }
}