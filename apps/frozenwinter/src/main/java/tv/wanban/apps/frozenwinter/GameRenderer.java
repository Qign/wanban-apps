package tv.wanban.apps.frozenwinter;

import android.graphics.*;
import tv.wanban.sdk.AppContext;

public final class GameRenderer {
    private static final int BACKGROUND=0xFF0B2227,SURFACE=0xFF173635,SURFACE_ELEVATED=0xFF29483E,
        TEXT_PRIMARY=0xFFF4EED7,TEXT_SECONDARY=0xFFADC2B8,TEXT_MUTED=0xFF8BA69C,
        PRIMARY=0xFFB7D0B4,ACCENT=0xFFD6BE81,ERROR=0xFFE49B7F,SUCCESS=0xFFACD5BB,
        OUTLINE=0xFF607C70,SCRIM=0xCB061B1D,FOCUS_SURFACE=0xFFD6BE81,INK=0xFF102A25;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG),text=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final RectF rect=new RectF();
    private final VectorArt art;
    private final Typeface titleFace=Typeface.create("serif",Typeface.NORMAL);
    private final Typeface bodyFace=Typeface.create("sans-serif",Typeface.NORMAL);
    public GameRenderer(AppContext ctx){art=new VectorArt(ctx);}
    private void box(Canvas c,float x,float y,float w,float h,int color){
        p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawRect(x,y,x+w,y+h,p);
    }
    private void border(Canvas c,float x,float y,float w,float h,int color,float width){
        p.setStyle(Paint.Style.STROKE);p.setColor(color);p.setStrokeWidth(width);c.drawRect(x,y,x+w,y+h,p);p.setStyle(Paint.Style.FILL);
    }
    private void line(Canvas c,float x,float y,float xx,float yy,int color,float width){p.setShader(null);p.setColor(color);p.setStrokeWidth(width);c.drawLine(x,y,xx,yy,p);}
    private void label(Canvas c,String s,float x,float y,float size,int color){
        text.setTypeface(bodyFace);text.setTextAlign(Paint.Align.LEFT);text.setTextSize(size);text.setColor(color);c.drawText(s,x,y,text);
    }
    private void title(Canvas c,String s,float x,float y,float size,int color){
        text.setTypeface(titleFace);text.setTextAlign(Paint.Align.LEFT);text.setTextSize(size);text.setColor(color);c.drawText(s,x,y,text);
    }
    private void center(Canvas c,String s,float x,float y,float size,int color){
        text.setTypeface(bodyFace);text.setTextAlign(Paint.Align.CENTER);text.setTextSize(size);text.setColor(color);c.drawText(s,x,y,text);
    }
    private void wrap(Canvas c,String s,float x,float y,int chars,int lines,int color){
        if(s==null)return;
        for(int n=0;n<lines&&n*chars<s.length();n++){
            int end=Math.min(s.length(),(n+1)*chars);String part=s.substring(n*chars,end);
            if(n==lines-1&&end<s.length())part=part.substring(0,Math.max(0,part.length()-1))+"…";
            label(c,part,x,y+n*26,20,color);
        }
    }
    private void poly(Canvas c,int color,float... points){
        path.reset();path.moveTo(points[0],points[1]);for(int i=2;i<points.length;i+=2)path.lineTo(points[i],points[i+1]);path.close();
        p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawPath(path,p);
    }
    private static int color(int own){return own==0?SUCCESS:own==1?ERROR:0xFFC4B7D4;}
    public void draw(Canvas c,FrozenWinterApp app){
        GameEngine g=app.engine;c.drawColor(BACKGROUND);
        if(app.screen==FrozenWinterApp.START){drawStart(c,app);return;}
        if(app.screen==FrozenWinterApp.HELP){drawHelp(c);return;}
        drawHeader(c,g);drawMap(c,app);drawIntel(c,app);
        label(c,g.regular?"常规目标：控制 8 城获胜；完整第 10 回合后可在菜单主动结算":"速战目标：控制 8 城获胜，或第 10 回合结束按城数、兵力结算",42,646,19,TEXT_PRIMARY);
        label(c,"■ 我军 "+g.countTowns(0)+" 城    ◆ 敌军 "+g.countTowns(1)+" 城    ▲ 三方 "+g.countTowns(2)+" 城",42,673,17,TEXT_SECONDARY);
        label(c,app.feedback.isEmpty()?g.notice:app.feedback,42,701,17,app.feedback.isEmpty()?TEXT_SECONDARY:ACCENT);
        if(g.phase==2)drawResult(c,g);
        else if(app.overlay!=0&&app.overlay!=FrozenWinterApp.COMMAND)drawOverlay(c,app);
    }
    private void drawStart(Canvas c,FrozenWinterApp a){
        Bitmap image=art.image();if(image!=null){p.setColor(0xFFFFFFFF);c.drawBitmap(image,0,0,p);}
        label(c,"边塞群城攻防  /  玩伴 TV",55,61,18,TEXT_SECONDARY);line(c,56,87,103,87,ACCENT,1);
        if(image==null){title(c,"关 山",54,208,90,TEXT_PRIMARY);title(c,"争 雄",54,344,90,TEXT_PRIMARY);}
        box(c,370,243,41,50,0xFFAC5C46);title(c,"山",383,264,17,TEXT_PRIMARY);title(c,"河",383,287,17,TEXT_PRIMARY);
        title(c,"一城一关，皆是胜负。",58,400,22,TEXT_PRIMARY);
        label(c,"首个主题  /  宋辽河北",58,450,17,ACCENT);title(c,"界河寒战",56,495,34,TEXT_PRIMARY);
        label(c,"据城守河，待冰封而出奇兵。",58,526,20,TEXT_SECONDARY);
        title(c,"朔",1192,148,27,TEXT_PRIMARY);title(c,"风",1192,187,27,TEXT_PRIMARY);title(c,"起",1192,226,27,TEXT_PRIMARY);
        label(c,"02  塞上争垒 · 后续战场",950,506,17,TEXT_SECONDARY);
        box(c,48,572,1184,96,0xE9143032);border(c,48,572,1184,96,OUTLINE,1);
        int x=a.modeFocus==0?62:370;box(c,x,585,286,68,0xFF2B493E);border(c,x,585,286,68,ACCENT,1.5f);
        title(c,"速战",80,616,23,TEXT_PRIMARY);label(c,"10 回合",214,616,22,ACCENT);label(c,"到期结算，达标提前获胜",80,643,16,TEXT_SECONDARY);
        title(c,"常规",385,616,23,TEXT_PRIMARY);label(c,"战至胜负",526,616,21,TEXT_PRIMARY);label(c,"十回合后可主动按战况结算",385,643,16,TEXT_SECONDARY);
        line(c,741,592,741,649,OUTLINE,1);title(c,GameEngine.SCENARIOS[a.scenarioFocus],771,614,22,TEXT_PRIMARY);
        label(c,a.modeFocus==0?"速战 · 十回合":"常规 · 战至胜负",771,642,17,TEXT_SECONDARY);
        box(c,950,594,266,52,ACCENT);label(c,"进入战场",970,629,24,INK);label(c,"OK",1166,629,20,INK);
        label(c,"← → 切换模式   ↓ 开局   ↑ 玩法   OK 出征   返回 大厅",55,701,17,TEXT_SECONDARY);
    }
    private void drawHeader(Canvas c,GameEngine g){
        box(c,0,0,1280,103,0xFF102D30);box(c,42,34,36,43,0xFFAA5943);title(c,"关",51,64,24,TEXT_PRIMARY);
        title(c,"关山争雄",98,61,29,TEXT_PRIMARY);label(c,"界河寒战 / "+(g.regular?"常规":"速战"),328,66,21,TEXT_SECONDARY);
        label(c,"回合",647,39,16,TEXT_SECONDARY);label(c,String.format(java.util.Locale.ROOT,"%02d",g.turn)+(g.regular?" / 常规":" / 10"),645,74,27,TEXT_PRIMARY);
        label(c,"军资",809,39,16,TEXT_SECONDARY);label(c,String.valueOf(g.scrap[0]),809,74,28,ACCENT);
        label(c,"军粮",937,39,16,TEXT_SECONDARY);label(c,String.valueOf(g.fuel[0]),937,74,28,ACCENT);
        box(c,1060,33,176,44,0xFF2A473E);border(c,1060,33,176,44,OUTLINE,1);
        label(c,g.phase==1?"敌军行动 "+Math.min(4,g.aiIndex+1)+" / 4":g.winter?"寒冬 · 冰道已开":"解冻 · 据河整备",1073,63,18,TEXT_PRIMARY);
        line(c,42,103,1237,103,OUTLINE,1);
    }
    private void drawMap(Canvas c,FrozenWinterApp a){
        c.save();c.clipRect(43,126,906,611);
        GameEngine g=a.engine;box(c,43,126,863,485,SURFACE);border(c,43,126,863,485,OUTLINE,1);
        title(c,"界河十二城",62,162,24,TEXT_PRIMARY);label(c,"北",843,155,16,TEXT_SECONDARY);
        line(c,852,160,847,174,ACCENT,1.5f);line(c,852,160,858,174,ACCENT,1.5f);
        path.reset();path.moveTo(514,150);path.cubicTo(599,225,451,232,535,321);path.cubicTo(606,394,483,415,554,518);path.cubicTo(573,550,577,570,563,587);
        p.setColor(0xFF203F40);p.setStrokeWidth(48);p.setStyle(Paint.Style.STROKE);c.drawPath(path,p);p.setStyle(Paint.Style.FILL);
        title(c,"界",518,433,20,0xFF4F7270);title(c,"河",518,459,20,0xFF4F7270);
        for(int i=0;i<12;i++)for(int j=i+1;j<12;j++)if(GameEngine.adjacent(i,j))line(c,GameEngine.TOWN_X[i],GameEngine.TOWN_Y[i]-10,GameEngine.TOWN_X[j],GameEngine.TOWN_Y[j]-10,0xFF506D61,1.3f);
        if(g.winter){
            float x=GameEngine.TOWN_X[1],y=GameEngine.TOWN_Y[1],xx=GameEngine.TOWN_X[6],yy=GameEngine.TOWN_Y[6];
            for(int k=0;k<24;k+=2)line(c,x+(xx-x)*k/24,y+(yy-y)*k/24,x+(xx-x)*(k+1)/24,y+(yy-y)*(k+1)/24,TEXT_SECONDARY,2);
            box(c,400,262,127,27,0xFF203F40);border(c,400,262,127,27,TEXT_MUTED,1);label(c,"新冰道 · 已连通",408,281,15,TEXT_PRIMARY);
        }
        for(int i=0;i<12;i++){
            int x=GameEngine.TOWN_X[i],y=GameEngine.TOWN_Y[i],own=g.owner[i];castle(c,x,y,own,GameEngine.TYPES[i]);
            int fill=own==0?0xFF132F2D:own==1?0xFF402F2A:0xFF302E3C;box(c,x-61,y+15,123,31,fill);
            int edge=g.takeable(g.selected,i)?SUCCESS:color(own);border(c,x-61,y+15,123,31,edge,1);
            if(g.selected==i){box(c,x-61,y+15,123,31,0xFF2E493E);border(c,x-61,y+15,123,31,ACCENT,2);}
            if(g.cursor==i&&a.overlay!=FrozenWinterApp.COMMAND)border(c,x-66,y-55,133,106,ACCENT,2);
            title(c,GameEngine.TOWN_NAMES[i],x-51,y+38,20,TEXT_PRIMARY);label(c,String.format(java.util.Locale.ROOT,"%02d",g.troops[i]),x+27,y+39,23,TEXT_PRIMARY);
            if(g.threatened(i))label(c,"!",x-71,y-28,20,ERROR);
        }
        if(a.effectTime>0&&GameEngine.valid(g.lastFrom)&&GameEngine.valid(g.lastTo)){
            float x=GameEngine.TOWN_X[g.lastFrom],y=GameEngine.TOWN_Y[g.lastFrom],xx=GameEngine.TOWN_X[g.lastTo],yy=GameEngine.TOWN_Y[g.lastTo];
            line(c,x,y,xx,yy,ACCENT,3);float t=1-a.effectTime/.9f;p.setColor(TEXT_PRIMARY);c.drawCircle(x+(xx-x)*t,y+(yy-y)*t,5,p);
        }
        label(c,"区域改编示意",772,600,14,TEXT_SECONDARY);
        c.restore();
    }
    private void castle(Canvas c,int x,int y,int own,int type){
        p.setColor(0xFF0B2526);c.drawOval(new RectF(x-49,y-3,x+48,y+11),p);
        box(c,x-34,y-28,68,30,0xFFA1AD8B);box(c,x-23,y-39,44,23,0xFF526C5D);
        if(type==GameEngine.FORT){box(c,x-49,y-24,22,27,0xFF84967A);box(c,x+26,y-24,22,27,0xFF84967A);box(c,x-35,y-29,8,10,0xFF84967A);}
        poly(c,0xFF173A32,x-32,y-42,x-8,y-49,x,y-55,x+10,y-47,x+31,y-41,x+23,y-35,x-22,y-35);
        line(c,x-32,y-42,x-8,y-49,ACCENT,1);line(c,x-8,y-49,x,y-55,ACCENT,1);line(c,x,y-55,x+10,y-47,ACCENT,1);line(c,x+10,y-47,x+31,y-41,ACCENT,1);
        poly(c,SURFACE,x-8,y+2,x-8,y-10,x-4,y-15,x,y-17,x+6,y-14,x+9,y-9,x+9,y+2);
        line(c,x+37,y-25,x+37,y-68,ACCENT,1);poly(c,color(own),x+38,y-67,x+61,y-62,x+56,y-56,x+62,y-50,x+38,y-52);
        title(c,own==0?"我":own==1?"敌":"三",x+40,y-55,12,INK);
        if(type==GameEngine.FACTORY){box(c,x-50,y-7,22,9,0xFFA1AD8B);poly(c,0xFFACAF7C,x-52,y-7,x-39,y-19,x-27,y-7);}
    }
    private void drawIntel(Canvas c,FrozenWinterApp a){
        GameEngine g=a.engine;int cur=g.cursor;
        p.setShader(new LinearGradient(928,126,928,611,0xFF929B87,0xFF84927F,Shader.TileMode.CLAMP));p.setStyle(Paint.Style.FILL);c.drawRect(928,126,1237,611,p);p.setShader(null);
        border(c,936,134,293,469,0xFFABB59B,1);box(c,950,147,28,28,0xFFA9543E);title(c,"令",956,168,20,TEXT_PRIMARY);
        label(c,"当前据点 · "+GameEngine.FACTIONS[g.owner[cur]],990,170,18,INK);title(c,GameEngine.TOWN_NAMES[cur],950,225,37,INK);
        label(c,g.typeName(cur)+" / "+(g.threatened(cur)?"前线告急":"河防要地"),950,260,18,INK);
        line(c,950,277,1215,277,OUTLINE,1);label(c,"驻军",950,308,18,INK);label(c,String.valueOf(g.troops[cur]),1007,315,32,INK);
        label(c,"可调",1101,308,18,INK);label(c,String.valueOf(Math.max(0,g.troops[cur]-1)),1159,315,32,INK);
        boolean command=a.overlay==FrozenWinterApp.COMMAND;
        label(c,command?"下达军令":g.phase==1?"敌军调度":a.orderMode==0?"选择进攻目标":a.orderMode==1?"选择调兵目标":"据点军令",950,352,19,INK);
        String[] names={"进攻","调兵","补兵"};int[] counts={g.attacksLeft,g.marchLeft,g.buildLeft};
        for(int i=0;i<3;i++){
            int y=365+i*55;boolean focused=command&&a.focus==i;box(c,950,y,266,46,focused?ACCENT:SURFACE);border(c,950,y,266,46,focused?TEXT_PRIMARY:OUTLINE,focused?2:1);
            if(focused)poly(c,INK,965,y+17,972,y+23,965,y+29);
            label(c,names[i],focused?980:965,y+31,23,focused?INK:TEXT_PRIMARY);label(c,"余 "+counts[i]+" 次",1144,y+30,17,focused?INK:TEXT_SECONDARY);
        }
        boolean end=command&&a.focus==3;box(c,950,545,266,38,end?ACCENT:0xFF87957F);border(c,950,545,266,38,end?TEXT_PRIMARY:OUTLINE,1);
        if(end)poly(c,INK,960,558,967,564,960,570);
        label(c,"结束本回合",end?975:965,571,21,INK);
        label(c,command?"↑↓ 军令   OK 执行   返回 地图":"方向键 选城   OK 军令   菜单 暂停",945,602,15,INK);
    }
    private int bestTactic(GameEngine g,int from,int to){
        int best=-1,score=-999;
        for(int t=0;t<3;t++)if(g.attackBlock(from,to,t).isEmpty()){
            int s=(g.wouldWin(from,to,t)?100+g.survivors(from,to,t):0)-g.attackCost(g.attacksUsed,t);
            if(s>score){score=s;best=t;}
        }
        return best;
    }
    private void shade(Canvas c){p.setStyle(Paint.Style.FILL);p.setColor(SCRIM);c.drawRect(0,0,1280,720,p);}
    private void option(Canvas c,String title,String desc,int index,int focus,int y,boolean enabled){
        boolean active=index==focus;box(c,288,y,704,66,active?FOCUS_SURFACE:SURFACE);
        if(active)border(c,288,y,704,66,enabled?TEXT_PRIMARY:ERROR,2);
        if(active)poly(c,INK,304,y+15,311,y+22,304,y+29);
        label(c,title,active?324:310,y+28,24,active?INK:enabled?TEXT_PRIMARY:TEXT_MUTED);
        label(c,desc,310,y+54,19,active?INK:enabled?TEXT_SECONDARY:TEXT_MUTED);
    }
    private void drawOverlay(Canvas c,FrozenWinterApp a){
        GameEngine g=a.engine;shade(c);box(c,252,124,776,516,SURFACE_ELEVATED);
        String title="军令菜单",sub="菜单打开时，敌方行动暂停";
        if(a.overlay==FrozenWinterApp.CITY){title=GameEngine.TOWN_NAMES[g.cursor]+" · 城镇军令";sub="当前守军阵势："+GameEngine.TACTICS[g.enemyTactic(g.cursor)<0?GameEngine.HOLD:g.enemyTactic(g.cursor)];}
        else if(a.overlay==FrozenWinterApp.BATTLE){title=GameEngine.TOWN_NAMES[g.selected]+" → "+GameEngine.TOWN_NAMES[a.target];sub="出征 "+g.sent(g.selected)+" 兵，原城留1兵 · 敌方"+(g.enemyTactic(a.target)<0?"空城":GameEngine.TACTICS[g.enemyTactic(a.target)]);}
        else if(a.overlay==FrozenWinterApp.TRANSFER){title="调兵 · "+GameEngine.TOWN_NAMES[g.selected]+" → "+GameEngine.TOWN_NAMES[a.target];sub="原城至少留1兵；目标驻军最多12兵";}
        else if(a.overlay==FrozenWinterApp.END_TURN){title="结束本回合？";sub="剩余：攻击 "+g.attacksLeft+" · 调兵 "+g.marchLeft+" · 增援 "+g.buildLeft;}
        else if(a.overlay==FrozenWinterApp.NEW_GAME){title="重新选择战局？";sub="本局进度会结束，可以重新选择模式与开局";}
        if(a.overlay==FrozenWinterApp.SETTLE){title="按当前战况收局？";sub="先比较各方城数，再比总兵力；完全相同为平局";} label(c,title,288,171,31,TEXT_PRIMARY);label(c,sub,288,211,22,TEXT_SECONDARY);
        if(a.overlay==FrozenWinterApp.MENU){
            String[] names={"继续游戏","结束回合","选择新战局","玩法介绍","按战况结算"};
            String[] notes={"回到地图观察与下令","敌方随后行动，之后结算收入","重新选择模式、起点与争夺路线","据点、战术、季节与胜利条件",g.canSettle()?"先比城数，再比兵力；相同则平局":"仅常规模式完整十回合后可用"};
            for(int i=0;i<5;i++)option(c,names[i],notes[i],i,a.focus,228+i*72,(i!=1||g.phase==0)&&(i!=4||g.canSettle()));
        }else if(a.overlay==FrozenWinterApp.CITY){
            String block=g.buildBlock(g.cursor);
            option(c,"增援 +"+Math.min(2,12-g.troops[g.cursor])+"兵 · 3军资",block.isEmpty()?"每城每回合一次，全军每回合两次":block,0,a.focus,246,block.isEmpty());
            option(c,"以此城出发","方向键选邻城：友城调兵，敌城出征",1,a.focus,337,true);
            option(c,"取消选中","回到自由观察地图",2,a.focus,428,true);
        }else if(a.overlay==FrozenWinterApp.BATTLE){
            for(int t=0;t<3;t++){
                boolean win=g.wouldWin(g.selected,a.target,t);String block=g.attackBlock(g.selected,a.target,t);
                String outcome=win?"占领后余 "+g.survivors(g.selected,a.target,t)+" 兵":"受阻：我损"+g.failedLoss(g.selected,a.target,t)+" / 敌损"+g.defenderLoss(g.selected,a.target);
                String detail=t==0?"战力+2，获胜额外损耗1兵":t==1?"败战少损1兵":"额外1军粮，战力+1并绕关隘";
                option(c,GameEngine.TACTICS[t]+" · "+g.attackCost(g.attacksUsed,t)+"军粮 · "+outcome,block.isEmpty()?detail:block,t,a.focus,246+t*91,block.isEmpty());
            }
        }else if(a.overlay==FrozenWinterApp.TRANSFER){
            String[] names={"调动1兵","调动一半","尽量调满（原城留1兵）"};
            for(int i=0;i<3;i++){
                int n=g.marchAmount(g.selected,a.target,i);String block=g.marchBlock(g.selected,a.target,n);
                option(c,names[i]+" · "+n+"人",block.isEmpty()?"调后：原城 "+(g.troops[g.selected]-n)+"兵，目标 "+(g.troops[a.target]+n)+"兵":block,i,a.focus,246+i*91,block.isEmpty());
            }
        }else{
            option(c,a.overlay==FrozenWinterApp.END_TURN?"确认结束回合":a.overlay==FrozenWinterApp.SETTLE?"确认按战况结算":"确认选择新战局",a.overlay==FrozenWinterApp.END_TURN?"未使用的行动次数不会累积":"回到战局选择画面",0,a.focus,280,true);
            option(c,"继续本局","返回军令菜单",1,a.focus,380,true);
        }
        if(!a.feedback.isEmpty())label(c,a.feedback,288,597,21,ERROR);
        else label(c,"↑ ↓ 选择    OK 确认    返回 / 菜单 关闭",288,609,21,TEXT_SECONDARY);
    }
    private void drawResult(Canvas c,GameEngine g){
        shade(c);box(c,252,132,776,478,SURFACE_ELEVATED);
        center(c,g.winner<0?"势均力敌":g.winner==0?"关山大捷":"战线失守",640,222,58,g.winner==0?SUCCESS:g.winner<0?ACCENT:ERROR);
        center(c,g.resultReason,640,275,25,TEXT_PRIMARY);
        for(int own=0;own<3;own++)label(c,GameEngine.FACTIONS[own]+"     "+g.countTowns(own)+" 城 / "+g.totalTroops(own)+" 兵",442,337+own*43,27,color(own));
        center(c,"我军夺城 "+g.captured+" 次 · 失城 "+g.lost+" 次 · 下令 "+g.orders+" 次",640,494,23,TEXT_SECONDARY);
        center(c,"OK 选择下一场战局    返回 大厅",640,563,25,PRIMARY);
    }
    private void drawHelp(Canvas c){
        label(c,"军令手册",52,78,44,TEXT_PRIMARY);
        label(c,"速战十回合；常规战至胜负，完整十回合后可主动结算。控制8城提前获胜。",52,126,26,TEXT_SECONDARY);
        box(c,48,166,568,434,SURFACE);box(c,640,166,592,434,SURFACE);
        label(c,"01  下令与据点",74,211,29,PRIMARY);
        String[] left={"OK 选己城 → ↑↓ 选军令 → OK 下令","补兵：3军资增援2兵，每城每回合1次","增援每回合2次；调兵2次，可选数量","粮仓：每回合额外 +1 军粮","军营：每回合额外 +1 军资、驻军 +1","关隘：有驻军时防守战力 +2","每城收入1军资；全军每回合基础1军粮","每轮结束，后方驻军自动沿友城前进一步","我军：关隘守军坚守，其他城迂回"};
        for(int i=0;i<left.length;i++)label(c,left[i],74,257+i*38,22,TEXT_PRIMARY);
        label(c,"02  战术与寒潮",666,211,29,ACCENT);
        String[] right={"突击克迂回，坚守克突击，迂回克坚守","克制战力 +2，被克制 -2；同战术无加成","突击战力 +2，获胜时多损耗1兵","坚守败战少损1兵；迂回 +1战力并绕关隘","出征留1兵；战力必须大于防守才能占领","偶数回合寒潮：3次攻击、基础军粮减半","寒潮开放北寨—霸州冰道；迂回另花1军粮","控制6城触发联盟：两军优先攻击我军","攻击按次耗油1/2；寒潮为0/1/1"};
        for(int i=0;i<right.length;i++)label(c,right[i],666,257+i*38,22,TEXT_PRIMARY);
        label(c,"敌军爱抢粮仓、守军偏突击；三方军爱控关隘、守军偏坚守。",52,645,24,TEXT_SECONDARY);
        label(c,"OK / 返回 继续     菜单打开时暂停敌军行动；战前预览与实际结算一致。",52,692,23,PRIMARY);
    }
}
