package tv.wanban.apps.ironoutpost;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

/** Native TV presentation for the one-map, three-wave prototype. */
public final class IronOutpostGame {
    static final int FX = 36, FY = 140;
    private static final int BG=0xFF101C22, PANEL=0xFF192B32, TEXT=0xFFF0EADB, MUTED=0xFFB4C3C3;
    private static final int MINT=0xFF7DE0C3, AMBER=0xFFF1C375, RED=0xFFFF947E;
    private static final Typeface BOLD=Typeface.create("sans-serif",Typeface.BOLD), NORMAL=Typeface.create("sans-serif",Typeface.NORMAL);
    final DefenseEngine engine=new DefenseEngine();
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap terrain;
    private int terrainVersion=-1;
    private long lastFrame=-1;
    private boolean confirmHeld;

    public boolean onAction(String action, boolean down) {
        int dir;
        switch(action) {
            case "move.up": dir=0; break;
            case "move.right": dir=1; break;
            case "move.down": dir=2; break;
            case "move.left": dir=3; break;
            case "confirm":
                if(down&&!confirmHeld) engine.confirm();
                confirmHeld=down; return true;
            default: return false;
        }
        if(down) engine.press(dir); else engine.release(dir);
        return true;
    }
    public void draw(Canvas c,long now) {
        float dt=lastFrame<0?0:Math.min(.05f,Math.max(0,(now-lastFrame)/1000f));
        lastFrame=now; engine.tick(dt); c.drawColor(BG);
        if(engine.state==DefenseEngine.TITLE) { title(c); return; }
        header(c); battlefield(c); sidebar(c);
        text(c,"方向键  移动与转向",36,701,20,MUTED,false);
        text(c,"自动开火",300,701,20,MINT,false); text(c,"OK  震荡清弹",485,701,20,TEXT,true);
        text(c,"返回  暂停",1094,701,20,MUTED,false);
        if(engine.state==DefenseEngine.BREAK) {
            rect(c,286,282,786,480,0xF0101C22); outline(c,286,282,786,480,MINT,2);
            text(c,"第 "+(engine.wave+1)+" 波守住了",376,339,34,TEXT,true);
            text(c,"战车修复 · 核心耐久保留",365,389,24,MUTED,false);
            text(c,(int)Math.ceil(engine.breakTimer)+" 秒后，下一波来袭",376,442,28,AMBER,true);
        }
        if(isGameOver()) result(c);
    }
    private void header(Canvas c) {
        text(c,"铁甲防线",36,62,34,TEXT,true); text(c,"守住核心 · 三波攻势",205,60,20,MUTED,false);
        text(c,"核心",485,55,20,MUTED,false);
        for(int i=0;i<8;i++) rect(c,545+i*27,35,565+i*27,59,i<engine.coreHp?(engine.coreHp<=3?RED:MINT):0xFF34464B);
        text(c,engine.coreHp+" / 8",786,56,23,TEXT,true); text(c,"战绩 "+engine.score,1060,57,23,AMBER,true);
        text(c,engine.noticeLeft>0?engine.notice:"守住正面，留意两翼补给与远程炮车",36,110,24,engine.coreFlash>0?RED:TEXT,true);
        int sec=(int)engine.elapsed;
        text(c,String.format(java.util.Locale.ROOT,"%02d:%02d",sec/60,sec%60),950,109,22,MUTED,false);
    }
    private void ensureTerrain() {
        if(terrain!=null&&terrainVersion==engine.mapRevision) return;
        if(terrain==null) terrain=Bitmap.createBitmap(1000,520,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(terrain); c.drawColor(0xFF1C3035);
        for(int r=0;r<13;r++) for(int col=0;col<25;col++) {
            int x=col*40,y=r*40;
            rect(c,x+1,y+1,x+39,y+39,(col+r)%2==0?0xFF20353A:0xFF1D3237);
            if(engine.map[r][col]==1) {
                rect(c,x+2,y+5,x+38,y+39,0xFF15282C); rect(c,x+2,y+2,x+38,y+34,0xFFB49168);
                rect(c,x+3,y+3,x+37,y+6,0xFFD5B78D); line(c,x+2,y+18,x+38,y+18,0xFF786349,2);
                line(c,x+15,y+3,x+15,y+17,0xFF786349,2); line(c,x+26,y+19,x+26,y+34,0xFF786349,2);
            } else if(engine.map[r][col]==2) {
                rect(c,x+2,y+2,x+38,y+38,0xFF63787C); rect(c,x+6,y+6,x+34,y+34,0xFF40585F);
                line(c,x+7,y+7,x+32,y+32,0xFF8BA1A4,2); line(c,x+32,y+7,x+7,y+32,0xFF8BA1A4,2);
            }
        }
        terrainVersion=engine.mapRevision;
    }
    private void battlefield(Canvas c) {
        c.save(); c.clipRect(FX,FY,FX+1000,FY+520);
        ensureTerrain(); c.drawBitmap(terrain,FX,FY,null); outline(c,FX,FY,FX+1000,FY+520,0xFF617273,1);
        for(int col:new int[]{3,12,21}) {float x=FX+col*40+20;line(c,x-10,FY+5,x,FY+15,RED,2);line(c,x+10,FY+5,x,FY+15,RED,2);}
        supply(c); core(c);
        for(DefenseEngine.Enemy e:engine.enemies) if(e.alive) {
            int color=e.type==0?RED:e.type==1?AMBER:0xFFD6AFE8; float x=FX+e.x,y=FY+e.y;
            tank(c,x,y,e.dir,color,e.type,false);
            if(e.type!=0) for(int n=0;n<e.hp;n++) rect(c,x-14+n*10,y-29,x-6+n*10,y-26,color);
            if(e.warn>0) {
                ring(c,x,y,27,RED,2); text(c,String.valueOf((int)Math.ceil(e.warn)),x-5,y-37,20,TEXT,true);
                for(int i=0;i<12;i++) {float f=i/12f,g=(i+.4f)/12f;line(c,x+(FX+500-x)*f,y+(FY+460-y)*f,x+(FX+500-x)*g,y+(FY+460-y)*g,0x88FF947E,1);}
            }
            if(e.stun>0) text(c,"×",x-7,y-33,23,MINT,true);
        }
        if(engine.playerHp>0) {
            float x=FX+engine.px,y=FY+engine.py;
            if(engine.playerShield>0) ring(c,x,y,25,0xAA7DE0C3,2);
            tank(c,x,y,engine.playerDir,engine.flash>0?TEXT:MINT,0,true);
            for(int i=0;i<3;i++) rect(c,x-16+i*12,y+25,x-6+i*12,y+29,i<engine.playerHp?MINT:0xFF536466);
        } else {ring(c,FX+500,FY+380,28,MINT,2);text(c,"返场 "+(int)Math.ceil(engine.respawn),FX+455,FY+345,22,TEXT,true);}
        for(DefenseEngine.Bullet b:engine.bullets) if(b.alive) {
            float x=FX+b.x,y=FY+b.y;
            if(b.mortar) {ring(c,FX+500,FY+460,35,RED,2);circle(c,x,y,7,RED);ring(c,x,y,10,AMBER,1);}
            else {float speed=b.friendly?650:235;line(c,x-b.vx/speed*10,y-b.vy/speed*10,x,y,b.friendly?0xFFFFF0BB:RED,b.friendly?4:6);}
        }
        for(DefenseEngine.Spark s:engine.sparks) if(s.life>0) circle(c,FX+s.x,FY+s.y,2.5f*s.life/s.maxLife+.5f,s.color);
        if(engine.pulseFx>0) ring(c,FX+engine.pulseX,FY+engine.pulseY,DefenseEngine.PULSE_RADIUS*(1-engine.pulseFx/.5f),MINT,3);
        if(engine.waveTime<2.5f&&engine.state==DefenseEngine.PLAY) {rect(c,377,318,695,390,0xEE101C22);text(c,"第 "+(engine.wave+1)+" 波  /  3",420,363,30,TEXT,true);}
        c.restore();
    }
    private void core(Canvas c) {
        float x=FX+500,y=FY+460; int color=engine.coreFlash>0?RED:engine.coreHp<=3?AMBER:MINT;
        ring(c,x,y,37,0xFF456460,2);rect(c,x-24,y-22,x+24,y+25,0xFF12282D);outline(c,x-24,y-22,x+24,y+25,color,2);
        rect(c,x-14,y-13,x+14,y+15,color);rect(c,x-5,y-22,x+5,y+23,0xFF28544D);
        line(c,x,y-22,x,y-42,color,3);line(c,x,y-41,x+16,y-35,color,3);text(c,"核心",x-23,y+49,20,TEXT,true);
        if(engine.coreFlash>0) circle(c,x+DefenseEngine.DX[engine.lastHitDir]*55,y+DefenseEngine.DY[engine.lastHitDir]*55,6,RED);
    }
    private void supply(Canvas c) {
        if(!engine.supplyAvailable) return;float x=FX+engine.supplyX(),y=FY+engine.supplyY();
        ring(c,x,y,38,MINT,2);rect(c,x-18,y-16,x+18,y+16,0xFF10282C);
        if(engine.repairSupply()) {rect(c,x-12,y-4,x+12,y+4,MINT);rect(c,x-4,y-12,x+4,y+12,MINT);}
        else for(int n=0;n<3;n++) rect(c,x-12+n*10,y-10,x-6+n*10,y+10,AMBER);
        text(c,engine.repairSupply()?"核心维修":"贯穿速射",x-44,y-48,22,TEXT,true);
        text(c,(int)Math.ceil(engine.supplyLeft)+" 秒",x-20,y+65,20,MINT,false);
        rect(c,x-35,y+40,x+35,y+45,0xFF536A69);rect(c,x-35,y+40,x-35+70*Math.min(1,engine.capture),y+45,MINT);
    }
    private void sidebar(Canvas c) {
        rect(c,1060,140,1244,660,PANEL);text(c,"攻势 "+(engine.wave+1)+" / 3",1078,177,25,TEXT,true);
        for(int i=0;i<3;i++) rect(c,1078+i*52,193,1122+i*52,198,i<=engine.wave?AMBER:0xFF425359);
        text(c,"待入场  "+(DefenseEngine.WAVE_COUNTS[engine.wave]-engine.spawned),1078,233,21,MUTED,false);
        text(c,"交战中  "+engine.aliveEnemies(),1078,264,21,MUTED,false);line(c,1078,284,1226,284,0xFF425359,1);
        text(c,"OK  震荡",1078,322,25,MINT,true);text(c,engine.skillCd<=0?"就绪 · 近身清弹":"充能 "+(int)Math.ceil(engine.skillCd)+" 秒",1078,354,20,engine.skillCd<=0?TEXT:MUTED,false);
        rect(c,1078,370,1226,375,0xFF425359);rect(c,1078,370,1078+148*(1-engine.skillCd/18),375,MINT);
        line(c,1078,396,1226,396,0xFF425359,1);text(c,"侧翼补给",1078,431,23,AMBER,true);
        if(engine.overdrive>0) {text(c,"贯穿速射生效",1078,465,20,TEXT,true);text(c,"剩余 "+(int)Math.ceil(engine.overdrive)+" 秒",1078,496,20,MINT,false);}
        else if(engine.supplyAvailable) {
            text(c,engine.repairSupply()?"右翼 · 核心 +3":"左翼 · 贯穿速射",1078,465,20,TEXT,true);
            text(c,"站稳 2 秒领取",1078,496,20,MUTED,false);text(c,"撤离前 "+(int)Math.ceil(engine.supplyLeft)+" 秒",1078,527,20,AMBER,false);
        } else {text(c,engine.supplyResolved?"本波补给已结束":"攻势开始后开放",1078,465,20,MUTED,false);text(c,engine.repairSupply()?"右翼维修站":"左翼军械站",1078,496,20,TEXT,false);}
        line(c,1078,552,1226,552,0xFF425359,1);text(c,"战车装甲",1078,586,21,MUTED,false);
        for(int i=0;i<3;i++) rect(c,1078+i*50,605,1118+i*50,616,i<engine.playerHp?MINT:0xFF425359);
        text(c,"损毁会消耗核心",1078,644,18,MUTED,false);
    }
    private void title(Canvas c) {
        text(c,"WANBAN / ARCADE  01",64,63,19,MINT,true);text(c,"铁甲防线",64,206,79,TEXT,true);
        text(c,"IRON FRONT",68,250,22,AMBER,false);rect(c,68,281,120,285,MINT);
        text(c,"出击抢补给，回防守核心。",68,345,30,TEXT,true);text(c,"一张战场 · 连守三波",68,393,24,MUTED,false);
        text(c,"方向键移动，战车朝前自动开火。",68,449,23,MUTED,false);text(c,"OK 释放震荡，清除近身炮弹。",68,488,23,MUTED,false);
        rect(c,68,543,458,605,MINT);text(c,"按 OK  守住防线",126,584,29,BG,true);text(c,"返回键暂停 · 一局约 3 分钟",68,656,21,MUTED,false);
        rect(c,676,105,1212,613,PANEL);outline(c,676,105,1212,613,0xFF476365,1);
        for(int i=0;i<12;i++) line(c,696,125+i*40,1192,125+i*40,0xFF263D43,1);
        for(int i=0;i<13;i++) line(c,696+i*40,125,696+i*40,593,0xFF263D43,1);
        for(int i=0;i<3;i++) {float x=766+i*176;tank(c,x,171+i%2*40,2,i==2?0xFFD6AFE8:RED,i,false);text(c,DefenseEngine.ENEMY_NAMES[i],x-34,128+i%2*40,22,MUTED,true);}
        for(int x=820;x<=1060;x+=40) if(x!=940) {rect(c,x,285,x+34,317,0xFFB49168);rect(c,x-80,425,x-46,457,0xFFB49168);}
        ring(c,766,355,32,AMBER,2);text(c,"补给",742,363,24,AMBER,true);tank(c,940,393,0,MINT,0,true);
        for(int y=263;y<360;y+=30) line(c,940,y,940,y+13,0xFFFFF0BB,4);
        line(c,766,395,766,513,0xFF58786F,2);line(c,766,513,940,513,MINT,2);rect(c,920,522,960,562,MINT);
        text(c,"核心",914,591,24,TEXT,true);text(c,"01  出击     02  夺补给     03  回防",700,656,22,MUTED,false);
    }
    private void result(Canvas c) {
        boolean won=engine.state==DefenseEngine.WON;rect(c,0,0,1280,720,0xCF091318);rect(c,315,125,965,602,PANEL);rect(c,315,125,965,131,won?MINT:RED);
        text(c,won?"防线守住了":"核心失守",390,217,53,won?MINT:RED,true);text(c,won?"三波攻势已击退":"下一次，提前处理突破车与炮车",390,265,25,TEXT,false);
        text(c,"战绩  "+engine.score,390,330,31,AMBER,true);text(c,"击毁敌车  "+engine.kills+"       夺取补给  "+engine.supplies,390,381,24,TEXT,false);
        text(c,"核心耐久  "+engine.coreHp+" / 8     战车损毁  "+engine.deaths,390,425,24,MUTED,false);
        rect(c,390,489,890,551,won?MINT:AMBER);text(c,"按 OK  再守一局",513,529,28,BG,true);text(c,"返回键打开宿主菜单",510,583,20,MUTED,false);
    }
    private void tank(Canvas c,float x,float y,int dir,int color,int type,boolean player) {
        rect(c,x-19,y-14,x+20,y+20,0x55071014);
        if(dir%2==0) {
            rect(c,x-17,y-18,x-10,y+18,0xFF0F2025);rect(c,x+10,y-18,x+17,y+18,0xFF0F2025);
            for(int i=-13;i<=13;i+=8) {line(c,x-16,y+i,x-11,y+i,color,2);line(c,x+11,y+i,x+16,y+i,color,2);}
        } else {
            rect(c,x-18,y-17,x+18,y-10,0xFF0F2025);rect(c,x-18,y+10,x+18,y+17,0xFF0F2025);
            for(int i=-13;i<=13;i+=8) {line(c,x+i,y-16,x+i,y-11,color,2);line(c,x+i,y+11,x+i,y+16,color,2);}
        }
        rect(c,x-11,y-13,x+11,y+13,color);rect(c,x-7,y-8,x+7,y+8,0xFF24454B);
        line(c,x,y,x+DefenseEngine.DX[dir]*(type==2?28:23),y+DefenseEngine.DY[dir]*(type==2?28:23),color,type==2?7:5);
        if(player) circle(c,x,y,3.5f,TEXT);
        else if(type==1) {line(c,x-7,y+10,x,y+3,color,2);line(c,x+7,y+10,x,y+3,color,2);}
        else if(type==2) ring(c,x,y,7,color,2);
    }
    private void text(Canvas c,String s,float x,float y,float size,int color,boolean bold) {p.setStyle(Paint.Style.FILL);p.setColor(color);p.setTextSize(size);p.setTextAlign(Paint.Align.LEFT);p.setTypeface(bold?BOLD:NORMAL);c.drawText(s,x,y,p);}
    private void rect(Canvas c,float x,float y,float r,float b,int color) {p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawRect(x,y,r,b,p);}
    private void outline(Canvas c,float x,float y,float r,float b,int color,float w) {p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w);p.setColor(color);c.drawRect(x,y,r,b,p);}
    private void line(Canvas c,float x,float y,float tx,float ty,int color,float w) {p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w);p.setColor(color);c.drawLine(x,y,tx,ty,p);}
    private void circle(Canvas c,float x,float y,float r,int color) {p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawCircle(x,y,r,p);}
    private void ring(Canvas c,float x,float y,float r,int color,float w) {p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w);p.setColor(color);c.drawCircle(x,y,r,p);}
    public void resetForStart() {engine.state=DefenseEngine.TITLE;engine.setPaused(false);confirmHeld=false;lastFrame=-1;}
    public int scoreValue() {return engine.score;}
    public boolean isGameOver() {return engine.state==DefenseEngine.WON||engine.state==DefenseEngine.LOST;}
    public void setHostPaused(boolean value) {engine.setPaused(value);confirmHeld=false;lastFrame=-1;}
}
