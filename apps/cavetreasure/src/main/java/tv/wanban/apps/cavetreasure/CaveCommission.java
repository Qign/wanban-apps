package tv.wanban.apps.cavetreasure;

import java.util.Arrays;
import java.util.Random;
import static tv.wanban.apps.cavetreasure.CaveEngine.*;

/** Optional cargo orders. A time-expanded search proves a no-bomb delivery before selection. */
final class CaveCommission {
    static final String[] NAMES={"金块采购","金块满筐","翡翠成双","深层红宝","双色矿样","珍稀矿样"};
    static final int[][] NEED={{0,2,0,0},{0,3,0,0},{0,0,2,0},{0,0,0,1},{0,1,1,0},{0,0,1,1}};
    static final int[] REWARD={120,200,200,100,140,180};
    private CaveCommission(){}
    static int select(long seed,int[] tiles,int[] loot,int[] threshold){
        int first=new Random(seed^0x5ca1ab1eL).nextInt(NEED.length);
        for(int k=0;k<NEED.length;k++){int id=(first+k)%NEED.length;if(route(tiles,loot,threshold,id)!=null)return id;}
        throw new IllegalStateException("Validated cave has no deliverable order");
    }
    static boolean ready(int id,int[] collected){
        for(int t=1;t<=3;t++)if(collected[t]<NEED[id][t])return false;return true;
    }
    /** Bounded by 40 turns, 135 cells and at most 128 treasure masks. Entrance ends a trip. */
    static String route(int[] tiles,int[] loot,int[] threshold,int id){
        int[] bit=new int[W*H],type=new int[7];int count=0;
        for(int i=0;i<loot.length;i++)if(loot[i]>0&&NEED[id][loot[i]]>0){type[count]=loot[i];bit[i]=1<<count++;}
        int masks=1<<count,cells=W*H;
        int[] weights=new int[masks];boolean[] complete=new boolean[masks];
        for(int mask=0;mask<masks;mask++){
            int[] cargo=new int[4];for(int k=0;k<count;k++)if((mask&(1<<k))!=0){cargo[type[k]]++;weights[mask]+=WEIGHT[type[k]];}
            complete[mask]=ready(id,cargo);
        }
        // Positive integer costs let chronological buckets replace an allocating priority queue.
        int states=masks*cells;int[] best=new int[states],parent=new int[states];char[] input=new char[states];
        Arrays.fill(best,999);Arrays.fill(parent,-1);best[61]=0;
        for(int time=0;time<=LIMIT;time++)for(int state=0;state<states;state++){
            if(best[state]!=time)continue;int mask=state/cells,cell=state%cells;
            if(cell==61&&complete[mask]){
                StringBuilder path=new StringBuilder();for(int s=state;parent[s]>=0;s=parent[s])path.append(input[s]);return path.reverse().toString();
            }
            if(time==LIMIT)continue;
            int pick=bit[cell];
            if(pick!=0&&(mask&pick)==0&&weights[mask|pick]<=CAPACITY){
                int next=(mask|pick)*cells+cell,cost=time+1;
                if((tiles[cell]!=CRACK||LIMIT-cost>threshold[cell])&&cost<best[next]){best[next]=cost;parent[next]=state;input[next]='X';}
            }
            for(int d=0;d<4;d++){
                int x=cell%W+DX[d],y=cell/W+DY[d];if(x<0||x>=W||y<0||y>=H)continue;int to=y*W+x;
                if(tiles[to]==WALL||tiles[to]==ROCK||tiles[to]==SEALED||to==61&&!complete[mask])continue;
                int cost=time+(tiles[to]==RUBBLE?3:1),next=mask*cells+to;
                if(cost>LIMIT||tiles[to]==CRACK&&LIMIT-cost<=threshold[to]||cost>=best[next])continue;
                best[next]=cost;parent[next]=state;input[next]="URDL".charAt(d);
            }
        }return null;
    }
}
