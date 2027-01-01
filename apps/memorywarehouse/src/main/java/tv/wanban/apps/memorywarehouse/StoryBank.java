package tv.wanban.apps.memorywarehouse;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Offline original stories. Text, answers and evidence share the same sampled facts. */
final class StoryBank {
    static final String[] TITLES = {"公园野餐", "包裹接力", "图书馆的一天", "院子里的生日会", "小镇赶集"};
    static final String[] DESCRIPTIONS = {"物品归属 · 颜色与地点", "人物关系 · 转交与去向", "借还书籍 · 数字与位置", "亲友关系 · 礼物与顺序", "逛摊路线 · 购买与遗落"};
    static final String[] NAMES = {"小满", "小禾", "阿宁", "大可", "小夏", "小川", "小桃", "小远", "小米", "阿秋", "小雨", "可可"};
    static final String[] COLORS = {"蓝色", "黄色", "红色", "绿色", "白色", "紫色"};
    static final String[] GATES = {"东门", "南门", "西门", "北门"};
    static final String[] SIBLINGS = {"姐姐", "哥哥", "表姐", "表哥"};
    static final String[] FRIENDS = {"朋友", "同学", "邻居", "表亲"};
    static final String[] FLOORS = {"一楼", "二楼", "三楼", "四楼"};

    static final class Story {
        final int template;
        final String title;
        final String[] paragraphs;
        final MemoryQuestion[] questions;
        Story(int template, String[] paragraphs, List<MemoryQuestion> questions) {
            this.template = template; this.title = TITLES[template]; this.paragraphs = paragraphs;
            this.questions = questions.toArray(new MemoryQuestion[0]);
        }
    }

    private final Random rng;
    private final List<MemoryQuestion> questions = new ArrayList<>();
    private int template;
    private StoryBank(long seed) { rng = new Random(seed); }

    static Story generate(int template, long seed) {
        if (template < 0 || template >= TITLES.length) throw new IllegalArgumentException("story template");
        StoryBank b = new StoryBank(seed); b.template = template;
        switch (template) {
            case 0: return b.picnic();
            case 1: return b.parcel();
            case 2: return b.library();
            case 3: return b.birthday();
            default: return b.market();
        }
    }

    private String pick(String... values) { return values[rng.nextInt(values.length)]; }
    private String[] sample(String[] values, int count) {
        List<String> copy = new ArrayList<>(Arrays.asList(values)); Collections.shuffle(copy, rng);
        return copy.subList(0, count).toArray(new String[0]);
    }
    private void q(String fact, String stem, String answer, String evidence, String... pool) {
        List<String> choices = new ArrayList<>();
        for (String value : pool) if (!value.equals(answer) && !choices.contains(value)) choices.add(value);
        if (choices.size() < 3 || !evidence.contains(answer)) throw new IllegalStateException("bad fact: " + fact);
        Collections.shuffle(choices, rng);
        choices = new ArrayList<>(choices.subList(0, 3)); choices.add(answer); Collections.shuffle(choices, rng);
        questions.add(new MemoryQuestion(template + "." + fact, stem, choices.toArray(new String[0]), choices.indexOf(answer), evidence));
    }
    private Story finish(String... paragraphs) {
        if (questions.size() != 12) throw new IllegalStateException("Each story needs twelve distinct facts");
        Collections.shuffle(questions, rng);
        return new Story(template, paragraphs, questions);
    }

