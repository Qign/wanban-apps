package tv.wanban.apps.hexwar;

import android.graphics.Canvas;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.InputActions;
import tv.wanban.sdk.InputEvent;

/** TV and direct-pointer controller. Rules are independently checked by the engine. */
public final class HexWarGame {
    static final int HOME=0, LEVELS=1, BRIEF=2, PLAY=3, RESULT=4, HELP=5, OPTIONS=6, CONFIRM=7;
    static final int ROUTE=8, REWARD=9, CAMP=10, FORMATION=11, EVENT=12, FINISH=13, NEW_RUN=14, JOURNAL=15;
    static final int BROWSE=0, MOVE=1, TARGET=2, COMMAND=3;
    final HexWarEngine g=new HexWarEngine();
    final HexWarView view=new HexWarView(this);
    final AppContext ctx;
    final HexWarExpedition run=new HexWarExpedition();
    boolean playingExpedition,skillMode;
    private String expeditionSave;
    private long inputNow;
    final int[] targets=new int[HexWarEngine.MAX_UNITS];
    int screen,mode,selected=-1,focus,barIndex,commandIndex,targetIndex,targetCount;
    int homeIndex,cardIndex,unlocked=1,completed,overlayIndex,resultIndex,returnScreen=HOME,confirmKind;
    private int seenEvent,seenPhase;
    private boolean pointerHeld,audio,resultRecorded;
    private float touchX,touchY,enemyClock,terminalClock;
    float noticeClock;
    private long lastFrame;
    String titleLine="",objectiveLine="",turnLine="",phaseLine="",infoName="",infoStats="",preview="",hint="",notice="",resultStats="";

