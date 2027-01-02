package tv.wanban.apps.hexwar;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;

/** Reused paths, paints and cached controller text. No per-frame object construction. */
final class HexWarView {
    static final float R=52, W=90.06664f, X0=122.1168f, Y0=145;
    static final int INK=0xff142d32,PANEL=0xff203e43,TEXT=0xfff6f2df,MUTED=0xffbbccc3,GOLD=0xfff3c76b,TEAL=0xff69dac6,RED=0xffe58d71;
    static final String[] LEVEL_NUM={"01","02","03","04","05","06"};
    private static final String[] HOME_BUTTONS={"继续征途","新征途","经典六关","操作说明"},BAR={"下一队员","结束回合","战术说明","关卡选择"},ORDERS={"选择攻击","待机","撤回移动","战技"};
    private static final String[] EXP_OPTIONS={"继续战斗","下一队员","结束回合","队伍与战术","保存并回标题","练习重试本战"};
    private static final String[] CAMP_BUTTONS={"招募医师  ·  25 军资","全体治疗 35%  ·  15 军资","整备完毕，选择下一战","保存并回标题"};
    private static final String[] OPTION_TEXT={"继续战斗","下一队员","结束回合","操作说明","关卡选择","重开本关"};
    private static final String[] WIN_BUTTONS={"下一关","重试本关","关卡选择"},LOSE_BUTTONS={"重试本关","关卡选择","返回标题"};
    private static final String[] HELP_LINES={
        "01   方向键移动光标，OK 选兵，再选亮色格确认移动。",
        "02   红色描边是可攻击敌人。选中目标时会显示预计伤害。",
        "03   移动后自动选择可攻击目标；方向键切目标，OK 攻击。",
        "04   返回可回到指令、撤回移动或取消选兵；空闲时返回打开宿主暂停。",
        "05   在队员原地按 OK 可下指令；底部按钮提供换兵与结束回合。",
        "06   每名队员每回合最多移动一次、攻击一次。攻击或待机会结束行动。",
        "07   林地：移动消耗 2，受伤减少 2。山石：不能通过。平地／道路消耗 1。",
        "08   剑士重甲近战；弓手射程 3；法师射程 2，法术无视护甲。",
        "09   远射按格距判定，可越过山石。点按棋子、格子与按钮也能操作。"
    };
    final HexWarGame a;
    final HexWarEngine g;
    final float[] cx=new float[72],cy=new float[72];
    private final float[] px=new float[10],py=new float[10],fromX=new float[10],fromY=new float[10],moving=new float[10],dying=new float[10];
    private final Paint fill=new Paint(3),line=new Paint(3),text=new Paint(3);
    private final RectF rect=new RectF();
    private final Path shape=new Path();
    private final Path[] hexes=new Path[72];
    private float hitClock;
    private int hitCell=-1,hitAttacker=-1;
    private String damageText="";

