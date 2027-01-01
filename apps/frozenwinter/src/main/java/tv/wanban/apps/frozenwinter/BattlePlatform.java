package tv.wanban.apps.frozenwinter;

import java.util.ArrayList;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.PauseAction;

/** Loaded only on hosts with common dialogs. The host owns pause and resume. */
final class BattlePlatform {
    private final AppContext ctx;
    private final FrozenWinterApp app;
    private final GameEngine g;
    private boolean ending;
    BattlePlatform(AppContext ctx,FrozenWinterApp app){this.ctx=ctx;this.app=app;g=app.engine;}
    void help(){ctx.showMessage("关山争雄 · 玩法说明",FrozenWinterApp.HELP);}
    void refresh(){
        if(!ctx.canIUse("pause.menu"))return;
        ArrayList<PauseAction> actions=new ArrayList<>();
        if(app.screen==FrozenWinterApp.PLAY){
            actions.add(new PauseAction("reports","本局战报"));
            actions.add(new PauseAction("stats","战况统计"));
            if(g.phase!=2){
                actions.add(new PauseAction("speed","敌军速度 · "+(app.speed==0?"标准":"快速")));
                actions.add(new PauseAction("home","重选战局"));
                if(g.canSettle())actions.add(new PauseAction("settle","按战况结算"));
            }
        }
        ctx.setPauseActions(actions.toArray(new PauseAction[0]),3,(id,error)->{
            if(error==null&&id!=null&&app.screen==FrozenWinterApp.PLAY)activate(id);
        });
    }
    void confirmEnd(){
        if(ending||app.screen!=FrozenWinterApp.PLAY||g.phase!=0)return;
        ending=true;
        ctx.showConfirm("结束第 "+g.turn+" 回合？","剩余进攻 "+g.attacksLeft+" 次，调兵 "+g.marchLeft+" 次，补兵 "+g.buildLeft+" 次。未用次数不会累积。",
            (yes,error)->{
                ending=false;
                if(app.screen!=FrozenWinterApp.PLAY||g.phase!=0)return;
                if(error!=null)app.endFallback();
                else if(Boolean.TRUE.equals(yes))app.endTurn();
            });
    }
    private void activate(String id){
        switch(id){
            case "reports":
                StringBuilder history=new StringBuilder();
                for(String s:g.reports)if(!s.isEmpty())history.append(s).append('\n');
                ctx.showMessage("最近战报 · 最新在前",history.toString());break;
            case "stats":
                StringBuilder stats=new StringBuilder();
                for(int i=0;i<3;i++)stats.append(GameEngine.FACTIONS[i]).append("   ").append(g.countTowns(i))
                        .append(" 城   ").append(g.totalTroops(i)).append(" 兵\n");
                ctx.showMessage("第 "+g.turn+" 回合",stats+"\n我军夺城 "+g.captured+" 次，失城 "+g.lost+" 次");break;
            case "speed":
                ctx.showChoice("敌军行动速度",new String[]{"标准","快速"},app.speed,(value,error)->{
                    if(error==null&&value!=null&&value>=0&&value<2){app.speed=value;refresh();}
                });break;
            case "home":
                ctx.showConfirm("重选战局","当前进度将丢失。确认后选择继续，回到战场选择页。",(yes,error)->{
                    if(error==null&&Boolean.TRUE.equals(yes))app.home();
                });break;
            case "settle":
                if(g.canSettle())ctx.showConfirm("按战况结算","先比城数，再比总兵力。确认后选择继续查看结果。",(yes,error)->{
                    if(error==null&&Boolean.TRUE.equals(yes)&&g.settleRegular())refresh();
                });break;
        }
    }
}
