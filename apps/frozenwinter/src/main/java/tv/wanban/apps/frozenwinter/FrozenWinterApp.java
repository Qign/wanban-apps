package tv.wanban.apps.frozenwinter;

import android.graphics.Canvas;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;

public final class FrozenWinterApp implements GameApp {
    static final int START=0,PLAY=1,HELP=2,MENU=1,CITY=2,BATTLE=3,TRANSFER=4,END_TURN=5,NEW_GAME=6,COMMAND=7,SETTLE=8;
    final GameEngine engine=new GameEngine();
    private final GameRenderer renderer;

    int screen=START,overlay,focus,scenarioFocus,helpReturn=START,target=-1;
    int modeFocus,orderMode=-1;
    float effectTime;
    private float aiTimer;
    private long lastFrame;
    private int seenRevision;
    private boolean paused;
    String feedback="";
    public FrozenWinterApp(AppContext ctx){renderer=new GameRenderer(ctx);}
    @Override public void start(long now){
        engine.reset();screen=START;overlay=0;focus=0;scenarioFocus=0;modeFocus=0;orderMode=-1;target=-1;paused=false;
        lastFrame=now;aiTimer=0;effectTime=0;feedback="";seenRevision=engine.actionRevision;
    }
    @Override public void draw(Canvas c,long now){
        float dt=Math.min(.05f,Math.max(0,(now-lastFrame)/1000f));lastFrame=now;
        if(!paused&&screen==PLAY&&overlay==0&&engine.phase==1){
            aiTimer+=dt;
            if(aiTimer>=.75f){aiTimer=0;if(!engine.aiStep())engine.endAiTurn();}
        }
        if(seenRevision!=engine.actionRevision){seenRevision=engine.actionRevision;effectTime=.9f;}
        if(!paused&&screen==PLAY&&overlay==0)effectTime=Math.max(0,effectTime-dt);
        renderer.draw(c,this);
    }
    @Override public boolean onKeyDown(String action,long now){
        if(paused)return true;
        boolean ok=InputActions.CONFIRM.equals(action),back=InputActions.CANCEL.equals(action),menu=InputActions.MENU.equals(action);
        int dx=InputActions.MOVE_LEFT.equals(action)?-1:InputActions.MOVE_RIGHT.equals(action)?1:0;
        int dy=InputActions.MOVE_UP.equals(action)?-1:InputActions.MOVE_DOWN.equals(action)?1:0;
        if(screen==HELP){if(ok||back||menu){screen=helpReturn;feedback="";}return true;}
        if(screen==START){
            if(back)return false;
            if(dx!=0)modeFocus=Math.floorMod(modeFocus+dx,2);
            if(dy>0)scenarioFocus=(scenarioFocus+1)%3;
            if(dy<0||menu){helpReturn=START;screen=HELP;}
            if(ok)newGame();return true;
        }
        if(overlay!=0){
            if(back||menu){overlay=0;feedback="";orderMode=-1;return true;}
            if(dx!=0||dy!=0){focus=Math.floorMod(focus+(dy!=0?dy:dx),optionCount());feedback="";}
            if(ok)activate();return true;
        }
        if(engine.phase==2){
            if(ok){screen=START;scenarioFocus=(engine.scenario+1)%3;engine.selected=-1;}
            else if(back)return false;
            return true;
        }
        if(menu){openMenu();return true;}
        if(back){if(engine.selected>=0){engine.selected=-1;orderMode=-1;feedback="";}else openMenu();return true;}
        if(dx!=0||dy!=0){
            int r=GameEngine.row(engine.cursor)+dy,col=GameEngine.col(engine.cursor)+dx;
            if(r>=0&&r<3&&col>=0&&col<4){engine.cursor=r*4+col;feedback="";}
            return true;
        }
        if(engine.phase!=0)return true;
        if(ok)confirmTown();return true;
    }
    private void newGame(){
        engine.reset(scenarioFocus,modeFocus==1);screen=PLAY;overlay=0;focus=0;orderMode=-1;aiTimer=0;feedback="";effectTime=0;
        seenRevision=engine.actionRevision;
    }
    private void openMenu(){overlay=MENU;focus=0;feedback="";}
    private int optionCount(){return overlay==MENU?5:overlay==COMMAND?4:overlay==CITY||overlay==BATTLE||overlay==TRANSFER?3:2;}
    private void confirmTown(){
        int cur=engine.cursor,from=engine.selected;
        if(from<0){
            if(engine.owner[cur]==0){engine.selected=cur;overlay=COMMAND;focus=0;feedback="";}
            else feedback="先按 OK 选择己方城镇";
            return;
        }
        if(cur==from){overlay=COMMAND;focus=0;feedback="";return;}
        if(orderMode==0&&engine.owner[cur]==0){feedback="进攻：请选择相连敌城；返回可取消";return;}
        if(orderMode==1&&engine.owner[cur]!=0){feedback="调兵：请选择相连己城；返回可取消";return;}
        if(!engine.linked(from,cur)){
            if(engine.owner[cur]==0){engine.selected=cur;feedback="已切换出发城";}
            else feedback="只能向连线相接的城镇行动";
            return;
        }
        target=cur;focus=0;feedback="";
        if(engine.owner[cur]==0){overlay=TRANSFER;}
        else{
            if(engine.sent(from)<1){feedback="至少2兵才能出征，再按原城可增援";return;}
            overlay=BATTLE;
        }
    }
    private void activate(){
        if(overlay==MENU){
            if(focus==0)overlay=0;
            else if(focus==1){if(engine.phase!=0){feedback="敌方行动中，可继续观察";return;}overlay=END_TURN;focus=0;}
            else if(focus==2){overlay=NEW_GAME;focus=0;}
            else if(focus==3){helpReturn=PLAY;screen=HELP;}
            else{if(!engine.canSettle()){feedback="常规模式完整十回合后可结算";return;}overlay=SETTLE;focus=0;}
        }else if(overlay==COMMAND){
            if(focus<2){orderMode=focus;overlay=0;feedback=focus==0?"进攻：方向键选相连敌城，OK 选择战术":"调兵：方向键选相连己城，OK 选择数量";}
            else if(focus==2){
                String reason=engine.buildBlock(engine.selected);
                if(!reason.isEmpty()){feedback=reason;return;}
                engine.buildTroop(engine.selected);overlay=0;orderMode=-1;feedback="补兵完成，再按 OK 继续下令";
            }else{overlay=END_TURN;focus=0;}
        }else if(overlay==CITY){
            if(focus==0){
                String reason=engine.buildBlock(engine.cursor);
                if(!reason.isEmpty()){feedback=reason;return;}
                engine.buildTroop(engine.cursor);overlay=0;feedback="增援完成，方向键选择目标";
            }else if(focus==1){engine.selected=engine.cursor;overlay=0;feedback="选择相邻己方城调兵，敌城则出征";}
            else{engine.selected=-1;overlay=0;feedback="";}
        }else if(overlay==BATTLE){
            String reason=engine.attackBlock(engine.selected,target,focus);
            if(!reason.isEmpty()){feedback=reason;return;}
            engine.attack(engine.selected,target,focus);overlay=0;orderMode=-1;feedback="";
        }else if(overlay==TRANSFER){
            int amount=engine.marchAmount(engine.selected,target,focus);
            String reason=engine.marchBlock(engine.selected,target,amount);
            if(!reason.isEmpty()){feedback=reason;return;}
            engine.march(engine.selected,target,amount);overlay=0;orderMode=-1;feedback="";
        }else if(overlay==SETTLE){
            if(focus==0){engine.settleRegular();overlay=0;}else openMenu();
        }else if(overlay==END_TURN){
            if(focus==0){engine.endPlayerTurn();overlay=0;aiTimer=0;feedback="";}else openMenu();
        }else if(overlay==NEW_GAME){
            if(focus==0){screen=START;overlay=0;scenarioFocus=engine.scenario;feedback="";}else openMenu();
        }
    }
    @Override public boolean onKeyUp(String action,long now){return false;}
    @Override public void pause(long now){paused=true;}
    @Override public void resume(long now){paused=false;lastFrame=now;aiTimer=0;}
    @Override public void stop(){paused=true;}
}
