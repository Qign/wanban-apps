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
        else if (g.screen == MemoryGame.SHELF_STUDY || g.screen == MemoryGame.SHELF_PLACE || g.screen == MemoryGame.REVIEW && g.mode == MemoryGame.SHELF) shelf(g);
        else if (g.screen == MemoryGame.ROUTE_WATCH || g.screen == MemoryGame.ROUTE_WALK || g.screen == MemoryGame.REVIEW && g.mode == MemoryGame.ROUTE) route(g);
        else if (g.screen == MemoryGame.QUESTIONS || g.screen == MemoryGame.REVIEW) question(g);
        else result(g, best);
        if (!g.notice.isEmpty()) {
            fill.setColor(BACKGROUND); c.drawRect(52, 91, 1228, 137, fill);
            label(g.notice, 640, 120, 23, ACCENT, true);
        }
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
        header("记忆仓库", "先认真看，再慢慢想 · 五种不限时练习", "v" + MemoryGame.VERSION);
        String[] descriptions = {"记住每个盒子里的图案顺序", "六篇短故事，每篇四题", "补字、选成语与释义", "观察货架，把物品逐件放回", "看小猫走一遍，自己重走路线"};
        for (int i = 0; i < 5; i++) {
            float x = 60 + i % 3 * 396, y = 166 + i / 3 * 178;
            card(x, y, 368, 158, g.focus == i, SURFACE);
            if (i == 4) cat(x + 48, y + 49, 22);
            else icon(i == 0 ? 3 : i == 1 ? 5 : i == 2 ? 6 : 7, x + 48, y + 49, 22, SURFACE);
            label(MemoryGame.MODE_NAMES[i], x + 88, y + 59, 30, TEXT_PRIMARY, false);
            label(descriptions[i], x + 24, y + 105, 23, TEXT_SECONDARY, false);
            label(g.focus == i ? "按 OK 开始" : "选择模式", x + 24, y + 138, 20, g.focus == i ? PRIMARY : TEXT_MUTED, false);
        }
        label("各难度分别记录", 1036, 392, 25, PRIMARY, true);
        label("当前最佳 " + percent(best), 1036, 438, 24, TEXT_SECONDARY, true);
        label("记住多少，都有收获", 1036, 476, 22, TEXT_MUTED, true);
        card(60, 526, 1160, 64, g.focus == 5, SURFACE);
        label("练习难度", 84, 566, 25, TEXT_PRIMARY, false);
        for (int i = 0; i < 3; i++) {
            float x = 378 + i * 276; card(x, 534, 258, 48, g.focus == 5 && g.difficulty == i, g.difficulty == i ? SURFACE_ELEVATED : SURFACE);
            String detail = g.mode == MemoryGame.ROUTE ? (i == 0 ? "3–5 步" : i == 1 ? "6–10 步" : "11–15 步") :
                    g.mode == MemoryGame.SHELF ? (i == 0 ? "2–3 件" : i == 1 ? "4–5 件" : "6–8 件") : g.mode == MemoryGame.PATTERN ? (i + 3) + " 盒" : "不限时";
            label(MemoryGame.DIFFICULTIES[i] + " · " + detail, x + 129, 566, 23, g.difficulty == i ? PRIMARY : TEXT_MUTED, true);
        }
        if (g.hasSaved) button("继续上次未完成的记忆", 360, 606, 560, 52, g.focus == 6);
        else label(g.mode == MemoryGame.STORY ? "故事难度随篇目递进，请进入后选篇" : g.mode == MemoryGame.IDIOM ? "成语固定十二题，不分难度" : "不限时 · 记好再开始 · 完成后统一回顾", 640, 638, 24, TEXT_SECONDARY, true);
        footer("方向选择模式 / 难度 · 难度行左右调整，OK 开始 · 菜单键说明");
    }
    private void storyPicker(MemoryGame g) {
        header("故事记忆", "建议从 01 开始：初级 → 中级 → 高级，每篇四题", "短故事 · 不限时");
        for (int i = 0; i < 6; i++) {
            float x = i % 2 == 0 ? 60 : 652, y = 166 + i / 2 * 144;
            card(x, y, 568, 124, g.focus == i, SURFACE);
            label("0" + (i + 1), x + 40, y + 52, 28, ACCENT, false);
            label(StoryBank.TITLES[i], x + 100, y + 48, 29, TEXT_PRIMARY, false);
            label(StoryBank.DESCRIPTIONS[i], x + 100, y + 91, 23, TEXT_SECONDARY, false);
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
        header(g.story.title, "读懂这个短故事，再回答 " + g.questions.length + " 道题", StoryBank.level(g.storyTemplate) + " · 阅读不限时");
        card(60, 170, 1160, 390, false, SURFACE);
        label("短故事 · " + (g.storyTemplate + 1) + " / " + StoryBank.TITLES.length, 100, 220, 24, ACCENT, false);
        paragraph(g.story.paragraphs[g.readPage], 100, 282, 1080, 32, 53, 5, TEXT_PRIMARY);
        for (int i = 0; i < g.story.paragraphs.length; i++) { fill.setColor(i == g.readPage ? PRIMARY : (g.readMask & (1 << i)) != 0 ? TEXT_SECONDARY : OUTLINE); c.drawCircle(640 + (i - (g.story.paragraphs.length - 1) / 2f) * 30, 590, 5, fill); }
        button(g.readPage == g.story.paragraphs.length - 1 ? "读好了，开始 " + g.questions.length + " 题" : "读好了，下一段", 400, 612, 480, 48, true);
        footer("慢慢读，记好再按 OK · 答题时正文隐藏 · 答完可回顾");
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
    private void shelf(MemoryGame g) {
        SpatialMemory s = g.spatial;
        boolean study = g.screen == MemoryGame.SHELF_STUDY, review = g.screen == MemoryGame.REVIEW;
        int current = review ? g.reviewIndex : s.item;
        header(review ? "物品原位回顾" : "物品归位", study ? "记住每件物品的位置，准备好再开始" : review ? "货架展示原来的位置，左右逐件对照" : "把右侧物品放回原位，完成前可以调整", MemoryGame.DIFFICULTIES[g.difficulty] + " · " + s.items.length + " 件");
        float cw = 744f / s.cols, ch = 420f / s.rows;
        for (int cell = 0; cell < s.cells(); cell++) {
            float x = 60 + cell % s.cols * cw, y = 170 + cell / s.cols * ch;
            boolean selected = !study && !review && g.focus == cell || review && s.homes[current] == cell;
            card(x, y, cw - 14, ch - 14, selected, SURFACE, review ? SUCCESS : PRIMARY);
            label(Integer.toString(cell + 1), x + 14, y + 28, 20, TEXT_MUTED, false);
            int obj = s.occupant(cell, study || review);
            if (obj >= 0) {
                float radius = s.rows == 3 ? 25 : 38, cy = y + ch * .43f;
                icon(s.items[obj], x + (cw - 14) / 2, cy, radius, SURFACE);
                label(MemoryGame.ICON_NAMES[s.items[obj]], x + (cw - 14) / 2, cy + radius + 28, 24, TEXT_PRIMARY, true);
            }
        }
        card(844, 170, 376, 406, false, SURFACE);
        label(study ? "观察货架" : review ? "逐件对照" : "当前要归位的物品", 1032, 215, 25, PRIMARY, true);
        if (study) {
            icon(7, 1032, 303, 42, SURFACE);
            label("共 " + s.items.length + " 件物品", 1032, 396, 30, TEXT_PRIMARY, true);
            label("慢慢看，不用赶时间", 1032, 445, 24, TEXT_SECONDARY, true);
            label("开始后原物品会隐藏", 1032, 486, 24, TEXT_SECONDARY, true);
        } else {
            icon(s.items[current], 1032, 300, 43, SURFACE);
            label(MemoryGame.ICON_NAMES[s.items[current]], 1032, 385, 34, TEXT_PRIMARY, true);
            if (review) {
                label("原位：第 " + (s.homes[current] + 1) + " 格", 1032, 442, 26, SUCCESS, true);
                label("你放：第 " + (s.placed[current] + 1) + " 格", 1032, 485, 26, s.placed[current] == s.homes[current] ? SUCCESS : ACCENT, true);
                label(s.placed[current] == s.homes[current] ? "这件记对了" : "再记住它的位置", 1032, 537, 24, TEXT_SECONDARY, true);
            } else {
                label("已放 " + s.placedCount() + " / " + s.items.length, 1032, 441, 27, TEXT_PRIMARY, true);
                label(s.placed[current] < 0 ? "选择格子，按 OK 放下" : "可选空格重新放置", 1032, 489, 24, TEXT_SECONDARY, true);
                label("下方按钮可切换物品", 1032, 534, 24, TEXT_SECONDARY, true);
            }
        }
        if (study) button("记好了，开始归位", 360, 606, 560, 52, true);
        else if (review) label("第 " + (current + 1) + " / " + s.items.length + " 件 · 左右查看 · OK 返回结算", 640, 628, 25, TEXT_SECONDARY, true);
        else {
            button("上一件物品", 60, 606, 368, 52, g.focus == s.cells());
            button("下一件物品", 456, 606, 368, 52, g.focus == s.cells() + 1);
            button("完成归位", 852, 606, 368, 52, g.focus == s.cells() + 2, s.placedCount() == s.items.length);
        }
        footer(study ? "不限时观察 · OK 开始 · 返回键暂停" : review ? "原位与本次摆放逐件对照，记对一件也算进步" : "方向选格 · OK 放下 · 货架最下方向下选择按钮 · 上键回货架");
    }
    private void route(MemoryGame g) {
        SpatialMemory s = g.spatial;
        boolean watch = g.screen == MemoryGame.ROUTE_WATCH, review = g.screen == MemoryGame.REVIEW;
        header(review ? "路线对照回顾" : "路线记忆", review ? "左右逐步对照，按相同步序的方向计分" : watch ? "看小猫走一遍，再自己完整重走" : "回忆刚才的走法，方向键每按一次走一格", MemoryGame.DIFFICULTIES[g.difficulty] + " · " + s.steps + " 步");
        if (review) {
            int step = g.reviewIndex + 1;
            label("原路线", 350, 199, 27, SUCCESS, true);
            label("你走的路线", 930, 199, 27, ACCENT, true);
            routeBoard(s, s.route, s.steps, 60, 222, 550, 355, SUCCESS, step, false);
            routeBoard(s, s.walked, s.used, 670, 222, 550, 355, ACCENT, step, false);
            int expected = s.direction(s.route[step - 1], s.route[step]), actual = s.direction(s.walked[step - 1], s.walked[step]);
            label("第 " + step + " 步：应向" + SpatialMemory.DIRECTIONS[expected] + "，你向" + SpatialMemory.DIRECTIONS[actual] + (expected == actual ? " · 记对了" : " · 方向不同"), 640, 609, 28, expected == actual ? SUCCESS : ACCENT, true);
            int first = s.firstDifference();
            label(first == 0 ? "整条路线完整复现了" : "首次出现不同：第 " + first + " 步", 640, 651, 23, TEXT_SECONDARY, true);
            footer("左右逐步对照 · OK 返回结算"); return;
        }
        routeBoard(s, watch ? s.route : s.walked, watch ? s.shown : s.used, 60, 168, 744, 420, watch ? PRIMARY : ACCENT, 0, true);
        card(844, 170, 376, 418, false, SURFACE);
        label(watch ? s.shown < s.steps ? "正在演示" : "路线已走完" : "轮到你来走", 1032, 218, 28, PRIMARY, true);
        cat(1032, 292, 40);
        label((watch ? s.shown : s.used) + " / " + s.steps + " 步", 1032, 383, 40, TEXT_PRIMARY, true);
        if (watch) {
            label("共 " + s.turns + " 次转弯", 1032, 434, 25, TEXT_SECONDARY, true);
            label("走完后保留完整路线", 1032, 480, 24, TEXT_SECONDARY, true);
            label("看好再开始，可反复重播", 1032, 524, 23, TEXT_SECONDARY, true);
            button("记好了，自己走", 180, 606, 440, 52, g.focus == 0, s.shown == s.steps);
            button("重播路线", 660, 606, 440, 52, g.focus == 1);
        } else {
            label("按顺序重走原路线", 1032, 437, 25, TEXT_SECONDARY, true);
            label("原脚印和终点已隐藏", 1032, 481, 24, TEXT_SECONDARY, true);
            label("按 OK 可撤回或提交", 1032, 525, 24, TEXT_SECONDARY, true);
            if (s.controls) {
                button("撤回一步", 60, 606, 368, 52, g.focus == 0, s.used > 0);
                button("提交路线", 456, 606, 368, 52, g.focus == 1, s.used == s.steps);
                button("继续走", 852, 606, 368, 52, g.focus == 2);
            } else label("OK 打开操作：撤回一步 / 提交路线 / 继续走", 640, 635, 26, PRIMARY, true);
        }
        footer(watch ? "演示与观察不限时 · 左右选择，OK 确认 · 返回键暂停" : s.controls ? "方向选择操作 · OK 确认 · 提交前可撤回调整" : "方向键逐格移动，不长按连走 · OK 打开操作 · 返回键暂停");
    }
    private void routeBoard(SpatialMemory s, int[] points, int count, float x, float y, float w, float h, int color, int highlight, boolean character) {
        float pitch = Math.min(w / s.cols, h / s.rows), size = pitch - 8;
        float ox = x + (w - s.cols * pitch) / 2, oy = y + (h - s.rows * pitch) / 2;
        for (int cell = 0; cell < s.cells(); cell++) card(ox + cell % s.cols * pitch + 4, oy + cell / s.cols * pitch + 4, size, size, false, SURFACE);
        stroke.setColor(color); stroke.setStrokeWidth(5);
        for (int i = 1; i <= count; i++) {
            float x1 = ox + (points[i - 1] % s.cols + .5f) * pitch, y1 = oy + (points[i - 1] / s.cols + .5f) * pitch;
            float x2 = ox + (points[i] % s.cols + .5f) * pitch, y2 = oy + (points[i] / s.cols + .5f) * pitch;
            c.drawLine(x1, y1, x2, y2, stroke);
        }
        for (int i = 0; i <= count; i++) {
            float px = ox + (points[i] % s.cols + .5f) * pitch, py = oy + (points[i] / s.cols + .5f) * pitch;
            fill.setColor(color); c.drawCircle(px, py, i == highlight ? 17 : 8, fill);
            if (i == highlight && highlight > 0) label(Integer.toString(i), px, py + 7, 20, BACKGROUND, true);
        }
        float sx = ox + (points[0] % s.cols + .5f) * pitch, sy = oy + (points[0] / s.cols + .5f) * pitch;
        label("起", sx, sy + pitch * .36f, 19, TEXT_SECONDARY, true);
        if (character) cat(ox + (points[count] % s.cols + .5f) * pitch, oy + (points[count] / s.cols + .5f) * pitch, pitch * .22f);
    }
    private void cat(float x, float y, float r) {
        fill.setColor(0xffe8c495);
        path.reset(); path.moveTo(x - r, y); path.lineTo(x - r, y - r); path.lineTo(x - r * .25f, y - r * .5f);
        path.lineTo(x + r * .25f, y - r * .5f); path.lineTo(x + r, y - r); path.lineTo(x + r, y); path.close(); c.drawPath(path, fill);
        c.drawCircle(x, y, r, fill); fill.setColor(BACKGROUND);
        c.drawCircle(x - r * .36f, y - r * .05f, r * .1f, fill); c.drawCircle(x + r * .36f, y - r * .05f, r * .1f, fill);
        c.drawCircle(x, y + r * .28f, r * .09f, fill);
    }
    private void result(MemoryGame g, int best) {
        header(g.correctCount() == g.totalCount() ? "全部记住了" : "本轮记忆完成", MemoryGame.MODE_NAMES[g.mode] + (g.mode == MemoryGame.STORY ? " · " + g.story.title : g.spatialMode() ? " · " + MemoryGame.DIFFICULTIES[g.difficulty] : ""), g.practice ? "同一局重练" : "本轮结算");
        label(g.correctCount() + " / " + g.totalCount(), 640, 272, 86, TEXT_PRIMARY, true);
        label(g.mode == MemoryGame.SHELF ? "物品放对位置" : g.mode == MemoryGame.ROUTE ? "按顺序记对方向" : "独立答对", 640, 320, 27, TEXT_SECONDARY, true);
        label(STARS[g.stars()], 640, 375, 36, ACCENT, true);
        label("准确率 " + percent(g.score()) + "    当前练习最佳 " + percent(best), 640, 424, 25, TEXT_SECONDARY, true);
        String next = g.mode != MemoryGame.STORY ? "换一局新内容" :
                g.storyTemplate + 1 < StoryBank.TITLES.length ? "下一篇 · " + StoryBank.level(g.storyTemplate + 1) : "回到初级选故事";
        String[] buttons = {g.mode == MemoryGame.SHELF ? "查看物品原位" : g.mode == MemoryGame.ROUTE ? "对照两条路线" : "逐题回顾", "重新记忆本局", next, "返回模式首页"};
        for (int i = 0; i < 4; i++) button(buttons[i], i % 2 == 0 ? 180 : 660, 474 + i / 2 * 84, 440, 66, g.focus == i);
        footer(g.practice ? "重练用于巩固记忆，不刷新最佳纪录" : "可以先回顾，再重新阅读或观察同一局内容");
    }
    private void help() {
        fill.setColor(SCRIM); c.drawRect(0, 0, 1280, 720, fill);
        card(120, 80, 1040, 560, false, SURFACE_ELEVATED);
        label("记忆仓库 · 玩法说明", 640, 145, 34, PRIMARY, true);
        String[] lines = {
                "图案：轻松 3 盒、标准 4 盒、挑战 5 盒，每盒三个图案。",
                "故事：六篇短故事，每篇四题，从找信息到关联线索。",
                "成语：五十条成语，混合补字、选成语和选释义。",
                "归位：轻松 2–3 件、标准 4–5 件、挑战 6–8 件。",
                "方向选格，OK 放下；下方切换物品调整，放齐后完成。",
                "路线：轻松 3–5 步、标准 6–10 步、挑战 11–15 步。",
                "看完可重播；开始后每按一次方向走一格，OK 撤回 / 提交。",
                "全部不限时，结束后统一回顾；路线按相同步序的方向计分。",
                "进度自动保存；返回键打开宿主暂停，可回首页或重新记忆。",
                "各难度分别记最佳准确率，重练不刷新纪录，旧分数保留。"};
        for (int i = 0; i < lines.length; i++) label(lines[i], 166, 196 + i * 39, 24, TEXT_PRIMARY, false);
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
