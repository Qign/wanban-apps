package tv.wanban.apps.bombyard;

import java.lang.reflect.*;
import java.util.*;

/** Deterministic planner: every committed move, bomb and millisecond uses production APIs. */
public final class BombYardPlaythrough {
    static final class Plan { YardGame end; ArrayList<Integer> actions=new ArrayList<Integer>(); double score; }
    static YardGame copy(YardGame src)throws Exception {
        YardGame dst=new YardGame();
        for(Field f:YardGame.class.getDeclaredFields()){
            if(Modifier.isStatic(f.getModifiers()))continue;f.setAccessible(true);Object v=f.get(src);
            if(v!=null&&v.getClass().isArray()){Object d=f.get(dst);int n=Array.getLength(v);
                if(v.getClass().getComponentType().isPrimitive())System.arraycopy(v,0,d,0,n);
                else for(int i=0;i<n;i++)for(Field q:Array.get(v,i).getClass().getFields())q.set(Array.get(d,i),q.get(Array.get(v,i)));
            }else f.set(dst,v);
        }return dst;
    }
    static void tick(YardGame g,int action){
        if(action>=0&&action<4)g.move(0,action);else if(action==4)g.place(0);
        for(int i=0;i<3;i++)g.step(50);
    }
    static int[] path(YardGame g,int from,int goal,boolean safe){
        int[] prev=new int[YardGame.N],dirs=new int[YardGame.N],queue=new int[YardGame.N];Arrays.fill(prev,-1);
        int tail=1;queue[0]=from;prev[from]=from;
        for(int h=0;h<tail;h++){int c=queue[h];if(c==goal)break;
            for(int d=0;d<4;d++){int x=c%YardGame.W+YardGame.DX[d],y=c/YardGame.W+YardGame.DY[d];if(!g.walkable(x,y))continue;int n=YardGame.cell(x,y);
                if(prev[n]>=0||safe&&(g.warnings[n]!=0||g.fireUntil[n]>g.clock))continue;prev[n]=c;dirs[n]=d;queue[tail++]=n;}}
        if(prev[goal]<0)return null;ArrayList<Integer> list=new ArrayList<Integer>();for(int c=goal;c!=from;c=prev[c])list.add(dirs[c]);
        int[] out=new int[list.size()];for(int i=0;i<out.length;i++)out[i]=list.get(out.length-1-i);return out;
    }
    static int pos(YardGame g){return YardGame.cell(g.players[0].x,g.players[0].y);}
    static boolean run(YardGame g,Plan p,int action,int hp){tick(g,action);p.actions.add(action);return g.players[0].hp>=hp&&g.state!=YardGame.LOST;}
    static int clutter(YardGame g){int n=0;for(int t:g.tiles)if(t==YardGame.CRATE||t==YardGame.POT)n++;return n;}
    static int distance(int a,int b){return Math.abs(a%19-b%19)+Math.abs(a/19-b/19);}
    static Plan candidate(YardGame original,int target,boolean bomb)throws Exception {
        int[] route=path(original,pos(original),target,false);if(route==null||route.length>24)return null;
        YardGame g=copy(original);Plan p=new Plan();int hp=g.players[0].hp;
        for(int d:route)if(!run(g,p,d,hp))return null;
        if(pos(g)!=target)return null;
        if(bomb){
            if(!g.place(0))return null;tick(g,-1);p.actions.add(4);
            int[] escape=null;
            for(int c=0;c<YardGame.N;c++)if(g.tiles[c]==0&&g.warnings[c]==0){int[] r=path(g,pos(g),c,false);if(r!=null&&r.length<13&&(escape==null||r.length<escape.length))escape=r;}
            if(escape==null)return null;
            for(int d:escape)if(!run(g,p,d,hp))return null;
            for(int i=0;i<23;i++)if(!run(g,p,-1,hp))return null;
        }
        int destroyed=clutter(original)-clutter(g);int kills=g.kills-original.kills;
        int objective=g.key?YardGame.cell(17,7):g.keyCell;
        p.score=kills*900+destroyed*24+(g.key&&!original.key?500:0)+(g.state==YardGame.CLEAR?100000:0)
            + (distance(pos(original),objective)-distance(pos(g),objective))*0.7 - p.actions.size()*0.10;
        if(!bomb){int item=original.drops[target];if(item>0)p.score+=item==1?500:15;}
        p.end=g;return p;
    }
    public static void main(String[] args)throws Exception {
        YardArt art=new YardArt();art.load(new BombYardChecks.Host());android.graphics.Canvas canvas=new android.graphics.Canvas();
        for(int level=0;level<5;level++){YardGame live=new YardGame();live.begin(level,1);int bombs=0,actions=0;boolean captured=false;
            for(int turn=0;turn<280&&live.state==YardGame.PLAY;turn++){Plan best=null;
                for(int c=0;c<YardGame.N;c++)if(live.tiles[c]==0){
                    for(int b=0;b<2;b++){if(b==0&&live.drops[c]==0&&!(live.key&&live.kills==live.totalEnemies&&distance(c,YardGame.cell(17,7))<=1))continue;
                        Plan p=candidate(live,c,b==1);if(p!=null&&(best==null||p.score>best.score))best=p;}}
                if(best==null)throw new AssertionError("no safe plan level="+level+" clock="+live.clock);
                for(int a:best.actions){tick(live,a);actions++;if(a==4)bombs++;
                    if(!captured&&level==2&&live.kills>=2&&live.chainUntil>live.clock){art.scene(canvas,live,false);canvas.save("12-合法通关中途实景");captured=true;}
                }
                if(live.clock!=best.end.clock||live.score!=best.end.score||pos(live)!=pos(best.end)||live.players[0].hp!=best.end.players[0].hp)throw new AssertionError("plan replay diverged");
            }
            System.out.println("Stage "+(level+1)+": state="+live.state+", hp="+live.players[0].hp+", kills="+live.kills+"/"+live.totalEnemies+", key="+live.key+", bombs="+bombs+", actions="+actions+", simulation="+live.clock+"ms");
            if(live.state!=YardGame.CLEAR)throw new AssertionError("legal playthrough incomplete: "+(level+1));
        }
        System.out.println("PASS five solo stages using only legal actions; deterministic planning is not a human difficulty measurement.");
        art.stop();
    }
}