    private Story picnic() {
        String[] n = sample(NAMES, 4), owners = sample(new String[]{n[0], n[1], n[2]}, 3);
        String relation = pick(SIBLINGS), friend = pick("朋友", "同学", "邻居", "表亲");
        String[] parks = {"湖心公园", "青石公园", "柳岸公园", "松林公园"};
        String park = pick(parks), gate = pick(GATES), bag = pick(COLORS), mat = pick(COLORS);
        String[] fruits = {"苹果", "橘子", "桃子", "梨子"}, foods = {"三明治", "饭团", "面包", "饼干"};
        String fruit = pick(fruits), food = pick(foods);
        String[] pets = {"豆包", "团子", "芝麻", "汤圆"}; String pet = pick(pets);
        String[] stops = {"石桥边", "荷花池边", "小溪边", "湖边木栈道"}; String stop = pick(stops);
        String[] spots = {"大榕树下", "凉亭旁", "花坛旁", "草地中央"}; String spot = pick(spots);
        String retriever = pick(n[0], n[1], n[2]);
        String a = "周六早晨，" + n[0] + "和自己的" + relation + n[1] + "，约上" + n[0] + "的" + friend + n[2] + "去" + park + "野餐。三人在" + gate + "集合。";
        String b = owners[0] + "背着" + bag + "背包，包里装着" + fruit + "；" + owners[1] + "提着竹篮，篮里装着" + food + "。";
        String c = owners[2] + "带来" + mat + "野餐垫，还牵着小狗" + pet + "。大家先去" + stop + "看鱼，再到" + spot + "铺好垫子。";
        String d = "离开时，" + n[0] + "发现红色水壶落在长椅上，" + retriever + "回去取了回来。大家收好东西，一起离开了公园。";
        q("relationship", n[1] + "是" + n[0] + "的什么人？", relation, a, SIBLINGS);
        q("park", "大家约在哪个公园野餐？", park, a, parks);
        q("gate", "三人在哪个入口集合？", gate, a, GATES);
        q("bag_color", owners[0] + "的背包是什么颜色？", bag, b, COLORS);
        q("fruit", owners[0] + "的背包里装着什么？", fruit, b, fruits);
        q("food", "竹篮里装着什么食物？", food, b, foods);
        q("mat_owner", "谁带来了野餐垫？", owners[2], c, n);
        q("mat_color", "野餐垫是什么颜色？", mat, c, COLORS);
        q("pet", "小狗叫什么名字？", pet, c, pets);
        q("first_stop", "大家先到哪里看鱼？", stop, c, stops);
        q("picnic_spot", "大家在哪里铺开野餐垫？", spot, c, spots);
        q("retriever", "谁回去取回了水壶？", retriever, d, n);
        return finish(a, b, c, d);
    }

    private Story parcel() {
        String[] n = sample(NAMES, 4); String relation = pick(SIBLINGS), helper = pick("朋友", "同学", "邻居", "同事");
        String receiver = pick("奶奶", "外婆", "爷爷", "外公"), color = pick(COLORS);
        String[] pickups = {"社区驿站", "小区门卫室", "街角邮局", "便民服务站"}; String pickup = pick(pickups);
        String[] gifts = {"围巾", "手套", "茶叶", "相册"}; String gift = pick(gifts);
        String[] errands = {"修自行车", "取眼镜", "办理借书证", "给手机换电池"}; String errand = pick(errands);
        String[] buildings = {"一号楼", "二号楼", "三号楼", "四号楼"}; String building = pick(buildings);
        String[][] routes = {{"面包店", "买了一袋吐司"}, {"水果店", "买了一袋苹果"}, {"文具店", "买了一支铅笔"}, {"花店", "买了一束鲜花"}};
        String[] route = routes[rng.nextInt(routes.length)];
        String[] returns = {"菜市场", "社区活动室", "小公园", "老朋友家"}; String from = pick(returns);
        String[] places = {"衣柜顶层", "客厅抽屉里", "卧室书架上", "玄关柜里"}; String place = pick(places);
        String a = "周二下午，" + n[0] + "在" + pickup + "拿到了自己的" + relation + n[1] + "寄来的包裹。包裹用" + color + "盒子装着，里面装着" + gift + "，收件人是" + n[0] + "的" + receiver + "。";
        String b = n[0] + "要赶去" + errand + "，便把盒子交给自己的" + helper + n[2] + "，请" + n[2] + "送给住在" + building + "的" + receiver + "。";
        String c = n[2] + "先去" + route[0] + route[1] + "，再到" + building + "。" + receiver + "不在家，" + n[2] + "把盒子交给住在隔壁的" + n[3] + "，请" + n[3] + "转交。";
        String d = "傍晚，" + receiver + "从" + from + "回来，从" + n[3] + "那里取走盒子，放在" + place + "。这份礼物终于送到了。";
        q("sender", "包裹是谁寄来的？", n[1], a, n);
        q("relationship", n[1] + "是" + n[0] + "的什么人？", relation, a, SIBLINGS);
        q("pickup", n[0] + "在哪里拿到包裹？", pickup, a, pickups);
        q("box_color", "包裹盒是什么颜色？", color, a, COLORS);
        q("gift", "包裹里装着什么？", gift, a, gifts);
        q("errand", n[0] + "要赶去做什么事？", errand, b, errands);
        q("helper_relationship", n[2] + "是" + n[0] + "的什么人？", helper, b, "朋友", "同学", "邻居", "同事");
        q("building", "包裹原本要送到几号楼？", building, b, buildings);
        q("shop", n[2] + "去收件人家之前，顺路去了哪家店？", route[0], c, "面包店", "水果店", "文具店", "花店");
        q("custodian", "收件人不在家时，谁暂时代收了包裹？", n[3], c, n);
        q("return_from", "收件人傍晚从哪里回来？", from, d, returns);
        q("final_location", "包裹最终被放在哪里？", place, d, places);
        return finish(a, b, c, d);
    }

