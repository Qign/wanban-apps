package tv.wanban.apps.cavetreasure;

import java.util.Arrays;

/** Turn rules and deterministic maps. All map randomness comes from an explicit seed. */
public final class CaveEngine {
    public static final int W=15, H=9, LIMIT=40, CAPACITY=6;
    public static final int TITLE=0, PLAY=1, ESCAPED=2, LOST=3;
    public static final int FLOOR=0, WALL=1, ROCK=2, RUBBLE=3, CRACK=4, SEALED=5;
    public static final int[] DX={0,1,0,-1}, DY={-1,0,1,0};
    public static final int[] VALUE={0,80,190,420}, WEIGHT={0,1,2,3};
    public static final String[] NAMES={"","金块","翡翠","红宝石"};
    public final int[] tiles=new int[W*H], loot=new int[W*H], threshold=new int[W*H];
    public final boolean[] visited=new boolean[W*H];
    public final int[] collected=new int[4];
    public int state=TITLE, x=1,y=4,facing=1,remaining=LIMIT,bag=0,weight=0,bombs=1,actions=0;
    public int digs=0,blasts=0,walks=0;
    public int commission,revision;
    public long seed;
    public int generationAttempts;
    public String message="带出来的，才算你的。", reason="";
    public CaveEngine(){ reset();state=TITLE; }
    public void reset(){reset(seed);}
    public void reset(long mapSeed){
        seed=mapSeed&0xffffffL;
        Arrays.fill(loot,0);Arrays.fill(threshold,0);Arrays.fill(visited,false);Arrays.fill(collected,0);
        generationAttempts=CaveMap.generate(seed,tiles,loot,threshold);
        commission=CaveCommission.select(seed,tiles,loot,threshold);revision++;
        x=1;y=4;facing=1;remaining=LIMIT;bag=weight=actions=digs=blasts=walks=0;bombs=1;state=PLAY;
        visited[index()]=true;reason="";message="先捡近处的金块，还是直奔深处？";
    }
    public String seedCode(){return String.format(java.util.Locale.ROOT,"%06X",seed);}
    public int index(){return y*W+x;}
    public boolean atEntrance(){return x==1&&y==4;}
    public boolean solid(int i){return i<0||i>=W*H||tiles[i]==WALL||tiles[i]==ROCK||tiles[i]==SEALED;}
    public int target(){return (y+DY[facing])*W+x+DX[facing];}
    public int stepCost(int i){return tiles[i]==RUBBLE?3:1;}
    public boolean move(int dir){
        if(state!=PLAY||dir<0||dir>3)return false;
        revision++;
        facing=dir;int nx=x+DX[dir],ny=y+DY[dir],i=ny*W+nx;
        if(nx<0||nx>=W||ny<0||ny>=H||solid(i)){
            message=i>=0&&i<tiles.length&&tiles[i]==ROCK?(bombs>0?"岩块挡路 · 按 OK 用炸药开近路（1 次）":"炸药已用完，这块岩石过不去。"):"这里走不通 · 转向和撞墙不扣行动";return false;
        }
        x=nx;y=ny;walks++;visited[i]=true;
        if(loot[i]>0)message=NAMES[loot[i]]+"值 "+VALUE[loot[i]]+" · 按 OK 挖取（1 次）";
        else if(tiles[i]==RUBBLE)message="穿过碎石，消耗 3 次行动。回程经过也一样。";
        else if(tiles[i]==CRACK)message="裂缝：剩余 "+threshold[i]+" 次时封死，别停在上面。";
        else message="每一步都算数。走回青绿色入口自动撤离。";
        advance(stepCost(i));return true;
    }
    public boolean confirm(){
        if(state!=PLAY)return false;
        revision++;
        int i=index(),type=loot[i];
        if(atEntrance()){escape();return true;}
        if(type>0){
            if(weight+WEIGHT[type]>CAPACITY){message="背包装不下了。宝物无法丢弃，带回去才算数。";return false;}
            boolean wasReady=commissionReady();
            bag+=VALUE[type];weight+=WEIGHT[type];collected[type]++;loot[i]=0;digs++;
            message="挖到"+NAMES[type]+" +"+VALUE[type]+" · 现在还不是你的，记得回家。";
            if(!wasReady&&commissionReady())message="委托宝物已集齐！安全撤离再领 +"+CaveCommission.REWARD[commission]+" 奖励。";
            advance(1);return true;
        }
        int t=target();
        if(t>=0&&t<W*H&&tiles[t]==ROCK){
            if(bombs==0){message="炸药已用完，试试另一条路。";return false;}
            bombs--;blasts++;tiles[t]=FLOOR;message="轰！岩块炸开了 · 近路已打通（消耗 1 次）";advance(1);return true;
        }
        message="脚下有宝物时 OK 挖取；面向岩块时 OK 爆破。";return false;
    }
    private void advance(int cost){
        int before=remaining;actions++;remaining=Math.max(0,remaining-cost);
        // Entrance wins on the final legal action; excess rubble cost never grants a free escape.
        if(atEntrance()&&cost<=before){escape();return;}
        boolean fell=false;
        for(int i=0;i<W*H;i++)if(tiles[i]==CRACK&&remaining<=threshold[i]){tiles[i]=SEALED;fell=true;}
        if(tiles[index()]==SEALED){lose("你脚下的裂缝塌了。下次看清裂缝上的封路数字。");return;}
        if(remaining==0){lose("行动用尽，整座矿洞塌方了。宝物没带出入口。");return;}
        if(fell)message="裂缝塌落！部分通道已封死，重新看一眼回程。";
    }
    private void escape(){state=ESCAPED;reason=bag>0?"这次带出来的，全是你的。":"空手安全回来。下一趟再试着带点宝物。";}
    private void lose(String why){state=LOST;reason=why;}
    public boolean commissionReady(){return CaveCommission.ready(commission,collected);}
    public int commissionBonus(){return state==ESCAPED&&commissionReady()?CaveCommission.REWARD[commission]:0;}
    public int banked(){return state==ESCAPED?bag+commissionBonus():0;}
    /** Earliest safe walking return, including rubble and FUTURE crack closures. Excludes unspent bombs. */
    public int returnCost(){
        int[] dist=new int[W*H];boolean[] done=new boolean[W*H];Arrays.fill(dist,999);dist[index()]=0;
        for(int n=0;n<W*H;n++){
            int u=-1;for(int i=0;i<dist.length;i++)if(!done[i]&&(u<0||dist[i]<dist[u]))u=i;
            if(u<0||dist[u]==999)return -1;
            if(u==4*W+1)return dist[u];done[u]=true;
            for(int d=0;d<4;d++){int xx=u%W+DX[d],yy=u/W+DY[d];if(xx<0||xx>=W||yy<0||yy>=H)continue;
                int v=yy*W+xx;if(solid(v))continue;int cost=dist[u]+stepCost(v);
                if(tiles[v]==CRACK&&remaining-cost<=threshold[v])continue;
                if(cost<dist[v])dist[v]=cost;
            }
        }return -1;
    }
    public int nextCollapse(){int v=0;for(int i=0;i<tiles.length;i++)if(tiles[i]==CRACK)v=Math.max(v,threshold[i]);return v;}
    public String actionLabel(){
        if(atEntrance())return "OK  空手撤离";
        if(loot[index()]>0)return weight+WEIGHT[loot[index()]]>CAPACITY?"背包空间不足":"OK  挖"+NAMES[loot[index()]]+" · 1 次";
        int t=target();if(t>=0&&t<W*H&&tiles[t]==ROCK)return bombs>0?"OK  炸开岩块 · 1 次":"炸药已用完";
        return "方向键探索矿洞";
    }
}
