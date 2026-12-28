package tv.wanban.apps.embertrain;

/**
 * 余烬列车 V2 · 纯 Java 规则层（不依赖 Canvas / AppContext，便于 JVM 仿真）。
 *
 * 玩法：行动驱动时间、五幕故事事件链、命名乘员与分工、节点探索、分部件修车、
 * 熄火抢救、多结局与紧凑存档。剧情文本与数值均在此层，UI 层只读展示。
 */
public final class EmberTrainState {

    // ---- 界面态 ----
    public static final int SCREEN_MAIN = 0;
    public static final int SCREEN_EVENT = 1;
    public static final int SCREEN_NODE = 2;
    public static final int SCREEN_CREW = 3;
    public static final int SCREEN_REPAIR = 4;
    public static final int SCREEN_ENDING = 5;
    public static final int SCREEN_SAVE = 6;

    // ---- 五幕 ----
    public static final int ACT_PROLOGUE = 0;
    public static final int ACT_PLATFORM = 1;
    public static final int ACT_PEOPLE = 2;
    public static final int ACT_EXPLORE = 3;
    public static final int ACT_REPAIR = 4;
    public static final int ACT_DEPART = 5;
    public static final String[] ACT_NAMES = {
            "序幕 · 火", "第一幕 · 站台", "第二幕 · 人",
            "第三幕 · 探索", "第四幕 · 修车", "第五幕 · 出发"
    };

    // ---- 一次性事件标记 ----
    private static final int F_KNOCK = 0;
    private static final int F_COIL_HINT = 1;
    private static final int F_XIAOMAN = 2;
    private static final int F_ALING = 3;
    private static final int F_BOILER = 4;
    private static final int F_TRUTH_1 = 5;
    private static final int F_TRUTH_2 = 6;
    private static final int F_BEACON = 7;
    private static final int F_BLIZZARD = 8;
    private static final int F_FURNACE = 9;
    private static final int F_CONFLICT = 10;
    private static final int F_INJURY = 11;
    private static final int F_SIGNAL_ROOM = 12;
    private static final int F_FURNACE_EARLY = 13;
    private static final int FLAG_COUNT = 16;

    // ---- 事件 ID ----
    private static final int EV_KNOCK = 1;
    private static final int EV_COIL_HINT = 2;
    private static final int EV_XIAOMAN = 3;
    private static final int EV_ALING = 4;
    private static final int EV_BOILER = 5;
    private static final int EV_TRUTH_1 = 6;
    private static final int EV_TRUTH_2 = 7;
    private static final int EV_BEACON = 8;
    private static final int EV_FINAL = 9;
    private static final int EV_BLIZZARD = 10;
    private static final int EV_FURNACE = 11;
    private static final int EV_CONFLICT = 12;
    private static final int EV_INJURY = 13;
    private static final int EV_PLATFORM = 14;
    private static final int EV_WAGON = 15;
    private static final int EV_TRACK = 16;
    private static final int EV_RADIO = 17;
    private static final int EV_WHISTLE = 18;
    private static final int EV_SONG = 19;
    private static final int EV_TUNNEL = 20;
    private static final int EV_CACHE = 21;
    private static final int EV_FURNACE_EARLY = 22;
    private static final int EV_EVENT_COUNT = 23;

    public static final int MAIN_COUNT = 6;
    public static final int NODE_COUNT = 5;
    public static final int CREW_COUNT = 3;
    public static final int REPAIR_COUNT = 3;

    public static final String[] CREW_NAMES = {"老周", "小满", "阿苓"};
    public static final String[] CREW_SKILLS = {
            "扳道工 · 线圈修理 -2 零件",
            "拾荒者 · 探索额外带回物资",
            "医生 · 降低伤病与士气损失"
    };
    public static final String[] ROLE_NAMES = {"留守", "探索", "修理"};
    public static final String[] NODE_NAMES = {"站台", "货仓", "隧道", "雪原", "信号室"};
    public static final String[] REPAIR_NAMES = {"锅炉", "信号线圈", "轨道图"};

    // ---- 事件定义 ----
    private static final class Ev {
        final String title;
        final String story;
        final String[] opt;
        final String[] eff;
        final String[] outcome;
        final int[][] delta; // 燃料 食物 零件 温度 士气 分数 线索

        Ev(String title, String story, String[] opt, String[] eff, String[] outcome, int[][] delta) {
            this.title = title;
            this.story = story;
            this.opt = opt;
            this.eff = eff;
            this.outcome = outcome;
            this.delta = delta;
        }
    }

    private static final Ev[] EVENTS = new Ev[EV_EVENT_COUNT];

    private static void ev(int id, String title, String story,
                           String[] opt, String[] eff, String[] outcome, int[][] delta) {
        EVENTS[id] = new Ev(title, story, opt, eff, outcome, delta);
    }

    private static int[] d(int fuel, int food, int parts, int warmth,
                           int morale, int score, int clues) {
        return new int[]{fuel, food, parts, warmth, morale, score, clues};
    }

