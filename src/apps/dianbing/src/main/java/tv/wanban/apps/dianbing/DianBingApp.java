package tv.wanban.apps.dianbing;

import android.graphics.Canvas;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;
import tv.wanban.sdk.InputEvent;
import tv.wanban.sdk.PauseAction;

/** Host 0.5.6.4 input, pause UI and isolated save services. */
public final class DianBingApp implements GameApp {
    static final String ROUND = "round.014", PREVIEW = "preview.014", REPORT = "report.014";
    private final AppContext ctx;
    TroopGame game = new TroopGame();
    private final GameRenderer renderer = new GameRenderer();
    private long lastFrame;
    private float nextSave;
    private boolean paused, confirmHeld, active, reported;
    private boolean saveAvailable, menuAvailable, uiAvailable;
    private int confirmDevice, generation;
    private String confirmSource = "", savedRound;
    public DianBingApp(AppContext ctx) { this.ctx = ctx; }
    @Override public void start(long now) {
        generation++; active = true; paused = reported = false; releaseInputs();
        saveAvailable = ctx.canIUse("save");
        menuAvailable = ctx.canIUse("pause.menu"); uiAvailable = ctx.canIUse("ui");
        game = new TroopGame(); game.reset(ctx.bestScore()); lastFrame = now; nextSave = 1f;
        renderer.showPreview = !saveAvailable || !"off".equals(ctx.saveGet(PREVIEW));
        savedRound = saveAvailable ? ctx.saveGet(ROUND) : null;
        if (savedRound != null && TroopGame.restore(savedRound, game.best) == null) {
            ctx.saveRemove(ROUND); savedRound = null;
        }
        renderer.hasSavedRound = savedRound != null;
        registerMenu();
    }
    @Override public void draw(Canvas canvas, long now) {
        float dt = Math.min(.05f, Math.max(0f, (now - lastFrame) / 1000f)); lastFrame = now;
        if (active && !paused) {
            boolean crossed = game.escaped;
            game.update(dt);
            if (game.over && !reported) {
                reported = true; ctx.submitScore(game.best);
                if (saveAvailable) ctx.savePut(REPORT, report());
                saveRound();
            } else if (!crossed && game.escaped) { ctx.submitScore(game.best); saveRound(); }
            else if (game.started && !game.over && game.elapsed >= nextSave) saveRound();
        }
        renderer.render(canvas, game);
    }
    @Override public boolean onInput(InputEvent event) {
        if (!active || event == null || event.phase == InputEvent.AXIS) return false;
        if (InputActions.CONFIRM.equals(event.action)) {
            if (event.phase == InputEvent.UP) {
                if (confirmHeld && confirmDevice == event.deviceId && confirmSource.equals(event.source)) releaseInputs();
                return true;
            }
            if (event.phase != InputEvent.DOWN || paused) return false;
            if (!confirmHeld && event.repeat == 0) {
                confirmHeld = true; confirmDevice = event.deviceId; confirmSource = event.source;
                boolean newRound = !game.started || game.over;
                game.confirm();
                if (newRound) { reported = false; savedRound = null; renderer.hasSavedRound = false; }
                saveRound();
            }
            return true;
        }
        if (event.phase != InputEvent.DOWN || paused) return false;
        if (InputActions.MOVE_UP.equals(event.action)) { game.shift(-1); return true; }
        if (InputActions.MOVE_DOWN.equals(event.action)) { game.shift(1); return true; }
        return false;
    }
    @Override public boolean onKeyDown(String action, long now) {
        return onInput(InputEvent.key(action, InputEvent.DOWN, "legacy", now));
    }
    @Override public boolean onKeyUp(String action, long now) {
        return onInput(InputEvent.key(action, InputEvent.UP, "legacy", now));
    }
    @Override public void releaseInputs() { confirmHeld = false; confirmSource = ""; confirmDevice = Integer.MIN_VALUE; }
    @Override public void pause(long now) { paused = true; releaseInputs(); saveRound(); registerMenu(); }
    @Override public void resume(long now) { if (!active) return; paused = false; lastFrame = now; releaseInputs(); }
    @Override public void stop() {
        saveRound(); if (game.best > 0) ctx.submitScore(game.best);
        active = false; paused = true; generation++; releaseInputs();
        if (menuAvailable) ctx.setPauseActions(new PauseAction[0], 1, null);
    }
    private void saveRound() {
        if (!saveAvailable) return;
        if (game.over) { ctx.saveRemove(ROUND); savedRound = null; renderer.hasSavedRound = false; }
        else if (game.started) { savedRound = game.snapshot(); if (savedRound != null) ctx.savePut(ROUND, savedRound); }
        nextSave = game.elapsed + 1f;
    }
    private String report() {
        return (game.over ? (game.escaped ? "追击战结束" : "全军失散") : game.escaped ? "追击战进行中" : "突围进行中")
                + "\n坚持 " + TroopGame.clock(game.elapsed) + " · " + game.stageName()
                + (game.escaped ? "\n90 秒突围带出 " + game.breakoutCount + " 人" : "\n到达 90 秒后进入追击战")
                + "\n主队 " + game.mainCount + " 人，外派 " + game.partyCount + " 人"
                + "\n救援 " + game.rescued + " 人，派遣 " + game.sorties + " 次，击溃 " + game.kills + " 队"
                + "\n箭雨命中 " + game.arrowHits + " 次，损失 " + game.arrowLoss + " 人"
                + "\n本局 " + game.score() + " 分，最高 " + game.best + " 分";
    }
    private void registerMenu() {
        if (!menuAvailable) return;
        final int session = generation;
        ctx.setPauseActions(new PauseAction[]{
            new PauseAction("restore", "继续已存突围", !game.started && savedRound != null),
            new PauseAction("help", "操作说明", uiAvailable),
            new PauseAction("stats", "本局与上次战报", uiAvailable),
            new PauseAction("display", "显示设置", uiAvailable)
        }, 2, (id, error) -> {
            if (!active || !paused || generation != session || error != null || id == null) return;
            if ("restore".equals(id) && !game.started) {
                TroopGame restored = TroopGame.restore(savedRound, ctx.bestScore());
                if (restored != null) {
                    game = restored; nextSave = game.elapsed + 1; reported = false;
                    renderer.hasSavedRound = false; releaseInputs(); registerMenu();
                    if (ctx.canIUse("toast")) ctx.toast("进度已载入，选择继续开始突围");
                }
            } else if (uiAvailable && "help".equals(id)) {
                ctx.showMessage("点兵三国 · 操作说明", "上下换道，经过绿色散兵直接收编。\n金框出现时按 OK 派出约三分之一兵力（3—12 人），一次一队。\n援队走安全侧路，4 秒后回到主队当前车道；外派期间主队会变弱。\n橙色箭雨区标出位置，主队经过时落箭，扣当前人数的 25%，向上取整，至少 1 人；每处只扣一次。看区域和预计损失，换道躲开或派兵减少损失。\n敌队下方显示当前兵力的战斗净变化，可在显示设置关闭；箭雨预警始终保留。\n主力上限 45 人，满编后多救的人护送撤离仍计分。90 秒首次突围后继续追击，每 60 秒提升强度，追击 3 阶封顶。只在全军失散时结束。\n得分：救援×10 + 击溃×15 + 坚持秒数×2；90 秒另加当时总兵力×10 +300，一次入账。旧版最高分保留，计分口径已有变化。\n返回键打开宿主暂停菜单。回大厅保留进度；再次进入后在此菜单选择继续已存突围。\n按准备页 OK 或宿主重新开始后出发，会开始新局。");
            } else if (uiAvailable && "stats".equals(id)) {
                String previous = saveAvailable ? ctx.saveGet(REPORT) : null;
                ctx.showMessage("本局与上次战报", report() + "\n\n上次完成的突围\n" + (previous == null ? "暂无战报" : previous));
            } else if (uiAvailable && "display".equals(id)) {
                ctx.showChoice("战斗结果预判", new String[]{"显示胜负与净变化（默认）", "隐藏预判，仅显示敌军人数"},
                        renderer.showPreview ? 0 : 1, (choice, choiceError) -> {
                    if (!active || !paused || generation != session || choiceError != null || choice == null || choice < 0 || choice > 1) return;
                    renderer.showPreview = choice == 0;
                    if (saveAvailable) ctx.savePut(PREVIEW, renderer.showPreview ? "on" : "off");
                });
            }
        });
    }
}
