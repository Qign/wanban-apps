package tv.wanban.apps.kitchenclash;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;
import tv.wanban.sdk.InputEvent;

/** Kitchen Clash 0.1.5: tiered arenas, changing respawn elevation and six challenges. */
public final class KitchenClashApp implements GameApp {
    private static final int INK=0xff233e3b, MUTED=0xff53645c, CREAM=0xffd5ccba;
    private static final int PAPER=0xffe5dccb, GREEN=0xff32685a, BLUE=0xff427c94;
    private static final int ORANGE=0xffd96d3f, GOLD=0xffe5af43, WOOD=0xff9a6849;
    private static final int[] FLAKE={0xfffffcf3,0xff8eac9b,0xffe5af43,0xffd96d3f};
    private static final String[] ANGLE=new String[81], POWER=new String[101];
    static {for(int i=0;i<ANGLE.length;i++)ANGLE[i]=i+"°";for(int i=0;i<POWER.length;i++)POWER[i]=i+"%";}
    final KitchenGame game=new KitchenGame();
    private final AppContext ctx;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG),text=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect=new RectF();
    private long lastFrame,lastKeyTime;
    private float accumulator;
    private int pendingAngle,pendingPower,pendingMove,pendingWeapon,pendingChallenge,pendingCommand,pendingMode=-1,pendingSelection=-1;
    private int repeatCount,blockedDirection=-1,inputPhase=-1,heldDirection=-1,touch=-1,tapCandidate=-1,seenRevision=-1,seenEvent;
    private float touchDownX,touchDownY;
    private boolean confirmHeld,menuHeld,audio,paused;
    private String scoreText="",ammoText="",bestText="",hp0="",hp1="",turnText="",resultText="",gainText="",endScore="";
    private int best;
    private String weaponTitle="",weaponDetail="",moveText="",levelText="",ratingText="";

    public KitchenClashApp(AppContext context){ctx=context;}
    @Override public void start(long now){
        game.reset();lastFrame=now;accumulator=0;paused=false;seenRevision=-1;seenEvent=0;
        best=ctx.bestScore();bestText="最高 "+best;releaseInputs();
        try{audio=ctx.canIUse("audio");}catch(NoSuchMethodError e){audio=false;}
    }
    @Override public void releaseInputs(){
        heldDirection=blockedDirection=-1;inputPhase=game.phase;repeatCount=0;confirmHeld=menuHeld=false;touch=tapCandidate=-1;
        pendingAngle=pendingPower=pendingMove=pendingWeapon=pendingChallenge=pendingCommand=0;pendingMode=pendingSelection=-1;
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
        syncPhase();
        int d=direction(action);
        if(d>=0){
            if(d==blockedDirection)return true;
            if(hostRepeat>=0)repeatCount=hostRepeat;
            else repeatCount=heldDirection==d&&now-lastKeyTime<250?repeatCount+1:0;
            heldDirection=d;lastKeyTime=now;
            if(game.phase==KitchenGame.SELECT){
                if(d<2)pendingSelection=d;
                else if(repeatCount==0)pendingChallenge+=d==2?-1:1;
                return true;
            }
            if(game.phase==KitchenGame.MOVE){
                if(d<2)pendingMove+=d==0?-16:16;
                else if(repeatCount==0)pendingWeapon+=d==2?-1:1;
                return true;
            }
            if(game.phase!=KitchenGame.AIM)return true;
            int step=repeatCount>=12?4:repeatCount>=4?2:1;
            if(d==0)pendingAngle-=step;
            if(d==1)pendingAngle+=step;
            if(d==2)pendingPower+=step*2;
            if(d==3)pendingPower-=step*2;
            return true;
        }
        if(InputActions.CONFIRM.equals(action)){
            if(!confirmHeld&&hostRepeat<=0){pendingCommand=1;confirmHeld=true;}return true;
        }
        if(InputActions.MENU.equals(action)){
            if(!menuHeld){if(game.phase==KitchenGame.END)pendingCommand=2;menuHeld=true;}return true;
        }
        return false;
    }
    private void syncPhase(){
        if(inputPhase!=game.phase){blockedDirection=heldDirection;inputPhase=game.phase;repeatCount=0;}
    }
    private int direction(String a){
        if(InputActions.MOVE_LEFT.equals(a))return 0;if(InputActions.MOVE_RIGHT.equals(a))return 1;
        if(InputActions.MOVE_UP.equals(a))return 2;if(InputActions.MOVE_DOWN.equals(a))return 3;return -1;
    }
    @Override public boolean onKeyUp(String action,long now){
        if(direction(action)>=0){if(blockedDirection==direction(action))blockedDirection=-1;heldDirection=-1;repeatCount=0;return true;}
        if(InputActions.CONFIRM.equals(action)){confirmHeld=false;return true;}
        if(InputActions.MENU.equals(action)){menuHeld=false;return true;}return false;
    }
    private int hitButton(float x,float y){
        if(game.phase==KitchenGame.SELECT){if(y>=330&&y<=490){if(x>=86&&x<=456)return 10;if(x>=478&&x<=848)return 11;}if(x>=86&&x<=848&&y>=531&&y<=604)return 12;}
        if(game.phase==KitchenGame.END){if(y>=466&&y<=526){if(x>=360&&x<=625)return 20;if(x>=650&&x<=915)return 21;}}
        if(game.phase==KitchenGame.MOVE&&y>=632&&y<=691){
            if(x>=54&&x<=155)return 40;if(x>=170&&x<=271)return 41;
            if(x>=305&&x<=655)return 42;if(x>=893&&x<=1218)return 43;
        }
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
                if(button==12)pendingChallenge++;
                if(button==40||button==41)pendingMove+=button==40?-16:16;
                if(button==42)pendingWeapon++;
                if(button==20||button==32||button==43)pendingCommand=1;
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
        if(pendingSelection>=0){game.selection=pendingSelection;pendingSelection=-1;game.revision++;}
        if(pendingChallenge!=0){game.chooseChallenge(pendingChallenge);pendingChallenge=0;}
        if(pendingMove!=0){game.move(pendingMove);pendingMove=0;}
        if(pendingWeapon!=0){int d=pendingWeapon>0?1:-1;for(int i=0;i<Math.min(3,Math.abs(pendingWeapon));i++)game.cycleWeapon(d);pendingWeapon=0;}
        if(pendingMode>=0){game.begin(pendingMode);pendingMode=-1;pendingCommand=0;}
        if(pendingAngle!=0||pendingPower!=0){game.adjust(pendingAngle,pendingPower);pendingAngle=pendingPower=0;}
        int command=pendingCommand;pendingCommand=0;
        if(command==2&&game.phase==KitchenGame.END)game.home();
        if(command==1){
            if(game.phase==KitchenGame.SELECT)game.begin(game.selection);
            else if(game.phase==KitchenGame.MOVE)game.lockPosition();
            else if(game.phase==KitchenGame.AIM)game.fire();
            else if(game.phase==KitchenGame.END)game.nextOrReplay();
        }
        syncPhase();
    }
    @Override public void draw(Canvas c,long now){
        float dt=Math.min(0.05f,Math.max(0,(now-lastFrame)/1000f));lastFrame=now;
        if(!paused){applyInput();accumulator+=dt;int steps=0;
            while(accumulator>=KitchenGame.DT&&steps<6){game.step(KitchenGame.DT);accumulator-=KitchenGame.DT;steps++;}
            if(steps==6)accumulator=0;
        }
        syncPhase();
        if(seenEvent!=game.eventSerial){
            seenEvent=game.eventSerial;
            if(audio)ctx.playAudio(game.eventKind==KitchenGame.FIRE_EVENT?"pan_throw.wav":game.eventKind==KitchenGame.HIT_EVENT?"plate_break.wav":game.eventKind==KitchenGame.END_EVENT?"round_end.wav":"pan_land.wav");
            if(game.eventKind==KitchenGame.END_EVENT&&game.mode==KitchenGame.SOLO){ctx.submitScore(game.score);if(game.score>best){best=game.score;bestText="最高 "+best;}}
        }
        refreshText();
        c.drawColor(CREAM);
        if(game.phase==KitchenGame.SELECT){home(c);return;}
        kitchen(c);
        if(game.mode==KitchenGame.SOLO){for(int i=0;i<KitchenGame.PLATES;i++)if(game.plateAlive[i])plate(c,game.targetX[i],game.targetY[i],i>=4);}
        if(game.phase==KitchenGame.AIM||game.phase==KitchenGame.MOVE)trajectory(c);
        if(game.phase==KitchenGame.MOVE){float left=Math.max(game.minPosition(),game.px[game.player]-game.moveLeft),right=Math.min(game.maxPosition(),game.px[game.player]+game.moveLeft),y=game.py[game.player]+17;line(c,left,y,right,y,5,GOLD);}
        for(int i=0;i<2;i++)if(game.alive[i]&&!game.fallen[i])chef(c,game.px[i],game.py[i],i==0?BLUE:ORANGE,i==game.player,1);
        if(game.phase==KitchenGame.FLY)utensil(c,game.shot.x,game.shot.y,game.shotAge*11,game.shotWeapon);
        if(game.phase==KitchenGame.RESPAWN){for(int i=0;i<2;i++)if((game.respawnMask&(1<<i))!=0){ring(c,game.px[i],game.py[i],44,4,GOLD);label(c,"换层重生 -25",game.px[i],game.py[i]-100,24,INK,Paint.Align.CENTER);}}
        impact(c);hud(c);
        if(game.phase==KitchenGame.END)ending(c);
    }
    private void refreshText(){
        if(seenRevision==game.revision)return;seenRevision=game.revision;
        scoreText="得分 "+game.score;ammoText="剩余 "+game.ammo+" / "+game.shotLimit+" 发";
        hp0="蓝方  "+(int)Math.ceil(game.hp[0]);hp1="橙方  "+(int)Math.ceil(game.hp[1]);
        turnText=game.mode==KitchenGame.SOLO?"已击碎 "+game.cleared+" / 6":"第 "+((game.turn+1)/2)+" / 12 轮 · "+(game.player==0?"蓝方":"橙方");
        resultText=game.mode==KitchenGame.SOLO?(game.winner==0?"漂亮收台！":"再换个打法？"):(game.winner<0?"平分秋色":game.winner==0?"蓝方厨师获胜！":"橙方厨师获胜！");
        gainText=game.lastGain>0?"+"+game.lastGain:"命中！";
        endScore=scoreText+"   ·   "+turnText;
        int weapon=game.weapons[game.player];
        weaponTitle=KitchenGame.WEAPONS[weapon]+(weapon==KitchenGame.PAN?" / 无限":" / 余 "+(weapon==KitchenGame.ROLLING?game.rollingLeft[game.player]:game.tomatoLeft[game.player]));
        weaponDetail=KitchenGame.WEAPON_HINTS[weapon];
        moveText="剩余走位 "+(int)game.moveLeft+" / 80";
        levelText=game.mode==KitchenGame.SOLO?KitchenGame.LEVELS[game.challenge]+" · "+KitchenGame.GOALS[game.challenge]:KitchenGame.ARENAS[game.arena]+" · 落台换层重生";
        ratingText=game.stars==3?"★★★ 三星收台":game.stars==2?"★★☆ 二星收台":game.stars==1?"★☆☆ 一星收台":game.message;
    }
    private void color(int color){p.setStyle(Paint.Style.FILL);p.setColor(color);}
    private void box(Canvas c,float x,float y,float w,float h,float r,int color){color(color);rect.set(x,y,x+w,y+h);c.drawRoundRect(rect,r,r,p);}
    private void circle(Canvas c,float x,float y,float r,int color){color(color);c.drawCircle(x,y,r,p);}
    private void line(Canvas c,float x,float y,float a,float b,float width,int color){color(color);p.setStrokeWidth(width);c.drawLine(x,y,a,b,p);}
    private void label(Canvas c,String s,float x,float y,float size,int col,Paint.Align align){text.setColor(col);text.setTextSize(size);text.setTextAlign(align);c.drawText(s,x,y,text);}
    private void oval(Canvas c,float x,float y,float w,float h,int col){color(col);rect.set(x,y,x+w,y+h);c.drawOval(rect,p);}
    private void ring(Canvas c,float x,float y,float r,float width,int col){color(col);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(width);c.drawCircle(x,y,r,p);p.setStyle(Paint.Style.FILL);}
    private void home(Canvas c){
        label(c,"玩伴小厨房  /  0.1.5",86,86,23,MUTED,Paint.Align.LEFT);
        label(c,"厨房大乱斗",86,184,66,INK,Paint.Align.LEFT);
        label(c,"瞄得准，锅才有脾气。",90,245,29,GREEN,Paint.Align.LEFT);
        label(c,"走位、选厨具，给对手来个出其不意。",90,285,24,MUTED,Paint.Align.LEFT);
        option(c,86,330,0,"餐盘挑战","六道短挑战 · 梯架、三响、窗口");
        option(c,478,330,1,"双人热座","四种错层场地 · 落台换层");
        box(c,86,531,762,73,18,0xffc5c6b3);
        label(c,game.selection==KitchenGame.SOLO?KitchenGame.LEVELS[game.challenge]:KitchenGame.ARENAS[game.arena],467,560,24,INK,Paint.Align.CENTER);
        label(c,"上下选关 / 点击换关 · 确认开始",467,590,20,MUTED,Paint.Align.CENTER);
        label(c,game.selection==KitchenGame.SOLO?KitchenGame.GOALS[game.challenge]:KitchenGame.ARENA_HINTS[game.arena],467,635,21,GREEN,Paint.Align.CENTER);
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
        box(c,32,125,1216,482,24,0xffb6b8a5);
        for(int i=0;i<12;i++)line(c,50+i*105,147,50+i*105,551,1,0xffa8ac99);
        for(int i=0;i<4;i++)line(c,50,160+i*106,1230,160+i*106,1,0xffa8ac99);
        box(c,530,153,220,14,3,0xffbdc5b5);box(c,580,127,120,26,4,0xffcbd1c1);
        line(c,130,171,390,171,5,0xff839181);line(c,171,171,171,205,4,INK);pan(c,171,231,1.57f,0.75f);
        line(c,251,171,251,207,4,INK);oval(c,236,207,30,39,WOOD);
        box(c,1132,202,46,58,8,ORANGE);line(c,1155,204,1141,168,5,GREEN);line(c,1155,199,1176,164,5,GREEN);
        if(game.mode==KitchenGame.SOLO){
            for(int i=0;i<2;i++){box(c,game.shelfX[i],game.shelfY[i],game.shelfW[i],13,4,WOOD);box(c,game.shelfX[i]+10,game.shelfY[i]+13,12,28,2,0xff927452);}
            counter(c,105,1075);
            for(int i=0;i<game.blockCount;i++){box(c,game.blockX[i],game.blockY[i],game.blockW[i],game.blockH[i],4,GREEN);line(c,game.blockX[i]+8,game.blockY[i]+7,game.blockX[i]+8,game.blockY[i]+game.blockH[i]-7,3,GOLD);}
        }else{
            for(int i=0;i<4;i++){float x=KitchenGame.ARENA_X[game.arena][i],y=KitchenGame.ARENA_Y[game.arena][i],w=KitchenGame.ARENA_W[game.arena][i];counter(c,x,y,w,i<2?BLUE:ORANGE);}
            label(c,"落台 -25 · 重生换层",640,600,19,MUTED,Paint.Align.CENTER);
        }
    }
    private void counter(Canvas c,float x,float w){
        counter(c,x,560,w,GREEN);
    }
    private void counter(Canvas c,float x,float y,float w,int col){
        box(c,x,y,w,19,5,WOOD);box(c,x+8,y+19,w-16,29,3,col);
        line(c,x+28,y+32,x+w-28,y+32,3,0xff91a58c);
        if(y<550){box(c,x+23,y+48,10,594-y-48,2,0xff7c806a);box(c,x+w-33,y+48,10,594-y-48,2,0xff7c806a);}
    }
    private void plate(Canvas c,float x,float y,boolean bonus){
        oval(c,x-28,y-30,56,60,0xffb5b09f);oval(c,x-27,y-34,54,60,0xfffff6e4);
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
    private void utensil(Canvas c,float x,float y,float angle,int weapon){
        if(weapon==KitchenGame.PAN){pan(c,x,y,angle,1);return;}
        if(weapon==KitchenGame.TOMATO){circle(c,x,y,17,ORANGE);line(c,x-8,y-16,x+6,y-11,5,GREEN);circle(c,x-5,y-5,4,GOLD);return;}
        float dx=(float)Math.cos(angle),dy=(float)Math.sin(angle);
        line(c,x-dx*31,y-dy*31,x+dx*31,y+dy*31,7,INK);
        line(c,x-dx*19,y-dy*19,x+dx*19,y+dy*19,17,WOOD);
    }
    private void trajectory(Canvas c){
        int who=game.player;
        if(game.hasLast[who]){
            float x=game.lastX[who],y=Math.min(602,game.lastY[who]);
            if(x>=45&&x<=1235&&y>=130){ring(c,x,y,12,2,MUTED);line(c,x-17,y,x+17,y,2,MUTED);line(c,x,y-17,x,y+17,2,MUTED);}
        }
        for(int i=0;i<game.pathCount;i+=2){float x=game.pathX[i],y=game.pathY[i];if(x>35&&x<1245&&y>130&&y<609)circle(c,x,y,game.phase==KitchenGame.MOVE?2:2.8f,game.phase==KitchenGame.MOVE?MUTED:GREEN);}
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
        box(c,286,22,225,71,15,PAPER);label(c,weaponTitle,398,53,24,GREEN,Paint.Align.CENTER);label(c,weaponDetail,398,80,18,MUTED,Paint.Align.CENTER);
        if(game.mode==KitchenGame.SOLO){label(c,scoreText,558,53,30,INK,Paint.Align.LEFT);label(c,bestText,559,86,20,MUTED,Paint.Align.LEFT);label(c,ammoText,1238,54,29,INK,Paint.Align.RIGHT);}
        else{label(c,hp0,553,62,28,BLUE,Paint.Align.LEFT);label(c,hp1,867,62,28,ORANGE,Paint.Align.LEFT);}
        label(c,turnText,1238,91,22,MUTED,Paint.Align.RIGHT);
        box(c,34,617,1212,80,18,PAPER);
        if(game.phase==KitchenGame.MOVE){
            box(c,54,632,101,51,10,GREEN);label(c,"左移",104,666,24,PAPER,Paint.Align.CENTER);
            box(c,170,632,101,51,10,GREEN);label(c,"右移",220,666,24,PAPER,Paint.Align.CENTER);
            box(c,305,632,350,51,10,GREEN);label(c,weaponTitle,480,666,24,PAPER,Paint.Align.CENTER);
            label(c,moveText,774,663,21,INK,Paint.Align.CENTER);
            box(c,893,632,325,51,12,ORANGE);label(c,"确定 开始瞄准",1055,666,25,PAPER,Paint.Align.CENTER);
        }else if(game.phase==KitchenGame.AIM){
            label(c,"角度",64,653,22,MUTED,Paint.Align.LEFT);label(c,ANGLE[Math.round(game.angles[game.player])],144,681,29,INK,Paint.Align.CENTER);
            sliderDraw(c,206,668,280,(game.angles[game.player]-12)/68,GREEN);
            label(c,"力度",518,653,22,MUTED,Paint.Align.LEFT);label(c,POWER[Math.round(game.powers[game.player])],549,681,29,INK,Paint.Align.CENTER);
            sliderDraw(c,592,668,280,(game.powers[game.player]-25)/75,ORANGE);
            box(c,965,632,160,51,12,ORANGE);label(c,"确定 投掷",1045,666,25,PAPER,Paint.Align.CENTER);
        }else{label(c,game.phase==KitchenGame.FLY?"好锅，正在路上！":game.message,640,665,28,INK,Paint.Align.CENTER);}
        if(game.phase==KitchenGame.MOVE)label(c,"① 左右走位 · 上下换厨具 · 确定锁定站位",640,119,21,INK,Paint.Align.CENTER);
        else if(game.phase==KitchenGame.AIM)label(c,"② 站位已锁定 · 左右角度 · 上下力度 · 确定投掷",640,119,21,INK,Paint.Align.CENTER);
        label(c,levelText,640,155,19,INK,Paint.Align.CENTER);
    }
    private void sliderDraw(Canvas c,float x,float y,float w,float ratio,int col){box(c,x,y-4,w,8,4,0xffb7b7a4);box(c,x,y-4,Math.max(8,w*ratio),8,4,col);circle(c,x+w*ratio,y,9,col);}
    private void ending(Canvas c){
        color(0xb3233e3b);c.drawRect(0,0,1280,720,p);box(c,302,168,676,394,25,CREAM);
        label(c,game.mode==KitchenGame.SOLO?"本局收台":"本局胜负",640,220,23,MUTED,Paint.Align.CENTER);
        label(c,resultText,640,288,44,INK,Paint.Align.CENTER);
        if(game.mode==KitchenGame.SOLO){label(c,endScore,640,350,30,ORANGE,Paint.Align.CENTER);label(c,ratingText,640,389,23,GREEN,Paint.Align.CENTER);}
        else label(c,game.message,640,357,27,GREEN,Paint.Align.CENTER);
        label(c,game.mode==KitchenGame.SOLO&&game.winner==0&&game.challenge<KitchenGame.LEVELS.length-1?"确认进入下一关 · 菜单选择玩法":"确认再来一局 · 菜单选择玩法",640,434,23,MUTED,Paint.Align.CENTER);
        box(c,360,466,265,60,13,GREEN);label(c,game.mode==KitchenGame.SOLO&&game.winner==0&&game.challenge<KitchenGame.LEVELS.length-1?"确认  下一关":"确认  再来一局",492,505,25,PAPER,Paint.Align.CENTER);
        box(c,650,466,265,60,13,0xffe5dfce);label(c,"菜单  选择玩法",782,505,25,INK,Paint.Align.CENTER);
    }
}
