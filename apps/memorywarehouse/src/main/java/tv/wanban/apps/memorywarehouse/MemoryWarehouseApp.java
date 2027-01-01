package tv.wanban.apps.memorywarehouse;

import android.graphics.Canvas;
import java.util.HashSet;
import java.util.Set;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;
import tv.wanban.sdk.InputEvent;
import tv.wanban.sdk.PauseAction;

/** Three untimed memory modes, host pause integration and deterministic resumable rounds. */
public final class MemoryWarehouseApp implements GameApp {
    static final String SAVE_KEY = "memory020.round";
    static final String HELP = """
            图案记忆：轻松3盒、标准4盒、挑战5盒，每盒三个图案。先看完所有盒子，再从第一个盒子开始四选一。答题前可以反复打开，答题后锁定。

            故事记忆：五个故事，每篇四段，完整读完后连续回答十二题。人名、关系、物品归属与地点等细节随机。

            成语记忆：保留五十条成语，十二题混合补字、选成语和选释义。

            所有模式不限时，全部答完后统一揭晓。返回键打开宿主暂停菜单；可回模式首页或重新记忆本局。重新记忆使用相同内容，作为重练，不刷新纪录。

            未完成进度自动保存，首页可以继续。新局会替换上次未完成进度。各模式分别记录准确率，图案按难度分别记录；旧版分数存档保留。
            """;
    private final AppContext ctx;
    MemoryGame game = new MemoryGame(System.nanoTime());
    final MemoryRenderer renderer = new MemoryRenderer();
    private final Set<String> held = new HashSet<>();
    private boolean active, paused, help, saveAvailable, menuAvailable, uiAvailable;
    private int generation;
    private String savedRound;

    public MemoryWarehouseApp(AppContext context) { ctx = context; }

    @Override public void start(long now) {
        generation++; active = true; paused = help = false; releaseInputs();
        saveAvailable = ctx.canIUse("save"); menuAvailable = ctx.canIUse("pause.menu"); uiAvailable = ctx.canIUse("ui");
        game = new MemoryGame(System.nanoTime());
        savedRound = saveAvailable ? ctx.saveGet(SAVE_KEY) : null;
        if (savedRound != null) {
            MemoryGame restored = MemoryGame.restore(savedRound, System.nanoTime());
            if (restored == null || restored.complete()) { savedRound = null; ctx.saveRemove(SAVE_KEY); }
        }
        game.hasSaved = savedRound != null;
        registerMenu();
    }
    @Override public void draw(Canvas canvas, long now) { renderer.render(canvas, game, best(), help); }
    private static boolean known(String a) {
        return InputActions.CONFIRM.equals(a) || InputActions.MENU.equals(a) || InputActions.MOVE_LEFT.equals(a)
                || InputActions.MOVE_RIGHT.equals(a) || InputActions.MOVE_UP.equals(a) || InputActions.MOVE_DOWN.equals(a);
    }
    @Override public boolean onInput(InputEvent event) {
        if (event == null || !known(event.action) || event.phase == InputEvent.AXIS) return false;
        String identity = event.source + ":" + event.deviceId + ":" + event.action;
        if (event.phase == InputEvent.UP) { held.remove(identity); return true; }
        if (event.phase != InputEvent.DOWN || !active || paused) return false;
        if (event.repeat > 0 || !held.add(identity)) return true;
        if (InputActions.MENU.equals(event.action)) { help = !help; return true; }
        if (help) { if (InputActions.CONFIRM.equals(event.action)) help = false; return true; }
        game.key(event.action);
        if (game.restoreRequested) {
            MemoryGame restored = MemoryGame.restore(savedRound, System.nanoTime());
            if (restored != null && !restored.complete()) game = restored;
            else { savedRound = null; if (saveAvailable) ctx.saveRemove(SAVE_KEY); game.restoreRequested = false; game.notice = "上次进度无法读取，请开始新局"; }
        }
        recordResult(); persist(); return true;
    }
    @Override public boolean onKeyDown(String action, long now) { return onInput(InputEvent.key(action, InputEvent.DOWN, "legacy", now)); }
    @Override public boolean onKeyUp(String action, long now) { return onInput(InputEvent.key(action, InputEvent.UP, "legacy", now)); }
    @Override public void releaseInputs() { held.clear(); }
    @Override public void pause(long now) { if (!active) return; paused = true; releaseInputs(); persist(); registerMenu(); }
    @Override public void resume(long now) { if (!active) return; paused = false; releaseInputs(); }
    @Override public void stop() {
        persist(); active = false; paused = true; help = false; generation++; releaseInputs();
        if (menuAvailable) ctx.setPauseActions(new PauseAction[0], 1, null);
    }
    private int best() {
        if (!saveAvailable) return 0;
        try { return Math.max(0, Math.min(1000, Integer.parseInt(ctx.saveGet(game.bestKey())))); }
        catch (RuntimeException invalid) { return 0; }
    }
    private void recordResult() {
        if (!game.complete() || game.reported) return;
        game.reported = true;
        if (!game.practice) {
            if (saveAvailable && game.score() > best()) ctx.savePut(game.bestKey(), Integer.toString(game.score()));
            ctx.submitScore(game.score());
        }
    }
    private void persist() {
        if (saveAvailable) {
            if (game.complete()) { ctx.saveRemove(SAVE_KEY); savedRound = null; }
            else if (game.sessionActive()) { savedRound = game.snapshot(); ctx.savePut(SAVE_KEY, savedRound); }
        }
        game.hasSaved = savedRound != null;
    }
    private void registerMenu() {
        if (!menuAvailable) return;
        final int session = generation;
        ctx.setPauseActions(new PauseAction[]{
            new PauseAction("memory_home", "模式首页", game.screen != MemoryGame.HOME),
            new PauseAction("memory_relearn", "重新记忆本局", game.sessionActive()),
            new PauseAction("memory_help", "玩法说明", uiAvailable)
        }, 3, (id, error) -> {
            if (!active || !paused || session != generation || error != null || id == null) return;
            if ("memory_home".equals(id)) { persist(); game.home(); help = false; }
            else if ("memory_relearn".equals(id) && game.sessionActive()) { game.replay(); help = false; persist(); }
            else if ("memory_help".equals(id) && uiAvailable) ctx.showMessage("记忆仓库 · 玩法说明", HELP);
            releaseInputs(); registerMenu();
        });
    }
}
