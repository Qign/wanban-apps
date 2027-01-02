package tv.wanban.apps.memorywarehouse;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Untimed memory rules, independent of the Android renderer. */
final class MemoryGame {
    static final int PATTERN = 0, STORY = 1, IDIOM = 2, SHELF = 3, ROUTE = 4;
    static final int HOME = 0, BOXES = 1, VIEW_BOX = 2, QUESTIONS = 3,
            STORY_PICK = 4, READ_STORY = 5, RESULT = 6, REVIEW = 7,
            SHELF_STUDY = 8, SHELF_PLACE = 9, ROUTE_WATCH = 10, ROUTE_WALK = 11;
    static final String VERSION = "0.2.1";
    static final String[] MODE_NAMES = {"图案记忆", "故事记忆", "成语记忆", "物品归位", "路线记忆"};
    static final String[] DIFFICULTIES = {"轻松", "标准", "挑战"};
    static final String[] ICON_NAMES = {"苹果", "小鱼", "月亮", "星星", "雨伞", "书本", "花朵", "钥匙"};
    int screen = HOME, mode = PATTERN, difficulty = 1, focus, questionIndex, viewedBox, seenMask;
    int readPage, readMask, reviewIndex, storyTemplate;
    boolean practice, reported, hasSaved, restoreRequested;
    String notice = "";
    int[][] boxes = new int[0][];
    MemoryQuestion[] questions = new MemoryQuestion[0];
    int[] answers = new int[0];
    StoryBank.Story story;
    SpatialMemory spatial;
    long sessionSeed;
    private long seedCursor;

    MemoryGame(long seed) { seedCursor = seed; }
    private long nextSeed() { seedCursor += 0x9e3779b97f4a7c15L; return seedCursor; }
    int boxCount() { return difficulty + 3; }
    boolean allSeen() { return seenMask == (1 << boxes.length) - 1; }
    boolean sessionActive() { return screen != HOME && screen != STORY_PICK && totalCount() > 0; }
    boolean spatialMode() { return mode == SHELF || mode == ROUTE; }
    int totalCount() { return spatialMode() ? spatial == null ? 0 : mode == SHELF ? spatial.items.length : spatial.steps : questions.length; }
    boolean complete() { return screen == RESULT || screen == REVIEW; }
    int correctCount() {
        if (spatialMode()) return spatial == null ? 0 : mode == SHELF ? spatial.correctShelf() : spatial.correctRoute();
        int n = 0; for (int i = 0; i < answers.length; i++) if (answers[i] == questions[i].correct) n++;
        return n;
    }
    int score() { return totalCount() == 0 ? 0 : correctCount() * 1000 / totalCount(); }
    int stars() { int s = score(); return s == 1000 ? 3 : s >= 750 ? 2 : s >= 500 ? 1 : 0; }
    String bestKey() {
        if (spatialMode()) return "memory021.best." + mode + "." + difficulty;
        if (mode == STORY) return "memory021.best.1." + storyTemplate / 2;
        return "memory020.best." + mode + "." + (mode == PATTERN ? difficulty : 0);
    }
    void nextStory() {
        if (storyTemplate + 1 < StoryBank.TITLES.length) begin(STORY, difficulty, storyTemplate + 1, nextSeed(), false);
        else { screen = STORY_PICK; focus = 0; notice = "六篇都练过了，可以从初级再来一次"; }
    }
    void home() { screen = HOME; focus = mode; notice = ""; restoreRequested = false; }
    void replay() { begin(mode, difficulty, storyTemplate, sessionSeed, true); }
    void fresh() { begin(mode, difficulty, storyTemplate, nextSeed(), false); }

    void begin(int mode, int difficulty, int template, long seed, boolean practice) {
        if (mode < 0 || mode > ROUTE || difficulty < 0 || difficulty > 2 || template < 0 || template >= StoryBank.TITLES.length)
            throw new IllegalArgumentException("invalid round settings");
        this.mode = mode; this.difficulty = difficulty; storyTemplate = template; sessionSeed = seed;
        this.practice = practice; reported = false; restoreRequested = false; notice = "";
        focus = questionIndex = viewedBox = seenMask = readPage = reviewIndex = 0;
        readMask = 1; story = null; spatial = null; boxes = new int[0][]; questions = new MemoryQuestion[0];
        Random rng = new Random(seed);
        if (mode == PATTERN) { makePatterns(rng); screen = BOXES; }
        else if (mode == STORY) { story = StoryBank.generate(template, seed); questions = story.questions; screen = READ_STORY; }
        else if (mode == IDIOM) { makeIdioms(rng); screen = QUESTIONS; }
        else if (mode == SHELF) { spatial = SpatialMemory.shelf(difficulty, rng); screen = SHELF_STUDY; }
        else { spatial = SpatialMemory.route(difficulty, rng); screen = ROUTE_WATCH; }
        answers = new int[questions.length]; Arrays.fill(answers, -1);
    }

