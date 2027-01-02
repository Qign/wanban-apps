package tv.wanban.apps.familykit;

import java.util.Random;

/** Bounded, platform-independent tool state. A stopped session never advances time. */
public final class FamilyTools {
    public static final int MAX_TIMER_SECONDS=5999, MAX_SCORE=999, MAX_LAPS=8, MAX_LOT_SIZE=99;
    public static final long MAX_WATCH_MS=359999990L;
    public static final int[] TARGETS={0,11,21,50,100};
    public static final String[] MEALS={"番茄鸡蛋面","土豆炖牛肉","香菇滑鸡饭","饺子","青椒肉丝","咖喱鸡饭","蒸鱼配米饭","西兰花炒虾仁","麻婆豆腐","香煎鸡腿","菌菇汤面","南瓜小米粥"};
    private final Random random;
    public int timerSeconds=900, scoreA,scoreB,targetIndex=1,lotSize=6,lotCount,lotResult,diceCount=1,diceRolls,mealMask=4095,mealResult=-1,lapCount;
    public long remainingMs=900000,watchMs;
    public boolean timerRunning,watchRunning,timerDone;
    public final long[] laps=new long[MAX_LAPS];
    public final int[] drawn=new int[MAX_LOT_SIZE],dice=new int[4];
    private final int[] historyTeam=new int[64],historyValue=new int[64];
    private int historyCount;
    private long lastNow,displayTimer=-1,displayWatch=-1;
    private boolean clockSet;
    public int revision,saveRevision;

