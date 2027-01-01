package tv.wanban.apps.ironoutpost;

import android.graphics.Canvas;
import java.util.*;

/** Behavioral regression and input-only policies; never bundled in the game. */
public final class IronOutpostChecks {
    static int checks;
    static void check(boolean condition,String reason) { checks++; if(!condition) throw new AssertionError(reason); }
    static void tick(DefenseEngine g,float seconds) { for(int i=0;i<Math.round(seconds/.025f);i++) g.tick(.025f); }
    static DefenseEngine fresh() { DefenseEngine g=new DefenseEngine();g.reset();g.spawnTimer=999;return g; }
    static void clean(DefenseEngine g) { for(DefenseEngine.Enemy e:g.enemies)e.alive=false;for(DefenseEngine.Bullet b:g.bullets)b.alive=false; }
    static DefenseEngine.Enemy enemy(DefenseEngine g,int type,float x,float y) {
        check(g.spawn(type,0),"spawn slot available");
        DefenseEngine.Enemy result=null;for(DefenseEngine.Enemy e:g.enemies)if(e.alive)result=e;
        result.x=x;result.y=y;result.col=(int)x/40;result.row=(int)y/40;result.moving=false;return result;
    }
    static DefenseEngine.Bullet bullet(DefenseEngine g,float x,float y,float vx,float vy,boolean friendly) {
        for(DefenseEngine.Bullet b:g.bullets)if(!b.alive){b.alive=true;b.x=x;b.y=y;b.vx=vx;b.vy=vy;b.friendly=friendly;b.mortar=false;b.life=5;b.pierce=0;b.lastEnemy=-1;return b;}
        throw new AssertionError("bullet capacity");
    }
    static void rules() {
        DefenseEngine g=fresh();
        for(int c:new int[]{3,12,21})check(g.coreField[c]<9999,"all enemy lanes reach core");
        check(g.coreField[6*25+3]<9999&&g.coreField[6*25+21]<9999,"both supplies reachable");
        g.px=500;g.py=260;g.press(1);g.tick(.025f);check(g.px==505,"movement begins immediately");
        g.press(0);g.tick(.025f);check(g.py==255&&g.playerDir==0,"turn mid-tile immediately");
        g.release(0);g.tick(.025f);check(g.px==510,"release restores previously held direction");
        g.press(1);g.press(0);g.press(1);check(g.heldDir()==0,"repeat DOWN cannot steal last real press");
        g.releaseInputs();g.px=500;g.py=260;g.playerDir=1;clean(g);g.fireCd=0;tick(g,.7f);
        int n=0;for(DefenseEngine.Bullet b:g.bullets)if(b.alive&&b.friendly)n++;check(n>=2,"unrestricted sustained fire");
        g=fresh();g.px=260;g.py=260;g.fireCd=99;g.press(2);tick(g,1);check(g.py<280,"tank cannot tunnel into brick wall");
        g=fresh();g.px=500;g.py=400;g.playerDir=2;tick(g,1);check(g.coreHp==8,"friendly shots never damage core");
        g=fresh();g.px=900;g.py=400;g.fireCd=99;
        DefenseEngine.Enemy e=enemy(g,0,140,260);e.stun=99;bullet(g,100,260,650,0,true);g.tick(.05f);g.tick(.05f);
        check(!e.alive&&g.kills==1,"swept shot hits a tank without tunneling");
        g=fresh();g.fireCd=99;DefenseEngine.Bullet a=bullet(g,100,260,650,0,true),b=bullet(g,130,260,-235,0,false);g.tick(.05f);
        check(!a.alive&&!b.alive,"opposing shells intercept");
        g=fresh();g.fireCd=99;e=enemy(g,2,140,260);e.stun=99;a=bullet(g,120,260,100,0,true);a.pierce=1;tick(g,.3f);
        check(e.hp==2,"piercing shot cannot repeatedly hurt same enemy");
        g=fresh();g.fireCd=99;a=bullet(g,260,110,0,650,true);tick(g,.1f);check(g.map[3][6]==0,"brick opens a sight line");
        g=fresh();g.fireCd=99;a=bullet(g,300,140,0,650,true);tick(g,.1f);check(g.map[4][7]==2,"steel remains intact");

        g=fresh();g.playerShield=0;g.damagePlayer();g.damagePlayer();check(g.playerHp==2,"player grace period prevents stacked hits");
        g.playerShield=0;g.damagePlayer();g.playerShield=0;g.damagePlayer();check(g.playerHp==0&&g.deaths==1&&g.coreHp==7,"wreck costs one core durability");
        tick(g,1.7f);check(g.playerHp==3&&g.playerShield>0&&g.px==500,"respawn gives full armor and grace");
        g=fresh();g.damageCore(100,400);g.damageCore(100,400);check(g.coreHp==7,"core grace period");
        g.coreHp=1;g.coreShield=0;g.spawned=10;g.damageCore(100,400);g.tick(.05f);check(g.state==DefenseEngine.LOST,"defeat cannot become a wave clear");

        g=fresh();g.fireCd=99;g.px=500;g.py=260;e=enemy(g,2,580,260);e.stun=0;e.warn=2;
        a=bullet(g,530,270,0,0,false);b=bullet(g,900,260,0,0,false);
        check(g.pulse()&&!a.alive&&b.alive&&e.stun>0&&e.warn==0,"pulse is local and interrupts nearby artillery");
        float cd=g.skillCd;check(!g.pulse()&&g.skillCd==cd,"cannot spam skill");
        g=fresh();g.fireCd=99;e=enemy(g,2,140,140);e.fireCd=0;g.tick(.025f);check(e.warn>2.9f,"artillery telegraphs before firing");
        tick(g,2);check(g.coreHp==8,"warning does not deal instant damage");g.hitEnemy(e,3);tick(g,4);check(g.coreHp==8,"kill before launch cancels artillery");
        g=fresh();g.fireCd=99;e=enemy(g,2,140,140);e.fireCd=0;tick(g,5.3f);check(g.coreHp==7,"unanswered artillery threatens core across cover");

        g=fresh();g.fireCd=99;g.waveTime=7;g.px=g.supplyX();g.py=g.supplyY();tick(g,1);check(g.supplies==0&&g.capture>.4f,"supply takes time");
        tick(g,1);check(g.supplies==1&&g.overdrive>19&&g.supplyResolved,"capture grants real firepower");
        tick(g,2);check(g.supplies==1,"supply cannot be farmed");
        g=fresh();g.wave=1;g.waveTime=7;g.coreHp=7;g.px=g.supplyX();g.py=g.supplyY();g.fireCd=99;tick(g,2);check(g.coreHp==8&&g.playerHp==3,"repair capped at max durability");
        g=fresh();g.waveTime=7;g.px=g.supplyX();g.py=g.supplyY();g.fireCd=99;e=enemy(g,1,160,260);e.stun=99;tick(g,2);check(g.supplies==0&&g.capture==0,"contested supply does not progress");
        g=fresh();g.waveTime=7;g.fireCd=99;tick(g,31);g.px=g.supplyX();g.py=g.supplyY();tick(g,2);check(g.supplyResolved&&g.supplies==0,"missed supply expires permanently");
        g=fresh();g.press(1);g.setPaused(true);float x=g.px,t=g.waveTime;g.confirm();tick(g,20);check(g.px==x&&g.waveTime==t&&g.heldDir()==-1&&g.skillCd==0,"host pause freezes rules and clears input");
        g.setPaused(false);g.tick(.025f);check(g.px==x,"resume never restores stuck movement");

        g=new DefenseEngine();g.reset();int transitions=0,old=0;
        for(int frame=0;frame<10000&&g.state!=DefenseEngine.WON;frame++){
            for(DefenseEngine.Enemy tank:g.enemies)if(tank.alive)g.hitEnemy(tank,9);
            g.tick(.025f);if(g.wave!=old){transitions++;old=g.wave;}
        }
        check(g.state==DefenseEngine.WON&&g.wave==2&&transitions==2&&g.kills==39,"all three scheduled waves terminate in victory");
    }

