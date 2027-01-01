package tv.wanban.apps.petrush;

import android.graphics.Canvas;
import android.view.KeyEvent;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.InputEvent;

public final class PetRushChecks {
    static int checks;
    static long now = 10000;
    static final Map<String,Field> fields = new HashMap<>();
    static final Map<String,Method> methods = new HashMap<>();
    static void check(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
    static Field field(String n)throws Exception {
        Field f=fields.get(n);if(f==null){f=PetRushGame.class.getDeclaredField(n);f.setAccessible(true);fields.put(n,f);}return f;
    }
    static Object get(PetRushGame g,String n)throws Exception{return field(n).get(g);}
    static int num(PetRushGame g,String n)throws Exception{return field(n).getInt(g);}
    static float val(PetRushGame g,String n)throws Exception{return field(n).getFloat(g);}
    static void set(PetRushGame g,String n,Object v)throws Exception{field(n).set(g,v);}
    static Object call(PetRushGame g,String n,Class<?>[] types,Object...args)throws Exception {
        Method m=methods.get(n);if(m==null){m=PetRushGame.class.getDeclaredMethod(n,types);m.setAccessible(true);methods.put(n,m);}return m.invoke(g,args);
    }
    static void call(PetRushGame g,String n)throws Exception{call(g,n,new Class<?>[0]);}
    static void tick(PetRushGame g,float dt)throws Exception{call(g,"update",new Class<?>[]{float.class},dt);}
    static PetRushGame game() {PetRushGame g=new PetRushGame(null);g.resetForStart(0);g.onKeyDown(23);return g;}
    static void spawn(PetRushGame g,int level)throws Exception {call(g,"spawnObstacleGroup",new Class<?>[]{int.class},level);}
    static void collide(PetRushGame g)throws Exception{call(g,"checkCollisions");}
    static void finishGroup(PetRushGame g,boolean hit)throws Exception {
        boolean[] active=(boolean[])get(g,"groupActive"),hits=(boolean[])get(g,"groupHit");
        float[] ends=(float[])get(g,"groupEndX");
        active[0]=true;hits[0]=hit;ends[0]=351f;call(g,"resolveGroups");
    }
    static void patterns()throws Exception {
        PetRushGame g=game();Set<String> patterns=new HashSet<>();
        for(int level=0;level<5;level++)for(int seed=1;seed<=1000;seed++){
            call(g,"resetRound");set(g,"rngState",seed*7919);spawn(g,level);
            int n=num(g,"obsCount"),mask=0;float tail=1340f;
            int[] lanes=(int[])get(g,"obsLane");float[] xs=(float[])get(g,"obsX");
            for(int i=0;i<n;i++){mask|=1<<lanes[i];tail=Math.max(tail,xs[i]);}
            check(n>0&&n<=6,"bounded whole group");check(mask!=7,"every group has a full safe lane");
            float interval=(float)call(g,"boxIntervalForLevel",new Class<?>[]{int.class},level);
            float free=interval-0.05f-(tail-1340f+96f)/280f;
            float travel=(level>=2?160f:320f)/900f;
            check(free>travel+0.02f,"safe transition including 50ms frame margin");
            if(level==4)check(n==6,"90 second groups contain two triple-box chains");
            patterns.add(n+":"+mask);
        }
        check(patterns.size()>=9,"multiple actual pattern variants");
        set(g,"obsCount",60);int before=num(g,"obsCount");spawn(g,4);
        check(num(g,"obsCount")==before,"full pool skips entire group");
    }
    static void rewards()throws Exception {
        PetRushGame g=game();
        for(int i=0;i<5;i++)finishGroup(g,false);
        check(num(g,"dodgeStreak")==5&&g.scoreValue()==5,"fifth group awards five points");
        call(g,"resolveGroups");check(g.scoreValue()==5,"no repeated reward");
        for(int i=0;i<5;i++)finishGroup(g,false);
        check(num(g,"bestStreak")==10&&g.scoreValue()==10,"second milestone");
        set(g,"obsCount",1);set(g,"spawningGroup",0);
        ((boolean[])get(g,"groupActive"))[0]=true;((float[])get(g,"groupEndX"))[0]=400;
        ((float[])get(g,"obsX"))[0]=400;((int[])get(g,"obsLane"))[0]=1;
        set(g,"teamSize",3);collide(g);
        check(num(g,"teamSize")==2&&num(g,"dodgeStreak")==0,"hit loses one cat and breaks streak");
        check((boolean)((boolean[])get(g,"groupHit"))[0],"hit recorded on group");
        ((float[])get(g,"groupEndX"))[0]=351;call(g,"resolveGroups");
        check(num(g,"dodgeStreak")==0&&g.scoreValue()==10,"hit group cannot count as dodge");
        check(val(g,"hitPulse")>0&&val(g,"rewardPulse")==0,"hit feedback supersedes celebration");
        g=game();spawn(g,1);
        ((float[])get(g,"groupEndX"))[0]=352;call(g,"resolveGroups");
        check(num(g,"dodgeStreak")==0,"tail remains in collision window");
        ((float[])get(g,"groupEndX"))[0]=351.9f;call(g,"resolveGroups");
        check(num(g,"dodgeStreak")==1,"tail leaving awards once");
    }
    static void fish(PetRushGame g)throws Exception {
        set(g,"fishCount",1);((float[])get(g,"fishX"))[0]=400;((int[])get(g,"fishLane"))[0]=1;collide(g);
    }
    static void food()throws Exception {
        PetRushGame g=game();fish(g);
        check(num(g,"teamSize")==2&&num(g,"fishCollected")==1&&g.scoreValue()==1,"food adds cat and point");
        check(val(g,"eatPulse")>0,"food feedback starts");
        set(g,"teamSize",12);fish(g);check(num(g,"teamSize")==12&&num(g,"fishStreak")==1,"first half fish");
        fish(g);check(num(g,"teamSize")==13&&num(g,"fishStreak")==0,"second half fish");
        set(g,"teamSize",20);fish(g);check(num(g,"teamSize")==20&&num(g,"fishCollected")==4,"full team stays bounded");
        PetRushGame other=game();set(g,"rngState",734);set(other,"rngState",734);
        call(g,"spawnParticles",new Class<?>[]{float.class,float.class,int.class},400f,405f,70);
        check(num(g,"rngState")==num(other,"rngState"),"cosmetic RNG cannot alter future obstacles");
        g=game();set(g,"elapsed",70f);fish(g);
        check(num(g,"teamSize")==1&&num(g,"fishStreak")==1,"70s low-health recovery needs two fish");
        fish(g);check(num(g,"teamSize")==2&&num(g,"fishStreak")==0,"70s second fish recruits cat");
        set(g,"elapsed",90f);fish(g);fish(g);
        check(num(g,"teamSize")==2&&num(g,"fishStreak")==2,"90s recovery needs three fish even near death");
        fish(g);check(num(g,"teamSize")==3&&num(g,"fishStreak")==0,"90s third fish recruits cat");
    }
    static void phases()throws Exception {
        PetRushGame g=game();
        float[] times={0,19.99f,20,44.99f,45,69.99f,70,89.99f,90,120,9999};
        int[] levels={0,0,1,1,2,2,3,3,4,4,4};
        for(int i=0;i<times.length;i++){
            set(g,"elapsed",times[i]);check((int)call(g,"getBoxLevel",new Class<?>[0])==levels[i],"obstacle phase boundary");
            check((int)call(g,"getFishLevel",new Class<?>[0])==levels[i],"supply follows obstacle phase");
        }
        set(g,"elapsed",90f);tick(g,0.01f);
        check(val(g,"pressurePulse")>0&&num(g,"pressureLevel")==4,"90s pressure warning");
        int previous=1;
        for(int level=2;level<=4;level++)for(int i=0;i<1000;i++){
            set(g,"obsCount",0);Arrays.fill((boolean[])get(g,"groupActive"),false);
            spawn(g,level);int next=num(g,"lastSafeLane");
            check(Math.abs(previous-next)==1,"dense groups always change to an adjacent safe lane");previous=next;
        }
    }
    // Controller follows only the next visible obstacle group, using real input
    // and production interpolation. One cat, no food: any unfair hit fails the run.
    static void steer(PetRushGame g)throws Exception {
        boolean[] active=(boolean[])get(g,"groupActive");float[] ends=(float[])get(g,"groupEndX");
        int slot=-1;float nearest=Float.MAX_VALUE;
        for(int i=0;i<active.length;i++)if(active[i]&&ends[i]>=352f&&ends[i]<nearest){slot=i;nearest=ends[i];}
        if(slot<0)return;
        int mask=0;int[] ids=(int[])get(g,"obsGroup"),lanes=(int[])get(g,"obsLane");
        for(int i=0;i<num(g,"obsCount");i++)if(ids[i]==slot)mask|=1<<lanes[i];
        int current=num(g,"currentLane"),target=-1;
        for(int i=0;i<3;i++)if((mask&(1<<i))==0&&(target<0||Math.abs(i-current)<Math.abs(target-current)))target=i;
        if(target<current)g.onKeyDown(19);else if(target>current)g.onKeyDown(20);
    }
    static void simulations()throws Exception {
        for(int seed=1;seed<=24;seed++){
            PetRushGame g=game();set(g,"rngState",seed*1117);Random r=new Random(seed);
            while(val(g,"elapsed")<300f){
                steer(g);set(g,"fishCount",0);set(g,"fishTimer",10000f);
                tick(g,0.016f+r.nextFloat()*0.034f);
                check(!g.isGameOver()&&num(g,"teamSize")==1,"five-minute safe route seed "+seed);
                check(num(g,"obsCount")<=64,"bounded obstacles");
            }
            check(num(g,"bestStreak")>100,"sustained clean passes seed "+seed);
        }
        PetRushGame g=game();
        for(int i=0;i<72000;i++){steer(g);set(g,"fishCount",0);set(g,"fishTimer",10000f);tick(g,0.05f);check(!g.isGameOver(),"one-hour route");}
        check(num(g,"bestStreak")>2000,"one hour without forced damage or group-pool exhaustion");
        System.out.println("Routes: 24 five-minute variable-frame runs + one hour, one cat, no food, no hits");
    }
    static class Context implements AppContext {
        int best=77,submissions;
        public int designWidth(){return 1280;}public int designHeight(){return 720;}
        public InputStream openAsset(String p)throws IOException{throw new FileNotFoundException(p);}
        public String saveGet(String k){return null;}public void savePut(String k,String v){}public void saveRemove(String k){}
        public int bestScore(){return best;}public void submitScore(int n){best=Math.max(best,n);submissions++;}public void playAudio(String n){}
    }
    static void lifecycle()throws Exception {
        Context ctx=new Context();PetRushApp a=new PetRushApp(ctx);a.start(now);
        Field f=PetRushApp.class.getDeclaredField("game");f.setAccessible(true);PetRushGame g=(PetRushGame)f.get(a);
        check(num(g,"bestScore")==77,"existing best retained");
        check(a.onInput(InputEvent.key("confirm",InputEvent.DOWN,"remote",now)),"current host normalized confirm");
        Canvas c=new Canvas();a.draw(c,now);
        a.pause(now);float elapsed=val(g,"elapsed");now+=90000;a.draw(c,now);
        check(val(g,"elapsed")==elapsed,"host pause freezes gameplay and feedback");
        a.resume(now);a.draw(c,now);check(val(g,"elapsed")==elapsed,"resume excludes wall time");
        now+=50;a.draw(c,now);check(val(g,"elapsed")>elapsed,"resume progresses");
        set(g,"score",88);set(g,"teamSize",1);set(g,"obsCount",1);
        ((float[])get(g,"obsX"))[0]=400;((int[])get(g,"obsLane"))[0]=1;collide(g);
        a.draw(c,now);a.draw(c,now);check(ctx.best==88&&ctx.submissions==1,"score submitted once on game over");
        a.onKeyDown("confirm",now);check(g.scoreValue()==0&&num(g,"bestStreak")==0&&val(g,"hitPulse")==0,"restart clears round feedback");
        check(a.onInput(InputEvent.key("move.up",InputEvent.DOWN,"gamepad",now)),"current host normalized gamepad event");
        check(num(g,"currentLane")==0,"semantic direction input");
        a.onInput(InputEvent.key("move.down",InputEvent.UP,"gamepad",now));
        check(num(g,"currentLane")==0,"key release cannot move");
        a.releaseInputs();
        a.stop();a.start(now);a.draw(c,now);check(num(g,"state")==0,"release and reopen");
    }
    static void shot(PetRushGame g,String name)throws Exception {
        Canvas c=new Canvas();
        // Invoke render paths directly too: production draw has a defensive catch.
        call(g,"ensureBg");call(g,"drawWorld",new Class<?>[]{Canvas.class},c);
        g.setHostPaused(true);g.draw(c,now);c.save(name);g.setHostPaused(false);
    }
    static void previews()throws Exception {
        PetRushGame g=game();set(g,"state",0);shot(g,"萌宠大暴走-01-首页-v0.1.6");
        g.onKeyDown(23);set(g,"teamSize",16);spawn(g,4);
        float[] xs=(float[])get(g,"obsX");for(int i=0;i<num(g,"obsCount");i++)xs[i]-=500;
        set(g,"fishCount",3);float[] fx=(float[])get(g,"fishX");int[] fl=(int[])get(g,"fishLane");
        for(int i=0;i<3;i++){fx[i]=620+i*160;fl[i]=i;}
        set(g,"score",42);set(g,"fishCollected",32);set(g,"dodgeStreak",9);set(g,"bestStreak",9);
        shot(g,"萌宠大暴走-02-猫群换道-v0.1.6");
        set(g,"dodgeStreak",10);set(g,"bestStreak",10);set(g,"rewardPulse",1.2f);
        shot(g,"萌宠大暴走-03-连躲奖励-v0.1.6");
        set(g,"rewardPulse",0f);set(g,"eatPulse",0.4f);set(g,"fishPopY",405f);
        shot(g,"萌宠大暴走-04-吃鱼反馈-v0.1.6");
        set(g,"eatPulse",0f);set(g,"hitPulse",0.22f);set(g,"hitY",405f);set(g,"dodgeStreak",0);
        shot(g,"萌宠大暴走-05-受撞反馈-v0.1.6");
        set(g,"hitPulse",0f);set(g,"state",3);set(g,"elapsed",164f);set(g,"bestScore",77);
        shot(g,"萌宠大暴走-06-结算-v0.1.6");
        g=game();set(g,"elapsed",90f);set(g,"teamSize",10);set(g,"fishStreak",2);
        set(g,"pressureLevel",4);set(g,"pressurePulse",2f);
        spawn(g,4);for(int i=0;i<num(g,"obsCount");i++)((float[])get(g,"obsX"))[i]-=500;
        shot(g,"萌宠大暴走-07-90秒高压箱阵-v0.1.6");
        check(Canvas.overflows==0,"all rendered text fits television viewport");
    }
    public static void main(String[] args)throws Exception {
        patterns();rewards();food();phases();simulations();lifecycle();previews();
        System.out.println("PASS: "+checks+" assertions; patterns, reachability, rewards, recovery phases, current host SDK input/lifecycle and seven previews");
    }
}
