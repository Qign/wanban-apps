package tv.wanban.apps.petrush;

import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import tv.wanban.sdk.AppContext;

/** Repeatable input models, not a claim about human playtest completion times. */
public final class PetRushBalanceChecks {
    static final class Run {
        final Object game;
        final Map<String,Field> fields=new HashMap<>();
        final Method update,key;
        final float[] xs,ends,fishX;
        final int[] lanes,ids,fishLane;
        final boolean[] active;
        final Random random;
        int tracked=-1,target=-1,groups;
        Run(Class<?> type,int seed)throws Exception {
            game=type.getConstructor(AppContext.class).newInstance((AppContext)null);
            for(Field f:type.getDeclaredFields()){f.setAccessible(true);fields.put(f.getName(),f);}
            type.getMethod("resetForStart",int.class).invoke(game,0);
            key=type.getMethod("onKeyDown",int.class);key.invoke(game,23);
            update=type.getDeclaredMethod("update",float.class);update.setAccessible(true);
            set("rngState",seed*7919);set("elapsed",90f);set("teamSize",20);
            random=new Random(seed*31L);
            xs=(float[])get("obsX");lanes=(int[])get("obsLane");ids=(int[])get("obsGroup");
            ends=(float[])get("groupEndX");active=(boolean[])get("groupActive");
            fishX=(float[])get("fishX");fishLane=(int[])get("fishLane");
        }
        Object get(String name)throws Exception{return fields.get(name).get(game);}
        int n(String name)throws Exception{return fields.get(name).getInt(game);}
        float value(String name)throws Exception{return fields.get(name).getFloat(game);}
        void set(String name,Object value)throws Exception{fields.get(name).set(game,value);}
        void steer(double miss)throws Exception {
            int slot=-1;float nearest=Float.MAX_VALUE,front=Float.MAX_VALUE;
            for(int i=0;i<active.length;i++)if(active[i]&&ends[i]>=352f&&ends[i]<nearest){slot=i;nearest=ends[i];}
            int mask=0;
            for(int i=0;i<n("obsCount");i++)if(ids[i]==slot){mask|=1<<lanes[i];front=Math.min(front,xs[i]);}
            if(slot!=tracked){
                tracked=slot;target=-1;
                if(slot>=0){
                    groups++;int current=n("currentLane");
                    for(int i=0;i<3;i++)if((mask&(1<<i))==0&&(target<0||Math.abs(i-current)<Math.abs(target-current)))target=i;
                    // A fixed percentage of groups is deliberately misread and
                    // followed in a blocked lane for its full duration.
                    if(random.nextDouble()<miss){
                        int[] blocked=new int[3];int count=0;
                        for(int i=0;i<3;i++)if((mask&(1<<i))!=0)blocked[count++]=i;
                        if(count>0)target=blocked[random.nextInt(count)];
                    }
                }
            }
            int desired=n("currentLane");
            if(slot>=0&&front<650f){desired=target;}
            else {
                float nearestFish=650f;
                for(int i=0;i<n("fishCount");i++)if(fishX[i]>=352f&&fishX[i]<nearestFish){nearestFish=fishX[i];desired=fishLane[i];}
            }
            int current=n("currentLane");
            if(desired>=0&&desired<current)key.invoke(game,19);
            else if(desired>current)key.invoke(game,20);
        }
        double play(double miss)throws Exception {
            while(value("elapsed")<300f&&n("state")==1){steer(miss);update.invoke(game,0.05f);}
            return Math.min(300,value("elapsed"));
        }
    }
    static int checks;
    static void check(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
    static String summary(String name,double miss,double[] times){
        Arrays.sort(times);int survivors=0;for(double t:times)if(t>=300)survivors++;
        return String.format(Locale.US,"{\"version\":\"%s\",\"wholeGroupErrorRate\":%.2f,\"runs\":%d,\"p25Seconds\":%.2f,\"medianSeconds\":%.2f,\"p75Seconds\":%.2f,\"survived300Seconds\":%d}",
            name,miss,times.length,times[times.length/4],times[times.length/2],times[times.length*3/4],survivors);
    }
    public static void main(String[] args)throws Exception {
        Class<?> previous=Class.forName("tv.wanban.apps.petrush.PetRushPreviousGame");
        List<String> rows=new ArrayList<>();
        for(double miss:new double[]{0.1,0.2,0.3}){
            double[] oldTimes=new double[64],newTimes=new double[64];
            for(int seed=0;seed<64;seed++){
                oldTimes[seed]=new Run(previous,seed+1).play(miss);
                newTimes[seed]=new Run(PetRushGame.class,seed+1).play(miss);
            }
            rows.add(summary("0.1.5",miss,oldTimes));rows.add(summary("0.1.6",miss,newTimes));
            System.out.println(rows.get(rows.size()-2));System.out.println(rows.get(rows.size()-1));
            check(newTimes[32]<oldTimes[32]-25,"materially higher pressure at identical group-error rate");
            if(miss>=0.2)check(newTimes[32]<145,"high-pressure phase drains full 20-cat reserve promptly");
        }
        String report="{\"model\":\"Start at 90s with 20 cats; fixed 10/20/30 percent of groups deliberately followed in a blocked lane; real food and collision rules; 300s cap. Synthetic sensitivity comparison, not human playtest timings.\",\"rows\":["+String.join(",",rows)+"],\"assertions\":"+checks+"}";
        Files.writeString(Path.of(System.getProperty("balance.dir"),"balance-report.json"),report,StandardCharsets.UTF_8);
        System.out.println("Balance comparison: "+checks+" checks, 384 paired-version synthetic runs");
    }
}
