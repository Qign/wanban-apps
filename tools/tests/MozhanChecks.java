package tv.wanban.apps.zizhenmozhan;

import android.graphics.Canvas;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import tv.wanban.sdk.AppContext;

/** Runs production code. Reflection provides inspection and boundary setup. */
public final class MozhanChecks implements AppContext {
    private final Map<String,String> saves = new HashMap<>();
    private final Canvas canvas = new Canvas();
    private MozhanApp app = new MozhanApp(this);
    private long now;
    private static int checks;
    private static final String OK="confirm", BACK="cancel", LEFT="move.left", RIGHT="move.right", UP="move.up", DOWN="move.down";
    public int designWidth(){return 1280;} public int designHeight(){return 720;}
    public InputStream openAsset(String path)throws IOException{return new FileInputStream(System.getProperty("asset.dir")+"/"+path);}
    public String saveGet(String key){return saves.get(key);}
    public void savePut(String key,String value){saves.put(key,value);}public void saveRemove(String key){saves.remove(key);}
    public int bestScore(){return 0;}public void submitScore(int score){}public void playAudio(String name){}
    private static Field field(Object object,String name)throws Exception{Field f=object.getClass().getDeclaredField(name);f.setAccessible(true);return f;}
    private Object value(String name)throws Exception{return field(app,name).get(app);}
    private int number(String name)throws Exception{return (int)value(name);}
    private float decimal(String name)throws Exception{return (float)value(name);}
    private void set(String name,Object value)throws Exception{field(app,name).set(app,value);}
    private Object call(String name,Class<?>[] signature,Object...args)throws Exception{Method m=MozhanApp.class.getDeclaredMethod(name,signature);m.setAccessible(true);return m.invoke(app,args);}
    private Object call(String name)throws Exception{return call(name,new Class<?>[0]);}
    private static void require(boolean condition,String message){checks++;if(!condition)throw new AssertionError(message);}
    private void eq(String key,Object expected)throws Exception{require(expected.equals(value(key)),key+" expected "+expected+", got "+value(key));}
    private void key(String...keys){for(String key:keys){require(app.onKeyDown(key,now),"consumed "+key);app.draw(canvas,now);app.onKeyUp(key,now);}}
    private void frames(int count){for(int i=0;i<count;i++){now+=50;app.draw(canvas,now);}}
    private void snap(String name)throws Exception{canvas.active=true;app.draw(canvas,now);canvas.save("字阵墨战-"+name+"-v0.5.0");canvas.active=false;}
    private void start(){app.start(now);}
    private void reload(){app.stop();app=new MozhanApp(this);start();}
    private void clear()throws Exception{call("finishVictory",new Class<?>[]{String.class},"test");}
    private Object boss()throws Exception{for(Object u:(Object[])value("enemies"))if(field(u,"alive").getBoolean(u)&&field(u,"isBoss").getBoolean(u))return u;throw new AssertionError("No boss");}
    private void bossWave()throws Exception{set("wave",2);set("waveSpawned",0);set("wavePrepTimer",.01f);frames(1);eq("bossAlive",true);require(decimal("drainTimer")>3.94f&&decimal("drainTimer")<=4f,"four-second warning");}
    private void enterChapter(int cleared,int stage)throws Exception{
        saves.put("chapter_clear_0",Integer.toString(cleared));saves.put("difficulty","0");start();key(OK);set("mapFocus",stage-1);key(OK);if(number("state")==4)key(OK);eq("state",1);
    }

    private void navigationAndSaves()throws Exception{
        saves.put("cont_0","8");saves.put("lvl_0","7");saves.put("scroll_0","42");saves.put("best_0","9999");
        saves.put("unlockMask","15");saves.put("inkRateLevel","2");saves.put("shards","91");
        start();require(!app.onKeyDown(BACK,now),"title can exit to host");snap("首页");
        key(OK);eq("state",5);snap("首章地图");
        key(LEFT);eq("mapFocus",0);key(RIGHT,OK);eq("state",5);eq("allySpawnCount",0);snap("未解锁情报");
        key(LEFT,OK);eq("state",1);eq("level",1);frames(20);
        key(BACK,DOWN,DOWN,DOWN,OK);eq("state",5);key(BACK);eq("state",0);
        key(DOWN,OK);eq("campaign",false);eq("level",8);eq("scroll",2);eq("state",1);
        require(saves.get("cont_0").equals("8")&&saves.get("lvl_0").equals("7"),"classic progress intact");
        call("backToMenu");key(UP,OK);eq("campaign",true);key(OK);clear();eq("state",2);key(OK);eq("mapFocus",1);
        require(saves.get("chapter_clear_0").equals("1"),"chapter checkpoint saved");
        key(OK);eq("state",4);key(RIGHT,OK);eq("scroll",1);require(saves.get("chapter_scroll_0").equals("11"),"chapter scroll isolated");
        require(saves.get("scroll_0").equals("42"),"classic scroll not touched");
        key(BACK,DOWN,OK);eq("scroll",1);eq("allySpawnCount",0);
        set("baseHp",0f);frames(1);eq("state",3);key(OK);eq("scroll",1);eq("score",0);
        reload();key(OK);eq("mapFocus",1);key(OK);eq("scroll",1);eq("unlockMask",15);eq("rateLevel",2);
        clear();key(OK,OK);eq("level",3);eq("scroll",1);eq("state",1);
        clear();key(OK,OK);eq("state",4);key(LEFT,OK);eq("scroll",2);
        require(saves.get("chapter_scroll_0").equals("22"),"scroll expires by pair, not scenery");
        key(BACK,DOWN,DOWN,DOWN,OK,BACK,RIGHT,OK);eq("mapFocus",0);
        require(saves.get("chapter_clear_1").equals("0"),"difficulty progress isolated");
        System.out.println("PASS navigation, locked stages, legacy saves, checkpoints, scrolls, retries, difficulty isolation");
    }

