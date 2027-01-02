package tv.wanban.apps.doudizhu;

import android.graphics.Canvas;
import java.io.*;
import java.util.*;
import java.util.concurrent.Callable;
import tv.wanban.sdk.*;

public final class DouDizhuChecks {
    static int checks,fullGames,comparisonGames,standardWins;
    static long now=1000,totalDecisionNs,maxDecisionNs;static int decisions;
    static final Canvas canvas=new Canvas();
    static void require(boolean ok,String msg){checks++;if(!ok)throw new AssertionError(msg);}
    static int[] ranks(int... values){int[] c=new int[15];for(int v:values)c[v]++;return c;}
    static Rules.Move move(int type,int... rs){Rules.Move m=Rules.identify(ranks(rs),null);require(m!=null&&m.type==type,"identify type "+type+" "+Arrays.toString(rs));return m;}
    static void rules(){
        move(Rules.SINGLE,14);move(Rules.PAIR,12,12);move(Rules.TRIPLE,0,0,0);
        move(Rules.TRIPLE_SINGLE,0,0,0,1);move(Rules.TRIPLE_PAIR,0,0,0,2,2);
        move(Rules.STRAIGHT,0,1,2,3,4);move(Rules.STRAIGHT,7,8,9,10,11);
        move(Rules.PAIR_RUN,0,0,1,1,2,2);move(Rules.PLANE,0,0,0,1,1,1);
        move(Rules.PLANE_SINGLE,0,0,0,1,1,1,3,4);move(Rules.PLANE_PAIR,0,0,0,1,1,1,3,3,4,4);
        move(Rules.FOUR_SINGLE,0,0,0,0,1,1);move(Rules.FOUR_PAIR,0,0,0,0,1,1,2,2);
        move(Rules.BOMB,0,0,0,0);move(Rules.ROCKET,13,14);
        int[][] invalid={ranks(0,1,2,3),ranks(8,9,10,11,12),ranks(0,0,1,1),ranks(12,12,12,13,13,13),
                ranks(0,0,0,1,1,1,3,3),ranks(0,0,0,1,1,1,13,14),ranks(0,0,0,0,13,14)};
        for(int[] c:invalid)require(Rules.identify(c,null)==null,"invalid attachment or run");
        Rules.Move pair=move(Rules.PAIR,4,4),highPair=move(Rules.PAIR,5,5),single=move(Rules.SINGLE,14),bomb=move(Rules.BOMB,0,0,0,0),rocket=move(Rules.ROCKET,13,14);
        require(Rules.beats(highPair,pair)&&!Rules.beats(pair,highPair),"pair ordering");
        require(!Rules.beats(single,pair)&&Rules.beats(bomb,pair)&&Rules.beats(rocket,bomb)&&!Rules.beats(bomb,rocket),"shape and bomb");
        Random random=new Random(41);
        for(int sample=0;sample<18;sample++){
            List<Integer> deck=new ArrayList<Integer>();for(int i=0;i<54;i++)deck.add(i);Collections.shuffle(deck,random);
            int[] ids=new int[10];long hand=0;for(int i=0;i<10;i++){ids[i]=deck.get(i);hand|=1L<<ids[i];}
            int[] c=Rules.counts(hand);List<Rules.Move> generated=Rules.generate(c,null);Set<String> signatures=new HashSet<String>();
            for(Rules.Move m:generated){require(m.fits(c)&&Rules.identify(m.counts(),null)!=null,"generated legal");signatures.add(Arrays.toString(m.counts()));}
            for(int subset=1;subset<(1<<10);subset++){long mask=0;for(int i=0;i<10;i++)if((subset&(1<<i))!=0)mask|=1L<<ids[i];
                int[] part=Rules.counts(mask);require((Rules.identify(part,null)!=null)==signatures.contains(Arrays.toString(part)),"complete candidate enumeration");}
            for(Rules.Move target:new Rules.Move[]{pair,bomb,rocket})for(Rules.Move m:Rules.generate(c,target))require(Rules.beats(m,target),"filtered response");
        }
        for(int[] c:new int[][]{ranks(0,0,0,1,1,1,2,2,2,4,5,6,7,8,9,10,11),
                ranks(0,0,0,0,1,1,1,2,2,2,3,3,4,4,5,5,6,6,13,14)})
            for(Rules.Move m:Rules.generate(c,null))require(m.fits(c)&&Rules.identify(m.counts(),null)!=null,"rich candidate recognized");
    }
    static Game playing(long seed,int first){Game g=new Game(new Random(seed),first);require(g.bid(first,3,new Random(1)),"choose landlord");return g;}
    static void integrity(Game g){
        long seen=g.played;for(long h:g.hands){require((seen&h)==0,"disjoint cards");seen|=h;}
        require(g.phase==Game.BIDDING?(seen|g.bottom)==Game.DECK:seen==Game.DECK,"card conservation");
        Game copy=Game.decode(g.encode());require(copy!=null&&copy.encode().equals(g.encode()),"state round trip");
    }
    static StandardAi.Decision decide(Game g){
        long begin=System.nanoTime();StandardAi.Decision d=StandardAi.decide(g.observe(g.seat));long elapsed=System.nanoTime()-begin;
        totalDecisionNs+=elapsed;maxDecisionNs=Math.max(maxDecisionNs,elapsed);decisions++;return d;
    }
    static void act(Game g,StandardAi.Decision d,Random random){
        int who=g.seat;require(g.phase==Game.BIDDING?g.bid(who,d.bid,random):d.move==null?g.pass(who):g.play(who,g.maskFor(who,d.move)),"legal strategy transition");
    }
    static void model(){
        Game g=new Game(new Random(12),0);require(!g.bid(1,1,new Random()),"out of turn bid");
        require(g.bid(0,1,new Random())&&!g.bid(1,1,new Random())&&g.bid(1,2,new Random())&&g.bid(2,0,new Random()),"strict higher bids");
        require(g.landlord==1&&Long.bitCount(g.hands[1])==20,"highest bid bottom");
        g=new Game(new Random(1),0);Random random=new Random(5);for(int i=0;i<3;i++)require(g.bid(i,0,random),"all pass bids");
        require(g.phase==Game.BIDDING&&g.firstBid==1&&g.bidCount==0,"all pass redeal");integrity(g);
        g=playing(6,0);require(!g.pass(0),"cannot pass lead");long card=Long.lowestOneBit(g.hands[0]);
        require(g.play(0,card)&&g.pass(1)&&g.pass(2)&&g.seat==0&&g.trick==null,"two passes return lead");integrity(g);
        require(!g.play(0,1L<<60)&&!g.play(1,g.hands[1]),"invalid physical cards atomic");
        require(Game.decode("broken")==null&&Game.decode(null)==null,"corrupt saves");
        Game spring=fixture(0,physical(0),physical(1),physical(2));require(spring.play(0,spring.hands[0])&&spring.spring&&spring.delta(0)==12,"landlord spring scoring");
        Game reverse=fixture(1,physical(0),physical(1),physical(2));reverse.turns[1]=1;require(reverse.play(0,reverse.hands[0])&&reverse.spring&&reverse.delta(0)==6,"reverse spring scoring");
        for(int seed=0;seed<30;seed++){
            g=new Game(new Random(800+seed),seed%3);random=new Random(1200+seed);int steps=0;
            while(g.phase!=Game.FINISHED&&steps++<350){act(g,decide(g),random);integrity(g);}
            require(g.phase==Game.FINISHED,"AI games terminate");require(g.delta(0)+g.delta(1)+g.delta(2)==0,"zero sum score");fullGames++;
        }
        for(int seed=0;seed<12;seed++)for(int smart=0;smart<3;smart++){
            g=new Game(new Random(9100+seed),seed%3);random=new Random(33+seed);int steps=0;
            while(g.phase!=Game.FINISHED&&steps++<350){
                if(g.seat==smart)act(g,decide(g),random);else if(g.phase==Game.BIDDING){g.bid(g.seat,g.highBid==0?1:0,random);}
                else{List<Rules.Move> ms=Rules.generate(Rules.counts(g.hands[g.seat]),g.trick);Rules.Move chosen=null;
                    for(Rules.Move m:ms)if(chosen==null||(g.trick==null?m.size>chosen.size:m.type<chosen.type||m.type==chosen.type&&m.high<chosen.high))chosen=m;
                    require(chosen==null?g.pass(g.seat):g.play(g.seat,g.maskFor(g.seat,chosen)),"baseline legal");}
            }require(g.phase==Game.FINISHED,"comparison termination");
            if((g.winner==g.landlord)==(smart==g.landlord))standardWins++;comparisonGames++;
        }
    }
    static Game fixture(int landlord,long self,long other1,long other2){
        Game g=playing(3,landlord);g.hands[0]=self;g.hands[1]=other1;g.hands[2]=other2;g.played=Game.DECK&~(self|other1|other2);
        g.seat=0;g.trick=null;g.lastSeat=-1;return g;
    }
    static long physical(int... rs){int[] c=new int[15];long mask=0;for(int r:rs){int id=r<13?r*4+c[r]++:r+39;mask|=1L<<id;}return mask;}
    static void tactics(){
        Game g=fixture(0,physical(0,1,2,3,4),physical(5),physical(6));
        require(StandardAi.decide(g.observe(0)).move.size==5,"take direct win");
        g=fixture(1,physical(0,0,3,5,8),physical(4,6,7),physical(2));
        g.trick=move(Rules.SINGLE,1);g.lastSeat=2;
        require(StandardAi.decide(g.observe(0)).move==null,"let close teammate finish");
        g=fixture(1,physical(4,4,4,4,0,2),physical(11),physical(7,8,9));
        g.trick=move(Rules.SINGLE,13);g.lastSeat=1;
        Rules.Move block=StandardAi.decide(g.observe(0)).move;require(block!=null&&block.type==Rules.BOMB,"bomb emergency interception");
        for(int seed=0;seed<30;seed++){
            g=playing(seed+200,seed%3);g.seat=0;Game.Observation before=g.observe(0);
            StandardAi.Decision a=StandardAi.decide(before);
            long union=g.hands[1]|g.hands[2];List<Integer> ids=new ArrayList<Integer>();for(int i=0;i<54;i++)if((union&(1L<<i))!=0)ids.add(i);
            Collections.shuffle(ids,new Random(seed));int count=Long.bitCount(g.hands[1]);g.hands[1]=g.hands[2]=0;
            for(int i=0;i<ids.size();i++)g.hands[i<count?1:2]|=1L<<ids.get(i);
            StandardAi.Decision b=StandardAi.decide(g.observe(0));
            require(signature(a).equals(signature(b)),"hidden distribution cannot affect policy");
        }
    }
    static String signature(StandardAi.Decision d){return d.bid+":"+(d.move==null?"pass":d.move.type+":"+Arrays.toString(d.move.counts()));}
    static class Context implements AppContext {
        final Map<String,String> saves=new HashMap<String,String>();final List<Runnable> queued=new ArrayList<Runnable>();PauseAction[] actions;boolean tasks=true,audio,audioThrows;
        final List<String> played=new ArrayList<String>();
        public int designWidth(){return 1280;}public int designHeight(){return 720;}public InputStream openAsset(String n)throws IOException{throw new FileNotFoundException(n);}
        public String saveGet(String k){return saves.get(k);}public void savePut(String k,String v){saves.put(k,v);}public void saveRemove(String k){saves.remove(k);}
        public int bestScore(){return 0;}public void submitScore(int n){}public void playAudio(String n){if(audioThrows)throw new IllegalStateException("unavailable");played.add(n);}
        public boolean canIUse(String c){return c.equals("audio")?audio:c.equals("tasks")?tasks:c.equals("save")||c.equals("pause.menu")||c.equals("ui");}
        public void setPauseActions(PauseAction[] a,int n,AppCallback<String> cb){actions=a;}
        public AppJobs jobs(){return !tasks?null:new AppJobs(){
            public <T> AppTask run(final Callable<T> work,final AppCallback<T> cb){queued.add(()->{try{cb.onResult(work.call(),null);}catch(Exception ex){throw new RuntimeException(ex);}});return AppTask.NONE;}
            public AppTask after(long n,AppCallback<Long> cb){return AppTask.NONE;}public AppTask repeat(long a,long b,AppCallback<Long> cb){return AppTask.NONE;}
        };}
        void drain(){List<Runnable> list=new ArrayList<Runnable>(queued);queued.clear();for(Runnable r:list)r.run();}
    }
    static void pointer(DouDizhuApp app,String a,float x,float y){app.onInput(InputEvent.pointer(a,a.equals("pointer.down")?InputEvent.DOWN:a.equals("pointer.up")?InputEvent.UP:InputEvent.AXIS,"touch",x,y,now));}
    static void frame(DouDizhuApp app){now+=700;app.draw(canvas,now);}
    static void shot(DouDizhuApp a,String name)throws Exception{a.draw(canvas,now);canvas.save(name);}
    static void application()throws Exception{
        Context ctx=new Context();DouDizhuApp a=new DouDizhuApp(ctx);a.start(now);require(ctx.actions.length==2,"host pause custom actions");shot(a,"斗地主-首页-v"+System.getProperty("app.version","0.1.1")+"");
        a.onKeyDown("confirm",now);require(a.game!=null,"start via remote");shot(a,"斗地主-叫分-v"+System.getProperty("app.version","0.1.1")+"");
        a.setGame(new Game(new Random(881),0));a.onKeyDown("move.down",now);require(a.inButtons,"bidding stays on action bar");
        a.onKeyDown("move.right",now);a.onKeyDown("move.right",now);a.onKeyDown("move.right",now);a.onKeyDown("confirm",now);
        require(a.game.phase==Game.PLAYING&&a.game.seat==0&&!a.inButtons,"after winning bid focus moves to hand");
        a.setGame(playing(880,0));require(!a.inButtons,"human play starts on hand");float start=TableRenderer.handStart(a.cardCount),step=TableRenderer.handStep(a.cardCount);
        pointer(a,"pointer.down",start+9,550);pointer(a,"pointer.move",start+step*4+9,550);
        require(Long.bitCount(a.selection)==5,"slide range");
        pointer(a,"pointer.move",start+step*2+9,550);require(Long.bitCount(a.selection)==3,"reverse shrinks range");
        a.releaseInputs();require(a.selection==0,"cancel restores original");
        pointer(a,"pointer.down",start+9,550);pointer(a,"pointer.up",start+9,550);require(Long.bitCount(a.selection)==1,"tap toggles");
        pointer(a,"pointer.down",start+step*2+9,550);pointer(a,"pointer.move",start+step*4+9,550);a.pause(now);require(Long.bitCount(a.selection)==1,"pause cancels preview");a.resume(now);
        a.inButtons=false;a.onKeyDown("move.right",now);a.onKeyDown("confirm",now);require(Long.bitCount(a.selection)==2,"remote after touch");
        int focus=a.cardFocus;long selected=a.selection;
        a.onKeyDown("move.up",now);require(a.inButtons,"up reaches action bar above hand");
        a.onKeyDown("move.up",now);require(a.inButtons,"up at action bar stays there");
        a.onKeyDown("move.right",now);require(a.buttonFocus==1,"left right navigate action bar");
        a.onKeyDown("move.down",now);require(!a.inButtons&&a.cardFocus==focus&&a.selection==selected,"down returns to same hand selection");
        a.onKeyDown("move.down",now);require(!a.inButtons,"down at hand stays there");
        a.onKeyDown("move.up",now);require(a.inButtons,"return to action bar");
        a.activate(3);a.activate(1);require(a.thinking,"hint is asynchronous");ctx.drain();frame(a);require(a.selection!=0&&a.selectedMove!=null,"hint valid selection");shot(a,"斗地主-选牌与提示-v"+System.getProperty("app.version","0.1.1")+"");
        DouDizhuApp restored=new DouDizhuApp(ctx);restored.start(now);require(restored.saved!=null&&restored.game==null,"explicit continue from home");
        restored.activate(0);require(restored.game.encode().equals(a.game.encode()),"resume exact round");
        a.setGame(playing(770,1));frame(a);int rev=a.game.revision;a.pause(now);ctx.drain();frame(a);require(a.game.revision==rev,"paused result cannot advance");a.resume(now);frame(a);require(a.game.revision>rev,"resume consumes pending result");
        a.setGame(playing(771,1));frame(a);a.setGame(playing(772,0));rev=a.game.revision;ctx.drain();frame(a);require(a.game.revision==rev&&a.game.seat==0,"old callback ignored after restart");
        a.setGame(fixture(0,physical(0,1,2,3,4),physical(5),physical(6)));a.selection=a.game.hands[0];a.refresh();a.activate(0);
        require(a.game.phase==Game.FINISHED&&a.games==1&&a.game.accounted,"settle once");shot(a,"斗地主-结算-v"+System.getProperty("app.version","0.1.1")+"");
        long score=a.score;a.pause(now);a.stop();a.start(now);require(a.score==score&&a.games==1,"no double settlement on reload");
        a.activate(0);require(a.game.phase==Game.BIDDING,"new game after result");
        Context old=new Context();old.tasks=false;DouDizhuApp unsupported=new DouDizhuApp(old);unsupported.start(now);unsupported.activate(0);require(unsupported.game==null,"missing capability graceful");
        // Drive the actual asynchronous entry point through complete matches, including human submissions.
        for(int seed=0;seed<8;seed++){
            Context c=new Context();DouDizhuApp app=new DouDizhuApp(c);app.start(now);app.setGame(new Game(new Random(seed+6000),seed%3));int steps=0;
            while(app.game.phase!=Game.FINISHED&&steps++<350){
                if(app.game.seat==0){StandardAi.Decision d=StandardAi.decide(app.game.observe(0));
                    if(app.game.phase==Game.BIDDING)app.activate(d.bid);
                    else if(d.move==null)app.activate(2);else{app.selection=app.game.maskFor(0,d.move);app.refresh();app.activate(0);}
                }else{frame(app);c.drain();frame(app);}
            }
            require(app.game.phase==Game.FINISHED&&app.games==1,"complete entry point match");
            int oldGames=app.games;long oldScore=app.score;app.stop();app.start(now);require(app.games==oldGames&&app.score==oldScore,"full match persisted once");
        }
        require(Canvas.overflows==0,"no text overflows");
    }
    public static void main(String[] args)throws Exception{
        rules();tactics();model();application();DouDizhuVoiceChecks.run();
        System.out.println("{\"assertions\":"+checks+",\"self_play_games\":"+fullGames+",\"comparison_games\":"+comparisonGames+",\"standard_wins\":"+standardWins+",\"decisions\":"+decisions+",\"decision_mean_ms\":"+(totalDecisionNs/1000000.0/decisions)+",\"decision_max_ms\":"+(maxDecisionNs/1000000.0)+"}");
    }
}
