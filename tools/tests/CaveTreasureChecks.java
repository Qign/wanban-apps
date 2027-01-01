package tv.wanban.apps.cavetreasure;

import android.graphics.Canvas;
import java.io.*;
import java.util.*;
import tv.wanban.sdk.*;

public final class CaveTreasureChecks {
    static int checks;
    static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    static void tap(CaveTreasureApp app,String action){app.onKeyDown(action,0);app.onKeyUp(action,0);}
    static void input(CaveEngine e,char key){if(key=='X')e.confirm();else e.move("URDL".indexOf(key));}
    static void input(CaveTreasureApp app,char key){tap(app,key=='X'?"confirm":new String[]{"move.up","move.right","move.down","move.left"}["URDL".indexOf(key)]);}
    static String signature(CaveEngine e){return Arrays.toString(e.tiles)+Arrays.toString(e.loot)+Arrays.toString(e.threshold);}
    static final class Context implements AppContext {
        int best=190,submissions;
        public int designWidth(){return 1280;}public int designHeight(){return 720;}
        public InputStream openAsset(String name)throws IOException{throw new FileNotFoundException(name);}
        public String saveGet(String s){return null;}public void savePut(String k,String v){}public void saveRemove(String s){}
        public int bestScore(){return best;}public void submitScore(int n){best=Math.max(best,n);submissions++;}public void playAudio(String s){}
    }
    static CaveEngine fixture(int x,int y){
        CaveEngine e=new CaveEngine();Arrays.fill(e.tiles,CaveEngine.WALL);Arrays.fill(e.loot,0);Arrays.fill(e.threshold,0);
        for(int yy=1;yy<8;yy++)for(int xx=1;xx<14;xx++)e.tiles[yy*15+xx]=CaveEngine.FLOOR;
        e.x=x;e.y=y;e.state=CaveEngine.PLAY;e.commission=0;return e;
    }
    static void rules(){
        CaveEngine e=fixture(1,4);check(e.returnCost()==0&&e.remaining==40&&e.bombs==1,"starting rules preserved");
        e.move(3);check(e.remaining==40&&e.actions==0,"wall costs nothing");
        e.loot[91]=1;e.move(2);e.move(2);check(e.bag==0,"walking does not auto dig");e.confirm();
        check(e.bag==80&&e.weight==1&&e.remaining==37,"gold dig costs one");e.confirm();check(e.remaining==37,"empty dig free");
        e.move(0);e.move(0);check(e.state==CaveEngine.ESCAPED&&e.banked()==80&&e.remaining==35,"entrance banks loot");
        e=fixture(11,6);e.loot[e.index()]=3;e.weight=4;check(!e.confirm()&&e.remaining==40,"overweight attempt atomic");
        e.weight=3;e.confirm();check(e.weight==6&&e.bag==420,"ruby capacity");
        e=fixture(7,6);e.loot[e.index()]=2;e.confirm();check(e.weight==2&&e.bag==190,"emerald capacity");
        e=fixture(3,4);e.tiles[64]=CaveEngine.ROCK;e.move(1);check(e.remaining==40&&e.x==3,"bump aims without cost");
        e.confirm();check(e.bombs==0&&e.tiles[64]==0&&e.remaining==39,"one-action explosive opens wall");
        e.x=7;e.tiles[68]=CaveEngine.ROCK;e.move(1);check(!e.confirm()&&e.remaining==39,"single explosive only");
        e=fixture(3,7);e.tiles[109]=CaveEngine.RUBBLE;e.move(1);e.move(3);e.move(1);check(e.remaining==33,"rubble costs three on each crossing");
        e=fixture(6,3);e.tiles[52]=CaveEngine.CRACK;e.threshold[52]=18;e.remaining=19;e.move(1);
        check(e.state==CaveEngine.LOST&&e.tiles[e.index()]==CaveEngine.SEALED,"crack collapses at advertised threshold");
        e=fixture(7,3);e.tiles[52]=CaveEngine.CRACK;e.threshold[52]=18;e.remaining=19;e.move(2);
        check(e.state==CaveEngine.PLAY&&e.tiles[52]==CaveEngine.SEALED,"leaving on collapse action survives");
        e=fixture(1,5);e.remaining=1;e.bag=420;e.move(0);check(e.state==CaveEngine.ESCAPED&&e.remaining==0&&e.banked()==420,"last action home wins");
        e=fixture(1,6);e.loot[e.index()]=1;e.remaining=1;e.confirm();check(e.state==CaveEngine.LOST&&e.banked()==0,"last action dig loses treasure");
        e=fixture(3,7);e.tiles[109]=CaveEngine.RUBBLE;e.remaining=2;e.move(1);check(e.state==CaveEngine.LOST&&e.remaining==0,"rubble cannot overspend");
    }
    static void randomMaps(){
        Set<String> layouts=new HashSet<>(),treasures=new HashSet<>();int fallback=0,totalAttempts=0,maxAttempts=0;long began=System.nanoTime();
        CaveEngine e=new CaveEngine(),same=new CaveEngine();
        for(int seed=0;seed<512;seed++){
            e.reset(seed);totalAttempts+=e.generationAttempts;maxAttempts=Math.max(maxAttempts,e.generationAttempts);if(e.generationAttempts==161)fallback++;
            layouts.add(Arrays.toString(e.tiles));treasures.add(Arrays.toString(e.loot));
            int[] counts=new int[6],minerals=new int[4];int[] depth=CaveMap.distances(e.tiles,61,-1);
            for(int i=0;i<135;i++){
                int x=i%15,y=i/15;counts[e.tiles[i]]++;minerals[e.loot[i]]++;
                if(x==0||x==14||y==0||y==8)check(e.tiles[i]==CaveEngine.WALL,"closed boundary");
                if(e.tiles[i]!=CaveEngine.WALL&&e.tiles[i]!=CaveEngine.ROCK)check(depth[i]<999,"all walkable cells connected");
                if(e.loot[i]>0){
                    check(e.tiles[i]==CaveEngine.FLOOR,"treasure never hidden in hazard or wall");
                    String route=CaveMap.bankRoute(e.tiles,e.threshold,i);check(route!=null,"every treasure has a safe no-bomb round trip, seed "+seed);
                    if(seed<48){
                        same.reset(seed);for(char k:route.toCharArray())input(same,k);
                        check(same.state==CaveEngine.ESCAPED&&same.bag==CaveEngine.VALUE[e.loot[i]],"generation witness replays real rules");
                    }
                }
            }
            check(minerals[1]==3&&minerals[2]==2&&minerals[3]==2,"fixed treasure budget");
            check(counts[CaveEngine.ROCK]==2&&counts[CaveEngine.RUBBLE]==2&&counts[CaveEngine.CRACK]==2,"fixed hazard budget");
            check(e.tiles[61]==0&&e.loot[61]==0&&e.tiles[76]==0,"safe entrance and first step");
            if(seed<64){String sig=signature(e);e.bag=690;e.remaining=3;e.bombs=0;e.reset();check(sig.equals(signature(e))&&e.bag==0&&e.bombs==1&&e.remaining==40,"same seed retry fully resets");}
        }
        check(layouts.size()>500&&treasures.size()>500,"layout and loot both change across seeds");
        check(fallback<5,"normal generation does not depend on fallback");
        CaveMap.safeFallback(e.tiles,e.loot,e.threshold);
        for(int i=0;i<135;i++)if(e.loot[i]>0){
            String route=CaveMap.bankRoute(e.tiles,e.threshold,i);check(route!=null,"bounded fallback has a safe trip for every treasure");
            CaveMap.safeFallback(same.tiles,same.loot,same.threshold);same.x=1;same.y=4;same.remaining=40;same.state=CaveEngine.PLAY;same.bag=0;same.weight=0;
            for(char key:route.toCharArray())input(same,key);
            check(same.state==CaveEngine.ESCAPED&&same.bag==CaveEngine.VALUE[e.loot[i]],"fallback witnesses match actual rules");
        }
        System.out.println("512 maps: "+layouts.size()+" layouts, "+treasures.size()+" loot arrangements, "+fallback+" fallbacks, attempts avg "+(totalAttempts/512.0)+", max "+maxAttempts+", elapsed "+((System.nanoTime()-began)/1000000)+" ms");
    }
    // Time-expanded reachability is independent from production Dijkstra.
    static int oracle(CaveEngine e){
        boolean[][] can=new boolean[406][135];can[0][e.index()]=true;
        for(int t=0;t<406;t++)for(int i=0;i<135;i++)if(can[t][i]){
            if(i==61)return t;
            for(int d=0;d<4;d++){int x=i%15+CaveEngine.DX[d],y=i/15+CaveEngine.DY[d];if(x<0||x>=15||y<0||y>=9)continue;
                int j=y*15+x;if(e.solid(j))continue;int nt=t+e.stepCost(j);
                if(nt>=406||e.tiles[j]==CaveEngine.CRACK&&e.remaining-nt<=e.threshold[j])continue;can[nt][j]=true;
            }
        }return -1;
    }
    static void returnOracle(){
        CaveEngine e=new CaveEngine();
        for(int seed=0;seed<12;seed++)for(int rem:new int[]{40,27,19,11,5}){
            e.reset(seed);e.remaining=rem;
            for(int i=0;i<135;i++)if(e.tiles[i]==CaveEngine.CRACK&&rem<=e.threshold[i])e.tiles[i]=CaveEngine.SEALED;
            for(int i=0;i<135;i++)if(!e.solid(i)){e.x=i%15;e.y=i/15;check(e.returnCost()==oracle(e),"random-map return forecast matches independent oracle");}
        }
    }
    static void commissions()throws Exception{
        CaveEngine e=new CaveEngine();int[] frequencies=new int[CaveCommission.NEED.length];
        Context ctx=new Context();CaveTreasureApp app=new CaveTreasureApp(ctx);app.start(0);Canvas c=new Canvas();
        for(int seed=0;seed<512;seed++){
            e.reset(seed);int order=e.commission;frequencies[order]++;
            String route=CaveCommission.route(e.tiles,e.loot,e.threshold,order);
            check(route!=null,"selected order has a delivery witness, seed "+seed);
            int reward=CaveCommission.REWARD[order];
            for(char key:route.toCharArray()){
                input(e,key);
                check(e.state!=CaveEngine.LOST,"order witness survives actual cave closures");
                check(e.weight<=6,"commission respects real bag capacity");
                if(e.state==CaveEngine.PLAY)check(e.commissionBonus()==0&&e.banked()==0,"ready order is never paid inside cave");
            }
            check(e.state==CaveEngine.ESCAPED&&e.commissionReady()&&e.commissionBonus()==reward&&e.banked()==e.bag+reward,"delivery adds exactly one order reward");
            e.reset();check(e.commission==order&&!e.commissionReady()&&e.commissionBonus()==0,"same map keeps order and resets progress");
            if(frequencies[order]==1){
                app.engine.reset(seed);app.draw(c,0);c.save("矿洞探宝-委托"+order+"-开局-v0.2.2");
            }
            if(seed==202){
                app.engine.reset(seed);boolean shot=false;int before=ctx.submissions;
                for(char key:route.toCharArray()){
                    input(app,key);
                    if(!shot&&app.engine.commissionReady()&&app.engine.state==CaveEngine.PLAY){app.draw(c,0);c.save("矿洞探宝-委托集齐待带出-v0.2.2");shot=true;}
                }
                check(shot&&ctx.submissions==before+1&&ctx.best==app.engine.banked(),"input-only order delivery submits total score once");
                app.draw(c,0);c.save("矿洞探宝-委托交付结算-v0.2.2");
                app.stop();check(ctx.submissions==before+1,"stop cannot double-pay commission");
                tap(app,"move.up");check(app.engine.commission==order&&!app.engine.commissionReady(),"remote same-map retry resets order progress");
            }
        }
        for(int n:frequencies)check(n>0,"all six orders occur in generated caves");
        e=fixture(2,4);e.commission=0;e.loot[e.index()]=1;e.confirm();e.move(3);
        check(e.state==CaveEngine.ESCAPED&&e.bag==80&&e.banked()==80&&e.commissionBonus()==0,"unfinished optional order never penalizes loot");
        e=fixture(2,4);e.commission=3;e.loot[e.index()]=3;e.confirm();
        check(e.commissionReady()&&e.banked()==0&&e.commissionBonus()==0,"collecting all cargo only marks order ready");
        e.remaining=1;e.move(1);check(e.state==CaveEngine.LOST&&e.banked()==0&&e.commissionBonus()==0,"collapse forfeits ready order too");
        e=fixture(1,5);e.commission=3;e.collected[3]=1;e.bag=420;e.weight=3;e.remaining=1;e.move(0);
        check(e.state==CaveEngine.ESCAPED&&e.banked()==520,"last legal step home awards order");
        e=fixture(1,4);e.confirm();check(e.banked()==0&&e.commissionBonus()==0,"empty retreat cannot farm order rewards");
        Arrays.fill(e.loot,0);check(CaveCommission.route(e.tiles,e.loot,e.threshold,3)==null,"missing order cargo rejected");
        e.loot[62]=3;e.tiles[62]=CaveEngine.WALL;check(CaveCommission.route(e.tiles,e.loot,e.threshold,3)==null,"unreachable cargo rejected");
        // Ready order failure screen, sealed road, and all input reset paths.
        app.engine.reset(202);app.engine.commission=3;app.engine.collected[3]=1;app.engine.bag=420;app.engine.weight=3;
        app.engine.x=1;app.engine.y=6;app.engine.remaining=1;app.engine.tiles[91]=CaveEngine.FLOOR;app.engine.tiles[92]=CaveEngine.FLOOR;
        tap(app,"move.right");check(app.engine.state==CaveEngine.LOST,"ready order failure fixture");app.draw(c,0);c.save("矿洞探宝-委托失败不发奖-v0.2.2");
        app.engine.reset(202);for(int i=0;i<135;i++)if(app.engine.tiles[i]==CaveEngine.CRACK)app.engine.tiles[i]=CaveEngine.SEALED;
        app.engine.revision++;app.draw(c,0);c.save("矿洞探宝-已塌方路口辨识-v0.2.2");
        app.engine.reset(202);
        for(int i=0;i<20;i++){app.onKeyDown("move.down",0);int rem=app.engine.remaining;app.pause(0);app.resume(1000000);app.onKeyDown("move.up",1000000);check(app.engine.remaining<rem||app.engine.state==CaveEngine.ESCAPED,"pause clears held input without paired up");app.releaseInputs();if(app.engine.state!=CaveEngine.PLAY)tap(app,"move.up");}
        check(Canvas.overflows==0,"all commission UI text stays in viewport");
        System.out.println("512 deliverable orders replayed; distribution "+Arrays.toString(frequencies));
    }
    static void lifecycleAndScreens()throws Exception{
        Context ctx=new Context();CaveTreasureApp app=new CaveTreasureApp(ctx);app.start(0);Canvas c=new Canvas();
        app.engine.reset(2027);app.engine.state=CaveEngine.TITLE;app.draw(c,0);c.save("矿洞探宝-01-随机矿洞首页-v0.2.2");
        app.pause(0);tap(app,"confirm");check(app.engine.state==CaveEngine.TITLE,"paused title cannot start");app.resume(0);
        app.onKeyDown("confirm",0);long seed=app.engine.seed;app.onKeyDown("confirm",0);check(app.engine.state==CaveEngine.PLAY,"held start cannot evacuate");app.onKeyUp("confirm",0);
        app.engine.reset(2027);app.draw(c,0);c.save("矿洞探宝-02-随机矿洞2027-v0.2.2");
        app.onKeyDown("move.down",0);app.onKeyDown("move.down",0);check(app.engine.remaining==39&&app.engine.y==5,"one press one step");app.onKeyUp("move.down",0);
        app.onInput(InputEvent.key("move.down",InputEvent.DOWN,"remote",1,0));check(app.engine.remaining==39,"normalized repeat ignored");
        app.pause(0);tap(app,"move.down");app.draw(c,999999);check(app.engine.remaining==39,"pause and elapsed time free");app.resume(999999);
        for(int n:new int[]{7,88}){app.engine.reset(n);app.draw(c,0);c.save("矿洞探宝-随机矿洞"+n+"-v0.2.2");}
        app.engine.reset(2027);int goal=-1;for(int i=0;i<135;i++)if(app.engine.loot[i]==3){goal=i;break;}
        String route=CaveMap.bankRoute(app.engine.tiles,app.engine.threshold,goal);check(route!=null,"deep route exists");boolean shot=false;
        for(char key:route.toCharArray()){
            input(app,key);
            if(!shot&&app.engine.bag>0&&app.engine.state==CaveEngine.PLAY){app.draw(c,0);c.save("矿洞探宝-05-实战深层挖宝-v0.2.2");shot=true;}
        }
        check(app.engine.state==CaveEngine.ESCAPED&&ctx.submissions==1&&ctx.best==app.engine.banked()&&app.engine.bag==420,"deep input-only trip banks highest score");
        app.draw(c,0);c.save("矿洞探宝-06-实战撤离与重试-v0.2.2");app.stop();check(ctx.submissions==1,"stop does not submit twice");
        String fingerprint;app.engine.reset(2027);fingerprint=signature(app.engine);app.engine.state=CaveEngine.LOST;
        tap(app,"move.up");check(app.engine.seed==2027&&fingerprint.equals(signature(app.engine))&&app.engine.remaining==40,"up retries same map");
        app.engine.state=CaveEngine.LOST;tap(app,"confirm");check(app.engine.seed!=2027&&!fingerprint.equals(signature(app.engine)),"OK explores a different cave");
        app.engine.state=CaveEngine.LOST;tap(app,"move.left");check(app.engine.state==CaveEngine.TITLE,"left returns home");tap(app,"confirm");
        check(app.engine.state==CaveEngine.PLAY,"home starts a new map");
        app.engine.remaining=1;app.engine.x=1;app.engine.y=6;app.engine.tiles[91]=0;app.engine.loot[91]=1;tap(app,"confirm");
        check(app.engine.state==CaveEngine.LOST&&ctx.submissions==1,"failure does not submit");
        app.draw(c,0);c.save("矿洞探宝-07-随机矿洞塌方-v0.2.2");
        tap(app,"move.up");app.pause(0);app.draw(c,0);c.save("矿洞探宝-08-暂停-v0.2.2");
        check(!app.onKeyDown("cancel",0)&&!app.onKeyDown("menu",0),"host owns back and menu");check(Canvas.overflows==0,"all text in viewport");
    }
    static void randomPlay(){
        CaveEngine e=new CaveEngine();Random rng=new Random(18);int won=0,lost=0;
        for(int run=0;run<150;run++){
            e.reset(run+9000);for(int action=0;action<400&&e.state==CaveEngine.PLAY;action++){
                int k=rng.nextInt(6);if(k<4)e.move(k);else e.confirm();
                check(e.weight>=0&&e.weight<=6&&e.remaining>=0&&e.bombs>=0&&e.bombs<=1,"bounds during random play");
                check(e.bag==e.collected[1]*80+e.collected[2]*190+e.collected[3]*420,"loot conservation");
                check(e.state!=CaveEngine.PLAY||!e.solid(e.index()),"live player never stands in collapse");
            }
            if(e.state==CaveEngine.ESCAPED)won++;if(e.state==CaveEngine.LOST)lost++;
        }
        check(won>0&&lost>0,"random play covers both outcomes");System.out.println("random play: "+won+" escaped, "+lost+" collapsed");
    }
    public static void main(String[] args)throws Exception{rules();randomMaps();returnOracle();randomPlay();lifecycleAndScreens();commissions();System.out.println("CaveTreasure checks passed: "+checks);}
}
