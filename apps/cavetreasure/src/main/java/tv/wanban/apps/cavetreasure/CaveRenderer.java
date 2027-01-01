package tv.wanban.apps.cavetreasure;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;

/** Entire production scene is vector Canvas, including treasure and miner icons. */
final class CaveRenderer {
    private static final int BG=0xff181613,PANEL=0xff28231d,FLOOR=0xff68543d,EDGE=0xff514536;
    private static final int TEXT=0xfff3e6cd,MUTED=0xffbcae94,GOLD=0xffedbf6a,TEAL=0xff89c6a5,RED=0xffe99275;
    private static final int MX=44,MY=150,S=56;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final RectF rect=new RectF();
    private final Typeface regular=Typeface.create("sans-serif",Typeface.NORMAL),bold=Typeface.create("sans-serif",Typeface.BOLD);
    private Canvas c;
    private CaveEngine cached;
    private int revision=-1,cachedState=-1,cachedBest=-1,cachedPrevious=-1,back,margin;
    private final String[] ui=new String[20];
    private static final float[][] SHAPES={{-16,8,-10,-7,10,-7,16,8},{0,-16,12,-5,8,12,-8,12,-12,-5},
        {-16,-16,7,-20,19,-2,11,17,-13,18,-21,2},{-6,5,0,-6,6,5}};
    void prepare(CaveEngine e,int best,int previous){
        if(cached==e&&revision==e.revision&&cachedState==e.state&&cachedBest==best&&cachedPrevious==previous)return;
        cached=e;revision=e.revision;cachedState=e.state;cachedBest=best;cachedPrevious=previous;
        back=e.returnCost();margin=back<0?-999:e.remaining-back;
        ui[0]="矿洞 #"+e.seedCode()+"  /  一步一回合";ui[1]="最高带出  "+best;
        ui[2]=e.remaining<10?"0"+e.remaining:Integer.toString(e.remaining);ui[3]=Integer.toString(e.bag);
        ui[4]="负重 "+e.weight+" / 6";ui[5]="炸药 ×"+e.bombs;ui[6]=back<0?"已断路":back+" 次行动";
        ui[7]=back<0?(e.bombs>0?"看看炸药能否开出路":"回程已封死"):margin<0?"行动不够，试着炸开近路":margin==0?"刚好够回去，别再挖了！":margin<=4?"仅余 "+margin+" 次余量 · 该撤了":"还可花 "+margin+" 次 · 未计新爆破";
        int next=e.nextCollapse();ui[8]=next>0?"裂缝：余 "+next+" 次时封路":"裂缝均已塌落封路";ui[9]=e.actionLabel();
        ui[10]="本局委托 · "+CaveCommission.NAMES[e.commission]+"  +"+CaveCommission.REWARD[e.commission];
        StringBuilder progress=new StringBuilder();
        for(int t=1;t<=3;t++)if(CaveCommission.NEED[e.commission][t]>0){
            if(progress.length()>0)progress.append("  /  ");
            progress.append(CaveEngine.NAMES[t]).append(' ').append(Math.min(e.collected[t],CaveCommission.NEED[e.commission][t])).append('/').append(CaveCommission.NEED[e.commission][t]);
        }ui[11]=progress.toString();
        ui[12]=e.state==CaveEngine.LOST?"未带出 · 委托奖励 0":e.state==CaveEngine.ESCAPED?(e.commissionReady()?"已交付 · 奖励计入带出总分":"未完成 · 不扣分"):e.commissionReady()?"已集齐！撤离后兑现奖励":"可选目标 · 安全带出才发奖";
        ui[13]=e.state==CaveEngine.ESCAPED?Integer.toString(e.banked()):"0";
        ui[14]=e.state==CaveEngine.ESCAPED?"宝物 "+e.bag+"  +  委托 "+e.commissionBonus()+"  =  "+e.banked():"背包遗失 "+e.bag+" · 委托奖励 0";
        ui[15]="挖到  "+e.collected[1]+" 金块  /  "+e.collected[2]+" 翡翠  /  "+e.collected[3]+" 红宝石";
        ui[16]="消耗 "+(CaveEngine.LIMIT-e.remaining)+" 次行动 · 爆破 "+e.blasts+" 次 · 剩余 "+e.remaining+" 次";
        for(int t=1;t<=3;t++)ui[16+t]=CaveEngine.NAMES[t]+"  "+CaveEngine.VALUE[t]+" / "+CaveEngine.WEIGHT[t]+"格";
    }
    void draw(Canvas canvas,CaveEngine e,int best,int previousBest,boolean paused,long now){
        prepare(e,best,previousBest);c=canvas;c.drawColor(BG);
        text("矿洞探宝",44,54,30,TEXT,true);text(ui[0],224,52,19,MUTED,false);
        text(ui[1],1236,52,22,GOLD,true,Paint.Align.RIGHT);
        text("距整洞塌方",44,102,20,MUTED,false);
        text(ui[2],184,110,42,e.remaining<=10?RED:GOLD,true);
        text("次行动",248,104,19,MUTED,false);
        round(350,85,884,99,7,EDGE);round(350,85,350+534f*e.remaining/CaveEngine.LIMIT,99,7,e.remaining<=10?RED:GOLD);
        text("思考不扣时 · 转向 / 撞墙不扣行动",350,128,18,MUTED,false);
        drawMap(e,now);
        drawSidebar(e,back,margin);

        if(e.state==CaveEngine.TITLE)title();
        else if(e.state==CaveEngine.ESCAPED||e.state==CaveEngine.LOST)result(e,previousBest);
        if(paused)pauseOverlay();
    }
    private void drawMap(CaveEngine e,long now){
        round(MX-6,MY-6,MX+15*S+6,MY+9*S+6,12,0xff100e0c);
        fill(MX,MY,MX+15*S,MY+9*S,0xff1c1916);
        for(int y=0;y<9;y++)for(int x=0;x<15;x++){int i=y*15+x,t=e.tiles[i];float a=MX+x*S,b=MY+y*S;
            if(t==CaveEngine.WALL){
                if((x+y)%3==0){line(a+14,b+23,a+28,b+18,0xff3d3328,2);line(a+28,b+18,a+40,b+30,0xff3d3328,2);}
                continue;
            }
            if(t==CaveEngine.ROCK){
                shape(2,a+28,b+28,1,0xffb59a60);
                line(a+15,b+12,a+32,b+26,0xff283032,3);line(a+32,b+26,a+23,b+45,0xff283032,3);
                text("炸",a+36,b+43,19,0xff241d15,true,Paint.Align.CENTER);continue;
            }
            if(t==CaveEngine.SEALED){
                fill(a+1,b+1,a+S-1,b+S-1,0xff3e2928);shape(2,a+24,b+30,.9f,0xff71615b);
                line(a+10,b+10,a+46,b+46,RED,5);line(a+46,b+10,a+10,b+46,RED,5);continue;
            }
            // One visible tile is one move: muted soil, dark gutters, warm stone edging.
            round(a+2,b+2,a+S-2,b+S-2,3,FLOOR);
            outline(a+2.5f,b+2.5f,a+S-2.5f,b+S-2.5f,3,0xff8f734c,1);
            line(a+7,b+5,a+S-7,b+5,0xff967951,1);
            circle(a+28,b+28,e.visited[i]?3:1.5f,e.visited[i]?0xffc4a779:0xff9b7d52);
            if(t==CaveEngine.RUBBLE){
                for(int k=0;k<3;k++)shape(3,a+14+k*14,b+21+k%2*4,1,0xff4c5047);
                text("3次",a+28,b+46,18,0xff241d15,true,Paint.Align.CENTER);
            }else if(t==CaveEngine.CRACK){
                line(a+12,b+6,a+29,b+19,0xff693c32,4);line(a+29,b+19,a+21,b+30,0xff693c32,4);line(a+29,b+19,a+44,b+7,0xff693c32,4);
                round(a+2,b+32,a+54,b+54,3,0xff68382c);
                text(e.threshold[i]==18?"余18塌":"余10塌",a+28,b+49,16,TEXT,true,Paint.Align.CENTER);
                if(e.remaining-e.threshold[i]<=3)outline(a+2,b+2,a+54,b+54,2,RED,3);
            }
            if(e.loot[i]>0)circle(a+28,b+25,20,0xff352c21);
            if(e.loot[i]>0)treasure(e.loot[i],a+28,b+25,1);
            if(x==1&&y==4){
                round(a+7,b+7,a+S-7,b+S-7,7,0xff3d4a36);outline(a+7,b+7,a+S-7,b+S-7,7,TEAL,2);
                text("入口",a+28,b+45,16,TEAL,true,Paint.Align.CENTER);
                line(a+18,b+21,a+38,b+21,TEAL,3);line(a+18,b+21,a+25,b+14,TEAL,3);line(a+18,b+21,a+25,b+28,TEAL,3);
            }
        }
        int target=e.target();
        if(e.state==CaveEngine.PLAY&&target>=0&&target<e.tiles.length&&e.tiles[target]==CaveEngine.ROCK)
            outline(MX+target%15*S+1,MY+target/15*S+1,MX+target%15*S+S-1,MY+target/15*S+S-1,5,GOLD,3);
        float px=MX+e.x*S+28,py=MY+e.y*S+28;
        outline(px-25,py-25,px+25,py+25,8,TEAL,3);
        circle(px,py+4,15,0xff29231b);round(px-10,py+2,px+10,py+15,4,TEAL);
        circle(px,py-7,11,0xffd7b993);round(px-13,py-16,px+13,py-7,4,GOLD);
        circle(px+4,py-13,7,0xff9c783e);circle(px+4,py-13,4,0xffffdf94);
        float dx=CaveEngine.DX[e.facing],dy=CaveEngine.DY[e.facing];
        circle(px+dx*23,py+dy*23,4,TEXT);
        if(e.loot[e.index()]>0){treasure(e.loot[e.index()],px+19,py-20,.48f);}
    }
    private void drawSidebar(CaveEngine e,int back,int margin){
        round(914,82,1236,246,12,PANEL);
        text("背包里的 · 尚未带出",936,112,19,MUTED,false);
        text(ui[3],936,164,44,GOLD,true);text("金币",1208,161,19,MUTED,false,Paint.Align.RIGHT);
        for(int i=0;i<CaveEngine.CAPACITY;i++)round(936+i*44,184,972+i*44,196,3,i<e.weight?GOLD:EDGE);
        text(ui[4],936,224,18,TEXT,false);text(ui[5],1214,224,19,e.bombs>0?GOLD:MUTED,true,Paint.Align.RIGHT);
        round(914,258,1236,378,12,PANEL);
        text("徒步回程（含即将塌落）",936,288,18,MUTED,false);
        text(ui[6],936,329,30,margin<0?RED:TEAL,true);
        text(ui[7],936,358,18,margin<=4?RED:MUTED,false);
        round(914,390,1236,492,10,0xff3b3021);outline(914,390,1236,492,10,e.commissionReady()?TEAL:EDGE,1);
        text(ui[10],928,418,18,GOLD,true);text(ui[11],928,449,22,TEXT,true);text(ui[12],928,478,17,e.commissionReady()?TEAL:MUTED,false);
        for(int t=1;t<=3;t++){float y=518+(t-1)*28;treasure(t,938,y-6,.5f);text(ui[16+t],960,y,18,MUTED,false);}
        text(ui[8],924,606,18,RED,true);text("碎石 3次 · 岩块面前 OK 爆破",924,633,17,MUTED,false);
        round(914,647,1236,693,9,0xff3f4732);outline(914,647,1236,693,9,TEAL,1);text(ui[9],1075,678,20,TEAL,true,Paint.Align.CENTER);
        round(44,663,884,693,6,0xff28221b);text(e.message,55,685,18,TEXT,false);
        text("方向键移动   OK 挖宝 / 爆破   返回暂停     土格可走 · 暗墙禁行 · 黄岩可炸 · 叉号封路",44,718,17,MUTED,false);
    }
    private void title(){
        scrim();round(248,136,1032,594,18,0xff2b251e);outline(248,136,1032,594,18,EDGE,2);
        text("一趟矿洞，一场取舍",640,188,20,TEAL,true,Paint.Align.CENTER);
        text("矿洞探宝",640,260,60,TEXT,true,Paint.Align.CENTER);
        text("进矿捡宝，塌方前回到入口。",640,310,26,GOLD,true,Paint.Align.CENTER);
        text("带出来的，才算你的。",640,348,26,GOLD,true,Paint.Align.CENTER);
        text("方向键走一步 · OK 挖宝 / 炸岩块 · 思考不扣时",640,408,22,TEXT,false,Paint.Align.CENTER);
        text("40 次行动 / 背包 6 格 / 炸药 1 包 / 返回入口自动结算",640,446,21,MUTED,false,Paint.Align.CENTER);
        round(422,485,858,550,9,TEAL);outline(416,479,864,556,12,TEAL,2);
        text("OK   下矿试一趟",640,528,28,BG,true,Paint.Align.CENTER);
        text("一步一格 · 委托带出领奖 · 未完成不扣分 · 原图重试保留委托",640,580,18,TEAL,false,Paint.Align.CENTER);
    }
    private void result(CaveEngine e,int previousBest){
        boolean won=e.state==CaveEngine.ESCAPED;int accent=won?TEAL:RED;
        scrim();round(278,108,1002,616,18,0xff2b251e);outline(278,108,1002,616,18,accent,2);
        text(won?"安全出矿":"塌方了",640,169,42,accent,true,Paint.Align.CENTER);
        text("本次带出总分",640,208,22,TEXT,false,Paint.Align.CENTER);text(ui[13],640,274,58,won?GOLD:RED,true,Paint.Align.CENTER);
        text(ui[14],640,310,22,GOLD,true,Paint.Align.CENTER);text(ui[11],640,347,21,TEXT,false,Paint.Align.CENTER);
        text(ui[12],640,379,21,e.commissionBonus()>0?TEAL:MUTED,true,Paint.Align.CENTER);
        text(e.reason,640,414,19,TEXT,false,Paint.Align.CENTER);text(ui[15],640,447,20,MUTED,false,Paint.Align.CENTER);
        text(ui[16],640,478,20,MUTED,false,Paint.Align.CENTER);
        text(won&&e.banked()>previousBest?"刷新最高带出！":won?"舍得回来，也是本事。":"再试一次，把回程也算进去。",640,512,22,accent,true,Paint.Align.CENTER);
        round(422,530,858,580,9,accent);outline(416,524,864,586,12,accent,2);text("OK   探索新矿洞",640,564,26,BG,true,Paint.Align.CENTER);
        text("↑ 重试此矿洞    ← 首页    返回 暂停 / 退出",640,607,18,MUTED,false,Paint.Align.CENTER);
    }
    private void pauseOverlay(){scrim();round(385,269,895,445,14,PANEL);text("已暂停",640,334,36,TEAL,true,Paint.Align.CENTER);text("Esc / P 继续 · 思考不会消耗行动",640,392,22,TEXT,false,Paint.Align.CENTER);}
    private void shape(int kind,float x,float y,float scale,int col){
        float[] pts=SHAPES[kind];path.reset();path.moveTo(x+pts[0]*scale,y+pts[1]*scale);
        for(int i=2;i<pts.length;i+=2)path.lineTo(x+pts[i]*scale,y+pts[i+1]*scale);path.close();
        p.setColor(col);p.setStyle(Paint.Style.FILL);c.drawPath(path,p);
    }
    private void treasure(int type,float x,float y,float scale){
        shape(type==1?0:1,x,y,scale,type==1?GOLD:type==2?TEAL:RED);
        if(type==1)line(x-10*scale,y-7*scale,x+10*scale,y-7*scale,TEXT,2);
        else line(x,y-13*scale,x-4*scale,y+7*scale,TEXT,2);
    }
    private void scrim(){fill(0,0,1280,720,0xd8100e0b);}
    private void circle(float x,float y,float r,int col){p.setColor(col);p.setStyle(Paint.Style.FILL);c.drawCircle(x,y,r,p);}
    private void line(float x,float y,float xx,float yy,int col,float width){p.setColor(col);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(width);c.drawLine(x,y,xx,yy,p);p.setStyle(Paint.Style.FILL);}
    private void fill(float x,float y,float r,float b,int col){p.setColor(col);p.setStyle(Paint.Style.FILL);c.drawRect(x,y,r,b,p);}
    private void round(float x,float y,float r,float b,float rad,int col){rect.set(x,y,r,b);p.setColor(col);p.setStyle(Paint.Style.FILL);c.drawRoundRect(rect,rad,rad,p);}
    private void outline(float x,float y,float r,float b,float rad,int col,float width){rect.set(x,y,r,b);p.setColor(col);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(width);c.drawRoundRect(rect,rad,rad,p);p.setStyle(Paint.Style.FILL);}
    private void text(String s,float x,float y,float size,int col,boolean heavy){text(s,x,y,size,col,heavy,Paint.Align.LEFT);}
    private void text(String s,float x,float y,float size,int col,boolean heavy,Paint.Align align){p.setColor(col);p.setTextSize(size);p.setStyle(Paint.Style.FILL);p.setTypeface(heavy?bold:regular);p.setTextAlign(align);c.drawText(s,x,y,p);}
}
