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
    static void touch(KitchenClashApp a,float x,float y){a.onInput(InputEvent.pointer("pointer.down",InputEvent.DOWN,"touch",x,y,now));a.onInput(InputEvent.pointer("pointer.up",InputEvent.UP,"touch",x,y,now));frame(a);}
    static void finish(KitchenGame g){for(int i=0;i<2100&&(g.phase==KitchenGame.FLY||g.phase==KitchenGame.IMPACT||g.phase==KitchenGame.RESPAWN);i++)g.step(KitchenGame.DT);require(g.phase==KitchenGame.MOVE||g.phase==KitchenGame.END,"bounded resolution");}
    static void shot(KitchenClashApp a,String s)throws Exception{Canvas c=new Canvas();a.draw(c,now);c.save(s.replace("v0.1.4","v"+System.getProperty("kitchen.version","0.1.5")));}
    static void ready(KitchenGame g){if(g.phase==KitchenGame.MOVE)g.lockPosition();}
    static int solve(KitchenGame g,int target){
        ready(g);float bestA=0,bestP=0;int best=-1;
        for(int a=12;a<=80;a++)for(int p=25;p<=100;p++){
            g.setAim(a,p);if(g.preview.hit!=target)continue;int gain=0;
            if(g.mode==KitchenGame.SOLO){float r=g.plateRadius(g.weapons[g.player]);for(int i=0;i<KitchenGame.PLATES;i++)if(g.plateAlive[i]&&KitchenGame.dist2(g.preview.x,g.preview.y,g.targetX[i],g.targetY[i])<=r*r)gain++;}
            else gain=1;
            if(gain>best){best=gain;bestA=a;bestP=p;}
        }
        if(best>=0)g.setAim(bestA,bestP);return best;
    }
    static void physics(){
        KitchenGame g=new KitchenGame();g.reset();
        for(int weapon=0;weapon<3;weapon++)for(int level=0;level<KitchenGame.LEVELS.length;level++)for(int a=12;a<=80;a+=8)for(int p=25;p<=100;p+=10){
            g.challenge=level;g.begin(KitchenGame.SOLO);g.weapons[0]=weapon;g.lockPosition();g.setAim(a,p);
            float x=g.preview.x,y=g.preview.y;int hit=g.preview.hit;g.fire();
            for(int i=0;i<1300&&g.phase==KitchenGame.FLY;i++)g.step(KitchenGame.DT);
            require(g.shot.hit==hit,"preview collision identity");require(Math.abs(g.shot.x-x)<0.001f&&Math.abs(g.shot.y-y)<0.001f,"preview endpoint identity");
        }
        g.challenge=0;g.begin(KitchenGame.SOLO);g.lockPosition();KitchenGame.Trace t=new KitchenGame.Trace();g.launch(t);float x=t.x,y=t.y,vx=t.vx,vy=t.vy;
        for(int i=0;i<20;i++)g.advance(t);float seconds=20*KitchenGame.DT;
        require(Math.abs(t.x-(x+vx*seconds))<0.01f,"analytic x");require(Math.abs(t.y-(y+vy*seconds+0.5f*KitchenGame.GRAVITY*seconds*seconds))<0.01f,"analytic y");
        for(int level=0;level<KitchenGame.LEVELS.length;level++){
            g.challenge=level;
            for(int i=0;i<6;i++){g.begin(KitchenGame.SOLO);require(solve(g,KitchenGame.PLATE+i)>0,"plate reachable level="+level+" plate="+i);}
            g.begin(KitchenGame.SOLO);
            for(int i=0;i<6&&g.phase!=KitchenGame.END;i++){
                if(!g.plateAlive[i])continue;require(solve(g,KitchenGame.PLATE+i)>0,"remaining plate reachable");
                int ammo=g.ammo;g.fire();finish(g);require(g.ammo==ammo-1,"one ammo per throw");
            }
            require(g.phase==KitchenGame.END&&g.winner==0&&g.stars>0,"challenge clear within budget level="+level);
            require(g.maxBurst>=KitchenGame.BURST_GOALS[level],"burst goal level="+level);
            System.out.println("Challenge "+level+" cleared: stars="+g.stars+" remaining="+g.ammo);
        }
        g.challenge=0;g.begin(KitchenGame.SOLO);g.lockPosition();g.setAim(80,25);boolean[] plates=g.plateAlive.clone();g.fire();finish(g);require(Arrays.equals(plates,g.plateAlive),"miss preserves targets");
        require(g.hasLast[0],"last endpoint retained");
        for(int i=0;i<7;i++){ready(g);g.setAim(80,25);g.fire();finish(g);}require(g.phase==KitchenGame.END&&g.ammo==0,"ammo exhaustion ends");
    }
    static void goals(){
        KitchenGame g=new KitchenGame();g.reset();g.challenge=4;g.begin(KitchenGame.SOLO);g.cleared=6;g.maxBurst=2;g.finishImpact();
        require(g.phase==KitchenGame.END&&g.winner==-1&&g.stars==0,"triple goal required despite cleared board");
        g.winner=0;g.challenge=2;g.nextOrReplay();require(g.challenge==3,"advance beyond old final stage");
        g.winner=0;g.challenge=KitchenGame.LEVELS.length-1;g.nextOrReplay();require(g.challenge==KitchenGame.LEVELS.length-1,"final stage replays safely");
    }
    static void movementAndWeapons(){
        KitchenGame g=new KitchenGame();g.reset();g.begin(KitchenGame.DUEL);
        float x=g.px[0];g.move(48);g.move(-48);require(g.moveLeft==0&&g.px[0]==x+16,"round trip consumes budget");
        x=g.px[0];g.move(80);require(g.px[0]==x&&g.phase==KitchenGame.MOVE,"exhaustion waits for confirm");
        g.lockPosition();g.move(-50);g.cycleWeapon(1);require(g.px[0]==x&&g.weapons[0]==0,"position and loadout locked");
        for(int who=0;who<2;who++)for(int edge=0;edge<2;edge++){g.begin(KitchenGame.DUEL);g.player=who;g.px[who]=edge==0?g.minPosition():g.maxPosition();g.move(edge==0?-80:80);require(g.moveLeft==80&&g.supported(g.px[who]),"boundary never spends budget or walks off");}
        g.begin(KitchenGame.DUEL);g.cycleWeapon(1);require(g.weapons[0]==KitchenGame.ROLLING,"choose rolling pin");g.lockPosition();g.fire();require(g.rollingLeft[0]==1&&g.rollingLeft[1]==2,"inventory per player deducted on fire");g.fire();require(g.rollingLeft[0]==1,"repeat fire cannot consume inventory");
        g.begin(KitchenGame.DUEL);g.rollingLeft[0]=0;g.cycleWeapon(1);require(g.weapons[0]==KitchenGame.TOMATO,"skip empty loadout");g.tomatoLeft[0]=0;g.cycleWeapon(1);require(g.weapons[0]==KitchenGame.PAN,"pan always available");
        float[] damage=new float[3],push=new float[3];
        for(int w=0;w<3;w++){g.begin(KitchenGame.DUEL);g.shotWeapon=w;g.shot.x=g.px[1]-20;g.shot.y=g.py[1]-8;g.impact();damage[w]=100-g.hp[1];push[w]=g.vx[1];}
        require(damage[0]>damage[1]&&damage[0]>damage[2],"pan offers highest direct damage");require(push[1]>push[0]&&push[0]>push[2],"distinct knockback tradeoffs");
        for(int w=0;w<3;w++){g.begin(KitchenGame.DUEL);g.shotWeapon=w;g.shot.x=g.px[1]-110;g.shot.y=g.py[1]-8;g.impact();require((g.hp[1]<100)==(w==2),"tomato wider splash");}
    }
    static void duel(){
        KitchenGame g=new KitchenGame();g.reset();
        for(int arena=0;arena<KitchenGame.ARENAS.length;arena++){
            g.arena=arena;g.begin(KitchenGame.DUEL);
            require(Math.abs(g.py[0]-g.py[1])>=60,"opening elevations differ");
            require(solve(g,KitchenGame.CHEF+1)>0,"opening opponent reachable arena="+arena);g.fire();finish(g);
            require(g.hp[1]>=80&&g.hp[1]<100&&g.falls[1]==0,"ordinary opening hit is survivable");
            require(g.phase==KitchenGame.MOVE&&g.player==1,"counterattack begins with movement");
            require(solve(g,KitchenGame.CHEF)>0,"counterattack reachable arena="+arena);float x=g.preview.x,y=g.preview.y;g.fire();
            for(int i=0;i<1300&&g.phase==KitchenGame.FLY;i++)g.step(KitchenGame.DT);
            require(g.shot.hit==KitchenGame.CHEF&&Math.abs(g.shot.x-x)<0.001f&&Math.abs(g.shot.y-y)<0.001f,"mirrored preview exact");finish(g);require(g.hp[0]<100,"counterattack damages");
            for(int left=0;left<2;left++)for(int right=2;right<4;right++)for(int who=0;who<2;who++)for(int edge=0;edge<2;edge++){
                g.begin(KitchenGame.DUEL);int[] slots={left,right};
                for(int i=0;i<2;i++){g.perch[i]=slots[i];g.py[i]=KitchenGame.ARENA_Y[arena][slots[i]]-27;g.player=i;g.px[i]=(edge==i?g.minPosition():g.maxPosition());}
                g.player=who;require(solve(g,KitchenGame.CHEF+1-who)>0,"every tier pair shootable arena="+arena+" slots="+left+","+right+" player="+who+" edge="+edge);
                float ex=g.preview.x,ey=g.preview.y;int eh=g.preview.hit;g.fire();
                for(int i=0;i<1300&&g.phase==KitchenGame.FLY;i++)g.step(KitchenGame.DT);
                require(g.shot.hit==eh&&Math.abs(g.shot.x-ex)<0.001f&&Math.abs(g.shot.y-ey)<0.001f,"tier preview equals flight");
            }
            g.begin(KitchenGame.DUEL);g.random.setSeed(14+arena);boolean[] seen=new boolean[6];
            for(int n=0;n<60;n++){
                int who=n%2;g.hp[who]=100;float previous=g.lastSpawn[who],previousY=g.py[who];int oldPerch=g.perch[who];
                g.phase=KitchenGame.IMPACT;g.age=0;g.px[who]=who==0?80:1210;g.py[who]=800;g.turn=1;
                for(int i=0;i<400&&g.phase!=KitchenGame.RESPAWN;i++)g.step(KitchenGame.DT);
                require(g.phase==KitchenGame.RESPAWN,"respawn visible after impact");require(g.hp[who]==75,"fall charged exactly once");
                int slot=g.perch[who];float low=KitchenGame.ARENA_X[arena][slot]+50,range=KitchenGame.ARENA_W[arena][slot]-100;
                require(slot/2==who&&slot!=oldPerch,"respawn changes own tier");
                require(Math.abs(g.py[who]-previousY)>=60&&Math.abs(g.py[who]-g.py[1-who])>=60,"respawn differs from old and opponent elevation");
                require(Math.abs(g.px[who]-previous)>=70,"respawn changes location");
                require(g.px[who]>=low&&g.px[who]<=low+range&&g.standingPerch(who)==slot,"safe supported respawn");
                seen[Math.min(5,(int)((g.px[who]-low)/range*6))]=true;finish(g);
                require(g.hp[who]==75&&g.phase==KitchenGame.MOVE,"respawn no repeated penalty");
                g.player=who;require(g.moveLeft==80,"fresh movement budget");
                g.move(-1000);require(g.px[who]>=g.minPosition()&&g.px[who]<=g.maxPosition()&&g.standingPerch(who)==slot,"move stays on high ledge");
                g.move(1000);require(g.standingPerch(who)==slot,"round trip cannot walk off tier");
            }
            int diversity=0;for(boolean b:seen)if(b)diversity++;require(diversity>=4,"random spawn variety");
            g.begin(KitchenGame.DUEL);
            for(int n=0;n<24&&g.phase!=KitchenGame.END;n++){g.move(g.player==0?16:-16);require(solve(g,KitchenGame.CHEF+1-g.player)>0,"continuous duel remains reachable");g.fire();finish(g);}
            require(g.phase==KitchenGame.END&&g.turn>=7&&g.turn<=24,"accurate duel has multiple exchanges");
            System.out.println("Arena "+arena+" accurate duel ended on throw "+g.turn+" winner="+g.winner);
        }
        // Land on a lower shelf instead of snapping back to the old global floor.
        g.arena=0;g.begin(KitchenGame.DUEL);g.perch[0]=1;g.px[0]=200;g.py[0]=383;g.phase=KitchenGame.IMPACT;finish(g);
        require(g.hp[0]==100&&g.perch[0]==0&&g.py[0]==523,"land on lower tier without fall damage");
        g.px[0]=80;g.py[0]=800;g.phase=KitchenGame.IMPACT;g.age=0;
        for(int i=0;i<400&&g.phase!=KitchenGame.RESPAWN;i++)g.step(KitchenGame.DT);
        require(g.perch[0]==1&&g.py[0]==383,"respawn changes actual fallen tier after landing");finish(g);
        KitchenGame.Trace block=new KitchenGame.Trace();block.x=480;block.y=413;g.advance(block);require(block.hit==KitchenGame.SOLID,"high ledge blocks shot");
        block.x=480;block.y=500;block.vx=block.vy=0;block.hit=KitchenGame.NONE;g.advance(block);require(block.hit==KitchenGame.NONE,"space below high ledge remains open");
        g.arena=0;g.begin(KitchenGame.DUEL);g.hp[1]=25;g.phase=KitchenGame.IMPACT;g.py[1]=800;g.px[1]=1210;finish(g);require(g.phase==KitchenGame.END&&g.winner==0,"lethal fall ends game");
        g.begin(KitchenGame.DUEL);g.phase=KitchenGame.IMPACT;g.hp[0]=g.hp[1]=0;finish(g);require(g.winner==-1,"simultaneous death draw");
        g.begin(KitchenGame.DUEL);g.phase=KitchenGame.IMPACT;g.px[0]=80;g.px[1]=1210;g.py[0]=g.py[1]=800;finish(g);require(g.hp[0]==75&&g.hp[1]==75&&g.alive[0]&&g.alive[1]&&Math.abs(g.py[0]-g.py[1])>=60,"both respawn off the same line");
        g.begin(KitchenGame.DUEL);g.turn=24;g.hp[0]=80;g.hp[1]=70;g.phase=KitchenGame.IMPACT;finish(g);require(g.phase==KitchenGame.END&&g.winner==0,"equal opportunity turn cap");
        g.begin(KitchenGame.DUEL);for(int n=0;n<24;n++){ready(g);g.setAim(80,25);g.fire();finish(g);}
        require(g.phase==KitchenGame.END&&g.winner==-1,"full missed-shot duel bounded and drawn");
    }
    static void input()throws Exception{
        Context c=new Context();KitchenClashApp a=new KitchenClashApp(c);a.start(now);frame(a);
        key(a,"move.up");require(a.game.challenge==KitchenGame.LEVELS.length-1,"solo selection wraps backward");key(a,"move.down");
        key(a,"move.right");key(a,"move.up");require(a.game.arena==KitchenGame.ARENAS.length-1&&a.game.challenge==0,"independent duel selection");
        touch(a,500,555);require(a.game.arena==0,"duel touch cycles arena");key(a,"move.down");key(a,"confirm");require(a.game.mode==KitchenGame.DUEL&&a.game.arena==1,"chosen arena starts");
        a.game.phase=KitchenGame.END;key(a,"menu");require(a.game.arena==1&&a.game.selection==KitchenGame.DUEL,"home remembers arena");
        key(a,"move.left");require(a.game.challenge==0,"solo selection retained independently");
        require(!a.onKeyDown("cancel",now)&&!a.onKeyDown("unknown",now),"back and unknown delegated");
        key(a,"move.down");require(a.game.challenge==1,"single player level selection");key(a,"move.up");key(a,"confirm");require(a.game.phase==KitchenGame.MOVE,"begin in move");
        float x=a.game.px[0];key(a,"move.right");require(a.game.px[0]==x+16,"direction moves during preparation");
        key(a,"move.down");require(a.game.weapons[0]==KitchenGame.ROLLING,"up down selects loadout");
        a.onKeyDown("confirm",now);frame(a);require(a.game.phase==KitchenGame.AIM,"first confirm locks");
        a.onInput(InputEvent.key("confirm",InputEvent.DOWN,"remote",3,now));frame(a);require(a.game.phase==KitchenGame.AIM,"held confirm never fires across phase");a.onKeyUp("confirm",now);
        float angle=a.game.angles[0];key(a,"move.right");require(a.game.angles[0]==angle+1,"angle tap");angle=a.game.angles[0];for(int i=0;i<60;i++)frame(a);require(a.game.angles[0]==angle,"no timed repeats");
        a.onInput(InputEvent.key("move.right",InputEvent.DOWN,"remote",12,now));frame(a);require(a.game.angles[0]==angle+4,"host acceleration");a.onKeyUp("move.right",now);
        a.onInput(InputEvent.pointer("pointer.down",InputEvent.DOWN,"touch",206,668,now));frame(a);require(a.game.angles[0]==12,"slider min");
        a.onInput(InputEvent.pointer("pointer.move",InputEvent.AXIS,"touch",486,668,now));frame(a);require(a.game.angles[0]==80,"slider max");
        a.releaseInputs();a.onInput(InputEvent.pointer("pointer.up",InputEvent.UP,"touch",1045,655,now));frame(a);require(a.game.phase==KitchenGame.AIM,"cancelled gesture never fires");
        a.onInput(InputEvent.pointer("pointer.down",InputEvent.DOWN,"touch",1045,655,now));a.onInput(InputEvent.pointer("pointer.up",InputEvent.UP,"touch",900,655,now));frame(a);require(a.game.phase==KitchenGame.AIM,"outside release never fires");
        require(!a.onInput(InputEvent.pointer("pointer.down",InputEvent.DOWN,"touch",Float.NaN,5,now)),"invalid pointer ignored");key(a,"confirm");require(a.game.phase==KitchenGame.FLY,"second confirm throws");
        x=a.game.shot.x;a.pause(now);now+=100000;frame(a);require(a.game.shot.x==x,"pause frozen");a.resume(now);frame(a);require(Math.abs(a.game.shot.x-x)<50,"resume no physics jump");
        finish(a.game);a.game.ammo=1;ready(a.game);a.game.setAim(80,100);key(a,"confirm");
        for(int i=0;i<700&&a.game.phase!=KitchenGame.END;i++)frame(a);require(a.game.phase==KitchenGame.END&&c.submitted==1,"submit score once");for(int i=0;i<10;i++)frame(a);require(c.submitted==1,"score not repeated");
        key(a,"confirm");require(a.game.phase==KitchenGame.MOVE&&a.game.ammo==8,"replay resets preparation");a.game.phase=KitchenGame.END;key(a,"menu");require(a.game.phase==KitchenGame.SELECT,"menu mode selection");
        a.start(now);touch(a,500,555);require(a.game.challenge==1,"touch changes challenge");touch(a,240,400);require(a.game.phase==KitchenGame.MOVE,"touch begins");
        x=a.game.px[0];touch(a,220,655);require(a.game.px[0]==x+16,"touch walk");touch(a,480,655);require(a.game.weapons[0]==1,"touch weapon");touch(a,1055,655);require(a.game.phase==KitchenGame.AIM,"touch lock");touch(a,1045,655);require(a.game.phase==KitchenGame.FLY,"touch fire");
        a.start(now);key(a,"confirm");a.onKeyDown("move.right",now);frame(a);key(a,"confirm");angle=a.game.angles[0];a.onInput(InputEvent.key("move.right",InputEvent.DOWN,"remote",5,now));frame(a);require(a.game.angles[0]==angle,"held walking direction blocked in aim");a.onKeyUp("move.right",now);key(a,"move.right");require(a.game.angles[0]==angle+1,"release enables aim direction");
        a.pause(now);a.resume(now);a.onInput(InputEvent.key("confirm",InputEvent.DOWN,"remote",8,now));frame(a);require(a.game.phase==KitchenGame.AIM,"resume repeat confirm ignored");require(c.audioCalls>0,"audio events occur");
    }
    static void previews()throws Exception{
        KitchenClashApp a=new KitchenClashApp(new Context());a.start(now);shot(a,"厨房大乱斗-首页-v0.1.4-v1");
        for(int i=0;i<KitchenGame.LEVELS.length;i++){a.game.challenge=i;a.game.begin(KitchenGame.SOLO);shot(a,"厨房大乱斗-关卡"+(i+1)+"-走位-v0.1.4-v1");solve(a.game,KitchenGame.PLATE+4);shot(a,"厨房大乱斗-关卡"+(i+1)+"-瞄准-v0.1.4-v1");}
        for(int arena=0;arena<KitchenGame.ARENAS.length;arena++){a.game.arena=arena;a.game.begin(KitchenGame.DUEL);shot(a,"厨房大乱斗-双人场地"+(arena+1)+"-v0.1.4-v1");}
        a.game.arena=0;a.game.challenge=0;a.game.begin(KitchenGame.DUEL);a.game.cycleWeapon(1);shot(a,"厨房大乱斗-双人走位-v0.1.4-v1");solve(a.game,KitchenGame.CHEF+1);shot(a,"厨房大乱斗-双人瞄准-v0.1.4-v1");a.game.fire();for(int i=0;i<30;i++)a.game.step(KitchenGame.DT);shot(a,"厨房大乱斗-擀面杖飞行-v0.1.4-v1");finish(a.game);
        a.game.phase=KitchenGame.IMPACT;a.game.age=0;a.game.px[1]=1210;a.game.py[1]=800;for(int i=0;i<400&&a.game.phase!=KitchenGame.RESPAWN;i++)a.game.step(KitchenGame.DT);shot(a,"厨房大乱斗-换位重生-v0.1.4-v1");finish(a.game);a.game.end(0,"蓝方守住了料理台");shot(a,"厨房大乱斗-双人结算-v0.1.4-v1");
    }
    static void performance(){
        KitchenClashApp a=new KitchenClashApp(new Context());a.start(now);a.game.begin(KitchenGame.SOLO);for(int i=0;i<100;i++)frame(a);
        long[] samples=new long[600];long sum=0;for(int i=0;i<samples.length;i++){long start=System.nanoTime();frame(a);samples[i]=System.nanoTime()-start;sum+=samples[i];}
        Arrays.sort(samples);System.out.println("Desktop AWT average_ms="+(sum/600.0/1000000)+" p95_ms="+(samples[570]/1000000.0)+"; not device performance");
    }
    public static void main(String[] args)throws Exception{physics();goals();movementAndWeapons();duel();input();previews();performance();require(Canvas.overflows==0,"text remains on screen");System.out.println("Kitchen checks passed: "+checks+"; television_tested=false");}
}
