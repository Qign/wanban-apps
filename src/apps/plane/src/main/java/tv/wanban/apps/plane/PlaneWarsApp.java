package tv.wanban.apps.plane;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import java.util.HashSet;
import java.util.Set;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputActions;

/** SDK v1 entry. The host owns the final return-to-hall action. */
public final class PlaneWarsApp implements GameApp {
    static final int HOME=0, PLAY=1, PAUSED=2, COUNTDOWN=3, RESULT=4, REPLACE=5, SAVED=6;
    final AppContext ctx;
    PlaneWarsGame game;
    int screen=HOME, selected;
    private int replacementOrigin=HOME;
    private boolean suspended;
    private long resumeAt;
    private final Set<String> held=new HashSet<>();
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private String message="";
    public PlaneWarsApp(AppContext ctx) { this.ctx=ctx;game=PlaneWarsGame.load(ctx); }
    @Override public void start(long now) { releaseInputs();screen=HOME;selected=0;suspended=false;game.resetWallClock(now); }
    @Override public void draw(Canvas c,long now) {
        if(!suspended && screen==COUNTDOWN && now>=resumeAt) {screen=PLAY;releaseInputs();game.resetWallClock(now);}
        game.draw(c,now,screen==PLAY&&!suspended);
        if(game.isOver() && screen==PLAY){screen=RESULT;selected=0;releaseInputs();}
        if(screen!=PLAY)drawPanel(c,now);
    }
    @Override public boolean onKeyDown(String action,long now) {
        if(suspended)return true;
        if(!held.add(action))return true;
        boolean cancel=InputActions.CANCEL.equals(action),confirm=InputActions.CONFIRM.equals(action);
        if(screen==COUNTDOWN) {if(cancel){screen=PAUSED;selected=0;releaseInputs();}return true;}
        if(screen==PLAY) {
            if(cancel||InputActions.MENU.equals(action)){pauseMenu();return true;}
            if(confirm){game.bomb();return true;}
            movement();return InputActions.isMove(action);
        }
        if(screen==SAVED) {
            if(cancel) {held.remove(action);return false;}
            if(confirm) {screen=HOME;selected=0;message="";}
            return true;
        }
        if(cancel) {
            if(screen==PAUSED)countdown(now);
            else if(screen==REPLACE){screen=replacementOrigin;selected=0;}
            else {held.remove(action);return false;}
            return true;
        }
        int options=screen==HOME?(game.active?2:1):screen==PAUSED?3:screen==REPLACE?2:1;
        if(InputActions.MOVE_UP.equals(action)||InputActions.MOVE_LEFT.equals(action))selected=(selected+options-1)%options;
        if(InputActions.MOVE_DOWN.equals(action)||InputActions.MOVE_RIGHT.equals(action))selected=(selected+1)%options;
        if(!confirm)return true;
        if(screen==HOME) {
            if(!game.active)newFlight(now);
            else if(selected==0)countdown(now);
            else {replacementOrigin=HOME;screen=REPLACE;selected=0;}
        } else if(screen==REPLACE) {
            if(selected==0){screen=replacementOrigin;selected=0;}
            else if(game.clearSave())newFlight(now);
            else message="旧进度无法清除，请重试";
        } else if(screen==PAUSED) {
            if(selected==0)countdown(now);
            else if(selected==1) {
                if(game.save()){screen=SAVED;message="";clearMovement();}
                else message="进度保存失败，请重试";
            } else {
                if(game.clearSave()){game.finish();screen=RESULT;selected=0;message="";}
                else message="进度清除失败，请重试";
            }
        } else if(screen==RESULT) {
            if(game.cleanupPending)game.cleanupPending=!game.clearSave();
            if(!game.cleanupPending){screen=HOME;selected=0;message="";}
        }
        return true;
    }
    private void newFlight(long now) { game.start(now);game.resetWallClock(now);screen=PLAY;message="";clearMovement(); }
    private void pauseMenu() {screen=PAUSED;selected=0;message="";clearMovement();}
    private void countdown(long now) {screen=COUNTDOWN;resumeAt=now+3000;message="";clearMovement();game.resetWallClock(now);}
    private void clearMovement(){held.removeAll(java.util.Arrays.asList(InputActions.MOVES));game.releaseInputs();}
    @Override public boolean onKeyUp(String action,long now) {held.remove(action);movement();return true;}
    private void movement() {
        if(screen!=PLAY||suspended){game.releaseInputs();return;}
        game.setMovement((held.contains("move.right")?1:0)-(held.contains("move.left")?1:0),
                (held.contains("move.down")?1:0)-(held.contains("move.up")?1:0));
    }
    // Also compiles against the original SDK v1.
    public void releaseInputs(){held.clear();game.releaseInputs();}
    @Override public void pause(long now) {
        suspended=true;releaseInputs();game.resetWallClock(now);
        if(game.active&&!game.save()){message="进度保存失败，请重试";if(ctx!=null)ctx.toast(message);}
    }
    @Override public void resume(long now) {suspended=false;releaseInputs();game.resetWallClock(now);if(screen==PLAY||screen==COUNTDOWN)countdown(now);}
    @Override public void stop() {
        releaseInputs();suspended=true;
        if(game.cleanupPending)game.cleanupPending=!game.clearSave();
        if((game.active&&!game.save()||game.cleanupPending)&&ctx!=null)ctx.toast("进度存储失败，请重试");
    }
    private void text(Canvas c,String value,float x,float y,int size,int color,boolean bold) {
        paint.setColor(color);paint.setTextSize(size);paint.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));
        paint.setTextAlign(Paint.Align.LEFT);c.drawText(value,x,y,paint);
    }
    private void button(Canvas c,String label,int index,int top) {
        paint.setColor(selected==index?0xFF183B48:0xFF14212E);c.drawRoundRect(448,top,832,top+62,12,12,paint);
        if(selected==index){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(3);paint.setColor(0xFF3FE0FF);c.drawRoundRect(448,top,832,top+62,12,12,paint);paint.setStyle(Paint.Style.FILL);}
        text(c,(selected==index?"›  ":"   ")+label,476,top+41,26,selected==index?0xFFEAFBFF:0xFF9CB0C3,true);
    }
    private void drawPanel(Canvas c,long now) {
        paint.setColor(0xE608111D);c.drawRect(0,104,1280,660,paint);
        if(screen==HOME) {
            text(c,"飞机大战",440,218,64,0xFFF2F6FF,true);
            text(c,"无尽飞行  /  每两分钟迎战 Boss",440,268,26,0xFF9CB0C3,false);
            text(c,"最高纪录  "+game.getBest(),448,326,27,0xFFFFD84D,true);
            if(game.active)text(c,"已保留  "+PlaneWarsGame.clock(game.flightTime)+"  ·  "+game.getScore()+" 分  ·  生命 "+game.getLives(),380,377,24,0xFF9CB0C3,false);
            button(c,game.active?"继续飞行":"开始飞行",0,410);
            if(game.active)button(c,"重新出击",1,488);
            text(c,"直射升级 · 满级再吃武器，开启 30 秒扩散",380,586,22,0xFF9CB0C3,false);
        } else if(screen==PAUSED) {
            text(c,"飞行暂停",490,210,48,0xFFF2F6FF,true);
            text(c,"战场与护盾计时已冻结",488,257,24,0xFF9CB0C3,false);
            button(c,"继续飞行",0,302);button(c,"保留本局 · 返回菜单",1,380);button(c,"结束本局",2,458);
        } else if(screen==COUNTDOWN) {
            text(c,"准备恢复飞行",470,264,42,0xFFF2F6FF,true);
            text(c,""+Math.max(1,Math.min(3,(resumeAt-now+999)/1000)),600,440,120,0xFF3FE0FF,true);
            text(c,"战场冻结  ·  倒计时后自动恢复",450,518,24,0xFF9CB0C3,false);
        } else if(screen==REPLACE) {
            text(c,"重新出击？",482,233,46,0xFFF2F6FF,true);
            text(c,"这会替换已保留的飞行进度",448,296,26,0xFF9CB0C3,false);
            button(c,"保留并取消",0,356);button(c,"确认重新出击",1,442);
        } else if(screen==SAVED) {
            text(c,"本局已保留",474,246,48,0xFF3FE0FF,true);
            text(c,"按返回打开宿主菜单，再选择「返回大厅」",362,330,27,0xFFF2F6FF,false);
            text(c,"按 OK 留在游戏首页",495,401,24,0xFF9CB0C3,false);
        } else if(screen==RESULT) {
            text(c,"飞行结算",486,204,48,0xFFF2F6FF,true);
            text(c,"本局得分  "+game.getScore(),440,264,38,0xFFFFD84D,true);
            if(game.getScore()>game.initialBest)text(c,"新纪录",854,261,28,0xFF3FE0FF,true);
            text(c,"飞行时间    "+PlaneWarsGame.clock(game.flightTime),444,322,28,0xFFF2F6FF,false);
            text(c,"击落敌机    "+game.kills,444,367,28,0xFFF2F6FF,false);
            text(c,"最高连击    "+game.maxCombo,444,412,28,0xFFF2F6FF,false);
            text(c,"击退 Boss   "+game.bossKills,444,457,28,0xFFF2F6FF,false);
            button(c,"返回出击首页",0,508);
        }
        if(game.cleanupPending)text(c,"进度清除失败，按 OK 重试",440,616,24,0xFFFF6B88,true);
        else if(!message.isEmpty())text(c,message,440,616,24,0xFFFF6B88,true);
    }
}