    static {
        ev(EV_KNOCK, "雪地敲门",
                "火光刚稳住，车门被轻轻敲响。\n风雪里站着个拄扳手的老头，嘴唇冻得发白。\n他说：\u201c别熄火，这趟车还没到头。\u201d",
                new String[]{"开门让他上车", "隔窗递半块干粮", "装作没听见"},
                new String[]{"食物 -1 · 老周加入 · 士气 +1", "食物 -1 · 零件 +1 · 士气 -1", "士气 -2 · 分数 +1"},
                new String[]{"老周钻进车厢，把扳手搁在炉边。", "老周在窗上留下一截铜丝，转身走进雪里。", "敲门声停了。车厢里只剩炉火的噼啪声。"},
                new int[][]{
                        d(0, -1, 0, 0, 1, 4, 0),
                        d(0, -1, 1, 0, -1, 2, 0),
                        d(0, 0, 0, 0, -2, 1, 0)
                });

        ev(EV_COIL_HINT, "无声的信号塔",
                "站台尽头的信号塔黑着，像一根断掉的骨头。\n老周蹲在控制台前：\u201c缺信号线圈，塔是死的。\u201d\n若没有应答，谁也不知道下一站在哪。",
                new String[]{"记下线圈型号，准备修塔", "先去翻货仓找备件", "把电波图谱抄进日志"},
                new String[]{"士气 +1 · 开放乘员与探索", "零件 +1 · 开放乘员与探索", "线索 +1 · 开放乘员与探索"},
                new String[]{"你在日志里画下线圈的绕法。", "备件箱里还有半截能用。", "电码里夹着一个陌生的站名：灯塔站。"},
                new int[][]{
                        d(0, 0, 0, 0, 1, 4, 0),
                        d(0, 0, 1, 0, 0, 3, 0),
                        d(0, 0, 0, 0, 0, 3, 1)
                });

        ev(EV_XIAOMAN, "雪地里的拾荒者",
                "一个裹着麻袋的姑娘翻上踏板，怀里抱着一卷铁丝。\n\u201c我叫小满，货仓那边有东西，带我一段路。\u201d\n她的手指冻得握不住铁丝。",
                new String[]{"收留小满，分她一份干粮", "只换下她怀里的铁丝", "给她一把燃料，让她走"},
                new String[]{"食物 -1 · 小满加入 · 士气 +1", "零件 +2 · 士气 -1", "燃料 -1 · 士气 +1 · 分数 +3"},
                new String[]{"小满把铁丝挂上钩子，开始清点车厢。", "她把铁丝塞给你，没再回头。", "她攥着煤块消失在雪幕里。"},
                new int[][]{
                        d(0, -1, 0, 0, 1, 6, 0),
                        d(0, 0, 2, 0, -1, 3, 0),
                        d(-1, 0, 0, 0, 1, 3, 0)
                });

        ev(EV_ALING, "冻僵的医生",
                "货仓门后蜷着个背药箱的女人，额角有血。\n\u201c我是阿苓，往北站出诊，车全停了。\u201d\n她抬眼看了看炉火：\u201c这里有人在发烧。\u201d",
                new String[]{"收留阿苓，让她照顾车厢", "请她包扎，换一份燃料", "留下一包药，关上门"},
                new String[]{"食物 -1 · 阿苓加入 · 士气 +2", "燃料 -1 · 零件 +1 · 士气 +1", "食物 +1 · 士气 -1"},
                new String[]{"阿苓把药箱放在炉边，车厢有了次序。", "她替老周包好手，揣着煤块继续赶路。", "药包留在门把手上，雪很快盖住了它。"},
                new int[][]{
                        d(0, -1, 0, 0, 2, 6, 0),
                        d(-1, 0, 1, 0, 1, 3, 0),
                        d(0, 1, 0, 0, -1, 2, 0)
                });

        ev(EV_BOILER, "锅炉铭牌",
                "隧道口塌了半边，锈铁下露出一块锅炉铭牌。\n老周抹掉冰霜：\u201c锅炉、线圈、轨道图，三样齐了才能开。\u201d\n风从隧道深处灌出来，带着铁腥味。",
                new String[]{"拓下铭牌，回车厢着手大修", "先钻进隧道找轨道图"},
                new String[]{"线索 +1 · 开放修车进度", "零件 +1 · 线索 +1 · 温度 -1 · 开放修车"},
                new String[]{"铭牌压在控制台上，修车有了章法。", "你带回一截沾油的图纸和满身冰碴。"},
                new int[][]{
                        d(0, 0, 0, 0, 1, 5, 1),
                        d(0, 0, 1, -1, 0, 5, 1)
                });

        ev(EV_TRUTH_1, "电波里的名字",
                "信号室里截到一段循环电码，反复只有两个字：灯塔。\n可电码末尾附了一行旧时刻表——发车时间，是三十年前。\n车厢忽然安静下来。",
                new String[]{"继续抄录，别让任何人听见", "把电码念给乘员听"},
                new String[]{"线索 +1 · 士气 -1 · 分数 +6", "线索 +1 · 士气 +2 · 分数 +4"},
                new String[]{"你把那行时刻表折进内袋。", "老周沉默很久：\u201c所以那边一直在等车，不是等人。\u201d"},
                new int[][]{
                        d(0, 0, 0, 0, -1, 6, 1),
                        d(0, 0, 0, 0, 2, 4, 1)
                });

        ev(EV_TRUTH_2, "灯塔站的真面目",
                "雪原上那座亮灯的建筑根本没有站台。\n它是一扇闸口：只放行装得下煤炭的车，把人留在门外。\n三十年来，它应答过每一列驶来的列车。",
                new String[]{"记下闸口频率，留一条退路", "砸碎应答器，不再受它召唤"},
                new String[]{"线索 +1 · 士气 +1 · 分数 +8", "线索 +1 · 燃料 -1 · 士气 +3 · 分数 +8"},
                new String[]{"真相掂在手里，比煤还沉。", "电波断了，黑暗第一次显得干净。"},
                new int[][]{
                        d(0, 0, 0, 0, 1, 8, 1),
                        d(-1, 0, 0, 0, 3, 8, 1)
                });

        ev(EV_BEACON, "灯塔站应答",
                "信号塔亮起的一瞬，扬声器里传来清晰度不正常的应答：\n\u201c余烬号，进站许可已下发。请核对乘车人数。\u201d\n炉火映着每张脸，没人立刻说话。",
                new String[]{"确认应答，准备发车", "先听完整段电码再做决定"},
                new String[]{"士气 +1 · 分数 +10", "线索 +1 · 分数 +10"},
                new String[]{"列车缓缓吐出一口白汽。", "电码里那行旧时刻表，你终于读懂了。"},
                new int[][]{
                        d(0, 0, 0, 0, 1, 10, 0),
                        d(0, 0, 0, 0, 0, 10, 1)
                });

        ev(EV_FINAL, "最后一班",
                "锅炉在响，线圈在烫，轨道图摊在灯下。\n灯塔站的车票已经发来，只是没人确定门后是救援，还是另一座牢。\n守夜人，你决定这列车往哪去。",
                new String[]{"全员发车，驶向灯塔站", "只带伤员与老手，其余留下", "熄炉留在无名站台", "调转车头，把真相发向更远的黑暗"},
                new String[]{"全员同行 · 发车结局", "部分乘员同行 · 独行结局", "守夜到底 · 留存结局", "需线索 ≥ 3 · 真相结局"},
                new String[]{"汽笛响起，车厢的灯一盏盏亮着。", "你留下一半人守着炉火，只带走必要的人。", "你把煤压平，站台重新归于寂静。", "你把电码发给每一座还亮着的塔。"},
                new int[][]{
                        d(0, 0, 0, 0, 2, 15, 0),
                        d(0, 0, 0, 0, -2, 10, 0),
                        d(0, 0, 0, 1, 1, 8, 0),
                        d(0, 0, 0, 0, 3, 20, 0)
                });

        ev(EV_BLIZZARD, "白毛风",
                "一夜之间风撞在车壁上，像有人在门外推。\n窗缝开始渗雪，炉火被压得只剩暗红。",
                new String[]{"封死窗缝，硬扛过去", "多烧一份煤，把炉火顶住"},
                new String[]{"温度 -1 · 士气 -1", "燃料 -1 · 温度 +1 · 士气 +1"},
                new String[]{"车厢暗了一阵，但煤还够。", "火舌重新窜起来，风声被隔在外面。"},
                new int[][]{
                        d(0, 0, 0, -1, -1, 2, 0),
                        d(-1, 0, 0, 1, 1, 2, 0)
                });

        ev(EV_FURNACE, "炉膛裂纹",
                "炉壁裂开一道细缝，冷风顺着缝往里钻。\n老周说，拿零件补一补还能撑到底。",
                new String[]{"用零件补好炉膛", "先凑合着，省下零件"},
                new String[]{"零件 -1 · 火炉稳定 · 温度 +2", "温度 -2 · 士气 -1"},
                new String[]{"补过的炉膛烧得更稳了。", "裂纹在夜里发出轻轻的响声。"},
                new int[][]{
                        d(0, 0, -1, 2, 0, 4, 0),
                        d(0, 0, 0, -2, -1, 0, 0)
                });

        ev(EV_CONFLICT, "半块干粮",
                "食物见底，有人盯着炉边那袋最后的干粮。\n谁先吃，谁先去雪里找煤，车厢里第一次有了火气。",
                new String[]{"按劳分配，先给出去探索的人", "平均分开，谁也不多拿", "让医生出面调解"},
                new String[]{"食物 -1 · 士气 +2", "士气 -1 · 分数 +2", "士气 +2 · 需阿苓在场"},
                new String[]{"争执平了，车轮仍按原来的节奏转。", "每人捧着一点碎屑，谁也没再说话。", "阿苓只说了两句话，车厢便静下来。"},
                new int[][]{
                        d(0, -1, 0, 0, 2, 3, 0),
                        d(0, 0, 0, 0, -1, 2, 0),
                        d(0, 0, 0, 0, 2, 3, 0)
                });

        ev(EV_INJURY, "冻伤的手",
                "探索队回来时，右手贴在胸口，指节发青。\n再拖下去，这只手就握不住扳手了。",
                new String[]{"烧热水照料，耽误一个时段", "继续赶路，只用一只手做事"},
                new String[]{"燃料 -1 · 士气 +1", "士气 -2 · 有人受伤"},
                new String[]{"热水和布条让脸色缓了过来。", "他把手插进衣襟，没再吭声。"},
                new int[][]{
                        d(-1, 0, 0, 0, 1, 2, 0),
                        d(0, 0, 0, 0, -2, 0, 0)
                });

        ev(EV_PLATFORM, "废弃站台",
                "候车室的木门被雪顶开，地上散着票根和空罐头。\n风从售票窗穿过去，吹得一张旧时刻表哗哗响。",
                new String[]{"掀开长椅搜刮", "只把能烧的木料抱走"},
                new String[]{"零件 +1 · 食物 +1 · 温度 -1", "燃料 +2 · 士气 +1"},
                new String[]{"你从椅底摸出一截铜管和半盒干粮。", "木料塞进炉膛，火光暖了一阵。"},
                new int[][]{
                        d(0, 1, 1, -1, 0, 3, 0),
                        d(2, 0, 0, 0, 1, 2, 0)
                });

        ev(EV_WAGON, "旧货车厢",
                "翻倒的货车厢半埋在雪里，车门冻得死紧。\n车厢侧板上印着\u201c灯塔维修段\u201d。",
                new String[]{"撬开车门拆部件", "砸开侧窗翻补给"},
                new String[]{"零件 +2 · 燃料 -1 · 线索 +1", "食物 +2 · 燃料 +1 · 温度 -1"},
                new String[]{"拆下的继电器上还留着灯塔的编号。", "补给箱没冻透，里面是完整的口粮。"},
                new int[][]{
                        d(-1, 0, 2, 0, 0, 4, 1),
                        d(1, 2, 0, -1, 0, 3, 0)
                });

        ev(EV_TRACK, "铁轨分岔",
                "前方铁轨分成两条。旧线埋在雪里，主线被落石堵了半幅。\n老周捏着闸把等你的意思。",
                new String[]{"走旧线，慢些但能拾荒", "清出主线，多烧一份煤"},
                new String[]{"零件 +1 · 食物 +1 · 温度 -1", "燃料 -1 · 士气 +1 · 分数 +4"},
                new String[]{"旧线边捡到一箱遗落的备件。", "轨道清通，车轮稳稳咬住了主路。"},
                new int[][]{
                        d(0, 1, 1, -1, 0, 3, 0),
                        d(-1, 0, 0, 0, 1, 4, 0)
                });

        ev(EV_RADIO, "电台残片",
                "雪堆里露出半截电台，指示灯还亮着微弱的红。\n天线指向北边，那里本该什么都没有。",
                new String[]{"拆下线圈与零件", "顺着电波多听一会儿"},
                new String[]{"零件 +2 · 分数 +3", "线索 +1 · 士气 -1 · 分数 +3"},
                new String[]{"电台被拆空，铜线绕成了圈。", "杂音里反复浮出两个字：灯塔。"},
                new int[][]{
                        d(0, 0, 2, 0, 0, 3, 0),
                        d(0, 0, 0, 0, -1, 3, 1)
                });

        ev(EV_WHISTLE, "冻住的汽笛",
                "车顶汽笛被冰封住，风一吹发出低低的呜咽。\n小满说，敲开它也许能把远处的活人引来。",
                new String[]{"敲开汽笛，试着联络", "拆下铜管留着修车"},
                new String[]{"燃料 -1 · 士气 +2 · 分数 +3", "零件 +1 · 分数 +2"},
                new String[]{"汽笛嘶哑地响了两声，雪原尽头似乎有灯晃了一下。", "铜管沉甸甸地落进工具箱。"},
                new int[][]{
                        d(-1, 0, 0, 0, 2, 3, 0),
                        d(0, 0, 1, 0, 0, 2, 0)
                });

        ev(EV_SONG, "风里的手风琴",
                "远处有人拉着手风琴，调子断断续续，像在给谁指路。\n琴声绕着站台转了一圈，又沉进风里。",
                new String[]{"分出半份干粮，请他靠近", "关紧车窗，记下旋律"},
                new String[]{"食物 -1 · 燃料 +2 · 士气 +1", "士气 -1 · 线索 +1"},
                new String[]{"陌生人也有一车煤，换完便各自赶路。", "那调子竟和电码的节拍重合。"},
                new int[][]{
                        d(2, -1, 0, 0, 1, 3, 0),
                        d(0, 0, 0, 0, -1, 2, 1)
                });

        ev(EV_TUNNEL, "塌方隧道",
                "隧道顶落下一片碎岩，铁轨被压弯了一截。\n绕行要多烧煤，硬清要冒塌方的险。",
                new String[]{"冒险清障，搜出零件", "退回站台，另寻路径"},
                new String[]{"零件 +2 · 温度 -2 · 士气 -1", "燃料 -1 · 温度 -1 · 分数 +2"},
                new String[]{"岩块后藏着一整箱维修件，你背部擦伤了一片。", "车轮倒转，煤仓又浅了一层。"},
                new int[][]{
                        d(0, 0, 2, -2, -1, 4, 0),
                        d(-1, 0, 0, -1, 0, 2, 0)
                });

        ev(EV_CACHE, "雪原补给箱",
                "雪脊下露出一只军绿色补给箱，封条完好。\n箱盖上用粉笔写着一行小字：别去灯塔。",
                new String[]{"打开箱子取走物资", "先抄下粉笔字再拿物资"},
                new String[]{"燃料 +2 · 食物 +2 · 温度 -1", "燃料 +1 · 食物 +1 · 线索 +1 · 温度 -1"},
                new String[]{"箱里是煤块和压缩饼干，够撑一阵。", "那行字被你一笔一画抄进日志。"},
                new int[][]{
                        d(2, 2, 0, -1, 0, 4, 0),
                        d(1, 1, 0, -1, 0, 4, 1)
                });

        ev(EV_FURNACE_EARLY, "加固炉膛",
                "老周敲了敲炉壁，里面空空地响。\n\u201c炉膛撑不了几个时段，拿一截零件补上，往后一袋煤能顶两夜。\u201d",
                new String[]{"用零件加固炉膛", "先凑合，把零件留着"},
                new String[]{"零件 -1 · 火炉稳定 · 温度 +2 · 士气 +1", "温度 -1 · 分数 +2"},
                new String[]{"补过的炉膛烧得沉稳，耗煤慢了下来。", "裂纹没管，火光仍一阵一阵地晃。"},
                new int[][]{
                        d(0, 0, -1, 2, 1, 4, 0),
                        d(0, 0, 0, -1, 0, 2, 0)
                });
    }

