package tv.wanban.apps.frozenwinter;

import android.graphics.Canvas;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;

public final class FrozenWinterApp implements GameApp {
    static final int START=0,PLAY=1;
    static final String HELP="左右切换速战与常规，下键换开局，OK 出征。\n\n"
            +"方向键选城，OK 锁定己城。原地再按 OK 花 3 军资补至多 2 兵，每城每回合一次。指向邻城即可调兵或进攻，左右换目标，上下换方案，OK 执行。返回取消选择，再按返回打开暂停。菜单键或地图底行再按下结束回合。敌军行动时 OK 快进。\n\n"
            +"出征留 1 兵，战力必须高于守军。稳进按兵力，强攻战力 +2，攻下后多损 1 兵，至少留 1 兵。关隘防守 +2，迂回多花 1 军粮绕过关防。感叹号表示当前敌兵可攻下该城。\n\n"
            +"每城产 1 军资，军营另产 1 军资并补 1 兵。军粮每轮基础 1，粮仓各加 1。后方自动向前线调兵。平时两次进攻耗粮 1、2，偶数回合冰道开放，三次进攻耗粮 0、1、1。\n\n"
            +"占 8 城获胜。速战十回合比城数，再比兵力。常规占 7 城触发敌军联合，完整十回合后可在暂停面板结算。";
    final GameEngine engine=new GameEngine();
    private final GameRenderer renderer;
    private final AppContext ctx;
    private BattlePlatform platform;
    int screen,focus,scenarioFocus,modeFocus,speed;
    int gain,gainTown;
    float gainTime,effectTime;
    private long lastFrame,aiMillis;
    boolean paused,endPrompt;
    String feedback="";

