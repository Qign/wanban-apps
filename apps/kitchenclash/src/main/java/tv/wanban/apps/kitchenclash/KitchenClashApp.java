package tv.wanban.apps.kitchenclash;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;
import tv.wanban.sdk.InputEvent;

/** Kitchen Clash 0.1.3: fixed kitchen, honest aiming, breakable plates and hot-seat duels. */
public final class KitchenClashApp implements GameApp {
    private static final int INK=0xff233e3b, MUTED=0xff71817a, CREAM=0xfff6f0e3;
    private static final int PAPER=0xfffffcf3, GREEN=0xff32685a, BLUE=0xff427c94;
    private static final int ORANGE=0xffd96d3f, GOLD=0xffe5af43, WOOD=0xffba8056;
    private static final int[] FLAKE={0xfffffcf3,0xff8eac9b,0xffe5af43,0xffd96d3f};
    private static final String[] ANGLE=new String[81], POWER=new String[101];
    static {for(int i=0;i<ANGLE.length;i++)ANGLE[i]=i+"°";for(int i=0;i<POWER.length;i++)POWER[i]=i+"%";}
    final KitchenGame game=new KitchenGame();
    private final AppContext ctx;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG),text=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect=new RectF();
    private long lastFrame,lastKeyTime;
    private float accumulator;
    private int pendingAngle,pendingPower,pendingCommand,pendingMode=-1,pendingSelection=-1;
    private int repeatCount,heldDirection=-1,touch=-1,tapCandidate=-1,seenRevision=-1,seenEvent;
    private float touchDownX,touchDownY;
    private boolean confirmHeld,menuHeld,audio,paused;
    private String scoreText="",ammoText="",bestText="",hp0="",hp1="",turnText="",resultText="",gainText="",endScore="";
    private int best;

    public KitchenClashApp(AppContext context){ctx=context;}
    @Override public void start(long now){
        game.reset();lastFrame=now;accumulator=0;paused=false;seenRevision=-1;seenEvent=0;
        best=ctx.bestScore();bestText="最高 "+best;releaseInputs();
        try{audio=ctx.canIUse("audio");}catch(NoSuchMethodError e){audio=false;}
    }
    @Override public void releaseInputs(){
        heldDirection=-1;repeatCount=0;confirmHeld=menuHeld=false;touch=tapCandidate=-1;
        pendingAngle=pendingPower=pendingCommand=0;pendingMode=pendingSelection=-1;
    }
    @Override public void pause(long now){paused=true;releaseInputs();accumulator=0;}
    @Override public void resume(long now){paused=false;releaseInputs();lastFrame=now;accumulator=0;}
    @Override public void stop(){paused=true;releaseInputs();}

    @Override public boolean onInput(InputEvent e){
        if(e==null)return false;
        if(e.action.startsWith("pointer."))return pointer(e);
        if(e.phase==InputEvent.DOWN)return key(e.action,e.timeMs,e.repeat);
        if(e.phase==InputEvent.UP)return onKeyUp(e.action,e.timeMs);
        return false;
    }
    @Override public boolean onKeyDown(String action,long now){return key(action,now,-1);}
    private boolean key(String action,long now,int hostRepeat){
        if(paused)return false;
        int d=direction(action);
        if(d>=0){
            if(game.phase==KitchenGame.SELECT){pendingSelection=(d==0||d==2)?0:1;return true;}
            if(game.phase!=KitchenGame.AIM)return true;
            if(hostRepeat>=0)repeatCount=hostRepeat;
            else repeatCount=heldDirection==d&&now-lastKeyTime<250?repeatCount+1:0;
            heldDirection=d;lastKeyTime=now;
            int step=repeatCount>=12?4:repeatCount>=4?2:1;
            if(d==0)pendingAngle-=step;
            if(d==1)pendingAngle+=step;
            if(d==2)pendingPower+=step*2;
            if(d==3)pendingPower-=step*2;
            return true;
        }
        if(InputActions.CONFIRM.equals(action)){
            if(!confirmHeld){pendingCommand=1;confirmHeld=true;}return true;
        }
        if(InputActions.MENU.equals(action)){
            if(!menuHeld){if(game.phase==KitchenGame.END)pendingCommand=2;menuHeld=true;}return true;
        }
        return false;
    }
    private int direction(String a){
        if(InputActions.MOVE_LEFT.equals(a))return 0;if(InputActions.MOVE_RIGHT.equals(a))return 1;
        if(InputActions.MOVE_UP.equals(a))return 2;if(InputActions.MOVE_DOWN.equals(a))return 3;return -1;
    }
    @Override public boolean onKeyUp(String action,long now){
        if(direction(action)>=0){heldDirection=-1;repeatCount=0;return true;}
        if(InputActions.CONFIRM.equals(action)){confirmHeld=false;return true;}
        if(InputActions.MENU.equals(action)){menuHeld=false;return true;}return false;
    }
    private int hitButton(float x,float y){
        if(game.phase==KitchenGame.SELECT){if(y>=330&&y<=490){if(x>=86&&x<=456)return 10;if(x>=478&&x<=848)return 11;}}
        if(game.phase==KitchenGame.END){if(y>=466&&y<=526){if(x>=360&&x<=625)return 20;if(x>=650&&x<=915)return 21;}}
        if(game.phase==KitchenGame.AIM){
            if(y>=634&&y<=705){if(x>=196&&x<=496)return 30;if(x>=582&&x<=882)return 31;if(x>=965&&x<=1125)return 32;}
        }
        return -1;
    }
    private boolean pointer(InputEvent e){
        if(paused||Float.isNaN(e.x)||Float.isInfinite(e.x)||Float.isNaN(e.y)||Float.isInfinite(e.y))return false;
        if(InputActions.POINTER_DOWN.equals(e.action)){
            if(e.x<0||e.x>1280||e.y<0||e.y>720)return false;
            touch=tapCandidate=hitButton(e.x,e.y);touchDownX=e.x;touchDownY=e.y;
            if(touch==30||touch==31)slider(e.x,touch);return touch>=0;
        }
        if(InputActions.POINTER_MOVE.equals(e.action)){
            if(touch==30||touch==31){slider(e.x,touch);return true;}
            if(Math.abs(e.x-touchDownX)>18||Math.abs(e.y-touchDownY)>18)tapCandidate=-1;
            return touch>=0;
        }
        if(InputActions.POINTER_UP.equals(e.action)){
            int button=touch;touch=-1;
            if(button==30||button==31){slider(e.x,button);tapCandidate=-1;return true;}
            if(button==tapCandidate&&button==hitButton(e.x,e.y)){
                if(button==10||button==11)pendingMode=button-10;
                if(button==20||button==32)pendingCommand=1;
                if(button==21)pendingCommand=2;
            }
            tapCandidate=-1;return button>=0;
        }
        return false;
    }
    private void slider(float x,int which){
        if(game.phase!=KitchenGame.AIM)return;
        float a=game.angles[game.player],w=game.powers[game.player];
        if(which==30)a=Math.round(12+68*Math.max(0,Math.min(1,(x-206)/280)));
        else w=Math.round(25+75*Math.max(0,Math.min(1,(x-592)/280)));
        game.setAim(a,w);
    }
    private void applyInput(){
        if(pendingSelection>=0){game.selection=pendingSelection;pendingSelection=-1;}
        if(pendingMode>=0){game.begin(pendingMode);pendingMode=-1;pendingCommand=0;}
        if(pendingAngle!=0||pendingPower!=0){game.adjust(pendingAngle,pendingPower);pendingAngle=pendingPower=0;}
        int command=pendingCommand;pendingCommand=0;
        if(command==2&&game.phase==KitchenGame.END)game.home();
        if(command==1){
            if(game.phase==KitchenGame.SELECT)game.begin(game.selection);
            else if(game.phase==KitchenGame.AIM)game.fire();
            else if(game.phase==KitchenGame.END)game.begin(game.mode);
        }
    }
    @Override public void draw(Canvas c,long now){
        float dt=Math.min(0.05f,Math.max(0,(now-lastFrame)/1000f));lastFrame=now;
        if(!paused){applyInput();accumulator+=dt;int steps=0;
            while(accumulator>=KitchenGame.DT&&steps<6){game.step(KitchenGame.DT);accumulator-=KitchenGame.DT;steps++;}
            if(steps==6)accumulator=0;
        }
        if(seenEvent!=game.eventSerial){
            seenEvent=game.eventSerial;
            if(audio)ctx.playAudio(game.eventKind==KitchenGame.FIRE_EVENT?"pan_throw.wav":game.eventKind==KitchenGame.HIT_EVENT?"plate_break.wav":game.eventKind==KitchenGame.END_EVENT?"round_end.wav":"pan_land.wav");
            if(game.eventKind==KitchenGame.END_EVENT&&game.mode==KitchenGame.SOLO){ctx.submitScore(game.score);if(game.score>best){best=game.score;bestText="最高 "+best;}}
        }
        refreshText();
        c.drawColor(CREAM);
        if(game.phase==KitchenGame.SELECT){home(c);return;}
        kitchen(c);
        if(game.mode==KitchenGame.SOLO){for(int i=0;i<KitchenGame.PLATES;i++)if(game.plateAlive[i])plate(c,KitchenGame.TARGET_X[i],KitchenGame.TARGET_Y[i],i>=4);}
        if(game.phase==KitchenGame.AIM)trajectory(c);
        for(int i=0;i<2;i++)if(game.alive[i])chef(c,game.px[i],game.py[i],i==0?BLUE:ORANGE,i==game.player,1);
        if(game.phase==KitchenGame.FLY)pan(c,game.shot.x,game.shot.y,game.shotAge*11,1);
        impact(c);hud(c);
        if(game.phase==KitchenGame.END)ending(c);
    }
    private void refreshText(){
        if(seenRevision==game.revision)return;seenRevision=game.revision;
        scoreText="得分 "+game.score;ammoText="剩余 "+game.ammo+" / 8 发";
        hp0="蓝方  "+(int)game.hp[0];hp1="橙方  "+(int)game.hp[1];
        turnText=game.mode==KitchenGame.SOLO?"已击碎 "+game.cleared+" / 6":"第 "+game.turn+" 回合 · "+(game.player==0?"蓝方出手":"橙方出手");
        resultText=game.mode==KitchenGame.SOLO?(game.cleared==6?"完美收台！":"这局锅感如何？"):(game.winner<0?"平分秋色":game.winner==0?"蓝方厨师获胜！":"橙方厨师获胜！");
        gainText=game.lastGain>0?"+"+game.lastGain:"命中！";
        endScore=scoreText+"   ·   "+turnText;
    }
    private void color(int color){p.setStyle(Paint.Style.FILL);p.setColor(color);}
    private void box(Canvas c,float x,float y,float w,float h,float r,int color){color(color);rect.set(x,y,x+w,y+h);c.drawRoundRect(rect,r,r,p);}
    private void circle(Canvas c,float x,float y,float r,int color){color(color);c.drawCircle(x,y,r,p);}
    private void line(Canvas c,float x,float y,float a,float b,float width,int color){color(color);p.setStrokeWidth(width);c.drawLine(x,y,a,b,p);}
    private void label(Canvas c,String s,float x,float y,float size,int col,Paint.Align align){text.setColor(col);text.setTextSize(size);text.setTextAlign(align);c.drawText(s,x,y,text);}
    private void oval(Canvas c,float x,float y,float w,float h,int col){color(col);rect.set(x,y,x+w,y+h);c.drawOval(rect,p);}
    private void ring(Canvas c,float x,float y,float r,float width,int col){color(col);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(width);c.drawCircle(x,y,r,p);p.setStyle(Paint.Style.FILL);}
    private void home(Canvas c){
        label(c,"玩伴小厨房  /  0.1.3",86,86,23,MUTED,Paint.Align.LEFT);
        label(c,"厨房大乱斗",86,184,66,INK,Paint.Align.LEFT);
        label(c,"瞄得准，锅才有脾气。",90,245,29,GREEN,Paint.Align.LEFT);
        label(c,"调好角度和力度，甩出你的平底锅。",90,285,24,MUTED,Paint.Align.LEFT);
        option(c,86,330,0,"餐盘挑战","8 发清空 6 盘 · 找到你的锅感");
        option(c,478,330,1,"双人热座","轮流炮击 · 守住料理台");
        box(c,86,531,762,73,18,0xffe9e4d6);
        label(c,"左右调角度  /  上下调力度  /  确认出手",467,576,25,INK,Paint.Align.CENTER);
        label(c,"左右选择 · 确认开始     返回：暂停与回大厅",86,673,23,MUTED,Paint.Align.LEFT);
        box(c,932,508,235,25,7,WOOD);box(c,955,533,20,70,4,INK);box(c,1125,533,20,70,4,INK);
        chef(c,1045,465,BLUE,true,1.7f);pan(c,1090,302,-0.6f,2.2f);
        circle(c,963,290,8,GOLD);circle(c,1188,370,5,ORANGE);
    }
    private void option(Canvas c,float x,float y,int index,String title,String sub){
        boolean active=game.selection==index;
        box(c,x,y,370,160,20,active?GREEN:PAPER);
        label(c,index==0?"01 / 单人":"02 / 本地双人",x+24,y+36,20,active?0xffcadbd0:MUTED,Paint.Align.LEFT);
        label(c,title,x+24,y+86,34,active?PAPER:INK,Paint.Align.LEFT);
        label(c,sub,x+24,y+129,20,active?PAPER:MUTED,Paint.Align.LEFT);
    }
    private void kitchen(Canvas c){
        box(c,32,125,1216,482,24,0xffe9e4d5);
        for(int i=0;i<12;i++)line(c,50+i*105,147,50+i*105,551,1,0xffdcd9cb);
        for(int i=0;i<4;i++)line(c,50,160+i*106,1230,160+i*106,1,0xffdcd9cb);
        box(c,530,153,220,14,3,0xffbdc5b5);box(c,580,127,120,26,4,0xffcbd1c1);
        line(c,130,171,390,171,5,0xff839181);line(c,171,171,171,205,4,INK);pan(c,171,231,1.57f,0.75f);
        line(c,251,171,251,207,4,INK);oval(c,236,207,30,39,WOOD);
        box(c,1132,202,46,58,8,ORANGE);line(c,1155,204,1141,168,5,GREEN);line(c,1155,199,1176,164,5,GREEN);
        if(game.mode==KitchenGame.SOLO){
            for(int i=0;i<2;i++){box(c,KitchenGame.SHELF_X[i],KitchenGame.SHELF_Y[i],KitchenGame.SHELF_W[i],13,4,WOOD);box(c,KitchenGame.SHELF_X[i]+10,KitchenGame.SHELF_Y[i]+13,12,28,2,0xff927452);}
            counter(c,105,1075);
        }else{counter(c,105,490);counter(c,685,495);label(c,"小心落台",640,600,19,MUTED,Paint.Align.CENTER);}
    }
    private void counter(Canvas c,float x,float w){
        box(c,x,560,w,19,5,WOOD);box(c,x+8,579,w-16,29,3,GREEN);
        line(c,x+28,592,x+w-28,592,3,0xff61907a);
    }
    private void plate(Canvas c,float x,float y,boolean bonus){
        oval(c,x-28,y-30,56,60,0xffd9d6c6);oval(c,x-27,y-34,54,60,PAPER);
        ring(c,x,y-4,20,3,bonus?GOLD:BLUE);circle(c,x,y-4,3,bonus?GOLD:BLUE);
    }
    private void chef(Canvas c,float x,float y,int coat,boolean current,float s){
        oval(c,x-27*s,y+21*s,54*s,10*s,0x22000000);
        box(c,x-20*s,y-3*s,40*s,29*s,10*s,coat);
        box(c,x-10*s,y-1*s,20*s,27*s,5*s,PAPER);
        line(c,x-12*s,y+26*s,x-17*s,y+28*s,7*s,INK);line(c,x+12*s,y+26*s,x+17*s,y+28*s,7*s,INK);
        circle(c,x,y-20*s,19*s,0xffedbc8d);circle(c,x-6*s,y-21*s,2*s,INK);circle(c,x+6*s,y-21*s,2*s,INK);
        line(c,x-4*s,y-12*s,x+4*s,y-12*s,2*s,INK);
        circle(c,x-14*s,y-43*s,12*s,PAPER);circle(c,x,y-49*s,15*s,PAPER);circle(c,x+14*s,y-43*s,12*s,PAPER);
        box(c,x-20*s,y-42*s,40*s,13*s,3*s,PAPER);
        if(current){circle(c,x,y-79*s,5*s,ORANGE);}
    }
    private void pan(Canvas c,float x,float y,float angle,float s){
        float dx=(float)Math.cos(angle),dy=(float)Math.sin(angle);
        line(c,x+dx*12*s,y+dy*12*s,x+dx*39*s,y+dy*39*s,7*s,WOOD);
        circle(c,x,y,18*s,INK);ring(c,x,y,13*s,2*s,0xff82958d);circle(c,x-4*s,y-4*s,3*s,0xffb4c1b7);
    }
    private void trajectory(Canvas c){
        int who=game.player;
        if(game.hasLast[who]){
            float x=game.lastX[who],y=Math.min(602,game.lastY[who]);
            if(x>=45&&x<=1235&&y>=130){ring(c,x,y,12,2,MUTED);line(c,x-17,y,x+17,y,2,MUTED);line(c,x,y-17,x,y+17,2,MUTED);}
        }
        for(int i=0;i<game.pathCount;i+=2){float x=game.pathX[i],y=game.pathY[i];if(x>35&&x<1245&&y>130&&y<609)circle(c,x,y,2.5f,0xff7a9784);}
        float x=game.preview.x,y=game.preview.y;
        if(x>=40&&x<=1240&&y>=130&&y<=609){ring(c,x,y,15,3,ORANGE);circle(c,x,y,4,ORANGE);}
    }
    private void impact(Canvas c){
        float age=game.impactAge;if(age>0.9f)return;
        float x=game.impactX,y=game.impactY;
        if(x<0||x>1280||y<110||y>640)return;
        if(age<0.3f)ring(c,x,y,15+age*150,4,game.successful?GOLD:WOOD);
        int n=game.successful?18:8;
        for(int i=0;i<n;i++){
            float angle=i*2.39996f,speed=70+(i%5)*27;
            float fx=x+(float)Math.cos(angle)*speed*age,fy=y+(float)Math.sin(angle)*speed*age+110*age*age;
            if(fy<617)box(c,fx,fy,7*(1-age*0.6f),5,1,FLAKE[i%4]);
        }
        if(game.successful)label(c,game.mode==KitchenGame.SOLO?gainText:"命中击退！",Math.max(110,Math.min(1170,x)),Math.max(160,y-50-age*45),30,ORANGE,Paint.Align.CENTER);
    }
    private void hud(Canvas c){
        label(c,"厨房大乱斗",38,53,31,INK,Paint.Align.LEFT);
        label(c,game.mode==KitchenGame.SOLO?"餐盘挑战":"双人热座",40,89,21,MUTED,Paint.Align.LEFT);
        box(c,286,30,225,60,15,PAPER);label(c,"平底锅  /  无风",398,69,24,GREEN,Paint.Align.CENTER);
        if(game.mode==KitchenGame.SOLO){label(c,scoreText,558,53,30,INK,Paint.Align.LEFT);label(c,bestText,559,86,20,MUTED,Paint.Align.LEFT);label(c,ammoText,1238,54,29,INK,Paint.Align.RIGHT);}
        else{label(c,hp0,553,62,28,BLUE,Paint.Align.LEFT);label(c,hp1,867,62,28,ORANGE,Paint.Align.LEFT);}
        label(c,turnText,1238,91,22,MUTED,Paint.Align.RIGHT);
        box(c,34,617,1212,80,18,PAPER);
        if(game.phase==KitchenGame.AIM){
            label(c,"角度",64,653,22,MUTED,Paint.Align.LEFT);label(c,ANGLE[Math.round(game.angles[game.player])],144,681,29,INK,Paint.Align.CENTER);
            sliderDraw(c,206,668,280,(game.angles[game.player]-12)/68,GREEN);
            label(c,"力度",518,653,22,MUTED,Paint.Align.LEFT);label(c,POWER[Math.round(game.powers[game.player])],549,681,29,INK,Paint.Align.CENTER);
            sliderDraw(c,592,668,280,(game.powers[game.player]-25)/75,ORANGE);
            box(c,965,632,160,51,12,ORANGE);label(c,"确认 出手",1045,666,25,PAPER,Paint.Align.CENTER);
        }else{label(c,game.phase==KitchenGame.FLY?"好锅，正在路上！":game.message,640,665,28,INK,Paint.Align.CENTER);}
        if(game.phase==KitchenGame.AIM)label(c,"左右调角度 · 上下调力度 · 长按加速 · 灰十字是上一发落点",640,119,21,MUTED,Paint.Align.CENTER);
    }
    private void sliderDraw(Canvas c,float x,float y,float w,float ratio,int col){box(c,x,y-4,w,8,4,0xffdeded0);box(c,x,y-4,Math.max(8,w*ratio),8,4,col);circle(c,x+w*ratio,y,9,col);}
    private void ending(Canvas c){
        color(0xb3233e3b);c.drawRect(0,0,1280,720,p);box(c,302,168,676,394,25,CREAM);
        label(c,game.mode==KitchenGame.SOLO?"本局收台":"本局胜负",640,220,23,MUTED,Paint.Align.CENTER);
        label(c,resultText,640,288,44,INK,Paint.Align.CENTER);
        if(game.mode==KitchenGame.SOLO){label(c,endScore,640,350,30,ORANGE,Paint.Align.CENTER);label(c,bestText,640,389,23,MUTED,Paint.Align.CENTER);}
        else label(c,game.message,640,357,27,GREEN,Paint.Align.CENTER);
        label(c,"确认再来一局 · 菜单切换玩法",640,434,23,MUTED,Paint.Align.CENTER);
        box(c,360,466,265,60,13,GREEN);label(c,"确认  再来一局",492,505,25,PAPER,Paint.Align.CENTER);
        box(c,650,466,265,60,13,0xffe5dfce);label(c,"菜单  选择玩法",782,505,25,INK,Paint.Align.CENTER);
    }
}
