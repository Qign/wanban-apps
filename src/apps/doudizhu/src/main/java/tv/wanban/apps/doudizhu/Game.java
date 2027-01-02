package tv.wanban.apps.doudizhu;

import java.util.Arrays;
import java.util.Random;

/** Physical cards and atomic match transitions; never passed directly to a strategy. */
public final class Game {
    public static final int BIDDING=0, PLAYING=1, FINISHED=2;
    public static final long DECK=(1L<<54)-1;
    public final long[] hands=new long[3],lastCards=new long[3];
    public final int[] bids={-1,-1,-1},turns=new int[3];
    public final boolean[] passed=new boolean[3];
    public long bottom,played;
    public int phase,seat,firstBid,highBid,highBidder=-1,bidCount,landlord=-1,lastSeat=-1,passes,winner=-1,revision,bombs;
    public boolean spring,accounted;
    public Rules.Move trick;
    public String history="";
    public Game(Random random,int first){deal(random,first);}
    private Game() {}
    private void deal(Random random,int first){
        Arrays.fill(hands,0);Arrays.fill(lastCards,0);Arrays.fill(bids,-1);Arrays.fill(turns,0);Arrays.fill(passed,false);
        int[] deck=new int[54];for(int i=0;i<54;i++)deck[i]=i;
        for(int i=53;i>0;i--){int j=random.nextInt(i+1),t=deck[i];deck[i]=deck[j];deck[j]=t;}
        for(int i=0;i<51;i++)hands[i%3]|=1L<<deck[i];
        bottom=(1L<<deck[51])|(1L<<deck[52])|(1L<<deck[53]);
        phase=BIDDING;seat=firstBid=first;highBid=bidCount=passes=bombs=0;
        highBidder=landlord=lastSeat=winner=-1;played=0;trick=null;spring=accounted=false;revision++;history="";
    }
    public boolean bid(int who,int value,Random random){
        if(phase!=BIDDING||seat!=who||value<0||value>3||value!=0&&value<=highBid)return false;
        bids[who]=value;bidCount++;revision++;
        if(value>0){highBid=value;highBidder=who;}
        if(value==3||bidCount==3){
            if(highBidder<0){deal(random,(firstBid+1)%3);return true;}
            landlord=highBidder;hands[landlord]|=bottom;phase=PLAYING;seat=landlord;
        }else seat=(seat+1)%3;
        return true;
    }
    public boolean canPass(){return phase==PLAYING&&trick!=null;}
    public boolean pass(int who){
        if(seat!=who||!canPass())return false;
        passed[who]=true;lastCards[who]=0;passes++;revision++;history+=who+":-;";
        if(passes==2){seat=lastSeat;trick=null;lastSeat=-1;passes=0;Arrays.fill(lastCards,0);Arrays.fill(passed,false);}
        else seat=(seat+1)%3;
        return true;
    }
    public boolean play(int who,long mask){
        if(phase!=PLAYING||seat!=who||mask==0||(hands[who]&mask)!=mask)return false;
        Rules.Move move=Rules.identify(Rules.counts(mask),trick);if(move==null)return false;
        hands[who]&=~mask;played|=mask;lastCards[who]=mask;passed[who]=false;trick=move;lastSeat=who;passes=0;turns[who]++;revision++;
        history+=who+":"+Long.toHexString(mask)+";";
        if(move.type==Rules.BOMB||move.type==Rules.ROCKET)bombs++;
        if(hands[who]==0){
            phase=FINISHED;winner=who;
            spring=who==landlord?turns[(landlord+1)%3]==0&&turns[(landlord+2)%3]==0:turns[landlord]==1;
        }else seat=(seat+1)%3;
        return true;
    }
    public long maskFor(int who,Rules.Move m){
        if(m==null)return 0;int[] needed=m.counts();long mask=0;
        for(int i=0;i<54;i++)if((hands[who]&(1L<<i))!=0&&needed[Rules.rank(i)]>0){mask|=1L<<i;needed[Rules.rank(i)]--;}
        for(int n:needed)if(n!=0)return 0;return mask;
    }
    public long delta(int who){
        if(phase!=FINISHED)return 0;long value=(long)highBid*(1L<<(bombs+(spring?1:0)));
        boolean won=(winner==landlord)==(who==landlord);return (won?1:-1)*value*(who==landlord?2:1);
    }
    public Observation observe(int who){return new Observation(this,who);}
    public static final class Observation {
        public final int self,landlord,phase,highBid,lastSeat,seat;
        public final Rules.Move trick;
        private final int[] own,remaining,unseen,knownLandlord;
        public final String history;
        Observation(Game g,int who){
            self=who;landlord=g.landlord;phase=g.phase;highBid=g.highBid;lastSeat=g.lastSeat;seat=g.seat;trick=g.trick;history=g.history;
            own=Rules.counts(g.hands[who]);remaining=new int[3];for(int i=0;i<3;i++)remaining[i]=Long.bitCount(g.hands[i]);
            unseen=new int[15];int[] used=Rules.counts(g.played);
            for(int i=0;i<15;i++)unseen[i]=(i<13?4:1)-own[i]-used[i];
            knownLandlord=g.landlord<0?new int[15]:Rules.counts(g.bottom&~g.played);
        }
        public int[] own(){return own.clone();}public int[] unseen(){return unseen.clone();}
        public int remaining(int who){return remaining[who];}public int knownLandlord(int r){return knownLandlord[r];}
    }
    public String encode(){
        StringBuilder b=new StringBuilder(512);
        long[] values={1,phase,seat,firstBid,highBid,highBidder,bidCount,landlord,lastSeat,passes,winner,revision,bombs,spring?1:0,accounted?1:0,bottom,played,
                hands[0],hands[1],hands[2],lastCards[0],lastCards[1],lastCards[2],bids[0],bids[1],bids[2],turns[0],turns[1],turns[2],passed[0]?1:0,passed[1]?1:0,passed[2]?1:0};
        for(long v:values)b.append(v).append(',');return b.append('|').append(history).toString();
    }
    public static Game decode(String text){
        try{
            if(text==null||text.length()>16000)return null;String[] sections=text.split("[|]",-1),v=sections[0].split(",");
            if(sections.length!=2||v.length!=32||Long.parseLong(v[0])!=1)return null;
            long[] n=new long[32];for(int i=0;i<n.length;i++)n[i]=Long.parseLong(v[i]);Game g=new Game();
            for(int i=1;i<=14;i++)if(n[i]<-1||n[i]>10000)return null;
            g.phase=(int)n[1];g.seat=(int)n[2];g.firstBid=(int)n[3];g.highBid=(int)n[4];g.highBidder=(int)n[5];g.bidCount=(int)n[6];
            g.landlord=(int)n[7];g.lastSeat=(int)n[8];g.passes=(int)n[9];g.winner=(int)n[10];g.revision=(int)n[11];g.bombs=(int)n[12];g.spring=n[13]==1;g.accounted=n[14]==1;g.bottom=n[15];g.played=n[16];
            for(int i=0;i<3;i++){g.hands[i]=n[17+i];g.lastCards[i]=n[20+i];g.bids[i]=(int)n[23+i];g.turns[i]=(int)n[26+i];g.passed[i]=n[29+i]==1;}
            g.history=sections[1];if(!g.valid())return null;
            if(g.lastSeat>=0){g.trick=Rules.identify(Rules.counts(g.lastCards[g.lastSeat]),null);if(g.trick==null)return null;}
            return g;
        }catch(NumberFormatException|IndexOutOfBoundsException ex){return null;}
    }
    private boolean valid(){
        if(phase<0||phase>2||seat<0||seat>2||firstBid<0||firstBid>2||highBid<0||highBid>3||highBidder< -1||highBidder>2||bidCount<0||bidCount>3||
                landlord< -1||landlord>2||lastSeat< -1||lastSeat>2||passes<0||passes>1||winner< -1||winner>2||bombs<0||bombs>14||Long.bitCount(bottom)!=3||(bottom&~DECK)!=0)return false;
        long seen=played;if((seen&~DECK)!=0)return false;
        for(int i=0;i<3;i++){if((hands[i]&~DECK)!=0||(seen&hands[i])!=0||Long.bitCount(hands[i])>20||
                (lastCards[i]&~played)!=0||bids[i]<-1||bids[i]>3||turns[i]<0||turns[i]>20)return false;seen|=hands[i];}
        if(phase==BIDDING){if(landlord!=-1||winner!=-1||lastSeat!=-1||played!=0||passes!=0||(seen&bottom)!=0||(seen|bottom)!=DECK||bidCount>2||highBid==3)return false;
            for(long h:hands)if(Long.bitCount(h)!=17)return false;
        }else{if(landlord<0||highBid<1||highBidder!=landlord||seen!=DECK)return false;
            if(phase==PLAYING){if(winner!=-1)return false;for(long h:hands)if(h==0)return false;}
            if(phase==FINISHED&&(winner<0||hands[winner]!=0||lastSeat!=winner))return false;
        }
        return (lastSeat<0?passes==0:lastSeat!=seat||phase==FINISHED);
    }
}
