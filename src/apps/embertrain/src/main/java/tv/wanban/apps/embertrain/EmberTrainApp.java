package tv.wanban.apps.embertrain;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.GameApp;
import tv.wanban.sdk.InputEvent;

/** Production renderer and input adapter; all journey rules live in EmberJourney. */
public final class EmberTrainApp implements GameApp {
    public static final String SAVE_KEY="journey.three-stops.v1";
    private static final int BG=0xFF0E151A, PANEL=0xFF192229, CARD=0xFF222D34, TEXT=0xFFF3EBDC, MUTED=0xFFB3BBB9;
    private static final int AMBER=0xFFF2B46F, GREEN=0xFF9CC8B0, DIM=0xFF78858B, RED=0xFFF0A09A;
    private final AppContext ctx;
    public final EmberJourney game=new EmberJourney();
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint font=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect=new RectF();
    private final String[] names=new String[6], details=new String[6], lines=new String[6], resourceValues=new String[4];
    private final boolean[] enabled=new boolean[6];
    private static final String[] RESOURCES={"煤","口粮","零件","同行"};
    private String heading="",topNote="",leftNote="",stats="",actionNote="",footer="",notice="",sceneNote="",lastSaved;
    private int mode=1, homeFocus, previousMode=-1, previousRevision=-1, rowCount, lineCount, rowStart, rowStep, rowHeight;
    private int pending, pendingRow=-1, pendingRevision, pendingMode, pointerRow=-1, pointerRevision, pointerMode;
    private float pointerX,pointerY;
    private boolean confirmHeld,upHeld,downHeld,pointerCancelled,paused,hasSave,oldSave;

