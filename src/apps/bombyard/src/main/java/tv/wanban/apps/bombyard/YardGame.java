package tv.wanban.apps.bombyard;

import java.util.Arrays;

/** Bounded, allocation-free simulation. Time advances only through step(). */
public final class YardGame {
    public static final int W=19,H=9,N=W*H,LEVELS=5;
    public static final int FLOOR=0,WALL=1,HEDGE=2,CRATE=3,POT=4;
    public static final int PLAY=0,CLEAR=1,LOST=2;
    public static final int S_PLACE=1,S_BOOM=2,S_PICK=4,S_HIT=8,S_CLEAR=16,S_RESCUE=32;
    public static final String[] TITLES={"午后花园","陶盆小径","花架后院","月下石庭","热闹大院"};
    public static final int[] DX={-1,1,0,0},DY={0,0,-1,1};
    public static final class Player {
        public int x,y,fromX,fromY,hp,capacity,range,activeBombs;
        public long moved=-1000,nextMove,immune,stun,friendlyImmune;
        public int rescueMs,helpMs;
    }
    public static final class Bomb {
        public int cell,owner,range; public long due; public boolean live,pending;
    }
    public static final class Enemy {
        public int x,y,fromX,fromY,type,dir; public boolean live; public long nextMove,moved=-1000;
    }
    public final int[] tiles=new int[N],drops=new int[N],hidden=new int[N],fireMask=new int[N],warnings=new int[N];
    public final long[] fireUntil=new long[N],rubbleUntil=new long[N];
    private final int[] blockers=new int[N],bfs=new int[N],queue=new int[N];
    public final Player[] players={new Player(),new Player()};
    public final Bomb[] bombs=new Bomb[12];
    public final Enemy[] enemies=new Enemy[12];
    public int playerCount=1,level,state,totalEnemies,kills,score,rescues=2,sounds,revision,chainCount;
    public boolean key; public int keyCell; public long clock,chainUntil;
    public String notice=""; public long noticeUntil;
    private int rng=1;

