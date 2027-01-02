package tv.wanban.apps.doudizhu;

import tv.wanban.sdk.AppContext;

/** Small bounded application queue. Host owns decoding, mute and actual playback. */
final class VoicePlayer {
    private final AppContext context;
    private final int[] pending=new int[8];
    private int head,count;
    private long until;
    private boolean running,enabled;
    VoicePlayer(AppContext value){context=value;}
    void start(long time){running=true;until=time;clear(time);enabled=available();}
    private boolean available(){
        try{return context.canIUse("audio");}
        catch(NoSuchMethodError|AbstractMethodError e){return false;}
    }
    // Internal new rounds cannot stop a host sample through SDK v1. Preserve its
    // remaining reservation so the first call of the new round does not overlap it.
    void clear(long time){head=count=0;until=Math.max(time,until);}
    void pause(long time){until=time;clear(time);running=false;}
    void resume(long time){until=time;clear(time);running=true;enabled=available();}
    void stop(long time){pause(time);enabled=false;}
    void offer(int clip){
        if(!running||!enabled||clip<0||clip>=VoiceClips.FILES.length)return;
        if(count==pending.length){head=(head+1)%pending.length;count--;}
        pending[(head+count)%pending.length]=clip;count++;
    }
    void update(long time){
        if(!running||!enabled||count==0||time<until)return;
        int clip=pending[head];head=(head+1)%pending.length;count--;
        try{
            context.playAudio(VoiceClips.FILES[clip]);
            // playAudio has no completion callback. Keep a small loading/gap allowance.
            until=time+VoiceClips.DURATION_MS[clip]+140;
        }catch(NoSuchMethodError|AbstractMethodError e){enabled=false;clear(time);}
        catch(RuntimeException e){enabled=false;clear(time);}
    }
    boolean busy(long time){return running&&enabled&&(count>0||time<until);}
}
