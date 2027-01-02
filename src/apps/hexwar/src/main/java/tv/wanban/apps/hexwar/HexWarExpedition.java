package tv.wanban.apps.hexwar;

/** Seeded expedition state. Its single save value includes each completed battle action. */
final class HexWarExpedition {
    static final String SAVE = "expedition.state.v1", BATTLE_SAVE = "expedition.battle.v1";
    static final String[] TACTICS = {"穿林行军","盾墙相援","乘隙追击","撞阵","震荡余波","战地救护","轻装先遣","就地整备"};
    static final String[] EFFECT1 = {"林地移动消耗改为 1","邻接友军时，受到伤害 -2","弓手攻击队友已伤目标 +3","盾击受阻时，额外伤害 +4","法师普攻溅射一名邻敌","医师在场，回合末恢复 3","首回合所有队员移动 +1","战后生命恢复提高至 35%"};
    static final String[] EFFECT2 = {"利用林地从侧翼接近敌人","最低伤害为 1，注意范围扫击","先剑士／法师，再由弓手追击","利用山石、边界和其他单位","额外 3 点，优先最低生命敌人","治疗生命比例最低的存活队友","抢先占据掩护或接近烽台","让小队以更好状态迎接下一战"};
    static final String[] SKILLS = {"盾击","缚足箭","震荡","包扎"};
    static final String[] ROLES = {"近战重甲 · 盾击退敌一格","射程三格 · 战技限制移动","法术破甲 · 战技邻格伤害 6","射程两格 · 战技治疗 35%"};
    final int[] hp = new int[4], lineup = {0,1,2}, offers = new int[3];
    final String[] rosterLines = new String[4];
    boolean active, finished, inBattle, settled, practice, initial, slow, rerolled;
    int seed, randomState, stage, route, coins, tactics, rosterSize = 3, choice, swapSlot = -1, totalTurns, wins;
    int savedScreen = HexWarGame.REWARD;
    String header = "", summary = "", tacticalLine = "", battleTitle = "", battleGoal = "", endTitle = "";

