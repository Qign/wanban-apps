package tv.wanban.apps.plane;

import android.graphics.Canvas;
import java.util.*;
import static tv.wanban.apps.plane.PlaneChecks.*;

/** Real weapon, formation, save migration and difficulty checks for 0.2.2. */
public final class PlaneArsenalChecks {
    static final Class<?>[] TIME={long.class},STEP={long.class,float.class};
    static PlaneWarsGame flight()throws Exception {
        PlaneWarsGame g=new PlaneWarsGame(new Context());g.start(now);g.resetWallClock(now);return g;
    }
    static void seed(Object g,long value)throws Exception {set(get(g,"random"),"state",value);}
    static void pickup(PlaneWarsGame g)throws Exception {
        Class<?> type=Class.forName("tv.wanban.apps.plane.PlaneWarsGame$PowerUp");
        java.lang.reflect.Constructor<?> ctor=type.getDeclaredConstructors()[0];ctor.setAccessible(true);
        call(g,"applyPowerUp",new Class<?>[]{type,long.class},ctor.newInstance(180f,360f,0),g.flightTime);
    }
    static int diagonals(PlaneWarsGame g)throws Exception {
        int n=0;for(Object b:list(g,"bullets"))if((float)get(b,"vy")!=0)n++;return n;
    }
    static void weapons()throws Exception {
        PlaneWarsGame g=flight();
        for(int level=1;level<=5;level++) {
            list(g,"bullets").clear();call(g,"shoot",TIME,g.flightTime);
            check(list(g,"bullets").size()==level&&diagonals(g)==0,"every ordinary level fires straight");
            for(Object b:list(g,"bullets"))check(Math.abs((float)get(b,"y")-360)<=12,"ordinary shots stay in a narrow lane");
            if(level<5)pickup(g);
        }
        check((long)get(g,"spreadUntil")==0,"reaching level five does not grant spread");
        pickup(g);check((long)get(g,"spreadUntil")==30000,"only extra pickup at max grants thirty-second spread");
        list(g,"bullets").clear();call(g,"shoot",TIME,29999L);check(diagonals(g)==4,"spread lasts until expiry");
        list(g,"bullets").clear();call(g,"shoot",TIME,30000L);check(diagonals(g)==0&&(int)get(g,"weapon")==5,"expiry returns to level-five straight fire");
        g.flightTime=10000;pickup(g);check((long)get(g,"spreadUntil")==40000,"pickup refreshes rather than stacks duration");
        g.flightTime=11000;pickup(g);check((long)get(g,"spreadUntil")==41000,"repeated pickup remains capped at thirty seconds");
        g.start(now);check((long)get(g,"spreadUntil")==0,"new flight clears spread");
        // An empty field remains harmless however long the player stays still.
        set(g,"nextEnemy",9999999L);set(g,"nextFormation",9999999L);set(g,"invulnerableUntil",0L);
        frames(g,600);check(g.getLives()==3&&list(g,"enemyBullets").isEmpty(),"stationary airdrop damage is removed");

        PlaneWarsApp a=app(new Context());tap(a,"confirm");set(a.game,"weapon",5);pickup(a.game);frames(a.game,100);
        byte[] frozen=a.game.snapshot();tap(a,"cancel");now+=50000;a.draw(new Canvas(),now);
        check(Arrays.equals(frozen,a.game.snapshot()),"pause freezes spread and formations");
        tap(a,"confirm");now+=2000;a.draw(new Canvas(),now);
        check(Arrays.equals(frozen,a.game.snapshot()),"resume countdown freezes spread too");
    }
    static void formations()throws Exception {
        PlaneWarsGame g=flight();frames(g,239);check((int)get(g,"formationIndex")==0,"first formation not early");
        frames(g,1);check((int)get(g,"formationIndex")==1,"real update creates first formation at twelve seconds");
        for(int index=0;index<3;index++) {
            g=flight();set(g,"formationIndex",index);call(g,"spawnFormation",TIME,12000L);
            check(list(g,"enemies").size()==3,"three visible aircraft per formation");
            Set<Integer> patterns=new HashSet<>();
            for(Object e:list(g,"enemies")) {
                patterns.add((int)get(e,"pattern"));check((float)get(e,"y")>=130&&(float)get(e,"y")<=590,"formation fits world");
                check((long)get(e,"nextFire")>=12900,"formation never fires on arrival");
            }
            check(index==0?patterns.containsAll(Arrays.asList(1,2)):index==1?patterns.equals(Collections.singleton(1)):patterns.containsAll(Arrays.asList(1,3)),"three different attack compositions");
            check((long)get(g,"nextFormation")==23500,"early formation breathing room");
        }
        for(int pattern=1;pattern<=3;pattern++) {
            g=flight();Object e=enemy(pattern==2?2:1,5,950,360);set(e,"pattern",pattern);set(e,"nextFire",1L);list(g,"enemies").add(e);
            call(g,"updateEnemies",STEP,100L,0f);check((long)get(e,"chargeUntil")==600&&list(g,"enemyBullets").isEmpty(),"all patterns telegraph for 500ms");
            set(g,"y",520f);call(g,"updateEnemies",STEP,599L,0f);check(list(g,"enemyBullets").isEmpty(),"all patterns wait for telegraph");
            call(g,"updateEnemies",STEP,600L,0f);int count=pattern==1?1:pattern==2?5:3;
            check(list(g,"enemyBullets").size()==count,"pattern volley size");
            for(Object b:list(g,"enemyBullets"))check((float)get(b,"x")==924&&(float)get(b,"y")==360,"every bullet originates from visible enemy");
            check((float)get(e,"aimY")==360,"telegraph target does not track player");
            if(pattern==1) {
                call(g,"updateEnemies",STEP,779L,0f);check(list(g,"enemyBullets").size()==1,"burst delay not early");
                call(g,"updateEnemies",STEP,780L,0f);call(g,"updateEnemies",STEP,960L,0f);
                check(list(g,"enemyBullets").size()==3&&(int)get(e,"burstLeft")==0,"three shots separated by 180ms");
            }
        }
        g=flight();for(int i=0;i<22;i++)list(g,"enemies").add(enemy(0,1,900,200));
        call(g,"spawnFormation",TIME,1000L);check(list(g,"enemies").size()==22,"formation respects population cap");
        g=flight();g.flightTime=120000;g.nextBoss=120000;call(g,"updateBoss",STEP,120000L,0f);
        call(g,"spawnFormation",TIME,120000L);check(list(g,"enemies").size()==1,"new formations pause during boss");
        for(int i=0;i<100;i++)call(g,"fireEnemy",new Class<?>[]{Class.forName("tv.wanban.apps.plane.PlaneWarsGame$Enemy"),long.class,float.class},enemy(3,5,900,360),120000L,300f);
        check(list(g,"enemyBullets").size()==240,"bullet population bounded");
        for(int pattern=0;pattern<3;pattern++) {
            boolean safe=false;
            for(int direction:new int[]{-1,1})for(int moveFrames:new int[]{8,16,24}) {
                g=flight();set(g,"invulnerableUntil",0L);set(g,"nextShot",9999999L);set(g,"nextEnemy",9999999L);set(g,"nextFormation",9999999L);
                set(g,"formationIndex",pattern);call(g,"spawnFormation",TIME,0L);set(g,"nextFormation",9999999L);
                for(Object e:list(g,"enemies")) {
                    set(e,"x",900f);set(e,"chargeUntil",500L);set(e,"aimX",180f);set(e,"aimY",360f);
                }
                for(int f=0;f<100;f++) {
                    g.setMovement(0,f>=4&&f<moveFrames+4?direction:0);frames(g,1);
                    // Isolate one telegraphed volley, including its scheduled three-shot bursts.
                    if(f==10)for(Object e:list(g,"enemies"))set(e,"nextFire",9999999L);
                }
                if(g.getLives()==3)safe=true;
            }
            check(safe,"each composition has a reachable dodge path without bombs or shooting");
        }
    }
    static void saves()throws Exception {
        Context ctx=new Context();PlaneWarsGame g=new PlaneWarsGame(ctx);g.start(now);g.resetWallClock(now);set(g,"weapon",5);pickup(g);
        Object e=enemy(1,3,1000,240);set(e,"pattern",1);set(e,"nextFire",1L);list(g,"enemies").add(e);
        frames(g,12);check((int)get(e,"burstLeft")>0,"save fixture has active burst");
        check(g.save(),"spread and burst save");PlaneWarsGame loaded=PlaneWarsGame.load(ctx);
        check(loaded.active&&Arrays.equals(g.snapshot(),loaded.snapshot()),"spread and burst roundtrip exact");loaded.resetWallClock(now);
        for(int i=0;i<650;i++){now+=50;g.tick(now,true);loaded.tick(now,true);check(Arrays.equals(g.snapshot(),loaded.snapshot()),"identical spread expiry and burst after reload");}
        for(int version=0;version<2;version++)for(long time:new long[]{4800,90000,185000}) {
            ctx=new Context();Object old=version==0?new LegacyPlaneWarsGame(ctx):new PreviousPlaneWarsGame(ctx);
            call(old,"start",TIME,now);set(old,"flightTime",time);set(old,"lastFrame",time);
            set(old,"nextBoss",(time/(version==0?180000:120000)+1)*(version==0?180000:120000));
            set(old,"weapon",5);set(old,"score",45600);set(old,"nextShot",time+190);set(old,"invulnerableUntil",time+1200);
            if(version==1)call(old,"updatePressure",TIME,time);
            if(time>=180000){set(old,"nextBoss",time);call(old,"updateBoss",STEP,time,0f);}
            check((boolean)call(old,"save",new Class<?>[]{}),"actual historical writer saves");
            loaded=PlaneWarsGame.load(ctx);check(loaded.active&&loaded.flightTime==time&&(int)get(loaded,"weapon")==5&&loaded.getScore()==45600,"both previous versions migrate flight state");
            check((long)get(loaded,"spreadUntil")==0&&(long)get(loaded,"nextFormation")==time+6000,"migration begins straight with formation grace");
            check((long)get(loaded,"nextShot")==time+190&&(long)get(loaded,"invulnerableUntil")==time+1200,"migration preserves firing and shield");
            check(loaded.nextBoss==(time/120000+1)*120000,"historical boss schedule migrated correctly");
            if(time>=180000)check(get(loaded,"boss")!=null&&get(loaded,"laserAt").equals(get(old,"laserAt")),"ongoing historical boss and attack retained");
            check(loaded.save()&&Arrays.equals(loaded.snapshot(),PlaneWarsGame.load(ctx).snapshot()),"migrated save roundtrip");
        }
    }
    static void bossPatterns()throws Exception {
        for(int encounter=1;encounter<=8;encounter++) {
            PlaneWarsGame g=flight();long t=encounter*120000L;g.flightTime=t;g.nextBoss=t;
            call(g,"updateBoss",STEP,t,0f);Object boss=get(g,"boss");int tier=Math.min(3,encounter-1);
            check((int)get(g,"bossTier")==tier&&(int)get(boss,"hp")==76+tier*14,"boss tier and HP retained");
            check((long)get(g,"bossShot")==t+1000&&(long)get(g,"laserAt")==t+2400,"boss first attack timings retained");
            call(g,"updateBoss",STEP,t+999,0f);check(list(g,"enemyBullets").isEmpty(),"no instant boss fire");
            call(g,"updateBoss",STEP,t+1000,0f);check(list(g,"enemyBullets").size()==(tier>=2?7:5),"later fan angles retained");
            call(g,"updateBoss",STEP,t+1600,0f);float locked=(float)get(g,"laserY");
            set(g,"y",540f);call(g,"updateBoss",STEP,t+2000,0f);check((float)get(g,"laserY")==locked,"boss laser target locks before firing");
        }
    }
    static void balance()throws Exception {
        int oldAlive=0,idleAlive=0,moveAlive=0;long oldTime=0,idleTime=0,moveTime=0;
        for(int s=1;s<=24;s++) {
            LegacyPlaneWarsGame old=new LegacyPlaneWarsGame(new Context());old.start(now);old.resetWallClock(now);seed(old,s);set(old,"weapon",5);
            PlaneWarsGame idle=flight(),moving=flight();seed(idle,s);seed(moving,s);set(idle,"weapon",5);set(moving,"weapon",5);
            for(int frame=0;frame<3600;frame++) {
                now+=50;old.tick(now,true);idle.tick(now,true);moving.setMovement(0,(frame/32)%2==0?1:-1);moving.tick(now,true);
            }
            if(old.active)oldAlive++;if(idle.active)idleAlive++;if(moving.active)moveAlive++;
            oldTime+=old.flightTime;idleTime+=idle.flightTime;moveTime+=moving.flightTime;
        }
        System.out.println("Max-level / 180s / 24 seeds / no bombs: 0.2.0 permanent spread alive="+oldAlive+", 0.2.2 straight idle="+idleAlive+", 0.2.2 moving="+moveAlive);
        System.out.println("Mean survival seconds: 0.2.0="+oldTime/24000.0+", straight idle="+idleTime/24000.0+", moving="+moveTime/24000.0);
        check(idleAlive==0,"full-level straight fire cannot idle through three minutes across test seeds");
        check(moveTime>idleTime,"movement improves survival against composition attacks");
    }
    static void previews()throws Exception {
        PlaneWarsApp a=app(new Context());tap(a,"confirm");set(a.game,"weapon",5);
        call(a.game,"shoot",TIME,0L);call(a.game,"updateBullets",STEP,0L,.5f);shot(a,"飞机大战-12-满级直射-v0.2.2");
        list(a.game,"bullets").clear();pickup(a.game);call(a.game,"shoot",TIME,0L);call(a.game,"updateBullets",STEP,0L,.5f);shot(a,"飞机大战-13-限时扩散-v0.2.2");
        list(a.game,"enemies").clear();list(a.game,"bullets").clear();set(a.game,"formationIndex",0);call(a.game,"spawnFormation",TIME,0L);
        for(Object e:list(a.game,"enemies")){set(e,"x",900f);set(e,"chargeUntil",500L);set(e,"aimX",180f);set(e,"aimY",360f);}
        shot(a,"飞机大战-14-敌机组合蓄力-v0.2.2");
        call(a.game,"updateEnemies",STEP,500L,0f);call(a.game,"updateEnemyBullets",STEP,500L,.5f);
        shot(a,"飞机大战-15-敌机组合弹幕-v0.2.2");
    }
    static void run()throws Exception {weapons();formations();saves();bossPatterns();balance();previews();}
}
