package tv.wanban.apps.kitchenclash;

/** Fixed-step rules; real projectiles and previews share every collision test. */
final class KitchenGame {
    static final int SELECT=0, AIM=1, FLY=2, IMPACT=3, END=4, MOVE=5, RESPAWN=6;
    static final int SOLO=0, DUEL=1, PLATES=6, SHOTS=8, MAX_TURNS=24;
    static final int PAN=0, ROLLING=1, TOMATO=2;
    static final float DT=1f/120f, GRAVITY=560f, FLOOR=560f, MOVE_BUDGET=80, FALL_DAMAGE=25;
    static final int NONE=0, SOLID=1, OUT=2, PLATE=10, CHEF=20;
    static final int FIRE_EVENT=1, HIT_EVENT=2, MISS_EVENT=3, END_EVENT=4;
    static final String[] WEAPONS={"平底锅","擀面杖","番茄"};
    static final String[] WEAPON_HINTS={"均衡伤害 / 无限","强击退 / 低伤害","大溅射 / 弱击退"};
    static final String[] LEVELS={"01 基础清盘","02 一锅双响","03 越过挡板"};
    static final String[] GOALS={"8 发清 6 盘","5 发清盘，至少一发连碎两盘","7 发越过挡板，清空 6 盘"};
    static final float[][] LEVEL_X={{440,650,865,1070,650,1010},{580,620,820,860,1040,1080},{490,650,850,1110,890,1080}};
    static final float[][] LEVEL_Y={{534,534,534,534,362,282},{534,534,388,388,282,282},{534,534,534,534,350,262}};
    final float[] targetX=new float[PLATES],targetY=new float[PLATES];
    final float[] shelfX=new float[2],shelfY=new float[2],shelfW=new float[2];
    final float[] px=new float[2],py=new float[2],vx=new float[2],vy=new float[2];
    final float[] hp=new float[2],angles={44,44},powers={62,62},lastSpawn=new float[2];
    final boolean[] alive=new boolean[2],plateAlive=new boolean[PLATES],fallen=new boolean[2];
    final int[] weapons=new int[2],rollingLeft=new int[2],tomatoLeft=new int[2],falls=new int[2];
    final float[] pathX=new float[240],pathY=new float[240],lastX=new float[2],lastY=new float[2];
    final boolean[] hasLast=new boolean[2];
    final Trace shot=new Trace(),preview=new Trace();
    final java.util.Random random=new java.util.Random();
    int phase=SELECT,mode,selection,challenge,player,ammo,shotLimit,score,combo,cleared,winner=-1;
    int pathCount,previewHit,revision,eventSerial,eventKind,turn,lastGain,maxBurst,stars,shotWeapon,respawnMask;
    float age,impactX,impactY,impactAge=10f,shotAge,moveLeft;
    boolean successful;
    String message="左右选择玩法，确认开始";
    static final class Trace {float x,y,vx,vy;int steps,hit;}