    public EmberTrainApp(AppContext context){ctx=context;}
    @Override public void start(long now){
        releaseInputs();paused=false;mode=1;homeFocus=0;
        String saved=ctx.saveGet(SAVE_KEY);hasSave=game.restore(saved);lastSaved=hasSave?saved:null;
        oldSave=ctx.saveGet("journey")!=null;
        notice=saved!=null&&!hasSave?"旅程存档无法读取。开始新旅程前，原数据会保留。":oldSave?"旧版站台存档仍保留；三站旅程使用独立进度。":"三站短途 · 每站两次行动 · 到站自动保存";
        previousMode=-1;sync();
    }
    private int count(){return mode==1?3:mode==2?2:mode==3?1:game.count();}
    private boolean rowEnabled(int row){return row>=0&&row<count()&&(mode==1?row!=0||hasSave:mode!=0||game.enabled(row));}
    private int selected(){return mode==0?game.focus:homeFocus;}
    private void apply(){
        int command=pending,row=pendingRow;pending=0;pendingRow=-1;
        if(command==0)return;
        if(command==1||command==-1){if(mode==0)game.move(command);else homeFocus=(homeFocus+command+count())%count();return;}
        if(command==3){if(mode==0)game.cancel();else {homeFocus=mode==2?1:2;mode=1;}persist();return;}
        if(command==4&&(pendingRevision!=game.revision||pendingMode!=mode))return;
        if(command==4){if(mode==0)game.focus=row;else homeFocus=row;}
        else row=selected();
        if(!rowEnabled(row))return;
        int wasPhase=game.phase;
        if(mode==1){
            if(row==0)mode=0;
            else if(row==1){if(hasSave){mode=2;homeFocus=1;}else {game.reset();mode=0;}}
            else {mode=3;homeFocus=0;}
        }else if(mode==2){if(row==0){game.reset();mode=0;}else {mode=1;homeFocus=1;}}
        else if(mode==3){mode=1;homeFocus=2;}
        else game.activate(row);
        if(mode==0){persist();if(wasPhase!=EmberJourney.END&&game.phase==EmberJourney.END)ctx.submitScore(game.score());}
    }
    private void persist(){
        if(mode!=0)return;String value=game.save();
        if(!value.equals(lastSaved)){ctx.savePut(SAVE_KEY,value);lastSaved=value;hasSave=true;}
    }
    private void sync(){
        previousMode=mode;previousRevision=game.revision;rowCount=count();
        resourceValues[0]=Integer.toString(game.coal);resourceValues[1]=Integer.toString(game.food);resourceValues[2]=Integer.toString(game.parts);resourceValues[3]=game.crewCount()+" / 3";
        stats="线索 "+game.clues+"    信任 "+(game.trust>0?"+":"")+game.trust;
        topNote=mode==0?"第 "+(game.station+1)+" 站 / 3 · "+EmberJourney.STATIONS[game.station]:"永夜里的三站短途";
        sceneNote=mode==0?"第 "+(game.station+1)+" 站":"余烬号";
        leftNote=mode==0?(game.station==0?"本站目标：让列车启动":game.station==1?"本站目标：找到穿过货站的路":"本站目标：弄清信号，决定去向"):"一趟列车，几位陌生的同行者。";
        actionNote=mode==0?(game.phase==EmberJourney.END?"旅程得分  "+game.score():"剩余行动  "+game.actions+" / 2"):"两次行动，一个新的远方。";
        footer=mode==0?"↑ ↓ 选择     OK 确认     返回逐级关闭；本站返回可暂停":"↑ ↓ 选择     OK 确认     支持直接点按";
        String body;
        if(mode==1){
            heading="带着火种，向下一站出发";body="每到一站，做两件重要的事。搜集补给、救人，或追查灯塔的消息。\n人物会记得你的选择，出发前会列清账单。\n"+notice;
            names[0]=hasSave?game.ending!=0?"回看上次旅程的结局":"继续上次旅程":"还没有三站旅程进度";details[0]=hasSave?topOfSave():"选择下方开始新的旅程";
            names[1]="开始新的三站旅程";details[1]="无名站台 → 塌方货站 → 灯塔岔口";names[2]="先看看怎么玩";details[2]="不用反复添柴，先看代价，再做决定";
        }else if(mode==2){
            heading="重新点火，开始另一趟旅程？";body="新的三站旅程会替换当前三站进度。\n旧版站台存档独立保留，不受影响。";
            names[0]="确认重新开始";details[0]="从无名站台出发，重置本次三站进度";names[1]="返回，保留当前旅程";details[1]="上次进度不会改变";
        }else if(mode==3){
            heading="每一站，做两件重要的事";body="上下选择，OK 打开选项；看清代价后，再按 OK 执行。\n每站最多两次主要行动，也能提前出发。读故事和查看资料不消耗。\n人物自动使用能力；出发时统一扣煤与口粮，应急补给整局限一次。\n随时退出，下次从最近一次决定继续。返回可关闭选项或打开暂停。";
            names[0]="明白了，返回标题";details[0]="开始一趟不必反复添柴的旅程";
        }else {heading=game.title();body=game.story();for(int i=0;i<rowCount;i++){names[i]=game.rowTitle(i);details[i]=game.rowDetail(i);}}
        for(int i=0;i<rowCount;i++)enabled[i]=rowEnabled(i);
        wrap(body);
        if(rowCount>=5){rowStart=324;rowStep=54;rowHeight=49;}
        else if(rowCount==1){rowStart=564;rowStep=72;rowHeight=68;}
        else {rowStart=370;rowStep=70;rowHeight=62;}
    }
    private String topOfSave(){return "第 "+(game.station+1)+" 站 · "+EmberJourney.STATIONS[game.station]+" · 保留已展示的选项与结果";}
    private void wrap(String text){
        lineCount=0;font.setTextSize(21);int begin=0;
        for(int i=0;i<=text.length();i++){
            if(i==text.length()||text.charAt(i)=='\n'||font.measureText(text,begin,i+1)>738){
                if(lineCount>=lines.length)break;
                lines[lineCount++]=text.substring(begin,i);begin=i+(i<text.length()&&text.charAt(i)=='\n'?1:0);
            }
        }
    }
    @Override public void draw(Canvas canvas,long now){
        if(!paused)apply();
        if(previousMode!=mode||previousRevision!=game.revision)sync();
        canvas.drawColor(BG);
        text(canvas,"余烬列车",48,65,34,TEXT);text(canvas,topNote,270,62,20,MUTED);text(canvas,"三站旅程 · 0.1.4",995,62,18,AMBER);
        for(int i=0;i<3;i++){int x=62+i*398;box(canvas,x,95,x+370,126,7,mode==0&&i<=game.station?0xFF34443F:PANEL);text(canvas,EmberJourney.STATIONS[i],x+14,117,18,mode==0&&i==game.station?AMBER:MUTED);}
        box(canvas,48,150,390,659,16,PANEL);scene(canvas);
        for(int i=0;i<4;i++){int x=62+(i%2)*160,y=362+(i/2)*75;box(canvas,x,y,x+152,y+65,9,CARD);text(canvas,RESOURCES[i],x+12,y+22,18,MUTED);text(canvas,resourceValues[i],x+12,y+53,28,TEXT);}
        text(canvas,stats,66,534,19,AMBER);text(canvas,leftNote,66,568,19,TEXT);text(canvas,actionNote,66,611,24,AMBER);text(canvas,"炉火自动维持 · 出发统一结算",66,639,17,MUTED);
        box(canvas,414,150,1232,659,16,PANEL);text(canvas,heading,438,193,28,TEXT);
        for(int i=0;i<lineCount;i++)text(canvas,lines[i],438,230+i*25,21,MUTED);
        for(int i=0;i<rowCount;i++){int y=rowStart+i*rowStep;boolean focused=i==selected();
            box(canvas,434,y,1212,y+rowHeight,9,focused?0xFF4B3B2C:CARD);
            if(focused)box(canvas,434,y+8,438,y+rowHeight-8,2,AMBER);
            text(canvas,names[i],451,y+(rowHeight<55?21:26),22,enabled[i]?TEXT:DIM);
            text(canvas,details[i],451,y+(rowHeight<55?42:51),18,enabled[i]?MUTED:DIM);
        }
        text(canvas,footer,48,698,18,MUTED);
    }
    /** Original vector scene, independent of the host and historical design source. */
    private void scene(Canvas c){
        int sky=game.station==0?0xFF25323A:game.station==1?0xFF2A3234:0xFF303B40;box(c,62,164,376,341,11,sky);
        for(int i=0;i<10;i++){int x=78+(i*43)%280,y=182+(i*29)%100;box(c,x,y,x+2,y+3,1,0xFF8A9B9E);}
        if(game.station==2){box(c,304,184,322,281,2,0xFF778382);box(c,296,183,330,194,2,AMBER);box(c,298,176,328,182,1,0xFFE5C898);}
        if(game.station==1){box(c,280,269,310,296,3,0xFF566365);box(c,311,259,348,297,4,0xFF5D6664);}
        box(c,76,298,362,301,1,0xFF879591);box(c,76,308,362,311,1,0xFF536562);
        for(int i=0;i<12;i++)box(c,82+i*24,298,86+i*24,314,1,0xFF536562);
        box(c,92,250,194,289,4,0xFF485653);box(c,99,228,143,271,4,0xFF63736C);box(c,105,235,135,256,3,AMBER);
        box(c,167,230,181,259,2,0xFF687871);box(c,199,242,277,288,4,0xFF465C57);
        for(int i=0;i<3;i++)box(c,206+i*23,249,222+i*23,266,2,AMBER);
        paint.setColor(0xFF18252A);c.drawCircle(112,289,10,paint);c.drawCircle(169,289,10,paint);c.drawCircle(215,289,10,paint);c.drawCircle(260,289,10,paint);
        text(c,sceneNote,78,190,18,AMBER);
    }
    private void text(Canvas c,String value,float x,float y,float size,int color){font.setColor(color);font.setTextSize(size);c.drawText(value,x,y,font);}
    private void box(Canvas c,float l,float t,float r,float b,float radius,int color){paint.setColor(color);rect.set(l,t,r,b);c.drawRoundRect(rect,radius,radius,paint);}
    private int hit(float x,float y){
        if(x<434||x>1212)return -1;int i=(int)((y-rowStart)/rowStep);
        return y>=rowStart&&i>=0&&i<rowCount&&y<=rowStart+i*rowStep+rowHeight?i:-1;
    }
    @Override public boolean onInput(InputEvent event){
        if(event==null)return false;
        if(event.action.startsWith("pointer.")){
            if(paused||Float.isNaN(event.x)||Float.isInfinite(event.x)||Float.isNaN(event.y)||Float.isInfinite(event.y)){pointerRow=-1;return false;}
            if(event.action.equals("pointer.cancel")){pointerRow=-1;return true;}
            if(event.action.equals("pointer.down")){
                pointerRow=hit(event.x,event.y);pointerX=event.x;pointerY=event.y;pointerRevision=game.revision;pointerMode=mode;pointerCancelled=false;return pointerRow>=0;
            }
            if(event.action.equals("pointer.move")){if(Math.abs(event.x-pointerX)>12||Math.abs(event.y-pointerY)>12)pointerCancelled=true;return pointerRow>=0;}
            if(event.action.equals("pointer.up")){
                int row=pointerRow;pointerRow=-1;
                if(row>=0&&!pointerCancelled&&hit(event.x,event.y)==row&&Math.abs(event.x-pointerX)<=12&&Math.abs(event.y-pointerY)<=12&&pointerRevision==game.revision&&pointerMode==mode&&pending==0){
                    pending=4;pendingRow=row;pendingRevision=game.revision;pendingMode=mode;
                }return row>=0;
            }return false;
        }
        if(event.phase==InputEvent.DOWN){if(event.repeat>0)return true;return onKeyDown(event.action,event.timeMs);}
        return event.phase==InputEvent.UP&&onKeyUp(event.action,event.timeMs);
    }
    @Override public boolean onKeyDown(String action,long now){
        if(paused)return false;pointerRow=-1;
        if(action.equals("confirm")){if(!confirmHeld&&pending==0)pending=2;confirmHeld=true;return true;}
        if(action.equals("move.up")){if(!upHeld&&pending==0)pending=-1;upHeld=true;return true;}
        if(action.equals("move.down")){if(!downHeld&&pending==0)pending=1;downHeld=true;return true;}
        if(action.equals("cancel")){if(mode==0&&!game.canCancel())return false;if(mode==1)return false;if(pending==0)pending=3;return true;}
        return false;
    }
    @Override public boolean onKeyUp(String action,long now){
        if(action.equals("confirm")){confirmHeld=false;return true;}if(action.equals("move.up")){upHeld=false;return true;}if(action.equals("move.down")){downHeld=false;return true;}return false;
    }
    @Override public void releaseInputs(){pending=0;pendingRow=-1;pointerRow=-1;confirmHeld=upHeld=downHeld=false;pointerCancelled=true;}
    @Override public void pause(long now){releaseInputs();persist();paused=true;}
    @Override public void resume(long now){releaseInputs();paused=false;}
    @Override public void stop(){releaseInputs();persist();paused=true;}
}