    // ---- 运行时状态（UI 只读） ----
    public int fuel, food, parts, warmth, morale, score, turn, act, screen, focus;
    public int clues, repairedCount, blizzard, exploreCount, blackoutUsed, seed;
    public boolean furnaceStable, blackout, towerOn, gameOver, endingVictory;
    public boolean[] crewJoined = new boolean[CREW_COUNT];
    public boolean[] crewHurt = new boolean[CREW_COUNT];
    public byte[] crewRole = new byte[CREW_COUNT];
    public boolean[] partDone = new boolean[REPAIR_COUNT];
    public boolean[] flags = new boolean[FLAG_COUNT];
    public int eventId, eventChoice, eventOptionCount, pendingEvent;
    public String savedData;

    public String log = "", hint = "", endingTitle = "", endingText = "", endingReason = "";
    public String eventTitle = "", eventStory = "", eventCost = "";
    public String[] eventOpt = new String[4];
    public String[] eventEff = new String[4];
    public boolean[] eventEnabled = new boolean[4];

    public final String[] mainNames = new String[MAIN_COUNT];
    public final String[] mainActions = new String[MAIN_COUNT];
    public final String[] mainEffects = new String[MAIN_COUNT];
    public final String[] mainStates = new String[MAIN_COUNT];
    public final boolean[] mainLocked = new boolean[MAIN_COUNT];
    public final boolean[] mainDanger = new boolean[MAIN_COUNT];

