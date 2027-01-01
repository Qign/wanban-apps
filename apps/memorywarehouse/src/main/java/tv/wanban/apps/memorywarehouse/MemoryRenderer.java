package tv.wanban.apps.memorywarehouse;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import java.util.ArrayList;
import java.util.List;
import static tv.wanban.sdk.AppPalette.*;

/** 1280x720 TV layout; all eight pictures are native vector shapes with text labels. */
final class MemoryRenderer {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), stroke = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();
    private static final int[] ICON_COLORS = {0xffef8374, 0xff69c5e5, 0xfff6d779, 0xfff4be65, 0xffacabea, 0xff76c8b0, 0xffe9a0bf, 0xffdbbb79};
    private static final String[] LETTERS = {"A", "B", "C", "D"};
    private static final String[] STARS = {"☆☆☆", "★☆☆", "★★☆", "★★★"};
    int truncatedText;
    private Canvas c;
    MemoryRenderer() { stroke.setStyle(Paint.Style.STROKE); stroke.setStrokeWidth(3f); }

    void render(Canvas canvas, MemoryGame g, int best, boolean help) {
        c = canvas; c.drawColor(BACKGROUND); truncatedText = 0;
        if (g.screen == MemoryGame.HOME) home(g, best);
        else if (g.screen == MemoryGame.STORY_PICK) storyPicker(g);
        else if (g.screen == MemoryGame.BOXES) boxes(g);
        else if (g.screen == MemoryGame.VIEW_BOX) viewBox(g);
        else if (g.screen == MemoryGame.READ_STORY) story(g);
        else if (g.screen == MemoryGame.QUESTIONS || g.screen == MemoryGame.REVIEW) question(g);
        else result(g, best);
        if (!g.notice.isEmpty()) label(g.notice, 640, 645, 24, ACCENT, true);
        if (help) help();
    }
    private void header(String title, String subtitle, String right) {
        label(title, 60, 78, 40, TEXT_PRIMARY, false);
        label(subtitle, 60, 120, 24, TEXT_SECONDARY, false);
        label(right, 1220, 76, 24, PRIMARY, false, Paint.Align.RIGHT);
        fill.setColor(OUTLINE_SOFT); c.drawRect(60, 142, 1220, 144, fill);
    }
    private void footer(String message) { label(message, 640, 694, 22, TEXT_MUTED, true); }
    private void home(MemoryGame g, int best) {
        header("记忆仓库", "先认真看，再慢慢想", "v0.2.0");
        String[] descriptions = {"看完所有盒子，再选出各自的图案顺序", "五个故事，人物关系和细节每局变化", "五十条成语，补字与释义混合练习"};
        for (int i = 0; i < 3; i++) {
            float x = 60 + i * 396; card(x, 180, 368, 284, g.focus == i, SURFACE);
            icon(i == 0 ? 3 : i == 1 ? 5 : 6, x + 184, 244, 30, SURFACE);
            label(MemoryGame.MODE_NAMES[i], x + 184, 324, 32, TEXT_PRIMARY, true);
            paragraph(descriptions[i], x + 26, 366, 316, 23, 34, 2, TEXT_SECONDARY);
            label(g.focus == i ? "按 OK 开始" : "选择模式", x + 184, 440, 22, g.focus == i ? PRIMARY : TEXT_MUTED, true);
        }
        card(60, 490, 1160, 76, g.focus == 3, SURFACE);
        label("图案难度", 86, 536, 25, TEXT_PRIMARY, false);
        for (int i = 0; i < 3; i++) {
            float x = 420 + i * 254; card(x, 502, 236, 52, g.focus == 3 && g.difficulty == i, g.difficulty == i ? SURFACE_ELEVATED : SURFACE);
            label(MemoryGame.DIFFICULTIES[i] + " · " + (i + 3) + " 盒", x + 118, 536, 24, g.difficulty == i ? PRIMARY : TEXT_MUTED, true);
        }
        if (g.hasSaved) button("继续上次未完成的记忆", 360, 590, 560, 60, g.focus == 4);
        else label("图案与故事均不限时 · 全部答完再揭晓", 640, 620, 24, TEXT_SECONDARY, true);
        footer("左右选择 · 下键调整图案难度 · OK 确认 · 菜单键说明");
    }
    private void storyPicker(MemoryGame g) {
        header("故事记忆", "完整读完，再连续回答十二道细节题", "每次阅读都有新变化");
        for (int i = 0; i < 6; i++) {
            float x = i % 2 == 0 ? 60 : 652, y = 166 + i / 2 * 144;
            card(x, y, 568, 124, g.focus == i, SURFACE);
            label(i == 5 ? "？" : "0" + (i + 1), x + 40, y + 52, 28, ACCENT, false);
            label(i == 5 ? "随机挑一个故事" : StoryBank.TITLES[i], x + 100, y + 48, 29, TEXT_PRIMARY, false);
            label(i == 5 ? "从五个故事中随机选择" : StoryBank.DESCRIPTIONS[i], x + 100, y + 91, 23, TEXT_SECONDARY, false);
        }
        button("返回模式首页", 440, 610, 400, 50, g.focus == 6);
        footer("方向选择 · OK 开始 · 阅读和答题均不限时");
    }
    private void boxes(MemoryGame g) {
        header("图案记忆", MemoryGame.DIFFICULTIES[g.difficulty] + " · 每盒三个图案 · 先看完，再答题", "已看 " + Integer.bitCount(g.seenMask) + " / " + g.boxes.length);
        label("逐个打开盒子，记住里面的图案和顺序", 640, 190, 28, TEXT_PRIMARY, true);
        float w = (1160 - (g.boxes.length - 1) * 20) / (float) g.boxes.length;
        for (int i = 0; i < g.boxes.length; i++) {
            float x = 60 + i * (w + 20); boolean seen = (g.seenMask & (1 << i)) != 0;
            card(x, 232, w, 270, g.focus == i, SURFACE);
            label("盒子 " + (i + 1), x + w / 2, 280, 28, TEXT_PRIMARY, true);
            card(x + w / 2 - 52, 325, 104, 72, false, seen ? 0xff597a73 : 0xff826d4c);
            card(x + w / 2 - 58, 310, 116, 24, false, seen ? 0xff7c9e8d : 0xffac946d);
            label("？", x + w / 2, 378, 34, TEXT_PRIMARY, true);
            label(seen ? "已看过" : "尚未查看", x + w / 2, 450, 24, seen ? PRIMARY : ACCENT, true);
            label(seen ? "可以再打开" : "OK 打开", x + w / 2, 480, 20, TEXT_MUTED, true);
        }
        button(g.allSeen() ? "全部看好了，开始答题" : "看完全部盒子后开始答题", 360, 550, 560, 66, g.focus == g.boxes.length, g.allSeen());
        footer("左右选择盒子 · 下键选择开始 · 答题开始后盒子锁定");
    }
    private void viewBox(MemoryGame g) {
        header("盒子 " + (g.viewedBox + 1), "记住这一组图案，也记住它属于哪个盒子", "观察不限时");
        card(100, 180, 1080, 390, false, SURFACE);
        label("从左到右，记住顺序", 640, 233, 26, TEXT_SECONDARY, true);
        sequence(g.boxes[g.viewedBox], 640, 335, 260, 46, SURFACE, true);
        button("记住了，合上盒子", 410, 475, 460, 64, true);
        footer("按 OK 合上 · 全部看完之前，可以重新打开任意盒子");
    }
    private void story(MemoryGame g) {
        header(g.story.title, "先读完整个故事，再回答十二道题", "阅读 " + (g.readPage + 1) + " / " + g.story.paragraphs.length);
        card(60, 170, 1160, 390, false, SURFACE);
        label("第 " + (g.readPage + 1) + " 段", 100, 220, 24, ACCENT, false);
        paragraph(g.story.paragraphs[g.readPage], 100, 282, 1080, 32, 53, 5, TEXT_PRIMARY);
        for (int i = 0; i < 4; i++) { fill.setColor(i == g.readPage ? PRIMARY : (g.readMask & (1 << i)) != 0 ? TEXT_SECONDARY : OUTLINE); c.drawCircle(595 + i * 30, 590, 5, fill); }
        button(g.readPage == 3 ? "读好了，开始十二题" : "读好了，下一段", 400, 612, 480, 48, true);
        footer("左右翻页 · OK 继续 · 开始答题后正文隐藏 · 不限时");
    }
    private void question(MemoryGame g) {
        boolean review = g.screen == MemoryGame.REVIEW;
        int idx = review ? g.reviewIndex : g.questionIndex; MemoryQuestion q = g.questions[idx];
        header(review ? "逐题回顾" : MemoryGame.MODE_NAMES[g.mode],
                g.mode == MemoryGame.STORY ? g.story.title : g.mode == MemoryGame.PATTERN ? "回忆盒子的图案与顺序" : "选择正确的成语或释义",
                (review ? "回顾 " : "作答 ") + (idx + 1) + " / " + g.questions.length);
        paragraph(q.stem, 70, 192, 1140, 30, 41, 2, TEXT_PRIMARY);
        float top = review ? 254 : 300, height = review ? 104 : 132, gap = review ? 18 : 24;
        for (int i = 0; i < 4; i++) {
            float x = i % 2 == 0 ? 60 : 652, y = top + i / 2 * (height + gap);
            int color = review && i == q.correct ? SUCCESS : review && i == g.answers[idx] ? ERROR : PRIMARY;
            card(x, y, 568, height, !review && g.focus == i || review && (i == q.correct || i == g.answers[idx]), SURFACE, color);
            label(LETTERS[i], x + 23, y + 34, 23, review && i == q.correct ? SUCCESS : TEXT_MUTED, false);
            if (q.patterns != null) sequence(q.patterns[i], x + 310, y + (review ? 36 : 48), 142, review ? 20 : 25, SURFACE, false);
            else paragraphCentered(q.options[i], x + 74, y + (height > 120 ? 61 : 47), 470, 28, 35, 2, TEXT_PRIMARY);
            if (review && (i == q.correct || i == g.answers[idx])) label(i == q.correct ? "正确答案" : "你的选择", x + 24, y + height - 12, 18, color, false);
        }
        if (review) {
            label(g.answers[idx] == q.correct ? "这一题记对了" : "再看一次原文线索", 72, 516, 23, g.answers[idx] == q.correct ? SUCCESS : ACCENT, false);
            paragraph(q.evidence, 72, 552, 1136, 24, 34, 3, TEXT_SECONDARY);
            footer("左右查看上一题 / 下一题 · OK 返回结算");
        } else footer("方向选择 · OK 提交并进入下一题 · 全部答完后统一揭晓");
    }
    private void result(MemoryGame g, int best) {
        header(g.correctCount() == g.questions.length ? "全部记住了" : "本轮记忆完成", MemoryGame.MODE_NAMES[g.mode] + (g.mode == MemoryGame.STORY ? " · " + g.story.title : ""), g.practice ? "同一局重练" : "本轮结算");
        label(g.correctCount() + " / " + g.questions.length, 640, 272, 86, TEXT_PRIMARY, true);
        label("独立答对", 640, 320, 27, TEXT_SECONDARY, true);
        label(STARS[g.stars()], 640, 375, 36, ACCENT, true);
        label("准确率 " + percent(g.score()) + "    本模式最佳 " + percent(best), 640, 424, 25, TEXT_SECONDARY, true);
        String[] buttons = {"逐题回顾", "重新记忆本局", "换一局新内容", "返回模式首页"};
        for (int i = 0; i < 4; i++) button(buttons[i], i % 2 == 0 ? 180 : 660, 474 + i / 2 * 84, 440, 66, g.focus == i);
        footer(g.practice ? "重练用于巩固记忆，不刷新最佳纪录" : "可以先回顾，再重新阅读或观察同一局内容");
    }
    private void help() {
        fill.setColor(SCRIM); c.drawRect(0, 0, 1280, 720, fill);
        card(120, 80, 1040, 560, false, SURFACE_ELEVATED);
        label("记忆仓库 · 玩法说明", 640, 145, 34, PRIMARY, true);
        String[] lines = {
                "图案：轻松 3 盒、标准 4 盒、挑战 5 盒，每盒三个图案。",
                "先看完全部盒子，再按盒子顺序从四个选项中作答。",
                "故事：先读完四段正文，再连续回答十二道细节题。",
                "同一故事的人名、关系、物品和地点会在新局中变化。",
                "成语：保留五十条成语，混合补字、选成语和选释义。",
                "全部模式不限时；答题期间隐藏原内容，结束后统一回顾。",
                "进度自动保存；首页可续上次未完成内容。返回键交给宿主暂停。",
                "暂停菜单可回模式首页、重读本局或查看说明。重练不刷新纪录。"};
        for (int i = 0; i < lines.length; i++) label(lines[i], 166, 207 + i * 44, 24, TEXT_PRIMARY, false);
        label("OK 或菜单键关闭说明", 640, 607, 23, ACCENT, true);
    }
    static String percent(int value) { return (value / 10) + (value % 10 == 0 ? "" : "." + value % 10) + "%"; }
    private void button(String s, float x, float y, float w, float h, boolean selected) { button(s, x, y, w, h, selected, true); }
    private void button(String s, float x, float y, float w, float h, boolean selected, boolean enabled) {
        card(x, y, w, h, selected, selected ? SURFACE_ELEVATED : SURFACE);
        label(s, x + w / 2, y + h / 2 + 9, 26, enabled ? selected ? PRIMARY : TEXT_PRIMARY : TEXT_MUTED, true);
    }
    private void card(float x, float y, float w, float h, boolean selected, int color) { card(x, y, w, h, selected, color, PRIMARY); }
    private void card(float x, float y, float w, float h, boolean selected, int color, int outline) {
        rect.set(x, y, x + w, y + h); fill.setColor(color); c.drawRoundRect(rect, 16, 16, fill);
        if (selected) { stroke.setColor(outline); stroke.setStrokeWidth(3); c.drawRoundRect(rect, 16, 16, stroke); }
    }
    private void label(String s, float x, float y, float size, int color, boolean center) { label(s, x, y, size, color, center, center ? Paint.Align.CENTER : Paint.Align.LEFT); }
    private void label(String s, float x, float y, float size, int color, boolean center, Paint.Align align) {
        text.setTextAlign(align); text.setColor(color); text.setTextSize(size); c.drawText(s, x, y, text);
    }
    private List<String> wrap(String s, float width, float size) {
        text.setTextSize(size); List<String> lines = new ArrayList<>(); int start = 0;
        for (int i = 1; i <= s.length(); i++) if (text.measureText(s, start, i) > width) { lines.add(s.substring(start, i - 1)); start = i - 1; }
        if (start < s.length()) lines.add(s.substring(start)); return lines;
    }
    private void paragraph(String s, float x, float y, float width, float size, float height, int maxLines, int color) {
        List<String> lines = wrap(s, width, size); if (lines.size() > maxLines) truncatedText++;
        for (int i = 0; i < Math.min(lines.size(), maxLines); i++) label(lines.get(i), x, y + i * height, size, color, false);
    }
    private void paragraphCentered(String s, float x, float y, float width, float size, float height, int maxLines, int color) {
        List<String> lines = wrap(s, width, size); if (lines.size() > maxLines) truncatedText++;
        float top = y - (Math.min(lines.size(), maxLines) - 1) * height / 2;
        for (int i = 0; i < Math.min(lines.size(), maxLines); i++) label(lines.get(i), x + width / 2, top + i * height, size, color, true);
    }
    private void sequence(int[] icons, float center, float y, float spacing, float radius, int bg, boolean large) {
        for (int i = 0; i < icons.length; i++) {
            float x = center + (i - (icons.length - 1) / 2f) * spacing;
            icon(icons[i], x, y, radius, bg);
            label(MemoryGame.ICON_NAMES[icons[i]], x, y + radius + (large ? 39 : 26), large ? 28 : 20, TEXT_PRIMARY, true);
            if (large) label("0" + (i + 1), x, y - radius - 28, 20, TEXT_MUTED, true);
            if (i + 1 < icons.length) {
                float mid = x + spacing / 2; stroke.setStrokeWidth(2); stroke.setColor(OUTLINE);
                c.drawLine(mid - 12, y, mid + 12, y, stroke); c.drawLine(mid + 5, y - 6, mid + 12, y, stroke); c.drawLine(mid + 5, y + 6, mid + 12, y, stroke);
            }
        }
    }
    private void icon(int id, float x, float y, float r, int bg) {
        int color = ICON_COLORS[id]; fill.setColor(color); stroke.setColor(color); stroke.setStrokeWidth(Math.max(3, r * .14f));
        if (id == 0) {
            c.drawCircle(x - r * .28f, y + r * .12f, r * .66f, fill); c.drawCircle(x + r * .28f, y + r * .12f, r * .66f, fill);
            stroke.setColor(0xff86bd8b); c.drawLine(x, y - r * .45f, x + r * .16f, y - r, stroke);
        } else if (id == 1) {
            rect.set(x - r * .85f, y - r * .55f, x + r * .55f, y + r * .55f); c.drawOval(rect, fill);
            path.reset(); path.moveTo(x + r * .35f, y); path.lineTo(x + r, y - r * .65f); path.lineTo(x + r, y + r * .65f); path.close(); c.drawPath(path, fill);
            fill.setColor(bg); c.drawCircle(x - r * .48f, y - r * .08f, r * .08f, fill);
        } else if (id == 2) {
            c.drawCircle(x, y, r * .83f, fill); fill.setColor(bg); c.drawCircle(x + r * .46f, y - r * .24f, r * .72f, fill);
        } else if (id == 3) {
            path.reset(); for (int i = 0; i < 10; i++) { double a = -Math.PI / 2 + Math.PI * i / 5; float rr = i % 2 == 0 ? r : r * .45f; float px = x + (float) Math.cos(a) * rr, py = y + (float) Math.sin(a) * rr; if (i == 0) path.moveTo(px, py); else path.lineTo(px, py); } path.close(); c.drawPath(path, fill);
        } else if (id == 4) {
            path.reset(); path.moveTo(x - r, y); path.cubicTo(x - r, y - r * 1.2f, x + r, y - r * 1.2f, x + r, y); path.close(); c.drawPath(path, fill);
            c.drawLine(x, y, x, y + r * .88f, stroke); c.drawLine(x, y + r * .88f, x - r * .32f, y + r * .88f, stroke);
        } else if (id == 5) {
            rect.set(x - r, y - r * .72f, x - r * .06f, y + r * .72f); c.drawRoundRect(rect, 4, 4, fill);
            rect.set(x + r * .06f, y - r * .72f, x + r, y + r * .72f); c.drawRoundRect(rect, 4, 4, fill);
            stroke.setColor(bg); stroke.setStrokeWidth(2); c.drawLine(x - r * .8f, y - r * .3f, x - r * .24f, y - r * .3f, stroke); c.drawLine(x + r * .24f, y - r * .3f, x + r * .8f, y - r * .3f, stroke);
        } else if (id == 6) {
            for (int i = 0; i < 5; i++) { double a = i * Math.PI * 2 / 5; c.drawCircle(x + (float) Math.sin(a) * r * .5f, y + (float) Math.cos(a) * r * .5f, r * .38f, fill); }
            fill.setColor(ACCENT); c.drawCircle(x, y, r * .28f, fill);
        } else {
            c.drawCircle(x - r * .4f, y - r * .2f, r * .5f, stroke); c.drawLine(x, y + r * .05f, x + r * .85f, y + r * .75f, stroke);
            c.drawLine(x + r * .55f, y + r * .5f, x + r * .76f, y + r * .23f, stroke); c.drawLine(x + r * .8f, y + r * .7f, x + r, y + r * .44f, stroke);
        }
    }
}