    HexWarView(HexWarGame app){
        a=app;g=a.g;fill.setStyle(Paint.Style.FILL);line.setStyle(Paint.Style.STROKE);
        for(int i=0;i<72;i++){
            int row=i/12;cx[i]=X0+(i%12+(row&1)*.5f)*W;cy[i]=Y0+row*78;
            Path p=new Path();for(int k=0;k<6;k++){double t=Math.PI/180*(60*k-30);float x=cx[i]+(float)Math.cos(t)*R,y=cy[i]+(float)Math.sin(t)*R;if(k==0)p.moveTo(x,y);else p.lineTo(x,y);}p.close();hexes[i]=p;
        }
    }
    void reset(){hitClock=0;hitCell=hitAttacker=-1;for(int i=0;i<g.count;i++){px[i]=fromX[i]=cx[g.units[i].cell];py[i]=fromY[i]=cy[g.units[i].cell];moving[i]=1;dying[i]=0;}}
    void event(){
        if(g.eventType==HexWarEngine.EV_MOVE&&g.eventUnit>=0){int i=g.eventUnit;fromX[i]=px[i];fromY[i]=py[i];moving[i]=0;a.sound("move.wav");}
        else if(g.eventType==HexWarEngine.EV_HIT&&g.eventTarget>=0){hitCell=g.eventTo;hitAttacker=g.eventUnit;hitClock=.65f;damageText=g.eventDamage<0?"+"+(-g.eventDamage):"−"+g.eventDamage;if(!g.units[g.eventTarget].alive)dying[g.eventTarget]=.4f;a.sound("hit.wav");}
        else if(g.eventType==HexWarEngine.EV_TURN)a.sound("turn.wav");
    }
    void animate(float dt){
        hitClock=Math.max(0,hitClock-dt);
        for(int i=0;i<g.count;i++){
            HexWarEngine.Unit u=g.units[i];int steps=Math.max(1,u.pathLength-1);
            moving[i]=Math.min(1,moving[i]+dt/(steps*.13f));
            if(u.pathLength>1&&moving[i]<1){
                float progress=moving[i]*steps;int segment=Math.min(steps-1,(int)progress);float local=progress-segment;
                float sx=segment==0?fromX[i]:cx[u.path[segment]],sy=segment==0?fromY[i]:cy[u.path[segment]];
                px[i]=sx+(cx[u.path[segment+1]]-sx)*local;py[i]=sy+(cy[u.path[segment+1]]-sy)*local;
            }else{px[i]=cx[u.cell];py[i]=cy[u.cell];}
            dying[i]=Math.max(0,dying[i]-dt);
        }
    }
    int hitCell(float x,float y){for(int i=0;i<72;i++){float dx=Math.abs(x-cx[i]),dy=Math.abs(y-cy[i]);if(dx<=W*.5f&&dy<=R-dx/1.7320508f)return i;}return-1;}
    void draw(Canvas c){
        if(a.screen>=HexWarGame.ROUTE){c.drawColor(INK);expedition(c);return;}
        c.drawColor(INK);board(c);
        if(a.screen==HexWarGame.HOME){shade(c,0xcc10282d);home(c);}
        else if(a.screen==HexWarGame.LEVELS){shade(c,0xed142d32);levels(c);}
        else{hud(c);switch(a.screen){case HexWarGame.BRIEF:brief(c);break;case HexWarGame.HELP:help(c);break;case HexWarGame.OPTIONS:options(c);break;case HexWarGame.CONFIRM:confirmation(c);break;case HexWarGame.RESULT:result(c);break;default:break;}}
    }
    private void board(Canvas c){
        box(c,30,86,1250,602,0xff344d40,16);
        for(int i=0;i<72;i++){
            int t=g.terrain[i],color=t==1?((i&1)==0?0xff7b996d:0xff829f72):t==2?0xff89968b:t==3?0xffe0cf9d:((i*17+i/12)%3)==0?0xffcccea8:0xffc3c8a1;
            fill.setColor(color);c.drawPath(hexes[i],fill);line.setColor(0x40818f70);line.setStrokeWidth(1);c.drawPath(hexes[i],line);terrain(c,i);
        }
        if(a.screen==HexWarGame.PLAY&&g.phase==0){
            int inspect=a.selected<0?g.at(a.focus):-1;
            for(int i=0;i<72;i++){
                if(a.selected>=0&&a.mode==HexWarGame.MOVE&&!g.units[a.selected].moved&&g.costs[i]<=g.moveBudget(a.selected)){fill.setColor(0x5034b5b0);c.drawPath(hexes[i],fill);line.setColor(0xff418c86);line.setStrokeWidth(2);c.drawPath(hexes[i],line);}
                if(inspect>=0&&g.units[inspect].team==1&&HexWarEngine.distance(g.units[inspect].cell,i)<=g.units[inspect].range){fill.setColor(0x28b33f2a);c.drawPath(hexes[i],fill);}
            }
            if(a.selected>=0&&a.mode==HexWarGame.MOVE&&a.focus>=0&&g.costs[a.focus]<=g.moveBudget(a.selected)){
                int step=a.focus;line.setColor(0xff236b69);line.setStrokeWidth(4);
                for(int n=0;n<72&&step>=0;n++){int prev=g.previous[step];if(prev<0)break;c.drawLine(cx[step],cy[step],cx[prev],cy[prev],line);step=prev;}
            }
            if(a.selected>=0)for(int i=0;i<g.count;i++)if(a.skillMode?g.canSkill(a.selected,i):g.canAttack(a.selected,i)){line.setColor(a.skillMode?GOLD:0xffbb4d36);line.setStrokeWidth(4);c.drawPath(hexes[g.units[i].cell],line);}
        }
        if(a.playingExpedition&&g.warningCol>=0)for(int i=g.warningCol;i<72;i+=12){fill.setColor(0x65b9422b);c.drawPath(hexes[i],fill);line.setColor(0xffc24c31);line.setStrokeWidth(3);c.drawPath(hexes[i],line);label(c,"!",cx[i],cy[i]+9,29,0xffffe3ac,true,Paint.Align.CENTER);}
        if(g.goalCell>=0)flag(c,cx[g.goalCell],cy[g.goalCell]);
        if(a.screen!=HexWarGame.HOME&&a.screen!=HexWarGame.LEVELS)for(int i=0;i<g.count;i++)if(g.units[i].alive||dying[i]>0)unit(c,i);
        if(a.screen==HexWarGame.PLAY&&a.focus>=0&&g.phase==0){line.setColor(a.mode==HexWarGame.TARGET?0xffd95732:0xff173e43);line.setStrokeWidth(5);c.drawPath(hexes[a.focus],line);line.setColor(a.mode==HexWarGame.TARGET?0xffffddd0:GOLD);line.setStrokeWidth(2);c.drawPath(hexes[a.focus],line);}
        if(a.screen==HexWarGame.PLAY&&hitClock>0&&hitCell>=0){if(hitClock>.5f&&hitAttacker>=0){line.setColor(0xfff7e4b2);line.setStrokeWidth(6);c.drawLine(px[hitAttacker],py[hitAttacker]-4,cx[hitCell],cy[hitCell]-4,line);}label(c,damageText,cx[hitCell],cy[hitCell]-42-(1-hitClock/.65f)*24,30,0xff923d29,true,Paint.Align.CENTER);}
    }
    private void terrain(Canvas c,int i){float x=cx[i],y=cy[i];if(g.terrain[i]==1){tree(c,x-21,y+6,0xff496c4b);tree(c,x+20,y+15,0xff537b50);tree(c,x+5,y-13,0xff62845b);}else if(g.terrain[i]==2){tri(c,x-31,y+18,x-4,y-27,x+18,y+18,0xff596e69);tri(c,x-7,y+24,x+18,y-16,x+36,y+24,0xff6b7d70);tri(c,x-13,y-13,x-4,y-27,x+4,y-13,0xffd9dfc9);}else if(g.terrain[i]==0){line.setColor(0x607a9468);line.setStrokeWidth(2);c.drawLine(x-23,y+24,x-19,y+17,line);c.drawLine(x-19,y+24,x-17,y+20,line);}}
    private void tree(Canvas c,float x,float y,int color){fill.setColor(0xff5a6c45);c.drawRect(x-2,y+8,x+2,y+18,fill);tri(c,x-12,y+11,x,y-10,x+12,y+11,color);tri(c,x-10,y+1,x,y-19,x+10,y+1,color);}
    private void tri(Canvas c,float x,float y,float b,float d,float e,float f,int color){shape.reset();shape.moveTo(x,y);shape.lineTo(b,d);shape.lineTo(e,f);shape.close();fill.setColor(color);c.drawPath(shape,fill);}
    private void flag(Canvas c,float x,float y){line.setColor(0xff785d29);line.setStrokeWidth(4);c.drawLine(x-29,y-29,x-29,y+22,line);tri(c,x-28,y-29,x+1,y-20,x-28,y-7,GOLD);line.setColor(0xffac873d);line.setStrokeWidth(3);c.drawPath(hexes[g.goalCell],line);}
    private void unit(Canvas c,int id){
        HexWarEngine.Unit u=g.units[id];float x=px[id],y=py[id]-5;
        int color=u.team==0?0xff287b7b:0xffa6533b;if(u.acted&&u.team==0)color=0xff74877b;if(!u.alive)color=0xffa59d86;
        fill.setColor(0x39503420);rect.set(x-28,y+16,x+28,y+30);c.drawOval(rect,fill);
        fill.setColor(0xffeee6c4);c.drawCircle(x,y,28,fill);fill.setColor(color);c.drawCircle(x,y-2,24,fill);
        if(id==a.selected&&a.screen==HexWarGame.PLAY){line.setColor(0xfff9d277);line.setStrokeWidth(4);c.drawCircle(x,y-2,31,line);}
        if(hitClock>.45f&&u.cell==hitCell){fill.setColor(0x99fff2c9);c.drawCircle(x,y-2,24,fill);}
        emblem(c,u.type,x,y-2,0xfffbf1d0);
        box(c,x-27,y+24,x+27,y+31,0xff58664b,3);box(c,x-27,y+24,x-27+54f*u.hp/u.maxHp,y+31,u.team==0?0xff26796f:0xffad4f36,3);
        label(c,u.hpText,x,y+48,17,0xff243d36,true,Paint.Align.CENTER);
        if(u.acted&&u.team==0)label(c,"✓",x+24,y-20,20,0xff173e43,true,Paint.Align.CENTER);
        if(a.playingExpedition&&id==g.bossId)label(c,"将",x+31,y-15,20,0xff6b3527,true,Paint.Align.CENTER);
    }
    private void emblem(Canvas c,int type,float x,float y,int color){
        line.setColor(color);line.setStrokeWidth(3);
        if(type==3){c.drawLine(x-14,y,x+14,y,line);c.drawLine(x,y-14,x,y+14,line);c.drawCircle(x,y,19,line);}
        else if(type==0){shape.reset();shape.moveTo(x-11,y-12);shape.lineTo(x+11,y-12);shape.lineTo(x+9,y+5);shape.lineTo(x,y+15);shape.lineTo(x-9,y+5);shape.close();c.drawPath(shape,line);c.drawLine(x,y-7,x,y+8,line);c.drawLine(x-5,y,x+5,y,line);}
        else if(type==1){shape.reset();shape.moveTo(x-6,y-15);shape.lineTo(x+4,y-8);shape.lineTo(x+8,y);shape.lineTo(x+4,y+8);shape.lineTo(x-6,y+15);c.drawPath(shape,line);c.drawLine(x-6,y-15,x-6,y+15,line);c.drawLine(x-15,y,x+15,y,line);c.drawLine(x+9,y-5,x+15,y,line);c.drawLine(x+9,y+5,x+15,y,line);}
        else{c.drawLine(x-4,y+15,x+3,y-6,line);shape.reset();shape.moveTo(x+4,y-17);shape.lineTo(x+12,y-8);shape.lineTo(x+4,y+1);shape.lineTo(x-4,y-8);shape.close();c.drawPath(shape,line);}
    }
    private void hud(Canvas c){
        label(c,"远征小队",32,42,26,TEXT,true,Paint.Align.LEFT);label(c,a.titleLine,206,42,23,GOLD,true,Paint.Align.LEFT);
        label(c,a.phaseLine,900,40,21,g.phase==1?RED:TEAL,true,Paint.Align.RIGHT);label(c,a.turnLine,1088,40,21,TEXT,false,Paint.Align.RIGHT);
        button(c,1120,20,124,45,"战术菜单",false,true);label(c,a.objectiveLine,32,74,19,MUTED,false,Paint.Align.LEFT);
        box(c,20,610,1260,708,PANEL,12);label(c,a.infoName,36,638,21,TEAL,true,Paint.Align.LEFT);
        if(a.preview.isEmpty())label(c,a.infoStats,500,638,18,TEXT,false,Paint.Align.LEFT);
        if(!a.preview.isEmpty())label(c,a.preview,1230,638,18,GOLD,true,Paint.Align.RIGHT);
        if(a.selected>=0){
            for(int i=0;i<(a.playingExpedition?4:3);i++){String s=i==2&&!g.units[a.selected].moved?"取消选兵":i==3?HexWarExpedition.SKILLS[g.units[a.selected].type]:ORDERS[i];button(c,32+i*(a.playingExpedition?142:172),652,a.playingExpedition?132:160,44,s,a.mode==HexWarGame.COMMAND&&i==a.commandIndex,i==3?!g.units[a.selected].skillUsed:i!=0||a.targetCount>0);}
            label(c,a.playingExpedition&&a.noticeClock>0?a.notice:a.hint,620,680,17,a.noticeClock>0?GOLD:MUTED,false,Paint.Align.LEFT);
        }else{
            for(int i=0;i<4;i++)button(c,32+i*172,652,160,44,a.playingExpedition&&i==2?"队伍与战术":a.playingExpedition&&i==3?"保存回标题":BAR[i],a.focus<0&&a.barIndex==i,g.phase==0);
            label(c,a.playingExpedition&&a.noticeClock>0?a.notice:g.phase==1?"敌军行动中 · 返回可暂停":"方向选格 · OK 选兵 · 返回暂停",748,680,a.playingExpedition&&a.noticeClock>0?14:18,MUTED,false,Paint.Align.LEFT);
        }
        if(a.screen==HexWarGame.PLAY&&a.noticeClock>0&&!a.notice.isEmpty()&&!a.playingExpedition)label(c,a.notice,1240,74,18,GOLD,false,Paint.Align.RIGHT);
        else if(a.screen==HexWarGame.PLAY&&g.phase==1&&!a.playingExpedition)label(c,g.eventLine,1240,74,18,GOLD,false,Paint.Align.RIGHT);
    }
    private void home(Canvas c){
        label(c,"随 机 征 途",100,164,23,GOLD,true,Paint.Align.LEFT);label(c,"远征小队",100,248,70,TEXT,true,Paint.Align.LEFT);
        label(c,"三人一队，每次出征都有新打法。",104,302,27,MUTED,false,Paint.Align.LEFT);label(c,"选路线，招队员，用战术走完三场远征。",104,350,22,TEXT,false,Paint.Align.LEFT);
        label(c,"随机征途  /  经典六关  /  随时保存继续",104,408,20,GOLD,false,Paint.Align.LEFT);
        for(int i=0;i<4;i++)button(c,100+i*220,500,200,54,i==0?(a.run.active?(a.run.finished?"查看征途结算":"继续征途"):"开始征途"):HOME_BUTTONS[i],a.homeIndex==i,true);
        for(int i=0;i<3;i++){float y=200+i*116;box(c,860,y-36,1190,y+54,0xe72c4c4c,12);fill.setColor(i==0?0xff3d7c78:i==1?0xff8a7a44:0xff66749a);c.drawCircle(902,y+7,26,fill);emblem(c,i,902,y+7,TEXT);label(c,HexWarEngine.NAMES[i],948,y+3,26,TEXT,true,Paint.Align.LEFT);label(c,i==0?"重甲扛线":i==1?"三格远射":"法术破甲",948,y+33,19,MUTED,false,Paint.Align.LEFT);}
        label(c,"方向键选择 · OK 确认 · 返回打开暂停",100,650,20,MUTED,false,Paint.Align.LEFT);label(c,"0.1.2",1184,672,18,MUTED,false,Paint.Align.RIGHT);
    }
    private void levels(Canvas c){
        label(c,"边境战役",64,88,44,TEXT,true,Paint.Align.LEFT);label(c,"逐关解锁，随时重试已开放的战场",64,132,22,MUTED,false,Paint.Align.LEFT);
        for(int i=0;i<6;i++){float x=64+i%3*392,y=192+i/3*206;boolean enabled=i<a.unlocked;box(c,x,y,x+368,y+180,enabled?0xff2c4e4e:0xff233d40,14);if(a.cardIndex==i)border(c,x,y,368,180,GOLD,3);label(c,LEVEL_NUM[i],x+24,y+45,24,enabled?GOLD:MUTED,true,Paint.Align.LEFT);label(c,HexWarEngine.TITLES[i],x+24,y+92,31,enabled?TEXT:MUTED,true,Paint.Align.LEFT);label(c,!enabled?"完成前一关后解锁":(a.completed&(1<<i))!=0?"已完成 · 可重玩":"等待出征",x+24,y+145,20,enabled?TEAL:MUTED,false,Paint.Align.LEFT);}
        button(c,64,640,200,48,"返回标题",false,true);label(c,a.noticeClock>0?a.notice:"方向键选关 · OK 查看战前简报",300,672,21,MUTED,false,Paint.Align.LEFT);
    }
    private void brief(Canvas c){
        shade(c,0xb310252a);box(c,220,168,1060,554,PANEL,18);label(c,"战前简报",270,216,22,GOLD,true,Paint.Align.LEFT);label(c,a.titleLine,270,278,39,TEXT,true,Paint.Align.LEFT);
        label(c,a.objectiveLine,270,334,25,TEAL,true,Paint.Align.LEFT);label(c,HexWarEngine.TIPS[g.level],270,382,21,TEXT,false,Paint.Align.LEFT);label(c,"每人一次移动与攻击；攻击前可撤回移动。",270,426,20,MUTED,false,Paint.Align.LEFT);button(c,410,474,460,56,"OK  出征",true,true);
    }
    private void help(Canvas c){shade(c,0xf0142d32);label(c,"战术手册",94,90,40,TEXT,true,Paint.Align.LEFT);label(c,"每一步都可以看清，再做决定。",94,132,22,GOLD,false,Paint.Align.LEFT);for(int i=0;i<HELP_LINES.length;i++)label(c,HELP_LINES[i],94,194+i*44,21,TEXT,false,Paint.Align.LEFT);button(c,490,622,300,48,"OK / 返回  关闭",true,true);}
    private void options(Canvas c){shade(c,0xc810252a);box(c,350,120,930,586,PANEL,16);label(c,"战术菜单",640,178,34,TEXT,true,Paint.Align.CENTER);for(int i=0;i<6;i++)button(c,390,210+i*58,500,48,a.playingExpedition?EXP_OPTIONS[i]:OPTION_TEXT[i],a.overlayIndex==i,true);}
    private void confirmation(Canvas c){shade(c,0xc810252a);box(c,300,232,980,500,PANEL,16);label(c,a.confirmKind==0?"结束我方回合？":a.confirmKind==1?"重开当前关卡？":"离开当前战斗？",640,300,34,TEXT,true,Paint.Align.CENTER);label(c,a.confirmKind==0?"未行动的队员会原地待机。":"已解锁的关卡保留，当前战斗将重新开始。",640,354,22,MUTED,false,Paint.Align.CENTER);button(c,420,410,210,52,"确认",a.overlayIndex==0,true);button(c,660,410,210,52,"继续战斗",a.overlayIndex==1,true);}
    private void result(Canvas c){boolean won=g.phase==HexWarEngine.WIN;shade(c,0xd810252a);box(c,220,158,1060,574,PANEL,18);label(c,a.playingExpedition?(won?"远征战斗胜利":"小队失去战斗力"):won?g.level==5?"边境战役完成":"战斗胜利":"战斗失利",640,250,44,won?GOLD:RED,true,Paint.Align.CENTER);label(c,g.eventLine,640,316,25,TEXT,true,Paint.Align.CENTER);label(c,a.resultStats,640,378,25,TEAL,false,Paint.Align.CENTER);label(c,a.playingExpedition?a.run.header:won?"进度已记录，可以重试或继续下一场战斗。":"换一条路线、集中火力，再试一次。",640,430,21,MUTED,false,Paint.Align.CENTER);for(int i=0;i<3;i++)button(c,280+i*246,488,228,54,a.playingExpedition?(i==2?"保存回标题":i==1?(won?"练习重试":"结束本趟"):won?"继续征途":"练习重试"):won&&i==0&&g.level==5?"返回标题":won?WIN_BUTTONS[i]:LOSE_BUTTONS[i],a.resultIndex==i,true);}
    private void expedition(Canvas c){
        HexWarExpedition r=a.run;
        label(c,a.screen==HexWarGame.NEW_RUN?"重新出发":a.screen==HexWarGame.FINISH?r.endTitle:"远征小队 · 随机征途",64,82,38,TEXT,true,Paint.Align.LEFT);
        label(c,r.header,64,130,23,GOLD,false,Paint.Align.LEFT);
        if(a.screen==HexWarGame.REWARD){
            label(c,r.initial?"为这趟旅程选择第一项战术":"战利品 · 选择一项新的战术",64,188,29,TEAL,true,Paint.Align.LEFT);
            for(int i=0;i<3;i++){int n=r.offers[i];float x=64+i*392;card(c,x,220,368,290,r.choice==i);label(c,HexWarExpedition.TACTICS[n],x+24,282,32,TEXT,true,Paint.Align.LEFT);label(c,HexWarExpedition.EFFECT1[n],x+24,342,21,GOLD,false,Paint.Align.LEFT);label(c,HexWarExpedition.EFFECT2[n],x+24,396,19,MUTED,false,Paint.Align.LEFT);label(c,"OK 选取 · 本趟持续生效",x+24,468,19,TEAL,false,Paint.Align.LEFT);}
            if(a.canReroll())button(c,490,564,300,48,"精英奖励：免费重选一次",r.choice==3,true);
        }else if(a.screen==HexWarGame.ROUTE){
            label(c,r.stage==2?"最后一战，准备突破烽塔":"看清敌情，再选择前进路线",64,190,28,TEAL,true,Paint.Align.LEFT);
            for(int i=0;i<(r.stage==2?1:2);i++){float x=140+i*520;card(c,x,236,480,278,r.choice==i);
                label(c,r.stage==2?"烽塔守将":r.stage==0?(i==0?"林地遭遇":"夺取烽台"):(i==0?"石门普通战":"精英阻截"),x+28,290,34,TEXT,true,Paint.Align.LEFT);
                label(c,r.stage==2?"守将＋两名守军 · 列扫击预警":r.stage==0?(i==0?"歼灭守军 · 林地掩护":"八回合占台，守到下一我方回合"):(i==0?"三名守军 · 隘口与林地":"四名强化守军 · 集中火力"),x+28,350,22,GOLD,false,Paint.Align.LEFT);
                label(c,r.stage==2?"突破守将 · 完成本趟征途":r.stage==1&&i==1?"军资 30 · 战术可整组重选一次":"军资 20 · 战后选择新战术",x+28,406,21,MUTED,false,Paint.Align.LEFT);
                label(c,"OK 查看队伍并准备出战",x+28,472,20,TEAL,false,Paint.Align.LEFT);}
        }else if(a.screen==HexWarGame.FORMATION){
            label(c,r.battleTitle,64,188,28,TEAL,true,Paint.Align.LEFT);
            for(int i=0;i<4;i++){float x=64+i*294;card(c,x,212,276,226,r.choice==i);emblem(c,i,x+42,257,i<r.rosterSize?GOLD:MUTED);label(c,HexWarEngine.NAMES[i],x+78,268,29,TEXT,true,Paint.Align.LEFT);label(c,r.rosterLines[i],x+20,328,20,TEAL,false,Paint.Align.LEFT);label(c,HexWarExpedition.ROLES[i],x+20,384,17,MUTED,false,Paint.Align.LEFT);}
            label(c,r.swapSlot>=0?"选择换入的队员；返回取消这次换人":"选一名出战队员，再选另一人交换；每场三人出战",64,486,22,GOLD,false,Paint.Align.LEFT);
            button(c,460,530,360,56,"小队就绪 · 出发",r.choice==4,true);
        }else if(a.screen==HexWarGame.CAMP){
            label(c,"边境营地 · 招募与治疗之间作出取舍",64,190,28,TEAL,true,Paint.Align.LEFT);
            for(int i=0;i<4;i++)button(c,390,226+i*76,500,58,CAMP_BUTTONS[i],r.choice==i,i==0?r.rosterSize<4&&r.coins>=25:i==1?r.coins>=15:true);
            label(c,"招募后可在下一战整备页更换三人阵容",640,574,22,MUTED,false,Paint.Align.CENTER);
        }else if(a.screen==HexWarGame.EVENT){
            label(c,(r.seed&1)==0?"路途事件 · 废弃粮车":"路途事件 · 边境药棚",64,204,33,TEAL,true,Paint.Align.LEFT);
            label(c,(r.seed&1)==0?"带上补给可以增加军资，但会影响决战开场机动。":"药师愿意治疗伤势最重的一名队员，价格为 10 军资。",64,270,25,TEXT,false,Paint.Align.LEFT);
            label(c,"结果直接显示，确认后进入最后一战。",64,324,23,MUTED,false,Paint.Align.LEFT);
            button(c,180,430,440,100,(r.seed&1)==0?"军资 +15 · 决战首回合移动 -1":"花费 10 · 最低生命比例者治满",r.choice==0,(r.seed&1)==0||r.coins>=10);
            button(c,660,430,440,100,"继续前行 · 无额外效果",r.choice==1,true);
        }else if(a.screen==HexWarGame.JOURNAL){
            label(c,"队伍与战术",64,202,30,TEAL,true,Paint.Align.LEFT);
            for(int i=0;i<r.rosterSize;i++){label(c,HexWarEngine.NAMES[i],64,258+i*55,25,TEXT,true,Paint.Align.LEFT);label(c,r.rosterLines[i],200,258+i*55,23,MUTED,false,Paint.Align.LEFT);}
            int row=0;for(int i=0;i<8;i++)if((r.tactics&1<<i)!=0){label(c,HexWarExpedition.TACTICS[i],640,258+row*95,26,GOLD,true,Paint.Align.LEFT);label(c,HexWarExpedition.EFFECT1[i],640,294+row*95,22,TEXT,false,Paint.Align.LEFT);row++;}
            button(c,490,622,300,48,"OK / 返回 · 继续",true,true);
        }else if(a.screen==HexWarGame.NEW_RUN){
            label(c,"当前还有一趟已保存的征途。",180,270,31,TEXT,true,Paint.Align.LEFT);label(c,"重新出发会替换这趟征途；经典六关进度保留。",180,330,25,MUTED,false,Paint.Align.LEFT);
            button(c,180,430,440,100,"放弃旧征途，重新出发",r.choice==0,true);button(c,660,430,440,100,"保留征途，返回标题",r.choice==1,true);
        }else if(a.screen==HexWarGame.FINISH){
            label(c,r.summary,64,240,29,TEAL,true,Paint.Align.LEFT);label(c,r.tacticalLine,64,312,25,TEXT,false,Paint.Align.LEFT);
            label(c,r.practice?"本趟为练习，不更新标准最佳纪录。":"每次新出发都会重新组合路线与战术。",64,370,24,MUTED,false,Paint.Align.LEFT);
            button(c,180,430,440,100,"开始新的征途",r.choice==0,true);button(c,660,430,440,100,"返回标题",r.choice==1,true);
        }
        if(a.screen!=HexWarGame.JOURNAL){label(c,a.noticeClock>0?a.notice:r.tacticalLine,64,650,20,GOLD,false,Paint.Align.LEFT);label(c,"方向选择 · OK 确认 · 返回暂停",64,690,18,MUTED,false,Paint.Align.LEFT);}
    }
    private void card(Canvas c,float x,float y,float w,float h,boolean focused){box(c,x,y,x+w,y+h,PANEL,14);border(c,x,y,w,h,focused?GOLD:0xff46666a,focused?4:1);}
    private void shade(Canvas c,int color){fill.setColor(color);c.drawRect(0,0,1280,720,fill);}
    private void box(Canvas c,float l,float t,float r,float b,int color,float radius){rect.set(l,t,r,b);fill.setColor(color);c.drawRoundRect(rect,radius,radius,fill);}
    private void border(Canvas c,float l,float t,float width,float height,int color,float stroke){rect.set(l,t,l+width,t+height);line.setColor(color);line.setStrokeWidth(stroke);c.drawRoundRect(rect,10,10,line);}
    private void button(Canvas c,float x,float y,float width,float height,String value,boolean focused,boolean enabled){box(c,x,y,x+width,y+height,focused?GOLD:enabled?0xff35575a:0xff2b4649,8);if(focused)border(c,x,y,width,height,0xffffe6a3,2);label(c,value,x+width/2,y+height/2+7,height>48?23:20,focused?INK:enabled?TEXT:0xff899e98,focused,Paint.Align.CENTER);}
    private void label(Canvas c,String value,float x,float y,float size,int color,boolean bold,Paint.Align align){text.setTextSize(size);text.setColor(color);text.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);text.setTextAlign(align);c.drawText(value,x,y,text);}
}