    public final String[] nodeCost = new String[NODE_COUNT];
    public final String[] nodeYield = new String[NODE_COUNT];
    public final String[] nodeState = new String[NODE_COUNT];
    public final boolean[] nodeLocked = new boolean[NODE_COUNT];

    public final String[] crewLine = new String[CREW_COUNT];
    public final String[] crewState = new String[CREW_COUNT];

    public final String[] repairCost = new String[REPAIR_COUNT];
    public final String[] repairState = new String[REPAIR_COUNT];
    public final boolean[] repairLocked = new boolean[REPAIR_COUNT];

    public int version; // 状态变更计数，App 据此决定何时存档 / 刷新缓存文本

    public EmberTrainState() {
        newGame();
    }

    public String actName() {
        return ACT_NAMES[act < 0 ? 0 : (act >= ACT_NAMES.length ? ACT_NAMES.length - 1 : act)];
    }

    public int crewCount() {
        int n = 0;
        for (int i = 0; i < CREW_COUNT; i++) {
            if (crewJoined[i]) n++;
        }
        return n;
    }

    public int foodNeed() {
        int n = crewCount();
        return n == 0 ? 0 : (n + 2) / 3;
    }

    public int repairCrewCount() {
        int n = 0;
        for (int i = 0; i < CREW_COUNT; i++) {
            if (crewJoined[i] && !crewHurt[i] && crewRole[i] == 2) n++;
        }
        return n;
    }

    public int exploreCrewCount() {
        int n = 0;
        for (int i = 0; i < CREW_COUNT; i++) {
            if (crewJoined[i] && !crewHurt[i] && crewRole[i] == 1) n++;
        }
        return n;
    }

    private boolean flag(int bit) {
        return flags[bit];
    }

    private void setFlag(int bit) {
        flags[bit] = true;
    }

    private int rand(int n) {
        seed = seed * 1664525 + 1013904223;
        return ((seed >>> 16) & 0x7fff) % n;
    }

    public void newGame() {
        fuel = 10;
        food = 10;
        parts = 2;
        warmth = 4;
        morale = 6;
        score = 0;
        turn = 1;
        act = ACT_PROLOGUE;
        screen = SCREEN_MAIN;
        focus = 0;
        clues = 0;
        repairedCount = 0;
        blizzard = 0;
        exploreCount = 0;
        blackoutUsed = 0;
        seed = 0x5EED1234;
        furnaceStable = false;
        blackout = false;
        towerOn = false;
        gameOver = false;
        endingVictory = false;
        eventId = 0;
        eventChoice = 0;
        eventOptionCount = 0;
        pendingEvent = 0;
        for (int i = 0; i < CREW_COUNT; i++) {
            crewJoined[i] = false;
            crewHurt[i] = false;
            crewRole[i] = 0;
        }
        for (int i = 0; i < REPAIR_COUNT; i++) partDone[i] = false;
        for (int i = 0; i < FLAG_COUNT; i++) flags[i] = false;
        log = "你在黑暗车厢醒来，火炉将熄。";
        hint = "唯一能做的是添柴：按 OK 点火。";
        version++;
        refreshUI();
    }

    // ---- 存档：紧凑单行，仅状态变化时读写 ----

    public String serialize() {
        long fb = 0;
        for (int i = 0; i < FLAG_COUNT; i++) if (flags[i]) fb |= (1L << i);
        int joined = 0, hurt = 0, done = 0, roles = 0;
        for (int i = 0; i < CREW_COUNT; i++) {
            if (crewJoined[i]) joined |= (1 << i);
            if (crewHurt[i]) hurt |= (1 << i);
            roles |= (crewRole[i] << (i * 2));
        }
        for (int i = 0; i < REPAIR_COUNT; i++) if (partDone[i]) done |= (1 << i);
        StringBuilder sb = new StringBuilder(140);
        sb.append("1|").append(turn).append('|').append(act).append('|')
                .append(fuel).append('|').append(food).append('|').append(parts).append('|')
                .append(warmth).append('|').append(morale).append('|').append(score).append('|')
                .append(clues).append('|').append(exploreCount).append('|').append(blizzard).append('|')
                .append(blackoutUsed).append('|').append(seed).append('|')
                .append(furnaceStable ? 1 : 0).append('|').append(blackout ? 1 : 0)
                .append('|').append(towerOn ? 1 : 0).append('|')
                .append(joined).append('|').append(hurt).append('|').append(roles)
                .append('|').append(done).append('|').append(fb).append('|').append(pendingEvent);
        return sb.toString();
    }

