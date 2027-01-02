package tv.wanban.apps.embertrain;

/** Three-stop journey. No clock, platform calls or randomness: every cost is previewable. */
public final class EmberJourney {
    public static final int BOARD=0, CHOICE=1, RESULT=2, DEPART=3, CREW=4, JOURNAL=5, END=6, HELP=7, FINAL=8;
    public static final int ZHOU=1, XIAO=2, ALING=4;
    public static final int BOILER=1, DEBT=2, PAID=4, BROKEN=8, PUBLIC=16, AID=32;
    public static final String[] STATIONS={"无名站台","塌方货站","灯塔岔口"};
    private static final String[][] ACTIONS={{"回应候车室的敲门声","搬运煤棚里的补给","检修启动部件"},
        {"查看前方塌方","寻找货仓里的小满","推开医务室的门"},
        {"调查灯塔的应答","和车厢里的人谈谈","搜索最后一处补给"}};
    public int station, actions, used, coal, food, parts, crew, clues, trust, route, flags;
    public int phase, focus, action, lastAction, lastChoice, resultType, destination, ending, departures, revision;

    public EmberJourney(){ reset(); }
    public void reset(){
        station=0; actions=2; used=0; coal=5; food=6; parts=1; crew=0; clues=0; trust=0; route=0; flags=0;
        phase=BOARD; focus=0; action=0; lastAction=0; lastChoice=0; resultType=0; destination=0; ending=0; departures=0; revision++;
    }
    public boolean has(int flag){return (flags&flag)!=0;}
    public boolean person(int who){return (crew&who)!=0;}
    public int crewCount(){return Integer.bitCount(crew);}
    public boolean done(int i){return (used&(1<<(station*3+i)))!=0;}
    public int foodCost(){return destination==2&&station==2?0:(crewCount()>=2?2:1)+(station==2&&!person(ALING)?1:0);}
    public int effectiveRoute(){return route!=0?route:person(XIAO)?3:2;}
    public int coalCost(boolean breakPromise){
        if(station==2&&destination==2)return 0;
        int cost=2;
        if(station==0&&!has(BOILER))cost++;
        if(station==1){if(effectiveRoute()==2)cost+=2;if(has(DEBT)&&!breakPromise)cost+=2;}
        if(station==2&&destination==1)cost++;
        return cost;
    }
    public boolean canDepart(boolean broken){return coal>=coalCost(broken)&&food>=foodCost();}
    public boolean canCancel(){return phase==CHOICE||phase==DEPART||phase==CREW||phase==JOURNAL||phase==HELP||phase==FINAL;}
    public boolean cancel(){
        if(!canCancel())return false;
        if(ending!=0&&phase==HELP){phase=END;focus=1;}
        else if(phase==DEPART&&station==2){phase=FINAL;focus=destination;}
        else {int previous=phase;phase=BOARD;focus=previous==CHOICE?action:previous==CREW?4:previous==JOURNAL?5:3;}
        revision++;return true;
    }
    public int count(){
        switch(phase){case BOARD:return 6;case CHOICE:return optionCount()+1;case DEPART:return 5;case CREW:return 4;
            case JOURNAL:return 4;case HELP:return 4;case FINAL:return 4;case END:return 2;default:return 1;}
    }
    public void move(int direction){
        int n=count();focus=(focus+(direction<0?-1:1)+n)%n;revision++;
    }
    private int optionCount(){return station==1&&action==0?3:2;}
    public boolean enabled(int i){
        if(i<0||i>=count())return false;
        if(phase==BOARD&&i<3)return actions>0&&!done(i)&&!(station==1&&i==0&&route!=0);
        if(phase==CHOICE){
            if(i==optionCount())return true;
            if(station==0&&action==0)return food>=1;
            if(station==0&&action==2)return i==0?parts>=1:person(ZHOU);
            if(station==1&&action==0)return i==0?parts>=2:i==1?person(ZHOU)&&parts>=1:true;
            if(station==1&&(action==1||action==2)&&i==0)return food>=1;
            if(station==2&&action==1&&i==1)return crew!=0;
        }
        if(phase==DEPART){
            if(i==0)return canDepart(false);
            if(i==1)return station==1&&has(DEBT)&&canDepart(true);
            if(i==2)return !has(AID)&&!(station==2&&destination==2);
        }
        if(phase==FINAL&&i==1)return clues>=2;
        return true;
    }
    /** A disabled row never changes resources, page or action budget. */
    public boolean activate(int i){
        if(!enabled(i))return false;
        focus=i;
        switch(phase){
            case BOARD:
                if(i<3){action=i;phase=CHOICE;focus=0;}
                else if(i==3){phase=station==2?FINAL:DEPART;focus=0;}
                else {phase=i==4?CREW:JOURNAL;focus=3;}
                break;
            case CHOICE:if(i==optionCount())return cancel();else resolve(i);break;
            case RESULT:phase=BOARD;focus=3;if(actions>0)for(int j=0;j<3;j++)if(enabled(j)){focus=j;break;}break;
            case DEPART:
                if(i==4)return cancel();
                if(i==2){coal+=3;food+=2;trust--;flags|=AID;resultType=2;phase=RESULT;focus=0;break;}
                if(i==3){finish(3);break;}
                depart(i==1);break;
            case FINAL:if(i==3)return cancel();destination=i;phase=DEPART;focus=0;break;
            case CREW:case JOURNAL:case HELP:if(i==3)return cancel();else return false;
            case END:if(i==0)reset();else {phase=HELP;focus=3;}break;
            default:return false;
        }
        revision++;return true;
    }
    private void resolve(int choice){
        lastAction=station*3+action;lastChoice=choice;resultType=0;
        used|=1<<lastAction;actions--;
        switch(lastAction){
            case 0:food--;if(choice==0){crew|=ZHOU;trust++;}else {parts+=2;clues++;}break;
            case 1:if(choice==0)coal+=3;else {coal+=5;flags|=DEBT;}break;
            case 2:if(choice==0)parts--;flags|=BOILER;break;
            case 3:if(choice==0){parts-=2;route=1;}else if(choice==1){parts--;route=1;}else route=person(XIAO)?3:2;break;
            case 4:if(choice==0){food--;crew|=XIAO;clues++;trust++;if(route!=1)route=3;}else {coal+=2;food+=2;}break;
            case 5:if(choice==0){food--;crew|=ALING;trust++;}else food+=3;break;
            case 6:if(choice==0){clues+=2;trust++;flags|=PUBLIC;}else {clues+=3;trust--;}break;
            case 7:if(choice==0){trust+=2;flags|=PUBLIC;}else {clues++;trust++;}break;
            case 8:if(choice==0)coal+=2;else food+=3;break;
            default:break;
        }
        phase=RESULT;focus=0;
    }
    private void depart(boolean broken){
        coal-=coalCost(broken);food-=foodCost();
        if(station==1){
            route=effectiveRoute();
            if(has(DEBT)){flags|=broken?BROKEN:PAID;trust+=broken?-2:2;}
        }
        if(!(station==2&&destination==2))departures++;
        if(station==2){finish(destination==2?3:destination==1?2:1);return;}
        station++;actions=2;phase=RESULT;focus=0;resultType=1;
    }
    private void finish(int value){ending=value;phase=END;focus=0;}
    public int score(){return 20*departures+8*crewCount()+5*clues+Math.max(0,trust)*3+(has(PAID)?8:0)+(ending==2?15:0);}
    public String title(){
        switch(phase){
            case BOARD:return station==0?"让这列车重新出发":station==1?"穿过塌方，带上同行的人":"灯亮着，但那里真是救援吗";
            case CHOICE:return ACTIONS[station][action];case DEPART:return station==2&&destination==2?"把火种留在这一站":"出发前，把账算清";
            case CREW:return "同行的人，各有所长";case JOURNAL:return "来时的路，会留下回声";case HELP:return "每一站，做两件重要的事";
            case FINAL:return "这一程，要驶向哪里";case END:return ending==2?"把真相送进黑暗":ending==1?"灯塔站，列车抵达":"留在风雪中的那盏灯";
            default:return resultType==1?"汽笛响起，旅程向前":resultType==2?"备用车厢换来了补给":"你的决定有了回应";
        }
    }
    public String story(){
        switch(phase){
            case BOARD:return station==0?"风雪封住了站台。煤还够点火，车窗外却传来了敲门声。\n先做两件事，再决定出发；没检修也能临时启动，多耗一袋煤。":station==1?
                (person(ZHOU)?"老周扶着车门：别急着绕路，我能用一份零件撑开落石。":"前方铁轨被落石压住。可以清障，也可以多烧煤沿旧轨绕行。")+"\n货仓和医务室还有人，停留的时间只够做两件事。":
                (person(XIAO)?"小满带回的旧电文写着：灯塔收下煤，却让乘客留在闸外。":"扬声器传来应答：进站许可已下发，请核对乘车人数。")+"\n再做两件事，然后选择终点。调查信号能找到广播真相的方法。";
            case CHOICE:return choiceStory();
            case DEPART:return "只有确认出发才扣除下列煤与口粮。查看、返回都不消耗。\n"+travelNote();
            case FINAL:return "应答器一遍遍呼唤车号。最后的决定仍在你手里。\n线索达到 2，可以调转车头，把灯塔的真相广播给沿线。";
            case CREW:return "能力自动生效。基础行驶口粮：不足两人耗 1，两人或三人耗 2。\n最后一程遇暴雪，无阿苓需多备 1 口粮；她能用药箱省下这份。";
            case JOURNAL:return "这一路的决定会改变路线、补给账单、对白和结局。\n人物与旅程记录可随时查看，不占用行动。";
            case HELP:return "上下选择，OK 打开选项；再按一次 OK 执行，先看清代价。\n每站最多两次行动，也可提前出发；看说明、返回与读故事不计时。";
            case END:return endingStory();
            default:return resultStory();
        }
    }
    private String choiceStory(){
        switch(station*3+action){
            case 0:return "候车室里，拄着扳手的老人抬起头：我叫老周，还修得动车。\n他想去北方找家人。带他上车，或交换工具与旧图纸。";
            case 1:return "煤棚里还留着一堆散煤，煤工也愿意先借给你几袋。\n但他托你在下一站归还两袋；临走时，可以选择兑现或毁约。";
            case 2:return "启动接头冻裂了。补好它，每次启动就不必白烧煤。\n老周若在车上，可以用旧铜丝修好，省下这份零件。";
            case 3:return "清掉落石可以直接穿过货站，绕行则多烧两袋煤。\n小满若同行，能带列车走补给线，同样不必多烧煤。";
            case 4:return "货仓顶上传来敲击声。小满抱着一张旧铁路图，冻得发抖。\n救她出来，她会指出穿过货站的补给线，并交出一页旧电文。";
            case 5:return "阿苓把最后一块干粮分给了伤员，自己的手冻得发白。\n她能用药箱照看乘客，省下末程暴雪额外的 1 口粮。";
            case 6:return "旧电码里，三十年前的列车也收到过同一份进站许可。\n这不是救援通知，而是一道筛选乘客的闸令。";
            case 7:return "乘客们看着炉火，等你说出下一程的打算。\n你可以公开目的，也可以先听听同行者记得的另一段往事。";
            default:return "雪里露出最后一处补给箱，搬运时间只够取走一种。\n先看出发账单：普通进站耗 2 煤，反向广播耗 3 煤。";
        }
    }
    public String travelNote(){
        if(station==0)return has(BOILER)?"启动部件已修好：本程 2 煤。":"未检修：临时启动多耗 1 煤，本程共 3 煤。";
        if(station==1)return (effectiveRoute()==3?"小满指路：走补给线，本程 2 煤。":effectiveRoute()==1?"落石已清：本程 2 煤。":"旧轨绕行：多耗 2 煤，本程 4 煤。")+(has(DEBT)?" 另有借煤承诺 2 袋。":"");
        return destination==2?"不再发车，不扣行驶补给；这一站将成为新的避风处。":
            (destination==1?"绕向广播塔：本程 3 煤。":"驶向灯塔闸口：本程 2 煤。")+
            (person(ALING)?" 阿苓的药箱省去暴雪额外的口粮。":" 暴雪额外预留 1 口粮，已计入账单。");
    }
    private String resultStory(){
        if(resultType==2)return "你拆下备用车厢，向沿线工人换到 3 煤和 2 口粮。\n这次应急让大家失落了一阵，信任 -1；整趟旅程只能用一次。";
        if(resultType==1){
            if(station==1)return (person(ZHOU)?"老周终于看见铁轨开始向后退。他收好扳手，说下一站由他看路。":"列车摇晃着离开无名站台。第一声汽笛在黑暗里传出很远。")+"\n"+(has(DEBT)?"煤工的同伴已在货站等候，借来的两袋煤会列入下次出发账单。":"前方货站的信号变红了，铁轨上横着一片落石。");
            return (effectiveRoute()==3?"小满爬到驾驶台上指路，列车沿着她熟悉的补给线穿过塌方。":effectiveRoute()==1?"车轮碾过刚清出的铁轨，落石被甩在身后。":"列车沿旧轨绕过落石，两袋煤烧成了窗外的白汽。")+"\n"+(has(PAID)?"约好的煤已经归还。接应的人向你挥灯，大家相信你的承诺。":has(BROKEN)?"煤工等在站台，你没有停车。车厢里有人问：答应过的话呢？":"远方的灯塔亮了，应答器里传来整齐得过分的欢迎声。");
        }
        switch(lastAction){
            case 0:return lastChoice==0?"老周钻进车厢，捧住一碗热食，把扳手放在炉边。\n他会免费修好启动接头，也能让下一站清障少用一份零件。":"你递出一份口粮，老周留下两份维修件和一张旧图纸。\n图纸上的闸口标记成为第一条线索，他留在了站台。";
            case 1:return lastChoice==0?"三袋散煤搬进煤仓，足够多走一段路。\n这批煤没有附带承诺，下一站可以自行决定去向。":"煤工多装了两袋：到货站时，还给我的同伴就行。\n借煤 +5；下一站出发前会列出还煤与毁约两种完整账单。";
            case 2:return "接头重新接通，驾驶台上的灯一盏盏亮起。\n启动检修完成，第一程不再额外消耗煤；现在可以发车了。";
            case 3:return effectiveRoute()==3?"小满认出补给线，指着地图画了一个圈。\n不必绕远，出发只需 2 煤；清楚的路线已经记进日志。":route==1?"落石被撬开，铁轨重新露了出来。\n出发只需 2 煤，剩下的时间还可以去找人或拿补给。":"你在地图上圈出旧轨，决定从货站外绕行。\n路线可以走通，但下次发车会多耗 2 煤。";
            case 4:return lastChoice==0?(route==1?"小满翻上踏板，确认刚清出的路线可以走通。":"小满翻上踏板：别走旧轨，我知道一条补给线。")+"\n不必为绕行多备煤；她带来的旧电文增加了 1 线索。":"你把两袋煤和两份口粮搬回车厢。\n货仓顶上的敲击声渐渐远了，小满没有上车。";
            case 5:return lastChoice==0?"阿苓接过热食，又回头检查了一遍车上的伤员。\n最后一程的暴雪不必多备那份口粮，药箱会照看每个人。":"你取走三份口粮，留下一盏灯指向医务室。\n车上的补给充足了，阿苓仍留在货站照顾病人。";
            case 6:return lastChoice==0?"你把旧电码念给大家听，车厢里安静了很久。\n线索 +2、信任 +1；已有足够证据，可以选择反向广播。":"你把完整频率抄进内袋，暂时没有说出真相。\n线索 +3、信任 -1；广播路线已解锁，但乘客仍在等待解释。";
            case 7:return lastChoice==0?"你把接下来可能遇到的事说清，没人再盲目等着救援。\n信任 +2；终点到来时，大家会记得这次坦白。":"炉边的往事拼出了闸口另一侧的样子。\n线索 +1、信任 +1；同行者知道的事，终究帮上了忙。";
            default:return lastChoice==0?"最后两袋煤滚进煤仓，炉火稳稳亮着。\n不再需要反复添柴；去出发页看完整账单，选择终点。":"你带回三份口粮，把它们分装进车厢。\n去出发页查看行驶消耗，再决定驶向哪里。";
        }
    }
    private String endingStory(){
        String start=ending==2?"你把旧电码发向沿线，列车调转车头，去寻找仍愿意开门的站。":ending==1?
            (clues>=2?"你带着已知的真相驶近灯塔，停在闸外，要求它先向乘客开门。":"列车抵达灯塔，闸门却先问煤量。你把车停在外面，等待回应。"):"你没有再发车。炉火留在了站台，后来者看见了一扇没有锁的门。";
        return start+"\n"+(person(ALING)?"阿苓让伤员平安度过了风雪。":crew!=0?"同行的人裹紧外衣，互相照看。":"空荡的车厢里，你仍留下了给陌生人的位置。")+"\n"+
            (has(PAID)?"还煤的承诺没有落空，沿线的人愿意再次借给你火种。":has(BROKEN)?"车走远了，没还的两袋煤仍沉在每个人心里。":has(PUBLIC)?"你说过的话没有藏在口袋里，乘客知道自己选择了什么。":"有些事你还没说出口，往后的路需要慢慢解释。");
    }
    public String rowTitle(int i){
        switch(phase){
            case BOARD:return i<3?ACTIONS[station][i]:i==3?(station==2?"选择这一程的终点":"准备出发"):i==4?"查看同行乘员":"查看旅程记录";
            case CHOICE:if(i==optionCount())return "返回，先不决定";return choiceTitle(i);
            case RESULT:return "继续旅程";
            case DEPART:return i==0?(station==2&&destination==2?"确认留下守夜":"确认出发"):i==1?"不还借煤，直接出发":i==2?"拆备用车厢，换一次补给":i==3?"停在这里，留下火种":"返回，继续考虑";
            case FINAL:return i==0?"驶向灯塔，亲自面对闸门":i==1?"调转车头，广播灯塔真相":i==2?"不再远行，在这里守夜":"返回本站";
            case CREW:return i==0?"老周 · 维修":i==1?"小满 · 识途":i==2?"阿苓 · 医护":"返回本站";
            case JOURNAL:return i==0?"启动与修理":i==1?"路与承诺":i==2?"消息与信任":"返回本站";
            case HELP:return i==0?"每站两次行动，可以提前出发":i==1?"消耗集中结算，人物能力自动生效":i==2?"确认前可返回，每次决定都会保存":"明白了，返回";
            default:return i==0?"重新开始三站旅程":"查看玩法说明";
        }
    }
    private String choiceTitle(int i){
        switch(station*3+action){
            case 0:return i==0?"分出热食，带老周上车":"交换工具与图纸，让他留下";
            case 1:return i==0?"只取散煤，不欠人情":"借一批煤，答应下站归还";
            case 2:return i==0?"用零件修好启动接头":"请老周用旧铜丝修好";
            case 3:return i==0?"用两份零件清障":i==1?"请老周支撑落石":"按地图绕行，预留额外的煤";
            case 4:return i==0?"救下小满，分她一份口粮":"只拿货仓里的物资";
            case 5:return i==0?"分她热食，请阿苓同行":"带走口粮，让她留守医务室";
            case 6:return i==0?"把闸令公开念给大家听":"抄全频率，暂时收好秘密";
            case 7:return i==0?"坦白接下来要面对的事":"听同行者讲完那段往事";
            default:return i==0?"搬回两袋煤":"带回三份口粮";
        }
    }
    public String rowDetail(int i){
        switch(phase){
            case BOARD:
                if(i<3){if(done(i))return "已完成 · 不能重复领取";if(station==1&&i==0&&route!=0)return "路线已确定 · 出发页可查看";if(actions==0)return "本站两次行动已用完 · 可以出发";
                    return station==0?(i==0?"1 行动 · 1 口粮 · 乘员或工具／图纸":i==1?"1 行动 · 获得煤 · 可选择借煤承诺":"1 行动 · 1 零件；老周可免费修理"):
                        station==1?(i==0?"1 行动 · 清障耗零件，或绕行多耗煤":i==1?"1 行动 · 救人耗 1 口粮；或拿补给":"1 行动 · 救人耗 1 口粮；或取 3 口粮"):
                            i==0?"1 行动 · 获得至少 2 线索，解锁广播":i==1?"1 行动 · 增加信任，或听到更多线索":"1 行动 · 2 煤与 3 口粮，选择其一";}
                return i==3?(station==2?"先选去向，再看账单 · 不会立即扣物资":"可提前出发 · 所有消耗确认前可见"):"只查看 · 不消耗行动或物资";
            case CHOICE:if(i==optionCount())return "不消耗行动或物资";return choiceDetail(i);
            case DEPART:return i==0?"完整账单：煤 -"+coalCost(false)+" · 口粮 -"+foodCost()+(canDepart(false)?" · 物资足够":" · 物资不足"):
                i==1?(!has(DEBT)||station!=1?"本程没有未还的借煤":"煤 -"+coalCost(true)+" · 口粮 -"+foodCost()+" · 信任 -2，记入结局"):
                i==2?(has(AID)?"整趟旅程的一次应急已经用过":"煤 +3 · 口粮 +2 · 信任 -1 · 不耗行动"):
                i==3?"结束本次旅程 · 保留人物与承诺的结局":"不消耗 · 可以检查目标或补给";
            case FINAL:return i==0?"行驶耗 2 煤；有无真相会改变抵达后的决定":i==1?"需要 2 线索 · 行驶耗 3 煤 · 当前线索 "+clues:i==2?"不耗行驶补给 · 留下火种的结局":"还可查看本站剩余行动";
            case RESULT:return actions>0?"回到本站 · 还可行动 "+actions+" 次":"本站行动已用完 · 下一步准备出发";
            case CREW:return i==0?(person(ZHOU)?"同行 · 免费启动检修，清障少用 1 零件":"未同行 · 无名站台的候车室相遇"):
                i==1?(person(XIAO)?"同行 · 识别补给线，免去绕行的 2 煤":"未同行 · 塌方货站的货仓相遇"):
                i==2?(person(ALING)?"同行 · 末程免去暴雪额外的 1 口粮，照顾伤员":"未同行 · 塌方货站的医务室相遇"):"查看不耗行动";
            case JOURNAL:return i==0?(has(BOILER)?"启动接头已修好，第一程省下 1 煤":"启动接头未修，临时发车会多耗 1 煤"):
                i==1?(has(PAID)?"借煤已还 · 承诺兑现":has(BROKEN)?"借煤未还 · 同行者记住了这件事":has(DEBT)?"借煤 2 袋待还 · 第二站发车前决定":"没有借煤承诺"):
                i==2?"线索 "+clues+" · 信任 "+trust+(has(PUBLIC)?" · 已向乘客坦白":" · 尚有未说出的消息"):"查看不耗行动";
            case HELP:return i==0?"只有执行主要行动才扣次数；不需要等时段解锁":i==1?"出发页列清每一份煤和口粮，不再反复添柴":i==2?"返回逐级关闭选项，本站按返回打开宿主暂停":"上下选择与 OK 即可完成全部操作";
            default:return i==0?"新旅程单独保存，旧版站台存档仍保留":"这次的结局保留在本地存档中";
        }
    }
    private String choiceDetail(int i){
        switch(station*3+action){
            case 0:return i==0?"1 行动 · 口粮 -1 · 老周同行 · 信任 +1":"1 行动 · 口粮 -1 · 零件 +2 · 线索 +1";
            case 1:return i==0?"1 行动 · 煤 +3 · 无后续债务":"1 行动 · 煤 +5 · 下站待还 2 煤";
            case 2:return i==0?"1 行动 · 零件 -1 · 第一程少耗 1 煤":"1 行动 · 不耗零件 · 需要老周同行";
            case 3:return i==0?"1 行动 · 零件 -2 · 本程行驶耗 2 煤":i==1?"1 行动 · 零件 -1 · 需要老周 · 本程 2 煤":"1 行动 · 暂不扣物资 · 绕行时多耗 2 煤";
            case 4:return i==0?"1 行动 · 口粮 -1 · 小满同行 · 线索 +1":"1 行动 · 煤 +2 · 口粮 +2 · 小满留下";
            case 5:return i==0?"1 行动 · 口粮 -1 · 阿苓同行 · 信任 +1":"1 行动 · 口粮 +3 · 阿苓留下";
            case 6:return i==0?"1 行动 · 线索 +2 · 信任 +1 · 公开真相":"1 行动 · 线索 +3 · 信任 -1";
            case 7:return i==0?"1 行动 · 信任 +2 · 公开目的":"1 行动 · 线索 +1 · 信任 +1 · 需要同行者";
            default:return i==0?"1 行动 · 煤 +2":"1 行动 · 口粮 +3";
        }
    }
    public String save(){return "EJ1|"+station+"|"+actions+"|"+used+"|"+coal+"|"+food+"|"+parts+"|"+crew+"|"+clues+"|"+trust+"|"+route+"|"+flags+"|"+phase+"|"+focus+"|"+action+"|"+lastAction+"|"+lastChoice+"|"+resultType+"|"+destination+"|"+ending+"|"+departures;}
    /** Parse into a temporary instance; invalid input cannot damage the current journey. */
    public boolean restore(String data){
        if(data==null||data.length()>512)return false;
        try{
            String[] p=data.split("[|]",-1);if(p.length!=21||!p[0].equals("EJ1"))return false;
            int[] v=new int[20];for(int i=0;i<v.length;i++)v[i]=Integer.parseInt(p[i+1]);
            EmberJourney x=new EmberJourney();
            x.station=v[0];x.actions=v[1];x.used=v[2];x.coal=v[3];x.food=v[4];x.parts=v[5];x.crew=v[6];x.clues=v[7];x.trust=v[8];x.route=v[9];x.flags=v[10];
            x.phase=v[11];x.focus=v[12];x.action=v[13];x.lastAction=v[14];x.lastChoice=v[15];x.resultType=v[16];x.destination=v[17];x.ending=v[18];x.departures=v[19];
            if(!x.valid())return false;
            station=x.station;actions=x.actions;used=x.used;coal=x.coal;food=x.food;parts=x.parts;crew=x.crew;clues=x.clues;trust=x.trust;route=x.route;flags=x.flags;
            phase=x.phase;focus=x.focus;action=x.action;lastAction=x.lastAction;lastChoice=x.lastChoice;resultType=x.resultType;destination=x.destination;ending=x.ending;departures=x.departures;revision++;return true;
        }catch(NumberFormatException ex){return false;}
    }
    private boolean valid(){
        if(station<0||station>2||actions<0||actions>2||used<0||used>511||coal<0||coal>20||food<0||food>20||parts<0||parts>5||crew<0||crew>7||clues<0||clues>8||trust< -6||trust>12||route<0||route>3||flags<0||flags>63)return false;
        if(phase<0||phase>FINAL||focus<0||action<0||action>2||lastAction<0||lastAction>8||lastChoice<0||lastChoice>2||resultType<0||resultType>2||destination<0||destination>2||ending<0||ending>3||departures<0||departures>3)return false;
        if(focus>=count()||Integer.bitCount((used>>(station*3))&7)!=2-actions||(used>>(station*3+3))!=0)return false;
        if((has(PAID)&&has(BROKEN))||((has(PAID)||has(BROKEN))&&!has(DEBT)))return false;
        if((ending==0&&departures!=station)||(ending!=0&&departures!=station&&departures!=station+1))return false;
        if(phase==END&&ending==0)return false;
        if(ending!=0&&phase!=END&&phase!=HELP)return false;
        if(ending==3&&departures!=station)return false;
        if((ending==1||ending==2)&&(station!=2||departures!=3))return false;
        for(int i=0;i<3;i++)if(Integer.bitCount((used>>(3*i))&7)>2)return false;
        if(person(ZHOU)&&(used&1)==0||person(XIAO)&&(used&16)==0||person(ALING)&&(used&32)==0)return false;
        if(has(BOILER)&&(used&4)==0||has(DEBT)&&(used&2)==0)return false;
        if((has(PAID)||has(BROKEN))&&station!=2)return false;
        if(station==0&&route!=0||route==3&&!person(XIAO))return false;
        if((route==1||route==2&&station==1)&&(used&8)==0)return false;
        if(has(PUBLIC)&&(used&192)==0)return false;
        if(destination!=0&&station!=2)return false;
        if(phase==CHOICE&&(actions==0||done(action)))return false;
        if(phase==FINAL&&station!=2)return false;
        if(destination==1&&clues<2)return false;
        return true;
    }
}