    private Story library() {
        String[] n = sample(NAMES, 4); String relation = pick(FRIENDS);
        String[] times = {"两点", "三点", "四点", "五点"}; String time = pick(times);
        String[] meetings = {"一楼大厅", "一楼服务台旁", "二楼楼梯口", "三楼休息区"}; String meeting = pick(meetings);
        String[] topics = {"星星", "昆虫", "海洋", "植物"}; String topic = pick(topics);
        String floor = pick(FLOORS);
        String[] books = {"地图册", "字典", "画册", "故事集", "诗集", "散文集"}; String[] chosenBooks = sample(books, 2);
        String[] counts = {"一本", "两本", "三本", "四本"}; String count = pick(counts);
        String color = pick(COLORS);
        String[] notes = new String[COLORS.length]; for (int i = 0; i < notes.length; i++) notes[i] = COLORS[i] + "笔记本里";
        String[] days = {"下周一", "下周三", "下周五", "下周日"}; String day = pick(days);
        String[] birds = {"白鹭", "燕子", "喜鹊", "麻雀"}; String bird = pick(birds), gate = pick(GATES);
        String a = "周三下午，" + n[0] + "与自己的" + relation + n[1] + "来到青石图书馆。两人约好" + time + "在" + meeting + "碰面。";
        String b = n[0] + "想借关于" + topic + "的书，先去了" + floor + "自然科学区。" + n[1] + "先把一本" + chosenBooks[0] + "还给管理员，再去找" + chosenBooks[1] + "。";
        String c = n[0] + "一共借到" + count + "书，把借书卡夹进" + color + "笔记本里。管理员提醒两人，要在" + day + "之前归还书籍。";
        String d = "离开前，" + n[1] + "买了一张画着" + bird + "的书签。两人收好借来的书，最后在图书馆" + gate + "告别。";
        q("relationship", n[1] + "是" + n[0] + "的什么人？", relation, a, FRIENDS);
        q("meeting_time", "两人约好几点碰面？", time, a, times);
        q("meeting_place", "两人约定在哪里碰面？", meeting, a, meetings);
        q("topic", n[0] + "最初想借什么主题的书？", topic, b, topics);
        q("floor", "自然科学区在几楼？", floor, b, FLOORS);
        q("returned_book", n[1] + "先归还了哪种书？", chosenBooks[0], b, books);
        q("wanted_book", n[1] + "后来去找哪种书？", chosenBooks[1], b, books);
        q("count", n[0] + "一共借到几本书？", count, c, counts);
        q("card_location", "借书卡最后夹在哪里？", color + "笔记本里", c, notes);
        q("due_day", "管理员提醒什么时候之前还书？", day, c, days);
        q("bookmark", "书签上画着什么鸟？", bird, d, birds);
        q("exit", "两人最后在哪个门告别？", gate, d, GATES);
        return finish(a, b, c, d);
    }