    private void rulesAndBoss()throws Exception{
        for(int lv=1;lv<=6;lv++){
            enterChapter(6,lv);
            for(int w=0;w<3;w++){
                set("wave",w);int total=(int)call("waveTotalFor",new Class<?>[]{int.class},w);set("waveTotal",total);
                for(int n=0;n<total;n++){set("waveSpawned",n);require((int)call("incomingType")==MozhanChapter.at(lv).enemyType(w,n,total),"briefing matches spawns");}
            }
            if(lv==3){call("restartLevel");call("spawnEnemy",new Class<?>[]{int.class,int.class,boolean.class},1,0,false);Object e=((Object[])value("enemies"))[0];require(Math.abs(field(e,"maxHp").getFloat(e)-(32+3*8)*1.25f*1.25f)<.01,"heavy shield multiplier");}
            if(lv==4){call("restartLevel");call("spawnEnemy",new Class<?>[]{int.class,int.class,boolean.class},2,2,false);Object e=((Object[])value("enemies"))[0];require(Math.abs(field(e,"speed").getFloat(e)-(24+4*1.2f)*1.3f*1.2f)<.01,"cavalry speed multiplier");}
            if(lv==5)require((int)call("waveTotalFor",new Class<?>[]{int.class},0)==8,"reinforcements");
        }
        for(boolean lite:new boolean[]{false,true}){
            enterChapter(6,6);set("lite",lite);bossWave();set("energy",100);key(UP);eq("drainTimer",0f);
            Object boss=boss();field(boss,"hp").setFloat(boss,field(boss,"maxHp").getFloat(boss)*.5f);
            frames(1);require(decimal("rageTimer")>3.94f&&decimal("rageTimer")<=4f,"four-second rage warning");snap(lite?"精简狂暴预警":"狂暴预警");
            key("menu");float time=decimal("rageTimer");frames(150);require(decimal("rageTimer")==time,"self pause freezes rage");
            app.pause(now);app.resume(now+10000);now+=10000;require(decimal("rageTimer")==time,"host pause freezes rage");key(BACK);
            set("energy",100);key(UP);eq("rageTimer",0f);eq("rageTriggered",true);eq("bossEnraged",false);frames(85);eq("bossEnraged",false);snap(lite?"精简狂暴打断":"狂暴打断");
            call("restartLevel");bossWave();boss=boss();float attack=field(boss,"atk").getFloat(boss);field(boss,"hp").setFloat(boss,field(boss,"maxHp").getFloat(boss)*.5f);
            frames(110);eq("bossEnraged",true);require(Math.abs(field(boss,"atk").getFloat(boss)-attack*1.35f)<.01,"rage increases attack");snap(lite?"精简狂暴生效":"狂暴生效");
            call("restartLevel");eq("rageTriggered",false);eq("bossEnraged",false);eq("rageTimer",0f);
        }
        enterChapter(6,6);bossWave();Object boss=boss();call("damageEnemy",new Class<?>[]{boss.getClass(),float.class,int.class,boolean.class},boss,99999f,-1,false);
        eq("state",1);require(number("waveSpawned")<number("waveTotal"),"killing boss waits for unspawned enemies");frames(2);eq("state",1);
        set("waveSpawned",number("waveTotal"));for(Object enemy:(Object[])value("enemies"))field(enemy,"alive").setBoolean(enemy,false);frames(1);eq("state",2);key(OK);eq("state",5);snap("全章平定");
        System.out.println("PASS stage rules, matching previews, rage activation/pause/interrupt/retry in both effects modes, final cleanup");
    }

