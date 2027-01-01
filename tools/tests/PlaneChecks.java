package tv.wanban.apps.plane;

import android.graphics.Canvas;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import tv.wanban.sdk.AppContext;

public final class PlaneChecks {
    static int checks;static long now=10000;
    static void check(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
    static Object get(Object o,String n)throws Exception{Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o);}
    static void set(Object o,String n,Object v)throws Exception{Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);f.set(o,v);}
    static Object call(Object o,String n,Class<?>[] types,Object...args)throws Exception {Method m=o.getClass().getDeclaredMethod(n,types);m.setAccessible(true);return m.invoke(o,args);}
    @SuppressWarnings("unchecked") static ArrayList<Object> list(Object o,String n)throws Exception{return (ArrayList<Object>)get(o,n);}
    static class Context implements AppContext {
        Map<String,String> saves=new HashMap<>();int best;boolean failWrite,failRemove;
        public int designWidth(){return 1280;}public int designHeight(){return 720;}
        public InputStream openAsset(String p)throws IOException{throw new FileNotFoundException(p);}
        public String saveGet(String k){return saves.get(k);}public void savePut(String k,String v){if(failWrite)throw new IllegalStateException();saves.put(k,v);}
        public void saveRemove(String k){if(failRemove)throw new IllegalStateException();saves.remove(k);}
        public int bestScore(){return best;}public void submitScore(int s){best=Math.max(s,best);}public void playAudio(String p){}
    }
    static PlaneWarsApp app(Context ctx){PlaneWarsApp a=new PlaneWarsApp(ctx);a.start(now);return a;}
    static void tap(PlaneWarsApp a,String s){a.onKeyDown(s,now);a.onKeyUp(s,now);}
    static void shot(PlaneWarsApp a,String name)throws Exception{Canvas c=new Canvas();a.draw(c,now);c.save(name);}
    static void frames(PlaneWarsGame g,int count){for(int i=0;i<count;i++){now+=50;g.tick(now,true);}}
    static Object enemy(int type,int hp,float x,float y)throws Exception {
        Class<?> c=Class.forName("tv.wanban.apps.plane.PlaneWarsGame$Enemy");Constructor<?> ctor=c.getDeclaredConstructors()[0];ctor.setAccessible(true);return ctor.newInstance(x,y,hp,type,130f);
    }
    static void kill(PlaneWarsGame g,Object e)throws Exception{list(g,"enemies").add(e);call(g,"killEnemy",new Class<?>[]{e.getClass(),int.class,long.class},e,list(g,"enemies").size()-1,g.flightTime);}
    static void lifecycle()throws Exception {
        Context ctx=new Context();PlaneWarsApp a=app(ctx);check(!a.game.active&&a.screen==0,"fresh home");shot(a,"飞机大战-01-出击首页-v0.2.1");
        a.onKeyDown("confirm",now);a.onKeyDown("confirm",now);check((int)get(a.game,"bombs")==3,"held start confirm never becomes bomb");a.onKeyUp("confirm",now);
        check(a.game.active&&a.game.getLives()==3&&(int)get(a.game,"bombs")==3,"unchanged start");
        a.onKeyDown("confirm",now);a.onKeyDown("confirm",now);check((int)get(a.game,"bombs")==2,"held confirm bombs once");a.onKeyUp("confirm",now);
        frames(a.game,36);long before=a.game.flightTime;
        tap(a,"cancel");check(a.screen==2,"return opens own pause");shot(a,"飞机大战-05-返回暂停-v0.2.1");
        now+=500000;a.draw(new Canvas(),now);check(a.game.flightTime==before,"pause excludes wall time");
        tap(a,"confirm");check(a.screen==3,"resume countdown");
        int bombs=(int)get(a.game,"bombs");a.onKeyDown("move.right",now);tap(a,"confirm");
        now+=1000;a.draw(new Canvas(),now);shot(a,"飞机大战-06-恢复倒计时-v0.2.1");
        check(a.game.flightTime==before&&(int)get(a.game,"bombs")==bombs,"countdown freezes time and bombs");
        now+=2000;a.draw(new Canvas(),now);check(a.screen==1&&a.game.flightTime==before,"countdown does not backfill time");
        float x=(float)get(a.game,"x");frames(a.game,1);check((float)get(a.game,"x")==x,"countdown clears held move");
        tap(a,"cancel");tap(a,"move.down");ctx.failWrite=true;tap(a,"confirm");check(a.screen==2&&!ctx.saves.containsKey(PlaneWarsGame.SAVE_KEY),"save error stays paused");
        ctx.failWrite=false;tap(a,"confirm");check(a.screen==6&&ctx.saves.containsKey(PlaneWarsGame.SAVE_KEY),"verified save before exit gateway");shot(a,"飞机大战-10-已保留返回菜单-v0.2.1");
        check(!a.onKeyDown("cancel",now),"saved cancel handed to host");a.onKeyUp("cancel",now);
        PlaneWarsApp b=app(ctx);check(b.game.active&&b.screen==0,"reopen resumes at home");shot(b,"飞机大战-11-保留进度首页-v0.2.1");
        tap(b,"move.down");tap(b,"confirm");check(b.screen==5&&b.selected==0,"restart defaults cancel");shot(b,"飞机大战-08-重新出击确认-v0.2.1");
        tap(b,"confirm");check(b.game.active&&ctx.saves.containsKey(PlaneWarsGame.SAVE_KEY),"cancel preserves save");
        tap(b,"move.down");tap(b,"confirm");tap(b,"move.down");ctx.failRemove=true;tap(b,"confirm");check(b.screen==5,"failed replace stays confirmation");
        ctx.failRemove=false;tap(b,"confirm");check(b.screen==1&&b.game.flightTime==0,"confirmed fresh flight");
        tap(b,"cancel");tap(b,"move.down");tap(b,"move.down");tap(b,"confirm");check(b.screen==4&&!b.game.active&&!ctx.saves.containsKey(PlaneWarsGame.SAVE_KEY),"manual end clears save");shot(b,"飞机大战-07-飞行结算-v0.2.1");
        Context c=new Context();a=app(c);tap(a,"confirm");frames(a.game,30);before=a.game.flightTime;a.pause(now);now+=90000;a.resume(now);check(a.screen==3&&a.game.flightTime==before,"host lifecycle countdown");
        a.pause(now);now+=90000;a.draw(new Canvas(),now);check(a.screen==3&&a.game.flightTime==before,"suspended countdown frozen");a.resume(now);now+=3000;a.draw(new Canvas(),now);check(a.screen==1&&a.game.flightTime==before,"lifecycle resumes only after full countdown");
    }
    static void rules()throws Exception {
        Context ctx=new Context();PlaneWarsGame g=new PlaneWarsGame(ctx);g.start(now);g.resetWallClock(now);
        set(g,"score",Integer.MAX_VALUE);check(g.difficulty()==0,"score independent difficulty");g.flightTime=359999;check(g.difficulty()==3,"time difficulty ramp");g.flightTime=99999999;check(g.difficulty()==4,"difficulty capped");
        for(int type=0;type<5;type++) {
            PlaneWarsGame shot=new PlaneWarsGame(ctx);shot.start(now);kill(shot,enemy(type,type==2?4:1,700,360));
            PlaneWarsGame bomb=new PlaneWarsGame(ctx);bomb.start(now);list(bomb,"enemies").add(enemy(type,1,700,360));bomb.bomb();
            check(shot.getScore()==bomb.getScore()&&shot.getScore()==PlaneWarsGame.baseScore(type),"same base score type "+type);
            check(shot.kills==1&&bomb.kills==1,"all kills counted");
        }
        for(int weapon=1;weapon<=5;weapon++){g.start(now);set(g,"weapon",weapon);call(g,"shoot",new Class<?>[]{long.class},0L);check(list(g,"bullets").size()==weapon,"unchanged weapon volley "+weapon);check((long)get(g,"nextShot")==320-weapon*30,"unchanged fire interval");}
        g.start(now);Object e=enemy(1,1,700,360);set(e,"nextFire",1L);list(g,"enemies").add(e);
        call(g,"updateEnemies",new Class<?>[]{long.class,float.class},10L,0f);check(list(g,"enemyBullets").isEmpty()&&(long)get(e,"chargeUntil")==510,"aimed precharge");
        call(g,"updateEnemies",new Class<?>[]{long.class,float.class},509L,0f);check(list(g,"enemyBullets").isEmpty(),"no early aimed shot");
        call(g,"updateEnemies",new Class<?>[]{long.class,float.class},510L,0f);check(list(g,"enemyBullets").size()==1,"shot after 500ms");
        g.start(now);set(g,"invulnerableUntil",0L);kill(g,enemy(4,1,180,360));
        call(g,"updateWrecks",new Class<?>[]{long.class},599L);check(g.getLives()==3,"wreck delay safe");
        call(g,"updateWrecks",new Class<?>[]{long.class},600L);check(g.getLives()==2&&list(g,"wrecks").isEmpty(),"wreck explodes after 600ms once");
        g.start(now);for(int i=0;i<40000;i++)call(g,"maybeDrop",new Class<?>[]{float.class,float.class},700f,360f);
        int drops=list(g,"powerUps").size();check(drops>2800&&drops<3600,"original 8 percent drops statistically retained: "+drops);
    }
    static void boss()throws Exception {
        PlaneWarsGame g=new PlaneWarsGame(new Context());g.start(now);g.flightTime=119999;
        call(g,"updateBoss",new Class<?>[]{long.class,float.class},119999L,0f);check(get(g,"boss")==null,"no early boss");
        call(g,"updateBoss",new Class<?>[]{long.class,float.class},120000L,0f);Object boss=get(g,"boss");check(boss!=null&&g.nextBoss==240000,"boss at two minutes");
        call(g,"updateBoss",new Class<?>[]{long.class,float.class},240000L,0f);check(get(g,"boss")==boss&&g.nextBoss==360000,"busy boss skips next slot");
        int hp=(int)get(boss,"hp");g.bomb();check(get(g,"boss")==boss&&(int)get(boss,"hp")>0&&(int)get(boss,"hp")<hp,"bomb partial boss damage");
        set(g,"invulnerableUntil",0L);set(g,"laserY",360f);set(g,"laserAt",1000L);set(g,"laserUntil",1650L);set(g,"bossShot",999999L);set(g,"y",360f);
        call(g,"updateBoss",new Class<?>[]{long.class,float.class},999L,0f);check(g.getLives()==3,"laser warmup safe");
        call(g,"updateBoss",new Class<?>[]{long.class,float.class},1000L,0f);check(g.getLives()==2,"laser active damage");
        call(g,"defeatBoss",new Class<?>[]{long.class},1100L);call(g,"defeatBoss",new Class<?>[]{long.class},1100L);check(g.bossKills==1&&g.getScore()==8000&&get(g,"boss")==null,"boss reward once");
    }
    static void saves()throws Exception {
        Context ctx=new Context();PlaneWarsGame g=new PlaneWarsGame(ctx);g.start(now);g.resetWallClock(now);set(g,"invulnerableUntil",99999999L);
        frames(g,2500);check(get(g,"boss")!=null,"simulate actual two-minute encounter");
        check(g.save(),"full battle saved");PlaneWarsGame other=PlaneWarsGame.load(ctx);
        check(Arrays.equals(g.snapshot(),other.snapshot()),"exact roundtrip with boss, shots, loot and RNG");
        other.resetWallClock(now);
        for(int i=0;i<200;i++) {now+=50;g.tick(now,true);other.tick(now,true);check(Arrays.equals(g.snapshot(),other.snapshot()),"same simulation after reload frame "+i);}
        byte[] bytes=g.snapshot();String original=ctx.saves.get(PlaneWarsGame.SAVE_KEY);
        ctx.saves.put(PlaneWarsGame.SAVE_KEY,"0"+original.substring(1));check(!PlaneWarsGame.load(ctx).active,"bad checksum safely rejected");
        ctx.saves.put(PlaneWarsGame.SAVE_KEY,"not-a-flight");check(!PlaneWarsGame.load(ctx).active,"malformed save safely rejected");
        ctx.saves.put(PlaneWarsGame.SAVE_KEY,original);ctx.failWrite=true;check(!g.save()&&ctx.saves.get(PlaneWarsGame.SAVE_KEY).equals(original),"failed write preserves previous save");
        ctx.failWrite=false;g.finish();check(!ctx.saves.containsKey(PlaneWarsGame.SAVE_KEY),"death/end removes continue save");
        g.start(now);g.save();ctx.failRemove=true;g.finish();check(g.cleanupPending,"failed death cleanup visible");ctx.failRemove=false;
    }
    static void endurance()throws Exception {
        Context ctx=new Context();PlaneWarsGame g=new PlaneWarsGame(ctx);g.start(now);g.resetWallClock(now);
        set(g,"invulnerableUntil",99999999L);
        for(int minute=0;minute<60;minute++) {
            frames(g,1200);
            check(list(g,"enemies").size()<=24,"bounded enemy population");
            check(list(g,"enemyBullets").size()<256&&list(g,"bullets").size()<256,"bounded projectiles");
            check(list(g,"powerUps").size()<64&&list(g,"particles").size()<=150,"bounded effects and loot");
            check(g.save(),"endurance save "+minute);byte[] bytes=g.snapshot();
            PlaneWarsGame loaded=PlaneWarsGame.load(ctx);check(loaded.active&&Arrays.equals(bytes,loaded.snapshot()),"hour-long resume "+minute);
            g=loaded;g.resetWallClock(now);
        }
        check(g.flightTime==3600000,"one hour effective simulation");
        System.out.println("Endurance: 60 minutes, 60 full-state reloads, bounded objects");
    }
    static void previews()throws Exception {
        PlaneWarsApp a=app(new Context());tap(a,"confirm");set(a.game,"weapon",2);set(a.game,"score",128400);a.game.flightTime=108000;set(a.game,"lastFrame",108000L);set(a.game,"invulnerableUntil",110100L);
        list(a.game,"enemies").add(enemy(1,1,950,270));Object e=list(a.game,"enemies").get(0);set(e,"chargeUntil",108500L);set(e,"aimX",180f);set(e,"aimY",360f);
        shot(a,"飞机大战-02-无尽战斗-v0.2.1");
        a.game.flightTime=117000;set(a.game,"lastFrame",117000L);shot(a,"飞机大战-03-Boss预警-v0.2.1");
        call(a.game,"updateBoss",new Class<?>[]{long.class,float.class},120000L,0f);a.game.flightTime=122000;set(a.game,"lastFrame",122000L);set(a.game,"laserY",360f);set(a.game,"laserAt",122400L);set(a.game,"laserUntil",123050L);shot(a,"飞机大战-04-Boss交战-v0.2.1");
        call(a.game,"defeatBoss",new Class<?>[]{long.class},122000L);kill(a.game,enemy(4,1,800,500));shot(a,"飞机大战-09-击退后继续-v0.2.1");
    }
    public static void main(String[] args)throws Exception {
        lifecycle();rules();boss();saves();endurance();PlanePressureChecks.run();previews();check(Canvas.overflows==0,"no viewport text overflows");System.out.println("Plane checks passed: "+checks);
    }
}