    void key(String key) {
        notice = "";
        boolean ok = "confirm".equals(key), left = "move.left".equals(key), right = "move.right".equals(key),
                up = "move.up".equals(key), down = "move.down".equals(key);
        int horizontal = left ? -1 : right ? 1 : 0;
        if (screen == HOME) {
            if (focus < 5 && horizontal != 0) {
                int low = focus < 3 ? 0 : 3, high = focus < 3 ? 2 : 4;
                focus = clamp(focus + horizontal, low, high);
            } else if (focus == 5 && horizontal != 0) difficulty = clamp(difficulty + horizontal, 0, 2);
            if (down) focus = focus < 3 ? Math.min(4, focus + 3) : focus < 5 ? 5 : hasSaved ? 6 : 5;
            if (up) focus = focus == 6 ? 5 : focus == 5 ? mode : focus >= 3 ? focus - 3 : focus;
            if (focus < 5) mode = focus;
            if (ok) {
                if (focus == 6) restoreRequested = hasSaved;
                else if (mode == STORY) { screen = STORY_PICK; focus = 0; }
                else fresh();
            }
        } else if (screen == STORY_PICK) {
            if (left && focus < 6 && focus % 2 == 1) focus--;
            if (right && focus < 6 && focus % 2 == 0) focus++;
            if (up) focus = focus == 6 ? 4 : Math.max(0, focus - 2);
            if (down) focus = focus < 4 ? focus + 2 : 6;
            if (ok) {
                if (focus == 6) home();
                else begin(STORY, difficulty, focus, nextSeed(), false);
            }
        } else if (screen == BOXES) {
            if (horizontal != 0 && focus < boxes.length) focus = clamp(focus + horizontal, 0, boxes.length - 1);
            if (down) focus = boxes.length;
            if (up) focus = Math.min(viewedBox, boxes.length - 1);
            if (ok) {
                if (focus == boxes.length) {
                    if (allSeen()) { screen = QUESTIONS; focus = 0; }
                    else notice = "先打开并看完每一个盒子";
                } else { viewedBox = focus; screen = VIEW_BOX; }
            }
        } else if (screen == VIEW_BOX && ok) {
            seenMask |= 1 << viewedBox; screen = BOXES;
            focus = allSeen() ? boxes.length : firstUnseen();
        } else if (screen == READ_STORY) {
            if (horizontal != 0) { readPage = clamp(readPage + horizontal, 0, story.paragraphs.length - 1); readMask |= 1 << readPage; }
            if (ok) {
                if (readPage < story.paragraphs.length - 1) { readPage++; readMask |= 1 << readPage; }
                else if (readMask == (1 << story.paragraphs.length) - 1) { screen = QUESTIONS; focus = 0; }
                else { readPage = 0; readMask |= 1; notice = "先看完所有故事页"; }
            }
        } else if (screen >= SHELF_STUDY && screen <= ROUTE_WALK && spatial != null) {
            spatial.key(this, key);
            if (screen == RESULT) focus = 0;
        } else if (screen == QUESTIONS) {
            focus = grid(focus, left, right, up, down);
            if (ok) {
                answers[questionIndex++] = focus; focus = 0;
                if (questionIndex == questions.length) screen = RESULT;
            }
        } else if (screen == RESULT) {
            focus = grid(focus, left, right, up, down);
            if (ok) {
                if (focus == 0) { screen = REVIEW; reviewIndex = 0; }
                else if (focus == 1) replay();
                else if (focus == 2) { if (mode == STORY) nextStory(); else fresh(); }
                else home();
            }
        } else if (screen == REVIEW) {
            if (horizontal != 0) reviewIndex = clamp(reviewIndex + horizontal, 0, totalCount() - 1);
            if (ok) { screen = RESULT; focus = 0; }
        }
    }

