package tv.wanban.apps.platformprobe;
import android.graphics.Canvas;
import android.graphics.Paint;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputEvent;

/** Keep new SDK types behind a capability-checked helper for old hosts. */
public final class PlatformProbeApp implements GameApp {
    private final AppContext context;
    private final Paint paint=new Paint(3);
    private ProbeSession probe;
    public PlatformProbeApp(AppContext context) { this.context=context; }
    @Override public void start(long now) {
        try {
            if(context.canIUse("players")&&context.canIUse("device.info")&&context.canIUse("tasks"))
                probe=new ProbeSession(context);
        } catch(LinkageError oldHost) { probe=null; }
    }
    @Override public void draw(Canvas canvas,long now) {
        if(probe!=null){probe.draw(canvas,now);return;}
        canvas.drawColor(0xff101722);paint.setColor(0xffeef3ff);paint.setTextSize(34);
        canvas.drawText("平台能力验收 · 需要宿主 0.5.5.14 或更新版本",70,240,paint);
        paint.setTextSize(24);canvas.drawText("当前宿主缺少玩家、设备信息或后台任务接口。按返回打开退出菜单。",70,300,paint);
    }
    @Override public boolean onInput(InputEvent event) { return probe!=null&&probe.input(event); }
    @Override public boolean onKeyDown(String action,long now) { return false; }
    @Override public boolean onKeyUp(String action,long now) { return false; }
    @Override public void releaseInputs() { if(probe!=null)probe.releaseInputs(); }
    @Override public void pause(long now) { if(probe!=null)probe.paused=true; }
    @Override public void resume(long now) { if(probe!=null)probe.paused=false; }
    @Override public void stop() { if(probe!=null)probe.close();probe=null; }
}