    public YardGame(){for(int i=0;i<bombs.length;i++)bombs[i]=new Bomb();for(int i=0;i<enemies.length;i++)enemies[i]=new Enemy();}
    public static int cell(int x,int y){return y*W+x;}
    public static boolean inside(int x,int y){return x>=0&&x<W&&y>=0&&y<H;}
    private int random(int n){rng^=rng<<13;rng^=rng>>>17;rng^=rng<<5;return (rng&0x7fffffff)%n;}
    public void begin(int stage,int count){
        level=Math.max(0,Math.min(LEVELS-1,stage));playerCount=count==2?2:1;state=PLAY;clock=0;kills=0;key=false;rescues=2;sounds=0;score=0;chainCount=0;chainUntil=0;rng=537+level*7919+playerCount*31;
        Arrays.fill(tiles,FLOOR);Arrays.fill(drops,0);Arrays.fill(hidden,0);Arrays.fill(fireUntil,0);Arrays.fill(fireMask,0);Arrays.fill(rubbleUntil,0);
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){int c=cell(x,y);if(x==0||y==0||x==W-1||y==H-1)tiles[c]=WALL;else if(x%2==0&&y%2==0)tiles[c]=HEDGE;}
        // Clear connected starting routes; destructible clutter varies deterministically per courtyard.
        for(int y=1;y<8;y++)for(int x=1;x<18;x++){int c=cell(x,y);if(tiles[c]!=FLOOR||x<=3&&y<=3||x==17&&y>=6)continue;
            if(random(100)<(level==0?26:32)){tiles[c]=random(5)==0?POT:CRATE;int roll=random(100);hidden[c]=roll<14?2:roll<28?3:roll<35?4:0;}}
        keyCell=cell(13,5);tiles[keyCell]=CRATE;hidden[keyCell]=1;
        // Predictable first bomb + nearby upgrades teach both opening and retreat.
        tiles[cell(3,1)]=CRATE;hidden[cell(3,1)]=2;tiles[cell(1,4)]=FLOOR;hidden[cell(1,4)]=0;tiles[cell(1,5)]=POT;hidden[cell(1,5)]=3;
        for(int i=0;i<2;i++){Player p=players[i];p.x=1;p.y=i==0?1:3;p.fromX=p.x;p.fromY=p.y;p.hp=3;p.capacity=1;p.range=2;p.activeBombs=0;p.moved=-1000;p.nextMove=p.immune=p.stun=p.friendlyImmune=0;p.rescueMs=p.helpMs=0;}
        for(int i=0;i<bombs.length;i++){bombs[i].live=bombs[i].pending=false;}
        for(int i=0;i<enemies.length;i++)enemies[i].live=false;
        totalEnemies=3+level+(playerCount==2?2:0);
        int made=0;for(int attempt=0;attempt<600&&made<totalEnemies;attempt++){int x=9+random(9),y=1+random(7),c=cell(x,y);if(tiles[c]==HEDGE||c==keyCell||x==17&&y>=6||enemyAt(x,y)>=0)continue;tiles[c]=FLOOR;hidden[c]=0;Enemy en=enemies[made];en.live=true;en.x=en.fromX=x;en.y=en.fromY=y;en.type=level>=1&&made%3==0?1:0;en.dir=random(4);en.moved=-1000;en.nextMove=2000+made*190;made++;}
        totalEnemies=made;revision++;preview();say(level==0?"确定放炸弹，沿左侧小路往下撤离":"炸开带钥匙标记的木箱，清怪后到院门集合",4000);
    }
    public void say(String text,int ms){notice=text;noticeUntil=clock+ms;}
    public int enemyAt(int x,int y){for(int i=0;i<enemies.length;i++)if(enemies[i].live&&enemies[i].x==x&&enemies[i].y==y)return i;return -1;}
    public int bombAt(int c){for(int i=0;i<bombs.length;i++)if(bombs[i].live&&bombs[i].cell==c)return i;return -1;}
    public int alive(){int n=0;for(int i=0;i<playerCount;i++)if(players[i].hp>0)n++;return n;}
    public boolean walkable(int x,int y){return inside(x,y)&&tiles[cell(x,y)]==FLOOR&&bombAt(cell(x,y))<0;}
    public boolean move(int index,int dir){
        if(state!=PLAY||index<0||index>=playerCount||dir<0||dir>3)return false;Player p=players[index];
        if(p.hp<=0||p.stun>clock||clock<p.nextMove)return false;int x=p.x+DX[dir],y=p.y+DY[dir];if(!walkable(x,y))return false;
        p.fromX=p.x;p.fromY=p.y;p.x=x;p.y=y;p.moved=clock;p.nextMove=clock+110;pickup(p);contact();checkExit();return true;
    }
    public boolean place(int index){
        if(state!=PLAY||index<0||index>=playerCount)return false;Player p=players[index];if(p.hp<=0||p.stun>clock||p.activeBombs>=p.capacity)return false;int c=cell(p.x,p.y);if(bombAt(c)>=0)return false;
        for(int i=0;i<bombs.length;i++)if(!bombs[i].live){Bomb b=bombs[i];b.live=true;b.pending=false;b.cell=c;b.owner=index;b.range=p.range;b.due=clock+2400;p.activeBombs++;sounds|=S_PLACE;preview();return true;}return false;
    }
    private void pickup(Player p){int c=cell(p.x,p.y),item=drops[c];if(item==0)return;drops[c]=0;sounds|=S_PICK;score+=25;
        if(item==1){key=true;say("钥匙找到了！清掉剩余小怪，去右下院门",2600);}else if(item==2){p.capacity=Math.min(3,p.capacity+1);say("炸弹容量 +1",1400);}else if(item==3){p.range=Math.min(4,p.range+1);say("爆炸范围 +1，小心自己的火焰",1700);}else{p.hp=Math.min(3,p.hp+1);say("恢复 1 点生命",1400);}}
    public void step(int dt){
        if(state!=PLAY)return;dt=Math.max(0,Math.min(50,dt));clock+=dt;
        for(int c=0;c<N;c++)if(fireUntil[c]<=clock)fireMask[c]=0;
        System.arraycopy(tiles,0,blockers,0,N);int wave=0;
        for(int i=0;i<bombs.length;i++)if(bombs[i].live&&(bombs[i].due<=clock||fireUntil[bombs[i].cell]>clock))bombs[i].pending=true;
        // Each bomb is consumed once, no recursion, and crates block the whole simultaneous wave.
        for(int pass=0;pass<bombs.length;pass++){boolean did=false;for(int i=0;i<bombs.length;i++)if(bombs[i].live&&bombs[i].pending){detonate(bombs[i]);wave++;did=true;}if(!did)break;}
        if(wave>0){sounds|=S_BOOM;chainCount=wave;chainUntil=clock+1100;preview();}
        for(int i=0;i<enemies.length;i++){Enemy en=enemies[i];if(!en.live)continue;if(fireUntil[cell(en.x,en.y)]>clock){kill(en);continue;}if(clock>=en.nextMove){enemyMove(i);en.nextMove=clock+(en.type==1?550:760)-level*35;}}
        contact();
        for(int i=0;i<playerCount;i++){Player p=players[i];if(p.hp>0)pickup(p);if(playerCount==2){Player mate=players[1-i];boolean near=mate.hp>0&&mate.stun<=clock&&Math.abs(mate.x-p.x)+Math.abs(mate.y-p.y)<=1;
            if(p.hp==0&&near&&rescues>0){p.rescueMs+=dt;if(p.rescueMs>=1200){p.hp=1;p.immune=clock+2000;p.rescueMs=0;rescues--;sounds|=S_RESCUE;say("扶起来了！获得短暂无敌",1800);}}else p.rescueMs=0;
            if(p.hp>0&&p.stun>clock&&near){p.helpMs+=dt;if(p.helpMs>=350){p.stun=clock;p.helpMs=0;sounds|=S_RESCUE;}}else p.helpMs=0;}}
        if(alive()==0){state=LOST;say("小院还在，换条路再试一次",60000);}else if(playerCount==2&&alive()==1&&rescues==0){state=LOST;say("本关救援次数用完了，重新挑战吧",60000);}else checkExit();
    }
    private void detonate(Bomb b){b.live=false;b.pending=false;players[b.owner].activeBombs=Math.max(0,players[b.owner].activeBombs-1);int x=b.cell%W,y=b.cell/W;burn(b.cell,b.owner);
        for(int d=0;d<4;d++)for(int n=1;n<=b.range;n++){int nx=x+DX[d]*n,ny=y+DY[d]*n;if(!inside(nx,ny))break;int c=cell(nx,ny),tile=blockers[c];if(tile==WALL||tile==HEDGE)break;burn(c,b.owner);if(tile==CRATE||tile==POT)break;}}
    private void burn(int c,int owner){fireUntil[c]=clock+650;fireMask[c]|=1<<owner;int bi=bombAt(c);if(bi>=0)bombs[bi].pending=true;
        if(tiles[c]==CRATE||tiles[c]==POT){tiles[c]=FLOOR;drops[c]=hidden[c];hidden[c]=0;rubbleUntil[c]=clock+900;score+=10;revision++;}
        int en=enemyAt(c%W,c/W);if(en>=0)kill(enemies[en]);}
    private void kill(Enemy en){if(!en.live)return;en.live=false;kills++;score+=100;}
    private void contact(){for(int i=0;i<playerCount;i++){Player p=players[i];if(p.hp<=0)continue;int c=cell(p.x,p.y);
        boolean own=fireUntil[c]>clock&&(fireMask[c]&(1<<i))!=0,foe=enemyAt(p.x,p.y)>=0;
        if((own||foe)&&p.immune<=clock){p.hp--;p.immune=clock+1600;p.stun=clock+280;sounds|=S_HIT;say(p.hp==0?"队友倒地，靠近 1.2 秒可救援":"受伤了！闪烁期间短暂无敌",1800);}
        else if(fireUntil[c]>clock&&!own&&p.friendlyImmune<=clock){p.stun=clock+1100;p.friendlyImmune=clock+1800;say("队友误伤只眩晕，靠近能加快扶起",1800);}
    }}
    private void enemyMove(int index){Enemy en=enemies[index];int chosen=-1;int best=99999,start=random(4);
        for(int j=0;j<4;j++){int d=(start+j)%4,x=en.x+DX[d],y=en.y+DY[d];if(!walkable(x,y)||enemyAt(x,y)>=0)continue;int c=cell(x,y);if(fireUntil[c]>clock)continue;
            int distance=100;for(int p=0;p<playerCount;p++)if(players[p].hp>0)distance=Math.min(distance,Math.abs(x-players[p].x)+Math.abs(y-players[p].y));
            int value=en.type==1?distance*10+random(5):d==en.dir?0:j+1;if(value<best){best=value;chosen=d;}}
        if(chosen>=0){en.fromX=en.x;en.fromY=en.y;en.x+=DX[chosen];en.y+=DY[chosen];en.dir=chosen;en.moved=clock;}
    }
    public void preview(){Arrays.fill(warnings,0);for(int i=0;i<bombs.length;i++){Bomb b=bombs[i];if(!b.live)continue;int x=b.cell%W,y=b.cell/W;warnings[b.cell]|=1<<b.owner;
        for(int d=0;d<4;d++)for(int n=1;n<=b.range;n++){int nx=x+DX[d]*n,ny=y+DY[d]*n;if(!inside(nx,ny))break;int c=cell(nx,ny),tile=tiles[c];if(tile==WALL||tile==HEDGE)break;warnings[c]|=1<<b.owner;if(tile==CRATE||tile==POT)break;}}}
    public void checkExit(){if(state!=PLAY||!key||kills<totalEnemies)return;for(int i=0;i<playerCount;i++){Player p=players[i];if(p.hp<=0||Math.abs(17-p.x)+Math.abs(7-p.y)>1)return;}state=CLEAR;sounds|=S_CLEAR;score+=500+alive()*100;}
    /** Reachability treating destructible objects as removable, used by rule validation. */
    public boolean allReachable(){Arrays.fill(bfs,-1);int first=cell(1,1),tail=1;queue[0]=first;bfs[first]=0;for(int head=0;head<tail;head++){int c=queue[head];for(int d=0;d<4;d++){int x=c%W+DX[d],y=c/W+DY[d];if(!inside(x,y))continue;int n=cell(x,y);if(bfs[n]<0&&tiles[n]!=WALL&&tiles[n]!=HEDGE){bfs[n]=bfs[c]+1;queue[tail++]=n;}}}for(int c=0;c<N;c++)if(tiles[c]!=WALL&&tiles[c]!=HEDGE&&bfs[c]<0)return false;return true;}
}