    private int firstUnseen() { for (int i = 0; i < boxes.length; i++) if ((seenMask & (1 << i)) == 0) return i; return boxes.length; }
    private static int clamp(int n, int low, int high) { return Math.max(low, Math.min(high, n)); }
    private static int grid(int focus, boolean left, boolean right, boolean up, boolean down) {
        if (left && focus % 2 == 1) focus--; if (right && focus % 2 == 0) focus++;
        if (up && focus >= 2) focus -= 2; if (down && focus < 2) focus += 2; return focus;
    }
    static String sequenceText(int[] sequence) {
        StringBuilder b = new StringBuilder();
        for (int icon : sequence) { if (b.length() > 0) b.append(" → "); b.append(ICON_NAMES[icon]); }
        return b.toString();
    }
    private int[] randomSequence(Random rng) {
        List<Integer> icons = new ArrayList<>(); for (int i = 0; i < ICON_NAMES.length; i++) icons.add(i);
        Collections.shuffle(icons, rng); return new int[]{icons.get(0), icons.get(1), icons.get(2)};
    }
    private void makePatterns(Random rng) {
        boxes = new int[boxCount()][]; questions = new MemoryQuestion[boxes.length]; Set<String> used = new HashSet<>();
        for (int i = 0; i < boxes.length; i++) {
            int[] sequence; do { sequence = randomSequence(rng); } while (!used.add(Arrays.toString(sequence)));
            boxes[i] = sequence;
            List<int[]> options = new ArrayList<>(); options.add(sequence.clone());
            Set<String> optionKeys = new HashSet<>(); optionKeys.add(Arrays.toString(sequence));
            while (options.size() < 4) {
                int[] choice = sequence.clone();
                if (difficulty == 0 && rng.nextBoolean()) choice = randomSequence(rng);
                else if (rng.nextInt(3) < 2) { int a = rng.nextInt(3), b = (a + 1 + rng.nextInt(2)) % 3; int t = choice[a]; choice[a] = choice[b]; choice[b] = t; }
                else { int pos = rng.nextInt(3), replacement; do { replacement = rng.nextInt(ICON_NAMES.length); } while (replacement == choice[0] || replacement == choice[1] || replacement == choice[2]); choice[pos] = replacement; }
                if (optionKeys.add(Arrays.toString(choice))) options.add(choice);
            }
            Collections.shuffle(options, rng); int correct = -1; String[] labels = new String[4];
            for (int j = 0; j < 4; j++) { labels[j] = sequenceText(options.get(j)); if (Arrays.equals(sequence, options.get(j))) correct = j; }
            questions[i] = new MemoryQuestion("box." + i, "盒子 " + (i + 1) + " 里，图案的顺序是什么？", labels, correct,
                    "盒子 " + (i + 1) + "：" + sequenceText(sequence), options.toArray(new int[0][]));
        }
    }
    // Exclude overlapping simplified meanings from one another's distractor pools.
    private static int semanticGroup(int i) {
        switch (i) {
            case 0: case 1: return 1;
            case 11: case 30: return 2;
            case 24: case 28: case 32: case 33: return 3;
            case 38: case 39: case 40: return 4;
            case 44: case 47: return 5;
            default: return 100 + i;
        }
    }
    private void makeIdioms(Random rng) {
        List<Integer> pool = new ArrayList<>(); for (int i = 0; i < IdiomBank.COUNT; i++) pool.add(i);
        Collections.shuffle(pool, rng); questions = new MemoryQuestion[12];
        for (int q = 0; q < 12; q++) {
            int idx = pool.get(q), type = rng.nextInt(3); String word = IdiomBank.WORD[idx], answer, stem;
            List<String> choices = new ArrayList<>();
            if (type == 0) {
                int pos = IdiomBank.BLANK_POS[idx]; answer = word.substring(pos, pos + 1);
                stem = "「" + word.substring(0, pos) + "＿" + word.substring(pos + 1) + "」应填哪个字？";
                for (int j = 0; j < IdiomBank.ALL_CHARS.length(); j++) {
                    String c = IdiomBank.ALL_CHARS.substring(j, j + 1); if (!c.equals(answer) && !choices.contains(c)) choices.add(c);
                }
            } else {
                answer = type == 1 ? word : IdiomBank.MEANING[idx];
                stem = type == 1 ? "哪句成语表示：" + IdiomBank.MEANING[idx] + "？" : "「" + word + "」的意思是？";
                for (int other : pool) if (semanticGroup(other) != semanticGroup(idx)) {
                    String c = type == 1 ? IdiomBank.WORD[other] : IdiomBank.MEANING[other];
                    if (!c.equals(answer) && !choices.contains(c)) choices.add(c);
                }
            }
            Collections.shuffle(choices, rng); choices = new ArrayList<>(choices.subList(0, 3)); choices.add(answer); Collections.shuffle(choices, rng);
            questions[q] = new MemoryQuestion("idiom." + idx, stem, choices.toArray(new String[0]), choices.indexOf(answer), word + "：" + IdiomBank.MEANING[idx]);
        }
    }

