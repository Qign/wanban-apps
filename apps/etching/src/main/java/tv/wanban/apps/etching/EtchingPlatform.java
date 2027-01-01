package tv.wanban.apps.etching;

import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.AppFiles;
import tv.wanban.sdk.HttpRequest;
import tv.wanban.sdk.PauseAction;

/** Optional host services are loaded only after checking the pause.menu capability. */
final class EtchingPlatform {
    private static final String LIBRARY_URL =
            "https://raw.githubusercontent.com/Qign/wanban-apps/main/apps/etching/src/main/assets/templates-v1.json";
    private static final String CACHE_FILE = "templates-v1.json";
    private final EtchingApp game;
    private final AppContext ctx;
    private final AppFiles files;
    private boolean loading;
    private String source = "内置图案";

    EtchingPlatform(EtchingApp game, AppContext ctx) {
        this.game = game; this.ctx = ctx;
        files = ctx.canIUse("files") ? ctx.files() : null;
    }
    void start() {
        refreshMenu();
        if (files == null) return;
        files.read(AppFiles.DATA, "display.json", (data, error) -> {
            if (error != null) return;
            try {
                JSONObject settings = new JSONObject(new String(data, StandardCharsets.UTF_8));
                game.showGrid = settings.optBoolean("grid", true);
                game.showTarget = settings.optBoolean("target", true);
                refreshMenu();
            } catch (Exception ignored) { }
        });
        files.read(AppFiles.CACHE, CACHE_FILE, (data, error) -> {
            if (error != null) return;
            try { importTemplates(data); source = "本地缓存图案"; refreshMenu(); }
            catch (Exception ignored) { }
        });
    }
    void refreshMenu() {
        ctx.setPauseActions(new PauseAction[] {
                new PauseAction("help", "操作说明"),
                new PauseAction("shape", "选择图案"),
                new PauseAction("tool", "选择工具"),
                new PauseAction("grid", "网格 " + (game.showGrid ? "开" : "关")),
                new PauseAction("target", "目标 " + (game.showTarget ? "开" : "关")),
                new PauseAction("stats", "本局统计"),
                new PauseAction("refresh", loading ? "更新中…" : "更新图案库", !loading && ctx.canIUse("network")),
                new PauseAction("library", "图案库信息"),
                new PauseAction("space", "数据占用", files != null),
                new PauseAction("clear", "清理图案缓存", files != null)
        }, 4, (id, error) -> { if (error == null) activate(id); });
    }
    private void activate(String id) {
        if (!ctx.canIUse("ui")) { ctx.toast("当前宿主不支持公共弹窗"); return; }
        switch (id) {
            case "help":
                ctx.showMessage("蚀刻：操作说明", "方向键移动光标，确认放置工具。菜单键切换固化钉和导流板。\n\n"
                        + "沙盘会持续流失。固化钉用于保住目标沙格；导流板用于加速非目标沙格流走。\n\n"
                        + "尽量保留目标剪影，并在时间结束前清理非目标区域。目标流失超过 20% 时挑战失败。\n\n"
                        + "返回键打开宿主暂停菜单。可以查看说明、切换显示和工具，选择继续后游戏才会恢复。\n\n"
                        + "图案库可以在线更新并缓存在本机，断网后仍可使用缓存。清理图案缓存不会清除显示设置或最高分。");
                break;
            case "shape":
                ctx.showChoice("选择图案", game.templateNames, game.currentTemplate(), (index, error) -> {
                    if (error != null || index == null || index < 0) return;
                    ctx.showConfirm("切换图案", "将重新开始当前这一局，是否继续？", (yes, problem) -> {
                        if (problem == null && Boolean.TRUE.equals(yes)) game.chooseTemplate(index);
                    });
                });
                break;
            case "tool":
                ctx.showChoice("选择工具", new String[]{"固化钉", "导流板"}, game.currentTool(), (index, error) -> {
                    if (error == null && index != null && index >= 0) game.chooseTool(index);
                });
                break;
            case "grid": game.showGrid = !game.showGrid; saveDisplay(); refreshMenu(); break;
            case "target": game.showTarget = !game.showTarget; saveDisplay(); refreshMenu(); break;
            case "stats": ctx.showMessage("本局统计", game.statistics()); break;
            case "refresh": refreshTemplates(); break;
            case "library": ctx.showMessage("图案库", "来源：" + source + "\n可选图案：" + game.templateNames.length
                    + "\n更新图案库后，可从选择图案中开始新的一局。当前这一局保持原图案。\n断网时保留已缓存的图案。"); break;
            case "space":
                files.size(AppFiles.DATA, (data, error) -> {
                    if (error != null) { ctx.showMessage("数据占用", error); return; }
                    files.size(AppFiles.CACHE, (cache, problem) -> ctx.showMessage("数据占用",
                            problem == null ? "显示设置：" + data + " 字节\n图案缓存：" + cache + " 字节\n清理缓存保留设置与最高分。" : problem));
                });
                break;
            case "clear":
                ctx.showConfirm("清理图案缓存", "清理后下次启动使用内置图案；保留显示设置和最高分。", (yes, error) -> {
                    if (error == null && Boolean.TRUE.equals(yes)) files.clearCache((done, problem) ->
                            ctx.showMessage("图案缓存", problem == null ? "缓存已清理。当前已载入图案仍可使用。" : "清理失败：" + problem));
                });
                break;
            default: break;
        }
    }
    private void saveDisplay() {
        if (files == null) return;
        String json = "{\"grid\":" + game.showGrid + ",\"target\":" + game.showTarget + "}";
        files.write(AppFiles.DATA, "display.json", json.getBytes(StandardCharsets.UTF_8),
                (done, error) -> { if (error != null) ctx.toast("显示设置未保存"); });
    }
    private void refreshTemplates() {
        if (loading) return;
        loading = true; refreshMenu();
        ctx.request(new HttpRequest(LIBRARY_URL), (response, error) -> {
            loading = false; refreshMenu();
            if (error != null || response == null || response.status != 200) {
                ctx.showMessage("图案库更新失败", "已保留" + source + "，可以继续游玩。\n"
                        + (error == null ? "HTTP " + (response == null ? "无响应" : response.status) : error));
                return;
            }
            byte[] data = response.body();
            try { importTemplates(data); source = "在线图案库"; }
            catch (Exception invalid) { ctx.showMessage("图案库", "图案数据格式无效，保留原图案库。"); return; }
            if (files == null) { ctx.showMessage("图案库", "已载入在线图案，本次退出后不保留。"); return; }
            files.write(AppFiles.CACHE, CACHE_FILE, data, (done, problem) -> ctx.showMessage("图案库",
                    problem == null ? "已更新并缓存 " + game.templateNames.length + " 个图案，断网也可使用。" : "在线图案已载入，但缓存失败：" + problem));
        });
    }
    private void importTemplates(byte[] data) throws Exception {
        JSONArray list = new JSONObject(new String(data, StandardCharsets.UTF_8)).getJSONArray("templates");
        if (list.length() < 1 || list.length() > 64) throw new IllegalArgumentException("template count");
        String[] names = new String[list.length()];
        String[][] shapes = new String[list.length()][];
        for (int i = 0; i < list.length(); i++) {
            JSONObject item = list.getJSONObject(i);
            names[i] = item.getString("name");
            JSONArray rows = item.getJSONArray("rows");
            if (names[i].isEmpty() || names[i].length() > 24 || rows.length() != 8) throw new IllegalArgumentException("template");
            shapes[i] = new String[8];
            int sand = 0;
            for (int row = 0; row < 8; row++) {
                String value = rows.getString(row);
                if (value.length() != 8) throw new IllegalArgumentException("row");
                for (int x = 0; x < 8; x++) {
                    char pixel = value.charAt(x);
                    if (pixel != '.' && pixel != '#') throw new IllegalArgumentException("pixel");
                    if (pixel == '#') sand++;
                }
                shapes[i][row] = value;
            }
            if (sand == 0) throw new IllegalArgumentException("empty template");
        }
        game.templates = shapes; game.templateNames = names;
    }
}