    void reset(){
        phase=SELECT;selection=mode=challenge=player=score=cleared=combo=maxBurst=stars=0;ammo=shotLimit=SHOTS;
        winner=-1;eventSerial=eventKind=respawnMask=0;impactAge=10;pathCount=0;turn=1;moveLeft=MOVE_BUDGET;
        for(int i=0;i<2;i++){px[i]=py[i]=vx[i]=vy[i]=hp[i]=lastSpawn[i]=0;alive[i]=hasLast[i]=fallen[i]=false;angles[i]=44;powers[i]=62;weapons[i]=PAN;rollingLeft[i]=tomatoLeft[i]=2;falls[i]=0;}
        for(int i=0;i<PLATES;i++)plateAlive[i]=false;
        message="左右选择玩法，上下选择单人关卡";revision++;
    }
    void begin(int selected){
        mode=selected;selection=selected;phase=MOVE;player=0;shotLimit=challenge==1?5:challenge==2?7:8;
        ammo=shotLimit;score=combo=cleared=maxBurst=stars=0;winner=-1;turn=1;age=shotAge=0;impactAge=10;
        lastGain=0;successful=false;moveLeft=MOVE_BUDGET;respawnMask=0;
        for(int i=0;i<2;i++){
            px[i]=i==0?(mode==SOLO?185:300):980;py[i]=FLOOR-27;lastSpawn[i]=px[i];
            vx[i]=vy[i]=0;hp[i]=100;alive[i]=i==0||mode==DUEL;hasLast[i]=fallen[i]=false;angles[i]=44;powers[i]=62;
            weapons[i]=PAN;rollingLeft[i]=tomatoLeft[i]=2;falls[i]=0;
        }
        for(int i=0;i<PLATES;i++){plateAlive[i]=true;targetX[i]=LEVEL_X[challenge][i];targetY[i]=LEVEL_Y[challenge][i];}
        shelfX[0]=challenge==1?750:challenge==2?805:560;shelfX[1]=challenge==1?970:challenge==2?995:920;
        shelfY[0]=challenge==1?416:challenge==2?378:390;shelfY[1]=challenge==2?290:310;
        shelfW[0]=shelfW[1]=challenge==2?170:180;
        message="先走位选厨具，确认后瞄准";refreshPreview();revision++;
    }
    void home(){phase=SELECT;selection=mode;revision++;}
    void chooseChallenge(int delta){if(phase==SELECT){challenge=((challenge+delta)%3+3)%3;revision++;}}
    void nextOrReplay(){if(mode==SOLO&&winner==0&&challenge<2)challenge++;begin(mode);}
    float minPosition(){return player==0?140:720;}
    float maxPosition(){return mode==SOLO?350:player==0?560:1145;}
    void move(float delta){
        if(phase!=MOVE||moveLeft<=0)return;
        float amount=Math.max(-moveLeft,Math.min(moveLeft,delta));
        float next=Math.max(minPosition(),Math.min(maxPosition(),px[player]+amount));
        float used=Math.abs(next-px[player]);if(used<0.001f)return;
        px[player]=next;moveLeft=Math.max(0,moveLeft-used);refreshPreview();revision++;
    }
    boolean available(int weapon){return weapon==PAN||(weapon==ROLLING?rollingLeft[player]>0:tomatoLeft[player]>0);}
    void cycleWeapon(int delta){
        if(phase!=MOVE)return;
        int next=weapons[player];for(int i=0;i<3;i++){next=(next+delta+3)%3;if(available(next))break;}
        weapons[player]=next;refreshPreview();revision++;
    }
    void lockPosition(){if(phase!=MOVE)return;phase=AIM;message="站位已锁定，调整弹道后确认投掷";refreshPreview();revision++;}
    void adjust(float angleDelta,float powerDelta){if(phase==AIM)setAim(angles[player]+angleDelta,powers[player]+powerDelta);}
    void setAim(float angle,float power){
        if(phase!=AIM||Float.isNaN(angle)||Float.isNaN(power))return;
        float a=Math.max(12,Math.min(80,angle)),p=Math.max(25,Math.min(100,power));
        if(a==angles[player]&&p==powers[player])return;
        angles[player]=a;powers[player]=p;refreshPreview();revision++;
    }
    void launch(Trace t){
        float rad=(float)Math.toRadians(angles[player]),dir=player==0?1:-1;
        float cs=(float)Math.cos(rad),sn=(float)Math.sin(rad),speed=260+6.2f*powers[player];
        t.x=px[player]+dir*cs*35;t.y=py[player]-20-sn*35;t.vx=cs*speed*dir;t.vy=-sn*speed;t.steps=0;t.hit=NONE;
    }
    void fire(){
        if(phase!=AIM)return;shotWeapon=weapons[player];if(!available(shotWeapon))return;
        if(shotWeapon==ROLLING)rollingLeft[player]--;if(shotWeapon==TOMATO)tomatoLeft[player]--;
        launch(shot);phase=FLY;age=shotAge=0;if(mode==SOLO)ammo--;
        lastGain=0;message="厨具出手！";event(FIRE_EVENT);revision++;
    }
    void advance(Trace t){
        t.x+=t.vx*DT;t.y+=t.vy*DT+0.5f*GRAVITY*DT*DT;t.vy+=GRAVITY*DT;t.steps++;
        if(mode==SOLO){
            for(int i=0;i<PLATES;i++)if(plateAlive[i]&&dist2(t.x,t.y,targetX[i],targetY[i])<=34*34){t.hit=PLATE+i;return;}
            for(int i=0;i<2;i++)if(t.x>=shelfX[i]-7&&t.x<=shelfX[i]+shelfW[i]+7&&t.y>=shelfY[i]-7&&t.y<=shelfY[i]+19){t.hit=SOLID;return;}
            if(challenge==2&&t.x>=713&&t.x<=751&&t.y>=413&&t.y<=FLOOR){t.hit=SOLID;return;}
        }else for(int i=0;i<2;i++)if(alive[i]&&(i!=player||t.steps>22)&&dist2(t.x,t.y,px[i],py[i]-8)<=34*34){t.hit=CHEF+i;return;}
        if(t.y>=FLOOR-5&&t.y<=612&&supported(t.x)){t.hit=SOLID;return;}
        if(t.x<-70||t.x>1350||t.y>790||t.y<-350||t.steps>=1200)t.hit=OUT;
    }
    boolean supported(float x){return mode==SOLO?x>=105&&x<=1180:(x>=105&&x<=595)||(x>=685&&x<=1180);}
    void refreshPreview(){
        launch(preview);pathCount=0;
        for(int i=0;i<1200;i++){advance(preview);if(i%6==0||preview.hit!=NONE){if(pathCount<pathX.length){pathX[pathCount]=preview.x;pathY[pathCount]=preview.y;pathCount++;}}if(preview.hit!=NONE)break;}
        previewHit=preview.hit;
    }
    void step(float dt){
        age+=dt;impactAge+=dt;
        if(phase==FLY){advance(shot);shotAge+=dt;if(shot.hit!=NONE)impact();}
        else if(phase==IMPACT){
            boolean moving=false;
            if(mode==DUEL)for(int i=0;i<2;i++)if(alive[i]&&!fallen[i]){
                float feet=py[i]+27;px[i]+=vx[i]*dt;vx[i]*=0.984f;vy[i]+=GRAVITY*dt;py[i]+=vy[i]*dt;
                if(vy[i]>=0&&feet<=FLOOR+1&&py[i]+27>=FLOOR&&supported(px[i])){py[i]=FLOOR-27;vy[i]=0;}
                if(hp[i]<=0){alive[i]=false;hp[i]=0;}
                else if(py[i]>755){fallen[i]=true;hp[i]=Math.max(0,hp[i]-FALL_DAMAGE);falls[i]++;vx[i]=vy[i]=0;if(hp[i]==0)alive[i]=false;revision++;}
                if(alive[i]&&!fallen[i]&&(Math.abs(vx[i])>4||vy[i]!=0))moving=true;
            }
            if(age>=0.85f&&(!moving||age>=2.6f))finishImpact();
        }else if(phase==RESPAWN&&age>=1.3f)nextTurn();
    }
    float splashRadius(int weapon){return weapon==TOMATO?125:90;}
    float plateRadius(int weapon){return weapon==TOMATO?110:70;}
    void impact(){
        impactX=shot.x;impactY=shot.y;impactAge=0;age=0;phase=IMPACT;
        hasLast[player]=true;lastX[player]=shot.x;lastY[player]=shot.y;successful=false;
        if(mode==SOLO){
            int hits=0;float radius=plateRadius(shotWeapon);
            for(int i=0;i<PLATES;i++)if(plateAlive[i]&&dist2(shot.x,shot.y,targetX[i],targetY[i])<=radius*radius){plateAlive[i]=false;cleared++;hits++;}
            maxBurst=Math.max(maxBurst,hits);
            if(hits>0){combo++;lastGain=hits*(100+Math.min(combo-1,4)*25);score+=lastGain;successful=true;message=hits>1?"一锅多响！":combo>1?"连击！保持手感":"餐盘击碎！";}
            else{combo=0;message=shot.hit==OUT?"飞出料理台，降低力度试试":"对照上一发落点微调";}
        }else{
            float radius=splashRadius(shotWeapon);
            for(int i=0;i<2;i++)if(alive[i]){
                float dx=px[i]-shot.x,dy=py[i]-8-shot.y,d=(float)Math.sqrt(dx*dx+dy*dy);
                if(d<=radius){
                    float f=1-d/(radius+20),damage=shotWeapon==ROLLING?5+5*f:shotWeapon==TOMATO?8+6*f:12+8*f;
                    float force=shotWeapon==ROLLING?135+85*f:shotWeapon==TOMATO?30+20*f:65+45*f;
                    hp[i]=Math.max(0,hp[i]-damage);float direction=Math.abs(dx)<1?(player==0?1:-1):(dx>0?1:-1);
                    vx[i]+=direction*force;vy[i]=shotWeapon==ROLLING?-120-45*f:-80-40*f;successful=true;
                }
            }
            message=successful?"命中！下一回合可走位调整":"没打中，记住落点再调整";
        }
        event(successful?HIT_EVENT:MISS_EVENT);revision++;
    }
    void end(int who,String why){phase=END;winner=who;message=why;event(END_EVENT);revision++;}
    void finishImpact(){
        if(mode==SOLO){
            if(cleared==PLATES||ammo==0){boolean clear=cleared==PLATES&&(challenge!=1||maxBurst>=2);stars=clear?ammo>=2?3:ammo>=1?2:1:0;end(clear?0:-1,clear?"餐盘全清，开饭！":"再试试另一种站位和厨具");return;}
            nextTurn();return;
        }
        // At the resolution deadline, never leave a chef suspended beyond a counter.
        for(int i=0;i<2;i++)if(alive[i]&&!fallen[i]){
            if(!supported(px[i])){fallen[i]=true;hp[i]=Math.max(0,hp[i]-FALL_DAMAGE);falls[i]++;if(hp[i]==0)alive[i]=false;}
            else{py[i]=FLOOR-27;vx[i]=vy[i]=0;}
        }
        if(!alive[0]||!alive[1]){end(alive[0]?0:alive[1]?1:-1,"体力耗尽，本局结束");return;}
        respawnMask=0;
        for(int i=0;i<2;i++)if(fallen[i]){respawn(i);respawnMask|=1<<i;}
        if(respawnMask!=0){phase=RESPAWN;age=0;message="落台扣 25 体力，换位重生！";revision++;return;}
        nextTurn();
    }
    void respawn(int who){
        float low=who==0?230:795,high=low+255,previous=lastSpawn[who];
        // Sample the available safe intervals; no fixed spawn-point cycle or retry loop.
        float leftLength=Math.max(0,Math.min(high,previous-70)-low);
        float rightStart=Math.max(low,previous+70),rightLength=Math.max(0,high-rightStart);
        float offset=random.nextFloat()*(leftLength+rightLength);
        float pick=offset<leftLength?low+offset:rightStart+offset-leftLength;
        px[who]=lastSpawn[who]=pick;py[who]=FLOOR-27;vx[who]=vy[who]=0;fallen[who]=false;
    }
    void nextTurn(){
        if(mode==DUEL){
            if(turn>=MAX_TURNS){end(Math.abs(hp[0]-hp[1])<0.01f?-1:hp[0]>hp[1]?0:1,"双方各 12 次投掷，按体力结算");return;}
            player=1-player;turn++;
        }else turn++;
        phase=MOVE;age=0;respawnMask=0;moveLeft=MOVE_BUDGET;if(!available(weapons[player]))weapons[player]=PAN;
        message="先走位选厨具，确认后瞄准";refreshPreview();revision++;
    }
    void event(int kind){eventKind=kind;eventSerial++;}
    static float dist2(float x,float y,float a,float b){float dx=x-a,dy=y-b;return dx*dx+dy*dy;}
}