    static final class Context implements tv.wanban.sdk.AppContext {
        int submissions,score;
        public int designWidth(){return 1280;}public int designHeight(){return 720;}
        public java.io.InputStream openAsset(String n)throws java.io.IOException{throw new java.io.FileNotFoundException(n);}
        public String saveGet(String k){return null;}public void savePut(String k,String v){}public void saveRemove(String k){}
        public int bestScore(){return score;}public void submitScore(int s){score=Math.max(score,s);submissions++;}public void playAudio(String n){}
    }
    static void shot(IronOutpostGame g,String name)throws Exception{Canvas c=new Canvas();g.draw(c,1000);c.save("铁甲防线-"+name+"-v0.2.0");}
    static void screensAndInput()throws Exception {
        Context ctx=new Context();IronOutpostApp app=new IronOutpostApp(ctx);app.start(0);IronOutpostGame v=app.game;DefenseEngine g=v.engine;
        shot(v,"01-首页");app.onKeyDown("confirm",0);check(g.state==DefenseEngine.PLAY&&g.skillCd==0,"starting does not spend skill");
        app.onKeyDown("confirm",0);check(g.skillCd==0,"repeat does not activate skill");app.onKeyUp("confirm",0);
        app.onKeyDown("move.left",0);app.pause(0);float x=g.px;v.draw(new Canvas(),100000);check(g.px==x&&g.waveTime==0,"SDK pause actually freezes engine");
        app.resume(100000);v.draw(new Canvas(),200000);check(g.waveTime==0&&g.heldDir()==-1,"SDK resume drops elapsed pause time");
        app.onKeyDown("confirm",200000);app.onKeyUp("confirm",200000);check(g.skillCd>0,"OK activates skill");
        check(!app.onKeyDown("cancel",0)&&!app.onKeyDown("menu",0),"host owns back and no leftover bomb control");
        g.waveTime=12;g.supplyAvailable=true;g.supplyLeft=25;g.px=230;g.py=260;g.playerDir=3;g.capture=.6f;
        enemy(g,0,500,240);enemy(g,1,700,260);DefenseEngine.Enemy e=enemy(g,2,860,140);e.warn=2.2f;
        shot(v,"02-出击夺补给");g.coreHp=3;g.coreFlash=.6f;g.px=500;g.py=380;g.pulseFx=.3f;g.pulseX=g.px;g.pulseY=g.py;
        shot(v,"03-回防解围");g.wave=1;g.supplyLeft=20;g.coreFlash=0;g.pulseFx=0;g.coreHp=5;shot(v,"04-右翼维修站");
        g.state=DefenseEngine.BREAK;g.breakTimer=6;shot(v,"05-波间休整");g.state=DefenseEngine.WON;g.score=6380;g.kills=39;g.supplies=2;g.coreHp=5;shot(v,"06-守住防线");
        app.draw(new Canvas(),200001);int submissions=ctx.submissions;app.draw(new Canvas(),200002);check(ctx.submissions==submissions&&submissions==1,"submit score once on terminal transition");
        g.state=DefenseEngine.LOST;g.coreHp=0;shot(v,"07-核心失守");g.stateTime=0;app.onKeyDown("confirm",0);check(g.state==DefenseEngine.LOST,"terminal input grace");
        app.onKeyUp("confirm",0);g.stateTime=1;app.onKeyDown("confirm",0);check(g.state==DefenseEngine.PLAY&&g.wave==0&&g.coreHp==8,"retry resets full run");
        check(Canvas.overflows==0,"all text fits viewport");
    }

