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
    private void poly(Canvas c,int color,float... points){
        path.reset();path.moveTo(points[0],points[1]);for(int i=2;i<points.length;i+=2)path.lineTo(points[i],points[i+1]);path.close();
        p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawPath(path,p);
    }
    private static int color(int own){return own==0?SUCCESS:own==1?ERROR:0xFFC4B7D4;}
    public void draw(Canvas c,FrozenWinterApp app){
        GameEngine g=app.engine;c.drawColor(BACKGROUND);
        if(app.screen==FrozenWinterApp.START){drawStart(c,app);return;}
        drawHeader(c,g);drawMap(c,app);drawIntel(c,app);
        label(c,g.regular?"常规目标：控制 8 城获胜；完整第 10 回合后可在暂停面板主动结算":"速战目标：控制 8 城获胜，或第 10 回合结束按城数、兵力结算",42,646,19,TEXT_PRIMARY);
        label(c,"■ 我军 "+g.countTowns(0)+" 城    ◆ 敌军 "+g.countTowns(1)+" 城    ▲ 三方 "+g.countTowns(2)+" 城",42,673,17,TEXT_SECONDARY);
        String hint=g.phase==1?"OK 快进    返回 暂停":app.preview()?
                (g.owner[g.cursor]==0?"原城至少留 1 兵，调入后最多 12 兵。":"★ 推荐战术    稳进按兵力    强攻战力 +2、额外损 1 兵    迂回绕过关防    同战力守方获胜"):
                g.selected>=0?"攻 可攻占    调 可调兵    ！敌军当前可攻占":"";
        if(!app.feedback.isEmpty())hint=app.feedback;
        label(c,hint.isEmpty()?g.notice:hint,42,701,18,app.feedback.isEmpty()?TEXT_SECONDARY:ACCENT);
        if(g.phase==2)drawResult(c,g);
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
        title(c,"速战",80,616,23,TEXT_PRIMARY);label(c,"10 回合",214,616,22,ACCENT);label(c,"十回合决胜，敌军不结盟",80,643,16,TEXT_SECONDARY);
        title(c,"常规",385,616,23,TEXT_PRIMARY);label(c,"战至胜负",526,616,21,TEXT_PRIMARY);label(c,"七城引发合围，十回合后可结算",385,643,16,TEXT_SECONDARY);
        line(c,741,592,741,649,OUTLINE,1);title(c,GameEngine.SCENARIOS[a.scenarioFocus],771,614,22,TEXT_PRIMARY);
        label(c,a.modeFocus==0?"速战 · 十回合":"常规 · 战至胜负",771,642,17,TEXT_SECONDARY);
        box(c,950,594,266,52,ACCENT);label(c,"进入战场",970,629,24,INK);label(c,"OK",1166,629,20,INK);
        label(c,"← → 切换模式   ↓ 开局   ↑ 玩法   OK 出征   返回 暂停",55,701,17,TEXT_SECONDARY);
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
        if(a.preview())line(c,GameEngine.TOWN_X[g.selected],GameEngine.TOWN_Y[g.selected]-10,GameEngine.TOWN_X[g.cursor],GameEngine.TOWN_Y[g.cursor]-10,ACCENT,3);
        if(g.winter){
            float x=GameEngine.TOWN_X[1],y=GameEngine.TOWN_Y[1],xx=GameEngine.TOWN_X[6],yy=GameEngine.TOWN_Y[6];
            for(int k=0;k<24;k+=2)line(c,x+(xx-x)*k/24,y+(yy-y)*k/24,x+(xx-x)*(k+1)/24,y+(yy-y)*(k+1)/24,TEXT_SECONDARY,2);
            box(c,400,262,127,27,0xFF203F40);border(c,400,262,127,27,TEXT_MUTED,1);label(c,"新冰道 · 已连通",408,281,15,TEXT_PRIMARY);
        }
        for(int i=0;i<12;i++){
            int x=GameEngine.TOWN_X[i],y=GameEngine.TOWN_Y[i],own=g.owner[i];castle(c,x,y,own,GameEngine.TYPES[i]);
            int fill=own==0?0xFF132F2D:own==1?0xFF402F2A:0xFF302E3C;box(c,x-61,y+15,123,31,fill);
            int source=g.selected>=0?g.selected:g.cursor;
            boolean near=g.phase==0&&g.owner[source]==0&&g.linked(source,i);
            boolean attack=near&&g.takeable(source,i);
            boolean move=near&&g.selected>=0&&g.marchBlock(source,i,1).isEmpty();
            border(c,x-61,y+15,123,31,attack?ACCENT:color(own),attack||move?3:1);
            if(attack||move){
                box(c,x-58,y-53,30,27,attack?ACCENT:SUCCESS);
                label(c,attack?"攻":"调",x-53,y-32,19,INK);
            }
            if(g.selected==i){box(c,x-61,y+15,123,31,0xFF2E493E);border(c,x-61,y+15,123,31,ACCENT,2);}
            if(g.cursor==i)border(c,x-66,y-55,133,106,ACCENT,2);
            title(c,GameEngine.TOWN_NAMES[i],x-51,y+38,20,TEXT_PRIMARY);label(c,String.format(java.util.Locale.ROOT,"%02d",g.troops[i]),x+27,y+39,23,TEXT_PRIMARY);
            if(g.threatened(i))label(c,"!",x-80,y-28,20,ERROR);
        }
        if(a.gainTime>0){
            int i=a.gainTown;
            label(c,"+"+a.gain,GameEngine.TOWN_X[i]+8,GameEngine.TOWN_Y[i]-55-25*(1-a.gainTime/.85f),25,ACCENT);
        }
        if(a.effectTime>0&&GameEngine.valid(g.lastFrom)&&GameEngine.valid(g.lastTo)){
            float x=GameEngine.TOWN_X[g.lastFrom],y=GameEngine.TOWN_Y[g.lastFrom],xx=GameEngine.TOWN_X[g.lastTo],yy=GameEngine.TOWN_Y[g.lastTo];
            line(c,x,y,xx,yy,ACCENT,3);float t=1-a.effectTime/.35f;p.setColor(TEXT_PRIMARY);c.drawCircle(x+(xx-x)*t,y+(yy-y)*t,5,p);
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
        GameEngine g=a.engine;
        int to=g.cursor,from=g.selected;
        box(c,928,126,309,485,0xFF9FAB94);
        border(c,936,134,293,469,0xFFC3CEB8,1);
        boolean preview=a.preview(),enemy=g.owner[to]!=0;
        if(g.phase==1){drawEnemyTurn(c,g);return;}
        String heading=g.phase==1?"敌军行动":preview?(enemy?"进攻预览":"调兵预览"):from>=0?"已选出发城":"当前据点";
        box(c,950,148,29,29,0xFFA9543E);
        title(c,"令",955,170,20,TEXT_PRIMARY);
        label(c,heading+"  /  "+GameEngine.FACTIONS[g.owner[to]],990,171,19,INK);
        title(c,(preview?GameEngine.TOWN_NAMES[from]+" → ":"")+GameEngine.TOWN_NAMES[to],950,222,34,INK);
        if(preview){
            if(enemy)drawAttack(c,a,from,to);
            else drawMarch(c,a,from,to);
            label(c,"← → 换目标    ↑ ↓ 换方案",950,552,19,INK);
            label(c,"OK 执行      返回 取消",950,584,19,INK);
            return;
        }
        label(c,g.typeName(to)+"   "+g.typeInfo(to),950,260,17,INK);
        line(c,950,278,1215,278,OUTLINE,1);
        label(c,"驻军  "+g.troops[to]+"       防守  "+g.defensePower(to,0),950,312,23,INK);
        String info=enemy?"选择相邻己城出征":g.threatened(to)?"！敌军可攻下此城":"当前无直接威胁";
        box(c,950,333,266,50,SURFACE);
        label(c,info,963,366,20,g.threatened(to)?ERROR:TEXT_PRIMARY);
        label(c,"进攻 "+g.attacksLeft+"    调兵 "+g.marchLeft+"    补兵 "+g.buildLeft,950,423,19,INK);
        if(from>=0){
            label(c,"方向键  指向邻城",950,471,22,INK);
            String block=g.buildBlock(from);
            label(c,block.isEmpty()?"OK 补 "+Math.min(2,12-g.troops[from])+" 兵 · 3 军资":block,950,512,19,INK);
            label(c,"返回  取消选择",950,582,19,INK);
        }else{
            label(c,"方向键 选城    OK 选中",950,471,20,INK);
            label(c,"返回  暂停与战报",950,511,20,INK);
            line(c,950,537,1215,537,OUTLINE,1);
            label(c,"菜单 / 底行再按 ↓  结束回合",950,580,18,INK);
        }
    }
    private void drawEnemyTurn(Canvas c,GameEngine g){
        label(c,"敌军行动  /  "+Math.min(4,g.aiIndex+1)+" / 4",950,172,22,INK);
        title(c,g.aiIndex<2?"敌军调度":"三方军调度",950,223,32,INK);
        label(c,g.aiIndex%2==0?"下一步：增援据点":"下一步：选择进攻",950,263,20,INK);
        line(c,950,283,1215,283,OUTLINE,1);
        label(c,"最新战报",950,319,20,INK);
        if(g.aiIndex==0)label(c,"等待敌军下令……",950,367,20,INK);
        else{
            String report=g.reports[0];
            for(int i=0;i<report.length();i+=13)
                label(c,report.substring(i,Math.min(i+13,report.length())),950,365+(i/13)*32,19,INK);
        }
        box(c,950,505,266,45,SURFACE);
        label(c,"OK  快进至下一回合",963,535,21,TEXT_PRIMARY);
        label(c,"返回  暂停与完整战报",950,584,19,INK);
    }
    private void row(Canvas c,int i,int focus,String name,String value,boolean enabled){
        int y=325+66*i;
        boolean active=i==focus;
        box(c,950,y,266,58,active?ACCENT:SURFACE);
        if(active)border(c,950,y,266,58,INK,2);
        int color=active?INK:enabled?TEXT_PRIMARY:TEXT_SECONDARY;
        label(c,name,961,y+37,20,color);
        label(c,value,1061,y+36,17,color);
    }
    private void drawAttack(Canvas c,FrozenWinterApp a,int from,int to){
        GameEngine g=a.engine;
        int best=g.recommended(from,to),t=a.focus;
        label(c,"出征 "+g.sent(from)+"  留 1    "+g.typeName(to)+"守军 "+g.troops[to],950,255,19,INK);
        int atk=g.attackPower(from,to,t),def=g.defensePower(to,t);
        String reason=g.attackBlock(from,to,t);
        String outcome=atk>def?"可占领":"差 "+(def-atk+1)+" 兵";
        label(c,reason.isEmpty()?"战力 "+atk+" 对 "+def+"    "+outcome:reason,950,298,19,INK);
        for(int i=0;i<3;i++){
            boolean win=g.wouldWin(from,to,i);
            String status=win?"胜 余"+g.survivors(from,to,i):"败 损"+g.failedLoss(from,to,i);
            boolean enabled=g.attackBlock(from,to,i).isEmpty();
            row(c,i,t,GameEngine.TACTICS[i]+(i==best&&win?" ★":""),enabled?g.attackCost(g.attacksUsed,i)+"粮 · "+status:"不可用",enabled);
        }
    }
    private void drawMarch(Canvas c,FrozenWinterApp a,int from,int to){
        GameEngine g=a.engine;
        label(c,"驻军  "+g.troops[from]+"  →  "+g.troops[to]+"      上限 12",950,255,19,INK);
        int amount=g.marchAmount(from,to,a.focus);
        String block=g.marchBlock(from,to,amount);
        label(c,block.isEmpty()?"调后  "+(g.troops[from]-amount)+"  →  "+(g.troops[to]+amount):block,950,298,20,INK);
        for(int i=0;i<3;i++){
            int n=g.marchAmount(from,to,i);
            if(!g.distinctMarch(from,to,i))continue;
            row(c,i,a.focus,i==0?"少量":i==1?"一半":"最多","调 "+n+" 兵",g.marchBlock(from,to,n).isEmpty());
        }
    }
    private void shade(Canvas c){box(c,0,0,1280,720,SCRIM);}
    private void drawResult(Canvas c,GameEngine g){
        shade(c);box(c,252,132,776,478,SURFACE_ELEVATED);
        center(c,g.winner<0?"势均力敌":g.winner==0?"关山大捷":"战线失守",640,222,58,g.winner==0?SUCCESS:g.winner<0?ACCENT:ERROR);
        center(c,g.resultReason,640,275,25,TEXT_PRIMARY);
        for(int own=0;own<3;own++)label(c,GameEngine.FACTIONS[own]+"     "+g.countTowns(own)+" 城 / "+g.totalTroops(own)+" 兵",442,337+own*43,27,color(own));
        center(c,"我军夺城 "+g.captured+" 次 · 失城 "+g.lost+" 次 · 下令 "+g.orders+" 次",640,494,23,TEXT_SECONDARY);
        center(c,"OK 选择下一场战局    返回 暂停",640,563,25,PRIMARY);
    }
}
