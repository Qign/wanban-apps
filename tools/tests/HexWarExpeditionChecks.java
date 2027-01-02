package tv.wanban.apps.hexwar;

import android.graphics.Canvas;
import java.util.*;
import tv.wanban.sdk.InputEvent;

/** Exercises production transitions and restores between completed actions. */
final class HexWarExpeditionChecks {
    static void check(boolean ok,String message){HexWarChecks.require(ok,message);}
    static void ok(HexWarGame a){HexWarChecks.ok(a);}
    static void key(HexWarGame a,String key){HexWarChecks.key(a,key);}
    static HexWarGame fresh(HexWarChecks.Context c){HexWarGame a=new HexWarGame(c);a.reset(0);return a;}
    static HexWarGame continuation(HexWarChecks.Context c){HexWarGame a=fresh(c);check(a.run.active,"saved run found");ok(a);check(a.playingExpedition,"continue enters saved run");return a;}
    static void compare(HexWarGame a,HexWarGame b){
        check(a.run.encode(a).equals(b.run.encode(b)),"full completed action state restores exactly");
    }
    static void preview(HexWarGame a,String name)throws Exception{a.refresh();HexWarChecks.shot(a,"远征小队-征途-"+name+"-v0.1.2-v1");}
    static void flow()throws Exception{
        HexWarChecks.Context c=new HexWarChecks.Context();HexWarGame a=fresh(c);preview(a,"首页");ok(a);
        check(a.screen==HexWarGame.REWARD&&a.run.initial,"starts at initial tactic");preview(a,"战术三选一");
        int[] initial=a.run.offers.clone();a.onPause(10);HexWarGame b=continuation(c);compare(a,b);check(Arrays.equals(initial,b.run.offers),"reload keeps offers");
        ok(a);check(a.screen==HexWarGame.ROUTE&&!a.run.initial,"tactic leads to route");check(Integer.bitCount(a.run.tactics)==1,"one initial tactic");preview(a,"路线");
        b=continuation(c);compare(a,b);ok(a);check(a.screen==HexWarGame.FORMATION,"route leads to formation");preview(a,"队伍整备");ok(a);
        check(a.screen==HexWarGame.PLAY&&a.g.expedition,"formation launches expedition battle");preview(a,"第一战");
        String start=c.saves.get(HexWarExpedition.BATTLE_SAVE);check(start!=null,"battle start snapshot exists");
        ok(a);check(a.selected==0,"battle select retained");a.onPause(20);b=continuation(c);compare(a,b);
        a.g.movement(0);int destination=-1;for(int i=0;i<72;i++)if(a.g.canMove(0,i)){destination=i;break;}check(destination>=0,"first battle move exists");
        a.focus=destination;ok(a);check(a.g.units[0].moved,"move through actual controller");a.onPause(30);b=continuation(c);compare(a,b);key(b,"cancel");check(!b.g.units[0].moved,"restored move can undo");
        // Restore the original game snapshot to play the actual first battle without altered fixtures.
        check(a.run.restore(a,start),"restore actual battle start");a.onPause(40);int guard=0;
        while(a.g.phase<2&&guard++<500){if(a.g.phase==0)HexWarChecks.playerTurn(a.g,null);else a.g.stepEnemy();a.onPause(50);b=continuation(c);compare(a,b);}
        check(a.g.phase==2,"first expedition encounter has a legal win");key(a,"confirm");HexWarChecks.frames(a,30);check(a.screen==HexWarGame.RESULT,"expedition result reached");
        check(a.run.coins==30&&a.run.wins==1,"first reward settled once");int coins=a.run.coins;preview(a,"战果");b=continuation(c);compare(a,b);HexWarChecks.frames(b,10);check(b.run.coins==coins,"restore result no duplicate coins");
        ok(a);check(a.screen==HexWarGame.REWARD,"result offers tactic");ok(a);check(a.screen==HexWarGame.CAMP,"first reward enters camp");preview(a,"营地");
        ok(a);check(a.run.rosterSize==4&&a.run.coins==5,"recruit medic costs 25");ok(a);check(a.run.coins==5,"repeat recruit atomic");
        a.run.choice=2;ok(a);check(a.screen==HexWarGame.ROUTE&&a.run.stage==1,"camp advances stage");a.run.choice=1;ok(a);check(a.screen==HexWarGame.FORMATION,"elite formation");
        a.run.choice=2;ok(a);check(a.run.swapSlot==2,"choose a starting slot");a.run.choice=3;ok(a);check(a.run.lineup[2]==3,"medic swapped into lineup");preview(a,"医师替补");
        a.run.choice=4;ok(a);check(a.g.units[2].type==3&&a.g.count==7,"elite battle has medic and four enemies");a.onPause(60);b=continuation(c);compare(a,b);
        // Fixture terminal state solely checks idempotent reward screens and route transitions.
        a.g.phase=2;key(a,"confirm");HexWarChecks.frames(a,30);check(a.run.coins==35,"elite pays 30");ok(a);check(a.canReroll(),"elite unlocks one reroll");a.run.choice=3;ok(a);check(!a.canReroll(),"reroll exactly once");ok(a);check(a.screen==HexWarGame.EVENT,"second reward enters event");preview(a,"事件");
        a.run.choice=1;ok(a);check(a.run.stage==2&&a.screen==HexWarGame.ROUTE,"event advances to finale");ok(a);a.run.choice=4;ok(a);preview(a,"守将预警");check(a.g.bossId==3&&a.g.warningCol>=0,"boss starts with warning");
        a.onPause(70);b=continuation(c);compare(a,b);key(a,"menu");a.overlayIndex=3;ok(a);check(a.screen==HexWarGame.JOURNAL,"journal reachable with dpad only");preview(a,"队伍战术");ok(a);
        a.g.phase=2;key(a,"confirm");HexWarChecks.frames(a,30);ok(a);check(a.screen==HexWarGame.FINISH&&a.run.wins==3,"three battles complete run");preview(a,"征途结算");
        a.onPause(80);b=continuation(c);compare(a,b);check(!c.saves.containsKey("campaign.completed.v1"),"expedition never writes classic progress");
        // Classic mode cannot overwrite a suspended expedition.
        String saved=c.saves.get(HexWarExpedition.SAVE);a=fresh(c);a.homeIndex=2;ok(a);ok(a);ok(a);a.onPause(90);check(saved.equals(c.saves.get(HexWarExpedition.SAVE)),"classic mode preserves expedition save");
    }
    static HexWarEngine fixture(int type,int flags){
        HexWarExpedition r=new HexWarExpedition();r.start(51);r.initial=false;r.lineup[0]=type;r.rosterSize=4;r.tactics=flags;
        HexWarEngine g=new HexWarEngine();g.configureExpedition(r);Arrays.fill(g.terrain,(byte)0);
        g.units[0].cell=HexWarEngine.cell(4,3);g.units[1].cell=HexWarEngine.cell(1,0);g.units[2].cell=HexWarEngine.cell(1,5);g.units[3].cell=HexWarEngine.cell(5,3);g.units[4].cell=HexWarEngine.cell(9,0);return g;
    }
    static void mechanics(){
        HexWarEngine g=fixture(0,8);int targetHp=g.units[3].hp,push=HexWarEngine.cell(6,3);check(g.canSkill(0,3)&&g.pushCell(0,3)==push,"shield push preview");int amount=g.skillAmount(0,3);check(g.skill(0,3),"shield skill legal");check(g.units[3].hp==targetHp-amount&&g.units[3].cell==push,"push and preview match");check(!g.skill(0,3)&&g.units[0].skillUsed,"skill once per battle");
        g=fixture(0,8);g.terrain[push]=2;check(g.skillAmount(0,3)==g.damage(0,3)+4,"blocked push tactic preview");int before=g.units[3].hp;g.skill(0,3);check(g.units[3].hp==Math.max(0,before-12),"collision adds four to actual shield damage");
        g=fixture(1,4);g.units[3].marked=true;check(g.damage(0,3)==9,"marked target archer +3");check(g.skill(0,3)&&g.units[3].rooted&&g.moveBudget(3)==0,"binding prevents movement");
        g=fixture(2,16);g.units[4].cell=HexWarEngine.cell(6,3);before=g.units[4].hp;g.skill(0,3);check(g.units[4].hp==before-6,"mage burst adjacent damage");
        g=fixture(2,16);g.units[4].cell=HexWarEngine.cell(6,3);before=g.units[4].hp;g.attack(0,3);check(g.units[4].hp==before-3,"mage tactic normal splash");
        g=fixture(3,0);g.units[1].cell=HexWarEngine.cell(4,2);g.units[1].hp=5;g.units[1].updateText();amount=g.skillAmount(0,1);check(amount==9,"medic heals ceil 35 percent");check(g.skill(0,1)&&g.units[1].hp==14,"heal preview matches");
        g=fixture(3,0);check(!g.canSkill(0,1)&&!g.skill(0,1)&&!g.units[0].acted&&!g.units[0].skillUsed,"full hp invalid heal atomic");
        g=fixture(0,1);int forest=HexWarEngine.cell(3,3);g.terrain[forest]=1;g.movement(0);check(g.costs[forest]==1,"forest tactic movement cost");
        g=fixture(0,2);g.units[3].atk=10;g.units[1].cell=HexWarEngine.cell(4,2);check(g.damage(3,0)==3,"adjacent ally reduces damage");
        g=fixture(0,64);check(g.moveBudget(0)==4,"first turn movement tactic");g.turn=2;check(g.moveBudget(0)==3,"first turn only");
        g=fixture(3,32);g.units[0].hp=3;g.units[1].hp=10;g.units[2].hp=12;g.endTurn();check(g.units[0].hp==6,"end turn medic passive chooses lowest ratio");
        HexWarExpedition r=new HexWarExpedition();r.start(20);r.stage=2;g.configureExpedition(r);int col=g.warningCol;g.units[0].hp=36;g.endTurn();g.stepEnemy();check(g.units[0].hp==28&&g.warningCol==-1,"telegraphed sweep once");int after=g.units[0].hp;g.stepEnemy();check(g.units[0].hp>=after-20,"no duplicate sweep");
        r.start(33);r.route=1;g.configureExpedition(r);g.units[0].cell=g.goalCell;g.units[0].hp=100;g.units[0].maxHp=100;g.units[0].def=100;g.endTurn();for(int n=0;n<50&&g.phase<2;n++)g.stepEnemy();check(g.phase==2,"capture requires surviving enemy response");
    }
    static void seedsAndSaves(){
        Set<Integer> masks=new HashSet<>();
        for(int seed=1;seed<=100;seed++){
            HexWarExpedition a=new HexWarExpedition(),b=new HexWarExpedition();a.start(seed);b.start(seed);check(Arrays.equals(a.offers,b.offers),"same seed offers deterministic");int mask=0;
            for(int n:a.offers){check(n!=5,"medic tactic gated before recruit");check((mask&1<<n)==0,"offer distinct");mask|=1<<n;}masks.add(mask);
            a.chooseTactic(0);a.drawOffers();for(int n:a.offers)check((a.tactics&1<<n)==0,"owned tactics excluded");
        }check(masks.size()>10,"seeds vary initial choices");
        HexWarChecks.Context ctx=new HexWarChecks.Context();HexWarGame a=fresh(ctx);ok(a);ok(a);ok(a);ok(a);String good=ctx.saves.get(HexWarExpedition.SAVE);check(good.length()<8000,"battle save a few KB");
        for(String bad:new String[]{"bad",good.substring(0,good.length()/2),good+",extra",good.replace("HWX1,1,","HWX1,9,")}){HexWarGame b=fresh(new HexWarChecks.Context());check(!b.run.restore(b,bad),"corrupt snapshot rejected");}
        a.run.restore(a,ctx.saves.get(HexWarExpedition.BATTLE_SAVE));a.run.practice=true;a.onPause(1);HexWarGame b=continuation(ctx);check(b.run.practice,"practice flag survives reload");
        // The exact pointer path through all new choices, including one medical swap.
        ctx=new HexWarChecks.Context();a=fresh(ctx);HexWarChecks.pointer(a,180,525);check(a.screen==HexWarGame.REWARD,"touch starts expedition");
        HexWarChecks.pointer(a,220,310);check(a.screen==HexWarGame.ROUTE,"touch chooses tactic");HexWarChecks.pointer(a,300,320);check(a.screen==HexWarGame.FORMATION,"touch chooses route");HexWarChecks.pointer(a,640,552);check(a.screen==HexWarGame.PLAY,"touch launches battle");
        key(a,"menu");a.overlayIndex=5;ok(a);check(a.run.practice,"actual practice retry marks run");key(a,"menu");a.overlayIndex=4;ok(a);a.onStop();check(ctx.best==0,"suspended practice cannot leak scores");
        a.homeIndex=1;ok(a);check(a.screen==HexWarGame.NEW_RUN&&a.run.choice==1,"new run defaults to preserving active run");String preserved=ctx.saves.get(HexWarExpedition.SAVE);ok(a);check(a.screen==HexWarGame.HOME&&preserved.equals(ctx.saves.get(HexWarExpedition.SAVE)),"preserve old run confirmation");
        b=continuation(ctx);b.ctx.savePut(HexWarExpedition.BATTLE_SAVE,"HWX1,1,1,broken");String valid=ctx.saves.get(HexWarExpedition.SAVE);key(b,"menu");b.overlayIndex=5;ok(b);check(b.run.active&&b.playingExpedition,"bad practice snapshot retains live run");
    }
    static void turn(HexWarEngine g){
        for(int id=0;id<3&&g.phase==0;id++){
            if(!g.canAct(id))continue;HexWarEngine.Unit u=g.units[id];
            if(u.type==3&&!u.skillUsed){int target=-1;for(int i=0;i<3;i++)if(g.canSkill(id,i)&&g.units[i].maxHp-g.units[i].hp>=6&&(target<0||g.units[i].hp*g.units[target].maxHp<g.units[target].hp*g.units[i].maxHp))target=i;if(target>=0){check(g.skill(id,target),"bot healing legal");continue;}}
            g.movement(id);int[] reachable=g.costs.clone(),toward=new int[72],prev=new int[72],scratch=new int[72];Arrays.fill(toward,10000);
            if(g.objective==2)g.paths(g.goalCell,id,toward,prev);else for(int t=3;t<g.count;t++)if(g.units[t].alive){g.paths(g.units[t].cell,id,scratch,prev);for(int c=0;c<72;c++)toward[c]=Math.min(toward[c],scratch[c]);}
            int best=u.cell,value=Integer.MIN_VALUE;
            for(int c=0;c<72;c++){
                if(reachable[c]>g.moveBudget(id)||(c!=u.cell&&g.at(c)>=0))continue;
                int score=-Math.min(999,toward[c])*12+g.cover(c)*3-reachable[c];
                for(int t=3;t<g.count;t++)if(g.canAttackFrom(id,t,c))score=Math.max(score,1000+Math.min(g.damage(id,t),g.units[t].hp)*20+(g.damage(id,t)>=g.units[t].hp?500:0)-g.units[t].hp+HexWarEngine.distance(c,g.units[t].cell)*(u.type==0?0:3)+g.cover(c)*4-reachable[c]);
                if(g.objective==2&&c==g.goalCell)score=100000;
                if(c%12==g.warningCol)score-=1400;
                if(score>value){value=score;best=c;}
            }
            if(best!=u.cell)check(g.move(id,best),"expedition bot legal move");if(g.phase!=0)break;
            int target=-1,bestDamage=-1;for(int t=3;t<g.count;t++)if(g.canAttack(id,t)){int amount=g.damage(id,t),score=Math.min(amount,g.units[t].hp)*20+(amount>=g.units[t].hp?500:0)-g.units[t].hp;if(score>bestDamage){bestDamage=score;target=t;}}
            if(target>=0){if(g.canSkill(id,target)&&u.type!=3)check(g.skill(id,target),"bot skill legal");else check(g.attack(id,target),"bot attack legal");}else check(g.waitUnit(id),"bot wait legal");
        }
    }
    static void fullRuns()throws Exception{
        int completed=0,battles=0;int[] familyWins=new int[4];boolean shot=false;
        for(int seed=1;seed<=48;seed++){
            HexWarGame a=fresh(new HexWarChecks.Context());a.run.start(seed);a.playingExpedition=true;a.run.tactics=1<<(seed%5);a.run.initial=false;
            int family=(seed%2)*2+(seed/2%2);boolean successful=true;
            for(int stage=0;stage<3;stage++){
                a.run.stage=stage;a.run.route=seed%2;a.run.inBattle=true;a.run.settled=false;
                a.g.configureExpedition(a.run);a.screen=3;a.restoreVisuals();
                for(int step=0;step<300&&a.g.phase<2;step++){
                    if(a.g.phase==0)turn(a.g);else a.g.stepEnemy();HexWarChecks.integrity(a.g);
                    if(seed<=4){String state=a.run.encode(a);HexWarGame restored=fresh(new HexWarChecks.Context());check(restored.run.restore(restored,state),"simulation action save valid");compare(a,restored);}
                }
                check(a.g.phase>=2,"expedition battle terminates");battles++;HexWarChecks.fullGames++;a.run.settle(a.g);
                if(a.g.phase!=2){successful=false;System.out.println("Run failed seed="+seed+" stage="+stage+" family="+family+" turn="+a.g.turn);break;}
                if(stage==0){if(seed/2%2==0){check(a.run.recruit(),"first victory can recruit");a.run.lineup[2]=3;}else a.run.heal();}
                a.run.drawOffers();a.run.chooseTactic(seed%3);
            }
            if(successful){completed++;familyWins[family]++;if(!shot){a.screen=HexWarGame.FINISH;a.run.finished=true;a.run.inBattle=false;a.refresh();preview(a,"实际通关");shot=true;}}
        }
        System.out.println("Expedition simulations: runs=48 completed="+completed+" battles="+battles+" family_wins="+Arrays.toString(familyWins));
        for(int n:familyWins)check(n>0,"each route and medic family has a legal full run win");
    }
    static void idlePerformance() {
        HexWarGame a=fresh(new HexWarChecks.Context());ok(a);
        com.sun.management.ThreadMXBean meter=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().getId();
        for(int screen:new int[]{HexWarGame.REWARD,HexWarGame.ROUTE,HexWarGame.FORMATION,HexWarGame.CAMP,HexWarGame.EVENT,HexWarGame.JOURNAL,HexWarGame.FINISH,HexWarGame.PLAY}){
            a.screen=screen;a.g.phase=0;for(int i=0;i<60000;i++)a.frame(HexWarChecks.canvas,i);
            long before=meter.getThreadAllocatedBytes(thread);for(int i=0;i<20000;i++)a.frame(HexWarChecks.canvas,i+60000);long bytes=meter.getThreadAllocatedBytes(thread)-before;
            System.out.println("Expedition idle screen="+screen+" frames=20000 bytes="+bytes);check(bytes<=1024,"expedition idle screen zero allocation "+screen);
        }
    }
    static void run()throws Exception{mechanics();seedsAndSaves();flow();fullRuns();System.out.println("Expedition rules, seeded offers, controller flow and action restore checks passed");}
}
