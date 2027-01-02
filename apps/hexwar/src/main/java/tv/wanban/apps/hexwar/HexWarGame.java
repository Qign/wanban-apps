package tv.wanban.apps.hexwar;

import android.graphics.Canvas;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.InputActions;
import tv.wanban.sdk.InputEvent;

/** TV and direct-pointer controller. Rules are independently checked by the engine. */
public final class HexWarGame {
    static final int HOME=0, LEVELS=1, BRIEF=2, PLAY=3, RESULT=4, HELP=5, OPTIONS=6, CONFIRM=7;
    static final int BROWSE=0, MOVE=1, TARGET=2, COMMAND=3;
    final HexWarEngine g=new HexWarEngine();
    final HexWarView view=new HexWarView(this);
    final AppContext ctx;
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
        audio=available("audio");homeIndex=resultIndex=0;load(cardIndex);screen=HOME;lastFrame=now;releaseInputs();refresh();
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
    public void onPause(long now){releaseInputs();}
    public void onResume(long now){releaseInputs();lastFrame=now;}
    public void onStop(){releaseInputs();if(g.score>0)ctx.submitScore(g.score);}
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
        if(InputActions.CANCEL.equals(action))return cancel();
        if(InputActions.MENU.equals(action)){if(screen==PLAY&&g.phase==0){screen=OPTIONS;overlayIndex=0;sound("select.wav");}return true;}
        int dc=InputActions.MOVE_LEFT.equals(action)?-1:InputActions.MOVE_RIGHT.equals(action)?1:0;
        int dr=InputActions.MOVE_UP.equals(action)?-1:InputActions.MOVE_DOWN.equals(action)?1:0;
        if(dc!=0||dr!=0){direction(dc,dr);refresh();return true;}
        if(InputActions.CONFIRM.equals(action)){confirm();sync();refresh();return true;}return false;
    }
    private boolean cancel(){
        releaseInputs();
        if(screen==HELP){screen=returnScreen;refresh();return true;}
        if(screen==OPTIONS||screen==CONFIRM){screen=PLAY;refresh();return true;}
        if(screen==BRIEF){screen=LEVELS;return true;}
        if(screen==LEVELS||screen==RESULT){screen=HOME;refresh();return true;}
        if(screen==PLAY&&g.phase==0&&selected>=0){
            if(mode==TARGET){mode=COMMAND;commandIndex=0;}
            else if(mode==COMMAND){if(g.units[selected].moved)g.undo(selected);mode=MOVE;focus=g.units[selected].cell;g.movement(selected);}
            else{focus=g.units[selected].cell;selected=-1;mode=BROWSE;}
            sync();refresh();return true;
        }
        return false;
    }
    private void direction(int dc,int dr){
        int delta=dc!=0?dc:dr;
        if(screen==HOME)homeIndex=wrap(homeIndex+delta,3);
        else if(screen==LEVELS)cardIndex=Math.max(0,Math.min(5,cardIndex+dc+dr*3));
        else if(screen==RESULT)resultIndex=wrap(resultIndex+delta,3);
        else if(screen==OPTIONS)overlayIndex=wrap(overlayIndex+delta,6);
        else if(screen==CONFIRM)overlayIndex=1-overlayIndex;
        else if(screen==PLAY&&g.phase==0){
            if(mode==COMMAND){commandIndex=wrap(commandIndex+delta,3);return;}
            if(mode==TARGET){buildTargets();if(targetCount>0){targetIndex=wrap(targetIndex+delta,targetCount);focus=g.units[targets[targetIndex]].cell;}return;}
            if(focus<0){if(dr<0)focus=HexWarEngine.cell(3,5);else if(dc!=0)barIndex=wrap(barIndex+dc,4);return;}
            int c=focus%12,r=focus/12;
            if(r==5&&dr>0&&mode==BROWSE){focus=-1;barIndex=0;return;}
            focus=HexWarEngine.cell(Math.max(0,Math.min(11,c+dc)),Math.max(0,Math.min(5,r+dr)));
        }
    }
    private static int wrap(int value,int count){return(value%count+count)%count;}
    private void confirm(){
        if(screen==HOME){if(homeIndex==0)openBrief(Math.min(cardIndex,unlocked-1));else if(homeIndex==1)screen=LEVELS;else{returnScreen=HOME;screen=HELP;}sound("select.wav");return;}
        if(screen==LEVELS){if(cardIndex<unlocked)openBrief(cardIndex);else notice("完成前一关后解锁");return;}
        if(screen==BRIEF){screen=PLAY;notice("选中队员，亮色格移动，红色目标攻击");sound("select.wav");return;}
        if(screen==HELP){screen=returnScreen;return;}
        if(screen==RESULT){
            if(g.phase==HexWarEngine.WIN){if(resultIndex==0){if(g.level<5)openBrief(g.level+1);else{screen=HOME;cardIndex=5;}}else if(resultIndex==1)openBrief(g.level);else screen=LEVELS;}
            else{if(resultIndex==0)openBrief(g.level);else screen=resultIndex==1?LEVELS:HOME;}return;
        }
        if(screen==OPTIONS){screen=PLAY;switch(overlayIndex){case 1:nextUnit();break;case 2:requestConfirm(0);break;case 3:returnScreen=PLAY;screen=HELP;break;case 4:requestConfirm(2);break;case 5:requestConfirm(1);break;default:break;}return;}
        if(screen==CONFIRM){screen=PLAY;if(overlayIndex==0){if(confirmKind==0){selected=-1;mode=BROWSE;g.endTurn();}else if(confirmKind==1)openBrief(g.level);else{selected=-1;mode=BROWSE;screen=LEVELS;}}return;}
        if(screen!=PLAY||g.phase!=0)return;
        if(mode==COMMAND){order(commandIndex);return;}
        if(mode==TARGET){if(g.attack(selected,g.at(focus)))actionEnded();else deny("目标不在射程内，行动未消耗");return;}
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
    private void select(int id){selected=id;focus=g.units[id].cell;mode=MOVE;g.movement(id);buildTargets();sound("select.wav");}
    private void buildTargets(){targetCount=0;if(selected>=0)for(int i=0;i<g.count;i++)if(g.canAttack(selected,i))targets[targetCount++]=i;if(targetIndex>=targetCount)targetIndex=0;}
    private void order(int index){
        if(selected<0)return;
        if(index==0){buildTargets();if(targetCount==0){deny("当前没有可攻击的敌人，可待机或撤回");return;}mode=TARGET;targetIndex=0;focus=g.units[targets[0]].cell;}
        else if(index==1){if(g.waitUnit(selected))actionEnded();}
        else if(g.units[selected].moved){g.undo(selected);mode=MOVE;focus=g.units[selected].cell;g.movement(selected);}
        else{focus=g.units[selected].cell;selected=-1;mode=BROWSE;}
    }
    private void actionEnded(){int old=selected;selected=-1;mode=BROWSE;int next=g.nextPlayer(old);if(next>=0)focus=g.units[next].cell;else if(old>=0)focus=g.units[old].cell;if(g.phase==1)enemyClock=.6f;}
    private void nextUnit(){int old=selected>=0?selected:g.at(focus);if(selected>=0&&g.units[selected].moved)g.undo(selected);selected=-1;mode=BROWSE;int next=g.nextPlayer(old);if(next>=0)select(next);}
    private void toolbar(int i){if(i==0)nextUnit();else if(i==1)requestConfirm(0);else if(i==2){returnScreen=PLAY;screen=HELP;}else requestConfirm(2);}
    private void requestConfirm(int kind){confirmKind=kind;overlayIndex=1;screen=CONFIRM;}
    private void deny(String message){notice(message);sound("deny.wav");}
    private void notice(String message){notice=message;noticeClock=3.2f;}
    static boolean inside(float x,float y,float l,float t,float w,float h){return x>=l&&x<=l+w&&y>=t&&y<=t+h;}
    private static int hit(float x,float y,float l,float t,float step,float w,float h,int count){for(int i=0;i<count;i++)if(inside(x,y,l+i*step,t,w,h))return i;return-1;}
    private void tap(float x,float y){
        if(screen==HOME){int i=hit(x,y,100,500,220,200,54,3);if(i>=0){homeIndex=i;confirm();}}
        else if(screen==LEVELS){for(int i=0;i<6;i++)if(inside(x,y,64+i%3*392,192+i/3*206,368,180)){cardIndex=i;confirm();break;}if(inside(x,y,64,640,200,48))screen=HOME;}
        else if(screen==BRIEF){if(inside(x,y,410,474,460,56))confirm();}
        else if(screen==HELP){if(inside(x,y,490,622,300,48))confirm();}
        else if(screen==RESULT){int i=hit(x,y,280,488,246,228,54,3);if(i>=0){resultIndex=i;confirm();}}
        else if(screen==OPTIONS){for(int i=0;i<6;i++)if(inside(x,y,390,210+i*58,500,48)){overlayIndex=i;confirm();break;}}
        else if(screen==CONFIRM){int i=hit(x,y,420,410,240,210,52,2);if(i>=0){overlayIndex=i;confirm();}}
        else if(screen==PLAY&&g.phase==0){
            int i=hit(x,y,32,652,172,160,44,selected>=0?3:4);
            if(i>=0){if(selected>=0)order(i);else toolbar(i);}
            else if(inside(x,y,1120,20,124,45)){screen=OPTIONS;overlayIndex=0;}
            else{int cell=view.hitCell(x,y);if(cell>=0){if(mode==COMMAND)mode=g.units[selected].moved?TARGET:MOVE;focus=cell;confirm();}}
        }
        sync();refresh();
    }
    private void sync(){
        if(seenEvent!=g.eventSerial){seenEvent=g.eventSerial;view.event();refresh();}
        if(seenPhase!=g.phase){seenPhase=g.phase;if(g.phase==1){selected=-1;mode=BROWSE;enemyClock=.6f;}else if(g.phase==0){int next=g.nextPlayer(-1);if(next>=0)focus=g.units[next].cell;}else{selected=-1;mode=BROWSE;terminalClock=.7f;}refresh();}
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
            if(g.phase==HexWarEngine.WIN){completed|=1<<g.level;unlocked=Math.max(unlocked,Math.min(6,g.level+2));cardIndex=Math.min(5,g.level+1);ctx.savePut("campaign.unlocked.v1",Integer.toString(unlocked));ctx.savePut("campaign.completed.v1",Integer.toString(completed));ctx.savePut("campaign.last.v1",Integer.toString(cardIndex));}
            ctx.submitScore(g.score);sound(g.phase==HexWarEngine.WIN?"win.wav":"lose.wav");resultStats="用时 "+g.turn+" 回合      存活 "+g.alive(0)+"/3      得分 "+g.score;
        }
        screen=RESULT;resultIndex=0;
    }
    void refresh(){
        titleLine=HexWarView.LEVEL_NUM[g.level]+"  "+HexWarEngine.TITLES[g.level];objectiveLine=HexWarEngine.GOALS[g.level];turnLine="第 "+g.turn+(g.limit>0?" / "+g.limit:"")+" 回合";
        phaseLine=g.phase==0?"我方 · 可行动 "+g.remaining():g.phase==1?"敌方行动中":g.phase==2?"战斗胜利":"战斗结束";
        int id=selected>=0?selected:g.at(focus);preview="";
        if(id>=0){HexWarEngine.Unit u=g.units[id];infoName=(u.team==0?"我方 ":"敌方 ")+HexWarEngine.NAMES[u.type]+(u.acted?" · 已行动":u.moved?" · 已移动":"");infoStats=u.stats;}
        else{infoName=focus<0?"战术指令":g.terrain[focus]==1?"林地 · 移动耗 2 / 减伤 2":g.terrain[focus]==2?"山石 · 无法通行":"平地 / 道路 · 移动耗 1";infoStats="剑士扛线   弓手远射   法师破甲";}
        int t=g.at(focus);if(selected>=0&&g.canAttack(selected,t))preview="预计伤害 "+g.damage(selected,t)+"   敌方生命 "+g.units[t].hp+" → "+Math.max(0,g.units[t].hp-g.damage(selected,t));
        hint=g.phase==1?"敌军依次行动，返回可暂停":mode==MOVE?"OK 确认落点／攻击   原地 OK 指令   返回取消":mode==TARGET?"方向切目标   OK 攻击   返回指令":mode==COMMAND?"方向选指令   OK 执行   返回撤回":"方向选格   OK 选兵   ↓ 底部指令   返回暂停";
    }
}
