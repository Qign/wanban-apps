package tv.wanban.apps.memorywarehouse;

import android.graphics.Canvas;
import java.io.InputStream;
import java.util.*;
import tv.wanban.sdk.*;

/** Checks generated facts, actual input flows, resumable progress and actual TV rendering. */
public final class MemoryWarehouseChecks {
    static int checks;
    static long now;
    static final Canvas canvas = new Canvas();
    static void require(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    static String fingerprint(MemoryGame g) {
        StringBuilder s = new StringBuilder();
        if (g.story != null) s.append(Arrays.toString(g.story.paragraphs));
        if (g.spatial != null) s.append(Arrays.toString(g.spatial.items)).append(Arrays.toString(g.spatial.homes)).append(Arrays.toString(g.spatial.route));
        for (MemoryQuestion q : g.questions) s.append(q.id).append(q.stem).append(Arrays.toString(q.options)).append(q.correct).append(q.evidence);
        return s.toString();
    }
    static void restoreCheck(MemoryGame g) {
        MemoryGame copy = MemoryGame.restore(g.snapshot(), 987654321L);
        require(copy != null, "valid snapshot restores: " + g.screen);
        require(copy.snapshot().equals(g.snapshot()), "exact progress restored");
        require(fingerprint(copy).equals(fingerprint(g)), "same generated story and options after restore");
    }
    static void learn(MemoryGame g) {
        for (int i = 0; i < g.boxes.length; i++) {
            require(g.focus == i, "next unseen box receives focus");
            g.key("confirm"); require(g.screen == MemoryGame.VIEW_BOX, "open box"); restoreCheck(g);
            g.key("confirm"); require((g.seenMask & (1 << i)) != 0, "box marked seen"); restoreCheck(g);
        }
        require(g.allSeen() && g.focus == g.boxes.length, "all boxes required");
        g.key("confirm"); require(g.screen == MemoryGame.QUESTIONS, "study before questions");
    }
    static void read(MemoryGame g) {
        for (int i = 0; i < g.story.paragraphs.length; i++) {
            require(g.screen == MemoryGame.READ_STORY && g.readPage == i, "all story paragraphs precede test");
            restoreCheck(g); g.key("confirm");
        }
        require(g.screen == MemoryGame.QUESTIONS && g.readMask == (1 << g.story.paragraphs.length) - 1, "complete story read");
    }
    static void answer(MemoryGame g, boolean correct) {
        while (g.screen == MemoryGame.QUESTIONS) {
            MemoryQuestion q = g.questions[g.questionIndex];
            g.focus = correct ? q.correct : (q.correct + 1) % 4; g.key("confirm"); restoreCheck(g);
        }
        require(g.screen == MemoryGame.RESULT, "all questions end in summary");
    }
    static void rules() {
        for (int d = 0; d < 3; d++) for (int seed = 0; seed < 150; seed++) {
            MemoryGame g = new MemoryGame(seed); g.begin(0, d, 0, seed, false);
            require(g.boxes.length == 3 + d, "difficulty changes simultaneous memory load");
            g.key("move.down"); g.key("confirm"); require(g.screen == MemoryGame.BOXES, "cannot skip study"); g.key("move.up");
            Set<String> boxKeys = new HashSet<>();
            for (int i = 0; i < g.boxes.length; i++) {
                int[] sequence = g.boxes[i]; require(sequence.length == 3, "three pictures each");
                require(sequence[0] != sequence[1] && sequence[0] != sequence[2] && sequence[1] != sequence[2], "distinct pictures");
                require(boxKeys.add(Arrays.toString(sequence)), "distinct boxes");
                MemoryQuestion q = g.questions[i]; Set<String> options = new HashSet<>(); int exact = 0;
                for (int k = 0; k < 4; k++) { require(options.add(q.options[k]), "distinct four choices"); if (Arrays.equals(q.patterns[k], sequence)) exact++; }
                require(exact == 1 && Arrays.equals(q.patterns[q.correct], sequence), "unique exact answer");
                require(q.stem.startsWith("盒子 " + (i + 1)), "answer boxes in original order");
            }
            learn(g); answer(g, seed % 2 == 0);
            require(g.correctCount() == (seed % 2 == 0 ? g.boxes.length : 0), "count actual recall");
            require(g.score() == (seed % 2 == 0 ? 1000 : 0), "no idle/core bonus");
            require(g.stars() == (seed % 2 == 0 ? 3 : 0), "stars require answers");
            String old = fingerprint(g); g.replay(); require(g.practice && fingerprint(g).equals(old) && g.seenMask == 0, "practice same content from study");
            g.fresh(); require(!g.practice && !fingerprint(g).equals(old), "fresh content for new round");
        }
        for (int template = 0; template < StoryBank.TITLES.length; template++) {
            Set<String> variants = new HashSet<>(); Set<Integer> correctSlots = new HashSet<>();
            for (int seed = 0; seed < 128; seed++) {
                MemoryGame g = new MemoryGame(seed); g.begin(1, 1, template, seed * 7927L + 17, false);
                require(g.questions.length == 4 && g.questions.length <= StoryBank.MAX_QUESTIONS && g.story.paragraphs.length == 1, "four questions per short story, hard cap six");
                variants.add(Arrays.toString(g.story.paragraphs)); Set<String> facts = new HashSet<>();
                String text = String.join("", g.story.paragraphs);
                for (MemoryQuestion q : g.questions) {
                    require(facts.add(q.id), "no duplicate fact pretending to be another question");
                    require(q.options.length == 4 && new HashSet<>(Arrays.asList(q.options)).size() == 4, "four distinct story options");
                    require(q.correct >= 0 && q.correct < 4 && q.evidence.contains(q.options[q.correct]), "answer supported by evidence");
                    require(text.contains(q.sourceEvidence), "evidence belongs to actual generated text");
                    require(!q.stem.contains("{") && !text.contains("{"), "no unfilled template"); correctSlots.add(q.correct);
                }
                read(g); answer(g, seed % 2 == 0);
                if (seed < 4) { g.screen = MemoryGame.REVIEW; restoreCheck(g); }
            }
            require(variants.size() >= 3 && correctSlots.size() == 4, "varied stories and answer placement");
        }
        MemoryGame progression = new MemoryGame(54);
        progression.mode = MemoryGame.STORY; progression.screen = MemoryGame.STORY_PICK;
        for (int t = 0; t < StoryBank.TITLES.length; t++) {
            MemoryGame picker = new MemoryGame(t); picker.mode = MemoryGame.STORY; picker.screen = MemoryGame.STORY_PICK;
            if (t % 2 == 1) picker.key("move.right");
            for (int row = 0; row < t / 2; row++) picker.key("move.down");
            picker.key("confirm");
            require(picker.storyTemplate == t && picker.screen == MemoryGame.READ_STORY, "all six picker entries reachable");
            if (t == 0) progression.key("confirm");
            require(progression.storyTemplate == t, "next story advances without skipping a level");
            require(StoryBank.level(t).equals(StoryBank.LEVELS[t / 2]), "two stories per level");
            require(progression.bestKey().equals("memory021.best.1." + t / 2), "story records separated by level");
            String snap = progression.snapshot();
            require(MemoryGame.restore("4d573230" + snap.substring(8), 1) == null, "legacy story format never reinterpreted");
            read(progression); answer(progression, true);
            String original = fingerprint(progression); progression.replay();
            require(original.equals(fingerprint(progression)), "same story and choices during practice");
            read(progression); answer(progression, false); progression.focus = 2; progression.key("confirm");
        }
        require(progression.screen == MemoryGame.STORY_PICK && progression.focus == 0, "finish returns to beginner selection");
        for (int seed = 0; seed < 128; seed++) {
            MemoryGame g = new MemoryGame(seed); g.begin(2, 1, 0, seed, false); Set<String> ids = new HashSet<>();
            for (MemoryQuestion q : g.questions) {
                require(ids.add(q.id), "twelve different idioms"); require(new HashSet<>(Arrays.asList(q.options)).size() == 4, "four distinct idiom options");
                require(q.evidence.contains(q.options[q.correct]), "idiom evidence");
            }
            restoreCheck(g); answer(g, true);
        }
        for (String invalid : new String[]{null, "", "oops", "00", "z".repeat(150), "0".repeat(300), "0".repeat(1026)}) require(MemoryGame.restore(invalid, 1) == null, "bad save rejected");
        MemoryGame g = new MemoryGame(10); g.begin(0, 1, 0, 10, false); String valid = g.snapshot();
        for (int i = 0; i < valid.length(); i += 2) {
            MemoryGame.restore(valid.substring(0, i), 1); // Truncation is always safely handled.
            require(MemoryGame.restore(valid.substring(0, i), 1) == null, "truncated saves rejected");
        }
        require(MemoryGame.restore(valid + "00", 1) == null, "trailing save data rejected");
    }

    static final class Host implements AppContext {
        final Map<String, String> saves = new HashMap<>(); int submissions;
        AppCallback<String> menu; PauseAction[] actions;
        public int designWidth() { return 1280; } public int designHeight() { return 720; }
        public InputStream openAsset(String name) throws java.io.IOException { throw new java.io.FileNotFoundException(name); }
        public String saveGet(String key) { return saves.get(key); } public void savePut(String key, String value) { saves.put(key, value); }
        public void saveRemove(String key) { saves.remove(key); } public int bestScore() { return 0; }
        public void submitScore(int score) { submissions++; } public void playAudio(String name) { }
        public boolean canIUse(String capability) { return capability.equals("save") || capability.equals("ui") || capability.equals("pause.menu"); }
        public void setPauseActions(PauseAction[] actions, int columns, AppCallback<String> callback) { this.actions = actions; menu = callback; }
    }
    static void tap(MemoryWarehouseApp app, String key) { app.onKeyDown(key, ++now); app.onKeyUp(key, ++now); }
    static void appTests() {
        Host host = new Host(); host.saves.put("best_dir", "3000"); host.saves.put("best_idiom_quiz", "1460");
        MemoryWarehouseApp app = new MemoryWarehouseApp(host); app.start(++now);
        require(!app.onKeyDown("cancel", now), "host handles back");
        app.onKeyDown("confirm", ++now); app.onKeyDown("confirm", ++now);
        require(app.game.screen == MemoryGame.BOXES, "held OK cannot open box on same press"); app.onKeyUp("confirm", ++now);
        tap(app, "confirm"); require(app.game.screen == MemoryGame.VIEW_BOX, "separate press opens box");
        app.pause(++now); tap(app, "confirm"); require(app.game.screen == MemoryGame.VIEW_BOX, "paused input does not change state");
        app.resume(++now); tap(app, "confirm"); require(app.game.seenMask == 1, "pause clears held input");
        String saved = host.saves.get(MemoryWarehouseApp.SAVE_KEY); require(saved != null, "progress persisted on input");
        app.stop(); app.start(++now); require(app.game.hasSaved, "reopen offers continuation");
        tap(app, "move.down"); tap(app, "move.down"); tap(app, "move.down"); tap(app, "confirm");
        require(app.game.snapshot().equals(saved), "continue exact study state");
        app.pause(++now); AppCallback<String> stale = host.menu; host.menu.onResult("memory_home", null); app.resume(++now);
        require(app.game.screen == MemoryGame.HOME && app.game.hasSaved, "mode home preserves unfinished session");
        tap(app, "move.right"); tap(app, "confirm"); require(app.game.screen == MemoryGame.STORY_PICK, "story selection reachable");
        tap(app, "confirm"); for (int i = 0, pages = app.game.story.paragraphs.length; i < pages; i++) tap(app, "confirm");
        require(app.game.screen == MemoryGame.QUESTIONS, "read full story before questions");
        while (app.game.screen == MemoryGame.QUESTIONS) { app.game.focus = app.game.questions[app.game.questionIndex].correct; tap(app, "confirm"); }
        require(host.submissions == 1 && !host.saves.containsKey(MemoryWarehouseApp.SAVE_KEY), "report once and clear completed save");
        require("1000".equals(host.saves.get(app.game.bestKey())), "per-mode accuracy saved");
        app.draw(canvas, now); app.draw(canvas, now + 99999999); require(host.submissions == 1, "drawing and elapsed time cannot score");
        app.game.focus = 1; tap(app, "confirm"); require(app.game.practice, "relearn is practice");
        for (int i = 0, pages = app.game.story.paragraphs.length; i < pages; i++) tap(app, "confirm");
        while (app.game.screen == MemoryGame.QUESTIONS) { app.game.focus = app.game.questions[app.game.questionIndex].correct; tap(app, "confirm"); }
        require(host.submissions == 1, "practice cannot refresh record");
        require("3000".equals(host.saves.get("best_dir")) && "1460".equals(host.saves.get("best_idiom_quiz")), "legacy scores preserved");
        app.stop(); app.start(++now); int state = app.game.screen; stale.onResult("memory_relearn", null); require(app.game.screen == state, "stale callbacks ignored");
        tap(app, "menu"); int focus = app.game.focus; tap(app, "move.right"); require(app.game.focus == focus, "help captures input"); tap(app, "confirm");
        app.game.begin(0, 2, 0, 21, false); app.draw(canvas, now); String before = app.game.snapshot(); app.draw(canvas, now + 10000000); require(before.equals(app.game.snapshot()), "no timer or automatic forgetting");
        app.pause(now); host.menu.onResult("memory_relearn", null); require(app.game.practice && app.game.seenMask == 0, "pause relearn resets study");
        app.stop();
    }
    static void frame(MemoryGame g, MemoryRenderer renderer) { renderer.render(canvas, g, 1000, false); require(renderer.truncatedText == 0, "all text fits, mode=" + g.mode + ",screen=" + g.screen); }
    static void shot(MemoryGame g, MemoryRenderer renderer, String name) throws Exception { frame(g, renderer); canvas.save(name); }
    static void rendering() throws Exception {
        MemoryRenderer renderer = new MemoryRenderer(); MemoryGame g = new MemoryGame(51);
        shot(g, renderer, "01-首页"); g.focus = 5; g.difficulty = 2; shot(g, renderer, "02-图案难度选择");
        for (int d = 0; d < 3; d++) {
            g.begin(0, d, 0, 35 + d, false); shot(g, renderer, "03-图案盒子-" + MemoryGame.DIFFICULTIES[d]);
            g.key("confirm"); shot(g, renderer, "04-打开盒子-" + MemoryGame.DIFFICULTIES[d]); g.key("confirm");
            while (!g.allSeen()) { g.key("confirm"); g.key("confirm"); }
            g.key("confirm"); shot(g, renderer, "05-图案四选一-" + MemoryGame.DIFFICULTIES[d]);
            answer(g, false); shot(g, renderer, "06-图案结算-" + MemoryGame.DIFFICULTIES[d]);
            g.screen = MemoryGame.REVIEW; shot(g, renderer, "07-图案回顾-" + MemoryGame.DIFFICULTIES[d]);
        }
        g.screen = MemoryGame.STORY_PICK; g.focus = 0; shot(g, renderer, "08-故事选择");
        for (int t = 0; t < StoryBank.TITLES.length; t++) {
            g.begin(1, 1, t, t + 113, false); shot(g, renderer, "09-阅读故事-" + StoryBank.TITLES[t]);
            read(g); shot(g, renderer, "10-故事答题-" + StoryBank.TITLES[t]);
            answer(g, true); shot(g, renderer, "11-故事结算-" + StoryBank.TITLES[t]);
            g.screen = MemoryGame.REVIEW; shot(g, renderer, "12-故事回顾-" + StoryBank.TITLES[t]);
        }
        g.begin(2, 1, 0, 902, false); shot(g, renderer, "13-成语答题");
        renderer.render(canvas, g, 1000, true); canvas.save("14-玩法说明"); require(renderer.truncatedText == 0, "help fits");
        for (int t = 0; t < StoryBank.TITLES.length; t++) for (int seed = 0; seed < 12; seed++) {
            g.begin(1, 1, t, seed * 333L, false);
            for (int page = 0; page < g.story.paragraphs.length; page++) { g.readPage = page; frame(g, renderer); }
            g.readMask = (1 << g.story.paragraphs.length) - 1; g.screen = MemoryGame.QUESTIONS;
            for (int i = 0; i < g.questions.length; i++) { g.questionIndex = i; frame(g, renderer); }
            g.questionIndex = g.questions.length; Arrays.fill(g.answers, 0); g.screen = MemoryGame.REVIEW;
            for (int i = 0; i < g.questions.length; i++) { g.reviewIndex = i; frame(g, renderer); }
        }
        require(Canvas.overflows == 0, "no off-screen text");
    }
    public static void main(String[] args) throws Exception { rules(); appTests(); rendering(); SpatialMemoryChecks.run(); System.out.println("MemoryWarehouse checks passed: " + checks); }
}
