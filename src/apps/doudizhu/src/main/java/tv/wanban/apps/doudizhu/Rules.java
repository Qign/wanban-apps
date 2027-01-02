package tv.wanban.apps.doudizhu;

import java.util.ArrayList;
import java.util.List;

/** Shared authority for human input, generated moves, hints and persisted tricks. */
public final class Rules {
    public static final int SINGLE=1, PAIR=2, TRIPLE=3, TRIPLE_SINGLE=4, TRIPLE_PAIR=5,
            STRAIGHT=6, PAIR_RUN=7, PLANE=8, PLANE_SINGLE=9, PLANE_PAIR=10,
            FOUR_SINGLE=11, FOUR_PAIR=12, BOMB=13, ROCKET=14;
    public static final String[] RANK={"3","4","5","6","7","8","9","10","J","Q","K","A","2","小王","大王"};
    private static final String[] NAMES={"","单张","对子","三张","三带一","三带一对","顺子","连对","飞机","飞机带单","飞机带对","四带二","四带两对","炸弹","王炸"};
    private Rules() {}
    public static final class Move {
        public final int type, high, span, size;
        private final int[] cards;
        public final String label;
        Move(int type,int high,int span,int[] counts) {
            this.type=type; this.high=high; this.span=span; cards=counts.clone();
            int n=0; for(int v:cards)n+=v; size=n; label=NAMES[type];
        }
        public int count(int rank){return cards[rank];}
        public int[] counts(){return cards.clone();}
        public boolean fits(int[] hand){for(int i=0;i<15;i++)if(cards[i]>hand[i])return false;return true;}
    }
    public static int rank(int card){return card<52?card/4:card-39;}
    public static int[] counts(long mask){int[] c=new int[15];for(int i=0;i<54;i++)if((mask&(1L<<i))!=0)c[rank(i)]++;return c;}
    public static int size(int[] c){int n=0;for(int v:c)n+=v;return n;}
    public static boolean beats(Move m,Move target){
        if(m==null)return false; if(target==null)return true;
        if(m.type==ROCKET)return target.type!=ROCKET;
        if(target.type==ROCKET)return false;
        if(m.type==BOMB&&target.type!=BOMB)return true;
        return m.type==target.type&&m.span==target.span&&m.size==target.size&&m.high>target.high;
    }
    /** Allocation-free existence check for the acting player's pass announcement. */
    public static boolean hasResponse(int[] hand,Move target){
        if(target==null){for(int n:hand)if(n>0)return true;return false;}
        if(target.type==ROCKET)return false;
        if(hand[13]>0&&hand[14]>0)return true;
        for(int r=0;r<13;r++)if(hand[r]>=4&&(target.type!=BOMB||r>target.high))return true;
        if(target.type==BOMB)return false;
        int type=target.type;
        if(type==STRAIGHT||type==PAIR_RUN||type==PLANE||type==PLANE_SINGLE||type==PLANE_PAIR){
            int copies=type==STRAIGHT?1:type==PAIR_RUN?2:3;
            for(int high=target.high+1;high<12;high++){
                int low=high-target.span+1;if(low<0)continue;boolean fits=true;
                for(int r=low;r<=high;r++)if(hand[r]<copies){fits=false;break;}
                if(!fits)continue;
                if(type==PLANE_SINGLE||type==PLANE_PAIR){
                    int groups=0,need=type==PLANE_PAIR?2:1;
                    for(int r=0;r<15;r++)if((r<low||r>high)&&hand[r]>=need)groups++;
                    if(type==PLANE_SINGLE&&hand[13]>0&&hand[14]>0)groups--;
                    if(groups<target.span)continue;
                }
                return true;
            }
            return false;
        }
        int copies=type==SINGLE?1:type==PAIR?2:(type==FOUR_SINGLE||type==FOUR_PAIR)?4:3;
        for(int main=target.high+1;main<15;main++){
            if(hand[main]<copies)continue;
            if(type==SINGLE||type==PAIR||type==TRIPLE)return true;
            int singles=0,pairs=0;
            for(int r=0;r<15;r++)if(r!=main){singles+=hand[r];if(hand[r]>=2)pairs++;}
            if(type==TRIPLE_SINGLE&&singles>=1||type==TRIPLE_PAIR&&pairs>=1||type==FOUR_PAIR&&pairs>=2)return true;
            if(type==FOUR_SINGLE&&singles>=2&&!(singles==2&&hand[13]>0&&hand[14]>0))return true;
        }
        return false;
    }
    public static Move identify(int[] c,Move target){
        if(c==null||c.length!=15)return null;
        int n=0;for(int i=0;i<15;i++){if(c[i]<0||c[i]>(i<13?4:1))return null;n+=c[i];}
        if(n==0||n>20)return null;
        List<Move> options=new ArrayList<Move>();
        if(n==2&&c[13]==1&&c[14]==1)options.add(new Move(ROCKET,14,1,c));
        for(int r=14;r>=0;r--){
            if(c[r]==n&&n<=4)options.add(new Move(n==4?BOMB:n,r,1,c));
            if(c[r]==3&&n==4)options.add(new Move(TRIPLE_SINGLE,r,1,c));
            if(c[r]==3&&n==5&&otherGroups(c,r,r,2,1,false))options.add(new Move(TRIPLE_PAIR,r,1,c));
            if(c[r]==4&&n==6&&!(c[13]>0&&c[14]>0))options.add(new Move(FOUR_SINGLE,r,1,c));
            if(c[r]==4&&n==8&&otherGroups(c,r,r,2,2,false))options.add(new Move(FOUR_PAIR,r,1,c));
        }
        for(int copies=1;copies<=3;copies++){
            int min=copies==1?5:copies==2?3:2;
            for(int len=min;len<=12;len++)for(int start=0;start+len<=12;start++){
                boolean ok=true;for(int r=start;r<start+len;r++)if(c[r]!=copies)ok=false;
                if(!ok)continue;
                if(n==copies*len&&otherGroups(c,start,start+len-1,1,0,false))
                    options.add(new Move(copies==1?STRAIGHT:copies==2?PAIR_RUN:PLANE,start+len-1,len,c));
                if(copies==3&&n==4*len&&otherGroups(c,start,start+len-1,1,len,true))
                    options.add(new Move(PLANE_SINGLE,start+len-1,len,c));
                if(copies==3&&n==5*len&&otherGroups(c,start,start+len-1,2,len,false))
                    options.add(new Move(PLANE_PAIR,start+len-1,len,c));
            }
        }
        // Same deterministic preference is used for lead preview and actual submission.
        for(Move m:options)if(target==null||beats(m,target))return m;
        return null;
    }
    private static boolean otherGroups(int[] c,int low,int high,int copies,int groups,boolean noTwoJokers){
        int found=0;for(int i=0;i<15;i++)if(i<low||i>high){if(c[i]!=0){if(c[i]!=copies)return false;found++;}}
        return found==groups&&(!noTwoJokers||c[13]==0||c[14]==0);
    }
    public static List<Move> generate(int[] hand,Move target){
        if(hand.length!=15)throw new IllegalArgumentException("rank counts");
        Generator g=new Generator(hand,target);return g.run();
    }
    private static final class Generator {
        final int[] hand, c=new int[15];final Move target;final List<Move> out=new ArrayList<Move>();
        int attachType,attachHigh,attachSpan;
        Generator(int[] h,Move t){hand=h;target=t;}
        void emit(int type,int high,int span){
            if(target!=null&&type!=ROCKET&&type!=BOMB&&(type!=target.type||span!=target.span||high<=target.high))return;
            Move m=new Move(type,high,span,c);if(beats(m,target))out.add(m);
        }
        List<Move> run(){
            for(int r=0;r<15;r++)for(int n=1;n<=Math.min(hand[r],4);n++){
                c[r]=n;emit(n==4?BOMB:n,r,1);
                if(n==3){
                    for(int s=0;s<15;s++)if(s!=r){
                        if(hand[s]>0){c[s]=1;emit(TRIPLE_SINGLE,r,1);c[s]=0;}
                        if(hand[s]>1){c[s]=2;emit(TRIPLE_PAIR,r,1);c[s]=0;}
                    }
                }
                if(n==4){
                    for(int a=0;a<15;a++)if(a!=r&&hand[a]>0)for(int b=a;b<15;b++)if(b!=r&&hand[b]>(a==b?1:0)){
                        if(a==13&&b==14)continue;c[a]++;c[b]++;emit(FOUR_SINGLE,r,1);c[a]--;c[b]--;
                    }
                    for(int a=0;a<13;a++)if(a!=r&&hand[a]>=2)for(int b=a+1;b<13;b++)if(b!=r&&hand[b]>=2){
                        c[a]=c[b]=2;emit(FOUR_PAIR,r,1);c[a]=c[b]=0;
                    }
                }
                c[r]=0;
            }
            if(hand[13]>0&&hand[14]>0){c[13]=c[14]=1;emit(ROCKET,14,1);c[13]=c[14]=0;}
            for(int copies=1;copies<=3;copies++)for(int start=0;start<12;start++){
                for(int end=start;end<12&&hand[end]>=copies;end++){
                    c[end]=copies;int len=end-start+1;
                    if(len>=(copies==1?5:copies==2?3:2)){
                        emit(copies==1?STRAIGHT:copies==2?PAIR_RUN:PLANE,end,len);
                        if(copies==3){
                            attachHigh=end;attachSpan=len;attachType=PLANE_SINGLE;attachments(start,end,0,len,1);
                            attachType=PLANE_PAIR;attachments(start,end,0,len,2);
                        }
                    }
                }
                for(int i=0;i<15;i++)c[i]=0;
            }
            return out;
        }
        void attachments(int low,int high,int from,int left,int copies){
            if(left==0){if(copies==1&&c[13]>0&&c[14]>0)return;emit(attachType,attachHigh,attachSpan);return;}
            for(int i=from;i<15;i++)if((i<low||i>high)&&hand[i]>=copies){
                c[i]=copies;attachments(low,high,i+1,left-1,copies);c[i]=0;
            }
        }
    }
}