    static int lastDir=-1;
    static void steer(DefenseEngine g,int dir){if(lastDir!=dir){g.releaseInputs();if(dir>=0)g.press(dir);lastDir=dir;}}
    static boolean sight(DefenseEngine g,int c,int r,int tc,int tr){
        if(c!=tc&&r!=tr)return false;int dx=Integer.compare(tc,c),dy=Integer.compare(tr,r);
        while(c!=tc||r!=tr){if(g.map[r][c]!=0)return false;c+=dx;r+=dy;}return true;
    }
    // Input-only route planner. It neither changes health nor deletes enemies/projectiles.
    static void bot(DefenseEngine g,int policy,int frame){
        if(g.state!=DefenseEngine.PLAY){steer(g,-1);return;}
        if(policy==0){steer(g,-1);return;}
        if(policy==1){steer(g,-1);if(g.skillCd<=0)g.pulse();return;}
        if(g.skillCd<=0){boolean danger=false;for(DefenseEngine.Bullet b:g.bullets)if(b.alive&&!b.friendly&&DefenseEngine.distance(g.px,g.py,b.x,b.y)<110)danger=true;for(DefenseEngine.Enemy e:g.enemies)if(e.alive&&DefenseEngine.distance(g.px,g.py,e.x,e.y)<150)danger=true;if(danger)g.pulse();}
        float tx=500,ty=360;DefenseEngine.Enemy target=null;float best=-99999;
        for(DefenseEngine.Enemy e:g.enemies)if(e.alive){float s=(e.type==2?320:0)+(e.y>300?400:0)-DefenseEngine.distance(g.px,g.py,e.x,e.y)*.3f;if(s>best){best=s;target=e;}}
        boolean getSupply=g.supplyAvailable&&g.supplyLeft>3;
        for(DefenseEngine.Enemy e:g.enemies)if(e.alive&&((e.type==0&&e.y>250)||(e.type==2&&e.warn>0)))getSupply=false;
        if(getSupply){tx=g.supplyX();ty=g.supplyY();}
        else if(target!=null){tx=target.x;ty=target.y;}
        if(!getSupply&&target!=null&&(Math.abs(g.px-tx)<13||Math.abs(g.py-ty)<13)
                &&sight(g,(int)g.px/40,(int)g.py/40,(int)tx/40,(int)ty/40)){
            int aim=Math.abs(g.px-tx)<13?(ty>g.py?2:0):(tx>g.px?1:3);
            steer(g,DefenseEngine.distance(g.px,g.py,tx,ty)<110&&g.playerDir==aim?-1:aim);return;
        }
        if(getSupply&&DefenseEngine.distance(g.px,g.py,tx,ty)<12){steer(g,-1);return;}
        int start=(int)g.py/40*25+(int)g.px/40;int[] dist=new int[325],first=new int[325],q=new int[325];Arrays.fill(dist,9999);Arrays.fill(first,-1);dist[start]=0;int head=0,tail=0;q[tail++]=start;
        int chosen=start;float cost=99999;
        while(head<tail){int n=q[head++],c=n%25,r=n/25;float x=c*40+20,y=r*40+20;
            float score=Math.abs(x-tx)+Math.abs(y-ty)+dist[n]*12;
            if(!getSupply&&target!=null&&(c==(int)tx/40||r==(int)ty/40)&&sight(g,c,r,(int)tx/40,(int)ty/40))score=dist[n]*12+Math.abs(DefenseEngine.distance(x,y,tx,ty)-160)*.2f-400;
            if(score<cost){cost=score;chosen=n;}
            for(int d=0;d<4;d++){int nc=c+DefenseEngine.DX[d],nr=r+DefenseEngine.DY[d];if(nc<0||nr<0||nc>=25||nr>=13||!g.canStand(nc*40+20,nr*40+20,13))continue;int k=nr*25+nc;if(dist[k]<9999)continue;dist[k]=dist[n]+1;first[k]=n==start?d:first[n];q[tail++]=k;}
        }
        int d=first[chosen];
        if(chosen==start){float cx=start%25*40+20,cy=start/25*40+20;
            if(Math.abs(g.px-cx)>2)d=g.px>cx?3:1;else if(Math.abs(g.py-cy)>2)d=g.py>cy?0:2;
        }
        // Align at centers before turning: the bot uses the same collision model as a remote.
        if(d%2==0&&d>=0&&Math.abs(g.px-((int)g.px/40*40+20))>3)d=g.px%40>20?3:1;
        else if(d%2==1&&Math.abs(g.py-((int)g.py/40*40+20))>3)d=g.py%40>20?0:2;
        steer(g,d);
    }
    static void simulations()throws Exception{
        for(int policy=0;policy<3;policy++){IronOutpostGame live=new IronOutpostGame();DefenseEngine g=live.engine;g.reset();lastDir=-1;int frame=0;boolean firstShot=false,secondShot=false;
            for(;frame<16000&&g.state!=DefenseEngine.WON&&g.state!=DefenseEngine.LOST;frame++){
                if(frame%4==0)bot(g,policy,frame);g.tick(.025f);
                if(policy==2&&!firstShot&&g.elapsed>=14){shot(live,"08-实战回放-首波出击");firstShot=true;}
                if(policy==2&&!secondShot&&g.elapsed>=100){shot(live,"09-实战回放-最后攻势");secondShot=true;}
                if(policy==2&&Boolean.getBoolean("debug.bot")&&frame%200==0){
                    System.out.printf("DEBUG %.1f pos=%.0f,%.0f dir=%d hp=%d core=%d held=%d%n",g.elapsed,g.px,g.py,g.playerDir,g.playerHp,g.coreHp,g.heldDir());
                    for(DefenseEngine.Enemy enemy:g.enemies)if(enemy.alive)System.out.printf("  enemy type=%d hp=%d xy=%.0f,%.0f warn=%.1f%n",enemy.type,enemy.hp,enemy.x,enemy.y,enemy.warn);
                }
                check(g.coreHp>=0&&g.coreHp<=8&&g.playerHp>=0&&g.playerHp<=3,"simulation health bounds");
                check(g.px>=13&&g.px<987&&g.py>=13&&g.py<507,"simulation movement bounds");
            }
            System.out.printf(java.util.Locale.ROOT,"Policy %d (idle/camp/active): state=%d wave=%d kills=%d supplies=%d core=%d time=%.1fs%n",policy,g.state,g.wave+1,g.kills,g.supplies,g.coreHp,g.elapsed);
            check(g.state==DefenseEngine.WON||g.state==DefenseEngine.LOST,"run terminates without stalled unreachable enemy");
            if(policy==0||policy==1)check(g.state==DefenseEngine.LOST,"stationary camping cannot win automatically");
            else {check(g.state==DefenseEngine.WON&&g.supplies>0,"moving, capturing and defending can win through real controls");shot(live,"10-实战回放-完整通关");}
        }
    }
    public static void main(String[] args)throws Exception{rules();screensAndInput();simulations();System.out.println("PASS: "+checks+" rule, input, pause, simulation and rendering assertions");}
}
