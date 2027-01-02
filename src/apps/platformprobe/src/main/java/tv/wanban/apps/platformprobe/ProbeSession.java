package tv.wanban.apps.platformprobe;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Looper;
import java.util.ArrayList;
import tv.wanban.sdk.*;

final class ProbeSession {
    private final AppContext ctx;
    private final AppPlayers players;
    private final AppJobs jobs;
    private final Paint p=new Paint(3);
    private final ArrayList<AppTask> tasks=new ArrayList<>();
    private final ArrayList<String> log=new ArrayList<>();
    private AppTask ticker;
    private int tab,slot,taskAction,armed;
    private long refreshed=-1,ticks;
    private DeviceInfo device;
    private String last="等待设备输入";
    boolean paused;
    private final String[] actions={"异步任务（1.5 秒）","延时回调（3 秒）","循环定时器（1 秒）","取消全部任务与定时器","提交 20 个延时器（队列边界）","任务抛异常（错误回调）"};
    ProbeSession(AppContext ctx) { this.ctx=ctx;players=ctx.players();jobs=ctx.jobs();add("会话开始；后台工作在线程池，结果在主线程"); }
    private void add(String text) {
        log.add(0,text);while(log.size()>5)log.remove(log.size()-1);
    }
    private String thread() { return Looper.myLooper()==Looper.getMainLooper()?"主线程":"错误：非主线程"; }
    boolean input(InputEvent e) {
        if(paused)return true;
        last=e.source+" #"+e.deviceId+" / P"+e.player+" / "+e.action+" "+(e.phase==InputEvent.DOWN?"↓":"↑");
        if(e.phase!=InputEvent.DOWN||e.repeat>0)return true;
        if(armed!=0) {
            if("confirm".equals(e.action)) {
                boolean ok=players.bind(armed,e.deviceId);
                add(ok?"已绑定 P"+armed+" ← #"+e.deviceId:"绑定失败：玩家位已占用或设备不可用");armed=0;
            } else if("menu".equals(e.action)){armed=0;add("已取消绑定");}
            return true;
        }
        if("move.left".equals(e.action)){tab=(tab+2)%3;return true;}
        if("move.right".equals(e.action)){tab=(tab+1)%3;return true;}
        if("move.up".equals(e.action)){if(tab==0)slot=(slot+3)%4;else if(tab==2)taskAction=(taskAction+actions.length-1)%actions.length;return true;}
        if("move.down".equals(e.action)){if(tab==0)slot=(slot+1)%4;else if(tab==2)taskAction=(taskAction+1)%actions.length;return true;}
        if("menu".equals(e.action)&&tab==0){players.unbind(slot+1);add("已解绑 P"+(slot+1));return true;}
        if("confirm".equals(e.action)) {
            if(tab==0){armed=slot+1;add("请用目标设备按确认加入 P"+armed+"；菜单取消");}
            else if(tab==1){device=ctx.deviceInfo();add("设备快照已刷新");}
            else activate();
            return true;
        }
        return false;
    }
    private void activate() {
        switch(taskAction) {
            case 0:
                add("异步任务开始；仍可切换页面");
                tasks.add(jobs.run(()->{Thread.sleep(1500);return Thread.currentThread().getName();},
                        (name,error)->add(error==null?"工作线程 "+name+" → "+thread():error)));break;
            case 1:
                add("等待 3 秒延时回调");tasks.add(jobs.after(3000,(count,error)->add(error==null?"延时完成 / "+thread():error)));break;
            case 2:
                if(ticker!=null){ticker.cancel();ticker=null;add("循环定时器已取消");}
                else {ticker=jobs.repeat(1000,1000,(count,error)->{ticks=count;add(error==null?"定时第 "+count+" 次 / "+thread():error);});add("循环定时器启动");}break;
            case 3: cancel();add("已取消全部；等待确认不再出现旧回调");break;
            case 4:
                add("提交 20 个延时器；上限与其他任务共享 16 个");
                for(int i=0;i<20;i++)tasks.add(jobs.after(5000,(count,error)->add(error==null?"边界定时器已交付":error)));
                break;
            case 5:
                tasks.add(jobs.run(()->{throw new IllegalStateException("PROBE_FAILURE");},
                        (value,error)->add("任务错误回调："+error+" / "+thread())));break;
            default: break;
        }
    }
    void releaseInputs() { last="输入已复位（暂停、设备或绑定变化）"; }
    private void cancel() { for(AppTask task:tasks)task.cancel();tasks.clear();if(ticker!=null)ticker.cancel();ticker=null; }
    void close() { cancel(); }
    private void text(Canvas c,String value,float x,float y,int size,int color) {p.setColor(color);p.setTextSize(size);c.drawText(value,x,y,p);}
    void draw(Canvas c,long now) {
        if(device==null||now-refreshed>=1000){device=ctx.deviceInfo();refreshed=now;}
        c.drawColor(0xff101722);
        text(c,"平台能力验收  0.1.0",48,54,30,0xffeef3ff);
        String[] tabs={"玩家与设备绑定","屏幕与性能信息","后台任务与定时器"};
        for(int i=0;i<3;i++){
            p.setColor(i==tab?0xff315d9d:0xff1a283c);c.drawRoundRect(48+i*398,80,428+i*398,135,12,12,p);
            text(c,tabs[i],68+i*398,116,25,0xffeef3ff);
        }
        if(tab==0) {
            AppController[] controllers=players.controllers();
            for(int i=0;i<4;i++) {
                String bound="未绑定";
                for(AppController d:controllers)if(d.player==i+1)bound=d.name+" #"+d.deviceId;
                text(c,(slot==i?"› ":"  ")+"P"+(i+1)+"   "+bound,54,184+i*45,25,slot==i?0xff84c6ff:0xffeef3ff);
            }
            text(c,armed==0?"上下选玩家 · 确认开始绑定 · 目标设备确认加入 · 菜单解绑":"等待目标设备确认 → P"+armed+"（菜单取消）",54,383,22,0xffffce85);
            String names="在线 "+controllers.length+" 个：";
            for(int i=0;i<Math.min(controllers.length,5);i++)names+=controllers[i].source+" #"+controllers[i].deviceId+"  ";
            text(c,names,54,425,20,0xffaebed4);
            text(c,"绑定仅本次运行有效；一个设备对应一个玩家位；拔出即释放",54,464,22,0xffaebed4);
        } else if(tab==1&&device!=null) {
            text(c,"屏幕像素   "+device.screenWidth+" × "+device.screenHeight+"     设计坐标   1280 × 720",54,190,27,0xffeef3ff);
            text(c,"刷新率   "+device.refreshRateHz+" Hz     密度   "+device.density,54,240,27,0xffeef3ff);
            text(c,"CPU 可用核心   "+device.cpuCores+"     应用内存等级   "+device.memoryClassMb+" MiB",54,290,27,0xffeef3ff);
            text(c,"总内存   "+device.totalMemoryBytes/1048576+" MiB     当前可用   "+device.availableMemoryBytes/1048576+" MiB",54,340,27,0xffeef3ff);
            text(c,"低内存设备   "+device.lowRam+"     可用控制器   "+device.controllers().length,54,390,27,0xffeef3ff);
            text(c,"信息每秒刷新；资源信息用于适配，不代表游戏帧率或性能跑分",54,452,22,0xffaebed4);
        } else if(tab==2) {
            for(int i=0;i<actions.length;i++)text(c,(i==taskAction?"› ":"  ")+actions[i],54,182+i*46,25,i==taskAction?0xff84c6ff:0xffeef3ff);
            text(c,"暂停仍可交付；退出 / 重开自动清理；当前定时计数："+ticks,54,472,22,0xffaebed4);
        }
        text(c,last.length()>87?last.substring(0,87):last,54,518,20,0xff84c6ff);
        for(int i=0;i<log.size();i++)text(c,log.get(i),54,550+i*25,19,0xffc6d0df);
        text(c,"← → 切页    ↑ ↓ 选择    OK 执行    返回：宿主暂停菜单",54,706,20,0xffaebed4);
    }
}