    private Story birthday() {
        String[] n = sample(NAMES, 4); String relation = pick("哥哥", "姐姐", "弟弟", "妹妹"), cousin = pick("表哥", "表姐", "表弟", "表妹");
        String[] flavors = {"草莓", "巧克力", "芒果", "香草"}; String flavor = pick(flavors);
        String[] locations = {"中央", "左侧", "右侧", "靠墙一侧"}; String location = pick(locations);
        String[] gifts = {"画册", "音乐盒", "拼图", "积木"}; String[] pair = sample(gifts, 2);
        String[] spots = {"窗边", "床头柜上", "书桌上", "储物柜里"}; String spot = pick(spots);
        String[] shelves = {"第一层", "第二层", "第三层", "第四层"}; String shelf = pick(shelves);
        String[] counts = {"四个", "五个", "六个", "八个"}; String count = pick(counts);
        String[] sides = {"左边", "右边", "靠窗一边", "靠门一边"}; String side = pick(sides);
        String[] drinks = {"橙汁", "苹果汁", "葡萄汁", "桃汁"}; String drink = pick(drinks);
        String[] activities = {"猜谜", "唱生日歌", "讲笑话", "合影"}; String[] activity = sample(activities, 2);
        String color = pick(COLORS);
        String a = "周日下午，" + n[0] + "在自家院子里过生日。" + n[0] + "的" + relation + n[1] + "铺好格子桌布，把" + flavor + "蛋糕放在木桌" + location + "。";
        String b = n[0] + "的朋友" + n[2] + "送来礼物" + pair[0] + "，" + n[0] + "的" + cousin + n[3] + "送来礼物" + pair[1] + "。" + n[0] + "把" + pair[0] + "放在书架" + shelf + "，把" + pair[1] + "放在" + spot + "。";
        String c = "妈妈摆好" + count + "纸杯，爸爸把" + drink + "放在木桌" + side + "。大家先" + activity[0] + "，再" + activity[1] + "，最后由" + n[0] + "切蛋糕。";
        String d = "聚会结束时，大家一起整理院子。" + n[1] + "把剩下的蛋糕装进" + color + "饭盒，" + n[0] + "向来参加生日会的亲友道谢。";
        q("host", "谁在过生日？", n[0], a, n);
        q("sibling", n[1] + "是" + n[0] + "的什么人？", relation, a, "哥哥", "姐姐", "弟弟", "妹妹");
        q("flavor", "生日蛋糕是什么口味？", flavor, a, flavors);
        q("cake_location", "蛋糕最初放在木桌什么位置？", location, a, locations);
        q("gift_owner", n[2] + "送了什么礼物？", pair[0], b, gifts);
        q("cousin", n[3] + "是" + n[0] + "的什么人？", cousin, b, "表哥", "表姐", "表弟", "表妹");
        q("gift_location", pair[1] + "被放在哪里？", spot, b, spots);
        q("shelf", pair[0] + "被放在书架第几层？", shelf, b, shelves);
        q("cups", "妈妈摆了几个纸杯？", count, c, counts);
        q("drink_side", "爸爸把饮料放在木桌哪一边？", side, c, sides);
        q("first_activity", "切蛋糕之前，大家最先做了什么活动？", activity[0], c, activities);
        q("leftovers", "剩下的蛋糕装进什么颜色的饭盒？", color, d, COLORS);
        return finish(a, b, c, d);
    }

