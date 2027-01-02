package tv.wanban.apps.doudizhu;

import static tv.wanban.apps.doudizhu.DouDizhuChecks.*;
import java.util.*;

/** Behavioral regressions for voice events, cancellation, pacing and hand geometry. */
final class DouDizhuVoiceChecks {
    static final Set<String> heard=new HashSet<String>();
    static void run()throws Exception{responseExistence();queue();events();geometry();}
    static void responseExistence(){
        Random random=new Random(4012);
        for(int sample=0;sample<90;sample++){
            Game g=playing(12000+sample,sample%3);
            int[] hand=Rules.counts(g.hands[sample%3]);
            List<Rules.Move> targets=Rules.generate(Rules.counts(g.hands[(sample+1)%3]),null);
            require(Rules.hasResponse(hand,null),"nonempty hand can lead");
            for(int pick=0;pick<28;pick++){
                Rules.Move target=targets.get(random.nextInt(targets.size()));
                require(Rules.hasResponse(hand,target)==!Rules.generate(hand,target).isEmpty(),"pass announcement matches legal responses");
            }
        }
        int[][] rich={ranks(0,0,0,1,1,1,2,3,4,13,14),ranks(4,4,4,5,5,5,6,6,7,7),
            ranks(0,0,0,0,1,2),ranks(0,0,1,1,2,2,3,3,4,4)};
        for(int[] targetHand:rich)for(Rules.Move target:Rules.generate(targetHand,null))for(int[] hand:rich)
            require(Rules.hasResponse(hand,target)==!Rules.generate(hand,target).isEmpty(),"rich attachment response check");
        require(!Rules.hasResponse(new int[15],null),"empty hand has no response");
    }
    static Context audio(){Context c=new Context();c.audio=true;return c;}
    static void queue(){
        require(VoiceClips.FILES.length==48&&VoiceClips.DURATION_MS.length==48,"48 timed voice clips");
        Set<String> names=new HashSet<String>();
        for(int i=0;i<48;i++){require(names.add(VoiceClips.FILES[i]),"unique voice filename");require(VoiceClips.DURATION_MS[i]>0&&VoiceClips.DURATION_MS[i]<4000,"bounded short utterance");}
        Context c=audio();VoicePlayer voice=new VoicePlayer(c);voice.start(0);voice.offer(VoiceClips.BOMB);voice.offer(VoiceClips.WIN);voice.update(0);
        require(c.played.equals(Arrays.asList("bomb.ogg")),"only first utterance starts immediately");
        voice.update(100);require(c.played.size()==1&&voice.busy(100),"utterances do not overlap");
        voice.update(10000);require(c.played.equals(Arrays.asList("bomb.ogg","win.ogg")),"ordered result after move");
        voice.offer(VoiceClips.LAST_ONE);voice.pause(10001);voice.update(20000);voice.resume(21000);voice.update(22000);
        require(c.played.size()==2&&!voice.busy(22000),"pause drops pending speech and resume never replays");
        voice.offer(VoiceClips.BOMB);voice.clear(23000);voice.update(24000);require(c.played.size()==2,"new round clears stale speech");
        voice.offer(VoiceClips.BOMB);voice.stop(25000);voice.update(26000);require(c.played.size()==2,"stop drops speech");
        voice.start(30000);c.played.clear();for(int i=0;i<30;i++)voice.offer(i);voice.offer(VoiceClips.WIN);
        for(int i=0;i<20;i++)voice.update(30000+i*10000);
        require(c.played.size()<=8&&c.played.get(c.played.size()-1).equals("win.ogg"),"bounded backlog retains latest outcome");
        voice.start(300000);c.played.clear();voice.offer(VoiceClips.BOMB);voice.update(300000);
        voice.clear(300001);voice.offer(VoiceClips.BID+1);voice.update(300001);
        require(c.played.size()==1,"new round does not overlap an already playing host clip");
        voice.update(310000);require(c.played.size()==2,"new round can speak after active clip tail");
        Context absent=new Context();voice=new VoicePlayer(absent);voice.start(0);voice.offer(0);voice.update(0);
        require(absent.played.isEmpty()&&!voice.busy(0),"missing audio never blocks play");
        Context broken=audio();broken.audioThrows=true;voice=new VoicePlayer(broken);voice.start(0);voice.offer(0);voice.update(0);
        require(!voice.busy(0),"playback failure degrades without blocking");
    }
    static Game voiceFixture(int landlord,long hand){
        long other=Game.DECK&~hand,one=Long.lowestOneBit(other),two=Long.lowestOneBit(other&~one);
        return fixture(landlord,hand,one,two);
    }
    static void drain(DouDizhuApp a,Context c){
        for(int i=0;i<6;i++){now+=10000;a.draw(canvas,now);}
        heard.addAll(c.played);
    }
    static void playAll(DouDizhuApp a,Game g){a.setGame(g);a.selection=g.hands[0];a.refresh();a.activate(0);}
    static void events(){
        Context c=audio();DouDizhuApp a=new DouDizhuApp(c);a.start(now);
        for(int bid=0;bid<4;bid++){
            now+=10000;a.now=now;
            c.played.clear();a.setGame(new Game(new Random(77),0));a.activate(bid);
            require(c.played.equals(Arrays.asList(VoiceClips.FILES[VoiceClips.BID+bid])),"accepted bid announced once");heard.addAll(c.played);
            int calls=c.played.size();a.refresh();require(c.played.size()==calls,"refresh does not repeat bid");
        }
        for(int rank=0;rank<15;rank++){
            c.played.clear();playAll(a,voiceFixture(0,physical(rank)));drain(a,c);
            require(c.played.get(0).equals(VoiceClips.FILES[VoiceClips.SINGLE+rank]),"single speaks correct rank");
            require(c.played.equals(Arrays.asList(VoiceClips.FILES[VoiceClips.SINGLE+rank],"spring.ogg","win.ogg")),"winning move then spring then player outcome");
        }
        for(int rank=0;rank<13;rank++){
            c.played.clear();playAll(a,voiceFixture(0,physical(rank,rank)));drain(a,c);
            require(c.played.get(0).equals(VoiceClips.FILES[VoiceClips.PAIR+rank]),"pair speaks correct rank");
        }
        int[][] shapes={{0,0,0},{0,0,0,1},{0,0,0,1,1},{0,1,2,3,4},{0,0,1,1,2,2},
            {0,0,0,1,1,1},{0,0,0,1,1,1,3,4},{0,0,0,1,1,1,3,3,4,4},
            {0,0,0,0,1,1},{0,0,0,0,1,1,2,2},{0,0,0,0},{13,14}};
        int[] clips={32,33,34,35,36,37,37,37,38,38,39,40};
        for(int i=0;i<shapes.length;i++){
            c.played.clear();playAll(a,voiceFixture(0,physical(shapes[i])));drain(a,c);
            require(c.played.get(0).equals(VoiceClips.FILES[clips[i]]),"all attachment variants map to approved call");
        }
        for(int remaining=1;remaining<=2;remaining++){
            c.played.clear();Game g=voiceFixture(0,remaining==1?physical(0,1):physical(0,1,2));a.setGame(g);a.selection=physical(0);a.refresh();a.activate(0);drain(a,c);
            require(c.played.equals(Arrays.asList("single_3.ogg",remaining==1?"last_one.ogg":"last_two.ogg")),"remaining-card reminder once after play");
        }
        for(boolean canBeat:new boolean[]{false,true}){
            c.played.clear();Game g=voiceFixture(0,canBeat?physical(0,2):physical(0));g.trick=move(Rules.SINGLE,1);g.lastSeat=1;
            a.setGame(g);a.activate(2);drain(a,c);require(c.played.equals(Arrays.asList(canBeat?"pass.ogg":"cannot_beat.ogg")),"voluntary and forced passes differ accurately");
        }
        c.played.clear();Game lost=voiceFixture(1,physical(0));lost.seat=1;a.setGame(lost);
        Rules.Move finalMove=Rules.identify(Rules.counts(lost.hands[1]),null);a.ready=new StandardAi.Decision(finalMove,0,Collections.<Rules.Move>emptyList());a.thinking=true;a.taskIsHint=false;
        drain(a,c);require(c.played.get(c.played.size()-1).equals("lose.ogg"),"AI finish announces player loss");
        require(heard.size()==48,"every one of 48 clips is reachable from an accepted game event: "+heard.size());
        now+=10000;a.now=now;c.played.clear();a.setGame(voiceFixture(0,physical(0,1,2)));a.selection=physical(0);a.refresh();a.activate(0);
        require(c.played.size()==1,"reminder waits for card call");a.pause(now);int calls=c.played.size();now+=10000;a.draw(canvas,now);a.resume(now);now+=10000;a.draw(canvas,now);
        require(c.played.size()==calls,"paused reminder never replays");a.stop();a.start(now);require(c.played.size()==calls,"saved round restore does not replay historical speech");
        a.setGame(playing(1984,1));a.voice.offer(VoiceClips.BOMB);a.voice.update(now);a.draw(canvas,now);c.drain();int rev=a.game.revision;
        now+=700;a.draw(canvas,now);require(a.game.revision==rev,"computer waits for previous utterance");
        now+=3000;a.draw(canvas,now);require(a.game.revision>rev,"computer continues after utterance");a.stop();
    }
    static void geometry()throws Exception{
        Context c=new Context();DouDizhuApp a=new DouDizhuApp(c);a.start(now);a.setGame(playing(880,0));a.cardFocus=8;
        float initial=TableRenderer.handTop(a,8);require(initial==TableRenderer.HAND_Y-TableRenderer.FOCUS_LIFT,"focused unselected card is raised");
        float x=TableRenderer.handStart(a.cardCount)+8*TableRenderer.handStep(a.cardCount)+10;
        require(a.hitCard(x,initial+2)==8,"raised focus card hit region matches drawing");shot(a,"斗地主-当前焦点-v"+System.getProperty("app.version"));
        a.onKeyDown("move.right",now);require(a.selection==0&&a.cardFocus==9,"moving focus never selects a card");
        require(TableRenderer.handTop(a,8)==TableRenderer.HAND_Y,"old focus lowers after move");
        a.onKeyDown("confirm",now);require(TableRenderer.handTop(a,9)==TableRenderer.HAND_Y-TableRenderer.SELECTED_LIFT,"selected card stays higher than focus");
        shot(a,"斗地主-焦点且选中-v"+System.getProperty("app.version"));
        a.onKeyDown("move.right",now);require(a.cardFocus==10&&Long.bitCount(a.selection)==1,"focus can leave selected card");
        shot(a,"斗地主-焦点与已选区分-v"+System.getProperty("app.version"));
        long selection=a.selection;a.onKeyDown("move.up",now);require(!TableRenderer.handFocused(a,10)&&a.selection==selection,"action focus hides hand marker but preserves selection");
        require(TableRenderer.buttonHit(TableRenderer.buttonX(5)+10,TableRenderer.BUTTON_Y+10,5)==0,"moved action row shares hit geometry");
        float clearX=TableRenderer.buttonX(5)+3*160+10,clearY=TableRenderer.BUTTON_Y+10;
        pointer(a,"pointer.down",clearX,clearY);pointer(a,"pointer.up",clearX,clearY);require(a.selection==0,"touch activates moved clear button");
        a.inButtons=false;a.cardFocus=9;a.onKeyDown("confirm",now);
        float selectedX=TableRenderer.handStart(a.cardCount)+9*TableRenderer.handStep(a.cardCount)+10,selectedY=TableRenderer.handTop(a,9)+2;
        pointer(a,"pointer.down",selectedX,selectedY);pointer(a,"pointer.up",selectedX,selectedY);
        require(a.selection==0,"tapping the raised selected tab deselects even after card moves down");a.stop();
    }
}
