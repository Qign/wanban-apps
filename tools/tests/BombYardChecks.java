package tv.wanban.apps.bombyard;

import android.graphics.Canvas;
import java.io.*;
import java.util.*;
import tv.wanban.sdk.*;

public final class BombYardChecks {
    static int assertions;static long now;static final Canvas canvas=new Canvas();
    static void check(boolean value,String why){assertions++;if(!value)throw new AssertionError(why);}
    static final class Host implements AppContext,AppPlayers {
        final Map<String,String> save=new HashMap<String,String>();final int[] devices={11,22},slots={0,0};boolean live2=true,failBind,available=true;int best,saves;AppCallback<String> menu;
        public int designWidth(){return 1280;}public int designHeight(){return 720;}
        public InputStream openAsset(String name)throws IOException{InputStream in=getClass().getResourceAsStream("/assets/"+name);if(in==null)throw new FileNotFoundException(name);return in;}
        public String saveGet(String key){return save.get(key);}public void savePut(String key,String value){save.put(key,value);saves++;}public void saveRemove(String key){save.remove(key);}
        public int bestScore(){return best;}public void submitScore(int n){best=Math.max(best,n);}public void playAudio(String name){}
        public boolean canIUse(String cap){return !cap.equals("audio")&&(!cap.equals("players")||available);}public AppPlayers players(){return available?this:null;}
        public void setPauseActions(PauseAction[] a,int cols,AppCallback<String> cb){menu=cb;}
        public boolean bind(int p,int id){if(failBind||p<1||p>2||id!=11&&id!=22||id==22&&!live2)return false;int j=id==11?0:1;for(int k=0;k<2;k++)if(k!=j&&slots[k]==p)return false;slots[j]=p;return true;}
        public void unbind(int p){for(int i=0;i<2;i++)if(slots[i]==p)slots[i]=0;}public int playerFor(int id){return id==11?slots[0]:id==22?slots[1]:0;}
        public AppController[] controllers(){return live2?new AppController[]{new AppController(11,"遥控器","remote",slots[0]),new AppController(22,"手柄","gamepad",slots[1])}:new AppController[]{new AppController(11,"遥控器","remote",slots[0])};}
    }
    static void step(YardGame g,int ms){for(int i=0;i<ms;i+=50)g.step(Math.min(50,ms-i));}
    static void blank(YardGame g,int count){g.begin(0,count);for(int i=0;i<YardGame.N;i++)if(g.tiles[i]!=YardGame.WALL)g.tiles[i]=YardGame.FLOOR;for(YardGame.Enemy en:g.enemies)en.live=false;g.totalEnemies=0;g.kills=0;Arrays.fill(g.hidden,0);g.revision++;}
    static void put(YardGame g,int p,int x,int y){g.players[p].x=g.players[p].fromX=x;g.players[p].y=g.players[p].fromY=y;g.players[p].nextMove=0;}
    static void bomb(YardGame g,int p,int x,int y,int range){put(g,p,x,y);g.players[p].capacity=3;g.players[p].range=range;check(g.place(p),"place bomb");}
    static void rules(){
        YardGame g=new YardGame();for(int n=0;n<2;n++)for(int level=0;level<5;level++){g.begin(level,n+1);check(g.allReachable(),"all stages topologically reachable");check(g.totalEnemies==3+level+n*2,"enemy scaling");check(g.tiles[g.keyCell]==YardGame.CRATE&&g.hidden[g.keyCell]==1,"guaranteed key");check(g.tiles[YardGame.cell(17,7)]==0,"clear exit");check(g.walkable(2,1)&&g.walkable(1,2),"safe starting retreat");}
        blank(g,1);bomb(g,0,3,3,4);check(!g.place(0),"no bomb stacking");check(g.move(0,0),"can leave own bomb");step(g,150);check(!g.move(0,1),"cannot reenter bomb");put(g,0,1,1);g.tiles[YardGame.cell(5,3)]=YardGame.CRATE;g.hidden[YardGame.cell(5,3)]=1;g.tiles[YardGame.cell(3,1)]=YardGame.HEDGE;g.preview();check(g.warnings[YardGame.cell(5,3)]!=0&&g.warnings[YardGame.cell(6,3)]==0,"preview stops at box");
        step(g,2400);check(g.tiles[YardGame.cell(5,3)]==0&&g.drops[YardGame.cell(5,3)]==1,"crate reveals key");check(g.fireUntil[YardGame.cell(6,3)]==0,"fire stops at box");check(g.fireUntil[YardGame.cell(3,1)]==0,"hedge blocks");step(g,1000);put(g,0,5,3);g.step(1);check(g.key,"key collectible");
        blank(g,1);bomb(g,0,3,3,3);step(g,800);bomb(g,0,5,3,3);put(g,0,1,1);step(g,1600);check(!g.bombs[0].live&&!g.bombs[1].live&&g.chainCount==2,"early chain");check(g.players[0].activeBombs==0,"chain releases capacity");
        blank(g,1);bomb(g,0,3,3,4);bomb(g,0,7,3,4);g.tiles[YardGame.cell(5,3)]=YardGame.CRATE;put(g,0,1,1);step(g,2400);check(g.fireUntil[YardGame.cell(6,3)]>0,"right bomb flame exists");check(g.chainCount==2,"simultaneous bombs processed once");
        blank(g,2);bomb(g,0,3,3,2);put(g,0,1,1);put(g,1,4,3);step(g,2400);check(g.players[1].hp==3&&g.players[1].stun>g.clock,"friendly fire stuns only");step(g,1300);check(g.players[1].stun<=g.clock,"friendly stun auto recovers");
        blank(g,1);bomb(g,0,3,3,2);step(g,2400);check(g.players[0].hp==2,"own bomb hurts once");step(g,600);check(g.players[0].hp==2,"invulnerability prevents repeat damage");
        blank(g,2);put(g,0,3,3);put(g,1,4,3);g.players[1].hp=0;step(g,1250);check(g.players[1].hp==1&&g.rescues==1,"proximity rescue");g.players[1].hp=0;step(g,1250);check(g.players[1].hp==1&&g.rescues==0,"second rescue");g.players[1].hp=0;step(g,50);check(g.state==YardGame.LOST,"exhausted rescues end stage");
        blank(g,2);g.players[0].hp=g.players[1].hp=0;g.step(50);check(g.state==YardGame.LOST,"both down fails");
        blank(g,2);g.key=true;put(g,0,17,7);put(g,1,1,1);g.checkExit();check(g.state==0,"both must gather");put(g,1,16,7);g.checkExit();check(g.state==YardGame.CLEAR,"adjacent gathering wins");
        blank(g,1);g.drops[YardGame.cell(1,1)]=2;g.step(1);check(g.players[0].capacity==2,"capacity pickup");g.drops[YardGame.cell(1,1)]=3;g.step(1);check(g.players[0].range==3,"range pickup");g.players[0].hp=2;g.drops[YardGame.cell(1,1)]=4;g.step(1);check(g.players[0].hp==3,"health pickup");
        blank(g,1);bomb(g,0,3,3,3);YardGame.Enemy enemy=g.enemies[0];enemy.live=true;enemy.x=4;enemy.y=3;enemy.nextMove=100000;g.totalEnemies=1;put(g,0,1,1);step(g,2400);check(g.kills==1&&!enemy.live,"blast kills enemy");
    }
    static void regressions(){
        Host h=new Host();BombYardApp app=new BombYardApp(h);app.start(now);
        key(app,h,11,"move.down");key(app,h,11,"confirm");key(app,h,22,"confirm");
        check(!app.onKeyDown("confirm",now),"legacy cannot bypass coop binding");
        check(!app.onInput(InputEvent.pointer("pointer.down",0,"touch",1080,690,now)),"coop ignores direct touch gameplay");
        app.stop();
        YardGame g=new YardGame();
        for(int count=1;count<=2;count++)for(int level=0;level<5;level++){
            g.begin(level,count);check(g.place(0),"opening bomb");
            for(int i=0;i<3;i++){check(g.move(0,3),"opening retreat down left path");step(g,150);}
            step(g,2700);check(g.players[0].hp==3,"opening safe outside blast");
        }
        for(int order=0;order<2;order++){
            blank(g,1);g.tiles[YardGame.cell(5,3)]=YardGame.CRATE;
            if(order==0){bomb(g,0,5,1,2);bomb(g,0,3,3,4);}else{bomb(g,0,3,3,4);bomb(g,0,5,1,2);}
            put(g,0,1,7);step(g,2400);
            check(g.tiles[YardGame.cell(5,3)]==0,"simultaneous wave destroys blocker");
            check(g.fireUntil[YardGame.cell(6,3)]==0&&g.fireUntil[YardGame.cell(5,4)]==0,"destroyed blocker still stops whole wave in either order");
        }
    }
    static void frame(BombYardApp a,int ms){now+=ms;a.draw(canvas,now);}
    static void key(BombYardApp a,Host h,int id,String action){a.onInput(new InputEvent(action,InputEvent.DOWN,"gamepad",0,0,0,now,id,h.playerFor(id)));a.onInput(new InputEvent(action,InputEvent.UP,"gamepad",0,0,0,now,id,h.playerFor(id)));}
    static void tap(BombYardApp a,float x,float y){a.onInput(InputEvent.pointer("pointer.down",0,"touch",x,y,now));a.onInput(InputEvent.pointer("pointer.up",1,"touch",x,y,now));}
    static void shot(BombYardApp a,String name)throws Exception{a.draw(canvas,now);canvas.save(name);}
    static void app()throws Exception{Host h=new Host();BombYardApp a=new BombYardApp(h);a.start(now);check(a.art.assetsOk,"all FigCraft sprites decoded");shot(a,"01-首页");key(a,h,11,"confirm");check(a.screen==2&&a.mode==1,"single start");shot(a,"02-单人开局");
        key(a,h,11,"confirm");frame(a,16);check(a.game.players[0].activeBombs==1,"confirm places");key(a,h,11,"move.right");frame(a,140);key(a,h,11,"move.down");frame(a,140);shot(a,"03-单人预警");
        long clock=a.game.clock;a.pause(now);now+=10000;a.draw(canvas,now);check(a.game.clock==clock,"pause freezes even if drawn");a.resume(now);frame(a,16);check(a.game.clock==clock+16,"resume no clock jump");
        a.releaseInputs();int x=a.game.players[0].x;frame(a,50);check(a.game.players[0].x==x,"release clears movement");check(!a.onKeyDown("cancel",now)&&!a.onKeyDown("menu",now),"host owns return");
        a.home();key(a,h,11,"move.down");key(a,h,11,"confirm");check(a.screen==1&&a.device[0]==11,"coop first bind");shot(a,"04-双人加入");key(a,h,11,"confirm");check(a.screen==1,"same device cannot fill P2");key(a,h,22,"confirm");check(a.screen==2&&a.mode==2&&h.slots[0]==1&&h.slots[1]==2,"two devices join");
        key(a,h,22,"move.right");frame(a,16);check(a.game.players[1].x==2&&a.game.players[0].x==1,"P2 cannot move P1");
        a.onInput(new InputEvent("move.right",0,"gamepad",0,0,0,now,33,1));frame(a,16);check(a.game.players[0].x==1,"forged slot ignored");
        key(a,h,11,"confirm");key(a,h,22,"confirm");frame(a,16);check(a.game.players[0].activeBombs==1&&a.game.players[1].activeBombs==1,"independent bombs");shot(a,"05-双人合作");
        h.live2=false;long before=a.game.clock;frame(a,800);check(a.screen==1&&a.rejoining,"disconnect freezes into rejoin");long frozen=a.game.clock;frame(a,1000);check(a.game.clock==frozen,"no ticking while absent");shot(a,"06-断连等待");h.live2=true;key(a,h,22,"confirm");check(a.screen==2&&!a.rejoining,"rejoin preserves state");check(a.game.clock==frozen,"no restart on rejoin");
        blank(a.game,2);a.game.level=2;put(a.game,0,12,3);put(a.game,1,13,3);a.game.players[1].stun=a.game.clock+1000;a.game.key=true;a.game.totalEnemies=1;a.game.kills=0;YardGame.Enemy en=a.game.enemies[0];en.live=true;en.x=15;en.y=5;en.nextMove=99999;
        bomb(a.game,0,9,5,3);bomb(a.game,0,11,5,3);put(a.game,0,12,3);step(a.game,2400);a.art.revision=-1;shot(a,"07-连锁爆炸");
        blank(a.game,2);put(a.game,0,9,3);put(a.game,1,10,3);a.game.players[1].hp=0;step(a.game,600);a.art.revision=-1;shot(a,"08-靠近救援");
        a.home();tap(a,280,350);frame(a,16);check(a.screen==2&&a.mode==1,"pointer solo start");tap(a,190,690);frame(a,140);check(a.game.players[0].x==2,"touch direction");
        a.onInput(InputEvent.pointer("pointer.down",0,"touch",1080,690,now));a.releaseInputs();a.onInput(InputEvent.pointer("pointer.up",1,"touch",1080,690,now));frame(a,16);check(a.game.players[0].activeBombs==0,"cancelled pointer cannot bomb");
        a.onInput(InputEvent.pointer("pointer.down",0,"touch",1080,690,now));a.onInput(InputEvent.pointer("pointer.move",2,"touch",900,690,now));a.onInput(InputEvent.pointer("pointer.up",1,"touch",1080,690,now));frame(a,16);check(a.game.players[0].activeBombs==0,"dragging out cancels click");tap(a,1080,690);frame(a,16);check(a.game.players[0].activeBombs==1,"touch bomb");shot(a,"09-触控操作");
        blank(a.game,1);a.game.key=true;put(a.game,0,17,7);frame(a,16);check(a.screen==3&&h.save.containsKey("unlocked.solo.v1"),"clear saves unlock");int writes=h.saves;frame(a,50);check(h.saves==writes,"no duplicate result saves");shot(a,"10-过关");key(a,h,11,"confirm");check(a.selectedLevel==1&&a.screen==2,"next stage");check(a.art.status1.length()>0,"HUD");
        blank(a.game,1);a.game.players[0].hp=0;frame(a,16);shot(a,"11-失败重试");key(a,h,11,"confirm");check(a.screen==2&&a.selectedLevel==1,"retry same stage");
        a.stop();a.start(now);check(a.unlocked[0]==1&&a.unlocked[1]==0&&a.screen==0,"mode-separated persistent progress");a.stop();
        Host old=new Host();old.available=false;BombYardApp fallback=new BombYardApp(old);fallback.start(now);key(fallback,old,11,"confirm");check(fallback.mode==1&&fallback.screen==2,"single without players capability");fallback.home();key(fallback,old,11,"move.down");key(fallback,old,11,"confirm");check(fallback.screen==1,"unsupported coop is explicit");tap(fallback,600,525);check(fallback.screen==0,"join can escape to home");fallback.stop();
        Host fail=new Host();fail.failBind=true;BombYardApp failed=new BombYardApp(fail);failed.start(now);key(failed,fail,11,"move.down");key(failed,fail,11,"confirm");check(failed.device[0]==Integer.MIN_VALUE,"failed bind not treated ready");failed.stop();
        check(Canvas.overflows==0,"no text runs outside 1280x720");
    }
    static void stability(){Random random=new Random(44);YardGame g=new YardGame();int maxBombs=0;for(int run=0;run<60;run++){g.begin(run%5,1+run%2);for(int t=0;t<3600;t++){for(int p=0;p<g.playerCount;p++){if(random.nextInt(9)==0)g.place(p);if(random.nextBoolean())g.move(p,random.nextInt(4));}g.step(50);for(int p=0;p<g.playerCount;p++){check(g.players[p].hp>=0&&g.players[p].hp<=3,"health bounds");check(g.players[p].activeBombs>=0&&g.players[p].activeBombs<=3,"bomb bounds");check(YardGame.inside(g.players[p].x,g.players[p].y),"position bounds");}check(g.kills<=g.totalEnemies,"kill bounds");}}}
    public static void main(String[] args)throws Exception{rules();regressions();app();stability();System.out.println("PASS "+assertions+" assertions; five stages, single/co-op, real assets, opening retreat, order-independent wave blockers, friendly fire/rescue, pause, disconnect/rejoin, pointer, saves, bounded random simulations.");}
}