    void start(int value) {
        seed = value; randomState = value == 0 ? 31 : value;
        active = initial = true; finished = inBattle = settled = practice = slow = rerolled = false;
        stage = route = tactics = totalTurns = wins = choice = 0; coins = 10; rosterSize = 3; swapSlot = -1;
        for (int i = 0; i < 4; i++) hp[i] = HexWarEngine.maxHp(i);
        for (int i = 0; i < 3; i++) lineup[i] = i;
        drawOffers();
    }
    int next(int bound) { randomState ^= randomState << 13; randomState ^= randomState >>> 17; randomState ^= randomState << 5; return (randomState & 0x7fffffff) % bound; }
    void drawOffers() {
        int count = 0;
        while (count < 3) {
            int n = next(8); if ((tactics & 1 << n) != 0 || (n == 5 && rosterSize < 4)) continue;
            boolean duplicate = false; for (int i = 0; i < count; i++) if (offers[i] == n) duplicate = true;
            if (!duplicate) offers[count++] = n;
        }
        choice = 0;
    }
    boolean chooseTactic(int index) {
        if (index < 0 || index >= 3 || (tactics & 1 << offers[index]) != 0) return false;
        tactics |= 1 << offers[index]; return true;
    }
    boolean recruit() { if (rosterSize == 4 || coins < 25) return false; coins -= 25; rosterSize = 4; hp[3] = HexWarEngine.maxHp(3); return true; }
    boolean heal() {
        if (coins < 15) return false; boolean needed = false;
        for (int i = 0; i < rosterSize; i++) if (hp[i] < HexWarEngine.maxHp(i)) needed = true;
        if (!needed) return false; coins -= 15; recover(35); return true;
    }
    void recover(int percent) { for (int i = 0; i < rosterSize; i++) hp[i] = Math.min(HexWarEngine.maxHp(i), hp[i] + (HexWarEngine.maxHp(i) * percent + 99) / 100); }
    int slot(int type) { for (int i = 0; i < 3; i++) if (lineup[i] == type) return i; return -1; }
    void settle(HexWarEngine g) {
        if (settled) return; settled = true; totalTurns += g.turn;
        for (int i = 0; i < 3; i++) hp[lineup[i]] = g.units[i].hp;
        if (g.phase == HexWarEngine.WIN) { wins++; coins += stage == 1 && route == 1 ? 30 : 20; recover((tactics & 128) != 0 ? 35 : 20); }
    }
    void refresh(HexWarGame game) {
        header = "短征途  " + (stage + 1) + " / 3 战   ·   军资 " + coins + (practice ? "   · 练习" : "");
        summary = "已胜 " + wins + " 战   /   累计 " + totalTurns + " 回合   /   路线种子 " + (seed & 0x7fffffff);
        StringBuilder names = new StringBuilder("战术：");
        for (int i = 0; i < 8; i++) if ((tactics & 1 << i) != 0) { if (names.length() > 3) names.append(" · "); names.append(TACTICS[i]); }
        tacticalLine = names.length() == 3 ? "选择你的第一项战术" : names.toString();
        battleTitle = stage == 2 ? "03  烽塔守将" : stage == 0 ? route == 0 ? "01  林地遭遇" : "01  夺取烽台" : route == 0 ? "02  石门守军" : "02  精英阻截";
        battleGoal = stage == 2 ? "击退守将即胜；红色预警列将在敌方回合受到 8 点扫击" : stage == 0 && route == 1 ? "八回合内占住烽台，并守到下一玩家回合开始" : "击退全部敌军；战后保留生命，恢复部分伤势";
        endTitle = wins == 3 ? practice ? "练习征途完成" : "短征途完成" : "小队暂时撤退";
        for (int i = 0; i < 4; i++) { int pos=slot(i), life=inBattle&&!settled&&pos>=0?game.g.units[pos].hp:hp[i]; rosterLines[i] = i >= rosterSize ? "营地可招募 · 25 军资" : (pos >= 0 ? "出战" : "替补") + "   生命 " + life + "/" + HexWarEngine.maxHp(i); }
    }
    String encode(HexWarGame game) {
        HexWarEngine g = game.g; StringBuilder b = new StringBuilder(1800); b.append("HWX1");
        add(b, active?1:0,finished?1:0,inBattle?1:0,settled?1:0,practice?1:0,initial?1:0,slow?1:0,rerolled?1:0,seed,randomState,stage,route,coins,tactics,rosterSize,choice,swapSlot,totalTurns,wins,game.screen,game.mode,game.selected,game.focus,game.barIndex,game.commandIndex,game.overlayIndex,game.resultIndex,game.confirmKind,game.returnScreen,game.skillMode?1:0);
        for (int n:hp) add(b,n); for (int n:lineup) add(b,n); for (int n:offers) add(b,n);
        add(b,g.count,g.phase,g.level,g.turn,g.objective,g.goalCell,g.limit,g.kills,g.score,g.enemyIndex,g.pendingEnemy,g.expedition?1:0,g.tactics,g.bossId,g.warningCol,g.captureHold,g.sweepDone?1:0);
        for (byte n:g.terrain) add(b,n);
        for (int i=0;i<g.count;i++) { HexWarEngine.Unit u=g.units[i]; add(b,u.team,u.type,u.cell,u.hp,u.maxHp,u.atk,u.def,u.mov,u.range,u.origin,u.alive?1:0,u.moved?1:0,u.acted?1:0,u.skillUsed?1:0,u.rooted?1:0,u.marked?1:0,u.pathLength); for(int j=0;j<u.pathLength;j++)add(b,u.path[j]); }
        return b.toString();
    }
    private static void add(StringBuilder b,int... values) { for(int v:values)b.append(',').append(v); }
    boolean restore(HexWarGame game,String value) {
        if(value==null||value.length()>16000||!value.startsWith("HWX1,"))return false;
        try {
            Cursor c=new Cursor(value); HexWarEngine g=game.g;
            active=c.flag();finished=c.flag();inBattle=c.flag();settled=c.flag();practice=c.flag();initial=c.flag();slow=c.flag();rerolled=c.flag();
            seed=c.any();randomState=c.any();if(randomState==0)throw new IllegalArgumentException();
            stage=c.get(0,2);route=c.get(0,1);coins=c.get(0,10000);tactics=c.get(0,255);rosterSize=c.get(3,4);choice=c.get(0,8);swapSlot=c.get(-1,2);totalTurns=c.get(0,100000);wins=c.get(0,3);
            savedScreen=c.get(0,HexWarGame.JOURNAL);game.screen=savedScreen;game.mode=c.get(0,3);game.selected=c.get(-1,9);game.focus=c.get(-1,71);game.barIndex=c.get(0,3);game.commandIndex=c.get(0,3);game.overlayIndex=c.get(0,5);game.resultIndex=c.get(0,2);game.confirmKind=c.get(0,2);game.returnScreen=c.get(0,HexWarGame.JOURNAL);game.skillMode=c.flag();
            for(int i=0;i<4;i++)hp[i]=c.get(0,HexWarEngine.maxHp(i));
            int mask=0;for(int i=0;i<3;i++){lineup[i]=c.get(0,rosterSize-1);if((mask&1<<lineup[i])!=0)throw new IllegalArgumentException();mask|=1<<lineup[i];}
            for(int i=0;i<3;i++)offers[i]=c.get(0,7);
            g.count=c.get(3,10);g.phase=c.get(0,3);g.level=c.get(0,5);g.turn=c.get(1,10000);g.objective=c.get(0,2);g.goalCell=c.get(-1,71);g.limit=c.get(0,100);g.kills=c.get(0,10);g.score=c.get(0,100000);g.enemyIndex=c.get(0,g.count);g.pendingEnemy=c.get(-1,g.count-1);g.expedition=c.flag();g.tactics=c.get(0,255);g.bossId=c.get(-1,g.count-1);g.warningCol=c.get(-1,11);g.captureHold=c.get(-1,g.count-1);g.sweepDone=c.flag();
            for(int i=0;i<72;i++)g.terrain[i]=(byte)c.get(0,3);
            boolean[] occupied=new boolean[72];
            for(int i=0;i<g.count;i++){HexWarEngine.Unit u=g.units[i];u.team=c.get(0,1);u.type=c.get(0,3);u.cell=c.get(0,71);u.hp=c.get(0,200);u.maxHp=c.get(1,200);u.atk=c.get(1,100);u.def=c.get(0,100);u.mov=c.get(1,10);u.range=c.get(1,10);u.origin=c.get(-1,71);u.alive=c.flag();u.moved=c.flag();u.acted=c.flag();u.skillUsed=c.flag();u.rooted=c.flag();u.marked=c.flag();u.pathLength=c.get(0,72);for(int j=0;j<u.pathLength;j++)u.path[j]=c.get(0,71);
                if(u.hp>u.maxHp||u.alive!=(u.hp>0)||(u.alive&&(occupied[u.cell]||g.terrain[u.cell]==HexWarEngine.ROCK))||(i<3?u.team!=0:u.team!=1)||(u.moved&&u.origin<0))throw new IllegalArgumentException();
                if(u.alive)occupied[u.cell]=true;u.updateText();
            }
            if(c.index!=c.parts.length||game.selected>=g.count||(inBattle&&(g.tactics!=tactics||!g.expedition)))throw new IllegalArgumentException();
            if(game.selected>=0&&!g.canAct(game.selected)){game.selected=-1;game.mode=0;game.skillMode=false;}
            g.eventType=HexWarEngine.EV_NONE;g.eventSerial++;g.eventLine="征途进度已恢复";game.playingExpedition=true;
            game.restoreVisuals();return true;
        }catch(RuntimeException invalid){active=false;return false;}
    }
    private static final class Cursor { final String[] parts;int index=1;Cursor(String value){parts=value.split(",",-1);}int any(){return Integer.parseInt(parts[index++]);}int get(int min,int max){int v=any();if(v<min||v>max)throw new IllegalArgumentException();return v;}boolean flag(){return get(0,1)==1;} }
}
