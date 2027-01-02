package tv.wanban.apps.hexwar;

import android.graphics.Canvas;
import java.util.*;
import tv.wanban.sdk.*;

public final class HexWarChecks {
    static int checks,fullGames;
    static final Canvas canvas=new Canvas();
    static void require(boolean ok,String reason){checks++;if(!ok)throw new AssertionError(reason);}
    static class Context implements AppContext {
        final Map<String,String> saves=new HashMap<>();int best,sounds;
        public int designWidth(){return 1280;}public int designHeight(){return 720;}
        public java.io.InputStream openAsset(String name)throws java.io.IOException{throw new java.io.FileNotFoundException(name);}
        public String saveGet(String k){return saves.get(k);}public void savePut(String k,String v){saves.put(k,v);}public void saveRemove(String k){saves.remove(k);}
        public int bestScore(){return best;}public void submitScore(int s){best=Math.max(best,s);}public void playAudio(String name){sounds++;}
        public boolean canIUse(String name){return true;}
    }
    static HexWarEngine engine(int level){HexWarEngine g=new HexWarEngine();g.reset(level);return g;}
    static void integrity(HexWarEngine g){
        boolean[] cells=new boolean[72];
        for(int i=0;i<g.count;i++){HexWarEngine.Unit u=g.units[i];require(u.hp>=0&&u.hp<=u.maxHp,"hp bounds");if(u.alive){require(!cells[u.cell],"no overlapping units");cells[u.cell]=true;require(g.terrain[u.cell]!=2,"unit not on mountain");require(u.hp>0,"alive has hp");}}
    }
    static void geometry(){
        for(int c=0;c<72;c++)for(int d=0;d<6;d++){int n=HexWarEngine.neighbor(c,d);if(n<0)continue;require(HexWarEngine.distance(c,n)==1,"all graph edges have attack distance one");require(HexWarEngine.neighbor(n,(d+3)%6)==c,"neighbor symmetric");}
        Random random=new Random(31);
        for(int sample=0;sample<30;sample++){
            HexWarEngine g=engine(sample%6);for(int c=0;c<72;c++)g.terrain[c]=(byte)(random.nextInt(9)==0?2:random.nextBoolean()?1:0);
            for(int i=0;i<g.count;i++)g.terrain[g.units[i].cell]=0;
            for(int id=0;id<3;id++){
                int[] ref=new int[72];Arrays.fill(ref,10000);ref[g.units[id].cell]=0;
                // Independent Bellman-Ford over all pairs using cube distance, not the production adjacency table.
                for(int pass=0;pass<72;pass++){boolean changed=false;for(int x=0;x<72;x++)for(int y=0;y<72;y++){
                    if(HexWarEngine.distance(x,y)!=1||g.terrain[y]==2||(g.at(y)>=0&&g.at(y)!=id))continue;
                    int next=ref[x]+(g.terrain[y]==1?2:1);if(next<ref[y]){ref[y]=next;changed=true;}
                }if(!changed)break;}
                g.movement(id);for(int c=0;c<72;c++)require(g.costs[c]==ref[c],"weighted shortest path agrees with independent reference");
            }
        }
    }
    static void rules(){
        HexWarEngine g=engine(0);int start=g.units[0].cell,dest=HexWarEngine.cell(4,3);
        require(g.move(0,dest),"legal move");require(!g.move(0,HexWarEngine.cell(5,3)),"only one move");require(g.undo(0)&&g.units[0].cell==start,"undo before attack");
        int hp=g.units[4].hp;require(!g.attack(0,4)&&!g.units[0].acted&&g.units[4].hp==hp,"out of range is atomic");
        g.units[3].cell=HexWarEngine.cell(4,3);require(g.attack(0,3),"in range attack");hp=g.units[3].hp;
        require(!g.attack(0,3)&&g.units[3].hp==hp,"cannot repeat attack");require(!g.move(0,dest)&&!g.undo(0),"acted unit cannot move or undo");
        require(g.waitUnit(1)&&g.waitUnit(2)&&g.phase==1,"all acted starts enemy");
        for(int i=0;i<50&&g.phase==1;i++)g.stepEnemy();require(g.phase==0||g.phase>=2,"enemy bounded completion");
        g=engine(0);g.units[0].cell=HexWarEngine.cell(5,3);g.units[3].hp=1;g.units[4].alive=false;
        require(g.attack(0,3)&&g.phase==2,"last kill wins immediately");int score=g.score;g.stepEnemy();require(!g.attack(0,3)&&g.score==score,"terminal reward exactly once");
        g=engine(4);g.units[4].cell=HexWarEngine.cell(9,1);g.units[0].cell=HexWarEngine.cell(7,2);require(g.move(0,g.goalCell)&&g.phase==2,"capture by move wins");
        g=engine(3);g.phase=1;g.units[3].cell=HexWarEngine.cell(4,3);g.units[0].cell=HexWarEngine.cell(2,3);
        require(g.move(3,g.goalCell)&&g.phase==3,"enemy captures defense beacon");
        g=engine(3);g.turn=5;g.phase=1;for(int i=3;i<g.count;i++)g.units[i].acted=true;g.stepEnemy();require(g.phase==2,"survive fifth enemy turn wins");
        g=engine(4);g.turn=7;g.phase=1;for(int i=3;i<g.count;i++)g.units[i].acted=true;g.stepEnemy();require(g.phase==3,"capture deadline fails");
        g=engine(2);g.terrain[g.units[3].cell]=1;int ordinary=g.damage(1,3),magic=g.damage(2,3);
        require(ordinary==g.units[1].atk-g.units[3].def-2&&magic==g.units[2].atk-2,"cover applies, mage bypasses armor");
        // An enemy behind a wall must initially travel away from its target to get around it.
        g=engine(0);Arrays.fill(g.terrain,(byte)0);for(int i=1;i<g.count;i++)g.units[i].alive=false;
        g.units[0].cell=HexWarEngine.cell(1,2);g.units[3].alive=true;g.units[3].cell=HexWarEngine.cell(7,2);
        for(int r=0;r<5;r++)g.terrain[HexWarEngine.cell(5,r)]=2;
        g.phase=1;int initial=g.units[3].cell;for(int i=0;i<8&&g.phase<2;i++){if(g.phase==0)g.endTurn();for(int n=0;n<20&&g.phase==1;n++)g.stepEnemy();}
        require(g.units[3].cell!=initial&&g.units[0].hp<g.units[0].maxHp,"AI routes around wall and attacks");
    }
    static final int[] route=new int[72],prev=new int[72],toward=new int[72];
    static void playerTurn(HexWarEngine g,Random random){
        for(int id=0;id<3&&g.phase==0;id++){
            if(!g.canAct(id))continue;
            HexWarEngine.Unit u=g.units[id];g.movement(id);int[] moves=g.costs.clone();Arrays.fill(toward,10000);
            if(g.objective==2)g.paths(g.goalCell,id,toward,prev);
            else for(int t=3;t<g.count;t++)if(g.units[t].alive){g.paths(g.units[t].cell,id,route,prev);for(int c=0;c<72;c++)toward[c]=Math.min(toward[c],route[c]);}
            int bestCell=u.cell,bestValue=Integer.MIN_VALUE;
            for(int c=0;c<72;c++){
                if(moves[c]>u.mov||(c!=u.cell&&g.at(c)>=0))continue;
                int value=-Math.min(999,toward[c])*12+g.cover(c)*3-moves[c];
                for(int t=3;t<g.count;t++)if(g.canAttackFrom(id,t,c))value=Math.max(value,1000+Math.min(g.damage(id,t),g.units[t].hp)*20+(g.damage(id,t)>=g.units[t].hp?500:0)-g.units[t].hp+HexWarEngine.distance(c,g.units[t].cell)*(u.type==0?0:3)+g.cover(c)*4-moves[c]);
                if(g.objective==2&&c==g.goalCell)value=100000;
                if(g.objective==1&&id==0&&c==g.goalCell)value+=5000;
                if(random!=null)value+=random.nextInt(11);
                if(value>bestValue){bestValue=value;bestCell=c;}
            }
            if(bestCell!=u.cell)require(g.move(id,bestCell),"bot legal move");
            if(g.phase!=0)break;
            int target=-1,best=Integer.MIN_VALUE;
            for(int t=3;t<g.count;t++)if(g.canAttack(id,t)){int v=Math.min(g.damage(id,t),g.units[t].hp)*20+(g.damage(id,t)>=g.units[t].hp?500:0)-g.units[t].hp;if(v>best){best=v;target=t;}}
            if(target>=0)require(g.attack(id,target),"bot legal attack");else require(g.waitUnit(id),"bot legal wait");
        }
    }
    static void campaigns(){
        for(int level=0;level<6;level++){
            HexWarEngine g=engine(level);int steps=0;
            while(g.phase<2&&g.turn<35&&steps++<1000){if(g.phase==0)playerTurn(g,null);else g.stepEnemy();integrity(g);}
            System.out.println("campaign "+(level+1)+" phase="+g.phase+" turns="+g.turn+" survivors="+g.alive(0));
            require(g.phase==2,"campaign has a winning legal playthrough: "+level);fullGames++;
        }
        for(int seed=0;seed<36;seed++){
            HexWarEngine g=engine(seed%6);Random random=new Random(seed);
            for(int step=0;step<500&&g.phase<2;step++){if(g.phase==0)playerTurn(g,random);else g.stepEnemy();integrity(g);}
            require(g.phase>=2,"perturbed match terminates");fullGames++;
        }
    }
    static void key(HexWarGame a,String token){a.onKeyDown(token,0);a.onKeyUp(token,0);}
    static void ok(HexWarGame a){key(a,"confirm");}
    static void pointer(HexWarGame a,float x,float y){a.onInput(InputEvent.pointer("pointer.down",0,"touch",x,y,0));a.onInput(InputEvent.pointer("pointer.up",1,"touch",x,y,1));}
    static void frames(HexWarGame a,int count){for(int i=1;i<=count;i++)a.frame(canvas,i*50L);}
    static void shot(HexWarGame a,String name)throws Exception{Canvas c=new Canvas();a.frame(c,0);c.save(name);}
    static void inputAndPreviews()throws Exception{
        Context ctx=new Context();HexWarGame a=new HexWarGame(ctx);a.reset(0);shot(a,"远征小队-标题-v0.1.2-v1");
        require(!a.onKeyDown("cancel",0),"title returns control to host");a.homeIndex=2;ok(a);ok(a);require(a.screen==2,"title to brief");shot(a,"远征小队-战前简报-v0.1.2-v1");ok(a);require(a.screen==3,"brief to play");
        a.noticeClock=0;shot(a,"远征小队-宽屏战场-v0.1.2-v1");
        for(int c=0;c<72;c++){require(a.view.cx[c]-HexWarView.W*.5f>=48&&a.view.cx[c]+HexWarView.W*.5f<=1232,"board safe horizontal bounds");require(a.view.cy[c]-52>=86&&a.view.cy[c]+52<=602,"board separated from HUD");require(a.view.hitCell(a.view.cx[c],a.view.cy[c])==c,"pointer hits hex center");}
        ok(a);require(a.selected==0&&a.mode==1,"one confirm selects");shot(a,"远征小队-移动范围-v0.1.2-v1");
        int original=a.g.units[0].cell;key(a,"move.right");ok(a);require(a.g.units[0].cell==original+1&&a.mode==3,"second confirm moves directly");
        key(a,"move.up");require(a.commandIndex==0,"up navigates commands");key(a,"move.down");require(a.commandIndex==1,"down navigates commands");
        require(a.onKeyDown("cancel",0)&&a.g.units[0].cell==original&&a.mode==1,"cancel undoes move");require(a.onKeyDown("cancel",0)&&a.selected<0,"cancel deselects");require(!a.onKeyDown("cancel",0),"idle cancel yields host pause");
        ok(a);ok(a);key(a,"move.down"); // default WAIT -> UNDO/CANCEL
        key(a,"move.up");ok(a);require(a.g.units[0].acted&&a.selected<0,"wait ends action");
        a.focus=original;ok(a);require(a.selected<0,"acted unit cannot reselect");
        a.openBrief(0);ok(a);int archer=a.g.units[1].cell;pointer(a,a.view.cx[archer],a.view.cy[archer]);require(a.selected==1,"touch selects archer");
        int dest=HexWarEngine.cell(4,2);pointer(a,a.view.cx[dest],a.view.cy[dest]);require(a.g.units[1].cell==dest&&a.mode==2,"touch move selects legal target");a.view.animate(.5f);shot(a,"远征小队-攻击预览-v0.1.2-v1");
        int target=a.targets[a.targetIndex],hp=a.g.units[target].hp;ok(a);require(a.g.units[target].hp<hp&&a.g.units[1].acted,"confirm attacks once");
        frames(a,6);shot(a,"远征小队-攻击反馈-v0.1.2-v1");
        a.openBrief(0);ok(a);int before=a.focus;
        a.onInput(InputEvent.pointer("pointer.down",0,"touch",a.view.cx[before],a.view.cy[before],0));a.releaseInputs();a.onInput(InputEvent.pointer("pointer.up",1,"touch",a.view.cx[before],a.view.cy[before],1));require(a.selected<0,"release cancels tap");
        a.onInput(InputEvent.pointer("pointer.down",0,"touch",a.view.cx[before],a.view.cy[before],0));a.onInput(InputEvent.pointer("pointer.move",2,"touch",a.view.cx[before]+30,a.view.cy[before],1));a.onInput(InputEvent.pointer("pointer.up",1,"touch",a.view.cx[before],a.view.cy[before],2));require(a.selected<0,"drag is not tap");
        a.onInput(InputEvent.pointer("pointer.down",0,"touch",Float.NaN,20,0));require(a.selected<0,"nonfinite pointer ignored");
        key(a,"menu");shot(a,"远征小队-战术菜单-v0.1.2-v1");key(a,"move.down");require(a.overlayIndex==1,"vertical menu uses down");key(a,"cancel");
        a.returnScreen=3;a.screen=5;shot(a,"远征小队-战术手册-v0.1.2-v1");ok(a);
        // Follow a complete legal engine playthrough, then let the production controller record the result.
        while(a.g.phase<2){if(a.g.phase==0)playerTurn(a.g,null);else a.g.stepEnemy();}
        a.onKeyDown("confirm",0);frames(a,20);require(a.screen==4&&a.unlocked==2,"result unlocks next level");shot(a,"远征小队-胜利结算-v0.1.2-v1");
        require(ctx.saves.containsKey("campaign.completed.v1")&&ctx.best>0,"completion persisted");ok(a);require(a.screen==2&&a.g.level==1,"result advances next level");
        a.reset(0);require(a.unlocked==2&&a.cardIndex==1,"campaign resumes unlocked progress");a.screen=1;shot(a,"远征小队-关卡选择-v0.1.2-v1");
        a.openBrief(3);ok(a);a.noticeClock=0;shot(a,"远征小队-守台战场-v0.1.2-v1");a.openBrief(4);ok(a);a.noticeClock=0;shot(a,"远征小队-占点战场-v0.1.2-v1");
        require(ctx.sounds>0,"audio events emitted");
        MyGameApp app=new MyGameApp(ctx);app.start(0);app.onInput(InputEvent.key("confirm",0,"remote",0));app.pause(1);app.releaseInputs();app.resume(100000);app.draw(canvas,100001);app.stop();
        Context corrupt=new Context();corrupt.saves.put("campaign.unlocked.v1","bad");corrupt.saves.put("campaign.last.v1","9999");HexWarGame b=new HexWarGame(corrupt);b.reset(0);require(b.unlocked==1&&b.cardIndex==0,"invalid save safely clamps");
    }
    public static void main(String[] args)throws Exception{
        if(args.length>0&&args[0].equals("--perf")){
            HexWarGame a=new HexWarGame(new Context());a.reset(0);a.homeIndex=2;ok(a);ok(a);ok(a);
            for(int i=0;i<12000;i++)a.frame(canvas,i);
            com.sun.management.ThreadMXBean meter=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();
            long thread=Thread.currentThread().getId(),before=meter.getThreadAllocatedBytes(thread),start=System.nanoTime();
            for(int i=0;i<20000;i++)a.frame(canvas,i+12000);
            long elapsed=System.nanoTime()-start,allocated=meter.getThreadAllocatedBytes(thread)-before;
            require(allocated<=1024,"steady draw must not allocate objects");
            HexWarExpeditionChecks.idlePerformance();
            System.out.println("{\"idle_frames\":20000,\"idle_allocated_bytes\":"+allocated+",\"noop_canvas_avg_ns\":"+(elapsed/20000)+"}");return;
        }
        geometry();rules();campaigns();inputAndPreviews();HexWarExpeditionChecks.run();require(Canvas.overflows==0,"no text outside design viewport");
        System.out.println("{\"checks\":"+checks+",\"completed_matches\":"+fullGames+",\"campaign_wins\":6,\"viewport_text_overflows\":"+Canvas.overflows+"}");
    }
}