    public FrozenWinterApp(AppContext ctx){this.ctx=ctx;renderer=new GameRenderer(ctx);}
    @Override public void start(long now){
        engine.reset();screen=START;scenarioFocus=modeFocus=speed=0;paused=false;
        platform=null;aiMillis=0;lastFrame=now;clearSelection();gainTime=effectTime=0;
        try{
            if(ctx!=null&&ctx.canIUse("ui"))platform=new BattlePlatform(ctx,this);
        }catch(NoSuchMethodError ignored){platform=null;}
        refresh();
    }
    void refresh(){if(platform!=null)platform.refresh();}
    private void clearSelection(){
        engine.selected=-1;feedback="";focus=0;endPrompt=false;
    }
    void home(){
        clearSelection();screen=START;refresh();
    }
    private void newGame(){
        engine.reset(scenarioFocus,modeFocus==1);screen=PLAY;clearSelection();
        gainTime=effectTime=0;refresh();
    }
    @Override public void draw(Canvas c,long now){
        long elapsed=Math.max(0,now-lastFrame);lastFrame=now;
        if(!paused&&screen==PLAY){
            gainTime=Math.max(0,gainTime-elapsed/1000f);
            effectTime=Math.max(0,effectTime-elapsed/1000f);
            if(engine.phase==1){
                aiMillis+=elapsed;
                int step=speed==0?375:180;
                while(engine.phase==1&&aiMillis>=step){aiMillis-=step;advance();}
            }
        }
        renderer.draw(c,this);
    }
    private void advance(){
        int before=engine.actionRevision;
        boolean more=engine.aiStep();
        if(before!=engine.actionRevision)effectTime=.35f;
        if(!more){
            engine.endAiTurn();
            if(engine.owner[engine.cursor]!=0){
                for(int i=0;i<12;i++)if(engine.owner[i]==0){engine.cursor=i;break;}
            }
            refresh();
        }
    }
    private void requestEnd(){
        if(platform!=null){platform.confirmEnd();return;}
        if(endPrompt)endTurn();
        else endFallback();
    }
    void endFallback(){endPrompt=true;feedback="OK 确认结束本回合    返回 取消";}
    void endTurn(){
        if(screen!=PLAY||engine.phase!=0)return;
        clearSelection();engine.endPlayerTurn();aiMillis=0;refresh();
    }
    boolean preview(){return engine.selected>=0&&engine.cursor!=engine.selected;}
    private void previewAt(int town){
        engine.cursor=town;feedback="";
        focus=engine.owner[town]==0?1:Math.max(0,engine.recommended(engine.selected,town));
    }
    private void navigate(int dx,int dy){
        GameEngine g=engine;
        feedback="";
        if(preview()){
            if(dy!=0){
                do{focus=(focus+dy+3)%3;}
                while(g.owner[g.cursor]==0&&!g.distinctMarch(g.selected,g.cursor,focus));
            }
            else for(int k=1;k<=12;k++){
                int next=(g.cursor+12+dx*k)%12;
                if(g.linked(g.selected,next)){previewAt(next);break;}
            }
            return;
        }
        int r=GameEngine.row(g.cursor)+dy,col=GameEngine.col(g.cursor)+dx;
        if(r==3&&g.selected<0){requestEnd();return;}
        if(r<0||r>=3||col<0||col>=4)return;
        if(g.selected<0)g.cursor=r*4+col;
        else previewAt(r*4+col);
    }
    private void confirm(){
        GameEngine g=engine;
        int from=g.selected,to=g.cursor;
        if(from<0){
            if(g.owner[to]==0){g.selected=to;feedback="";effectTime=gainTime=0;}
            else feedback="先选中相邻的我军据点";
            return;
        }
        if(from==to){
            feedback=g.buildBlock(from);
            if(!feedback.isEmpty())return;
            gainTown=from;gain=g.troops[from];g.buildTroop(from);
            gain=g.troops[from]-gain;gainTime=.85f;
        }else if(g.owner[to]==0){
            int amount=g.marchAmount(from,to,focus);
            feedback=g.marchBlock(from,to,amount);
            if(!feedback.isEmpty())return;
            g.march(from,to,amount);effectTime=.35f;
        }else{
            feedback=g.attackBlock(from,to,focus);
            if(!feedback.isEmpty())return;
            if(!g.attack(from,to,focus))g.cursor=from;
            effectTime=.35f;
        }
        clearSelection();feedback=g.reports[0];
        if(g.phase==2)refresh();
        else if(!g.hasOrders())requestEnd();
    }
    @Override public boolean onKeyDown(String action,long now){
        if(paused)return true;
        boolean ok=InputActions.CONFIRM.equals(action),menu=InputActions.MENU.equals(action);
        if(InputActions.CANCEL.equals(action)){
            if(endPrompt){endPrompt=false;feedback="";return true;}
            if(engine.selected<0)return false; // Host owns pause on all root screens.
            engine.cursor=engine.selected;clearSelection();return true;
        }
        int dx=InputActions.MOVE_LEFT.equals(action)?-1:InputActions.MOVE_RIGHT.equals(action)?1:0;
        int dy=InputActions.MOVE_UP.equals(action)?-1:InputActions.MOVE_DOWN.equals(action)?1:0;
        if(screen==START){
            if(dx!=0)modeFocus=1-modeFocus;
            if(dy>0)scenarioFocus=(scenarioFocus+1)%3;
            if((dy<0||menu)&&platform!=null)platform.help();
            if(ok)newGame();
        }else if(engine.phase==2){
            if(ok)home();
        }else if(engine.phase==1){
            if(ok){while(engine.phase==1)advance();effectTime=0;}
        }else if(endPrompt){
            if(ok)endTurn();
        }else if(menu)requestEnd();
        else if(dx!=0||dy!=0)navigate(dx,dy);
        else if(ok)confirm();
        return true;
    }
    @Override public boolean onKeyUp(String action,long now){return false;}
    @Override public void pause(long now){paused=true;}
    @Override public void resume(long now){paused=false;lastFrame=now;}
    @Override public void stop(){paused=true;platform=null;}
}
