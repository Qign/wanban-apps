package tv.wanban.apps.familykit;

import java.util.Random;

/** App-specific checks: elapsed time, bounded actions, random membership, atomic persistence. */
public final class FamilyToolsChecks {
    private static int checks;
    static void ok(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
    static FamilyTools fresh(){return new FamilyTools(new Random(4701));}
    static void roundTrip(FamilyTools s){FamilyTools t=fresh();ok(t.restore(s.save()),"valid restore");ok(t.save().equals(s.save()),"round trip equality");ok(!t.timerRunning&&!t.watchRunning,"restored paused");}
    public static void main(String[] args){
        FamilyTools t=fresh();t.configureTimer(0);ok(t.timerSeconds==1,"timer lower bound");t.toggleTimer(100);t.tick(350);ok(t.remainingMs==750,"elapsed milliseconds");t.tick(300);ok(t.remainingMs==750,"backward clock ignored");t.suspend(600);ok(t.remainingMs==500&&!t.timerRunning,"pause charges elapsed time");t.rebase(1000000);t.tick(1000001);ok(t.remainingMs==500,"background excluded");t.toggleTimer(1000001);t.tick(1000501);ok(t.timerDone&&!t.timerRunning&&t.remainingMs==0,"completion");int rev=t.saveRevision;t.tick(2000000);ok(rev==t.saveRevision,"completion once");roundTrip(t);t.toggleTimer(2000000);ok(t.remainingMs==1000&&!t.timerDone&&t.timerRunning,"restart complete timer");t.configureTimer(999999);ok(t.timerSeconds==5999,"timer upper bound");t.toggleTimer(2000000);t.tick(9000000);ok(t.timerDone,"delayed frame preserves full elapsed time");
        t=fresh();t.toggleWatch(0);for(int i=1;i<=12;i++){t.tick(i*125);t.lap();}ok(t.lapCount==8&&t.laps[0]==625&&t.laps[7]==1500,"latest eight cumulative laps");roundTrip(t);t.resetWatch();ok(t.watchMs==1500,"running reset rejected");t.suspend(1600);t.resetWatch();ok(t.watchMs==0&&t.lapCount==0,"watch reset");roundTrip(t);t.toggleWatch(2000);t.tick(2000+FamilyTools.MAX_WATCH_MS+100);ok(t.watchMs==FamilyTools.MAX_WATCH_MS&&!t.watchRunning,"watch cap");roundTrip(t);
        t=fresh();ok(!t.adjustScore(0,-1)&&!t.canUndo(),"no history for ineffective decrement");for(int i=0;i<80;i++)t.adjustScore(0,1);for(int i=0;i<64;i++)ok(t.undo(),"bounded undo exists");ok(!t.undo()&&t.scoreA==16,"64 undo capacity");t.adjustScore(1,2000);ok(t.scoreB==999,"score upper bound");ok(!t.adjustScore(1,1),"score cap ineffective");t.undo();ok(t.scoreB==0,"undo capped action");for(int i=0;i<5;i++)t.cycleTarget();ok(t.targetIndex==1,"target cycle");roundTrip(t);t.resetScores();ok(t.scoreA==0&&t.scoreB==0&&!t.canUndo(),"reset scores and history");
        for(int size=2;size<=99;size++)for(int run=0;run<20;run++){t=fresh();t.setLotSize(size);boolean[] seen=new boolean[100];for(int i=0;i<size;i++){int n=t.drawLot();ok(n>=1&&n<=size,"lot range");ok(!seen[n],"lot unique");seen[n]=true;roundTrip(t);}ok(t.drawLot()==0&&t.lotCount==size,"lot exhausted");t.setLotSize(size==99?2:size+1);ok(t.lotCount==0&&t.lotResult==0,"lot reconfiguration resets");roundTrip(t);}
        t=fresh();t.setLotSize(999);ok(t.lotSize==99,"99 people upper bound");t.setLotSize(-1);ok(t.lotSize==2,"two people lower bound");
        t=fresh();t.setLotSize(30);for(int i=0;i<19;i++)t.drawLot();t.adjustScore(1,7);t.configureTimer(123);
        String modern=t.save();String[] parts=modern.split("[|]",-1),old=new String[58];System.arraycopy(parts,0,old,0,54);old[0]="FK1";System.arraycopy(parts,123,old,54,4);
        FamilyTools migrated=fresh();ok(migrated.restore(String.join("|",old)),"read actual FK1 field layout");ok(migrated.save().equals(modern),"legacy migration preserves all fields and draw order");
        while(migrated.lotCount<30)migrated.drawLot();roundTrip(migrated);migrated.setLotSize(99);for(int i=0;i<99;i++)migrated.drawLot();roundTrip(migrated);
        parts=migrated.save().split("[|]",-1);parts[25]=parts[24];String before=migrated.save();ok(!migrated.restore(String.join("|",parts))&&before.equals(migrated.save()),"reject duplicate in 99-person save atomically");
        t=fresh();for(int count=1;count<=4;count++){t.setDiceCount(count);for(int j=0;j<200;j++){t.rollDice();int sum=0;for(int i=0;i<4;i++){ok(i<count?t.dice[i]>=1&&t.dice[i]<=6:t.dice[i]==0,"dice active/inactive range");sum+=t.dice[i];}ok(sum==t.diceTotal(),"dice sum");}roundTrip(t);}t.setDiceCount(1);ok(t.diceRolls==0&&t.diceTotal()==0,"dice count clears result");roundTrip(t);
        t=fresh();int prior=-1;for(int i=0;i<1000;i++){int n=t.chooseMeal();ok(n>=0&&n<12&&n!=prior,"meal membership and no consecutive duplicate");prior=n;}for(int i=1;i<12;i++)t.toggleMeal(i);ok(t.mealMask==1&&!t.toggleMeal(0),"retain at least one meal");for(int i=0;i<20;i++)ok(t.chooseMeal()==0,"single meal choice");roundTrip(t);t.allMeals();ok(t.mealCount()==12,"all meals");t.chooseMeal();int chosen=t.mealResult;t.toggleMeal(chosen);ok(t.mealResult==-1,"excluded result cleared");roundTrip(t);
        String valid=t.save();String[] tokens=valid.split("[|]",-1);String[] bad={null,"",valid.substring(0,valid.length()-2),valid+"|0",valid.replace("FK2","FK9"),valid.replaceFirst("900[|]","0|")};for(String v:bad){ok(!t.restore(v),"reject invalid save");ok(valid.equals(t.save()),"restore atomic");}
        for(int i=1;i<tokens.length;i++){String original=tokens[i];tokens[i]="999999999999999999999999";ok(!t.restore(String.join("|",tokens)),"numeric overflow rejected");ok(valid.equals(t.save()),"invalid field atomic");tokens[i]=original;}
        System.out.println("FamilyTools checks passed: "+checks);
    }
}
