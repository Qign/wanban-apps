package tv.wanban.apps.rhythmcatch;

import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.Shader;
import java.io.InputStream;
import java.lang.reflect.*;
import java.util.*;
import tv.wanban.sdk.*;

/** Tests run the shipped game code, using reflection only to arrange deterministic scenes. */
public final class RhythmCatchChecks {
    private static int checks;
    private static final Canvas canvas = new Canvas();
    private static final class Context implements AppContext {
        int best=123; final Map<String,String> saves=new HashMap<>();
        final List<String> sounds=new ArrayList<>();
        public int designWidth(){return 1280;}public int designHeight(){return 720;}
        public InputStream openAsset(String name){return null;}
        public String saveGet(String key){return saves.get(key);}
        public void savePut(String key,String value){saves.put(key,value);}
        public void saveRemove(String key){saves.remove(key);}
        public int bestScore(){return best;}public void submitScore(int score){best=Math.max(best,score);}
        public void playAudio(String name){sounds.add(name);}
    }
    private static void ok(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
    private static Object get(Object o,String name)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    private static void set(Object o,String name,Object value)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);f.set(o,value);}
    private static float num(Object o,String name)throws Exception{return ((Number)get(o,name)).floatValue();}
    private static Object call(Object o,String name,Object...args)throws Exception{
        for(Method m:o.getClass().getDeclaredMethods())if(m.getName().equals(name)&&m.getParameterCount()==args.length){
            m.setAccessible(true);try{return m.invoke(o,args);}catch(InvocationTargetException e){throw new RuntimeException(name,e.getCause());}}
        throw new NoSuchMethodException(name);
    }
    @SuppressWarnings("unchecked") private static List<Object> list(Object o,String name)throws Exception{return (List<Object>)get(o,name);}
    @SuppressWarnings({"unchecked","rawtypes"}) private static Object item(Object game,String type,float x,float y)throws Exception{
        Class<?> cls=Class.forName(game.getClass().getName()+"$Item");
        Constructor<?> c=cls.getDeclaredConstructor();c.setAccessible(true);Object it=c.newInstance();
        Class<? extends Enum> types=(Class<? extends Enum>)Class.forName(game.getClass().getName()+"$ItemType");
        set(it,"type",Enum.valueOf(types,type));set(it,"x",x);set(it,"y",y);set(it,"r",36f);set(it,"vy",540f);
        return it;
    }
    private static RhythmCatchApp game(Context c)throws Exception{
        RhythmCatchApp g=new RhythmCatchApp(c);g.start(1000);((Random)get(g,"rnd")).setSeed(112233);return g;
    }
    private static void key(RhythmCatchApp g,String key,long now){g.onKeyDown(key,now);g.onKeyUp(key,now);}
    private static boolean pointer(RhythmCatchApp g,String action,int phase,float x,float y,long now){
        return g.onInput(InputEvent.pointer(action,phase,"touch",x,y,now));
    }
    private static void tap(RhythmCatchApp g,float x,float y,long now){
        pointer(g,"pointer.down",InputEvent.DOWN,x,y,now);pointer(g,"pointer.up",InputEvent.UP,x,y,now+1);
    }
    private static void tick(RhythmCatchApp g,int count)throws Exception{for(int i=0;i<count;i++)call(g,"tick",1f/120f);}

    private static void touchAndLifecycle()throws Exception{
        Context c=new Context();c.saves.put("achievements","score100,combo20");c.saves.put("specials","ice");
        RhythmCatchApp g=game(c);
        ok(((Set<?>)get(g,"unlocked")).contains("combo20"),"old achievements retained");
        ok(num(g,"highScore")==123,"old score retained");
        ok(!pointer(g,"pointer.down",0,-1,100,1000),"letterbox rejected");
        ok(!pointer(g,"pointer.down",0,Float.NaN,100,1000),"invalid coordinate rejected");
        pointer(g,"pointer.down",0,640,360,1000);ok(num(g,"state")==0,"start waits for release");
        pointer(g,"pointer.up",1,640,360,1001);ok(num(g,"state")==1,"touch starts");
        ok(c.sounds.equals(Arrays.asList("start.wav")),"one start cue");
        pointer(g,"pointer.down",0,950,450,1100);tick(g,12);
        float x=num(g,"playerX");ok(x>1000&&x<1101,"touch uses original movement speed");
        pointer(g,"pointer.move",2,0,450,1200);tick(g,120);
        ok(Math.abs(num(g,"playerX")-226)<.01,"left edge clamp");
        pointer(g,"pointer.move",2,2000,450,1300);tick(g,240);
        ok(Math.abs(num(g,"playerX")-1694)<.01,"right edge clamp");
        pointer(g,"pointer.up",1,1200,450,1400);x=num(g,"playerX");tick(g,20);
        ok(num(g,"playerX")==x,"finger release stops movement");
        tap(g,1133,580,1500);ok((Boolean)get(g,"magnetActive"),"touch skill activates magnet");
        ok(c.sounds.contains("magnet.wav"),"magnet cue");
        set(g,"energy",100);tap(g,1133,580,1600);ok(num(g,"energy")==0,"touch skill releases shock");
        ok(c.sounds.contains("shock.wav"),"shock cue");
        set(g,"energy",100);pointer(g,"pointer.down",0,1133,580,1700);pointer(g,"pointer.up",1,900,550,1701);
        ok(num(g,"energy")==100,"leaving skill hit area cancels tap");
        g.onKeyDown("move.left",1800);pointer(g,"pointer.down",0,800,450,1801);
        g.pause(1802);float time=num(g,"gameTime");x=num(g,"playerX");int cues=c.sounds.size();
        g.draw(canvas,60000);ok(num(g,"gameTime")==time&&num(g,"playerX")==x,"pause freezes simulation");
        ok(c.sounds.size()==cues,"pause emits no cues");
        g.resume(60000);g.draw(canvas,60016);ok(num(g,"playerX")==x,"resume clears held controls");
        ok(!pointer(g,"pointer.up",1,800,450,60017),"release after pause cannot trigger old gesture");
        g.onKeyDown("confirm",60100);g.onKeyDown("confirm",60101);ok(num(g,"energy")==0,"held confirm fires once");
        set(g,"energy",100);g.onKeyDown("confirm",60102);ok(num(g,"energy")==100,"repeat ignored until key up");
        g.onKeyUp("confirm",60103);g.onKeyDown("confirm",60104);ok(num(g,"energy")==0,"fresh confirm works");
        g.releaseInputs();g.stop();cues=c.sounds.size();g.draw(canvas,70000);g.onKeyDown("confirm",70001);
        ok(c.sounds.size()==cues,"stopped game silent");
        ok(list(g,"items").isEmpty()&&list(g,"particles").isEmpty(),"exit releases objects");
        g.stop();ok(num(g,"freeParticles")==160,"repeat stop is safe");
        g.start(80000);tap(g,640,360,80001);ok(num(g,"state")==1,"session can restart");
        pointer(g,"pointer.down",0,900,450,80010);call(g,"endGame","time");
        pointer(g,"pointer.up",1,900,450,80011);ok(num(g,"state")==3,"in-flight drag cannot restart game over");
        tap(g,640,360,80100);ok(num(g,"state")==1,"new touch restarts after game over");
        g.pause(80102);g.draw(canvas,999999);g.resume(999999);
        g.draw(canvas,1000007);ok(num(g,"gameTime")<.02,"long pause never catches up");
    }

    private static void soundsAndRules()throws Exception{
        Context c=new Context();RhythmCatchApp g=game(c);key(g,"confirm",1000);
        call(g,"spawnItem");
        for(int i=0;i<36;i++)call(g,"handleCatch",item(g,"NORMAL",960,950));
        ok(num(g,"bestCombo")==36,"combo rules retained");
        for(int i=0;i<12;i++)ok(c.sounds.contains(String.format(java.util.Locale.ROOT,"catch-%02d.wav",i)),"12 chromatic catch notes");
        for(String type:new String[]{"GOLD","LIGHTNING","ICE","RAINBOW","BLACKHOLE"})call(g,"handleCatch",item(g,type,960,950));
        call(g,"activateMagnet");set(g,"energy",100);call(g,"releaseShock");
        call(g,"handleCatch",item(g,"BOMB",960,950));ok(num(g,"lives")==2&&num(g,"combo")==0,"bomb rules");
        call(g,"endGame","time");
        ok(new HashSet<>(c.sounds).size()==26,"all 26 cues reachable");
        ok(c.best>=123&&c.saves.get("specials").contains("blackhole"),"persistent score and collections");
        int count=c.sounds.size();call(g,"endGame","time");ok(c.sounds.size()==count,"game over cue once");
        for(int stage=0;stage<3;stage++)ok(((Integer)call(g,"getBPM",stage*20f))==100+stage*20,"original stage tempo");
        // Repeated shocks at peak particle load must stay bounded and recyclable.
        g=game(new Context());key(g,"confirm",1000);
        Set<Object> known=Collections.newSetFromMap(new IdentityHashMap<>());
        known.addAll(Arrays.asList((Object[])get(g,"particlePool")));
        for(int i=0;i<500;i++){
            call(g,"spawnParticles",960f,930f,0xFF38E8FF,160);set(g,"energy",100);call(g,"releaseShock");
            ok(list(g,"particles").size()<=160,"particle cap includes shock ring");
            for(Object p:list(g,"particles"))ok(known.contains(p),"particles reuse original pool");
            call(g,"updateParticles",1f);
            ok(list(g,"particles").isEmpty()&&num(g,"freeParticles")==160,"all particles recycled");
        }
    }

    private static String simulate(int fps)throws Exception{
        Context c=new Context();RhythmCatchApp g=game(c);key(g,"confirm",1000);set(g,"lives",999);
        g.onKeyDown("move.right",1000);
        for(int frame=1;frame<=fps*10;frame++)g.draw(canvas,1000+Math.round(frame*1000.0/fps));
        ok(Math.abs(num(g,"gameTime")-10)<.003,"wall time at "+fps+" FPS");
        ok(num(g,"playerX")==1694,"movement edge at "+fps+" FPS");
        StringBuilder state=new StringBuilder();
        for(String name:new String[]{"score","combo","energy","lives"})state.append(get(g,name)).append('|');
        for(Object it:list(g,"items"))state.append(get(it,"type")).append(':').append(Math.round(num(it,"y")*10)).append('|');
        state.append(c.sounds);
        return state.toString();
    }

    private static void renderAllocationsAndPreviews()throws Exception{
        Context c=new Context();RhythmCatchApp g=game(c);key(g,"confirm",1000);set(g,"touchMode",true);
        for(String type:new String[]{"NORMAL","GOLD","BOMB","LIGHTNING","ICE","RAINBOW","BLACKHOLE"}){
            call(g,"spawnItem");Object it=list(g,"items").get(list(g,"items").size()-1);
            Object sample=item(g,type,260+list(g,"items").size()*200,480);
            for(String field:new String[]{"type","x","y","r"})set(it,field,get(sample,field));
        }
        set(g,"edgePulse",1.2f);set(g,"milestone20",true);
        int shaders=Shader.creations,paths=Path.creations;
        for(int i=0;i<1000;i++)call(g,"render",canvas);
        ok(Shader.creations==shaders&&Path.creations==paths,"cached render allocates no gradients or paths");
        PreviousRhythmCatchApp old=new PreviousRhythmCatchApp(new Context());old.start(1000);call(old,"startGame");
        for(String type:new String[]{"NORMAL","GOLD","BOMB","LIGHTNING","ICE","RAINBOW","BLACKHOLE"})list(old,"items").add(item(old,type,900,450));
        set(old,"edgePulse",1.2f);shaders=Shader.creations;paths=Path.creations;
        for(int i=0;i<1000;i++)call(old,"render",canvas);
        System.out.println("Render allocation comparison / 1000 frames: old shaders="+(Shader.creations-shaders)+", old paths="+(Path.creations-paths)+"; new shaders=0, new paths=0");
        Canvas.raster=true;
        RhythmCatchApp ready=game(c);ready.draw(canvas,1000);canvas.save("01-开始页-桌面模拟");
        g.draw(canvas,1000);canvas.save("02-触屏接物与技能-桌面模拟");
        set(g,"energy",100);set(g,"combo",30);set(g,"score",288);set(g,"milestone30",true);set(g,"bombFreeze",1.5f);
        g.draw(canvas,1000);canvas.save("03-连击与冲击就绪-桌面模拟");
        call(g,"endGame","time");g.draw(canvas,1000);canvas.save("04-结算页-桌面模拟");
        Canvas.raster=false;
    }

    private static void completeRounds()throws Exception{
        for(int seed=0;seed<80;seed++){
            Context c=new Context();RhythmCatchApp g=game(c);((Random)get(g,"rnd")).setSeed(seed);
            key(g,"confirm",1000);set(g,"lives",999);
            long now=1000;Random actions=new Random(seed);
            while(num(g,"state")==1){
                if(actions.nextInt(5)==0){g.releaseInputs();g.onKeyDown(actions.nextBoolean()?"move.left":"move.right",now);}
                if(actions.nextInt(70)==0)key(g,"confirm",now);
                now+=16+actions.nextInt(70);g.draw(canvas,now);
                ok(list(g,"particles").size()+num(g,"freeParticles")==160,"particle ownership invariant");
                ok(list(g,"items").size()+num(g,"freeItems")==32,"item ownership invariant");
                ok(list(g,"trail").size()+num(g,"freeTrail")==14,"trail ownership invariant");
            }
            ok(num(g,"gameTime")==60,"round ends after 60 simulated seconds");
            ok(Collections.frequency(c.sounds,"end.wav")==1,"one end sound per round");
            g.stop();ok(num(g,"freeItems")==32&&num(g,"freeParticles")==160&&num(g,"freeTrail")==14,"complete round recycles every object");
        }
    }

    public static void main(String[] args)throws Exception{
        touchAndLifecycle();soundsAndRules();
        String s=simulate(30);ok(s.equals(simulate(60)),"30/60 FPS deterministic parity");
        ok(s.equals(simulate(120)),"30/120 FPS deterministic parity");
        completeRounds();renderAllocationsAndPreviews();
        System.out.println("Rhythm Catch 0.1.2: "+checks+" assertions passed; touch, sound events, pools, lifecycle, persistence, tempo and 30/60/120 FPS parity");
    }
}
