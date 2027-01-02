package tv.wanban.apps.hextris;

import android.graphics.Canvas;
import java.io.*;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import tv.wanban.sdk.AppContext;

/** Actual app callbacks and renderer, with an in-memory host context. */
public final class HextrisAppChecks {
    static int checks;
    static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    static GameCore core(HextrisApp app) throws Exception {
        Field f = HextrisApp.class.getDeclaredField("core"); f.setAccessible(true); return (GameCore) f.get(app);
    }
    static final class Context implements AppContext {
        final Map<String,String> values = new HashMap<>();
        final Set<String> sounds = new HashSet<>();
        int best, submissions;
        public int designWidth(){return 1280;} public int designHeight(){return 720;}
        public InputStream openAsset(String name) throws IOException {
            return Files.newInputStream(Paths.get(System.getProperty("app.root"), "src/main/assets", name));
        }
        public String saveGet(String name){return values.get(name);}
        public void savePut(String name,String value){values.put(name,value);}
        public void saveRemove(String name){values.remove(name);}
        public int bestScore(){return best;}
        public void submitScore(int value){submissions++;best=Math.max(best,value);}
        public boolean canIUse(String name){return true;}
        public void playAudio(String name){
            check(Files.isRegularFile(Paths.get(System.getProperty("app.root"), "src/main/assets/audio", name)), "real sound file: " + name);
            sounds.add(name);
        }
    }
    static void cell(GameCore g,int s,int k,int color){g.grid[s*9+k]=color;g.slotCount[s]=Math.max(g.slotCount[s],k+1);}
    static void render(Renderer r,Canvas c,GameCore g,String name) throws Exception {r.render(c,g,false,0,0);c.save(name);}
    public static void main(String[] args) throws Exception {
        Canvas c = new Canvas(); Context ctx = new Context(); HextrisApp app = new HextrisApp(ctx);
        app.start(0); GameCore g = core(app);
        app.onKeyDown("move.left",17);
        app.draw(c,18); c.save("01-开始-六色单颗保留");
        check(g.difficulty==GameCore.DIFF_EASY,"ready selects easy");
        app.onKeyDown("confirm",20);app.onKeyUp("confirm",21);app.draw(c,40);
        check(g.state==GameCore.STATE_RUNNING,"real confirm starts");
        app.onKeyDown("move.right",41);
        check(g.webRotation==1&&g.rotationOffset==-60,"real rotation immediate");
        app.draw(c,57); check(g.rotationOffset>-60&&g.rotationOffset<0,"rotation eases visually");
        int track=g.blocks[0].baseSlot; float radius=g.blocks[0].radius;
        check(app.onKeyDown("cancel",60),"cancel opens game panel");
        float clock=g.clock;app.draw(c,1000);check(g.clock==clock&&g.blocks[0].radius==radius,"internal pause freezes all effects and motion");
        app.onKeyDown("confirm",1001); app.draw(c,1017);
        check(g.blocks[0].baseSlot==track,"resume retains batch");
        app.pause(1018);app.resume(5000);float before=g.clock;app.draw(c,5016);
        check(g.clock-before<0.04f,"host resume avoids elapsed time jump");
        app.onKeyUp("confirm",5017);
        for(int i=0;i<3;i++) app.draw(c,5034+i*17);
        check(ctx.sounds.contains("start.wav")&&ctx.sounds.contains("rotate.wav")&&ctx.sounds.contains("menu.wav"),"actual event sounds");
        Renderer r=new Renderer(); g.reset(71);g.setDifficulty(2);g.startGame();
        for(int s=0;s<6;s++)for(int k=0;k<(s==0?8:s==3?7:3);k++)cell(g,s,k,(s+k)%6);
        g.batchIndex=6;g.update(0.01f,false);render(r,c,g,"02-落点与分边预警");
        g.rotateStep(1);g.update(0.04f,false);render(r,c,g,"03-旋转过渡");
        g.reset(71);g.startGame();g.setDifficulty(1);g.batchIndex=2;g.update(0.01f,false);
        render(r,c,g,"04-双颗升级提示");
        g.reset(72);g.startGame();
        for(int s=0;s<4;s++)for(int k=0;k<3;k++)cell(g,s,k,s);
        cell(g,0,3,5);
        Method resolve=GameCore.class.getDeclaredMethod("resolveMatches");resolve.setAccessible(true);resolve.invoke(g);
        g.update(0.08f,false);render(r,c,g,"05-消除闪亮");
        g.update(0.08f,false);render(r,c,g,"06-向内收拢");
        int frames=0;while(g.clearing&&frames++<200)g.update(1f/60f,false);
        check(g.chainCount==4&&g.score==100,"app renderer follows four-stage chain");
        render(r,c,g,"07-四连锁累计奖励");
        r.render(c,g,true,2,0);c.save("08-帮助-规则与难度");
        g=core(app);g.state=GameCore.STATE_RUNNING;app.onKeyDown("menu",6000);
        for(int i=0;i<4;i++)app.onKeyDown("move.down",6001+i);
        app.onKeyDown("confirm",6010);
        check(!g.clearing&&g.score==0&&g.state==GameCore.STATE_RUNNING,"menu restart resets chain");
        g.update(0.01f,false);g.blocks[0].hold=0;g.blocks[0].radius=GameCore.INNER_APOTHEM;
        app.draw(c,6030);check(ctx.sounds.contains("land.wav"),"actual landing sound");
        g.reset(80);g.startGame();
        for(int s=0;s<4;s++)for(int k=0;k<3;k++)cell(g,s,k,s);
        resolve.invoke(g);long now=6030;
        while(g.clearing){now+=17;app.draw(c,now);}
        check(g.score==100&&ctx.sounds.contains("clear.wav")&&ctx.sounds.contains("chain.wav"),"actual chain and clear sound mapping");
        g.reset(81);g.startGame();g.score=100;g.bestScore=100;g.update(0.01f,false);
        for(int k=0;k<9;k++)cell(g,0,k,k%2);
        g.blocks[0].baseSlot=0;g.blocks[0].hold=0;g.blocks[0].radius=GameCore.OUTER_APOTHEM;
        now+=17;app.draw(c,now);app.draw(c,now+17);
        check(ctx.submissions==1&&ctx.best==100,"terminal score submits once");
        check(ctx.sounds.size()==7&&ctx.sounds.contains("gameover.wav"),"all seven events reach actual audio callbacks");
        app.stop();check(ctx.submissions==1,"stop does not resubmit terminal score");
        check(Canvas.overflows==0,"no canvas text overflow");
        System.out.println("Hextris actual input/lifecycle/render checks: "+checks+" passed; eight desktop previews");
    }
}
