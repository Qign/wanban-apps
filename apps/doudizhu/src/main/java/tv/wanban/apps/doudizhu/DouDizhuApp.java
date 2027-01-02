package tv.wanban.apps.doudizhu;

import android.graphics.Canvas;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Callable;
import tv.wanban.sdk.*;

/** Official mini-app. The host owns pause; this class owns only match interaction. */
public final class DouDizhuApp implements GameApp {
    static final String SAVE="doudizhu.v1";
    static final String[] PLAY_BUTTONS={"出牌","提示","不出","清空","整组"};
    static final String[] BID_BUTTONS={"不叫","1 分","2 分","3 分"};
    final AppContext ctx;final TableRenderer renderer=new TableRenderer();final Random random=new Random();
    final VoicePlayer voice;final int[] responseCounts=new int[15];
    Game game;Game saved;
    final int[] cards=new int[20],counts=new int[3];
    final String[] roles=new String[3],countText=new String[3],bidText=new String[3];
    final int[][] shown=new int[3][20];final int[] shownSize=new int[3];
    final int[] bottomCards=new int[3];
    int cardCount,cardFocus,buttonFocus,homeFocus,homeCount;
    boolean inButtons,paused,alive,confirmNew,hasTasks,thinking,taskIsHint,taskFailed;
    long selection,gestureBase,now,readyAt;
    int gestureStart=-1,pressedButton=-1,pressedHome=-1;
    boolean gestureSelecting;
    long generation,requestId;
    AppTask task=AppTask.NONE;StandardAi.Decision ready;
    List<Rules.Move> hints=new ArrayList<Rules.Move>();int hintIndex;
    String[] homeButtons={"开始游戏"};
    String status="",selectionText="",trickText="",scoreText="累计积分  0",resultTitle="",resultDetail="",footer="左右选牌 · OK 勾选 · 上键操作 / 下键回牌 · 返回暂停";
    long score;int games,wins,landlordGames,landlordWins,farmerGames,farmerWins;
    Rules.Move selectedMove;
    public DouDizhuApp(AppContext context){ctx=context;voice=new VoicePlayer(context);}
    private boolean can(String capability){try{return ctx.canIUse(capability);}catch(NoSuchMethodError|AbstractMethodError e){return false;}}
    @Override public void start(long time){
        cancelTask();generation++;now=time;paused=false;alive=true;game=null;saved=null;selection=0;confirmNew=false;homeFocus=0;
        voice.start(time);
        score=0;games=wins=landlordGames=landlordWins=farmerGames=farmerWins=0;
        hasTasks=can("tasks")&&ctx.jobs()!=null;
        load();home();installPause();
    }
    private void load(){
        String blob=ctx.saveGet(SAVE);if(blob==null||blob.length()>20000)return;
        try{
            String[] sections=blob.split("#",-1);String[] s=sections[0].split(",");if(sections.length!=2||s.length!=8||!s[0].equals("1"))return;
            long readScore=Long.parseLong(s[1]);int[] a=new int[6];for(int i=0;i<6;i++){a[i]=Integer.parseInt(s[i+2]);if(a[i]<0)return;}
            if(a[1]>a[0]||a[3]>a[2]||a[5]>a[4]||a[2]+a[4]!=a[0]||a[3]+a[5]!=a[1])return;
            score=readScore;games=a[0];wins=a[1];landlordGames=a[2];landlordWins=a[3];farmerGames=a[4];farmerWins=a[5];
            saved=Game.decode(sections[1]);
            if(saved!=null&&saved.phase==Game.FINISHED){game=saved;settle();saved=game;game=null;}
        }catch(NumberFormatException|IndexOutOfBoundsException e){saved=null;}
    }
    private void persist(){
        Game current=game!=null?game:saved;
        ctx.savePut(SAVE,"1,"+score+","+games+","+wins+","+landlordGames+","+landlordWins+","+farmerGames+","+farmerWins+"#"+(current==null?"":current.encode()));
    }
    private void home(){
        homeButtons=confirmNew?new String[]{"保留本局","放弃并开始"}:
                saved!=null&&saved.phase!=Game.FINISHED?new String[]{"继续本局","开始新局"}:new String[]{"开始游戏"};
        homeCount=homeButtons.length;homeFocus=Math.min(homeFocus,homeCount-1);
        scoreText="累计积分  "+score+"    已玩 "+games+" 局";
        status=hasTasks?"标准电脑 · 经典随机对局 · 离线畅玩":"当前宿主缺少后台任务能力，请更新宿主后游玩";
    }
    void begin(){
        int first=saved==null?random.nextInt(3):(saved.firstBid+1)%3;
        setGame(new Game(random,first));
    }
    void setGame(Game value){cancelTask();generation++;voice.clear(now);game=value;saved=value;selection=0;cardFocus=0;inButtons=game.phase!=Game.PLAYING||game.seat!=0;buttonFocus=0;refresh();persist();}
    private boolean bid(int who,int value){
        if(!game.bid(who,value,random))return false;
        changed();voice.offer(VoiceClips.BID+value);voice.update(now);return true;
    }
    private boolean pass(int who){
        if(game.seat!=who||!game.canPass())return false;
        for(int i=0;i<15;i++)responseCounts[i]=0;
        long hand=game.hands[who];for(int id=0;id<54;id++)if((hand&(1L<<id))!=0)responseCounts[Rules.rank(id)]++;
        boolean canRespond=Rules.hasResponse(responseCounts,game.trick);
        if(!game.pass(who))return false;
        changed();voice.offer(canRespond?VoiceClips.PASS:VoiceClips.CANNOT_BEAT);voice.update(now);return true;
    }
    private boolean play(int who,long mask){
        if(!game.play(who,mask))return false;
        int clip=VoiceClips.forMove(game.trick),remaining=Long.bitCount(game.hands[who]);
        changed();voice.offer(clip);
        if(game.phase==Game.FINISHED){
            if(game.spring)voice.offer(VoiceClips.SPRING);
            voice.offer((game.winner==game.landlord)==(game.landlord==0)?VoiceClips.WIN:VoiceClips.LOSE);
        }else if(remaining==1)voice.offer(VoiceClips.LAST_ONE);
        else if(remaining==2)voice.offer(VoiceClips.LAST_TWO);
        voice.update(now);return true;
    }
    private void settle(){
        if(game==null||game.phase!=Game.FINISHED||game.accounted)return;
        long delta=game.delta(0);score+=delta;games++;boolean won=(game.winner==game.landlord)==(game.landlord==0);if(won)wins++;
        if(game.landlord==0){landlordGames++;if(won)landlordWins++;}else{farmerGames++;if(won)farmerWins++;}
        game.accounted=true;
    }
    private void changed(){
        cancelTask();generation++;releaseInputs();selection=0;hintIndex=0;hints.clear();inButtons=game.phase!=Game.PLAYING||game.seat!=0;buttonFocus=0;
        settle();refresh();persist();
    }
    void refresh(){
        if(game==null){home();return;}
        cardCount=0;for(int id=53;id>=0;id--)if((game.hands[0]&(1L<<id))!=0)cards[cardCount++]=id;
        cardFocus=Math.max(0,Math.min(cardFocus,cardCount-1));
        int b=0;for(int id=53;id>=0;id--)if((game.bottom&(1L<<id))!=0)bottomCards[b++]=id;
        for(int p=0;p<3;p++){
            counts[p]=Long.bitCount(game.hands[p]);countText[p]=counts[p]+" 张";roles[p]=game.landlord<0?"待定":p==game.landlord?"地主":"农民";
            bidText[p]=game.bids[p]<0?"等待叫分":game.bids[p]==0?"不叫":game.bids[p]+" 分";
            shownSize[p]=0;for(int id=53;id>=0;id--)if((game.lastCards[p]&(1L<<id))!=0)shown[p][shownSize[p]++]=id;
        }
        scoreText="累计积分  "+score;
        trickText=game.trick==null?"自由领出，选择任意合法牌型":"需跟："+game.trick.label+" · "+game.trick.size+" 张 · 主体 "+Rules.RANK[game.trick.high];
        if(game.phase==Game.BIDDING)status=game.seat==0?"轮到你叫分":"电脑正在判断叫分";
        else if(game.phase==Game.PLAYING)status=game.seat==0?(game.trick==null?"轮到你领出":"轮到你出牌"):game.seat==1?"右侧牌友正在思考":"左侧牌友正在思考";
        else{
            boolean won=(game.winner==game.landlord)==(game.landlord==0);resultTitle=won?"这局赢了":"下局再战";
            long d=game.delta(0);resultDetail=(game.winner==game.landlord?"地主获胜":"农民获胜")+"  ·  "+game.highBid+" 分 × "+(1L<<(game.bombs+(game.spring?1:0)))+" 倍"+
                    (game.spring?" · 春天":"")+"  ·  本局 "+(d>0?"+":"")+d;status=resultTitle;
        }
        readyAt=now+600;updateSelection();
    }
    private void updateSelection(){
        selectedMove=selection==0||game==null?null:Rules.identify(Rules.counts(selection),game.trick);
        if(selection==0)selectionText="点选或滑动选牌，出牌前可随时修改";
        else selectionText=selectedMove!=null?"已选 "+Long.bitCount(selection)+" 张 · "+selectedMove.label:
                "已选 "+Long.bitCount(selection)+" 张 · "+(Rules.identify(Rules.counts(selection),null)==null?"未组成有效牌型":"未能压过上家");
    }
    @Override public void draw(Canvas canvas,long time){
        now=time;
        if(!paused&&alive)voice.update(time);
        if(!paused&&alive&&game!=null&&game.phase!=Game.FINISHED){
            if(ready!=null&&time>=readyAt&&(taskIsHint||!voice.busy(time))){
                StandardAi.Decision decision=ready;boolean hint=taskIsHint;ready=null;thinking=false;
                if(hint){hints=decision.suggestions;hintIndex=0;applyHint();}
                else if(game.seat!=0){
                    int who=game.seat;boolean ok=game.phase==Game.BIDDING?bid(who,decision.bid):
                            decision.move==null?pass(who):play(who,game.maskFor(who,decision.move));
                    if(!ok)failTask();
                }
            }
            if(game.phase!=Game.FINISHED&&game.seat!=0&&!thinking&&!taskFailed)request(false);
        }
        renderer.draw(canvas,this);
    }
    private void request(final boolean hint){
        if(thinking||game==null||!hasTasks)return;
        final Game.Observation snapshot=game.observe(hint?0:game.seat);final long stamp=++requestId;final long gen=generation;
        thinking=true;taskIsHint=hint;taskFailed=false;
        task=ctx.jobs().run(new Callable<StandardAi.Decision>(){public StandardAi.Decision call(){return StandardAi.decide(snapshot);}},
            new AppCallback<StandardAi.Decision>(){public void onResult(StandardAi.Decision value,String error){
                if(!alive||gen!=generation||stamp!=requestId)return;
                if(error!=null||value==null){failTask();return;}ready=value;
            }});
    }
    private void failTask(){thinking=false;ready=null;taskFailed=true;status="计算暂不可用，按确认或点击这里重试";}
    private void cancelTask(){requestId++;task.cancel();task=AppTask.NONE;ready=null;thinking=false;taskFailed=false;}
    private void manualSelection(){if(thinking&&taskIsHint)cancelTask();hints.clear();hintIndex=0;}
    private void applyHint(){
        if(hints.isEmpty()){status="暂无可跟的牌，可以选择不出";return;}
        selection=game.maskFor(0,hints.get(hintIndex%hints.size()));hintIndex++;updateSelection();
        inButtons=true;buttonFocus=0;
    }
    boolean humanTurn(){return game!=null&&game.seat==0&&game.phase!=Game.FINISHED;}
    boolean buttonEnabled(int index){
        if(game==null)return hasTasks;
        if(game.phase==Game.FINISHED)return true;
        if(!humanTurn()||taskFailed)return false;
        if(game.phase==Game.BIDDING)return index==0||index>game.highBid;
        return index==0?selectedMove!=null:index==2?game.canPass():index==3?selection!=0:index==4?cardCount>0:!thinking;
    }
    int buttonCount(){return game==null?0:game.phase==Game.FINISHED?1:game.phase==Game.BIDDING?4:5;}
    String buttonLabel(int i){return game.phase==Game.FINISHED?"再来一局":game.phase==Game.BIDDING?BID_BUTTONS[i]:PLAY_BUTTONS[i];}
    void activate(int index){
        if(paused)return;
        if(taskFailed){taskFailed=false;request(false);return;}
        if(game==null){
            if(!hasTasks)return;
            if(confirmNew){if(index==0){confirmNew=false;home();}else{confirmNew=false;begin();}return;}
            if(saved!=null&&saved.phase!=Game.FINISHED){if(index==0)setGame(saved);else{confirmNew=true;homeFocus=0;home();}}else begin();return;
        }
        if(!buttonEnabled(index))return;
        if(game.phase==Game.FINISHED){begin();return;}
        if(game.phase==Game.BIDDING){bid(0,index);return;}
        if(index==0){play(0,selection);}
        else if(index==1){if(!hints.isEmpty())applyHint();else request(true);}
        else if(index==2){pass(0);}
        else if(index==3){manualSelection();selection=0;updateSelection();}
        else if(index==4&&cardCount>0){manualSelection();int r=Rules.rank(cards[cardFocus]);long group=0;for(int i=0;i<cardCount;i++)if(Rules.rank(cards[i])==r)group|=1L<<cards[i];
            selection=(selection&group)==group?selection&~group:selection|group;updateSelection();}
    }
    @Override public boolean onKeyDown(String action,long time){
        now=time;if(paused)return false;releaseGesture();
        if(action.equals("confirm")){
            if(game==null){activate(homeFocus);return true;}
            if(taskFailed){activate(0);return true;}
            if(game.phase==Game.FINISHED||inButtons||game.phase==Game.BIDDING)activate(buttonFocus);
            else if(humanTurn()&&cardCount>0){manualSelection();selection^=1L<<cards[cardFocus];updateSelection();}return true;
        }
        boolean left=action.equals("move.left"),right=action.equals("move.right"),up=action.equals("move.up"),down=action.equals("move.down");
        if(!left&&!right&&!up&&!down)return false;
        if(game==null){if(up||left)homeFocus=Math.max(0,homeFocus-1);if(down||right)homeFocus=Math.min(homeCount-1,homeFocus+1);return true;}
        if(game.phase==Game.FINISHED)return true;
        if(game.phase==Game.PLAYING){if(up){inButtons=true;return true;}if(down){inButtons=false;return true;}}
        int dir=left?-1:right?1:0;
        if(inButtons||game.phase==Game.BIDDING)buttonFocus=Math.max(0,Math.min(buttonCount()-1,buttonFocus+dir));
        else cardFocus=Math.max(0,Math.min(cardCount-1,cardFocus+dir));return true;
    }
    @Override public boolean onKeyUp(String action,long time){return false;}
    @Override public boolean onInput(InputEvent event){
        if(event==null)return false;now=event.timeMs;
        if(event.action.startsWith("pointer.")){pointer(event);return true;}
        return event.phase==InputEvent.DOWN?onKeyDown(event.action,event.timeMs):event.phase==InputEvent.UP&&onKeyUp(event.action,event.timeMs);
    }
    private void pointer(InputEvent e){
        if(paused)return;float x=e.x,y=e.y;
        if(e.action.equals("pointer.down")){
            releaseGesture();
            if(game==null){pressedHome=TableRenderer.homeHit(x,y,homeCount);if(pressedHome>=0)homeFocus=pressedHome;return;}
            if(taskFailed){pressedButton=-2;return;}
            int hit=hitCard(x,y);
            if(hit>=0&&humanTurn()&&game.phase==Game.PLAYING){
                manualSelection();gestureBase=selection;gestureStart=hit;gestureSelecting=(selection&(1L<<cards[hit]))==0;cardFocus=hit;inButtons=false;previewRange(hit);return;
            }
            pressedButton=TableRenderer.buttonHit(x,y,buttonCount());if(pressedButton>=0){buttonFocus=pressedButton;inButtons=true;}
        }else if(e.action.equals("pointer.move")&&gestureStart>=0){int hit=hitGestureCard(x,y);if(hit>=0){cardFocus=hit;previewRange(hit);}}
        else if(e.action.equals("pointer.up")){
            if(gestureStart>=0){int hit=hitGestureCard(x,y);if(hit>=0)previewRange(hit);else selection=gestureBase;gestureStart=-1;updateSelection();return;}
            int home=pressedHome,button=pressedButton;pressedHome=-1;pressedButton=-1;
            if(game==null){if(home>=0&&TableRenderer.homeHit(x,y,homeCount)==home)activate(home);}
            else if(button==-2){activate(0);}
            else if(button>=0&&TableRenderer.buttonHit(x,y,buttonCount())==button)activate(button);
        }
    }
    private void previewRange(int end){
        long mask=0;for(int i=Math.min(gestureStart,end);i<=Math.max(gestureStart,end);i++)mask|=1L<<cards[i];
        selection=gestureSelecting?gestureBase|mask:gestureBase&~mask;updateSelection();
    }
    int hitCard(float x,float y){
        return hitCard(x,y,selection);
    }
    private int hitGestureCard(float x,float y){
        int hit=hitCard(x,y);
        // A deselected raised card moves down during preview. Its original tab
        // remains a valid release area for this gesture, so a top-edge tap works.
        return hit>=0?hit:hitCard(x,y,gestureBase);
    }
    private int hitCard(float x,float y,long selectedMask){
        if(game==null||cardCount==0)return -1;float step=TableRenderer.handStep(cardCount),start=TableRenderer.handStart(cardCount);
        for(int i=cardCount-1;i>=0;i--){float top=TableRenderer.handTop(this,i,selectedMask);
            if(x>=start+i*step&&x<=start+i*step+82&&y>=top&&y<=top+122)return i;}return -1;
    }
    private void releaseGesture(){if(gestureStart>=0){selection=gestureBase;gestureStart=-1;updateSelection();}pressedButton=pressedHome=-1;}
    @Override public void releaseInputs(){releaseGesture();}
    @Override public void pause(long time){now=time;paused=true;voice.pause(time);releaseInputs();persist();}
    @Override public void resume(long time){now=time;paused=false;voice.resume(time);readyAt=time+350;releaseInputs();}
    @Override public void stop(){alive=false;generation++;voice.stop(now);cancelTask();releaseInputs();}
    private void installPause(){
        if(!can("pause.menu"))return;
        ctx.setPauseActions(new PauseAction[]{new PauseAction("rules","玩法与操作",true),new PauseAction("stats","我的战绩",true)},2,
            new AppCallback<String>(){public void onResult(String id,String error){
                if(error!=null||!alive||!can("ui"))return;
                if("rules".equals(id))ctx.showMessage("斗地主 · 玩法与操作","一人对两名标准电脑，1/2/3分叫地主；无人叫分重新发牌。地主先出，任一农民出完即农民方获胜。\n\n左右移动手牌焦点，OK勾选；上键进入上方操作栏，下键返回下方手牌。整组选择当前焦点牌的同点数牌；提示可循环查看方案。触屏点按或滑动选牌，点出牌才提交。\n\n顺子至少5张，连对至少3对，飞机至少2组三张；连续主体不含2和王。飞机带单的附件点数互异且不能同时带双王；四带二可带一对。\n\n炸弹、王炸及春天各翻倍。普通牌比较同牌型、同长度的主体大小。返回或宿主手机手势暂停，本局自动保存。");
                else if("stats".equals(id))ctx.showMessage("我的战绩","累计积分："+score+"\n总对局："+games+"  获胜："+wins+"\n地主："+landlordWins+" / "+landlordGames+"\n农民："+farmerWins+" / "+farmerGames+"\n\n统计只记录本地已完成的对局。");
            }});
    }
}