    public HexWarGame(AppContext ctx){this.ctx=ctx;}
    public void reset(long now){
        unlocked=Math.max(1,Math.min(6,number(ctx.saveGet("campaign.unlocked.v1"),1)));
        completed=number(ctx.saveGet("campaign.completed.v1"),0)&63;
        cardIndex=Math.max(0,Math.min(unlocked-1,number(ctx.saveGet("campaign.last.v1"),0)));
        audio=available("audio");homeIndex=resultIndex=0;playingExpedition=false;load(cardIndex);
        expeditionSave=ctx.saveGet(HexWarExpedition.SAVE);
        if(!run.restore(this,expeditionSave)){run.active=false;playingExpedition=false;load(cardIndex);}
        playingExpedition=false;screen=HOME;lastFrame=inputNow=now;releaseInputs();refresh();
    }
    private static int number(String s,int fallback){if(s==null)return fallback;try{return Integer.parseInt(s);}catch(NumberFormatException invalidSave){return fallback;}}
    private boolean available(String name){try{return ctx.canIUse(name);}catch(NoSuchMethodError|AbstractMethodError oldHost){return false;}}
    void sound(String name){if(audio)ctx.playAudio(name);}
    private void load(int level){
        g.reset(level);selected=-1;mode=BROWSE;focus=g.units[0].cell;targetCount=targetIndex=commandIndex=barIndex=overlayIndex=0;
        enemyClock=.4f;terminalClock=noticeClock=0;notice="";resultRecorded=false;
        view.reset();seenEvent=g.eventSerial;seenPhase=g.phase;refresh();
    }
    void openBrief(int level){cardIndex=level;load(level);screen=BRIEF;refresh();}
    public void releaseInputs(){pointerHeld=false;}
    public void onPause(long now){checkpoint();releaseInputs();}
    public void onResume(long now){releaseInputs();lastFrame=now;}
    public void onStop(){checkpoint();releaseInputs();if(!g.expedition&&g.score>0)ctx.submitScore(g.score);}
    public boolean onKeyUp(String action,long now){return InputActions.isMove(action)||InputActions.CONFIRM.equals(action);}
    public boolean onInput(InputEvent e){
        if(e==null)return false;
        if(InputActions.isPointer(e.action)){
            if(Float.isNaN(e.x)||Float.isInfinite(e.x)||Float.isNaN(e.y)||Float.isInfinite(e.y)){releaseInputs();return true;}
            if(InputActions.POINTER_DOWN.equals(e.action)&&e.phase==InputEvent.DOWN){pointerHeld=true;touchX=e.x;touchY=e.y;return true;}
            if(InputActions.POINTER_MOVE.equals(e.action)){if(Math.abs(e.x-touchX)>18||Math.abs(e.y-touchY)>18)pointerHeld=false;return true;}
            if(InputActions.POINTER_UP.equals(e.action)&&e.phase==InputEvent.UP){boolean tap=pointerHeld&&Math.abs(e.x-touchX)<=18&&Math.abs(e.y-touchY)<=18;pointerHeld=false;if(tap)tap(e.x,e.y);return true;}
            return false;
        }
        if(e.phase==InputEvent.DOWN)return onKeyDown(e.action,e.timeMs);
        return e.phase==InputEvent.UP&&onKeyUp(e.action,e.timeMs);
    }
    public boolean onKeyDown(String action,long now){
        inputNow=now;
        if(InputActions.CANCEL.equals(action)){boolean used=cancel();checkpoint();return used;}
        if(InputActions.MENU.equals(action)){if(screen==PLAY&&g.phase==0){screen=OPTIONS;overlayIndex=0;sound("select.wav");}return true;}
        int dc=InputActions.MOVE_LEFT.equals(action)?-1:InputActions.MOVE_RIGHT.equals(action)?1:0;
        int dr=InputActions.MOVE_UP.equals(action)?-1:InputActions.MOVE_DOWN.equals(action)?1:0;
        if(dc!=0||dr!=0){direction(dc,dr);refresh();return true;}
        if(InputActions.CONFIRM.equals(action)){confirm();sync();refresh();checkpoint();return true;}return false;
    }
    private boolean cancel(){
        releaseInputs();
        if(screen==NEW_RUN){screen=HOME;refresh();return true;}
        if(screen==JOURNAL){screen=returnScreen;refresh();return true;}
        if(playingExpedition&&screen==FORMATION){if(run.swapSlot>=0){run.swapSlot=-1;refresh();return true;}screen=ROUTE;run.choice=run.route;refresh();return true;}
        if(playingExpedition&&(screen==ROUTE||screen==REWARD||screen==CAMP||screen==EVENT||screen==FINISH))return false;
        if(screen==HELP){screen=returnScreen;refresh();return true;}
        if(screen==OPTIONS||screen==CONFIRM){screen=PLAY;refresh();return true;}
        if(screen==BRIEF){screen=LEVELS;return true;}
        if(screen==LEVELS||screen==RESULT){if(playingExpedition)suspendRun();else screen=HOME;refresh();return true;}
        if(screen==PLAY&&g.phase==0&&selected>=0){
            if(mode==TARGET){mode=COMMAND;commandIndex=skillMode?3:0;skillMode=false;}
            else if(mode==COMMAND){if(g.units[selected].moved)g.undo(selected);mode=MOVE;focus=g.units[selected].cell;g.movement(selected);}
            else{focus=g.units[selected].cell;selected=-1;mode=BROWSE;}
            sync();refresh();return true;
        }
        return false;
    }
    private void direction(int dc,int dr){
        int delta=dc!=0?dc:dr;
        if(screen==HOME)homeIndex=wrap(homeIndex+delta,4);
        else if(screen==NEW_RUN)run.choice=1-run.choice;
        else if(screen==ROUTE)run.choice=wrap(run.choice+delta,run.stage==2?1:2);
        else if(screen==REWARD)run.choice=wrap(run.choice+delta,canReroll()?4:3);
        else if(screen==CAMP)run.choice=wrap(run.choice+delta,4);
        else if(screen==FORMATION)run.choice=wrap(run.choice+delta,5);
        else if(screen==EVENT||screen==FINISH)run.choice=wrap(run.choice+delta,2);
        else if(screen==LEVELS)cardIndex=Math.max(0,Math.min(5,cardIndex+dc+dr*3));
        else if(screen==RESULT)resultIndex=wrap(resultIndex+delta,3);
        else if(screen==OPTIONS)overlayIndex=wrap(overlayIndex+delta,6);
        else if(screen==CONFIRM)overlayIndex=1-overlayIndex;
        else if(screen==PLAY&&g.phase==0){
            if(mode==COMMAND){commandIndex=wrap(commandIndex+delta,playingExpedition?4:3);return;}
            if(mode==TARGET){buildTargets();if(targetCount>0){targetIndex=wrap(targetIndex+delta,targetCount);focus=g.units[targets[targetIndex]].cell;}return;}
            if(focus<0){if(dr<0)focus=HexWarEngine.cell(3,5);else if(dc!=0)barIndex=wrap(barIndex+dc,4);return;}
            int c=focus%12,r=focus/12;
            if(r==5&&dr>0&&mode==BROWSE){focus=-1;barIndex=0;return;}
            focus=HexWarEngine.cell(Math.max(0,Math.min(11,c+dc)),Math.max(0,Math.min(5,r+dr)));
        }
    }
    private static int wrap(int value,int count){return(value%count+count)%count;}
    private void confirm(){
        if(screen==HOME){
            if(homeIndex==0){if(run.active){if(!run.restore(this,expeditionSave)){playingExpedition=false;load(cardIndex);notice("征途存档无效，可重新出发");}else refresh();}else startRun();}
            else if(homeIndex==1){if(run.active&&!run.finished){screen=NEW_RUN;run.choice=1;}else startRun();}
            else if(homeIndex==2){playingExpedition=false;load(cardIndex);screen=LEVELS;}else{returnScreen=HOME;screen=HELP;}sound("select.wav");return;
        }
        if(screen>=ROUTE){expeditionConfirm();return;}
        if(screen==LEVELS){if(cardIndex<unlocked)openBrief(cardIndex);else notice("完成前一关后解锁");return;}
        if(screen==BRIEF){screen=PLAY;notice("选中队员，亮色格移动，红色目标攻击");sound("select.wav");return;}
        if(screen==HELP){screen=returnScreen;return;}
        if(screen==RESULT){
            if(playingExpedition){expeditionResult();return;}
            if(g.phase==HexWarEngine.WIN){if(resultIndex==0){if(g.level<5)openBrief(g.level+1);else{screen=HOME;cardIndex=5;}}else if(resultIndex==1)openBrief(g.level);else screen=LEVELS;}
            else{if(resultIndex==0)openBrief(g.level);else screen=resultIndex==1?LEVELS:HOME;}return;
        }
        if(screen==OPTIONS){screen=PLAY;switch(overlayIndex){case 1:nextUnit();break;case 2:requestConfirm(0);break;case 3:returnScreen=PLAY;screen=playingExpedition?JOURNAL:HELP;break;case 4:if(playingExpedition)suspendRun();else requestConfirm(2);break;case 5:if(playingExpedition)practiceRetry();else requestConfirm(1);break;default:break;}return;}
        if(screen==CONFIRM){screen=PLAY;if(overlayIndex==0){if(confirmKind==0){selected=-1;mode=BROWSE;g.endTurn();}else if(confirmKind==1)openBrief(g.level);else{selected=-1;mode=BROWSE;screen=LEVELS;}}return;}
        if(screen!=PLAY||g.phase!=0)return;
        if(mode==COMMAND){order(commandIndex);return;}
        if(mode==TARGET){if(skillMode?g.skill(selected,g.at(focus)):g.attack(selected,g.at(focus)))actionEnded();else deny("目标无效，行动与次数未消耗");return;}
        if(focus<0){toolbar(barIndex);return;}
        int id=g.at(focus);
        if(mode==BROWSE){
            if(id>=0&&g.units[id].team==0&&!g.units[id].acted)select(id);
            else if(id>=0&&g.units[id].team==1)notice("红色范围是该敌人的当前射程");
            else if(id>=0)deny("这名队员本回合已行动");else notice("选中青色队员开始行动；光标移到底边可选指令");return;
        }
        if(selected<0){mode=BROWSE;return;}
        if(id==selected){mode=COMMAND;buildTargets();commandIndex=targetCount>0?0:1;return;}
        if(id>=0&&g.units[id].team==0&&!g.units[id].acted){select(id);return;}
        if(id>=0&&g.canAttack(selected,id)){if(g.attack(selected,id))actionEnded();return;}
        if(g.move(selected,focus)){
            if(g.phase>=HexWarEngine.WIN)return;
            buildTargets();if(targetCount>0){mode=TARGET;targetIndex=0;focus=g.units[targets[0]].cell;}else{mode=COMMAND;commandIndex=1;}
        }else deny("无法到达该格，行动未消耗");
    }
    private void select(int id){selected=id;skillMode=false;focus=g.units[id].cell;mode=MOVE;g.movement(id);buildTargets();sound("select.wav");}
    private void buildTargets(){targetCount=0;if(selected>=0)for(int i=0;i<g.count;i++)if(skillMode?g.canSkill(selected,i):g.canAttack(selected,i))targets[targetCount++]=i;if(targetIndex>=targetCount)targetIndex=0;}
    private void order(int index){
        if(selected<0)return;
        if(index==3&&playingExpedition){skillMode=true;buildTargets();if(targetCount==0){skillMode=false;buildTargets();deny(g.units[selected].skillUsed?"本场战技已用完":"当前没有合法战技目标");return;}mode=TARGET;targetIndex=0;focus=g.units[targets[0]].cell;return;}
        if(index==0){buildTargets();if(targetCount==0){deny("当前没有可攻击的敌人，可待机或撤回");return;}mode=TARGET;targetIndex=0;focus=g.units[targets[0]].cell;}
        else if(index==1){if(g.waitUnit(selected))actionEnded();}
        else if(g.units[selected].moved){g.undo(selected);mode=MOVE;focus=g.units[selected].cell;g.movement(selected);}
        else{focus=g.units[selected].cell;selected=-1;mode=BROWSE;}
    }
    private void actionEnded(){int old=selected;selected=-1;skillMode=false;mode=BROWSE;int next=g.nextPlayer(old);if(next>=0)focus=g.units[next].cell;else if(old>=0)focus=g.units[old].cell;if(g.phase==1)enemyClock=.6f;}
    private void nextUnit(){int old=selected>=0?selected:g.at(focus);if(selected>=0&&g.units[selected].moved)g.undo(selected);selected=-1;mode=BROWSE;int next=g.nextPlayer(old);if(next>=0)select(next);}
    private void toolbar(int i){if(i==0)nextUnit();else if(i==1)requestConfirm(0);else if(i==2){returnScreen=PLAY;screen=playingExpedition?JOURNAL:HELP;}else if(playingExpedition)suspendRun();else requestConfirm(2);}
    private void requestConfirm(int kind){confirmKind=kind;overlayIndex=1;screen=CONFIRM;}
    private void deny(String message){notice(message);sound("deny.wav");}
    private void notice(String message){notice=message;noticeClock=3.2f;}
    static boolean inside(float x,float y,float l,float t,float w,float h){return x>=l&&x<=l+w&&y>=t&&y<=t+h;}
    private static int hit(float x,float y,float l,float t,float step,float w,float h,int count){for(int i=0;i<count;i++)if(inside(x,y,l+i*step,t,w,h))return i;return-1;}
    private void tap(float x,float y){
        if(screen==HOME){int i=hit(x,y,100,500,220,200,54,4);if(i>=0){homeIndex=i;confirm();}}
        else if(screen>=ROUTE){expeditionTap(x,y);}
        else if(screen==LEVELS){for(int i=0;i<6;i++)if(inside(x,y,64+i%3*392,192+i/3*206,368,180)){cardIndex=i;confirm();break;}if(inside(x,y,64,640,200,48))screen=HOME;}
        else if(screen==BRIEF){if(inside(x,y,410,474,460,56))confirm();}
        else if(screen==HELP){if(inside(x,y,490,622,300,48))confirm();}
        else if(screen==RESULT){int i=hit(x,y,280,488,246,228,54,3);if(i>=0){resultIndex=i;confirm();}}
        else if(screen==OPTIONS){for(int i=0;i<6;i++)if(inside(x,y,390,210+i*58,500,48)){overlayIndex=i;confirm();break;}}
        else if(screen==CONFIRM){int i=hit(x,y,420,410,240,210,52,2);if(i>=0){overlayIndex=i;confirm();}}
        else if(screen==PLAY&&g.phase==0){
            int i=hit(x,y,32,652,playingExpedition&&selected>=0?142:172,playingExpedition&&selected>=0?132:160,44,selected>=0?(playingExpedition?4:3):4);
            if(i>=0){if(selected>=0)order(i);else toolbar(i);}
            else if(inside(x,y,1120,20,124,45)){screen=OPTIONS;overlayIndex=0;}
            else{int cell=view.hitCell(x,y);if(cell>=0){if(mode==COMMAND)mode=g.units[selected].moved?TARGET:MOVE;focus=cell;confirm();}}
        }
        sync();refresh();checkpoint();
    }
    private void sync(){
        boolean changed=seenEvent!=g.eventSerial||seenPhase!=g.phase;
        if(seenEvent!=g.eventSerial){seenEvent=g.eventSerial;view.event();refresh();}
        if(seenPhase!=g.phase){seenPhase=g.phase;if(g.phase==1){selected=-1;mode=BROWSE;enemyClock=.6f;}else if(g.phase==0){int next=g.nextPlayer(-1);if(next>=0)focus=g.units[next].cell;}else{selected=-1;mode=BROWSE;terminalClock=.7f;}refresh();}
        if(changed)checkpoint();
    }
    public void frame(Canvas c,long now){
        float dt=Math.max(0,Math.min(.05f,(now-lastFrame)/1000f));lastFrame=now;
        if(screen==PLAY){
            if(g.phase==1){enemyClock-=dt;if(enemyClock<=0){g.stepEnemy();enemyClock=.5f;sync();}}
            if(g.phase>=HexWarEngine.WIN){terminalClock-=dt;if(terminalClock<=0)showResult();}
            noticeClock=Math.max(0,noticeClock-dt);view.animate(dt);
        }
        view.draw(c);
    }
    private void showResult(){
        if(!resultRecorded){
            resultRecorded=true;
            if(playingExpedition)run.settle(g);
            else if(g.phase==HexWarEngine.WIN){completed|=1<<g.level;unlocked=Math.max(unlocked,Math.min(6,g.level+2));cardIndex=Math.min(5,g.level+1);ctx.savePut("campaign.unlocked.v1",Integer.toString(unlocked));ctx.savePut("campaign.completed.v1",Integer.toString(completed));ctx.savePut("campaign.last.v1",Integer.toString(cardIndex));}
            if(!playingExpedition)ctx.submitScore(g.score);sound(g.phase==HexWarEngine.WIN?"win.wav":"lose.wav");resultStats="用时 "+g.turn+" 回合      存活 "+g.alive(0)+"/3      得分 "+g.score;
        }
        screen=RESULT;resultIndex=0;refresh();checkpoint();
    }
    void refresh(){
        run.refresh(this);
        titleLine=HexWarView.LEVEL_NUM[g.level]+"  "+HexWarEngine.TITLES[g.level];objectiveLine=HexWarEngine.GOALS[g.level];turnLine="第 "+g.turn+(g.limit>0?" / "+g.limit:"")+" 回合";
        phaseLine=g.phase==0?"我方 · 可行动 "+g.remaining():g.phase==1?"敌方行动中":g.phase==2?"战斗胜利":"战斗结束";
        int id=selected>=0?selected:g.at(focus);preview="";
        if(id>=0){HexWarEngine.Unit u=g.units[id];infoName=(u.team==0?"我方 ":"敌方 ")+HexWarEngine.NAMES[u.type]+(u.acted?" · 已行动":u.moved?" · 已移动":"");infoStats=u.stats;}
        else{infoName=focus<0?"战术指令":g.terrain[focus]==1?"林地 · 移动耗 2 / 减伤 2":g.terrain[focus]==2?"山石 · 无法通行":"平地 / 道路 · 移动耗 1";infoStats="剑士扛线   弓手远射   法师破甲";}
        int t=g.at(focus);if(selected>=0&&g.canAttack(selected,t))preview="预计伤害 "+g.damage(selected,t)+"   敌方生命 "+g.units[t].hp+" → "+Math.max(0,g.units[t].hp-g.damage(selected,t));
        hint=g.phase==1?"敌军依次行动，返回可暂停":mode==MOVE?"OK 确认落点／攻击   原地 OK 指令   返回取消":mode==TARGET?"方向切目标   OK 攻击   返回指令":mode==COMMAND?"方向选指令   OK 执行   返回撤回":"方向选格   OK 选兵   ↓ 底部指令   返回暂停";
        if(playingExpedition){
            titleLine=run.battleTitle;objectiveLine=run.battleGoal;
            if(id==g.bossId&&id>=0)infoName="敌方 烽塔守将";
            if(id>=0&&g.units[id].team==0)infoName+=g.units[id].skillUsed?" · 战技已用":" · 战技可用";
            if(skillMode&&selected>=0&&g.canSkill(selected,t)){
                int amount=g.skillAmount(selected,t);
                preview=HexWarExpedition.SKILLS[g.units[selected].type]+(g.units[selected].type==3?" 治疗 ":" 伤害 ")+amount;
                if(g.units[selected].type==0)preview+=g.pushCell(selected,t)>=0?" · 击退一格":" · 击退受阻";
                else if(g.units[selected].type==1)preview+=" · 下回合不能移动";
                else if(g.units[selected].type==2)preview+=" · 邻敌伤害 6";
            }
        }
    }
    private void startRun(){
        int serial=number(ctx.saveGet("expedition.serial.v1"),0)+1;ctx.savePut("expedition.serial.v1",Integer.toString(serial));
        run.start((int)(inputNow^(inputNow>>>32))^serial*1103515245);playingExpedition=true;screen=REWARD;selected=-1;mode=BROWSE;skillMode=false;
    }
    boolean canReroll(){return !run.initial&&run.stage==1&&run.route==1&&!run.rerolled;}
    private void expeditionConfirm(){
        if(screen==NEW_RUN){if(run.choice==0)startRun();else screen=HOME;return;}
        if(screen==JOURNAL){screen=returnScreen;return;}
        if(screen==REWARD){
            if(run.choice==3&&canReroll()){run.rerolled=true;run.drawOffers();return;}
            if(!run.chooseTactic(run.choice))return;
            if(run.initial){run.initial=false;screen=ROUTE;}else if(run.stage==0)screen=CAMP;else screen=EVENT;run.choice=0;return;
        }
        if(screen==ROUTE){run.route=run.choice;run.swapSlot=-1;run.choice=4;screen=FORMATION;return;}
        if(screen==FORMATION){
            if(run.choice==4){beginExpeditionBattle();return;}
            if(run.choice>=run.rosterSize){deny("先在营地招募医师");return;}
            int slot=run.slot(run.choice);
            if(run.swapSlot<0){if(slot>=0){run.swapSlot=slot;notice("选择要换入的队员");}else deny("先选择一个出战位");}
            else{int old=run.lineup[run.swapSlot];run.lineup[run.swapSlot]=run.choice;if(slot>=0)run.lineup[slot]=old;run.swapSlot=-1;}return;
        }
        if(screen==CAMP){
            if(run.choice==0){if(!run.recruit())deny(run.rosterSize==4?"医师已在队伍中":"军资不足，需要 25");}
            else if(run.choice==1){if(!run.heal())deny(run.coins<15?"军资不足，需要 15":"全体生命已满");}
            else if(run.choice==2){run.stage=1;run.inBattle=false;screen=ROUTE;run.choice=0;}else suspendRun();return;
        }
        if(screen==EVENT){
            if((run.seed&1)==0){if(run.choice==0){run.coins+=15;run.slow=true;}}
            else if(run.choice==0){if(run.coins<10){deny("军资不足，需要 10");return;}run.coins-=10;int low=0;for(int i=1;i<run.rosterSize;i++)if(run.hp[i]*HexWarEngine.maxHp(low)<run.hp[low]*HexWarEngine.maxHp(i))low=i;run.hp[low]=HexWarEngine.maxHp(low);}
            run.stage=2;run.inBattle=false;run.route=0;run.choice=0;screen=ROUTE;return;
        }
        if(screen==FINISH){if(run.choice==0)startRun();else suspendRun();}
    }
    private void beginExpeditionBattle(){
        g.configureExpedition(run);run.inBattle=true;run.settled=false;run.rerolled=false;screen=PLAY;
        selected=-1;mode=BROWSE;skillMode=false;focus=g.units[0].cell;resultRecorded=false;restoreVisuals();
        ctx.savePut(HexWarExpedition.BATTLE_SAVE,run.encode(this));notice("每人一招战技；选兵原地 OK，再选战技");
    }
    private void expeditionResult(){
        if(g.phase==HexWarEngine.WIN){
            if(resultIndex==0){run.inBattle=false;if(run.stage==2){finishRun();}else{run.drawOffers();screen=REWARD;}run.choice=0;}
            else if(resultIndex==1)practiceRetry();else suspendRun();
        }else{if(resultIndex==0)practiceRetry();else if(resultIndex==1)finishRun();else suspendRun();}
    }
    private void finishRun(){
        run.finished=true;run.active=true;run.inBattle=false;screen=FINISH;run.choice=0;
        if(run.wins==3&&!run.practice){int best=number(ctx.saveGet("expedition.best.turns.v1"),0);if(best==0||run.totalTurns<best)ctx.savePut("expedition.best.turns.v1",Integer.toString(run.totalTurns));ctx.submitScore(3000+Math.max(0,100-run.totalTurns)*10);}
    }
    private void practiceRetry(){
        String snapshot=ctx.saveGet(HexWarExpedition.BATTLE_SAVE);
        if(run.restore(this,snapshot)){run.practice=true;screen=PLAY;notice("练习重试 · 本趟不计标准纪录");}
        else { if(!run.restore(this,expeditionSave)){playingExpedition=false;load(cardIndex);screen=HOME;} deny("战前快照不可用，保留最近进度"); }
    }
    private void suspendRun(){checkpoint();playingExpedition=false;screen=HOME;homeIndex=0;refresh();}
    void restoreVisuals(){
        resultRecorded=run.settled;enemyClock=.5f;terminalClock=.1f;noticeClock=0;
        resultStats="用时 "+g.turn+" 回合      存活 "+g.alive(0)+"/3      得分 "+g.score;
        view.reset();seenEvent=g.eventSerial;seenPhase=g.phase;if(selected>=0){g.movement(selected);buildTargets();}refresh();
    }
    private void checkpoint(){
        if(!playingExpedition||!run.active||screen==HOME||screen==NEW_RUN)return;
        String value=run.encode(this);if(!value.equals(expeditionSave)){ctx.savePut(HexWarExpedition.SAVE,value);expeditionSave=value;}
    }
    private void expeditionTap(float x,float y){
        if(screen==JOURNAL){if(inside(x,y,490,622,300,48))confirm();return;}
        if(screen==REWARD){int i=hit(x,y,64,220,392,368,290,3);if(i>=0){run.choice=i;confirm();}else if(canReroll()&&inside(x,y,490,564,300,48)){run.choice=3;confirm();}return;}
        if(screen==FORMATION){int i=hit(x,y,64,212,294,276,226,4);if(i>=0){run.choice=i;confirm();}else if(inside(x,y,460,530,360,56)){run.choice=4;confirm();}return;}
        if(screen==CAMP){for(int i=0;i<4;i++)if(inside(x,y,390,226+i*76,500,58)){run.choice=i;confirm();return;}return;}
        if(screen==ROUTE){int n=run.stage==2?1:2;for(int i=0;i<n;i++)if(inside(x,y,140+i*520,236,480,278)){run.choice=i;confirm();return;}return;}
        if(screen==EVENT||screen==FINISH||screen==NEW_RUN){int i=hit(x,y,180,430,480,440,100,2);if(i>=0){run.choice=i;confirm();}}
    }
}
