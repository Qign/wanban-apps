package tv.wanban.apps.frozenwinter;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import static tv.wanban.sdk.AppPalette.*;

public final class GameRenderer {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG),text=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect=new RectF();
    private void box(Canvas c,float x,float y,float w,float h,int color){
        p.setStyle(Paint.Style.FILL);p.setColor(color);rect.set(x,y,x+w,y+h);c.drawRoundRect(rect,12,12,p);
    }
    private void border(Canvas c,float x,float y,float w,float h,int color,float width){
        p.setStyle(Paint.Style.STROKE);p.setColor(color);p.setStrokeWidth(width);rect.set(x,y,x+w,y+h);c.drawRoundRect(rect,12,12,p);p.setStyle(Paint.Style.FILL);
    }
    private void line(Canvas c,float x,float y,float xx,float yy,int color,float width){p.setColor(color);p.setStrokeWidth(width);c.drawLine(x,y,xx,yy,p);}
    private void label(Canvas c,String s,float x,float y,float size,int color){
        text.setTextAlign(Paint.Align.LEFT);text.setTextSize(size);text.setColor(color);c.drawText(s,x,y,text);
    }
    private void center(Canvas c,String s,float x,float y,float size,int color){
        text.setTextAlign(Paint.Align.CENTER);text.setTextSize(size);text.setColor(color);c.drawText(s,x,y,text);
    }
    private void wrap(Canvas c,String s,float x,float y,int chars,int lines,int color){
        if(s==null)return;
        for(int n=0;n<lines&&n*chars<s.length();n++){
            int end=Math.min(s.length(),(n+1)*chars);String part=s.substring(n*chars,end);
            if(n==lines-1&&end<s.length())part=part.substring(0,Math.max(0,part.length()-1))+"…";
            label(c,part,x,y+n*26,20,color);
        }
    }
    private static int color(int own){return own==0?PRIMARY:own==1?ERROR:ACCENT;}
    public void draw(Canvas c,FrozenWinterApp app){
        GameEngine g=app.engine;c.drawColor(g.winter&&app.screen==FrozenWinterApp.PLAY?0xFF122631:BACKGROUND);
        if(app.screen==FrozenWinterApp.START){drawStart(c,app);return;}
        if(app.screen==FrozenWinterApp.HELP){drawHelp(c);return;}
        drawHeader(c,g);drawMap(c,app);drawIntel(c,app);
        label(c,app.feedback.isEmpty()?g.notice:app.feedback,32,652,23,app.feedback.isEmpty()?TEXT_PRIMARY:ACCENT);
        label(c,"方向键 选城   OK 选择 / 下令   返回 取消 / 菜单   菜单键 暂停",32,695,21,TEXT_SECONDARY);
        if(g.phase==2)drawResult(c,g);
        else if(app.overlay!=0)drawOverlay(c,app);
    }
    private void drawStart(Canvas c,FrozenWinterApp a){
        label(c,"残冬争霸",52,110,64,TEXT_PRIMARY);label(c,"0.1.3  /  破冰出征",55,155,23,PRIMARY);
        label(c,"十二城 · 六回合 · 每一步都有代价",55,202,28,TEXT_SECONDARY);
        int[] base={0,0,1,1,0,0,1,1,2,2,2,2};
        for(int n=0;n<3;n++){
            int x=48+n*412;boolean active=n==a.scenarioFocus;
            box(c,x,240,360,302,active?SURFACE_ELEVATED:SURFACE);
            if(active)border(c,x,240,360,302,PRIMARY,4);
            label(c,"0"+(n+1),x+24,280,22,active?PRIMARY:TEXT_MUTED);
            label(c,GameEngine.SCENARIOS[n],x+24,321,34,TEXT_PRIMARY);
            wrap(c,GameEngine.SCENARIO_INFO[n],x+24,360,15,2,TEXT_SECONDARY);
            for(int i=0;i<12;i++){
                int source=n==1?(2-i/4)*4+i%4:n==2?i/4*4+3-i%4:i;
                box(c,x+25+i%4*77,414+i/4*30,63,18,color(base[source]));
            }
            label(c,active?"OK 出征":"← → 选择战局",x+24,523,22,active?PRIMARY:TEXT_MUTED);
        }
        label(c,"先控制8城即胜；六回合结束，先比城数，再比兵力。",52,606,26,TEXT_PRIMARY);
        label(c,"↑ 玩法介绍     ← → 选择开局     OK 开始     返回 大厅",52,670,24,TEXT_SECONDARY);
    }
    private void drawHeader(Canvas c,GameEngine g){
        label(c,"残冬争霸",32,43,30,TEXT_PRIMARY);
        label(c,"第 "+g.turn+" / 6 回合  ·  "+(g.winter?"寒潮":"解冻"),225,42,24,g.winter?PRIMARY:ACCENT);
        label(c,GameEngine.SCENARIOS[g.scenario],545,42,24,TEXT_SECONDARY);
        label(c,"我军 "+g.countTowns(0)+"    铁牙 "+g.countTowns(1)+"    壁垒 "+g.countTowns(2),875,42,23,TEXT_PRIMARY);
        label(c,"废料 "+g.scrap[0]+"（+"+g.scrapIncome(0)+"）  燃料 "+g.fuel[0]+"（+"+g.fuelIncome(0)+"）",32,83,23,TEXT_PRIMARY);
        label(c,"攻击 "+g.attacksLeft+"   调兵 "+g.marchLeft+"   增援 "+g.buildLeft,530,83,23,PRIMARY);
        label(c,g.phase==1?"敌军行动 "+Math.min(4,g.aiIndex+1)+" / 4":g.coalition?"两军已结盟":g.countTowns(0)>=5?"再占1城触发联盟":"目标：控制 8 城",932,83,21,g.coalition?ERROR:ACCENT);
        line(c,32,101,1248,101,OUTLINE,2);
    }
    private void drawMap(Canvas c,FrozenWinterApp a){
        GameEngine g=a.engine;
        label(c,"绿边 可夺取    红边 有危险    金边 出发城",40,137,21,TEXT_SECONDARY);
        for(int i=0;i<12;i++)for(int j=i+1;j<12;j++)if(GameEngine.adjacent(i,j))line(c,GameEngine.TOWN_X[i],GameEngine.TOWN_Y[i],GameEngine.TOWN_X[j],GameEngine.TOWN_Y[j],OUTLINE,4);
        if(g.winter){line(c,340,226,550,390,PRIMARY,4);box(c,404,293,90,30,0xFF122631);center(c,"冰道",449,315,20,PRIMARY);}
        for(int i=0;i<12;i++){
            int x=GameEngine.TOWN_X[i],y=GameEngine.TOWN_Y[i];
            box(c,x-78,y-51,156,104,SURFACE);
            line(c,x-62,y-35,x-22,y-35,color(g.owner[i]),5);
            int edge=g.threatened(i)?ERROR:OUTLINE;
            if(g.takeable(g.selected,i))edge=SUCCESS;
            border(c,x-78,y-51,156,104,edge,2);
            if(g.selected==i)border(c,x-84,y-57,168,116,ACCENT,3);
            if(g.cursor==i)border(c,x-89,y-62,178,126,TEXT_PRIMARY,3);
            label(c,GameEngine.TOWN_NAMES[i],x-63,y-10,25,TEXT_PRIMARY);
            label(c,String.valueOf(g.troops[i]),x-63,y+33,35,color(g.owner[i]));
            label(c,g.typeName(i),x+3,y+29,20,TEXT_SECONDARY);
            if(g.selected==i)label(c,"出发",x+22,y-30,18,ACCENT);
        }
        if(a.effectTime>0&&GameEngine.valid(g.lastFrom)&&GameEngine.valid(g.lastTo)){
            float x=GameEngine.TOWN_X[g.lastFrom],y=GameEngine.TOWN_Y[g.lastFrom],xx=GameEngine.TOWN_X[g.lastTo],yy=GameEngine.TOWN_Y[g.lastTo];
            line(c,x,y,xx,yy,PRIMARY,5);float t=1-a.effectTime/.9f;
            p.setColor(TEXT_PRIMARY);p.setStyle(Paint.Style.FILL);c.drawCircle(x+(xx-x)*t,y+(yy-y)*t,7,p);
        }
    }
    private void drawIntel(Canvas c,FrozenWinterApp a){
        GameEngine g=a.engine;int cur=g.cursor;
        box(c,887,115,361,503,SURFACE);
        label(c,GameEngine.TOWN_NAMES[cur]+"  /  "+g.typeName(cur),909,154,27,TEXT_PRIMARY);
        label(c,GameEngine.FACTIONS[g.owner[cur]]+"  ·  驻军 "+g.troops[cur],909,189,23,color(g.owner[cur]));
        wrap(c,g.typeInfo(cur),909,227,15,2,TEXT_SECONDARY);
        if(g.selected>=0&&g.selected!=cur&&g.linked(g.selected,cur)){
            label(c,"来自 "+GameEngine.TOWN_NAMES[g.selected],909,288,22,ACCENT);
            if(g.owner[cur]!=0){
                int t=bestTactic(g,g.selected,cur);
                label(c,"守军："+(g.enemyTactic(cur)<0?"空城":GameEngine.TACTICS[g.enemyTactic(cur)]),909,323,22,TEXT_PRIMARY);
                label(c,t<0?"本轮暂时无法出征":g.wouldWin(g.selected,cur,t)?"可攻克 · 最多留 "+g.survivors(g.selected,cur,t)+" 兵":"正面受阻，建议先增援",909,357,22,t>=0&&g.wouldWin(g.selected,cur,t)?SUCCESS:ERROR);
                label(c,"OK 查看三种战术与代价",909,390,21,TEXT_SECONDARY);
            }else{
                label(c,"可调兵 "+g.marchAmount(g.selected,cur,2)+" 人",909,328,24,PRIMARY);
                label(c,"OK 选择数量；原城留1兵",909,366,21,TEXT_SECONDARY);
            }
        }else{
            label(c,g.threatened(cur)?"危险：敌军有能力攻克此城":"观察地形，准备下一步",909,291,21,g.threatened(cur)?ERROR:TEXT_PRIMARY);
            label(c,g.winter?"冰道：北炉 ↔ 白湾":"下回合：寒潮、冰道开放",909,327,21,PRIMARY);
            label(c,"突击克迂回，坚守克突击",909,361,21,TEXT_SECONDARY);
            label(c,"迂回克坚守，并绕过堡垒",909,391,21,TEXT_SECONDARY);
        }
        line(c,909,408,1224,408,OUTLINE,2);label(c,"前线战报",909,438,21,TEXT_MUTED);
        for(int i=0;i<3;i++)wrap(c,g.reports[i],909,470+i*47,16,2,i==0?TEXT_PRIMARY:TEXT_SECONDARY);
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
        boolean active=index==focus;box(c,288,y,704,72,active?FOCUS_SURFACE:SURFACE);
        if(active)border(c,288,y,704,72,enabled?PRIMARY:ERROR,3);
        label(c,title,310,y+29,25,enabled?TEXT_PRIMARY:TEXT_MUTED);
        label(c,desc,310,y+57,20,enabled?TEXT_SECONDARY:TEXT_MUTED);
    }
    private void drawOverlay(Canvas c,FrozenWinterApp a){
        GameEngine g=a.engine;shade(c);box(c,252,124,776,516,SURFACE_ELEVATED);
        String title="军令菜单",sub="菜单打开时，敌方行动暂停";
        if(a.overlay==FrozenWinterApp.CITY){title=GameEngine.TOWN_NAMES[g.cursor]+" · 城镇军令";sub="当前守军阵势："+GameEngine.TACTICS[g.enemyTactic(g.cursor)<0?GameEngine.HOLD:g.enemyTactic(g.cursor)];}
        else if(a.overlay==FrozenWinterApp.BATTLE){title=GameEngine.TOWN_NAMES[g.selected]+" → "+GameEngine.TOWN_NAMES[a.target];sub="出征 "+g.sent(g.selected)+" 兵，原城留1兵 · 敌方"+(g.enemyTactic(a.target)<0?"空城":GameEngine.TACTICS[g.enemyTactic(a.target)]);}
        else if(a.overlay==FrozenWinterApp.TRANSFER){title="调兵 · "+GameEngine.TOWN_NAMES[g.selected]+" → "+GameEngine.TOWN_NAMES[a.target];sub="原城至少留1兵；目标驻军最多12兵";}
        else if(a.overlay==FrozenWinterApp.END_TURN){title="结束本回合？";sub="剩余：攻击 "+g.attacksLeft+" · 调兵 "+g.marchLeft+" · 增援 "+g.buildLeft;}
        else if(a.overlay==FrozenWinterApp.NEW_GAME){title="重新选择战局？";sub="本局进度会结束，可以选择三个不同开局";}
        label(c,title,288,171,31,TEXT_PRIMARY);label(c,sub,288,211,22,TEXT_SECONDARY);
        if(a.overlay==FrozenWinterApp.MENU){
            String[] names={"继续游戏","结束回合","选择新战局","玩法介绍"};
            String[] notes={"回到地图观察与下令","敌方随后行动，之后结算收入","重新选择起点与争夺路线","据点、战术、季节与胜利条件"};
            for(int i=0;i<4;i++)option(c,names[i],notes[i],i,a.focus,232+i*83,i!=1||g.phase==0);
        }else if(a.overlay==FrozenWinterApp.CITY){
            String block=g.buildBlock(g.cursor);
            option(c,"增援 +"+Math.min(2,12-g.troops[g.cursor])+"兵 · 3废料",block.isEmpty()?"每城每回合一次，全军每回合两次":block,0,a.focus,246,block.isEmpty());
            option(c,"以此城出发","方向键选邻城：友城调兵，敌城出征",1,a.focus,337,true);
            option(c,"取消选中","回到自由观察地图",2,a.focus,428,true);
        }else if(a.overlay==FrozenWinterApp.BATTLE){
            for(int t=0;t<3;t++){
                boolean win=g.wouldWin(g.selected,a.target,t);String block=g.attackBlock(g.selected,a.target,t);
                String outcome=win?"占领后余 "+g.survivors(g.selected,a.target,t)+" 兵":"受阻：我损"+g.failedLoss(g.selected,a.target,t)+" / 敌损"+g.defenderLoss(g.selected,a.target);
                String detail=t==0?"战力+2，获胜额外损耗1兵":t==1?"败战少损1兵":"额外1燃料，战力+1并绕堡垒";
                option(c,GameEngine.TACTICS[t]+" · "+g.attackCost(g.attacksUsed,t)+"燃料 · "+outcome,block.isEmpty()?detail:block,t,a.focus,246+t*91,block.isEmpty());
            }
        }else if(a.overlay==FrozenWinterApp.TRANSFER){
            String[] names={"调动1兵","调动一半","尽量调满（原城留1兵）"};
            for(int i=0;i<3;i++){
                int n=g.marchAmount(g.selected,a.target,i);String block=g.marchBlock(g.selected,a.target,n);
                option(c,names[i]+" · "+n+"人",block.isEmpty()?"调后：原城 "+(g.troops[g.selected]-n)+"兵，目标 "+(g.troops[a.target]+n)+"兵":block,i,a.focus,246+i*91,block.isEmpty());
            }
        }else{
            option(c,a.overlay==FrozenWinterApp.END_TURN?"确认结束回合":"确认选择新战局",a.overlay==FrozenWinterApp.END_TURN?"未使用的行动次数不会累积":"回到战局选择画面",0,a.focus,280,true);
            option(c,"继续本局","返回军令菜单",1,a.focus,380,true);
        }
        if(!a.feedback.isEmpty())label(c,a.feedback,288,597,21,ERROR);
        else label(c,"↑ ↓ 选择    OK 确认    返回 / 菜单 关闭",288,609,21,TEXT_SECONDARY);
    }
    private void drawResult(Canvas c,GameEngine g){
        shade(c);box(c,252,132,776,478,SURFACE_ELEVATED);
        center(c,g.winner<0?"势均力敌":g.winner==0?"破冰得胜":"战线失守",640,222,58,g.winner==0?SUCCESS:g.winner<0?ACCENT:ERROR);
        center(c,g.resultReason,640,275,25,TEXT_PRIMARY);
        for(int own=0;own<3;own++)label(c,GameEngine.FACTIONS[own]+"     "+g.countTowns(own)+" 城 / "+g.totalTroops(own)+" 兵",442,337+own*43,27,color(own));
        center(c,"我军夺城 "+g.captured+" 次 · 失城 "+g.lost+" 次 · 下令 "+g.orders+" 次",640,494,23,TEXT_SECONDARY);
        center(c,"OK 选择下一场战局    返回 大厅",640,563,25,PRIMARY);
    }
    private void drawHelp(Canvas c){
        label(c,"破冰手册",52,78,44,TEXT_PRIMARY);
        label(c,"十二城，六回合。控制8城立即获胜；到期先比城数，再比总兵力。",52,126,26,TEXT_SECONDARY);
        box(c,48,166,568,434,SURFACE);box(c,640,166,592,434,SURFACE);
        label(c,"01  下令与据点",74,211,29,PRIMARY);
        String[] left={"OK 选己城 → 方向选邻城 → OK 下令","再按本城：3废料增援2兵，每城每回合1次","增援每回合2次；调兵2次，可选数量","油库：每回合额外 +1 燃料","工厂：每回合额外 +1 废料、驻军 +1","堡垒：有驻军时防守战力 +2","每城收入1废料；全军每回合基础1燃料","每轮结束，后方驻军自动沿友城前进一步","我军：堡垒守军坚守，其他城迂回"};
        for(int i=0;i<left.length;i++)label(c,left[i],74,257+i*38,22,TEXT_PRIMARY);
        label(c,"02  战术与寒潮",666,211,29,ACCENT);
        String[] right={"突击克迂回，坚守克突击，迂回克坚守","克制战力 +2，被克制 -2；同战术无加成","突击战力 +2，获胜时多损耗1兵","坚守败战少损1兵；迂回 +1战力并绕堡垒","出征留1兵；战力必须大于防守才能占领","偶数回合寒潮：3次攻击、基础燃料减半","寒潮开放北炉—白湾冰道；迂回另花1燃料","控制6城触发联盟：两军优先攻击我军","攻击按次耗油1/2；寒潮为0/1/1"};
        for(int i=0;i<right.length;i++)label(c,right[i],666,257+i*38,22,TEXT_PRIMARY);
        label(c,"铁牙军爱抢油库、守军偏突击；壁垒军爱控堡垒、守军偏坚守。",52,645,24,TEXT_SECONDARY);
        label(c,"OK / 返回 继续     菜单打开时暂停敌军行动；战前预览与实际结算一致。",52,692,23,PRIMARY);
    }
}