    private Story market() {
        String[] n = sample(NAMES, 4);
        String[][] elders = {{"老周", "舅舅"}, {"林阿姨", "姑姑"}, {"陈叔叔", "叔叔"}, {"许阿姨", "姨妈"}};
        String[] elder = elders[rng.nextInt(elders.length)]; String relation = pick(SIBLINGS);
        String[] buses = {"一路", "三路", "五路", "八路"}; String bus = pick(buses);
        String[] markets = {"柳桥集市", "青石集市", "河湾集市", "松山集市"}; String market = pick(markets);
        String gate = pick(GATES), color = pick(COLORS);
        String[] firsts = {"水果摊", "杂货铺", "花摊", "面馆"};
        // All four destinations are visited; only the three shopping stops are permuted.
        String[] stops = sample(new String[]{"水果摊", "杂货铺", "花摊"}, 3);
        String[] fruits = {"梨", "苹果", "橘子", "桃子"}; String fruit = pick(fruits);
        String[] counts = {"三个", "四个", "五个", "六个"}; String count = pick(counts);
        String[] goods = {"扫帚", "水桶", "毛巾", "杯子"}; String good = pick(goods);
        String[] flowers = {"茉莉", "栀子", "月季", "菊花"}; String flower = pick(flowers);
        String[] wraps = {"报纸", "牛皮纸", "彩纸", "泡沫纸"}; String wrap = pick(wraps);
        String[] lostItems = {"雨伞", "帽子", "围巾", "手套"}; String lost = pick(lostItems), lostPlace = pick(firsts);
        String[] places = {"阳台", "窗台", "客厅门边", "书房架子上"}; String place = pick(places);
        String retriever = pick(n[0], n[1], elder[0]);
        String a = "周六上午，" + n[0] + "和自己的" + elder[1] + elder[0] + "坐" + bus + "公交车去" + market + "。" + n[0] + "的" + relation + n[1] + "已经等在" + gate + "，手里提着" + color + "布袋。";
        StringBuilder shopping = new StringBuilder();
        for (int i = 0; i < stops.length; i++) {
            shopping.append(i == 0 ? "大家先到" : "随后到").append(stops[i]).append("，");
            if (stops[i].equals("水果摊")) shopping.append(n[0]).append("买了").append(count).append(fruit).append("。");
            else if (stops[i].equals("杂货铺")) shopping.append(elder[0]).append("买了").append(good).append("。");
            else shopping.append(n[1]).append("挑了一盆").append(flower).append("，请摊主用").append(wrap).append("包好花盆。");
        }
        String b = shopping.toString();
        String c = "中午，三人在桥边的面馆吃饭。准备离开时，" + elder[0] + "发现" + lost + "落在" + lostPlace + "，" + retriever + "回去取了回来。";
        String d = "最后，大家坐公交车回家，把花盆放在" + place + "。" + n[0] + "帮忙收好买来的东西，赶集的一天结束了。";
        q("elder", elder[0] + "是" + n[0] + "的什么人？", elder[1], a, "舅舅", "姑姑", "叔叔", "姨妈");
        q("bus", "大家乘几路公交车去集市？", bus, a, buses);
        q("market", "大家去了哪个集市？", market, a, markets);
        q("gate", n[1] + "在哪个入口等候？", gate, a, GATES);
        q("bag_color", n[1] + "提的布袋是什么颜色？", color, a, COLORS);
        q("first_stop", "到集市后，大家最先去了哪里？", stops[0], b, firsts);
        q("fruit_count", n[0] + "买了几个水果？", count, b, counts);
        q("goods", elder[0] + "在杂货铺买了什么？", good, b, goods);
        q("flower", n[1] + "挑了什么花？", flower, b, flowers);
        q("wrap", "摊主用什么包好花盆？", wrap, b, wraps);
        q("lost_place", "遗落的东西在哪里找回？", lostPlace, c, firsts);
        q("final_place", "花盆最后被放在哪里？", place, d, places);
        return finish(a, b, c, d);
    }
}
