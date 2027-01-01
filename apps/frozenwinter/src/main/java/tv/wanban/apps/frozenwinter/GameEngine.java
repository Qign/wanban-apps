package tv.wanban.apps.frozenwinter;

/** Deterministic rules shared by previews, human orders and both rivals. */
public final class GameEngine {
    public static final int TOWN_COUNT=12,COLS=4,ROWS=3,MAX_TURNS=10,WIN_TOWNS=8,MAX_TROOPS=12;
    public static final int BUILD_COST=3,BUILD_MAX_PER_TURN=2,OWNER_PLAYER=0,OWNER_AI1=1,OWNER_AI2=2,OWNER_COUNT=3;
    public static final int OIL=0,FACTORY=1,FORT=2,STEADY=0,RUSH=1,FLANK=2;
    public static final String[] SCENARIOS={"西关起兵","南营集结","东岸突围"};
    public static final String[] SCENARIO_INFO={"西北起兵，守河待冬","南境集结，争夺粮营","东岸出发，借冰道突围"};
    public static final String[] FACTIONS={"我军","敌军","三方军"},TACTICS={"稳进","强攻","迂回"};
    public static final String[] TOWN_NAMES={"西关","北寨","东津","河口","西营","雄州","霸州","东垒","南营","柳堡","渡口","南寨"};
    public static final int[] TYPES={OIL,FACTORY,FORT,OIL,FORT,OIL,FACTORY,FORT,FACTORY,FORT,OIL,FORT};
    public static final int[] TOWN_X={144,324,598,782,170,366,605,790,130,326,605,797};
    public static final int[] TOWN_Y={246,215,245,221,376,380,382,378,515,521,519,513};
    private static final int[] INITIAL={0,0,1,1,0,0,1,1,2,2,2,2};
    public final int[] owner=new int[12],troops=new int[12],scrap=new int[3],fuel=new int[3];
    public final boolean[] builtAt=new boolean[12];
    public final String[] reports=new String[32];
    public int turn,attacksLeft,attacksUsed,marchLeft,buildLeft,cursor,selected=-1,phase,winner=-1,aiIndex,scenario;
    public int captured,lost,orders,lastFrom=-1,lastTo=-1,revision,actionRevision;
    public boolean winter,coalition,regular;
    public String resultReason="",notice="";
    public void reset(){reset(0);}
    public void reset(int layout){reset(layout,false);}
    public void reset(int layout,boolean longGame){
        regular=longGame;
        scenario=Math.floorMod(layout,3);
        for(int i=0;i<12;i++){
            int source=scenario==1?(2-row(i))*4+col(i):scenario==2?row(i)*4+3-col(i):i;
            owner[i]=INITIAL[source];troops[i]=TYPES[i]==FORT?2:3;builtAt[i]=false;
        }
        for(int o=0;o<3;o++){scrap[o]=9;fuel[o]=5;}
        for(int i=0;i<reports.length;i++)reports[i]="";
        turn=1;phase=0;winner=-1;winter=false;coalition=false;aiIndex=0;
        attacksLeft=2;attacksUsed=0;marchLeft=2;buildLeft=2;selected=-1;
        captured=lost=orders=0;actionRevision=0;lastFrom=lastTo=-1;resultReason="";
        cursor=scenario==2?6:5;
        notice="选中己城后，方向键指向邻城。原地再按 OK 补兵。";
        report(SCENARIOS[scenario]+(regular?"：占8城获胜，十回合后可结算":"：占8城，或十回合后领先"));
    }
    public static int row(int i){return i/4;}
    public static int col(int i){return i%4;}
    public static boolean valid(int i){return i>=0&&i<12;}
    public static boolean adjacent(int a,int b){return valid(a)&&valid(b)&&Math.abs(row(a)-row(b))+Math.abs(col(a)-col(b))==1;}
    public boolean linked(int a,int b){return adjacent(a,b)||(winter&&((a==1&&b==6)||(a==6&&b==1)));}
    public int countTowns(int own){int n=0;for(int o:owner)if(o==own)n++;return n;}
    public int totalTroops(int own){int n=0;for(int i=0;i<12;i++)if(owner[i]==own)n+=troops[i];return n;}
    public int countType(int own,int type){int n=0;for(int i=0;i<12;i++)if(owner[i]==own&&TYPES[i]==type)n++;return n;}
    public int attacksPerTurn(){return winter?3:2;}
    public int scrapIncome(int own){return countTowns(own)+countType(own,FACTORY);}
    public int fuelIncome(int own){return countTowns(own)==0?0:1+countType(own,OIL);}
    public String typeName(int town){return TYPES[town]==OIL?"粮仓":TYPES[town]==FACTORY?"军营":"关隘";}
    public String typeInfo(int town){return TYPES[town]==OIL?"每回合额外 +1 军粮":TYPES[town]==FACTORY?"每回合 +1 军资、驻军 +1":"防守 +2，迂回可绕过";}
    public int attackCost(int used,int tactic){return (winter?(used+1)/2:used+1)+(tactic==FLANK?1:0);}
    public int sent(int from){return Math.max(0,troops[from]-1);}
    public int attackPower(int from,int to,int tactic){
        return sent(from)+(tactic==RUSH?2:0);
    }
    public int defensePower(int to,int tactic){return troops[to]+(TYPES[to]==FORT&&tactic!=FLANK&&troops[to]>0?2:0);}
    public boolean wouldWin(int from,int to,int tactic){return sent(from)>0&&attackPower(from,to,tactic)>defensePower(to,tactic);}
    public int survivors(int from,int to,int tactic){
        // Force helps breach the line, never creates extra soldiers.
        return Math.max(1,sent(from)-defensePower(to,tactic)-(tactic==RUSH?1:0));
    }
    public int recommended(int from,int to){
        int best=-1,score=Integer.MIN_VALUE;
        for(int t=0;t<3;t++){
            if(!attackBlock(from,to,t).isEmpty())continue;
            int value=wouldWin(from,to,t)?100+survivors(from,to,t)*4-attackCost(attacksUsed,t)
                    :attackPower(from,to,t)-defensePower(to,t);
            if(value>score){score=value;best=t;}
        }
        return best;
    }
    public boolean hasOrders(){
        for(int i=0;i<12;i++)if(owner[i]==0){
            if(buildBlock(i).isEmpty())return true;
            for(int k=0;k<12;k++)if(linked(i,k)&&(canAttack(i,k)||marchBlock(i,k,1).isEmpty()))return true;
        }
        return false;
    }
    public int failedLoss(int from,int to,int tactic){
        int gap=Math.max(0,defensePower(to,tactic)-attackPower(from,to,tactic));
        return Math.min(sent(from),Math.max(1,1+gap/2+(tactic==RUSH?1:0)));
    }
    public int defenderLoss(int from,int to){return Math.min(troops[to],sent(from)/3);}
    public String attackBlock(int from,int to,int tactic){
        if(phase!=0)return "等待敌方行动结束";
        if(!valid(from)||!valid(to)||owner[from]!=0||owner[to]==0||!linked(from,to))return "请选择相连的敌城";
        if(tactic<0||tactic>2)return "请选择战术";
        if(sent(from)<1)return "至少2兵出征，原城需留1兵";
        if(attacksLeft<=0)return "本回合攻击次数已用完";
        if(fuel[0]<attackCost(attacksUsed,tactic))return "本次出征军粮不足";
        return "";
    }
    public boolean canAttack(int from,int to){return attackBlock(from,to,RUSH).isEmpty();}
    public boolean attack(int from,int to){return attack(from,to,RUSH);}
    public boolean attack(int from,int to,int tactic){
        if(!attackBlock(from,to,tactic).isEmpty())return false;
        fuel[0]-=attackCost(attacksUsed,tactic);attacksUsed++;attacksLeft--;orders++;
        boolean win=resolve(from,to,tactic);selected=-1;checkVictory();return win;
    }
    private boolean resolve(int from,int to,int tactic){
        int attacker=owner[from],defender=owner[to];boolean win=wouldWin(from,to,tactic);
        if(win){
            String battle=TOWN_NAMES[from]+"("+troops[from]+") "+TACTICS[tactic]+"夺下"+TOWN_NAMES[to]+"("+troops[to]+")";
            int remain=survivors(from,to,tactic);troops[from]=1;owner[to]=attacker;troops[to]=remain;
            if(attacker==0)captured++;if(defender==0){lost++;lostTowns+=TOWN_NAMES[to]+" ";}
            report(FACTIONS[attacker]+" · "+battle+"，余"+remain+"兵");
        }else{
            int wear=defenderLoss(from,to),loss=failedLoss(from,to,tactic);
            troops[from]-=loss;troops[to]-=wear;
            report(FACTIONS[attacker]+"攻"+TOWN_NAMES[to]+"受阻，损"+loss+"兵，守方损"+wear+"兵");
        }
        lastFrom=from;lastTo=to;actionRevision++;
        if(!coalition&&regular&&countTowns(0)>=7){coalition=true;notice="联盟形成：两军开始优先围攻我军";report("两军结盟！开始优先攻击我军");}
        return win;
    }
    public String buildBlock(int town){
        if(phase!=0)return "等待敌方行动结束";
        if(!valid(town)||owner[town]!=0)return "只能增援己方城镇";
        if(troops[town]>=MAX_TROOPS)return "驻军已达12兵上限";
        if(builtAt[town])return "本城本回合已增援";
        if(buildLeft<=0)return "本回合增援次数已用完";
        if(scrap[0]<BUILD_COST)return "军资不足，需要3军资";
        return "";
    }
    public boolean buildTroop(int town){
        if(!buildBlock(town).isEmpty())return false;
        int n=Math.min(2,MAX_TROOPS-troops[town]);troops[town]+=n;scrap[0]-=BUILD_COST;builtAt[town]=true;buildLeft--;orders++;
        report(TOWN_NAMES[town]+"增援 +"+n+"兵，消耗3军资");return true;
    }
    public String marchBlock(int from,int to,int amount){
        if(phase!=0)return "等待敌方行动结束";
        if(!valid(from)||!valid(to)||from==to||owner[from]!=0||owner[to]!=0||!linked(from,to))return "请选择相连的己方城镇";
        if(marchLeft<=0)return "本回合调兵次数已用完";
        if(amount<=0||amount>=troops[from])return "原城至少保留1兵";
        if(troops[to]+amount>MAX_TROOPS)return "目标驻军最多12兵";
        return "";
    }
    public boolean march(int from,int to){return march(from,to,1);}
    public boolean march(int from,int to,int amount){
        if(!marchBlock(from,to,amount).isEmpty())return false;
        troops[from]-=amount;troops[to]+=amount;marchLeft--;orders++;lastFrom=from;lastTo=to;actionRevision++;
        report(TOWN_NAMES[from]+"向"+TOWN_NAMES[to]+"调兵"+amount+"人");selected=-1;return true;
    }
    public int marchAmount(int from,int to,int option){
        int available=Math.min(Math.max(0,troops[from]-1),MAX_TROOPS-troops[to]);
        return option==0?Math.min(1,available):option==1?Math.min(troops[from]/2,available):available;
    }
    public boolean distinctMarch(int from,int to,int option){
        return option==1||marchAmount(from,to,option)!=marchAmount(from,to,1);
    }
    public boolean threatened(int town){
        if(owner[town]!=0)return false;
        for(int i=0;i<12;i++)if(owner[i]!=0&&linked(i,town))for(int t=0;t<3;t++)
            if(fuel[owner[i]]>=attackCost(0,t)&&wouldWin(i,town,t))return true;
        return false;
    }
    public boolean takeable(int from,int to){
        if(!valid(from)||!valid(to)||owner[to]==0||!linked(from,to))return false;
        for(int t=0;t<3;t++)if(attackBlock(from,to,t).isEmpty()&&wouldWin(from,to,t))return true;
        return false;
    }
    private String lostTowns="";
    public void endPlayerTurn(){if(phase==0){lostTowns="";selected=-1;phase=1;aiIndex=0;notice="敌军行动中，返回暂停";}}
    public boolean aiStep(){
        if(phase!=1||aiIndex>=4)return false;
        int own=aiIndex<2?1:2,step=aiIndex%2;
        if(step==0)aiBuild(own);else aiAttack(own);
        aiIndex++;checkVictory();return phase==1&&aiIndex<4;
    }
    private void aiBuild(int own){
        if(scrap[own]>=BUILD_COST){
            int best=-1,score=-999;
            for(int i=0;i<12;i++)if(owner[i]==own&&!builtAt[i]&&troops[i]<MAX_TROOPS){
                int s=(front(i)?20:0)-troops[i]+(own==2&&TYPES[i]==FORT?5:0);
                if(s>score){score=s;best=i;}
            }
            if(best>=0){
                int before=troops[best];
                troops[best]=Math.min(MAX_TROOPS,before+2);scrap[own]-=BUILD_COST;builtAt[best]=true;
                report(FACTIONS[own]+"增援"+TOWN_NAMES[best]+" "+before+" → "+troops[best]+"兵");
                return;
            }
        }
        report(FACTIONS[own]+"未增援");
    }
    private void aiAttack(int own){
        int from=-1,to=-1,tactic=0,best=-999;
        for(int i=0;i<12;i++)if(owner[i]==own&&troops[i]>1)for(int j=0;j<12;j++)if(owner[j]!=own&&linked(i,j))for(int t=0;t<3;t++){
            int cost=attackCost(0,t);
            // Target preference never replaces the actual combat check.
            if(fuel[own]<cost||!wouldWin(i,j,t))continue;
            int s=survivors(i,j,t)*2-cost+(coalition&&owner[j]==0?20:0);
            if(own==1&&TYPES[j]==OIL)s+=8;if(own==2&&TYPES[j]==FORT)s+=8;
            if(s>best){best=s;from=i;to=j;tactic=t;}
        }
        if(from<0){report(FACTIONS[own]+"暂缓进攻，等待战机");return;}
        fuel[own]-=attackCost(0,tactic);resolve(from,to,tactic);
    }
    private boolean front(int town){for(int j=0;j<12;j++)if(owner[j]!=owner[town]&&linked(town,j))return true;return false;}
    /** Move one adjacent step through friendly territory, never across an enemy town. */
    public void autoAdvance(int own){
        boolean[] received=new boolean[12];
        for(int i=0;i<12;i++)if(owner[i]==own&&troops[i]>1&&!front(i)&&!received[i]){
            int[] distance=new int[12];for(int j=0;j<12;j++)distance[j]=99;
            for(int j=0;j<12;j++)if(owner[j]==own&&front(j))distance[j]=0;
            for(int pass=0;pass<12;pass++)for(int a=0;a<12;a++)if(owner[a]==own)
                for(int b=0;b<12;b++)if(owner[b]==own&&linked(a,b))distance[a]=Math.min(distance[a],distance[b]+1);
            int best=-1;
            for(int j=0;j<12;j++)if(owner[j]==own&&linked(i,j)&&distance[j]<distance[i]&&troops[j]<MAX_TROOPS)
                if(best<0||distance[j]<distance[best])best=j;
            if(best>=0){troops[i]--;troops[best]++;received[best]=true;}
        }
    }
    public void endAiTurn(){
        if(phase!=1||aiIndex<4)return;
        checkVictory();if(phase==2)return;
        if(!regular&&turn>=MAX_TURNS){settle("十回合结束");return;}
        for(int own=0;own<3;own++)autoAdvance(own);
        turn++;winter=turn%2==0;
        for(int own=0;own<3;own++){scrap[own]+=scrapIncome(own);fuel[own]+=fuelIncome(own);}
        for(int i=0;i<12;i++){builtAt[i]=false;if(TYPES[i]==FACTORY)troops[i]=Math.min(MAX_TROOPS,troops[i]+1);}
        attacksLeft=attacksPerTurn();attacksUsed=0;marchLeft=2;buildLeft=2;phase=0;selected=-1;
        notice=(winter?"寒潮 · 冰道开放":"解冻 · 冰道关闭")+"    军资 +"+scrapIncome(0)+"    军粮 +"+fuelIncome(0)
                +"    "+(lostTowns.isEmpty()?"未失城":"失守 "+lostTowns)+"    军营补充驻军";
        report("第"+turn+"回合  "+notice);
    }
    private int compare(int a,int b){int d=countTowns(a)-countTowns(b);return d!=0?d:totalTroops(a)-totalTroops(b);}
    public boolean canSettle(){return regular&&turn>MAX_TURNS&&phase==0;}
    public boolean settleRegular(){if(!canSettle())return false;settle("主动按战况结算");return true;}
    private void settle(String reason){
        int best=0;boolean tie=false;
        for(int own=1;own<3;own++){int cmp=compare(own,best);if(cmp>0){best=own;tie=false;}else if(cmp==0)tie=true;}
        winner=tie?-1:best;phase=2;selected=-1;resultReason=reason+"：先比城数，再比总兵力";
    }
    public void checkVictory(){
        if(phase==2)return;
        for(int own=0;own<3;own++)if(countTowns(own)>=WIN_TOWNS){phase=2;winner=own;resultReason=FACTIONS[own]+"控制8座城镇";return;}
        if(countTowns(0)==0){phase=2;winner=compare(1,2)>=0?1:2;resultReason="我军失去全部城镇";}
    }
    public void report(String text){for(int i=reports.length-1;i>0;i--)reports[i]=reports[i-1];reports[0]=text;revision++;}
}