    public FamilyTools(){this(new Random());}
    public FamilyTools(Random random){this.random=random;}
    public void changed(){revision++;saveRevision++;}
    public void tick(long now){
        if(!clockSet){lastNow=now;clockSet=true;return;}
        if(now<lastNow)return;
        long delta=now-lastNow;lastNow=now;
        if(timerRunning){remainingMs=delta>=remainingMs?0:remainingMs-delta;if(remainingMs==0){timerRunning=false;timerDone=true;changed();}}
        if(watchRunning){watchMs=delta>=MAX_WATCH_MS-watchMs?MAX_WATCH_MS:watchMs+delta;if(watchMs==MAX_WATCH_MS){watchRunning=false;changed();}}
        long t=(remainingMs+999)/1000,w=watchMs/100;
        if(t!=displayTimer||w!=displayWatch){displayTimer=t;displayWatch=w;revision++;}
    }
    public void rebase(long now){lastNow=now;clockSet=true;}
    public void suspend(long now){tick(now);if(timerRunning||watchRunning){timerRunning=watchRunning=false;changed();}}
    public void configureTimer(int seconds){
        timerSeconds=Math.max(1,Math.min(MAX_TIMER_SECONDS,seconds));remainingMs=timerSeconds*1000L;timerRunning=false;timerDone=false;changed();
    }
    public void toggleTimer(long now){tick(now);if(remainingMs==0){remainingMs=timerSeconds*1000L;timerDone=false;}timerRunning=!timerRunning;rebase(now);changed();}
    public void resetTimer(){remainingMs=timerSeconds*1000L;timerRunning=false;timerDone=false;changed();}
    public void toggleWatch(long now){tick(now);if(watchMs==MAX_WATCH_MS)return;watchRunning=!watchRunning;rebase(now);changed();}
    public void lap(){if(!watchRunning)return;if(lapCount==MAX_LAPS){System.arraycopy(laps,1,laps,0,MAX_LAPS-1);lapCount--;}laps[lapCount++]=watchMs;changed();}
    public void resetWatch(){if(watchRunning)return;watchMs=0;lapCount=0;for(int i=0;i<MAX_LAPS;i++)laps[i]=0;changed();}
    public boolean adjustScore(int team,int delta){
        int old=team==0?scoreA:scoreB,next=Math.max(0,Math.min(MAX_SCORE,old+delta));if(old==next)return false;
        if(historyCount==64){System.arraycopy(historyTeam,1,historyTeam,0,63);System.arraycopy(historyValue,1,historyValue,0,63);historyCount--;}
        historyTeam[historyCount]=team;historyValue[historyCount++]=old;if(team==0)scoreA=next;else scoreB=next;changed();return true;
    }
    public boolean canUndo(){return historyCount>0;}
    public boolean undo(){if(historyCount==0)return false;int i=--historyCount;if(historyTeam[i]==0)scoreA=historyValue[i];else scoreB=historyValue[i];changed();return true;}
    public void resetScores(){scoreA=scoreB=historyCount=0;changed();}
    public void cycleTarget(){targetIndex=(targetIndex+1)%TARGETS.length;changed();}
    public void setLotSize(int size){int n=Math.max(2,Math.min(MAX_LOT_SIZE,size));if(n!=lotSize){lotSize=n;resetLot();}}
    public void resetLot(){lotCount=lotResult=0;for(int i=0;i<drawn.length;i++)drawn[i]=0;changed();}
    public int drawLot(){
        int left=lotSize-lotCount;if(left==0)return 0;int index=random.nextInt(left),value=0;
        for(int n=1;n<=lotSize;n++){boolean used=false;for(int j=0;j<lotCount;j++)if(drawn[j]==n){used=true;break;}if(!used&&index--==0){value=n;break;}}
        drawn[lotCount++]=lotResult=value;changed();return value;
    }
    public void setDiceCount(int n){int next=Math.max(1,Math.min(4,n));if(next!=diceCount){diceCount=next;diceRolls=0;for(int i=0;i<4;i++)dice[i]=0;changed();}}
    public void rollDice(){for(int i=0;i<diceCount;i++)dice[i]=1+random.nextInt(6);diceRolls=Math.min(999999,diceRolls+1);changed();}
    public int diceTotal(){int n=0;for(int i=0;i<diceCount;i++)n+=dice[i];return n;}
    public int mealCount(){return Integer.bitCount(mealMask);}
    public boolean toggleMeal(int i){if(i<0||i>=MEALS.length)return false;int next=mealMask^(1<<i);if(next==0)return false;mealMask=next;if(mealResult>=0&&(mealMask&(1<<mealResult))==0)mealResult=-1;changed();return true;}
    public void allMeals(){mealMask=4095;changed();}
    public int chooseMeal(){
        int count=mealCount(),skip=count>1?mealResult:-1,n=random.nextInt(count-(skip>=0?1:0));
        for(int i=0;i<MEALS.length;i++)if((mealMask&(1<<i))!=0&&i!=skip&&n--==0){mealResult=i;changed();return i;}return -1;
    }
    public String save(){
        StringBuilder s=new StringBuilder(512);s.append("FK2|").append(timerSeconds).append('|').append(remainingMs).append('|').append(timerDone?1:0).append('|').append(watchMs).append('|').append(scoreA).append('|').append(scoreB).append('|').append(targetIndex).append('|').append(lotSize).append('|').append(lotCount).append('|').append(lotResult).append('|').append(diceCount).append('|').append(diceRolls).append('|').append(mealMask).append('|').append(mealResult).append('|').append(lapCount);
        for(long lap:laps)s.append('|').append(lap);for(int n:drawn)s.append('|').append(n);for(int n:dice)s.append('|').append(n);
        return s.toString();
    }
    public boolean restore(String value){
        if(value==null||value.length()>2048)return false;
        try{
            String[] p=value.split("\\|",-1);
            boolean legacy=p.length==58&&p[0].equals("FK1");
            if(!legacy&&(p.length!=127||!p[0].equals("FK2")))return false;
            int storedLots=legacy?30:MAX_LOT_SIZE;
            FamilyTools candidate=new FamilyTools(new Random(0));int i=1;
            candidate.timerSeconds=integer(p[i++],1,MAX_TIMER_SECONDS);candidate.remainingMs=number(p[i++],0,candidate.timerSeconds*1000L);candidate.timerDone=integer(p[i++],0,1)==1;
            if(candidate.timerDone!=(candidate.remainingMs==0))return false;
            candidate.watchMs=number(p[i++],0,MAX_WATCH_MS);candidate.scoreA=integer(p[i++],0,999);candidate.scoreB=integer(p[i++],0,999);candidate.targetIndex=integer(p[i++],0,4);
            candidate.lotSize=integer(p[i++],2,storedLots);candidate.lotCount=integer(p[i++],0,candidate.lotSize);candidate.lotResult=integer(p[i++],0,candidate.lotSize);candidate.diceCount=integer(p[i++],1,4);candidate.diceRolls=integer(p[i++],0,999999);
            candidate.mealMask=integer(p[i++],1,4095);candidate.mealResult=integer(p[i++],-1,11);if(candidate.mealResult>=0&&(candidate.mealMask&(1<<candidate.mealResult))==0)return false;
            candidate.lapCount=integer(p[i++],0,MAX_LAPS);long previous=0;for(int j=0;j<MAX_LAPS;j++){candidate.laps[j]=number(p[i++],0,candidate.watchMs);if(j<candidate.lapCount){if(candidate.laps[j]<previous)return false;previous=candidate.laps[j];}else if(candidate.laps[j]!=0)return false;}
            boolean[] used=new boolean[MAX_LOT_SIZE+1];for(int j=0;j<storedLots;j++){int n=integer(p[i++],0,candidate.lotSize);candidate.drawn[j]=n;if(j<candidate.lotCount){if(n==0||used[n])return false;used[n]=true;}else if(n!=0)return false;}
            if(candidate.lotResult!=(candidate.lotCount==0?0:candidate.drawn[candidate.lotCount-1]))return false;
            for(int j=0;j<4;j++){candidate.dice[j]=integer(p[i++],0,6);if(j<candidate.diceCount&&candidate.diceRolls>0&&candidate.dice[j]==0)return false;if(candidate.diceRolls==0&&candidate.dice[j]!=0)return false;if(j>=candidate.diceCount&&candidate.dice[j]!=0)return false;}
            timerSeconds=candidate.timerSeconds;remainingMs=candidate.remainingMs;timerDone=candidate.timerDone;watchMs=candidate.watchMs;scoreA=candidate.scoreA;scoreB=candidate.scoreB;targetIndex=candidate.targetIndex;lotSize=candidate.lotSize;lotCount=candidate.lotCount;lotResult=candidate.lotResult;diceCount=candidate.diceCount;diceRolls=candidate.diceRolls;mealMask=candidate.mealMask;mealResult=candidate.mealResult;lapCount=candidate.lapCount;
            System.arraycopy(candidate.laps,0,laps,0,8);System.arraycopy(candidate.drawn,0,drawn,0,MAX_LOT_SIZE);System.arraycopy(candidate.dice,0,dice,0,4);
            historyCount=0;timerRunning=watchRunning=false;clockSet=false;changed();return true;
        }catch(IllegalArgumentException ex){return false;}
    }
    private static int integer(String s,int min,int max){return (int)number(s,min,max);}
    private static long number(String s,long min,long max){long n=Long.parseLong(s);if(n<min||n>max)throw new IllegalArgumentException("range");return n;}
}
