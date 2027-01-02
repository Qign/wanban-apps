package tv.wanban.apps.kitchenclash;

/** Bounded, deterministic rules. The live shot and preview use the same integrator. */
final class KitchenGame {
    static final int SELECT=0, AIM=1, FLY=2, IMPACT=3, END=4;
    static final int SOLO=0, DUEL=1, PLATES=6, SHOTS=8;
    static final float DT=1f/120f, GRAVITY=560f, FLOOR=560f;
    static final int NONE=0, SOLID=1, OUT=2, PLATE=10, CHEF=20;
    static final int FIRE_EVENT=1, HIT_EVENT=2, MISS_EVENT=3, END_EVENT=4;
    static final float[] TARGET_X={440,650,865,1070,650,1010};
    static final float[] TARGET_Y={534,534,534,534,362,282};
    static final float[] SHELF_X={560,920}, SHELF_Y={390,310}, SHELF_W={180,180};
    final float[] px=new float[2], py=new float[2], vx=new float[2], vy=new float[2];
    final float[] hp=new float[2], angles={44,44}, powers={62,62};
    final boolean[] alive=new boolean[2], plateAlive=new boolean[PLATES];
    final float[] pathX=new float[240], pathY=new float[240];
    final float[] lastX=new float[2], lastY=new float[2];
    final boolean[] hasLast=new boolean[2];
    final Trace shot=new Trace(), preview=new Trace();
    int phase=SELECT, mode, selection, player, ammo, score, combo, cleared, winner=-1;
    int pathCount, previewHit, revision, eventSerial, eventKind, turn, lastGain;
    float age, impactX, impactY, impactAge=10f, shotAge;
    boolean successful;
    String message="左右选择玩法，确认开始";

    static final class Trace { float x,y,vx,vy; int steps,hit; }

    void reset() {
        phase=SELECT;selection=0;mode=SOLO;player=0;score=0;cleared=0;ammo=SHOTS;
        combo=0;winner=-1;eventSerial=0;eventKind=0;impactAge=10;pathCount=0;turn=1;
        for(int i=0;i<2;i++){px[i]=py[i]=vx[i]=vy[i]=hp[i]=0;alive[i]=false;hasLast[i]=false;angles[i]=44;powers[i]=62;}
        for(int i=0;i<PLATES;i++)plateAlive[i]=false;
        message="左右选择玩法，确认开始";revision++;
    }

    void begin(int selected) {
        mode=selected;selection=selected;phase=AIM;player=0;ammo=SHOTS;score=0;combo=0;cleared=0;
        winner=-1;turn=1;age=0;shotAge=0;impactAge=10;lastGain=0;successful=false;
        for(int i=0;i<2;i++){
            px[i]=i==0?(mode==SOLO?185:270):1010;py[i]=FLOOR-27;
            vx[i]=vy[i]=0;hp[i]=100;alive[i]=i==0||mode==DUEL;hasLast[i]=false;angles[i]=44;powers[i]=62;
        }
        for(int i=0;i<PLATES;i++)plateAlive[i]=true;
        message=mode==SOLO?"8 发打碎 6 只餐盘 · 打偏后，沿上一发落点微调":"轮流出手 · 击退对手，打落料理台";
        refreshPreview();revision++;
    }

    void home(){phase=SELECT;selection=mode;revision++;}

    void adjust(float angleDelta,float powerDelta) {
        if(phase!=AIM)return;
        setAim(angles[player]+angleDelta,powers[player]+powerDelta);
    }

    void setAim(float angle,float power) {
        if(phase!=AIM)return;
        float a=Math.max(12,Math.min(80,angle)),p=Math.max(25,Math.min(100,power));
        if(a==angles[player]&&p==powers[player])return;
        angles[player]=a;powers[player]=p;refreshPreview();revision++;
    }

    void launch(Trace t) {
        float rad=(float)Math.toRadians(angles[player]),dir=player==0?1:-1;
        float cs=(float)Math.cos(rad),sn=(float)Math.sin(rad),speed=260+6.2f*powers[player];
        t.x=px[player]+dir*cs*35;t.y=py[player]-20-sn*35;
        t.vx=cs*speed*dir;t.vy=-sn*speed;t.steps=0;t.hit=NONE;
    }

    void fire() {
        if(phase!=AIM)return;
        launch(shot);phase=FLY;age=shotAge=0;
        if(mode==SOLO)ammo--;
        lastGain=0;message="平底锅出手！";event(FIRE_EVENT);revision++;
    }

