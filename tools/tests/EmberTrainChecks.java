package tv.wanban.apps.embertrain;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.EmberTrainDesktop.Context;
import java.util.*;
import java.lang.reflect.Field;
import tv.wanban.sdk.InputEvent;

/** Legal production-rule paths, snapshots, actual input callbacks and real renderer. */
public final class EmberTrainChecks {
    private static long checks,edges,now;
    private static int terminals;
    private static final Canvas canvas=new Canvas();
    private static final Set<String> checkedText=new HashSet<String>();
    private static final Map<String,String> layoutSamples=new LinkedHashMap<String,String>();
    private static final Paint metrics=new Paint(Paint.ANTI_ALIAS_FLAG);
    static void require(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
    static EmberJourney copy(EmberJourney source){EmberJourney x=new EmberJourney();require(x.restore(source.save()),"legal snapshot restores: "+source.save());require(x.save().equals(source.save()),"exact snapshot round trip");return x;}
    static void action(EmberJourney g,int which,int option){require(g.phase==EmberJourney.BOARD&&g.activate(which),"open legal action");require(g.activate(option),"resolve legal option");require(g.phase==EmberJourney.RESULT,"result retained");require(g.activate(0),"read result");}
    static void next(EmberJourney g,int row){require(g.activate(3),"open departure");require(g.activate(row),"confirm departure");if(g.phase==EmberJourney.RESULT)require(g.activate(0),"read arrival");}
    static void basic(){
        EmberJourney g=new EmberJourney();String initial=g.save();
        require(g.actions==2&&g.coal==5&&g.food==6,"initial budget");require(!g.cancel(),"board cancel yields host pause");
        require(g.activate(0),"open candidate");require(g.actions==2&&g.coal==5,"browsing free");require(g.cancel(),"cancel choice");require(g.save().equals(initial),"cancel restores board and focus");
        action(g,0,0);require(g.person(EmberJourney.ZHOU)&&g.food==5&&g.actions==1,"rescue Zhou");
        action(g,2,1);require(g.parts==1&&g.actions==0&&g.has(EmberJourney.BOILER),"Zhou fixes without parts");
        String exhausted=g.save();require(!g.activate(1)&&g.save().equals(exhausted),"third action blocked atomically");
        require(g.coalCost(false)==2,"repaired departure cost");next(g,0);require(g.station==1&&g.actions==2&&g.departures==1,"real first departure");
        action(g,0,1);require(g.route==1&&g.parts==0,"Zhou clears with one part");action(g,1,0);require(g.person(EmberJourney.XIAO),"Xiao joins");
        next(g,0);require(g.station==2&&g.departures==2,"second arrival");
        action(g,0,0);action(g,2,0);require(g.clues>=2,"truth unlocked");
        require(g.activate(3)&&g.phase==EmberJourney.FINAL,"choose destination");require(g.activate(1)&&g.phase==EmberJourney.DEPART,"preview broadcast");
        int cost=g.coalCost(false),food=g.foodCost(),coal=g.coal;
        if(!g.enabled(0)){require(g.activate(2),"one emergency");require(g.activate(0),"read emergency");require(g.activate(3)&&g.activate(1),"return to broadcast bill");coal=g.coal;}
        require(g.activate(0)&&g.ending==2,"broadcast ending");require(g.coal==coal-cost&&food>=1,"bill charged once");
        String end=g.save();require(g.activate(1)&&g.phase==EmberJourney.HELP,"ending help");require(g.cancel()&&g.phase==EmberJourney.END,"help never revives finished journey");
        copy(g);require(g.ending==2,"ending preserved");
        g=new EmberJourney();require(!g.restore(null)&&!g.restore("garbage"),"bad snapshots rejected");String before=g.save();
        String[] cells=before.split("[|]");
        for(int i=1;i<cells.length;i++){String old=cells[i];cells[i]="999999";require(!g.restore(String.join("|",cells)),"out of range field "+i);require(g.save().equals(before),"invalid restore atomic");cells[i]=old;}
        require(!g.restore(before+"|1"),"trailing fields rejected");
        g=new EmberJourney();action(g,1,1);action(g,2,0);next(g,0);require(g.has(EmberJourney.DEBT),"borrow remembered");
        action(g,1,0);require(g.effectiveRoute()==3,"Xiao route");require(g.activate(3),"promise bill");require(g.coalCost(false)==g.coalCost(true)+2,"debt in complete bill");
        EmberJourney paid=copy(g),broken=copy(g);require(paid.activate(0)&&paid.has(EmberJourney.PAID),"pay promise");require(broken.activate(1)&&broken.has(EmberJourney.BROKEN),"break promise");
        require(broken.coal==paid.coal+2&&paid.trust==broken.trust+4,"promise consequences");require(!paid.story().equals(broken.story()),"next station replies differ");
    }
    static void text(String s,int size,int max){
        if(!checkedText.add(size+":"+s))return;metrics.setTextSize(size);require(metrics.measureText(s)<=max,"text fits card: "+s);
    }
    static void paths(){
        Set<String> seen=new HashSet<String>();ArrayDeque<EmberJourney> queue=new ArrayDeque<EmberJourney>();queue.add(new EmberJourney());
        boolean[] endings=new boolean[4];boolean[] stations=new boolean[3];boolean paid=false,broken=false,aid=false,aling=false;int states=0;
        while(!queue.isEmpty()){
            EmberJourney g=queue.removeFirst();String[] fields=g.save().split("[|]");
            // Merge histories only when their future rules are identical; test each real snapshot before expanding it.
            fields[3]=Integer.toString((g.used>>(g.station*3))&7);fields[13]="0";
            if(g.phase!=EmberJourney.RESULT){fields[15]="0";fields[16]="0";fields[17]="0";}
            String key=String.join("|",fields);if(!seen.add(key))continue;states++;require(states<1000000,"finite state exploration budget");
            copy(g);stations[g.station]=true;paid|=g.has(EmberJourney.PAID);broken|=g.has(EmberJourney.BROKEN);aid|=g.has(EmberJourney.AID);aling|=g.person(EmberJourney.ALING);
            layoutSamples.putIfAbsent(g.phase+"|"+g.title()+"|"+g.story(),g.save());
            require(g.coal>=0&&g.food>=0&&g.parts>=0&&g.actions>=0&&g.actions<=2,"no negative budget");
            for(int i=0;i<g.count();i++){text(g.rowTitle(i),22,745);text(g.rowDetail(i),18,745);if(!g.enabled(i)){String before=g.save();require(!g.activate(i)&&g.save().equals(before),"disabled action atomic");}}
            if(g.phase==EmberJourney.END){endings[g.ending]=true;terminals++;continue;}
            for(int i=0;i<g.count();i++){
                if(!g.enabled(i))continue;
                if(g.phase==EmberJourney.BOARD&&i>=4)continue;
                if(g.phase==EmberJourney.CHOICE&&i==g.count()-1)continue;
                if(g.phase==EmberJourney.DEPART&&i==4)continue;
                if(g.phase==EmberJourney.FINAL&&i==3)continue;
                EmberJourney x=copy(g);int c=x.coal,f=x.food,expectedC=g.coalCost(i==1),expectedF=g.foodCost();
                require(x.activate(i),"all enabled paths activate");edges++;
                if(g.phase==EmberJourney.DEPART&&(i==0||i==1))require(x.coal==c-expectedC&&x.food==f-expectedF,"preview equals settlement");
                if(g.phase==EmberJourney.CHOICE)require(x.actions==g.actions-1,"one decision one action");
                if(g.phase==EmberJourney.RESULT)require(x.coal==c&&x.food==f&&x.actions==g.actions,"reading result free");
                queue.addLast(x);
            }
        }
        for(int i=0;i<3;i++)require(stations[i],"station reached");for(int i=1;i<=3;i++)require(endings[i],"ending reached "+i);
        require(paid&&broken&&aid&&aling,"persistent branches covered");System.out.println("Reachable states: "+states+", legal transitions: "+edges+", terminal snapshots: "+terminals);
    }
    static void frame(EmberTrainApp a){now+=16;a.draw(canvas,now);}
    static void key(EmberTrainApp a,String action){a.onInput(InputEvent.key(action,InputEvent.DOWN,"keyboard",now));frame(a);a.onInput(InputEvent.key(action,InputEvent.UP,"keyboard",now));}
    static void tap(EmberTrainApp a,int row){int count=a.game.count();int start=count>=5?324:count==1?564:370,step=count>=5?54:count==1?72:70;float y=start+row*step+20;a.onInput(InputEvent.pointer("pointer.down",InputEvent.DOWN,"mouse",600,y,now));a.onInput(InputEvent.pointer("pointer.up",InputEvent.UP,"mouse",600,y,now));frame(a);}
    static void select(EmberTrainApp a,int row){while(a.game.focus!=row)key(a,"move.down");key(a,"confirm");}
    static EmberTrainApp fresh(Context ctx){EmberTrainApp a=new EmberTrainApp(ctx);a.start(0);frame(a);key(a,"move.down");key(a,"confirm");return a;}
    static void shot(EmberTrainApp a,String name)throws Exception{frame(a);canvas.save(name);checkLayout(a);}
    static int field(EmberTrainApp a,String key)throws Exception{Field f=EmberTrainApp.class.getDeclaredField(key);f.setAccessible(true);return f.getInt(a);}
    static void checkLayout(EmberTrainApp a)throws Exception{
        int rows=field(a,"rowCount"),start=field(a,"rowStart"),step=field(a,"rowStep"),height=field(a,"rowHeight"),lines=field(a,"lineCount");
        require(start+(rows-1)*step+height<=659,"cards inside panel");require(lines==0||230+(lines-1)*25+8<start,"story does not overlap choices");
    }
    static void input()throws Exception{
        Context ctx=new Context(false);ctx.data.put("journey","LEGACY-KEEP");EmberTrainApp a=new EmberTrainApp(ctx);a.start(0);shot(a,"01-标题");key(a,"move.down");key(a,"confirm");require(a.game.phase==EmberJourney.BOARD,"start with keys");shot(a,"02-无名站台");
        int writes=ctx.writes;for(int i=0;i<120;i++)frame(a);require(ctx.writes==writes,"idle frames never write save");
        a.onKeyDown("confirm",now);frame(a);require(a.game.phase==EmberJourney.CHOICE,"open options");for(int i=0;i<10;i++){a.onKeyDown("confirm",now);frame(a);}require(a.game.phase==EmberJourney.CHOICE&&a.game.actions==2,"held OK cannot execute next page");a.onKeyUp("confirm",now);shot(a,"03-救人选择");
        require(a.onKeyDown("cancel",now),"cancel choice consumed");frame(a);require(a.game.phase==EmberJourney.BOARD,"choice returns board");require(!a.onKeyDown("cancel",now),"idle cancel yields pause");
        float y=344;a.onInput(InputEvent.pointer("pointer.down",0,"touch",600,y,now));a.onInput(InputEvent.pointer("pointer.move",2,"touch",700,y,now));a.onInput(InputEvent.pointer("pointer.move",2,"touch",600,y,now));a.onInput(InputEvent.pointer("pointer.up",1,"touch",600,y,now));frame(a);require(a.game.phase==EmberJourney.BOARD,"drag out and back cancels");
        a.onInput(InputEvent.pointer("pointer.down",0,"touch",600,y,now));a.pause(now);a.resume(now);a.onInput(InputEvent.pointer("pointer.up",1,"touch",600,y,now));frame(a);require(a.game.phase==EmberJourney.BOARD,"pause clears pointer");
        a.onKeyDown("confirm",now);a.releaseInputs();frame(a);require(a.game.phase==EmberJourney.BOARD,"release clears pending confirm");
        tap(a,0);require(a.game.phase==EmberJourney.CHOICE,"tap opens");tap(a,0);require(a.game.phase==EmberJourney.RESULT&&a.game.actions==1,"tap executes once");shot(a,"04-老周上车");
        String snapshot=ctx.data.get(EmberTrainApp.SAVE_KEY);EmberTrainApp restored=new EmberTrainApp(ctx);restored.start(now);frame(restored);key(restored,"confirm");require(restored.game.save().equals(snapshot),"resume exact displayed outcome");
        key(a,"confirm");tap(a,2);tap(a,1);key(a,"confirm");require(a.game.actions==0,"two real actions");tap(a,3);shot(a,"05-出发账单");tap(a,0);shot(a,"06-第一次发车");key(a,"confirm");shot(a,"07-塌方货站");
        tap(a,1);tap(a,0);key(a,"confirm");tap(a,2);tap(a,0);key(a,"confirm");tap(a,3);shot(a,"08-小满带路账单");
        if(!a.game.enabled(0)){tap(a,2);key(a,"confirm");tap(a,3);}tap(a,0);shot(a,"09-小满带路回声");key(a,"confirm");shot(a,"10-灯塔岔口");
        tap(a,0);tap(a,0);key(a,"confirm");tap(a,2);tap(a,1);key(a,"confirm");tap(a,3);shot(a,"11-选择终点");tap(a,1);shot(a,"12-广播账单");
        if(!a.game.enabled(0)){tap(a,2);key(a,"confirm");tap(a,3);tap(a,1);}tap(a,0);require(a.game.ending==2,"real input completes truth journey");shot(a,"13-广播真相结局");
        int submits=ctx.submits;for(int i=0;i<20;i++)frame(a);a.pause(now);a.resume(now);a.stop();require(ctx.submits==submits&&submits==1,"score submitted once per completion");require(ctx.data.get("journey").equals("LEGACY-KEEP"),"legacy save untouched");
        Context bad=new Context(false);bad.data.put(EmberTrainApp.SAVE_KEY,"bad-save");EmberTrainApp broken=fresh(bad);require(broken.game.actions==2,"bad save starts only after explicit new");
        Context pc=new Context(false);EmberTrainApp pointer=fresh(pc);pointer.onInput(InputEvent.pointer("pointer.down",0,"touch",600,344,now));pointer.onInput(InputEvent.pointer("pointer.move",2,"touch",Float.NaN,344,now));pointer.onInput(InputEvent.pointer("pointer.up",1,"touch",600,344,now));frame(pointer);require(pointer.game.phase==0,"invalid pointer cancels click");
        require(Canvas.overflows==0,"no canvas text overflow");System.out.println("Production input path: 3 stops, Zhou/Xiao/Aling, emergency, truth ending; legacy save preserved.");
    }
    static void layouts()throws Exception{
        for(String snapshot:layoutSamples.values()){
            Context c=new Context(false);c.data.put(EmberTrainApp.SAVE_KEY,snapshot);EmberTrainApp a=new EmberTrainApp(c);a.start(now);frame(a);key(a,"confirm");checkLayout(a);
            Field f=EmberTrainApp.class.getDeclaredField("lines");f.setAccessible(true);String[] lines=(String[])f.get(a);StringBuilder joined=new StringBuilder();
            for(int i=0;i<field(a,"lineCount");i++)joined.append(lines[i]);
            require(joined.toString().equals(a.game.story().replace("\n","")),"story never truncated");text(a.game.title(),28,770);
        }
        require(Canvas.overflows==0,"all sampled layouts inside canvas");System.out.println("Distinct story/page layouts checked: "+layoutSamples.size());
    }
    static void choose(EmberTrainApp a,int row,boolean pointer){if(pointer)tap(a,row);else select(a,row);}
    static void fullInput(boolean pointer){
        Context c=new Context(false);EmberTrainApp a=new EmberTrainApp(c);a.start(now);frame(a);
        if(pointer){a.onInput(InputEvent.pointer("pointer.down",0,"touch",600,460,now));a.onInput(InputEvent.pointer("pointer.up",1,"touch",600,460,now));frame(a);}
        else {key(a,"move.down");key(a,"confirm");}
        require(a.game.phase==EmberJourney.BOARD,"independent input starts journey");
        int[][] orders={{1,0,2,0},{1,0,2,0},{0,0,2,1}};
        for(int station=0;station<3;station++){
            for(int action=0;action<2;action++){choose(a,orders[station][action*2],pointer);choose(a,orders[station][action*2+1],pointer);choose(a,0,pointer);}
            choose(a,3,pointer);if(station==2)choose(a,1,pointer);choose(a,0,pointer);if(station<2)choose(a,0,pointer);
        }
        require(a.game.ending==2&&a.game.departures==3,"independent input completes all three stops");require(c.submits==1,"independent ending submitted once");
        System.out.println((pointer?"Pointer-only":"Keyboard-only")+" complete journey passed.");
    }
    public static void main(String[] args)throws Exception{basic();paths();input();layouts();fullInput(false);fullInput(true);System.out.println("EmberTrain checks passed: "+checks+" assertions.");}
}
