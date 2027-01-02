package tv.wanban.apps.familykit;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.AppPalette;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputEvent;

/** Original Canvas UI; one geometry table drives remote focus and pointer hit testing. */
public final class FamilyKitApp implements GameApp {
    public static final String SAVE_KEY="family.tools.v1";
    public static final int HOME=0,TIMER=1,WATCH=2,SCORE=3,LOT=4,DICE=5,MEAL=6,MENU=7;
    private static final int BG=AppPalette.BACKGROUND,PAPER=AppPalette.SURFACE,INK=AppPalette.TEXT_PRIMARY,MUTED=AppPalette.TEXT_SECONDARY,GREEN=AppPalette.PRIMARY,SAGE=AppPalette.SURFACE_ELEVATED,GOLD=0xFF453723,LINE=AppPalette.OUTLINE,RED=AppPalette.ERROR;
    private static final int ON_ACCENT=AppPalette.BACKGROUND,TEAM_GREEN=0xFF234C43,FOCUS_RING=AppPalette.TEXT_PRIMARY;
    private static final String[] NAMES={"倒计时","秒表","记分牌","抽个签","掷骰子","今天吃什么"};
    private static final String[] INTRO={"做饭、运动，时间刚刚好","开始、暂停，记下每一圈","两队对决，大屏看得清","谁先来？交给运气决定","桌游聚会，随手掷一点","纠结的晚饭，轻松做决定"};
    private static final String[] PRESETS={"煮面    5 分钟","午休    15 分钟","专注    25 分钟","运动    45 分钟"};
    private static final int BACK=90,YES=91,NO=92;
    private final AppContext ctx;
    public final FamilyTools tools;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG),font=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect=new RectF();
    private final float[] left=new float[24],top=new float[24],right=new float[24],bottom=new float[24];
    private final int[] actions=new int[24];
    private final String[] labels=new String[24];
    private final boolean[] enabled=new boolean[24];
    private final int[] queue=new int[32];
    private final long[] queueTimes=new long[32];
    private final boolean[] held=new boolean[6];
    private final String[] lapLines=new String[8];
    private final String[] drawnLabels=new String[FamilyTools.MAX_LOT_SIZE];
    private int screen,focus,count,qRead,qCount,modal,returnFocus,proposedLot,homeFocus,lastRevision=-1,savedRevision=-1,pointer=-1,pointerScreen,pointerModal;
    private float downX,downY;
    private boolean paused,dirty=true,pointerCancelled,restoreFailed;
    private String timerText="15:00",watchText="00:00.0",scoreAText="0",scoreBText="0",targetText="",lotText="—",lotSummary="",diceSummary="",mealSummary="",modalTitle="",modalBody="",notice="",lastSaved,homeTimerHint="",scoreSubtitle="",diceSubtitle="",mealExtra="";
    private int lapLinesCount;
    private long lastDraw;

    public FamilyKitApp(AppContext context){this(context,new FamilyTools());}
    public FamilyKitApp(AppContext context,FamilyTools state){ctx=context;tools=state;}
    public int screen(){return screen;}
    public int focus(){return focus;}
    public int buttonCount(){return count;}
    public int modal(){return modal;}
    public boolean buttonEnabled(int i){return i>=0&&i<count&&enabled[i];}
    public float buttonX(int i){return (left[i]+right[i])/2;}
    public float buttonY(int i){return (top[i]+bottom[i])/2;}
    public int buttonAction(int i){return actions[i];}

    @Override public void start(long now){
        releaseInputs();paused=false;screen=HOME;modal=0;homeFocus=focus=0;lastDraw=now;
        String saved=ctx.saveGet(SAVE_KEY);restoreFailed=saved!=null&&!tools.restore(saved);lastSaved=restoreFailed?null:saved;
        notice=restoreFailed?"上次数据无法读取，暂用默认设置；新操作后保存。":"";
        tools.rebase(now);lastRevision=-1;savedRevision=tools.saveRevision;dirty=true;prepare();
    }
    private static String two(long n){return n<10?"0"+n:Long.toString(n);}
    public static String timerString(long ms){long seconds=(ms+999)/1000;return two(seconds/60)+":"+two(seconds%60);}
    public static String watchString(long ms){long secs=ms/1000;return (secs>=3600?two(secs/3600)+":":"")+two((secs/60)%60)+":"+two(secs%60)+"."+((ms/100)%10);}
    private void prepare(){
        if(lastRevision!=tools.revision){
            lastRevision=tools.revision;timerText=timerString(tools.remainingMs);watchText=watchString(tools.watchMs);
            scoreAText=Integer.toString(tools.scoreA);scoreBText=Integer.toString(tools.scoreB);
            targetText=FamilyTools.TARGETS[tools.targetIndex]==0?"目标：不限分":"目标："+FamilyTools.TARGETS[tools.targetIndex]+" 分";
            lotText=tools.lotResult==0?"?":Integer.toString(tools.lotResult);lotSummary="1 至 "+tools.lotSize+" 号 · 已抽 "+tools.lotCount+" / "+tools.lotSize;
            for(int i=0;i<tools.lotCount;i++)drawnLabels[i]=Integer.toString(tools.drawn[i]);
            diceSummary=tools.diceRolls==0?"每颗骰子为 1—6 点":"本次合计 "+tools.diceTotal()+" 点 · 已掷 "+tools.diceRolls+" 次";
            mealSummary="预置家常菜 · 已选 "+tools.mealCount()+" / 12 道";
            homeTimerHint="倒计时已暂停，剩余 "+timerText;scoreSubtitle=targetText+" · 双方可自由加减分";diceSubtitle=tools.diceCount+" 颗六面骰 · 轻松开一局";mealExtra="……还有 "+(tools.mealCount()-4)+" 道";
            lapLinesCount=tools.lapCount;for(int i=0;i<lapLinesCount;i++)lapLines[i]="计圈 "+two(i+1)+"     "+watchString(tools.laps[i]);
            dirty=true;
        }
        if(!dirty)return;count=0;
        if(modal!=0){button(YES,"确认",390,440,620,502,true);button(NO,"取消，保留当前",652,440,934,502,true);}
        else if(screen==HOME){for(int i=0;i<6;i++)button(10+i,NAMES[i],74+(i%3)*384,258+(i/3)*182,436+(i%3)*384,418+(i/3)*182,true);}
        else if(screen==TIMER){
            button(20,tools.timerRunning?"暂停计时":tools.timerDone?"再计时一次":tools.remainingMs==tools.timerSeconds*1000L?"开始计时":"继续计时",74,558,352,620,true);
            button(21,"重置",374,558,554,620,tools.remainingMs!=tools.timerSeconds*1000L||tools.timerDone);
            button(BACK,"返回工具",576,558,778,620,true);
            button(22,"−1 分",100,450,250,512,!tools.timerRunning);button(23,"+1 分",266,450,416,512,!tools.timerRunning);
            button(24,"−1 秒",432,450,582,512,!tools.timerRunning);button(25,"+1 秒",598,450,748,512,!tools.timerRunning);
            for(int i=0;i<4;i++)button(26+i,PRESETS[i],828,302+i*54,1180,350+i*54,!tools.timerRunning);
        }else if(screen==WATCH){
            button(30,tools.watchRunning?"暂停秒表":tools.watchMs==0?"开始秒表":"继续秒表",74,558,352,620,tools.watchMs<FamilyTools.MAX_WATCH_MS);
            button(31,"记一圈",374,558,554,620,tools.watchRunning);button(32,"清零",576,558,778,620,!tools.watchRunning&&tools.watchMs>0);button(BACK,"返回工具",828,558,1180,620,true);
        }else if(screen==SCORE){
            button(40,"−1",402,442,580,504,tools.scoreA>0);button(41,"+1",402,348,580,410,tools.scoreA<999);
            button(42,"−1",988,442,1166,504,tools.scoreB>0);button(43,"+1",988,348,1166,410,tools.scoreB<999);
            button(44,"撤销上一分",74,588,320,646,tools.canUndo());button(45,"重新开始",342,588,588,646,true);button(46,targetText,610,588,912,646,true);button(BACK,"返回工具",934,588,1206,646,true);
        }else if(screen==LOT){
            button(50,"−1 人",190,474,270,522,tools.lotSize>2);button(51,"+1 人",282,474,362,522,tools.lotSize<FamilyTools.MAX_LOT_SIZE);
            button(52,tools.lotCount==tools.lotSize?"本轮已抽完":"抽一个号",74,558,432,620,tools.lotCount<tools.lotSize);button(53,"新的一轮",454,558,812,620,tools.lotCount>0);button(BACK,"返回工具",834,558,1206,620,true);
            button(54,"−10 人",98,474,178,522,tools.lotSize>2);button(55,"+10 人",374,474,454,522,tools.lotSize<FamilyTools.MAX_LOT_SIZE);
        }else if(screen==DICE){
            button(60,"− 颗数",74,558,284,620,tools.diceCount>1);button(61,"+ 颗数",306,558,516,620,tools.diceCount<4);button(62,"掷骰子",538,558,874,620,true);button(BACK,"返回工具",896,558,1206,620,true);
        }else if(screen==MEAL){button(70,tools.mealResult<0?"选一道晚饭":"再选一次",74,558,432,620,true);button(71,"管理候选菜",454,558,812,620,true);button(BACK,"返回工具",834,558,1206,620,true);}
        else if(screen==MENU){for(int i=0;i<12;i++)button(100+i,FamilyTools.MEALS[i],74+(i%3)*384,258+(i/3)*74,436+(i%3)*384,320+(i/3)*74,true);button(112,"全部加入",74,588,432,646,true);button(BACK,"保存并返回",834,588,1206,646,true);}
        if(focus<0||focus>=count||!enabled[focus]){focus=0;while(focus<count&&!enabled[focus])focus++;if(focus==count)focus=0;}dirty=false;
    }
    private void button(int action,String label,float l,float t,float r,float b,boolean active){int i=count++;actions[i]=action;labels[i]=label;left[i]=l;top[i]=t;right[i]=r;bottom[i]=b;enabled[i]=active;}
    private void open(int next,int initial){screen=next;focus=initial;dirty=true;notice="";pointer=-1;}
    private void ask(int kind,String title,String body){returnFocus=focus;modal=kind;modalTitle=title;modalBody=body;focus=1;dirty=true;pointer=-1;}
    private void back(long now){
        if(modal!=0){modal=0;focus=returnFocus;dirty=true;return;}
        if(screen==TIMER&&tools.remainingMs<tools.timerSeconds*1000L&&!tools.timerDone){tools.suspend(now);ask(1,"离开倒计时？","计时已暂停，剩余时间会保留；离开后不会后台提醒。");return;}
        if(screen==WATCH)tools.suspend(now);
        if(screen==MENU){open(MEAL,1);return;}
        open(HOME,homeFocus);
    }
    private void activate(int action,long now){
        notice="";
        if(action==NO){modal=0;focus=returnFocus;dirty=true;return;}
        if(action==YES){int kind=modal;modal=0;focus=returnFocus;if(kind==1)open(HOME,homeFocus);else if(kind==2)tools.resetTimer();else if(kind==3)tools.resetWatch();else if(kind==4)tools.resetScores();else if(kind==5)tools.resetLot();else if(kind==6)tools.setLotSize(proposedLot);dirty=true;return;}
        if(action==BACK){back(now);return;}
        if(action>=10&&action<16){homeFocus=focus;int next=action-9;open(next,next==SCORE?1:next==LOT?2:next==DICE?2:0);return;}
        switch(action){
            case 20:tools.toggleTimer(now);break;
            case 21:tools.suspend(now);ask(2,"重新设置这次计时？","确认后恢复为设定时长，当前剩余时间会清除。");break;
            case 22:tools.configureTimer(tools.timerSeconds-60);break;case 23:tools.configureTimer(tools.timerSeconds+60);break;
            case 24:tools.configureTimer(tools.timerSeconds-1);break;case 25:tools.configureTimer(tools.timerSeconds+1);break;
            case 26:tools.configureTimer(300);break;case 27:tools.configureTimer(900);break;case 28:tools.configureTimer(1500);break;case 29:tools.configureTimer(2700);break;
            case 30:tools.toggleWatch(now);break;case 31:tools.lap();break;case 32:ask(3,"清空秒表记录？","累计时间和最近计圈都会清零。");break;
            case 40:tools.adjustScore(0,-1);break;case 41:tools.adjustScore(0,1);break;case 42:tools.adjustScore(1,-1);break;case 43:tools.adjustScore(1,1);break;case 44:tools.undo();break;
            case 45:ask(4,"开始一场新比赛？","两队比分和本次撤销记录将清零；目标分数保持不变。");break;case 46:tools.cycleTarget();break;
            case 50:case 51:case 54:case 55:proposedLot=Math.max(2,Math.min(FamilyTools.MAX_LOT_SIZE,tools.lotSize+(action==50?-1:action==51?1:action==54?-10:10)));if(tools.lotCount>0)ask(6,"调整人数并重新抽签？","人数将改为 "+proposedLot+" 人，本轮已抽号码将清空。");else tools.setLotSize(proposedLot);break;
            case 52:tools.drawLot();break;case 53:ask(5,"重新开始这一轮？","已抽号码将清空，所有号码重新加入。");break;
            case 60:tools.setDiceCount(tools.diceCount-1);break;case 61:tools.setDiceCount(tools.diceCount+1);break;case 62:tools.rollDice();break;
            case 70:tools.chooseMeal();break;case 71:open(MENU,0);break;case 112:tools.allMeals();break;
            default:if(action>=100&&action<112&&!tools.toggleMeal(action-100))notice="至少保留一道菜，才能帮你做决定。";break;
        }dirty=true;
    }
    private void move(int direction){
        float x=buttonX(focus),y=buttonY(focus),best=Float.MAX_VALUE;int next=focus;boolean bestAligned=false;
        for(int i=0;i<count;i++){if(!enabled[i]||i==focus)continue;float dx=buttonX(i)-x,dy=buttonY(i)-y;
            float primary=direction==1?-dy:direction==2?dy:direction==3?-dx:dx,secondary=direction<3?Math.abs(dx):Math.abs(dy);if(primary<=1)continue;
            // A button in the same row/column always wins over a diagonal shortcut.
            boolean aligned=direction<3?Math.min(right[focus],right[i])-Math.max(left[focus],left[i])>1:Math.min(bottom[focus],bottom[i])-Math.max(top[focus],top[i])>1;
            // Left/right stay on the visible row. Up/down may bridge staggered rows.
            if(direction>=3&&!aligned)continue;
            float cost=primary+secondary*4;if((aligned&&!bestAligned)||(aligned==bestAligned&&cost<best)){best=cost;next=i;bestAligned=aligned;}}
        focus=next;
    }
    private void enqueue(int value,long time){if(qCount==queue.length)return;int slot=(qRead+qCount)%queue.length;queue[slot]=value;queueTimes[slot]=time;qCount++;}
    private void drain(long now){
        while(qCount>0){int value=queue[qRead];long eventTime=Math.min(now,queueTimes[qRead]);qRead=(qRead+1)%queue.length;qCount--;tools.tick(eventTime);prepare();
            if(value>=1&&value<=4)move(value);else if(value==5)activate(actions[focus],eventTime);else if(value==6)back(eventTime);else if(value>=1000){int i=value-1000;if(i<count&&enabled[i]){focus=i;activate(actions[i],eventTime);}}
            prepare();persist();
        }
    }
    private void persist(){if(savedRevision==tools.saveRevision)return;String value=tools.save();if(!value.equals(lastSaved)){ctx.savePut(SAVE_KEY,value);lastSaved=value;}savedRevision=tools.saveRevision;}
    @Override public void draw(Canvas c,long now){
        if(!paused){drain(now);tools.tick(now);persist();}lastDraw=now;prepare();
        c.drawColor(BG);brand(c);
        String title=screen==HOME?"家里的小事，顺手就好。":screen==MENU?"今晚的菜单，你来定。":NAMES[screen-1];
        text(c,title,74,172,42,INK);
        String subtitle=screen==HOME?"六个常用小工具，聚会、下厨、运动都用得上。":screen==TIMER?tools.timerDone?"时间到！本次计时已经完成。":"仅前台计时 · 暂停或离开后停止 · 到时无声音":screen==WATCH?"用自己的节奏，记下每一次进步。":screen==SCORE?scoreSubtitle:screen==LOT?lotSummary:screen==DICE?diceSubtitle:screen==MEAL?mealSummary:"确认切换勾选，至少保留一道菜；首版使用预置菜名。";
        text(c,subtitle,76,216,20,MUTED);
        if(screen==HOME)drawHome(c);else if(screen==TIMER)drawTimer(c);else if(screen==WATCH)drawWatch(c);else if(screen==SCORE)drawScore(c);else if(screen==LOT)drawLot(c);else if(screen==DICE)drawDice(c);else if(screen==MEAL)drawMeal(c);
        if(modal==0)for(int i=0;i<count;i++)drawButton(c,i,screen==HOME);
        String hint=notice.length()>0?notice:screen==HOME?"方向键 选择    ·    确认 打开    ·    返回 宿主暂停":"方向键 选择    ·    确认 操作    ·    返回 上一层";
        text(c,hint,74,690,18,notice.length()>0?RED:MUTED);
        if(modal!=0){box(c,0,0,1280,720,0,AppPalette.SCRIM);box(c,292,264,988,544,24,PAPER);outline(c,292,264,988,544,24,LINE,2);text(c,modalTitle,334,328,32,INK);textFit(c,modalBody,334,382,610,21,MUTED);for(int i=0;i<count;i++)drawButton(c,i,false);}
    }
    private void brand(Canvas c){box(c,74,46,114,86,11,GREEN);stroke(c,82,64,94,54,PAPER,2);stroke(c,94,54,106,64,PAPER,2);stroke(c,84,63,84,79,PAPER,2);stroke(c,104,63,104,79,PAPER,2);stroke(c,84,79,104,79,PAPER,2);text(c,"家里有数",132,78,28,INK);text(c,"家庭工具箱",1050,76,18,MUTED);}
    private void drawHome(Canvas c){
        for(int i=0;i<6;i++){int x=74+(i%3)*384,y=258+(i/3)*182;box(c,x,y,x+362,y+160,20,PAPER);icon(c,i,x+26,y+22,INK);text(c,NAMES[i],x+26,y+111,26,INK);text(c,INTRO[i],x+26,y+143,18,MUTED);}
        if(tools.timerDone)text(c,"倒计时已完成",842,642,19,RED);else if(tools.remainingMs<tools.timerSeconds*1000L)text(c,homeTimerHint,74,642,19,MUTED);
    }
    private void drawTimer(Canvas c){
        box(c,74,258,778,534,22,PAPER);text(c,timerText,106,404,100,INK);
        text(c,tools.timerRunning?"正在计时":tools.timerDone?"时间到":"修改时长会从新时长开始",110,438,19,tools.timerDone?RED:MUTED);
        box(c,802,258,1206,534,22,SAGE);text(c,"常用时长",830,290,21,INK);
    }
    private void drawWatch(Canvas c){
        box(c,74,258,778,534,22,PAPER);textFit(c,watchText,110,414,620,tools.watchMs>=3600000?82:100,INK);
        text(c,tools.watchMs==FamilyTools.MAX_WATCH_MS?"已达到上限，请清零后重新开始":tools.watchRunning?"正在计时 · 单位：分、秒、十分之一秒":"已暂停 · 继续后接着累计",110,482,19,MUTED);
        box(c,802,258,1206,534,22,SAGE);text(c,"最近 8 次计圈（累计时间）",828,294,21,INK);
        if(lapLinesCount==0)text(c,"运行中选择“记一圈”",828,350,20,MUTED);
        else for(int i=0;i<lapLinesCount;i++)text(c,lapLines[lapLinesCount-1-i],828,330+i*25,18,INK);
    }
    private void drawScore(Canvas c){
        box(c,74,258,620,566,22,TEAM_GREEN);box(c,660,258,1206,566,22,GOLD);text(c,"青队",104,306,28,INK);text(c,"橙队",690,306,28,INK);
        textFit(c,scoreAText,112,454,264,132,INK);textFit(c,scoreBText,698,454,264,132,INK);
        int target=FamilyTools.TARGETS[tools.targetIndex];if(target>0&&(tools.scoreA>=target||tools.scoreB>=target)){String s=tools.scoreA==tools.scoreB?"双方同分，继续比赛":tools.scoreA>tools.scoreB?"青队达到目标，可继续记分":"橙队达到目标，可继续记分";text(c,s,708,246,18,GREEN);}
    }
    private void drawLot(Canvas c){
        box(c,74,258,480,534,22,GOLD);text(c,tools.lotCount==tools.lotSize?"本轮最后一位":"这一次，轮到",104,304,22,INK);textFit(c,lotText,142,444,184,124,INK);text(c,"号",350,444,28,INK);
        box(c,504,258,1206,534,22,PAPER);text(c,"本轮已抽 · 不会重复",534,304,26,INK);
        if(tools.lotCount==0)text(c,"还没有抽签记录",534,370,22,MUTED);
        else for(int i=0;i<tools.lotCount;i++)text(c,drawnLabels[i],534+(i%11)*58,335+(i/11)*19,18,MUTED);
        if(tools.lotCount==tools.lotSize)text(c,"全部抽完啦，开始新的一轮吧。",534,518,19,GREEN);
    }
    private void drawDice(Canvas c){
        box(c,74,258,1206,534,22,SAGE);
        int size=144,gap=40,start=(1280-tools.diceCount*size-(tools.diceCount-1)*gap)/2;
        for(int i=0;i<tools.diceCount;i++){int x=start+i*(size+gap);box(c,x,294,x+size,438,20,PAPER);int n=tools.dice[i];
            if(tools.diceRolls==0){text(c,"?",x+48,392,64,MUTED);continue;}
            if(n==1||n==3||n==5)pip(c,x+72,366);if(n>=2){pip(c,x+37,331);pip(c,x+107,401);}if(n>=4){pip(c,x+107,331);pip(c,x+37,401);}if(n==6){pip(c,x+37,366);pip(c,x+107,366);}
        }text(c,diceSummary,104,500,23,INK);
    }
    private void drawMeal(Canvas c){
        box(c,74,258,778,534,22,GOLD);text(c,"今晚，就吃这个",110,306,23,INK);textFit(c,tools.mealResult<0?"还没决定？交给我。":FamilyTools.MEALS[tools.mealResult],110,408,632,tools.mealResult<0?42:56,INK);text(c,tools.mealCount()>1?"多道候选时，不会连续选中同一道。":"只选了一道菜，结果就是它。",110,486,21,INK);
        box(c,802,258,1206,534,22,PAPER);text(c,"我的晚饭候选",830,306,24,INK);int n=0;for(int i=0;i<12&&n<4;i++)if((tools.mealMask&(1<<i))!=0){text(c,FamilyTools.MEALS[i],830,354+n*34,21,MUTED);n++;}if(tools.mealCount()>4)text(c,mealExtra,830,502,20,MUTED);
    }
    private void pip(Canvas c,float x,float y){paint.setStyle(Paint.Style.FILL);paint.setColor(INK);c.drawCircle(x,y,8,paint);}
    private void drawButton(Canvas c,int i,boolean home){
        if(home){if(i==focus)outline(c,left[i]-5,top[i]-5,right[i]+5,bottom[i]+5,24,GREEN,3);return;}
        boolean selected=i==focus,active=enabled[i];int bg=selected&&active?GREEN:PAPER;
        box(c,left[i],top[i],right[i],bottom[i],18,bg);
        if(selected&&active){outline(c,left[i]-4,top[i]-4,right[i]+4,bottom[i]+4,22,FOCUS_RING,7);outline(c,left[i]-4,top[i]-4,right[i]+4,bottom[i]+4,22,GREEN,2);}
        textCentered(c,labels[i],(left[i]+right[i])/2,(top[i]+bottom[i])/2+8,22,!active?AppPalette.TEXT_MUTED:selected?ON_ACCENT:INK);
        if(screen==MENU&&modal==0&&actions[i]>=100&&actions[i]<112){
            float x=left[i]+22,y=(top[i]+bottom[i])/2-9;int color=selected?ON_ACCENT:INK;outline(c,x,y,x+18,y+18,3,color,2);
            if((tools.mealMask&(1<<(actions[i]-100)))!=0){stroke(c,x+4,y+9,x+8,y+13,color,2);stroke(c,x+8,y+13,x+15,y+5,color,2);}
        }
        if(!active)stroke(c,left[i]+20,bottom[i]-8,right[i]-20,bottom[i]-8,LINE,2);
    }
    private void icon(Canvas c,int which,float x,float y,int color){
        if(which==0){stroke(c,x+5,y+2,x+39,y+2,color,3);stroke(c,x+5,y+42,x+39,y+42,color,3);stroke(c,x+9,y+3,x+35,y+41,color,3);stroke(c,x+35,y+3,x+9,y+41,color,3);}
        else if(which==1){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(3);paint.setColor(color);c.drawCircle(x+22,y+25,18,paint);stroke(c,x+17,y,x+27,y,color,3);stroke(c,x+22,y+13,x+22,y+26,color,3);stroke(c,x+22,y+26,x+31,y+26,color,3);}
        else if(which==2){outline(c,x,y+8,x+20,y+40,4,color,3);outline(c,x+25,y+8,x+45,y+40,4,color,3);stroke(c,x+10,y+3,x+10,y+14,color,3);stroke(c,x+35,y+3,x+35,y+14,color,3);}
        else if(which==3){outline(c,x+8,y+20,x+38,y+44,3,color,3);stroke(c,x+15,y+20,x+15,y+2,color,3);stroke(c,x+29,y+20,x+29,y,color,3);}
        else if(which==4){outline(c,x+1,y+1,x+43,y+43,8,color,3);for(int j=0;j<3;j++){paint.setColor(color);paint.setStyle(Paint.Style.FILL);c.drawCircle(x+11+j*11,y+11+j*11,3,paint);}}
        else {stroke(c,x,y+23,x+44,y+23,color,3);stroke(c,x+2,y+24,x+12,y+42,color,3);stroke(c,x+12,y+42,x+32,y+42,color,3);stroke(c,x+32,y+42,x+42,y+24,color,3);stroke(c,x+26,y+18,x+40,y,color,3);stroke(c,x+35,y+18,x+49,y,color,3);}
    }
    private void box(Canvas c,float l,float t,float r,float b,float radius,int color){paint.setStyle(Paint.Style.FILL);paint.setColor(color);rect.set(l,t,r,b);c.drawRoundRect(rect,radius,radius,paint);}
    private void outline(Canvas c,float l,float t,float r,float b,float radius,int color,float width){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(width);paint.setColor(color);rect.set(l,t,r,b);c.drawRoundRect(rect,radius,radius,paint);paint.setStyle(Paint.Style.FILL);}
    private void stroke(Canvas c,float x,float y,float a,float b,int color,float width){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(width);paint.setColor(color);c.drawLine(x,y,a,b,paint);paint.setStyle(Paint.Style.FILL);}
    private void text(Canvas c,String s,float x,float y,float size,int color){font.setTextAlign(Paint.Align.LEFT);font.setTextSize(size);font.setColor(color);c.drawText(s,x,y,font);}
    private void textCentered(Canvas c,String s,float x,float y,float size,int color){font.setTextAlign(Paint.Align.CENTER);font.setTextSize(size);font.setColor(color);c.drawText(s,x,y,font);font.setTextAlign(Paint.Align.LEFT);}
    private void textFit(Canvas c,String s,float x,float y,float maxWidth,float size,int color){font.setTextSize(size);while(font.measureText(s)>maxWidth&&size>14){size--;font.setTextSize(size);}text(c,s,x,y,size,color);}
    private int hit(float x,float y){for(int i=count-1;i>=0;i--)if(enabled[i]&&x>=left[i]&&x<=right[i]&&y>=top[i]&&y<=bottom[i])return i;return -1;}
    @Override public boolean onInput(InputEvent e){
        if(e==null)return false;
        if(e.action.startsWith("pointer.")){
            if(e.action.equals("pointer.cancel")){pointer=-1;return true;}
            if(paused||Float.isNaN(e.x)||Float.isNaN(e.y)||Float.isInfinite(e.x)||Float.isInfinite(e.y)){pointer=-1;return false;}
            if(e.action.equals("pointer.down")){pointer=hit(e.x,e.y);downX=e.x;downY=e.y;pointerScreen=screen;pointerModal=modal;pointerCancelled=false;return pointer>=0;}
            if(e.action.equals("pointer.move")){if(Math.abs(e.x-downX)>12||Math.abs(e.y-downY)>12)pointerCancelled=true;return pointer>=0;}
            if(e.action.equals("pointer.up")){int i=pointer;pointer=-1;if(i>=0&&!pointerCancelled&&Math.abs(e.x-downX)<=12&&Math.abs(e.y-downY)<=12&&screen==pointerScreen&&modal==pointerModal&&hit(e.x,e.y)==i&&qCount==0){enqueue(1000+i,e.timeMs);}return i>=0;}
            return false;
        }
        if(e.phase==InputEvent.DOWN&&e.repeat==0)return onKeyDown(e.action,e.timeMs);
        return e.phase==InputEvent.UP&&onKeyUp(e.action,e.timeMs);
    }
    private static int key(String action){return "move.up".equals(action)?0:"move.down".equals(action)?1:"move.left".equals(action)?2:"move.right".equals(action)?3:"confirm".equals(action)?4:"cancel".equals(action)?5:-1;}
    @Override public boolean onKeyDown(String action,long now){
        int k=key(action);if(k<0||paused)return false;pointer=-1;
        if(k==5&&screen==HOME&&modal==0&&qCount==0)return false;
        if(!held[k])enqueue(k+1,now);held[k]=true;return true;
    }
    @Override public boolean onKeyUp(String action,long now){int k=key(action);if(k<0)return false;held[k]=false;return true;}
    @Override public void releaseInputs(){qCount=qRead=0;pointer=-1;pointerCancelled=true;for(int i=0;i<held.length;i++)held[i]=false;}
    @Override public void pause(long now){releaseInputs();tools.suspend(now);persist();paused=true;dirty=true;}
    @Override public void resume(long now){releaseInputs();tools.rebase(now);paused=false;dirty=true;}
    @Override public void stop(){releaseInputs();tools.suspend(lastDraw);persist();paused=true;}
}
