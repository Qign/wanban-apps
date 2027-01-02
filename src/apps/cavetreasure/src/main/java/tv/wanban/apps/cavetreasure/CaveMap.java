package tv.wanban.apps.cavetreasure;

import java.util.*;
import static tv.wanban.apps.cavetreasure.CaveEngine.*;

/** Seeded maze with loops. Rejects layouts whose treasure cannot be brought home. */
final class CaveMap {
    private CaveMap(){}
    static int generate(long seed,int[] tiles,int[] loot,int[] threshold){
        Random random=new Random(seed);
        for(int attempt=1;attempt<=160;attempt++){
            Arrays.fill(tiles,WALL);Arrays.fill(loot,0);Arrays.fill(threshold,0);
            if(attempt==160){
                // A highly connected final candidate bounds generation time on every seed.
                for(int y=1;y<H-1;y++)for(int x=1;x<W-1;x++)if(x%2==1||y%2==1)tiles[y*W+x]=FLOOR;
            }else{
                boolean[] seen=new boolean[28];int[] stack=new int[28];int top=0;stack[0]=7;seen[7]=true;
                tiles[3*W+1]=FLOOR;
                while(top>=0){
                    int room=stack[top],rx=room%7,ry=room/7;ArrayList<Integer> choices=new ArrayList<>();
                    for(int d=0;d<4;d++){int xx=rx+DX[d],yy=ry+DY[d];if(xx>=0&&xx<7&&yy>=0&&yy<4&&!seen[yy*7+xx])choices.add(d);}
                    if(choices.isEmpty()){top--;continue;}
                    int d=choices.get(random.nextInt(choices.size())),next=(ry+DY[d])*7+rx+DX[d];
                    int x=rx*2+1,y=ry*2+1;tiles[(y+DY[d])*W+x+DX[d]]=FLOOR;
                    tiles[(y+DY[d]*2)*W+x+DX[d]*2]=FLOOR;seen[next]=true;stack[++top]=next;
                }
                ArrayList<Integer> loops=new ArrayList<>();
                for(int y=1;y<H-1;y++)for(int x=1;x<W-1;x++)if((x+y)%2==1&&tiles[y*W+x]==WALL)loops.add(y*W+x);
                Collections.shuffle(loops,random);int count=5+random.nextInt(4);
                for(int k=0;k<Math.min(count,loops.size());k++)tiles[loops.get(k)]=FLOOR;
            }
            tiles[4*W+1]=FLOOR;
            int[] depth=distances(tiles,61,-1);
            int max=0;for(int d:depth)if(d<999)max=Math.max(max,d);
            if(max<14||max>25)continue;
            if(!place(loot,tiles,depth,1,2,5,random)||!place(loot,tiles,depth,1,5,9,random)||!place(loot,tiles,depth,1,6,11,random)
                    ||!place(loot,tiles,depth,2,8,12,random)||!place(loot,tiles,depth,2,10,14,random)
                    ||!place(loot,tiles,depth,3,13,16,random)||!place(loot,tiles,depth,3,14,18,random))continue;
            ArrayList<Integer> shortcuts=new ArrayList<>();
            for(int i=0;i<W*H;i++){
                int x=i%W,y=i/W;if(x<2||x>W-3||y<1||y>H-2||tiles[i]!=WALL)continue;
                int a=-1,b=-1;
                if(tiles[i-1]==FLOOR&&tiles[i+1]==FLOOR){a=i-1;b=i+1;}
                else if(y>1&&y<H-2&&tiles[i-W]==FLOOR&&tiles[i+W]==FLOOR){a=i-W;b=i+W;}
                if(a>=0&&distances(tiles,a,-1)[b]>=5)shortcuts.add(i);
            }
            Collections.shuffle(shortcuts,random);if(shortcuts.size()<2)continue;
            tiles[shortcuts.get(0)]=ROCK;tiles[shortcuts.get(1)]=ROCK;
            ArrayList<Integer> hazards=new ArrayList<>();
            for(int i=0;i<W*H;i++)if(tiles[i]==FLOOR&&loot[i]==0&&depth[i]>=5&&depth[i]<=17)hazards.add(i);
            Collections.shuffle(hazards,random);if(hazards.size()<4)continue;
            for(int k=0;k<2;k++){int i=hazards.get(k);tiles[i]=CRACK;threshold[i]=k==0?18:10;}
            tiles[hazards.get(2)]=RUBBLE;tiles[hazards.get(3)]=RUBBLE;
            boolean valid=true;
            for(int i=0;i<loot.length;i++)if(loot[i]>0&&bankRoute(tiles,threshold,i)==null){valid=false;break;}
            if(valid)return attempt;
        }
        // A tested, deterministic broad corridor layout is used if all maze candidates fail.
        safeFallback(tiles,loot,threshold);
        return 161;
    }
    private static boolean place(int[] loot,int[] tiles,int[] depth,int type,int min,int max,Random r){
        ArrayList<Integer> cells=new ArrayList<>();
        for(int i=0;i<loot.length;i++)if(tiles[i]==FLOOR&&loot[i]==0&&depth[i]>=min&&depth[i]<=max)cells.add(i);
        if(cells.isEmpty())return false;loot[cells.get(r.nextInt(cells.size()))]=type;return true;
    }
    static void safeFallback(int[] tiles,int[] loot,int[] threshold){
        Arrays.fill(tiles,WALL);Arrays.fill(loot,0);Arrays.fill(threshold,0);
        for(int y=1;y<8;y++)for(int x=1;x<14;x++)tiles[y*W+x]=FLOOR;
        for(int x:new int[]{5,9})for(int y=2;y<=6;y++)tiles[y*W+x]=WALL;
        tiles[4*W+5]=ROCK;tiles[4*W+9]=ROCK;
        loot[6*W+1]=1;loot[1*W+3]=1;loot[5*W+6]=1;loot[6*W+7]=2;loot[1*W+9]=2;loot[6*W+12]=3;loot[1*W+13]=3;
        tiles[2*W+7]=CRACK;threshold[2*W+7]=18;tiles[6*W+11]=CRACK;threshold[6*W+11]=10;
        tiles[6*W+3]=RUBBLE;tiles[1*W+8]=RUBBLE;
    }
    static int[] distances(int[] tiles,int from,int blocked){
        int[] dist=new int[W*H],queue=new int[W*H];Arrays.fill(dist,999);int head=0,tail=0;queue[tail++]=from;dist[from]=0;
        while(head<tail){int i=queue[head++];for(int d=0;d<4;d++){
            int x=i%W+DX[d],y=i/W+DY[d];if(x<0||x>=W||y<0||y>=H)continue;int j=y*W+x;
            if(j==blocked||tiles[j]==WALL||tiles[j]==ROCK||dist[j]!=999)continue;
            dist[j]=dist[i]+1;queue[tail++]=j;
        }}return dist;
    }
    private static final class Route {
        final int cell,cost,picked;final String input;
        Route(int cell,int cost,int picked,String input){this.cell=cell;this.cost=cost;this.picked=picked;this.input=input;}
    }
    /** A conservative generation witness: can bank this one treasure with NO explosives. */
    static String bankRoute(int[] tiles,int[] threshold,int goal){
        int[][] best=new int[2][W*H];Arrays.fill(best[0],999);Arrays.fill(best[1],999);
        PriorityQueue<Route> queue=new PriorityQueue<>(32,(a,b)->Integer.compare(a.cost,b.cost));queue.add(new Route(61,0,0,""));
        while(!queue.isEmpty()){
            Route a=queue.remove();if(a.cost>=LIMIT||a.cost>=best[a.picked][a.cell])continue;best[a.picked][a.cell]=a.cost;
            if(a.cell==61&&a.picked==1)return a.input;
            if(a.cell==goal&&a.picked==0){int cost=a.cost+1;
                if(tiles[a.cell]!=CRACK||LIMIT-cost>threshold[a.cell])queue.add(new Route(a.cell,cost,1,a.input+"X"));
            }
            for(int d=0;d<4;d++){
                int x=a.cell%W+DX[d],y=a.cell/W+DY[d];if(x<0||x>=W||y<0||y>=H)continue;int j=y*W+x;
                if(tiles[j]==WALL||tiles[j]==ROCK||tiles[j]==SEALED||j==61&&a.picked==0)continue;
                int cost=a.cost+(tiles[j]==RUBBLE?3:1);
                if(tiles[j]==CRACK&&LIMIT-cost<=threshold[j])continue;
                queue.add(new Route(j,cost,a.picked,a.input+"URDL".charAt(d)));
            }
        }return null;
    }
}