    /** One exact constant-acceleration substep; all scene collision tests are shared. */
    void advance(Trace t) {
        t.x+=t.vx*DT;t.y+=t.vy*DT+0.5f*GRAVITY*DT*DT;t.vy+=GRAVITY*DT;t.steps++;
        if(mode==SOLO){
            for(int i=0;i<PLATES;i++)if(plateAlive[i]&&dist2(t.x,t.y,TARGET_X[i],TARGET_Y[i])<=34*34){t.hit=PLATE+i;return;}
            for(int i=0;i<2;i++)if(t.x>=SHELF_X[i]-7&&t.x<=SHELF_X[i]+SHELF_W[i]+7&&t.y>=SHELF_Y[i]-7&&t.y<=SHELF_Y[i]+19){t.hit=SOLID;return;}
        }else{
            for(int i=0;i<2;i++)if(alive[i]&&(i!=player||t.steps>22)&&dist2(t.x,t.y,px[i],py[i]-8)<=34*34){t.hit=CHEF+i;return;}
        }
        if(t.y>=FLOOR-5&&t.y<=612&&supported(t.x)){t.hit=SOLID;return;}
        if(t.x<-70||t.x>1350||t.y>790||t.y<-350||t.steps>=1200)t.hit=OUT;
    }

    boolean supported(float x) {
        if(mode==SOLO)return x>=105&&x<=1180;
        return (x>=105&&x<=595)||(x>=685&&x<=1180);
    }

    void refreshPreview() {
        launch(preview);pathCount=0;
        for(int i=0;i<1200;i++){
            advance(preview);
            if(i%6==0||preview.hit!=NONE){
                if(pathCount<pathX.length){pathX[pathCount]=preview.x;pathY[pathCount]=preview.y;pathCount++;}
            }
            if(preview.hit!=NONE)break;
        }
        previewHit=preview.hit;
    }

    void step(float dt) {
        age+=dt;impactAge+=dt;
        if(phase==FLY){
            advance(shot);shotAge+=dt;
            if(shot.hit!=NONE)impact();
        }else if(phase==IMPACT){
            boolean moving=false;
            if(mode==DUEL)for(int i=0;i<2;i++)if(alive[i]){
                float feet=py[i]+27;px[i]+=vx[i]*dt;vx[i]*=0.984f;vy[i]+=GRAVITY*dt;py[i]+=vy[i]*dt;
                if(vy[i]>=0&&feet<=FLOOR+1&&py[i]+27>=FLOOR&&supported(px[i])){py[i]=FLOOR-27;vy[i]=0;}
                if(py[i]>755||hp[i]<=0){alive[i]=false;hp[i]=0;}
                if(Math.abs(vx[i])>4||vy[i]!=0)moving=true;
            }
            if(age>=0.85f&&(!moving||age>=2.6f))finishImpact();
        }
    }

    void impact() {
        impactX=shot.x;impactY=shot.y;impactAge=0;age=0;phase=IMPACT;
        hasLast[player]=true;lastX[player]=shot.x;lastY[player]=shot.y;successful=false;
        if(mode==SOLO){
            int hits=0;
            for(int i=0;i<PLATES;i++)if(plateAlive[i]&&dist2(shot.x,shot.y,TARGET_X[i],TARGET_Y[i])<=70*70){plateAlive[i]=false;cleared++;hits++;}
            if(hits>0){combo++;lastGain=hits*(100+Math.min(combo-1,4)*25);score+=lastGain;successful=true;message=combo>1?"连击！保持手感":"餐盘击碎！";}
            else{combo=0;message=shot.hit==OUT?"飞出料理台 · 降低力度试试":"差一点 · 对照上一发落点微调";}
        }else{
            for(int i=0;i<2;i++)if(alive[i]){
                float dx=px[i]-shot.x,dy=(py[i]-8)-shot.y,d=(float)Math.sqrt(dx*dx+dy*dy);
                if(d<=90){
                    float f=1-d/110;hp[i]=Math.max(0,hp[i]-(22+23*f));
                    float direction=Math.abs(dx)<1?(player==0?1:-1):(dx>0?1:-1);
                    vx[i]+=direction*(130+110*f);vy[i]=-155-65*f;successful=true;
                }
            }
            message=successful?"命中击退！小心料理台边缘":"没打中 · 记住落点，下回合再调整";
        }
        event(successful?HIT_EVENT:MISS_EVENT);revision++;
    }

    void finishImpact() {
        if(mode==SOLO){
            if(cleared==PLATES||ammo==0){phase=END;winner=cleared==PLATES?0:-1;message=cleared==PLATES?"餐盘全清，开饭！":"再试一次，锅感会更好";event(END_EVENT);revision++;return;}
        }else{
            if(!alive[0]||!alive[1]){phase=END;winner=alive[0]?0:alive[1]?1:-1;message=winner<0?"两位厨师同时出局":"料理台守住了！";event(END_EVENT);revision++;return;}
            player=1-player;turn++;
            if(turn>20){phase=END;winner=Math.abs(hp[0]-hp[1])<0.01f?-1:hp[0]>hp[1]?0:1;message="20 回合到 · 按剩余体力结算";event(END_EVENT);revision++;return;}
            message=player==0?"轮到蓝方厨师 · 角度和力度已保留":"轮到橙方厨师 · 角度和力度已保留";
        }
        phase=AIM;age=0;refreshPreview();revision++;
    }

    void event(int kind){eventKind=kind;eventSerial++;}
    static float dist2(float x,float y,float a,float b){float dx=x-a,dy=y-b;return dx*dx+dy*dy;}
}