    private void legacyFormations()throws Exception{
        saves.clear();saves.put("level","9");saves.put("unlockMask","7");start();key(DOWN,OK);eq("level",9);eq("campaign",false);key(OK);
        int expected=0;
        for(String recipe:new String[]{"000","111","222","333","013","012"}){
            call("restartLevel");for(char c:recipe.toCharArray()){set("selectedCard",c-'0');set("ink",100f);key(OK);}eq("lastTactic",expected++);eq("tacticCount",1);
        }
        call("restartLevel");set("selectedCard",0);key(OK);set("ink",0f);set("selectedCard",2);key(OK);eq("previous",0);
        app.stop();saves.put("cont_0","99");saves.put("scroll_0","498");app=new MozhanApp(this);start();key(DOWN,OK);eq("state",4);key(OK);clear();key(OK);eq("state",0);
        app.stop();saves.put("chapter_clear_0","999");saves.put("chapter_clear_1","bad");saves.put("chapter_clear_2","-1");app=new MozhanApp(this);start();key(OK);eq("mapFocus",5);key(BACK,RIGHT,OK);eq("mapFocus",0);
        System.out.println("PASS legacy formations, failed summon sequence, old-key migration, stage 99 and corrupt chapter saves");
    }

    private void walkthrough()throws Exception{
        saves.clear();start();key(OK);
        for(int lv=1;lv<=6;lv++){
            eq("mapFocus",lv-1);snap("关前情报-"+lv);key(OK);
            if(number("state")==4){set("scrollFocus",lv==3?1:lv==4?0:2);snap("兵法-"+lv);key(OK);}
            int frame;
            for(frame=0;frame<12000&&number("state")==1;frame++){
                if(frame%4==0){
                    int threat=(int)call("incomingType");float nearest=Float.MAX_VALUE;int combat=0;
                    for(Object e:(Object[])value("enemies"))if(field(e,"alive").getBoolean(e)&&!field(e,"isBoss").getBoolean(e)&&field(e,"x").getFloat(e)<nearest){nearest=field(e,"x").getFloat(e);threat=field(e,"type").getInt(e);}
                    float wounded=0;
                    for(Object ally:(Object[])value("allies"))if(field(ally,"alive").getBoolean(ally)&&field(ally,"type").getInt(ally)!=3){combat++;wounded+=1-field(ally,"hp").getFloat(ally)/field(ally,"maxHp").getFloat(ally);}
                    int selected=threat==0?1:threat==1?2:0;
                    if(frame%80==0&&combat>=4&&wounded>1.3)selected=3;
                    set("selectedCard",selected);if(decimal("ink")>=(selected==0?30:selected==1?25:selected==2?40:35))key(OK);
                    if(number("energy")==100&&((int)call("aliveEnemyCount"))>0)key(UP);
                }
                frames(1);if(frame==450)snap("实战-"+lv);
            }
            System.out.println("Walkthrough stage="+lv+" state="+number("state")+" frames="+frame+" base="+decimal("baseHp")+" "+value("summary"));
            require(number("state")==2,"fresh normal difficulty stage "+lv+" wins without injected combat stats");snap("胜利-"+lv);key(OK);
        }
        eq("state",5);require(saves.get("chapter_clear_0").equals("6"),"all six stages persisted");snap("六关通关");
        System.out.println("PASS fresh ordinary difficulty six-stage walkthrough without permanent upgrades");
    }

    private void capacity()throws Exception{
        enterChapter(6,6);
        for(String side:new String[]{"allies","enemies"}){
            int n=0;for(Object u:(Object[])value(side)){
                field(u,"alive").setBoolean(u,true);field(u,"isBoss").setBoolean(u,false);field(u,"type").setInt(u,n%3);
                field(u,"hp").setFloat(u,999999f);field(u,"maxHp").setFloat(u,999999f);field(u,"range").setFloat(u,2000f);
                field(u,"x").setFloat(u,side.equals("allies")?150+n*7:1150-n*7);field(u,"y").setFloat(u,330);
                field(u,"cooldown").setFloat(u,.1f);field(u,"attackTimer").setFloat(u,0);n++;
            }require(n==64,"fixed pool size");
        }
        for(boolean lite:new boolean[]{false,true}){
            set("lite",lite);int peak=0;for(int i=0;i<1200;i++){canvas.lines=0;frames(1);peak=Math.max(peak,canvas.lines);}require(peak<=(lite?8:24),"attack effects bounded");System.out.println("Capacity 128 units, lite="+lite+", peak lines="+peak);
        }
        app.onKeyDown(OK,now);app.releaseInputs();eq("confirmPressed",false);app.pause(now);app.resume(now+100000);eq("acc",0f);require(Canvas.overflows==0,"no text outside 1280x720");
        System.out.println("PASS 128-unit stress, bounded effects and pending-input clearing");
    }
    public static void main(String[] args)throws Exception{
        MozhanChecks test=new MozhanChecks();test.navigationAndSaves();test.rulesAndBoss();test.legacyFormations();test.walkthrough();test.capacity();
        String q=Character.toString((char)34);
        System.out.println("{"+q+"checks"+q+":"+checks+","+q+"fresh_normal_stages_won"+q+":6,"+q+"stress_units"+q+":128,"+q+"text_overflows"+q+":"+Canvas.overflows+"}");
    }
}