    public boolean deserialize(String s) {
        if (s == null || s.length() < 30) return false;
        String[] p = s.split("\\|", -1);
        if (p.length != 23 || !"1".equals(p[0])) return false;
        try {
            turn = Integer.parseInt(p[1]);
            act = Integer.parseInt(p[2]);
            fuel = Integer.parseInt(p[3]);
            food = Integer.parseInt(p[4]);
            parts = Integer.parseInt(p[5]);
            warmth = Integer.parseInt(p[6]);
            morale = Integer.parseInt(p[7]);
            score = Integer.parseInt(p[8]);
            clues = Integer.parseInt(p[9]);
            exploreCount = Integer.parseInt(p[10]);
            blizzard = Integer.parseInt(p[11]);
            blackoutUsed = Integer.parseInt(p[12]);
            seed = Integer.parseInt(p[13]);
            furnaceStable = "1".equals(p[14]);
            blackout = "1".equals(p[15]);
            towerOn = "1".equals(p[16]);
            int joined = Integer.parseInt(p[17]);
            int hurt = Integer.parseInt(p[18]);
            int roles = Integer.parseInt(p[19]);
            int done = Integer.parseInt(p[20]);
            long fb = Long.parseLong(p[21]);
            pendingEvent = Integer.parseInt(p[22]);
            if (act < 0 || act > ACT_DEPART || pendingEvent < 0 || pendingEvent >= EV_EVENT_COUNT) return false;
            for (int i = 0; i < CREW_COUNT; i++) {
                crewJoined[i] = (joined & (1 << i)) != 0;
                crewHurt[i] = (hurt & (1 << i)) != 0;
                crewRole[i] = (byte) ((roles >> (i * 2)) & 3);
            }
            for (int i = 0; i < REPAIR_COUNT; i++) partDone[i] = (done & (1 << i)) != 0;
            for (int i = 0; i < FLAG_COUNT; i++) flags[i] = (fb & (1L << i)) != 0;
            repairedCount = 0;
            for (int i = 0; i < REPAIR_COUNT; i++) if (partDone[i]) repairedCount++;
            screen = SCREEN_MAIN;
            focus = 0;
            gameOver = false;
            endingVictory = false;
            log = "你从炉边的短眠里醒来，火还没灭。";
            hint = "继续推进故事：上下选择行动，按 OK 执行。";
            version++;
            refreshUI();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ---- 输入分发 ----

    public void moveFocus(int dir) {
        int len = screenLength();
        if (len <= 0) return;
        if (screen == SCREEN_EVENT) {
            int count = eventOptionCount;
            for (int i = 0; i < count; i++) {
                eventChoice = (eventChoice + dir + count) % count;
                if (eventEnabled[eventChoice]) {
                    version++;
                    return;
                }
            }
            return;
        }
        for (int i = 0; i < len; i++) {
            focus = (focus + dir + len) % len;
            if (focusEnabled(focus)) {
                version++;
                return;
            }
        }
    }

    private int screenLength() {
        switch (screen) {
            case SCREEN_MAIN: return MAIN_COUNT;
            case SCREEN_NODE: return NODE_COUNT + 1; // 末行「返回」
            case SCREEN_CREW: return CREW_COUNT + 1;
            case SCREEN_REPAIR: return REPAIR_COUNT + 1;
            case SCREEN_SAVE: return 2;
            default: return 0;
        }
    }

    private boolean isBackRow(int i) {
        return (screen == SCREEN_NODE || screen == SCREEN_CREW || screen == SCREEN_REPAIR)
                && i == screenLength() - 1;
    }

    private boolean focusEnabled(int i) {
        if (isBackRow(i)) return true;
        switch (screen) {
            case SCREEN_MAIN: return !mainLocked[i];
            case SCREEN_NODE: return !nodeLocked[i];
            case SCREEN_CREW: return crewJoined[i];
            case SCREEN_REPAIR: return !repairLocked[i];
            default: return true;
        }
    }

    private void backToMain() {
        screen = SCREEN_MAIN;
        focus = 0;
        hint = "上下选择行动，按 OK 推进时段。";
        version++;
        refreshUI();
    }

    public void confirm() {
        switch (screen) {
            case SCREEN_SAVE:
                if (focus == 0 && deserialize(savedData)) {
                    return;
                }
                newGame();
                return;
            case SCREEN_ENDING:
                newGame();
                return;
            case SCREEN_EVENT:
                resolveEvent();
                return;
            case SCREEN_NODE:
                if (isBackRow(focus)) backToMain();
                else attemptNode(focus);
                return;
            case SCREEN_CREW:
                if (isBackRow(focus)) backToMain();
                else cycleCrewRole(focus);
                return;
            case SCREEN_REPAIR:
                if (isBackRow(focus)) backToMain();
                else attemptRepair(focus);
                return;
            case SCREEN_MAIN:
            default:
                attemptMain(focus);
                return;
        }
    }

    // ---- 主行动 ----

    private void attemptMain(int i) {
        if (mainLocked[i]) {
            hint = "该行动尚未解锁，先推进故事。";
            version++;
            refreshUI();
            return;
        }
        if (blackout) {
            rescueBlackout();
            return;
        }
        switch (i) {
            case 0: // 添柴
                if (fuel < 1) {
                    hint = "燃料不足：去站台或货仓找煤。";
                    version++;
                    refreshUI();
                    return;
                }
                fuel--;
                warmth = clamp(warmth + 3, 0, 10);
                score += 1;
                log = "你把煤铲进炉膛，火光晃过车窗。";
                if (act == ACT_PROLOGUE) pendingEvent = EV_KNOCK;
                advanceTurn();
                break;

            case 1: // 搜寻站台
                warmth--;
                int roll = rand(4);
                if (roll == 0) {
                    fuel += 2;
                    food += 1;
                    log = "煤车旁捡到两袋煤和一盒干粮。";
                } else if (roll == 1) {
                    fuel += 2;
                    food += 1;
                    log = "站台煤堆里扒出两袋煤，候车室还有干粮。";
                } else if (roll == 2) {
                    fuel += 1;
                    food += 3;
                    log = "候车室的长椅下翻出三盒干粮和半袋煤。";
                } else {
                    parts += 1;
                    fuel += 1;
                    food += 1;
                    log = "信号箱里拆下一截铜管，还摸到煤和干粮。";
                }
                score += 2;
                advanceTurn();
                break;

            case 2: // 探索
                screen = SCREEN_NODE;
                focus = firstEnabled(0, NODE_COUNT);
                hint = "选择节点：风险越高，线索与关键部件越多。";
                version++;
                refreshUI();
                break;

            case 3: // 乘员
                screen = SCREEN_CREW;
                focus = firstEnabled(0, CREW_COUNT);
                hint = "上下选人，按 OK 切换派遣：留守 / 探索 / 修理。";
                version++;
                refreshUI();
                break;

            case 4: // 修理
                screen = SCREEN_REPAIR;
                focus = firstEnabled(0, REPAIR_COUNT);
                hint = "三处部件全部修好后，去信号室启动信号塔。";
                version++;
                refreshUI();
                break;

            case 5: // 守夜
                morale = clamp(morale + 1, 0, 10);
                warmth--;
                score += 1;
                log = "你抱着枪坐在炉边，听见铁轨在冻土里轻响。";
                if (crewJoined[2] && crewCount() > 1) healOneCrew();
                advanceTurn();
                break;

            default:
                break;
        }
    }

    private int firstEnabled(int from, int len) {
        for (int i = from; i < len; i++) if (focusEnabled(i)) return i;
        for (int i = 0; i < from; i++) if (focusEnabled(i)) return i;
        return 0;
    }

    private void healOneCrew() {
        for (int i = 0; i < CREW_COUNT; i++) {
            if (crewJoined[i] && crewHurt[i]) {
                crewHurt[i] = false;
                log += " 阿苓替伤员换了药。";
                return;
            }
        }
    }

    private void rescueBlackout() {
        if (fuel < 1 || blackoutUsed != 0) {
            endGame(false, "熄火", "炉膛彻底冷透，余烬列车停在无名站台，再没有醒来。",
                    "无燃料可抢救火种");
            return;
        }
        fuel--;
        warmth = 4;
        morale = clamp(morale - 1, 0, 10);
        blackout = false;
        blackoutUsed = 1;
        score += 1;
        log = "你用最后一撮火种重新点着炉膛，手背烫出一块红。";
        hint = "火种已抢救，这一次不能再让炉火熄灭。";
        advanceTurn();
    }

    // ---- 时段结算 ----

    private void advanceTurn() {
        turn++;
        int need = foodNeed();
        if (food >= need) {
            food -= need;
        } else {
            food = 0;
            morale = clamp(morale - 1, 0, 10);
            warmth--;
            log += " 食物断顿，车厢里没人说话。";
        }
        int decay = furnaceStable ? 1 : 2;
        if (blizzard > 0) {
            decay++;
            blizzard--;
        }
        warmth -= decay;

        if (warmth <= 0) {
            warmth = 0;
            if (blackoutUsed == 0 && fuel >= 1) {
                blackout = true;
                screen = SCREEN_MAIN;
                focus = 0;
                log += " 火炉熄火了。还能用一份燃料抢救一次火种。";
                hint = "火炉熄火：按 OK 抢救火种（燃料 -1），否则列车沉寂。";
                version++;
                refreshUI();
            } else {
                endGame(false, "熄火", "炉膛彻底冷透，余烬列车停在无名站台，再没有醒来。",
                        blackoutUsed != 0 ? "火种已耗尽" : "无燃料可抢救火种");
            }
            return;
        }
        if (morale <= 0 && crewCount() > 0) {
            endGame(false, "永夜吞没", "没人再愿意添煤，也没人再回应点名。列车在风雪里慢慢结了冰。",
                    "乘员士气崩溃");
            return;
        }

        if (pendingEvent != 0) {
            int id = pendingEvent;
            pendingEvent = 0;
            openEvent(id);
            return;
        }
        if (tryGateEvent()) return;
        if (maybeAmbientEvent()) return;
        version++;
        refreshUI();
    }

    // ---- 事件触发与结算 ----

    private void openEvent(int id) {
        Ev e = EVENTS[id];
        if (e == null) {
            version++;
            refreshUI();
            return;
        }
        eventId = id;
        eventTitle = e.title;
        eventStory = e.story;
        eventChoice = 0;
        eventOptionCount = 0;
        for (int i = 0; i < 4; i++) {
            eventOpt[i] = "";
            eventEff[i] = "";
            eventEnabled[i] = false;
            if (e.opt != null && i < e.opt.length && e.opt[i] != null) {
                eventOpt[i] = e.opt[i];
                eventEff[i] = e.eff != null && i < e.eff.length ? e.eff[i] : "";
                eventEnabled[i] = true;
                eventOptionCount++;
            }
        }
        if (id == EV_FINAL) {
            eventCost = ACT_NAMES[act] + " · 最终抉择";
            eventEnabled[3] = clues >= 3;
            if (!eventEnabled[3]) eventEff[3] = "需线索 ≥ 3（当前 " + clues + "）";
        } else {
            eventCost = id <= EV_FINAL ? "故事事件" : "风雪中的遭遇";
        }
        for (int i = 0; i < eventOptionCount; i++) {
            if (eventEnabled[i]) {
                eventChoice = i;
                break;
            }
        }
        screen = SCREEN_EVENT;
        version++;
        refreshUI();
    }

    private boolean tryGateEvent() {
        if (act >= ACT_PLATFORM && act <= ACT_EXPLORE && !flag(F_FURNACE_EARLY) && turn >= 4) {
            setFlag(F_FURNACE_EARLY);
            openEvent(EV_FURNACE_EARLY);
            return true;
        }
        if (act == ACT_PLATFORM && !flag(F_COIL_HINT) && (crewJoined[0] || turn >= 6)) {
            setFlag(F_COIL_HINT);
            openEvent(EV_COIL_HINT);
            return true;
        }
        if (act == ACT_PEOPLE && !flag(F_XIAOMAN) && turn >= 6) {
            setFlag(F_XIAOMAN);
            openEvent(EV_XIAOMAN);
            return true;
        }
        if (act == ACT_EXPLORE && !flag(F_ALING) && (exploreCount >= 1 || turn >= 9)) {
            setFlag(F_ALING);
            openEvent(EV_ALING);
            return true;
        }
        if (act == ACT_EXPLORE && !flag(F_BOILER) && (exploreCount >= 2 || turn >= 12)) {
            setFlag(F_BOILER);
            openEvent(EV_BOILER);
            return true;
        }
        if (act == ACT_REPAIR && !flag(F_CONFLICT) && crewCount() >= 2 && morale <= 5) {
            setFlag(F_CONFLICT);
            openEvent(EV_CONFLICT);
            return true;
        }
        if (act == ACT_REPAIR && !flag(F_TRUTH_1) && clues >= 2) {
            setFlag(F_TRUTH_1);
            openEvent(EV_TRUTH_1);
            return true;
        }
        if (act == ACT_REPAIR && flag(F_TRUTH_1) && !flag(F_TRUTH_2) && clues >= 3) {
            setFlag(F_TRUTH_2);
            openEvent(EV_TRUTH_2);
            return true;
        }
        if (act == ACT_REPAIR && !flag(F_BLIZZARD) && turn >= 14) {
            setFlag(F_BLIZZARD);
            openEvent(EV_BLIZZARD);
            return true;
        }
        if (act == ACT_REPAIR && !flag(F_FURNACE) && !furnaceStable && turn >= 16) {
            setFlag(F_FURNACE);
            openEvent(EV_FURNACE);
            return true;
        }
        if (act == ACT_REPAIR && !flag(F_INJURY) && crewCount() >= 1 && !crewJoined[2]) {
            setFlag(F_INJURY);
            openEvent(EV_INJURY);
            return true;
        }
        if (act == ACT_REPAIR && !flag(F_BEACON) && towerOn) {
            setFlag(F_BEACON);
            openEvent(EV_BEACON);
            return true;
        }
        return false;
    }

    private boolean maybeAmbientEvent() {
        if (act < ACT_PLATFORM) return false;
        int chance = act >= ACT_EXPLORE ? 18 : 12;
        if (rand(100) >= chance) return false;
        int[] pool = act >= ACT_EXPLORE
                ? new int[]{EV_PLATFORM, EV_WAGON, EV_TRACK, EV_RADIO, EV_WHISTLE, EV_SONG, EV_TUNNEL, EV_CACHE}
                : new int[]{EV_PLATFORM, EV_WAGON, EV_TRACK, EV_RADIO};
        openEvent(pool[rand(pool.length)]);
        return true;
    }

    private void resolveEvent() {
        Ev e = EVENTS[eventId];
        if (e == null) {
            screen = SCREEN_MAIN;
            version++;
            refreshUI();
            return;
        }
        int choice = eventChoice;
        if (!eventEnabled[choice]) {
            hint = "该选项当前不可选。";
            version++;
            refreshUI();
            return;
        }
        int[] delta = e.delta[choice];
        fuel = clamp(fuel + delta[0], 0, 99);
        food = clamp(food + delta[1], 0, 99);
        parts = clamp(parts + delta[2], 0, 99);
        warmth = clamp(warmth + delta[3], 0, 10);
        morale = clamp(morale + delta[4], 0, 10);
        score = Math.max(0, score + delta[5]);
        clues = clamp(clues + delta[6], 0, 9);
        log = e.outcome[choice];
        screen = SCREEN_MAIN;
        hint = "上下选择行动，按 OK 推进时段。";

        switch (eventId) {
            case EV_KNOCK:
                setFlag(F_KNOCK);
                if (choice == 0) {
                    crewJoined[0] = true;
                    crewRole[0] = 2;
                    log += " 老周成了第一名乘员。";
                }
                act = ACT_PLATFORM;
                hint = "火炉亮着，站台可以搜寻了。";
                break;
            case EV_COIL_HINT:
                act = ACT_PEOPLE;
                hint = "乘员与探索已开放：去找同行的人，也去找备件。";
                break;
            case EV_XIAOMAN:
                if (choice == 0) {
                    crewJoined[1] = true;
                    crewRole[1] = 1;
                    log += " 小满加入，擅长探索带回零件。";
                }
                act = ACT_EXPLORE;
                hint = "节点地图开放：站台、货仓、隧道、雪原。";
                break;
            case EV_ALING:
                if (choice == 0) {
                    crewJoined[2] = true;
                    crewRole[2] = 0;
                    log += " 阿苓加入，能照看伤员与士气。";
                }
                break;
            case EV_BOILER:
                act = ACT_REPAIR;
                hint = "修车进度开放：锅炉、信号线圈、轨道图。";
                break;
            case EV_FURNACE_EARLY:
            case EV_FURNACE:
                if (choice == 0) furnaceStable = true;
                break;
            case EV_BLIZZARD:
                blizzard = 0;
                break;
            case EV_CONFLICT:
                if (choice == 2 && !crewJoined[2]) {
                    morale = clamp(morale - 4, 0, 10);
                    log = "没人出面调解，争执拖了很久。";
                }
                break;
            case EV_INJURY:
                if (choice == 1) {
                    if (crewJoined[2]) {
                        log += " 阿苓及时处理，没落下病根。";
                    } else {
                        hurtOneCrew();
                    }
                }
                break;
            case EV_TUNNEL:
                if (choice == 0 && !crewJoined[2]) hurtOneCrew();
                break;
            case EV_BEACON:
                towerOn = true;
                act = ACT_DEPART;
                pendingEvent = EV_FINAL;
                break;
            case EV_FINAL:
                finishFinal(choice);
                return;
            default:
                break;
        }

        eventId = 0;
        if (warmth <= 0 && blackoutUsed == 0 && fuel >= 1 && !gameOver) {
            warmth = 0;
            blackout = true;
            focus = 0;
            log += " 炉火熄了，必须抢救火种。";
            hint = "火炉熄火：按 OK 抢救火种（燃料 -1）。";
        } else if (warmth <= 0 && !gameOver) {
            endGame(false, "熄火", "炉膛彻底冷透，余烬列车停在无名站台，再没有醒来。", "火种已耗尽");
            return;
        } else if (morale <= 0 && crewCount() > 0 && !gameOver) {
            endGame(false, "永夜吞没", "没人再愿意添煤，也没人再回应点名。列车在风雪里慢慢结了冰。", "乘员士气崩溃");
            return;
        }
        if (pendingEvent != 0 && !gameOver) {
            int id = pendingEvent;
            pendingEvent = 0;
            openEvent(id);
            return;
        }
        version++;
        refreshUI();
    }

    private void hurtOneCrew() {
        for (int i = 0; i < CREW_COUNT; i++) {
            if (crewJoined[i] && !crewHurt[i]) {
                crewHurt[i] = true;
                log += " " + CREW_NAMES[i] + "受了冻伤。";
                return;
            }
        }
    }

    private void finishFinal(int choice) {
        int alive = crewCount();
        if (choice == 0) {
            endGame(true, "发车成功",
                    "汽笛撕开永夜，余烬列车载着 " + alive + " 名乘员驶向灯塔站。\n站台在车窗后缩成一点微光。",
                    "全员发车 · 故事结束");
        } else if (choice == 1) {
            int stay = alive / 2;
            score = Math.max(0, score - stay * 3);
            endGame(true, "独行北上",
                    "你带走必要的人，把 " + stay + " 盏灯留在无名站台。\n车轮转动时，没人回头。",
                    "部分乘员同行 · 分数扣减 " + stay * 3);
        } else if (choice == 2) {
            endGame(false, "无名站台的守夜人",
                    "你压平炉火，替后来者留下一堆煤。\n永夜还长，但这一站不会再冷。",
                    "选择留下 · 非失败结局");
        } else {
            endGame(true, "灯塔之下",
                    "灯塔站不是救援，是筛选活人的闸门。\n你把电码发向更远的黑暗，调转车头，去砸开那扇门。",
                    "真相结局 · 线索 " + clues);
        }
    }

    private void endGame(boolean victory, String title, String text, String reason) {
        gameOver = true;
        endingVictory = victory;
        endingTitle = title;
        endingText = text;
        endingReason = reason;
        int bonus = warmth * 2 + morale + fuel + food + parts + clues * 5 + repairedCount * 8;
        if (victory) bonus += crewCount() * 4 + 20;
        score = Math.max(0, score + bonus);
        screen = SCREEN_ENDING;
        version++;
        refreshUI();
    }

    // ---- 节点探索 ----

    private boolean nodeUnlocked(int i) {
        switch (i) {
            case 0: case 1: return act >= ACT_EXPLORE;
            case 2: return act >= ACT_EXPLORE && (clues >= 1 || crewJoined[1]);
            case 3: return act >= ACT_EXPLORE && (clues >= 1 || crewJoined[2] || turn >= 10);
            case 4: return act >= ACT_REPAIR && repairedCount == REPAIR_COUNT;
            default: return false;
        }
    }

    private void attemptNode(int i) {
        if (nodeLocked[i]) {
            hint = "该节点尚未解锁。";
            version++;
            refreshUI();
            return;
        }
        int fuelCost = i == 3 ? 2 : (i == 0 ? 0 : 1);
        int foodCost = i == 0 || i == 1 || i == 4 ? 0 : 1;
        int warmthCost = (i == 2 || i == 3) ? 2 : 1;
        if (fuel < fuelCost || food < foodCost) {
            hint = "物资不足，先补充燃料与食物。";
            version++;
            refreshUI();
            return;
        }
        fuel -= fuelCost;
        food -= foodCost;
        warmth -= warmthCost;
        exploreCount++;
        screen = SCREEN_MAIN;
        score += 2;
        int bonus = exploreCrewCount() > 0 ? 1 : 0;
        int ambient = 0;

        switch (i) {
            case 0: // 站台
                if (rand(2) == 0) {
                    fuel += 2 + bonus;
                    log = "站台煤堆里又扒出几袋煤。";
                } else {
                    food += 2 + bonus;
                    log = "候车室里翻出没冻硬的口粮。";
                }
                if (rand(5) == 0) ambient = EV_PLATFORM;
                break;
            case 1: // 货仓
                parts += 1 + bonus;
                if (rand(3) == 0) clues += 1;
                log = "货仓货架下拆出零件" + (bonus > 0 ? "，小满还多背回一包" : "") + "。";
                if (rand(3) == 0) ambient = rand(2) == 0 ? EV_WAGON : EV_RADIO;
                break;
            case 2: // 隧道
                parts += 1 + bonus;
                clues += 1;
                log = "隧道岩壁后找到轨道图残页和零件。";
                if (!crewJoined[2] && rand(3) == 0) hurtOneCrew();
                if (rand(3) == 0) ambient = EV_TUNNEL;
                break;
            case 3: // 雪原
                clues += 1 + (bonus > 0 ? 1 : 0);
                fuel += 1;
                log = "雪原上找到信号电池与一页旧电文。";
                if (rand(3) == 0) blizzard = 1;
                if (rand(3) == 0) ambient = EV_CACHE;
                break;
            case 4: // 信号室
                if (!towerOn) {
                    towerOn = true;
                    pendingEvent = EV_BEACON;
                    log = "线圈接上，信号塔第一次把电波送进永夜。";
                } else {
                    clues += 1;
                    log = "你再次校准电波，抄下更清晰的坐标。";
                }
                break;
            default:
                break;
        }
        advanceTurn();
        if (ambient != 0 && pendingEvent == 0 && screen == SCREEN_MAIN && !gameOver) {
            openEvent(ambient);
        }
    }

    // ---- 乘员与修理 ----

    private void cycleCrewRole(int i) {
        if (!crewJoined[i]) {
            hint = CREW_NAMES[i] + "尚未加入列车。";
            version++;
            refreshUI();
            return;
        }
        crewRole[i] = (byte) ((crewRole[i] + 1) % 3);
        log = CREW_NAMES[i] + "改为" + ROLE_NAMES[crewRole[i]] + "。";
        hint = "留守稳士气 · 探索多带回物资 · 修理省零件。";
        version++;
        refreshUI();
    }

    public int partCost(int i) {
        int cost;
        if (i == 0) cost = 2;
        else if (i == 1) cost = crewJoined[0] ? 1 : 3;
        else cost = 1;
        if (repairCrewCount() > 0) cost--;
        return Math.max(0, cost);
    }

    private boolean repairUnlocked(int i) {
        if (act < ACT_REPAIR) return false;
        if (i == 2 && clues < 1) return false;
        return !partDone[i];
    }

    private void attemptRepair(int i) {
        if (partDone[i]) {
            hint = REPAIR_NAMES[i] + "已经修好。";
            version++;
            refreshUI();
            return;
        }
        if (!repairUnlocked(i)) {
            hint = "缺少图纸或尚未到第 4 幕。";
            version++;
            refreshUI();
            return;
        }
        if (parts < partCost(i) || fuel < 1) {
            hint = "零件或燃料不足：" + REPAIR_NAMES[i] + "需要零件 " + partCost(i) + "、燃料 1。";
            version++;
            refreshUI();
            return;
        }
        parts -= partCost(i);
        fuel--;
        partDone[i] = true;
        repairedCount++;
        score += 10;
        morale = clamp(morale + 1, 0, 10);
        warmth = clamp(warmth + 1, 0, 10);
        log = REPAIR_NAMES[i] + "修复完成，车况向前一步。";
        if (i == 1) log += " 老周把线圈拧得一丝不差。";
        screen = SCREEN_MAIN;
        if (repairedCount == REPAIR_COUNT) {
            hint = "三处部件齐了：去「探索 → 信号室」启动信号塔。";
            focus = 2;
        } else {
            hint = "继续修复其余部件。";
        }
        advanceTurn();
    }

    // ---- 缓存展示文本（仅状态变化时执行） ----

    private static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    public void refreshUI() {
        for (int i = 0; i < MAIN_COUNT; i++) {
            mainLocked[i] = false;
            mainDanger[i] = false;
        }
        mainLocked[1] = act < ACT_PLATFORM && !flag(F_KNOCK);
        mainLocked[2] = act < ACT_PEOPLE;
        mainLocked[3] = act < ACT_PEOPLE;
        mainLocked[4] = act < ACT_REPAIR;
        mainLocked[5] = false;

        mainNames[0] = blackout ? "抢救火种" : "添柴";
        mainActions[0] = blackout ? "燃料 -1 · 仅一次" : "燃料 -1 · 温度 +3";
        mainEffects[0] = blackout ? "重燃炉膛，否则列车沉寂" : "火炉不灭，推进一个时段";
        mainStates[0] = fuel < 1 ? "燃料不足" : "可执行";
        mainDanger[0] = fuel < 1 || blackout;

        mainNames[1] = "搜寻站台";
        mainActions[1] = "温度 -1 · 不耗物资";
        mainEffects[1] = "带回燃料/食物/零件 · 可能有遭遇";
        mainStates[1] = mainLocked[1] ? "未解锁" : "可执行";

        mainNames[2] = "探索";
        mainActions[2] = "进入节点地图";
        mainEffects[2] = "站台 / 货仓 / 隧道 / 雪原 / 信号室";
        mainStates[2] = mainLocked[2] ? "未解锁" : "可执行";

        mainNames[3] = "乘员";
        mainActions[3] = "名单 · 技能 · 派遣";
        mainEffects[3] = "每时段耗 " + foodNeed() + " 食物 · 已加入 " + crewCount() + " / 3";
        mainStates[3] = mainLocked[3] ? "未解锁" : "可执行";

        mainNames[4] = "修理";
        mainActions[4] = "锅炉 / 信号线圈 / 轨道图";
        mainEffects[4] = "已修复 " + repairedCount + " / 3 · 车况";
        mainStates[4] = mainLocked[4] ? "未解锁" : (repairedCount == REPAIR_COUNT ? "部件齐备" : "可执行");

        mainNames[5] = "守夜";
        mainActions[5] = "温度 -1 · 士气 +1";
        mainEffects[5] = "静待风雪与来信 · 可能触发事件";
        mainStates[5] = "可执行";
        if (blackout) {
            for (int i = 1; i < MAIN_COUNT; i++) {
                mainLocked[i] = true;
                mainStates[i] = "熄火中";
            }
            mainDanger[0] = true;
        }

        // 节点
        String[] nc = {
                "食物 0 · 温度 -1", "燃料 1 · 温度 -1", "燃料 1 食物 1 · 温度 -2",
                "燃料 2 食物 1 · 温度 -2", "燃料 1 · 温度 -1"
        };
        String[] ny = {
                "低风险 · 燃料/食物 · 可能触发遭遇",
                "中风险 · 零件 · 线索 · 旧车厢事件",
                "高风险 · 轨道图 · 零件 · 塌方事件",
                "高风险 · 真相碎片 · 信号电池 · 暴雪",
                "剧情节点 · 启动信号塔 · 等待应答"
        };
        for (int i = 0; i < NODE_COUNT; i++) {
            nodeLocked[i] = !nodeUnlocked(i);
            nodeCost[i] = nc[i];
            nodeYield[i] = ny[i];
            nodeState[i] = nodeLocked[i] ? "未解锁"
                    : (i == 4 ? (towerOn ? "已应答" : "可启动") : "可前往");
        }

        // 乘员
        for (int i = 0; i < CREW_COUNT; i++) {
            if (!crewJoined[i]) {
                crewLine[i] = CREW_NAMES[i] + " · " + CREW_SKILLS[i];
                crewState[i] = "未加入 · 剧情中相遇";
            } else {
                crewLine[i] = CREW_NAMES[i] + " · " + CREW_SKILLS[i];
                crewState[i] = ROLE_NAMES[crewRole[i]] + (crewHurt[i] ? " · 冻伤" : " · 健康");
            }
        }

        // 修理
        String[] rc = {
                "零件 " + partCost(0) + " · 燃料 1",
                "零件 " + partCost(1) + " · 燃料 1" + (crewJoined[0] ? "（老周加成）" : "（无老周）"),
                "线索 1 · 零件 " + partCost(2) + " · 燃料 1"
        };
        for (int i = 0; i < REPAIR_COUNT; i++) {
            repairCost[i] = rc[i];
            repairLocked[i] = partDone[i] || !repairUnlocked(i);
            repairState[i] = partDone[i] ? "已修复"
                    : (repairLocked[i] ? "未解锁" : (parts >= partCost(i) && fuel >= 1 ? "可执行" : "物资不足"));
        }

        if (gameOver) {
            hint = "按 OK 再来一局。";
        } else if (screen == SCREEN_MAIN && !blackout && warmth <= 3) {
            hint = "温度告急：添柴保火，还是冒险去找补给？";
        } else if (screen == SCREEN_MAIN && !blackout && fuel <= 2) {
            hint = "燃料告急：留一份给火种，别把煤全烧在探索上。";
        } else if (screen == SCREEN_MAIN && !blackout && food <= 1 && crewCount() > 0) {
            hint = "食物告急：乘员每时段都要吃，先去站台搜寻。";
        } else if (screen == SCREEN_MAIN && !blackout && act == ACT_REPAIR && repairedCount == REPAIR_COUNT && !towerOn) {
            hint = "部件齐了：从「探索」进入信号室，启动信号塔。";
        }
    }
}
