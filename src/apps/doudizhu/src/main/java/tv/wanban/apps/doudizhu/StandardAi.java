package tv.wanban.apps.doudizhu;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

/** Standard configuration. Receives an observation, never a Game or another hand. */
public final class StandardAi {
    private StandardAi() {}
    public static final class Decision {
        public final Rules.Move move; public final int bid; public final List<Rules.Move> suggestions;
        Decision(Rules.Move m,int b,List<Rules.Move> options){move=m;bid=b;suggestions=options;}
    }
    private static final class Candidate {
        final Rules.Move move; double score;
        Candidate(Rules.Move m,double s){move=m;score=s;}
    }
    public static Decision decide(Game.Observation o){
        int[] hand=o.own();List<Rules.Move> all=Rules.generate(hand,null);
        Collections.sort(all,new Comparator<Rules.Move>(){public int compare(Rules.Move a,Rules.Move b){return b.size-a.size;}});
        Planner planner=new Planner(all,4800);
        if(o.phase==Game.BIDDING){
            double power=hand[14]*3.0+hand[13]*1.8+hand[12]*1.1+hand[11]*0.28;
            for(int i=0;i<13;i++)if(hand[i]==4)power+=2.4;
            power+=Math.max(0,8-planner.turns(hand))*0.85;
            int smallSingles=0;for(int i=0;i<9;i++)if(hand[i]==1)smallSingles++;power-=smallSingles*0.12;
            int max=power>=7.0?3:power>=4.7?2:power>=2.6?1:0;
            return new Decision(null,max>o.highBid?max:0,new ArrayList<Rules.Move>());
        }
        List<Rules.Move> legal=new ArrayList<Rules.Move>();
        for(Rules.Move m:all)if(Rules.beats(m,o.trick))legal.add(m);
        for(Rules.Move m:legal)if(m.size==Rules.size(hand)){
            List<Rules.Move> win=new ArrayList<Rules.Move>();win.add(m);return new Decision(m,0,win);
        }
        int enemyMin=20;for(int i=0;i<3;i++)if(i!=o.self&&opponents(o,i))enemyMin=Math.min(enemyMin,o.remaining(i));
        boolean mateLeading=o.self!=o.landlord&&o.lastSeat>=0&&o.lastSeat!=o.landlord&&o.lastSeat!=o.self;
        final Comparator<Candidate> order=new Comparator<Candidate>(){
            public int compare(Candidate a,Candidate b){return Double.compare(a.score,b.score);}
        };
        List<Candidate> pool=new ArrayList<Candidate>();
        int[] unseen=o.unseen();
        for(Rules.Move m:legal){
            int[] rest=subtract(hand,m);
            double score=rough(rest)*48-m.size*2+structureCost(hand,m)+controlCost(m,rest);
            if(enemyMin<=2){
                if(o.trick==null&&m.size>enemyMin)score-=65;
                if(o.trick!=null&&!mateLeading)score-=95;
                if(o.trick!=null&&!mateLeading&&answerable(m,unseen))score+=18;
                if(o.trick==null&&m.type==Rules.SINGLE&&enemyMin==1)score+=75-(m.high*5);
                if(o.trick==null&&m.type==Rules.PAIR&&enemyMin==2)score+=45-m.high*3;
            }
            if(mateLeading){
                score+=95;
                if(o.remaining(o.lastSeat)<=2)score+=170;
                // Do not seize control when partner's play already cannot be beaten publicly.
                if(!answerable(o.trick,unseen))score+=180;
                if(enemyMin<=2&&answerable(o.trick,unseen)&&!answerable(m,unseen))score-=230;
            }
            if(o.self!=o.landlord&&o.trick==null&&(o.self+1)%3!=o.landlord&&o.remaining((o.self+1)%3)<=2){
                int mate=(o.self+1)%3;
                if(m.size==o.remaining(mate)&&m.high<=8)score-=42;
            }
            if(m.type>=Rules.BOMB){
                score+=75;
                if(enemyMin<=2&&!mateLeading)score-=140;
                if(rough(rest)<=1)score-=85;
            }
            pool.add(new Candidate(m,score));
        }
        Collections.sort(pool,order);
        int shortlist=Math.min(28,pool.size());List<Candidate> ranked=new ArrayList<Candidate>();
        for(int i=0;i<shortlist;i++){
            Candidate c=pool.get(i);int[] rest=subtract(hand,c.move);
            c.score+=(planner.turns(rest)-rough(rest))*48;ranked.add(c);
        }
        if(o.trick!=null){
            double pass=rough(hand)*48+10+(enemyMin<=2&&!mateLeading?190:0);
            if(mateLeading)pass-=60+(o.remaining(o.lastSeat)<=2?95:0);
            ranked.add(new Candidate(null,pass));
        }
        Collections.sort(ranked,order);List<Rules.Move> suggestions=new ArrayList<Rules.Move>();
        for(Candidate c:ranked)if(c.move!=null&&suggestions.size()<8)suggestions.add(c.move);
        return new Decision(ranked.isEmpty()?null:ranked.get(0).move,0,suggestions);
    }
    private static boolean opponents(Game.Observation o,int other){return o.self==o.landlord||other==o.landlord;}
    private static int[] subtract(int[] hand,Rules.Move m){int[] r=hand.clone();for(int i=0;i<15;i++)r[i]-=m.count(i);return r;}
    private static double controlCost(Rules.Move m,int[] rest){
        double value=Math.max(0,m.high-9)*2.8;
        if(m.type==Rules.SINGLE||m.type==Rules.PAIR)value*=1.4;
        return Rules.size(rest)<=2?value*0.2:value;
    }
    private static int structureCost(int[] hand,Rules.Move m){
        int cost=0;for(int r=0;r<15;r++)if(m.count(r)>0&&m.count(r)<hand[r]){
            cost+=hand[r]==4?40:hand[r]==3?18:7;
        }return cost;
    }
    /** Conservative public-card risk estimate; true means possible, never certain. */
    private static boolean answerable(Rules.Move m,int[] unseen){
        if(m==null)return true;if(m.type==Rules.ROCKET)return false;
        if(unseen[13]>0&&unseen[14]>0)return true;
        for(int r=0;r<13;r++)if(unseen[r]==4&&(m.type!=Rules.BOMB||r>m.high))return true;
        if(m.type==Rules.BOMB)return false;
        int copies=m.type==Rules.SINGLE?1:m.type==Rules.PAIR?2:
                m.type==Rules.FOUR_SINGLE||m.type==Rules.FOUR_PAIR?4:3;
        if(m.type==Rules.STRAIGHT)copies=1;if(m.type==Rules.PAIR_RUN)copies=2;
        for(int high=m.high+1;high<15;high++){
            if(m.span>1&&high>=12)continue;boolean ok=true;
            for(int r=high-m.span+1;r<=high;r++)if(r<0||unseen[r]<copies)ok=false;
            if(ok)return true;
        }return false;
    }
    private static int rough(int[] hand){
        int[] c=hand.clone();int turns=0;
        if(c[13]>0&&c[14]>0){c[13]=c[14]=0;turns++;}
        for(int r=0;r<13;r++)if(c[r]==4){c[r]=0;turns++;}
        for(int copies=3;copies>=1;copies--){
            int min=copies==1?5:copies==2?3:2;
            for(int start=0;start<12;start++){int end=start;while(end<12&&c[end]>=copies)end++;
                if(end-start>=min){for(int r=start;r<end;r++)c[r]-=copies;turns++;start--; }
            }
        }
        int triples=0,singles=0,pairs=0;for(int v:c)if(v==3)triples++;else if(v==2)pairs++;else if(v==1)singles++;
        int wings=Math.min(triples,singles+pairs);return turns+triples+singles+pairs-wings;
    }
    private static final class Planner {
        final List<Rules.Move> moves;final HashMap<Long,Integer> memo=new HashMap<Long,Integer>();int budget;
        Planner(List<Rules.Move> m,int b){moves=m;budget=b;}
        int turns(int[] c){
            int total=Rules.size(c);if(total==0)return 0;
            if(Thread.currentThread().isInterrupted()||budget--<=0)return rough(c);
            long key=0;int first=-1;for(int r=0;r<15;r++){key|=(long)c[r]<<(r*3);if(first<0&&c[r]>0)first=r;}
            Integer prior=memo.get(key);if(prior!=null)return prior;int best=rough(c),tried=0;
            for(Rules.Move m:moves)if(m.count(first)>0&&m.fits(c)){
                if(m.size==total){best=1;break;}
                if(++tried>40)break;
                int score=1+turns(subtract(c,m));if(score<best)best=score;if(best<=2)break;
                if(budget<=0)break;
            }memo.put(key,best);return best;
        }
    }
}
