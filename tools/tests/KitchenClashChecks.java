package tv.wanban.apps.kitchenclash;
import android.graphics.Canvas;
import tv.wanban.sdk.*;
import java.util.Arrays;
public final class KitchenClashChecks {
    static int checks;static long now=1000;
    static void require(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    static class Context implements AppContext {
        int best,submitted,audioCalls;
        public int designWidth(){return 1280;}public int designHeight(){return 720;}
        public java.io.InputStream openAsset(String s)throws java.io.IOException{throw new java.io.FileNotFoundException(s);}
        public String saveGet(String s){return null;}public void savePut(String a,String b){}public void saveRemove(String s){}
        public int bestScore(){return best;}public void submitScore(int n){submitted++;best=Math.max(best,n);}
        public boolean canIUse(String s){return s.equals("audio");}public void playAudio(String s){audioCalls++;}
    }
    static final Canvas FRAME=new Canvas();
    static void frame(KitchenClashApp a){a.draw(FRAME,now+=17);}
    static void key(KitchenClashApp a,String s){a.onKeyDown(s,now);a.onKeyUp(s,now);frame(a);}
    static void finish(KitchenGame g){for(int i=0;i<1800&&(g.phase==KitchenGame.FLY||g.phase==KitchenGame.IMPACT);i++)g.step(KitchenGame.DT);require(g.phase==KitchenGame.AIM||g.phase==KitchenGame.END,"bounded resolution");}
    static void shot(KitchenClashApp a,String s)throws Exception{Canvas c=new Canvas();a.draw(c,now);c.save(s);}
    static int solve(KitchenGame g,int target){
        float bestA=0,bestP=0;int best=-1;
        for(int a=12;a<=80;a++)for(int p=25;p<=100;p++){
            g.setAim(a,p);if(g.preview.hit!=target)continue;int gain=0;
            if(g.mode==KitchenGame.SOLO){for(int i=0;i<KitchenGame.PLATES;i++)if(g.plateAlive[i]&&KitchenGame.dist2(g.preview.x,g.preview.y,KitchenGame.TARGET_X[i],KitchenGame.TARGET_Y[i])<=70*70)gain++;}
            else gain=1;
            if(gain>best){best=gain;bestA=a;bestP=p;}
        }
        if(best>=0)g.setAim(bestA,bestP);return best;
    }
    static void physics(){
        KitchenGame g=new KitchenGame();g.reset();g.begin(KitchenGame.SOLO);
        for(int a=12;a<=80;a+=4)for(int p=25;p<=100;p+=5){
            g.setAim(a,p);float x=g.preview.x,y=g.preview.y;int hit=g.preview.hit;
            g.fire();for(int i=0;i<1300&&g.phase==KitchenGame.FLY;i++)g.step(KitchenGame.DT);
            require(g.shot.hit==hit,"preview collision identity");require(Math.abs(g.shot.x-x)<0.001f&&Math.abs(g.shot.y-y)<0.001f,"preview endpoint identity");g.begin(KitchenGame.SOLO);
        }
        KitchenGame.Trace t=new KitchenGame.Trace();g.launch(t);float x=t.x,y=t.y,vx=t.vx,vy=t.vy;
        for(int i=0;i<20;i++)g.advance(t);float seconds=20*KitchenGame.DT;
        require(Math.abs(t.x-(x+vx*seconds))<0.01f,"analytic x");require(Math.abs(t.y-(y+vy*seconds+0.5f*KitchenGame.GRAVITY*seconds*seconds))<0.01f,"analytic y");
        for(int i=0;i<KitchenGame.PLATES;i++){g.begin(KitchenGame.SOLO);require(solve(g,KitchenGame.PLATE+i)>0,"each plate reachable: "+i);}
        g.begin(KitchenGame.SOLO);
        for(int i=0;i<KitchenGame.PLATES&&g.phase!=KitchenGame.END;i++){
            if(!g.plateAlive[i])continue;require(solve(g,KitchenGame.PLATE+i)>0,"remaining plate reachable: "+i);
            int ammo=g.ammo;g.fire();finish(g);require(g.ammo==ammo-1,"one ammo per pan");
        }
        require(g.phase==KitchenGame.END&&g.cleared==6&&g.score>=600,"challenge clear reachable in budget");System.out.println("Reachable clear: score="+g.score+" ammoLeft="+g.ammo);
        g.begin(KitchenGame.SOLO);g.setAim(80,25);boolean[] plates=g.plateAlive.clone();g.fire();finish(g);
        require(Arrays.equals(plates,g.plateAlive),"miss preserves targets");require(g.hasLast[0],"last endpoint retained");
        for(int i=0;i<7;i++){g.setAim(80,25);g.fire();finish(g);}require(g.phase==KitchenGame.END&&g.ammo==0,"empty ammo ends challenge");
        g.begin(KitchenGame.DUEL);require(solve(g,KitchenGame.CHEF+1)>0,"duel opponent reachable");g.fire();finish(g);
        require(g.hp[1]<100,"duel hit damages");require(!g.alive[1]||g.px[1]>1010,"duel hit pushes");require(g.phase==KitchenGame.END||g.player==1,"duel turn changes");
        require(g.phase==KitchenGame.AIM&&g.player==1,"opening hit leaves a counterattack");
        require(solve(g,KitchenGame.CHEF)>0,"second player can counterattack");
        float predictedX=g.preview.x,predictedY=g.preview.y;g.fire();
        for(int i=0;i<1300&&g.phase==KitchenGame.FLY;i++)g.step(KitchenGame.DT);
        require(g.shot.hit==KitchenGame.CHEF&&Math.abs(g.shot.x-predictedX)<0.001f&&Math.abs(g.shot.y-predictedY)<0.001f,"mirrored duel preview identity");finish(g);
        require(g.hp[0]<100,"second player damages first");
        g.begin(KitchenGame.DUEL);g.phase=KitchenGame.IMPACT;g.px[1]=1210;g.vy[1]=30;finish(g);require(g.phase==KitchenGame.END&&g.winner==0,"fall awards win");
        g.begin(KitchenGame.DUEL);g.phase=KitchenGame.IMPACT;g.hp[0]=g.hp[1]=0;finish(g);require(g.phase==KitchenGame.END&&g.winner==-1,"simultaneous death is draw");
        g.begin(KitchenGame.DUEL);g.turn=20;g.hp[0]=80;g.hp[1]=70;g.phase=KitchenGame.IMPACT;finish(g);require(g.phase==KitchenGame.END&&g.winner==0,"turn cap awards health lead");
    }
    static void input()throws Exception{
        Context context=new Context();KitchenClashApp a=new KitchenClashApp(context);a.start(now);frame(a);
        require(!a.onKeyDown("cancel",now),"back left to host");require(!a.onKeyDown("unknown",now),"unknown ignored");key(a,"confirm");require(a.game.phase==KitchenGame.AIM,"starts directly aiming");
        float angle=a.game.angles[0];key(a,"move.right");require(a.game.angles[0]==angle+1,"one degree short tap");
        angle=a.game.angles[0];for(int i=0;i<60;i++)frame(a);require(a.game.angles[0]==angle,"no app timed key repeats");
        a.onInput(InputEvent.key("move.right",InputEvent.DOWN,"remote",12,now));frame(a);require(a.game.angles[0]==angle+4,"host repeat acceleration");a.onKeyUp("move.right",now);
        a.onInput(InputEvent.pointer("pointer.down",InputEvent.DOWN,"touch",206,668,now));frame(a);require(a.game.angles[0]==12,"touch angle minimum");
        a.onInput(InputEvent.pointer("pointer.move",InputEvent.AXIS,"touch",486,668,now));frame(a);require(a.game.angles[0]==80,"touch slider maximum");
        a.releaseInputs();a.onInput(InputEvent.pointer("pointer.up",InputEvent.UP,"touch",1045,655,now));frame(a);require(a.game.phase==KitchenGame.AIM,"cancelled drag never fires");
        a.onInput(InputEvent.pointer("pointer.down",InputEvent.DOWN,"touch",1045,655,now));a.onInput(InputEvent.pointer("pointer.up",InputEvent.UP,"touch",900,655,now));frame(a);require(a.game.phase==KitchenGame.AIM,"release outside button never fires");
        require(!a.onInput(InputEvent.pointer("pointer.down",InputEvent.DOWN,"touch",Float.NaN,5,now)),"NaN ignored");key(a,"confirm");require(a.game.phase==KitchenGame.FLY,"confirm fires");
        float x=a.game.shot.x;a.pause(now);now+=100000;frame(a);require(a.game.shot.x==x,"pause freezes physics");a.resume(now);frame(a);require(a.game.shot.x-x<50,"resume clamps elapsed time");
        for(int i=0;i<700&&a.game.phase!=KitchenGame.AIM;i++)frame(a);a.game.ammo=1;a.game.setAim(80,100);key(a,"confirm");for(int i=0;i<700&&a.game.phase!=KitchenGame.END;i++)frame(a);
        require(a.game.phase==KitchenGame.END&&context.submitted==1,"score submitted once");for(int i=0;i<20;i++)frame(a);require(context.submitted==1,"no repeated score events");
        key(a,"confirm");require(a.game.phase==KitchenGame.AIM&&a.game.ammo==8&&a.game.score==0,"confirm restarts cleanly");a.game.phase=KitchenGame.END;key(a,"menu");require(a.game.phase==KitchenGame.SELECT,"menu returns mode selection");
        a.start(now);require(a.game.phase==KitchenGame.SELECT,"host restart resets all");require(context.audioCalls>0,"audio tied to game events");
    }
    static void previews()throws Exception{
        KitchenClashApp a=new KitchenClashApp(new Context());a.start(now);shot(a,"厨房大乱斗-首页-v0.1.3-v1");a.game.begin(KitchenGame.SOLO);shot(a,"厨房大乱斗-餐盘挑战-v0.1.3-v1");
        solve(a.game,KitchenGame.PLATE);shot(a,"厨房大乱斗-命中预览-v0.1.3-v1");a.game.fire();for(int i=0;i<1600&&a.game.phase==KitchenGame.FLY;i++)a.game.step(KitchenGame.DT);for(int i=0;i<13;i++)a.game.step(KitchenGame.DT);shot(a,"厨房大乱斗-餐盘击碎-v0.1.3-v1");
        finish(a.game);a.game.ammo=0;a.game.phase=KitchenGame.IMPACT;finish(a.game);shot(a,"厨房大乱斗-挑战结算-v0.1.3-v1");a.game.begin(KitchenGame.DUEL);shot(a,"厨房大乱斗-双人热座-v0.1.3-v1");
        a.game.phase=KitchenGame.IMPACT;a.game.px[1]=1230;finish(a.game);shot(a,"厨房大乱斗-双人胜负-v0.1.3-v1");
    }
    static void performance(){
        KitchenClashApp a=new KitchenClashApp(new Context());a.start(now);a.game.begin(KitchenGame.SOLO);
        for(int i=0;i<100;i++)frame(a);
        long[] samples=new long[600];long sum=0;
        for(int i=0;i<samples.length;i++){long start=System.nanoTime();frame(a);samples[i]=System.nanoTime()-start;sum+=samples[i];}
        Arrays.sort(samples);System.out.println("Desktop AWT draw average_ms="+(sum/600.0/1000000)+" p95_ms="+(samples[570]/1000000.0)+"; not device performance");
    }
    public static void main(String[] args)throws Exception{physics();input();previews();performance();require(Canvas.overflows==0,"text remains within logical screen");System.out.println("Kitchen checks passed: "+checks+"; television_tested=false");}
}
