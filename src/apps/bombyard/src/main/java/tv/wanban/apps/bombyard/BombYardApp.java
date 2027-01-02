package tv.wanban.apps.bombyard;

import android.graphics.Canvas;
import android.graphics.Paint;
import tv.wanban.sdk.*;

/** Official Wanban app. Controller slots are explicit session bindings, never persisted. */
public final class BombYardApp implements GameApp {
    public static final String ID="tv.wanban.bombyard";
    public static final int HOME=0,JOIN=1,GAME=2,RESULT=3;
    final AppContext ctx; final YardGame game=new YardGame(); final YardArt art=new YardArt();
    int screen=HOME,focus,selectedLevel,mode=1,resultFocus;
    final int[] unlocked={0,0},device={Integer.MIN_VALUE,Integer.MIN_VALUE},pendingDir={-1,-1};
    final boolean[] pendingBomb={false,false},confirmHeld={false,false};
    AppPlayers bindings; long lastFrame,lastPoll;boolean paused,touch,rejoining,loaded;int beforeJoin=GAME;
    int pointerTarget=-1;float downX,downY,dragX,dragY;boolean pointerHeld,dragged;
    String joinNote="两位玩家分别按确定加入，需要两个不同的控制器",resultDetail="";
    static final String[] HOME_NAMES={"单人闯关","双人合作"};
    static final String[] SFX={"place.wav","boom.wav","pickup.wav","hurt.wav","clear.wav","rescue.wav"};
    public BombYardApp(AppContext context){ctx=context;}
    static boolean available(AppContext c,String cap){try{return c.canIUse(cap);}catch(NoSuchMethodError|AbstractMethodError old){return false;}}
    @Override public void start(long now){
        releaseInputs();screen=HOME;focus=0;mode=1;selectedLevel=0;resultFocus=0;paused=false;touch=false;rejoining=false;lastFrame=now;lastPoll=now;device[0]=device[1]=Integer.MIN_VALUE;
        bindings=available(ctx,"players")?ctx.players():null;if(bindings!=null){bindings.unbind(1);bindings.unbind(2);}
        for(int i=0;i<2;i++){String raw=ctx.saveGet(i==0?"unlocked.solo.v1":"unlocked.coop.v1");unlocked[i]=parseLevel(raw);}
        if(loaded)art.stop();art.load(ctx);loaded=true;game.begin(0,1);
        if(available(ctx,"pause.menu"))ctx.setPauseActions(new PauseAction[]{new PauseAction("home","回游戏首页",true),new PauseAction("retry","重试当前小院",true)},2,new AppCallback<String>(){public void onResult(String id,String error){if(error!=null)return;if("home".equals(id)){home();}else if("retry".equals(id)){if(mode==2&&(device[0]==Integer.MIN_VALUE||device[1]==Integer.MIN_VALUE)){screen=JOIN;rejoining=false;}else beginStage();}}});
    }
    static int parseLevel(String s){try{return Math.max(0,Math.min(4,Integer.parseInt(s)));}catch(NumberFormatException ex){return 0;}}
    void home(){releaseInputs();screen=HOME;rejoining=false;if(bindings!=null){bindings.unbind(1);bindings.unbind(2);}device[0]=device[1]=Integer.MIN_VALUE;selectedLevel=Math.min(selectedLevel,unlocked[focus]);}
    void beginStage(){releaseInputs();game.begin(selectedLevel,mode);screen=GAME;rejoining=false;resultFocus=0;}
    boolean joinDevice(int id){
        if(id==Integer.MIN_VALUE){joinNote="未识别到独立控制器，请连接手柄或手机手柄";return false;}
        if(id==device[0]||id==device[1])return false;int slot=device[0]==Integer.MIN_VALUE?0:device[1]==Integer.MIN_VALUE?1:-1;if(slot<0)return false;
        if(bindings==null||!bindings.bind(slot+1,id)){joinNote="绑定失败，请确认两个控制器均在线，再按确定";return false;}
        device[slot]=id;releaseInputs();if(device[0]!=Integer.MIN_VALUE&&device[1]!=Integer.MIN_VALUE){if(rejoining){screen=beforeJoin;rejoining=false;}else beginStage();}return true;
    }
    int route(int id,int claimed){
        if(mode==1)return 0;if(id==device[0]&&id!=Integer.MIN_VALUE)return 0;if(id==device[1]&&id!=Integer.MIN_VALUE)return 1;
        // Do not trust a player slot without this app's matching session device.
        return -1;
    }
    @Override public boolean onInput(InputEvent event){
        if(event==null||paused)return false;if(event.action.startsWith("pointer."))return pointer(event);
        if(event.phase==InputEvent.DOWN){if(event.action.equals("confirm")&&screen==JOIN){if(event.repeat==0)joinDevice(event.deviceId);return true;}
            if(screen==HOME){if(event.deviceId!=Integer.MIN_VALUE)device[0]=event.deviceId;return key(0,event.action,true,event.repeat,event.deviceId);}
            int p=route(event.deviceId,event.player);return p>=0&&key(p,event.action,true,event.repeat,event.deviceId);}
        if(event.phase==InputEvent.UP){int p=screen==HOME?0:route(event.deviceId,event.player);return p>=0&&key(p,event.action,false,0,event.deviceId);}return false;
    }
    @Override public boolean onKeyDown(String action,long now){return !paused&&mode==1&&key(0,action,true,0,Integer.MIN_VALUE);}
    @Override public boolean onKeyUp(String action,long now){return !paused&&mode==1&&key(0,action,false,0,Integer.MIN_VALUE);}
    boolean key(int p,String action,boolean down,int repeat,int source){
        if("confirm".equals(action)){if(!down){confirmHeld[p]=false;return true;}if(confirmHeld[p]||repeat>0)return true;confirmHeld[p]=true;
            if(screen==HOME){mode=focus+1;if(mode==1){beginStage();}else{screen=JOIN;device[1]=Integer.MIN_VALUE;int first=device[0];device[0]=Integer.MIN_VALUE;if(bindings==null){joinNote="此宿主不支持多人绑定，请返回首页玩单人模式";}else if(first!=Integer.MIN_VALUE){joinDevice(first);}}}
            else if(screen==GAME)pendingBomb[p]=true;else if(screen==RESULT){if(resultFocus==1){home();}else if(game.state==YardGame.CLEAR&&selectedLevel<4){selectedLevel++;beginStage();}else if(game.state==YardGame.CLEAR){home();}else beginStage();}
            return true;}
        int dir=direction(action);if(dir<0)return false;if(!down)return true;
        if(screen==HOME){if(dir==2||dir==3){focus=1-focus;selectedLevel=Math.min(selectedLevel,unlocked[focus]);}else selectedLevel=Math.max(0,Math.min(unlocked[focus],selectedLevel+(dir==1?1:-1)));}
        else if(screen==GAME)pendingDir[p]=dir;else if(screen==RESULT)resultFocus=1-resultFocus;return true;
    }
    static int direction(String action){if("move.left".equals(action))return 0;if("move.right".equals(action))return 1;if("move.up".equals(action))return 2;if("move.down".equals(action))return 3;return -1;}
    void pollControllers(long now){if(bindings==null||mode!=2||screen!=GAME&&screen!=RESULT&&screen!=JOIN||now-lastPoll<750)return;lastPoll=now;
        AppController[] online=bindings.controllers();for(int p=0;p<2;p++){if(device[p]==Integer.MIN_VALUE)continue;boolean found=false;for(int i=0;i<online.length;i++)if(online[i].deviceId==device[p]&&online[i].player==p+1)found=true;
            if(!found){bindings.unbind(p+1);device[p]=Integer.MIN_VALUE;releaseInputs();if(screen!=JOIN){beforeJoin=screen;rejoining=true;screen=JOIN;}joinNote="控制器已断开：关卡已冻结，请缺席玩家按确定重新加入";}}
    }
    @Override public void draw(Canvas canvas,long now){
        int dt=(int)Math.max(0,Math.min(50,now-lastFrame));lastFrame=now;if(!paused){pollControllers(now);if(screen==GAME){for(int i=0;i<mode;i++){if(pendingDir[i]>=0)game.move(i,pendingDir[i]);if(pendingBomb[i])game.place(i);pendingDir[i]=-1;pendingBomb[i]=false;}game.step(dt);
            int events=game.sounds;game.sounds=0;for(int i=0;i<SFX.length;i++)if((events&(1<<i))!=0&&available(ctx,"audio"))ctx.playAudio(SFX[i]);
            if(game.state!=YardGame.PLAY){screen=RESULT;releaseInputs();resultFocus=0;resultDetail="清理小怪 "+game.kills+" / "+game.totalEnemies+"    本关得分 "+game.score;
                if(game.state==YardGame.CLEAR){int n=Math.min(4,selectedLevel+1);if(n>unlocked[mode-1]){unlocked[mode-1]=n;ctx.savePut(mode==1?"unlocked.solo.v1":"unlocked.coop.v1",Integer.toString(n));}ctx.submitScore(game.score);}}}}
        if(screen==HOME)drawHome(canvas);else{art.scene(canvas,game,touch);if(screen==JOIN)drawJoin(canvas);else if(screen==RESULT)drawResult(canvas);}
    }
    void drawHome(Canvas c){
        art.scene(c,game,false);art.box(c,0,0,1280,720,0xd9182c29,0);art.box(c,102,90,1076,542,0xff213c34,28);
        art.text(c,"玩伴原创 · 1—2 人闯关",166,146,20,YardArt.GOLD,false,Paint.Align.LEFT);art.text(c,"炸弹小院",160,226,62,YardArt.CREAM,true,Paint.Align.LEFT);
        art.text(c,"炸开小路，热闹一整个院子。",164,276,26,YardArt.MUTED,false,Paint.Align.LEFT);
        for(int i=0;i<2;i++){boolean selected=focus==i;art.box(c,164,318+i*88,410,72,selected?0xffd8b675:0xff345449,16);art.text(c,HOME_NAMES[i],195,363+i*88,29,selected?YardArt.BG:YardArt.CREAM,true,Paint.Align.LEFT);art.text(c,selected?"确定 开始":"",546,360+i*88,20,YardArt.BG,true,Paint.Align.RIGHT);}
        art.text(c,"左右选关",164,536,20,YardArt.MUTED,false,Paint.Align.LEFT);art.text(c,YardGame.TITLES[selectedLevel],298,536,23,YardArt.GOLD,true,Paint.Align.LEFT);
        art.text(c,"方向 移动 · 确定 放炸弹 · 返回 暂停",164,584,20,YardArt.MUTED,false,Paint.Align.LEFT);
        art.sprite(c,5,725,205,128);art.sprite(c,6,888,270,128);art.sprite(c,8,838,385,100);art.sprite(c,4,1010,392,78);art.sprite(c,7,665,402,90);
        art.text(c,"清怪 → 找钥匙 → 院门集合",864,545,23,YardArt.CREAM,true,Paint.Align.CENTER);art.text(c,"五座小院 · 单人与双人进度分别保存",864,583,19,YardArt.MUTED,false,Paint.Align.CENTER);
    }
    void drawJoin(Canvas c){art.box(c,0,0,1280,720,0xd9182c29,0);art.box(c,188,162,904,405,0xff213c34,24);art.text(c,rejoining?"等队友回来":"一起进小院",640,224,36,YardArt.CREAM,true,Paint.Align.CENTER);
        for(int p=0;p<2;p++){int x=380+p*520;art.sprite(c,5+p,x-40,258,80);art.text(c,p==0?"玩家一 P1":"玩家二 P2",x,376,25,p==0?0xffb9d8c5:0xfff1bf9a,true,Paint.Align.CENTER);art.text(c,device[p]==Integer.MIN_VALUE?"按确定加入":"已准备",x,420,24,YardArt.GOLD,true,Paint.Align.CENTER);}
        art.text(c,joinNote,640,484,21,YardArt.MUTED,false,Paint.Align.CENTER);art.box(c,470,505,340,42,0xff345449,10);art.text(c,"点此回首页 · 也可返回暂停",640,534,20,YardArt.CREAM,false,Paint.Align.CENTER);}
    void drawResult(Canvas c){art.box(c,0,0,1280,720,0xb8182c29,0);art.box(c,338,190,604,338,0xff213c34,24);boolean win=game.state==YardGame.CLEAR;art.text(c,win?(selectedLevel==4?"五座小院，全部清爽！":"小院清理完成"): "换条小路，再试一次",640,260,34,YardArt.CREAM,true,Paint.Align.CENTER);art.text(c,resultDetail,640,312,23,YardArt.GOLD,false,Paint.Align.CENTER);
        for(int i=0;i<2;i++){art.box(c,402,346+i*72,476,56,resultFocus==i?0xffd8b675:0xff345449,12);art.text(c,i==1?"回到首页":win?(selectedLevel==4?"返回小院首页":"前往下一座小院"): "重新挑战本关",640,383+i*72,24,resultFocus==i?YardArt.BG:YardArt.CREAM,true,Paint.Align.CENTER);}}
    int target(float x,float y){if(screen==HOME){if(x>=164&&x<=574&&y>=318&&y<=390)return 10;if(x>=164&&x<=574&&y>=406&&y<=478)return 11;if(y>=500&&y<=552&&x>=140&&x<=590)return x<340?12:13;}
        if(screen==JOIN&&x>=470&&x<=810&&y>=505&&y<=547)return 20;
        if(screen==RESULT&&x>=402&&x<=878){if(y>=346&&y<=402)return 30;if(y>=418&&y<=474)return 31;}
        if(screen==GAME&&y>=660&&y<=720){if(x>=108&&x<356){int d=(int)((x-108)/62);if(d<4)return d;}if(x>=1000&&x<=1172)return 4;}return -1;}
    boolean pointer(InputEvent e){if(screen==GAME&&mode==2)return false;if(Float.isNaN(e.x)||Float.isInfinite(e.x)||Float.isNaN(e.y)||Float.isInfinite(e.y))return false;
        if(e.action.equals("pointer.down")){if(e.x<0||e.x>1280||e.y<0||e.y>720)return false;touch=true;pointerHeld=true;dragged=false;downX=dragX=e.x;downY=dragY=e.y;pointerTarget=target(e.x,e.y);return true;}
        if(e.action.equals("pointer.move")&&pointerHeld){if(Math.abs(e.x-downX)>16||Math.abs(e.y-downY)>16)dragged=true;return true;}
        if(e.action.equals("pointer.up")){if(!pointerHeld)return false;pointerHeld=false;int hit=target(e.x,e.y),old=pointerTarget;pointerTarget=-1;
            if(dragged){if(screen==GAME&&downY>144&&downY<648&&downX>=108&&downX<=1172&&e.x>=108&&e.x<=1172&&e.y>=144&&e.y<=648){float dx=e.x-downX,dy=e.y-downY;pendingDir[0]=Math.abs(dx)>Math.abs(dy)?dx>0?1:0:dy>0?3:2;}return true;}
            if(hit!=old||hit<0)return true;if(hit<4)pendingDir[0]=hit;else if(hit==4)pendingBomb[0]=true;else if(hit==10||hit==11){focus=hit-10;selectedLevel=Math.min(selectedLevel,unlocked[focus]);confirmHeld[0]=false;key(0,"confirm",true,0,Integer.MIN_VALUE);confirmHeld[0]=false;}else if(hit==12||hit==13){selectedLevel=Math.max(0,Math.min(unlocked[focus],selectedLevel+(hit==13?1:-1)));}else if(hit==20)home();else if(hit==30||hit==31){resultFocus=hit-30;confirmHeld[0]=false;key(0,"confirm",true,0,Integer.MIN_VALUE);confirmHeld[0]=false;}return true;}return false;}
    @Override public void releaseInputs(){for(int i=0;i<2;i++){pendingDir[i]=-1;pendingBomb[i]=false;confirmHeld[i]=false;}pointerHeld=false;pointerTarget=-1;dragged=false;}
    @Override public void pause(long now){paused=true;releaseInputs();}
    @Override public void resume(long now){releaseInputs();lastFrame=now;paused=false;}
    @Override public void stop(){releaseInputs();if(bindings!=null){bindings.unbind(1);bindings.unbind(2);}bindings=null;if(loaded)art.stop();loaded=false;}
}
