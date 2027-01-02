package tv.wanban.apps.memorywarehouse;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Short stories adapted from the player's examples, ordered by reading skill. */
final class StoryBank {
    static final int RECOMMENDED_QUESTIONS = 4, MAX_QUESTIONS = 6;
    static final String[] TITLES = {"小猫去公园", "超市买东西", "上学路上", "和奶奶包饺子", "河边钓鱼", "动物园的一天"};
    static final String[] LEVELS = {"初级", "中级", "高级"};
    static final String[] DESCRIPTIONS = {
        "初级 · 找人物和地点 · 4题", "初级 · 找物品和颜色 · 4题",
        "中级 · 分清人物和动作 · 4题", "中级 · 记住先后与细节 · 4题",
        "高级 · 顺序与简单推想 · 4题", "高级 · 串起多个线索 · 4题"};
    static String level(int template) { return LEVELS[template / 2]; }

    static final class Story {
        final int template;
        final String title;
        final String[] paragraphs;
        final MemoryQuestion[] questions;
        Story(int template, String text, List<MemoryQuestion> questions) {
            this.template = template; title = TITLES[template]; paragraphs = new String[]{text};
            this.questions = questions.toArray(new MemoryQuestion[0]);
        }
    }
    private final Random rng;
    private final List<MemoryQuestion> questions = new ArrayList<>();
    private final int template;
    private StoryBank(int template, long seed) { this.template = template; rng = new Random(seed); }
    static Story generate(int template, long seed) {
        if (template < 0 || template >= TITLES.length) throw new IllegalArgumentException("story template");
        StoryBank b = new StoryBank(template, seed);
        switch (template) {
            case 0: return b.park(); case 1: return b.shop(); case 2: return b.school();
            case 3: return b.dumplings(); case 4: return b.fishing(); default: return b.zoo();
        }
    }
    private String pick(String... values) { return values[rng.nextInt(values.length)]; }
    private void q(String id, String stem, String answer, String clue, String... distractors) {
        question(id, stem, answer, clue, clue, distractors);
    }
    private void question(String id, String stem, String answer, String clue, String evidence, String... distractors) {
        List<String> choices = new ArrayList<>(); choices.add(answer);
        for (String value : distractors) if (!choices.contains(value)) choices.add(value);
        if (choices.size() != 4 || !evidence.contains(answer)) throw new IllegalStateException("bad question: " + id);
        Collections.shuffle(choices, rng);
        questions.add(new MemoryQuestion(template + "." + id, stem, choices.toArray(new String[0]), choices.indexOf(answer), evidence, null, clue));
    }
    private Story finish(String text) {
        if (questions.size() != RECOMMENDED_QUESTIONS || questions.size() > MAX_QUESTIONS)
            throw new IllegalStateException("Four questions recommended, six maximum");
        // Keep a gentle teaching order; only the answer slots vary.
        return new Story(template, text, questions);
    }
    private Story park() {
        String name = pick("小红", "小丽", "小美");
        String a = "小猫带着" + name + "去公园。";
        String b = "路上遇到一只小狗，小狗摇着尾巴跟着他们。";
        String c = "到了公园，" + name + "坐在长椅上，小猫去追蝴蝶。";
        q("companion", "小猫带谁去公园？", name, a, "妈妈", "爸爸", "奶奶");
        q("animal", "他们在路上遇到了什么动物？", "小狗", b, "小兔", "小鸭", "小马");
        q("seat", name + "坐在哪里？", "长椅上", c, "草地上", "石桥上", "车子里");
        q("chase", "小猫去追什么？", "蝴蝶", c, "皮球", "树叶", "小鸟");
        return finish(a + b + c);
    }
    private Story shop() {
        String name = pick("小明", "小强", "小林"), color = pick("蓝色", "红色", "黄色");
        String a = "妈妈让" + name + "去超市买一瓶牛奶和一袋面包。";
        String b = name + "出门时带了一把" + color + "的伞。";
        String c = "他在超市门口遇到同学小华，两人一起进去。";
        q("shopping", "妈妈让" + name + "买什么？", "一瓶牛奶和一袋面包", a, "一袋苹果和一盒饼干", "一瓶水和一袋糖果", "一本书和一支笔");
        q("umbrella", name + "带的伞是什么颜色？", color, b, "绿色", "白色", "紫色");
        q("classmate", name + "在超市门口遇到了谁？", "小华", c, "老师", "爸爸", "奶奶");
        q("destination", "妈妈让" + name + "去哪里买东西？", "超市", a, "公园", "学校", "图书馆");
        return finish(a + b + c);
    }
    private Story school() {
        String name = pick("小丽", "小红", "小美");
        String a = "早上，爸爸开车送" + name + "去学校。车上还有" + name + "的弟弟小刚。";
        String b = "经过红绿灯时，爸爸停下车等绿灯。";
        String c = name + "在车上背古诗，小刚在看窗外的小鸟。";
        q("traffic", "爸爸在红绿灯前做了什么？", "停下车等绿灯", b, "下车买面包", "转头回家", "把车开进公园");
        question("activities", name + "和小刚分别在车上做什么？", "背古诗；看小鸟", c, c + "对应顺序：背古诗；看小鸟。", "看小鸟；背古诗", "看书；睡觉", "唱歌；画画");
        question("passengers", "车上除了" + name + "，还有谁？", "爸爸和弟弟小刚", a, a + "合起来是爸爸和弟弟小刚。", "妈妈和奶奶", "老师和小华", "爷爷和姐姐");
        q("destination", "爸爸开车送" + name + "去哪里？", "学校", a, "超市", "动物园", "河边");
        return finish(a + b + c);
    }
    private Story dumplings() {
        String name = pick("妞妞", "朵朵", "圆圆"), filling = pick("白菜猪肉", "韭菜鸡蛋");
        String a = "奶奶在厨房做饺子。她先和面，再剁馅，馅是" + filling + "的。";
        String b = "小孙女" + name + "跑进来要帮忙。";
        String c = "奶奶给了" + name + "一小块面，" + name + "包了一个歪歪扭扭的饺子。";
        q("order", "奶奶先做什么，再做什么？", "先和面，再剁馅", a, "先剁馅，再和面", "先煮饺子，再和面", "先吃饺子，再剁馅");
        q("filling", "饺子馅是什么的？", filling, a, "玉米虾仁", "香菇牛肉", "番茄鸡蛋");
        q("shape", name + "包的饺子怎么样？", "歪歪扭扭", c, "圆圆滚滚", "方方正正", "像一朵花");
        q("help", "奶奶给了" + name + "什么来帮忙？", "一小块面", c, "一碗汤", "一把青菜", "一颗糖");
        return finish(a + b + c);
    }
    private Story fishing() {
        String name = pick("小强", "小明", "小林"), color = pick("红色", "蓝色", "黄色");
        String a = "周末，" + name + "和爸爸去河边钓鱼。他们带了一个" + color + "的桶和两根鱼竿。";
        String b = name + "先钓到一条小鱼，爸爸后来钓到一条大鱼。";
        String c = "回家前，他们把小鱼放回了河里。";
        question("release", "想一想：把还小的鱼放回河里，可以让它怎样？", "继续在河里长大", b + c,
                b + c + "推想：小鱼还小，放回去可以让它继续在河里长大。", "住进家里的桶中", "变成一根鱼竿", "帮忙提桶回家");
        question("first", "谁先钓到鱼，钓到的是大鱼还是小鱼？", name + "先钓到小鱼", b, b + "所以是" + name + "先钓到小鱼。", "爸爸先钓到大鱼", name + "先钓到大鱼", "爸爸先钓到小鱼");
        q("bucket", "他们带的桶是什么颜色？", color, a, "绿色", "白色", "紫色");
        q("ending", "回家前，小鱼最后去了哪里？", "河里", c, "家里的鱼缸", "学校的水池", "超市里");
        return finish(a + b + c);
    }
    private Story zoo() {
        String animal = pick("猴子", "松鼠"), drink = pick("水", "果汁");
        String a = "老师带小朋友们去动物园。大家先看了" + animal + "，" + animal + "在树上跳来跳去。";
        String b = "然后去看大象，大象用鼻子卷起一根树枝。";
        String c = "最后，老师让大家在长椅上休息，每人发了一瓶" + drink + "。";
        q("elephant", "大象用鼻子做了什么？", "卷起一根树枝", b, "举起一块石头", "摘下一顶帽子", "捡起一只皮球");
        question("after", "小朋友们看完大象之后做了什么？", "在长椅上休息", b + c, b + c + "连起来看，看完大象后在长椅上休息。", "回去看" + animal, "走进了学校", "去河边钓鱼");
        question("when", "老师发饮料是在看" + animal + "之前还是之后？", "看" + animal + "之后", a + b + c,
                "原文先看" + animal + "，然后看大象，最后休息发饮料。合起来是看" + animal + "之后。", "看" + animal + "之前", "还没进动物园时", "故事没有提到饮料");
        question("route", "休息喝饮料前，大家依次看了哪些动物？", "先看" + animal + "，再看大象", a + b,
                a + b + "合起来是先看" + animal + "，再看大象。", "先看大象，再看" + animal, "先看小狗，再看小猫", "先看小鱼，再看蝴蝶");
        return finish(a + b + c);
    }
}
