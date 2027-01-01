package tv.wanban.apps.plane;

import android.graphics.Canvas;
import java.util.*;
import static tv.wanban.apps.plane.PlaneChecks.*;

/** Behavior tests for 0.2.1 pressure and actual 0.2.0 save migration. */
public final class PlanePressureChecks {
    static final Class<?>[] TIME={long.class};
    static final Class<?>[] STEP={long.class,float.class};
    static PlaneWarsGame flight()throws Exception {
        PlaneWarsGame g=new PlaneWarsGame(new Context());g.start(now);g.resetWallClock(now);return g;
    }
    static void pressure(PlaneWarsGame g,long t)throws Exception {g.flightTime=t;call(g,"updatePressure",TIME,t);}
    static void seed(Object g,long value)throws Exception {set(get(g,"random"),"state",value);}
    static void pressureRules()throws Exception {
        PlaneWarsGame g=flight();set(g,"invulnerableUntil",0L);
        pressure(g,4499);check((long)get(g,"pressureAt")==0,"4.5s threshold not early");
        pressure(g,4500);check((long)get(g,"pressureAt")==5400&&g.getLives()==3,"900ms visible reaction window");
        pressure(g,5399);check(g.getLives()==3,"lock warning harmless");
        pressure(g,5400);check(g.getLives()==2,"stationary player takes pressure damage");
        pressure(g,5600);check(g.getLives()==2,"pressure never bypasses damage protection");
        pressure(g,5900);check((long)get(g,"pressureAt")==0,"bounded attack lifetime");
        pressure(g,10399);check((long)get(g,"pressureAt")==0,"full rest interval after impact");
        pressure(g,10400);check((long)get(g,"pressureAt")==11300,"stationary pressure repeats");

        for(float[] pos:new float[][]{{70,118},{1180,118},{70,622},{1180,622},{180,360}}) {
            g=flight();set(g,"x",pos[0]);set(g,"y",pos[1]);set(g,"anchorX",pos[0]);set(g,"anchorY",pos[1]);set(g,"invulnerableUntil",0L);
            pressure(g,4500);float tx=(float)get(g,"pressureX"),ty=(float)get(g,"pressureY");
            set(g,"y",pos[1]<360?pos[1]+110:pos[1]-110);pressure(g,5400);
            check(g.getLives()==3,"telegraph escapable from every edge/corner");
            check((float)get(g,"pressureX")==tx&&(float)get(g,"pressureY")==ty,"locked attack does not track");
        }
        g=flight();set(g,"x",230f);pressure(g,4500);check((long)get(g,"pressureAt")!=0,"tiny position changes do not cancel pressure");
        g=flight();set(g,"x",245f);pressure(g,4400);pressure(g,4500);check((long)get(g,"pressureAt")==0,"meaningful travel resets dwell time");
        g=flight();g.setMovement(-1,0);set(g,"x",70f);set(g,"anchorX",70f);frames(g,110);check(g.getLives()==2,"holding direction at wall still takes pressure");
        g=flight();pressure(g,4500);g.bomb();check((long)get(g,"pressureUntil")==0,"bomb clears targeting attack");
        pressure(g,8999);check((long)get(g,"pressureAt")==0,"bomb grants full dwell reset");

        Context ctx=new Context();g=new PlaneWarsGame(ctx);g.start(now);g.resetWallClock(now);set(g,"invulnerableUntil",0L);
        frames(g,96);check((long)get(g,"pressureAt")>g.flightTime,"real update enters telegraph");check(g.save(),"targeting progress saves");
        PlaneWarsGame restored=PlaneWarsGame.load(ctx);check(Arrays.equals(g.snapshot(),restored.snapshot()),"warning lock/timing exact roundtrip");
        g.resetWallClock(now);restored.resetWallClock(now);
        for(int i=0;i<30;i++){now+=50;g.tick(now,true);restored.tick(now,true);check(Arrays.equals(g.snapshot(),restored.snapshot()),"same pressure after reload");}

        PlaneWarsApp a=app(new Context());tap(a,"confirm");frames(a.game,96);byte[] frozen=a.game.snapshot();
        tap(a,"cancel");now+=10000;a.draw(new Canvas(),now);check(Arrays.equals(frozen,a.game.snapshot()),"pause freezes targeting too");
        tap(a,"confirm");now+=2000;a.draw(new Canvas(),now);check(Arrays.equals(frozen,a.game.snapshot()),"countdown freezes targeting too");
    }
    static void bossPatterns()throws Exception {
        for(int encounter=1;encounter<=8;encounter++) {
            PlaneWarsGame g=flight();long t=encounter*120000L;g.flightTime=t;g.nextBoss=t;
            call(g,"updateBoss",STEP,t,0f);Object boss=get(g,"boss");int tier=Math.min(3,encounter-1);
            check((int)get(g,"bossTier")==tier,"encounter difficulty capped");
            check((int)get(boss,"hp")==76+tier*14,"moderate boss health");
            check((long)get(g,"bossShot")==t+1000,"first shot one second after arrival");
            check((long)get(g,"laserAt")==t+2400,"first laser in 2.4s");
            call(g,"updateBoss",STEP,t+999,0f);check(list(g,"enemyBullets").isEmpty(),"boss does not fire on spawn");
            call(g,"updateBoss",STEP,t+1000,0f);check(list(g,"enemyBullets").size()==(tier>=2?7:5),"third boss adds fan wings");
            check((long)get(g,"bossShot")==t+1000+1400-tier*150,"later bosses fire sooner");
            call(g,"updateBoss",STEP,t+1600,0f);float locked=(float)get(g,"laserY");
            set(g,"y",540f);call(g,"updateBoss",STEP,t+2000,0f);check((float)get(g,"laserY")==locked,"laser locks 800ms before firing");
            check((float)get(g,"y")-locked>=84,"laser has reachable escape space");
        }
        // Start with the lowest firepower; measure the boss rather than assuming DPS from constants.
        PlaneWarsGame g=flight();g.flightTime=120000;g.nextBoss=120000;set(g,"lastFrame",120000L);set(g,"nextEnemy",9999999L);set(g,"invulnerableUntil",9999999L);
        call(g,"updateBoss",STEP,120000L,0f);int frames=0;
        while(get(g,"boss")!=null&&frames<1200){g.setMovement(0,0);PlaneChecks.frames(g,1);frames++;}
        check(get(g,"boss")==null&&frames>=300&&frames<=700,"first boss kill window at base firepower");
        System.out.println("Base-firepower first boss, stationary damage fixture: "+(frames/20.0)+" seconds");
    }
    static void migration()throws Exception {
        for(long time:new long[]{90000,179000,185000,365000}) {
            Context ctx=new Context();LegacyPlaneWarsGame old=new LegacyPlaneWarsGame(ctx);old.start(now);
            set(old,"flightTime",time);set(old,"lastFrame",time);set(old,"nextBoss",((time/180000)+1)*180000);
            set(old,"score",45600);set(old,"weapon",3);set(old,"nextShot",time+190);set(old,"invulnerableUntil",time+1200);
            if(time>=180000){set(old,"nextBoss",time);call(old,"updateBoss",STEP,time,0f);}
            check(old.save(),"actual 0.2.0 writer saves");
            Object oldBoss=get(old,"boss");PlaneWarsGame g=PlaneWarsGame.load(ctx);
            check(g.active&&g.flightTime==time&&g.getScore()==45600&&(int)get(g,"weapon")==3,"old flight progress preserved");
            check((long)get(g,"nextShot")==time+190&&(long)get(g,"invulnerableUntil")==time+1200,"old shot and shield timers preserved");
            check(g.nextBoss==(time/120000+1)*120000,"migration schedules next future two-minute boundary");
            if(oldBoss!=null) {
                Object b=get(g,"boss");check(b!=null&&get(b,"hp").equals(get(oldBoss,"hp")),"ongoing old boss retains HP");
                check(get(g,"laserAt").equals(get(old,"laserAt"))&&get(g,"bossShot").equals(get(old,"bossShot")),"ongoing old attack retains timings");
            }
            check((long)get(g,"pressureUntil")==0&&(long)get(g,"stillSince")==time,"migration grants full dwell grace");
            check(g.save(),"migrated save upgrades format");PlaneWarsGame again=PlaneWarsGame.load(ctx);
            check(again.active&&Arrays.equals(g.snapshot(),again.snapshot()),"migrated snapshot reloads exactly");
        }
    }
    static void balance()throws Exception {
        int legacySurvive=0,newSurvive=0,movingSurvive=0,legacyMovingSurvive=0;long oldTotal=0,newTotal=0,moveTotal=0,oldMoveTotal=0;
        for(int seed=1;seed<=24;seed++) {
            LegacyPlaneWarsGame old=new LegacyPlaneWarsGame(new Context());old.start(now);old.resetWallClock(now);seed(old,seed);
            LegacyPlaneWarsGame oldMoving=new LegacyPlaneWarsGame(new Context());oldMoving.start(now);oldMoving.resetWallClock(now);seed(oldMoving,seed);
            PlaneWarsGame idle=flight(),moving=flight();seed(idle,seed);seed(moving,seed);
            for(int f=0;f<1800;f++) {
                now+=50;old.tick(now,true);idle.tick(now,true);
                moving.setMovement(0,(f/32)%2==0?1:-1);moving.tick(now,true);
                oldMoving.setMovement(0,(f/32)%2==0?1:-1);oldMoving.tick(now,true);
            }
            if(old.active)legacySurvive++;if(idle.active)newSurvive++;if(moving.active)movingSurvive++;
            if(oldMoving.active)legacyMovingSurvive++;
            oldTotal+=old.flightTime;newTotal+=idle.flightTime;moveTotal+=moving.flightTime;oldMoveTotal+=oldMoving.flightTime;
        }
        System.out.println("90s / 24 seeds / no bombs: old idle survived "+legacySurvive+", new idle "+newSurvive+", simple moving "+movingSurvive);
        System.out.println("Mean survival seconds: old idle="+(oldTotal/24000.0)+", new idle="+(newTotal/24000.0)+", moving="+(moveTotal/24000.0));
        System.out.println("Moving control (old version): survived "+legacyMovingSurvive+", mean="+(oldMoveTotal/24000.0)+" seconds");
        check(newSurvive==0,"idle no longer survives first 90 seconds across 24 seeds");
        check(newTotal<oldTotal*.65,"pressure materially reduces stationary survival");
        check(movingSurvive>newSurvive&&moveTotal>newTotal*3,"basic movement materially improves survival");
        check(oldMoveTotal==moveTotal&&legacyMovingSurvive==movingSurvive,"meaningful movement retains old ordinary-enemy survival");
    }
    static void previews()throws Exception {
        PlaneWarsApp a=app(new Context());tap(a,"confirm");set(a.game,"invulnerableUntil",0L);a.game.flightTime=4500;set(a.game,"lastFrame",4500L);
        call(a.game,"updatePressure",TIME,4500L);shot(a,"飞机大战-12-停留锁定预警-v0.2.1");
        set(a.game,"x",350f);a.game.flightTime=5400;set(a.game,"lastFrame",5400L);shot(a,"飞机大战-13-移开锁定落点-v0.2.1");
    }
    static void run()throws Exception {pressureRules();bossPatterns();migration();balance();previews();}
}
