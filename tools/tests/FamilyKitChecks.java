package tv.wanban.apps.familykit;

import android.graphics.Canvas;
import android.graphics.FamilyKitDesktop.Context;
import tv.wanban.sdk.InputEvent;
import java.util.*;

/** Runs the production entry, input queue, pause lifecycle, storage and Canvas rendering. */
public final class FamilyKitChecks {
    static int checks;static long now;static final Canvas canvas=new Canvas();
    static void ok(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    static void frame(FamilyKitApp app){app.draw(canvas,++now);}
    static void key(FamilyKitApp app,String k){app.onInput(InputEvent.key(k,InputEvent.DOWN,"test",now));app.onInput(InputEvent.key(k,InputEvent.UP,"test",now));frame(app);}
    static int index(FamilyKitApp a,int action){for(int i=0;i<a.buttonCount();i++)if(a.buttonAction(i)==action)return i;throw new AssertionError("missing action "+action);}
    static void pointer(FamilyKitApp a,String k,int phase,float x,float y){a.onInput(InputEvent.pointer(k,phase,"test",x,y,now));}
    static void tap(FamilyKitApp a,int action){int i=index(a,action);ok(a.buttonEnabled(i),"tap active action "+action);float x=a.buttonX(i),y=a.buttonY(i);pointer(a,"pointer.down",InputEvent.DOWN,x,y);pointer(a,"pointer.up",InputEvent.UP,x,y);frame(a);}
    static FamilyKitApp app(Context ctx){FamilyKitApp a=new FamilyKitApp(ctx,new FamilyTools(new Random(71)));a.start(now);frame(a);return a;}
    static FamilyKitApp open(int tool){FamilyKitApp a=app(new Context(false));if(tool>0){if(tool>=4)key(a,"move.down");for(int i=0;i<(tool-1)%3;i++)key(a,"move.right");key(a,"confirm");ok(a.screen()==tool,"remote opens tool "+tool);}return a;}
    static void shot(FamilyKitApp a,String name)throws Exception{frame(a);canvas.save(name);}
    static void reachability(int screen,boolean active){
        String[] dirs={"move.up","move.down","move.left","move.right"};
        Map<Integer,List<String>> paths=new LinkedHashMap<>();FamilyKitApp base=navApp(screen,active);paths.put(base.focus(),new ArrayList<>());
        ArrayDeque<Integer> pending=new ArrayDeque<>();pending.add(base.focus());
        while(!pending.isEmpty()){int from=pending.remove();for(String dir:dirs){FamilyKitApp a=navApp(screen,active);for(String step:paths.get(from))key(a,step);ok(a.focus()==from,"stable focus path");key(a,dir);if(!paths.containsKey(a.focus())){List<String> p=new ArrayList<>(paths.get(from));p.add(dir);paths.put(a.focus(),p);pending.add(a.focus());}}}
        for(int i=0;i<base.buttonCount();i++)if(base.buttonEnabled(i))ok(paths.containsKey(i),"reachable screen="+screen+" active="+active+" action="+base.buttonAction(i));
    }
    static FamilyKitApp navApp(int screen,boolean active){FamilyKitApp a=open(screen==7?6:screen);if(screen==7)tap(a,71);if(active){if(screen==1)tap(a,20);if(screen==2)tap(a,30);if(screen==3)tap(a,41);if(screen==4)tap(a,52);if(screen==5)tap(a,61);}return a;}
    static void focus(FamilyKitApp a,int action)throws Exception{
        java.lang.reflect.Field f=FamilyKitApp.class.getDeclaredField("focus");f.setAccessible(true);int i=index(a,action);ok(a.buttonEnabled(i),"focus active action "+action);f.setInt(a,i);frame(a);
    }
    static void direction(FamilyKitApp a,int from,String dir,int to)throws Exception{
        focus(a,from);key(a,"move."+dir);ok(a.buttonAction(a.focus())==to,"spatial focus screen="+a.screen()+" from="+from+" dir="+dir+" expected="+to+" actual="+a.buttonAction(a.focus()));
    }
    static void spatialChecks()throws Exception{
        FamilyKitApp a=open(1);
        direction(a,29,"down",90);direction(a,90,"left",20);direction(a,20,"right",90); // reset disabled
        direction(a,90,"up",25);direction(a,25,"left",24);direction(a,25,"right",29);direction(a,26,"up",26);
        tap(a,20);now+=100;frame(a);tap(a,20); // reset enabled
        direction(a,90,"left",21);direction(a,21,"left",20);direction(a,20,"right",21);direction(a,21,"right",90);
        tap(a,20);direction(a,90,"up",90);direction(a,20,"right",21); // skip disabled editing controls
        a=open(3);direction(a,41,"right",43);direction(a,43,"left",41);direction(a,41,"left",41);
        tap(a,41);tap(a,43);
        direction(a,41,"right",43);direction(a,43,"left",41);direction(a,40,"right",42);direction(a,42,"left",40);
        direction(a,41,"down",40);direction(a,40,"up",41);direction(a,43,"down",42);direction(a,42,"up",43);
        direction(a,40,"down",45);direction(a,42,"down",90);direction(a,45,"right",46);direction(a,90,"right",90);
        focus(a,41);int i=index(a,41),x=(int)a.buttonX(i);
        ok(canvas.pixel(x,341)!=canvas.pixel(x,336),"cyan focus halo contrasts with team background");
        ok(canvas.pixel(x,356)!=canvas.pixel(x,341),"cyan focus fill contrasts with halo");
        shot(a,"15-青队加分焦点");focus(a,43);shot(a,"16-橙队加分焦点");
        a=open(4);direction(a,54,"right",50);direction(a,50,"right",51);direction(a,51,"right",55);direction(a,55,"left",51);
        direction(a,52,"right",90);direction(a,52,"up",50);direction(a,55,"right",55);
        focus(a,55);key(a,"confirm");ok(a.tools.lotSize==16,"remote adds ten people");shot(a,"17-抽签快速调整人数");
        key(a,"confirm");ok(a.tools.lotSize==26,"remote repeats explicit add ten");for(int n=0;n<8;n++)key(a,"confirm");ok(a.tools.lotSize==99&&!a.buttonEnabled(index(a,55))&&!a.buttonEnabled(index(a,51)),"add ten clamps at 99 and disables increases");
        tap(a,54);ok(a.tools.lotSize==89,"subtract ten");while(a.tools.lotSize>2)tap(a,54);ok(a.tools.lotSize==2&&!a.buttonEnabled(index(a,54))&&!a.buttonEnabled(index(a,50)),"subtract ten clamps at 2 and disables decreases");
        tap(a,55);tap(a,52);String saved=a.tools.save();tap(a,55);
        ok(a.modal()==6&&a.tools.save().equals(saved)&&a.buttonAction(a.focus())==92,"bulk change with records defaults cancel without mutation");shot(a,"18-抽签改人数确认");key(a,"confirm");ok(a.tools.save().equals(saved),"cancel bulk change preserves exact draw");
        tap(a,55);tap(a,91);ok(a.tools.lotSize==22&&a.tools.lotCount==0&&a.tools.lotResult==0,"confirm bulk change clears draw history");
        tap(a,52);tap(a,54);tap(a,91);ok(a.tools.lotSize==12&&a.tools.lotCount==0,"confirmed subtract ten clears history");
        FamilyTools restored=new FamilyTools();ok(restored.restore(a.tools.save())&&restored.lotSize==12,"bulk size persists in existing save format");
        a=open(2);direction(a,30,"right",90);direction(a,90,"left",30);
        a=open(5);direction(a,62,"left",61);direction(a,61,"left",61);direction(a,62,"right",90);
        a=open(6);direction(a,70,"right",71);direction(a,71,"right",90);tap(a,71);direction(a,100,"right",101);direction(a,101,"down",104);direction(a,111,"down",90);
        a=open(0);direction(a,10,"right",11);direction(a,11,"down",14);direction(a,15,"right",15);
        a=open(3);tap(a,45);direction(a,92,"left",91);direction(a,91,"right",92);direction(a,92,"right",92);
    }
    public static void main(String[] args)throws Exception{
        Context ctx=new Context(false);FamilyKitApp a=app(ctx);shot(a,"01-工具首页");ok(canvas.pixel(10,10)==tv.wanban.sdk.AppPalette.BACKGROUND,"uses SDK dark background");int writes=ctx.writes;for(int i=0;i<30;i++)frame(a);ok(writes==ctx.writes,"idle frames do not write storage");
        a.onKeyDown("confirm",now);a.onKeyDown("confirm",now);ok(a.screen()==0,"callback only queues");frame(a);ok(a.screen()==1&&!a.tools.timerRunning,"held confirm does not start timer after opening");a.releaseInputs();
        shot(a,"02-倒计时设置");tap(a,26);ok(a.tools.timerSeconds==300,"timer preset");tap(a,20);now+=5000;frame(a);ok(a.tools.remainingMs<=295000&&a.tools.remainingMs>294900,"timer elapsed");shot(a,"03-倒计时运行");
        key(a,"cancel");ok(a.modal()==1&&!a.tools.timerRunning&&a.focus()==1,"leave pauses and defaults cancel");shot(a,"04-离开倒计时确认");key(a,"confirm");ok(a.screen()==1&&a.modal()==0,"default confirm preserves timer");tap(a,20);a.pause(now+1000);long remaining=a.tools.remainingMs;now+=100000;a.resume(now);frame(a);ok(a.tools.remainingMs==remaining&&!a.tools.timerRunning,"host pause excludes background and needs manual resume");
        FamilyKitApp restored=app(ctx);ok(restored.tools.remainingMs==remaining&&!restored.tools.timerRunning,"app restores paused timer");a.tools.configureTimer(1);frame(a);tap(a,20);now+=1500;frame(a);ok(a.tools.timerDone,"timer done entry UI");shot(a,"05-倒计时完成");key(a,"cancel");ok(a.screen()==0,"completed timer exits directly");
        a=open(2);tap(a,30);for(int i=0;i<10;i++){now+=1234;frame(a);tap(a,31);}ok(a.tools.lapCount==8,"entry lap rollover");shot(a,"06-秒表计圈");tap(a,30);tap(a,32);key(a,"confirm");ok(a.tools.watchMs>0,"default cancel clear watch");tap(a,32);tap(a,91);ok(a.tools.watchMs==0&&a.tools.lapCount==0,"confirmed watch clear");ok(new FamilyTools().restore(a.tools.save()),"clear watch save valid");
        a=open(3);for(int i=0;i<12;i++)tap(a,41);for(int i=0;i<9;i++)tap(a,43);tap(a,44);ok(a.tools.scoreA==12&&a.tools.scoreB==8,"score undo from entry");shot(a,"07-两队记分");tap(a,45);key(a,"cancel");ok(a.tools.scoreA==12,"cancel score reset");tap(a,45);tap(a,91);ok(a.tools.scoreA==0&&!a.tools.canUndo(),"confirm score reset");
        a=open(4);for(int i=0;i<6;i++)tap(a,52);ok(!a.buttonEnabled(index(a,52)),"exhausted draw disabled");shot(a,"08-抽签完成");tap(a,51);ok(a.modal()==6&&a.tools.lotSize==6,"size change confirmation");tap(a,91);ok(a.tools.lotSize==7&&a.tools.lotCount==0,"confirmed lot reconfigure");
        a=open(5);for(int i=0;i<3;i++)tap(a,61);tap(a,62);ok(a.tools.diceCount==4&&a.tools.diceTotal()>=4,"entry four dice");shot(a,"09-四颗骰子");
        a=open(6);tap(a,70);int first=a.tools.mealResult;tap(a,70);ok(a.tools.mealResult!=first,"entry meal nonrepeat");shot(a,"10-今天吃什么");tap(a,71);shot(a,"11-候选菜管理");for(int i=1;i<12;i++)tap(a,100+i);tap(a,100);ok(a.tools.mealMask==1,"entry retains at least one");key(a,"cancel");ok(a.screen()==6,"menu back to meal");key(a,"cancel");ok(a.screen()==0,"meal back to home");ok(!a.onKeyDown("cancel",now),"home back delegates host");
        a=app(new Context(false));float x=a.buttonX(0),y=a.buttonY(0);pointer(a,"pointer.down",0,x,y);pointer(a,"pointer.move",2,x+30,y);pointer(a,"pointer.up",1,x,y);frame(a);ok(a.screen()==0,"drag back cancels tap");pointer(a,"pointer.down",0,x,y);a.pause(now);a.resume(now+1);pointer(a,"pointer.up",1,x,y);frame(a);ok(a.screen()==0,"pause clears pointer");a.onKeyDown("confirm",now);a.pause(now);a.resume(now+1);frame(a);ok(a.screen()==0,"pause clears queued key");
        ctx=new Context(false);ctx.data.put(FamilyKitApp.SAVE_KEY,"broken");a=app(ctx);ok(ctx.writes==0,"invalid save not overwritten while idle");tap(a,12);tap(a,41);ok(new FamilyTools().restore(ctx.saveGet(FamilyKitApp.SAVE_KEY)),"new action replaces invalid save");
        spatialChecks();
        for(int screen=0;screen<=7;screen++){reachability(screen,false);if(screen>=1&&screen<=5)reachability(screen,true);}
        a=open(3);a.tools.scoreA=a.tools.scoreB=999;a.tools.changed();frame(a);shot(a,"12-三位数记分");a=open(4);a.tools.setLotSize(99);for(int i=0;i<99;i++)tap(a,52);frame(a);shot(a,"13-九十九人抽签");ok(!a.buttonEnabled(index(a,52)),"99-person complete disables draw");FamilyTools full=new FamilyTools();ok(full.restore(a.tools.save())&&full.lotCount==99,"99-person UI save restores full round");
        a=open(2);a.tools.watchMs=FamilyTools.MAX_WATCH_MS;a.tools.changed();frame(a);shot(a,"14-秒表上限");ok(Canvas.overflows==0,"all drawn text in canvas bounds");
        for(int screen:new int[]{0,2}){a=open(screen);if(screen==2)tap(a,30);for(int i=0;i<120;i++)frame(a);long[] durations=new long[360];for(int i=0;i<durations.length;i++){now+=16;long start=System.nanoTime();a.draw(canvas,now);durations[i]=System.nanoTime()-start;}Arrays.sort(durations);System.out.printf(java.util.Locale.ROOT,"Desktop AWT draw screen %d: median %.3f ms, p95 %.3f ms, max %.3f ms (not Android device measurements)%n",screen,durations[180]/1e6,durations[342]/1e6,durations[359]/1e6);}
        System.out.println("FamilyKit entry/input/render checks passed: "+checks);
    }
}