    /** Deterministic content + compact progress; no executable or externally supplied data. */
    String snapshot() {
        if (!sessionActive()) return null;
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(); DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(spatialMode() ? 0x4d573253 : mode == STORY ? 0x4d573231 : 0x4d573230); out.writeLong(sessionSeed);
            for (int n : new int[]{mode, difficulty, storyTemplate, screen, focus, questionIndex, viewedBox, seenMask, readPage, readMask, reviewIndex}) out.writeInt(n);
            out.writeBoolean(practice); out.writeBoolean(reported); out.writeInt(answers.length);
            for (int n : answers) out.writeInt(n);
            if (spatialMode()) spatial.write(out);
            out.flush();
            StringBuilder hex = new StringBuilder(); final char[] digits = "0123456789abcdef".toCharArray();
            for (byte b : bytes.toByteArray()) { hex.append(digits[(b & 255) >>> 4]); hex.append(digits[b & 15]); }
            return hex.toString();
        } catch (java.io.IOException impossible) { throw new IllegalStateException(impossible); }
    }
    static MemoryGame restore(String snapshot, long nextSeed) {
        if (snapshot == null || snapshot.length() < 120 || snapshot.length() > 1024 || snapshot.length() % 2 != 0) return null;
        try {
            byte[] bytes = new byte[snapshot.length() / 2];
            for (int i = 0; i < bytes.length; i++) {
                int a = Character.digit(snapshot.charAt(i * 2), 16), b = Character.digit(snapshot.charAt(i * 2 + 1), 16);
                if (a < 0 || b < 0) return null; bytes[i] = (byte) ((a << 4) | b);
            }
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes));
            int format = in.readInt();
            if (format != 0x4d573230 && format != 0x4d573231 && format != 0x4d573253) return null;
            long seed = in.readLong(); int mode = in.readInt(), difficulty = in.readInt(), template = in.readInt();
            // Old story seeds described different text; never resume them as a new story.
            if (mode >= SHELF ? format != 0x4d573253 : mode == STORY ? format != 0x4d573231 : format != 0x4d573230) return null;
            MemoryGame g = new MemoryGame(nextSeed); g.begin(mode, difficulty, template, seed, false);
            g.screen = in.readInt(); g.focus = in.readInt(); g.questionIndex = in.readInt();
            g.viewedBox = in.readInt(); g.seenMask = in.readInt(); g.readPage = in.readInt(); g.readMask = in.readInt(); g.reviewIndex = in.readInt();
            g.practice = in.readBoolean(); g.reported = in.readBoolean();
            if (in.readInt() != g.answers.length) return null;
            for (int i = 0; i < g.answers.length; i++) g.answers[i] = in.readInt();
            if (g.spatialMode()) g.spatial.read(in);
            if (in.read() != -1 || !g.validProgress()) return null;
            return g;
        } catch (java.io.IOException | RuntimeException invalid) { return null; }
    }
    private boolean validProgress() {
        if (spatialMode()) return spatial != null && spatial.valid(this);
        if (!sessionActive() || screen < BOXES || screen > REVIEW || screen == STORY_PICK) return false;
        if (questionIndex < 0 || questionIndex > questions.length || reviewIndex < 0 || reviewIndex >= questions.length) return false;
        if (focus < 0 || focus > (screen == BOXES || screen == VIEW_BOX ? boxCount() : 3)) return false;
        if ((screen == BOXES || screen == VIEW_BOX) && mode != PATTERN || screen == READ_STORY && mode != STORY) return false;
        if (viewedBox < 0 || viewedBox >= boxCount() || seenMask < 0 || seenMask >= 1 << boxCount()) return false;
        int pages = mode == STORY ? story.paragraphs.length : 4;
        int allPages = (1 << pages) - 1;
        if (readPage < 0 || readPage >= pages || readMask < 1 || readMask > allPages || (readMask & (1 << readPage)) == 0) return false;
        if (screen == QUESTIONS && questionIndex >= questions.length || complete() && questionIndex != questions.length) return false;
        if ((screen == BOXES || screen == VIEW_BOX || screen == READ_STORY) && questionIndex != 0) return false;
        if ((screen == QUESTIONS || complete()) && mode == PATTERN && !allSeen()) return false;
        if ((screen == QUESTIONS || complete()) && mode == STORY && readMask != allPages) return false;
        if (!complete() && reported) return false;
        for (int i = 0; i < answers.length; i++) if (i < questionIndex ? answers[i] < 0 || answers[i] > 3 : answers[i] != -1) return false;
        return true;
    }
}
