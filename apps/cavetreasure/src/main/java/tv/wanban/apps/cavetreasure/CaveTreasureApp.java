package tv.wanban.apps.cavetreasure;

import android.graphics.Canvas;
import java.util.HashSet;
import java.util.Set;
import java.util.Random;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputEvent;

/** Host adapter. A fresh physical press is exactly one action. */
public final class CaveTreasureApp implements GameApp {
    final AppContext ctx;
    public final CaveEngine engine=new CaveEngine();
    private final CaveRenderer renderer=new CaveRenderer();
    private final Set<String> held=new HashSet<>();
    private boolean paused,submitted;
    private int best,lastBest;
    private final Random seeds=new Random();
    public CaveTreasureApp(AppContext ctx){this.ctx=ctx;}
    @Override public void start(long now){
        engine.reset(nextSeed());engine.state=CaveEngine.TITLE;paused=false;submitted=false;releaseInputs();
        best=Math.max(0,ctx.bestScore());lastBest=best;
        renderer.prepare(engine,best,lastBest);
    }
    @Override public void draw(Canvas c,long now){renderer.draw(c,engine,best,lastBest,paused,now);}
    // Concrete hooks also compile against the original SDK v1 without these default methods.
    public boolean onInput(InputEvent event){
        if(event.phase==InputEvent.UP)return onKeyUp(event.action,event.timeMs);
        if(event.phase==InputEvent.DOWN){if(event.repeat>0)return known(event.action);return onKeyDown(event.action,event.timeMs);}
        return false;
    }
    private boolean known(String a){return "confirm".equals(a)||dir(a)>=0;}
    private int dir(String a){return "move.up".equals(a)?0:"move.right".equals(a)?1:"move.down".equals(a)?2:"move.left".equals(a)?3:-1;}
    @Override public boolean onKeyDown(String action,long now){
        if(!known(action))return false;
        if(paused||!held.add(action))return true;
        if(engine.state==CaveEngine.TITLE){if("confirm".equals(action))newRun(true);return true;}
        if(engine.state==CaveEngine.ESCAPED||engine.state==CaveEngine.LOST){
            if("confirm".equals(action))newRun(true);
            else if("move.up".equals(action))newRun(false);
            else if("move.left".equals(action)){engine.state=CaveEngine.TITLE;renderer.prepare(engine,best,lastBest);}
            return true;
        }
        if("confirm".equals(action))engine.confirm();else engine.move(dir(action));
        settle();renderer.prepare(engine,best,lastBest);return true;
    }
    private long nextSeed(){long seed;do{seed=seeds.nextInt(0x1000000);}while(seed==engine.seed);return seed;}
    private void newRun(boolean newMap){lastBest=best;submitted=false;engine.reset(newMap?nextSeed():engine.seed);renderer.prepare(engine,best,lastBest);}
    private void settle(){
        if(!submitted&&engine.state==CaveEngine.ESCAPED){
            submitted=true;int score=engine.banked();if(score>best)best=score;
            if(score>0)ctx.submitScore(score);
        }
    }
    @Override public boolean onKeyUp(String action,long now){held.remove(action);return known(action);}
    public void releaseInputs(){held.clear();}
    @Override public void pause(long now){paused=true;releaseInputs();}
    @Override public void resume(long now){paused=false;releaseInputs();}
    @Override public void stop(){releaseInputs();}
}
