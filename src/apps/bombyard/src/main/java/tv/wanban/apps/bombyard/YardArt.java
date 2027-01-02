package tv.wanban.apps.bombyard;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import java.io.IOException;
import java.io.InputStream;
import tv.wanban.sdk.AppContext;

/** FigCraft originals exported at 2x; terrain is cached and rebuilt only on tile changes. */
final class YardArt {
    static final int BG=0xff182c29,INK=0xff243b36,CREAM=0xfff8edcf,MUTED=0xffc3ceb7,GOLD=0xffe8c98f;
    static final String[] NAMES={"floor","wall","hedge","crate","pot","p1","p2","enemy","bomb","key","gate","heart","warning","fire","rubble","range"};
    static final String[] NUM=new String[181];
    static {for(int i=0;i<NUM.length;i++)NUM[i]=Integer.toString(i);}
    final Bitmap[] sprites=new Bitmap[NAMES.length];
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    final RectF rect=new RectF();
    final Typeface regular=Typeface.create("sans-serif",Typeface.NORMAL),bold=Typeface.create("sans-serif",Typeface.BOLD);
    Bitmap terrain; Canvas ground; int revision=-1; boolean assetsOk=true;
    String status1="",status2="",objective="",timeText="00:00";
    int lastHud=-1,lastSeconds=-1;
    void load(AppContext ctx){
        assetsOk=true;for(int i=0;i<NAMES.length;i++){try(InputStream in=ctx.openAsset("sprites/"+NAMES[i]+".png")){sprites[i]=BitmapFactory.decodeStream(in);}catch(IOException ex){sprites[i]=null;}if(sprites[i]==null)assetsOk=false;}
        terrain=Bitmap.createBitmap(1064,504,Bitmap.Config.ARGB_8888);ground=new Canvas(terrain);revision=-1;lastHud=-1;lastSeconds=-1;
    }
    void stop(){for(int i=0;i<sprites.length;i++){if(sprites[i]!=null){sprites[i].recycle();sprites[i]=null;}}if(terrain!=null)terrain.recycle();terrain=null;ground=null;}
    void box(Canvas c,float x,float y,float w,float h,int color,float radius){paint.setColor(color);paint.setStyle(Paint.Style.FILL);rect.set(x,y,x+w,y+h);c.drawRoundRect(rect,radius,radius,paint);}
    void line(Canvas c,float x,float y,float x2,float y2,int color,float width){paint.setColor(color);paint.setStrokeWidth(width);c.drawLine(x,y,x2,y2,paint);}
    void text(Canvas c,String s,float x,float y,int size,int color,boolean heavy,Paint.Align align){paint.setColor(color);paint.setTextSize(size);paint.setTypeface(heavy?bold:regular);paint.setTextAlign(align);c.drawText(s,x,y,paint);}
    void sprite(Canvas c,int id,float x,float y,float size){Bitmap b=sprites[id];if(b==null){box(c,x+6,y+6,size-12,size-12,id==5?0xff378b88:id==6?0xffd57b54:0xffb59d6b,8);return;}rect.set(x,y,x+size,y+size);c.drawBitmap(b,null,rect,paint);}
    void chip(Canvas c,String s,float x,float y,float w,int color,int size){box(c,x,y,w,30,color,11);text(c,s,x+w/2,y+22,size,CREAM,true,Paint.Align.CENTER);}
    void rebuild(YardGame g){if(revision==g.revision)return;ground.drawColor(0xffd8c79f);
        for(int row=0;row<9;row++)for(int col=0;col<19;col++){int tile=g.tiles[YardGame.cell(col,row)];sprite(ground,0,col*56,row*56,56);if(tile!=YardGame.FLOOR)sprite(ground,tile,col*56,row*56,56);}
        sprite(ground,10,18*56,7*56,56);revision=g.revision;
    }
    void hud(YardGame g){int hash=g.players[0].hp+g.players[0].capacity*4+g.players[0].range*16+g.players[1].hp*80+g.players[1].capacity*320+g.players[1].range*1280+g.kills*6400+(g.key?100000:0)+g.playerCount*200000+g.totalEnemies*1000000;
        if(hash!=lastHud){lastHud=hash;status1="P1   生命 "+g.players[0].hp+"   炸弹 "+g.players[0].capacity+"   火力 "+g.players[0].range;status2="P2   生命 "+g.players[1].hp+"   炸弹 "+g.players[1].capacity;objective="小怪 "+g.kills+" / "+g.totalEnemies+(g.key?"    钥匙 已找到":"    钥匙 未找到");}
        int sec=(int)(g.clock/1000);if(sec!=lastSeconds){lastSeconds=sec;int mins=Math.min(99,sec/60),secs=sec%60;timeText=(mins<10?"0":"")+mins+":"+(secs<10?"0":"")+secs;}
    }
    void scene(Canvas c,YardGame g,boolean touch){
        rebuild(g);hud(g);c.drawColor(BG);box(c,108,16,40,4,0xffd5aa60,2);text(c,"炸弹小院",108,62,32,CREAM,true,Paint.Align.LEFT);
        text(c,YardGame.TITLES[g.level],640,62,27,CREAM,true,Paint.Align.CENTER);chip(c,g.playerCount==1?"单人闯关":"双人合作",1000,30,172,0xff2d4941,20);line(c,108,81,1172,81,0xff3b5146,1);
        text(c,status1,108,120,g.playerCount==1?21:19,0xffb9d8c5,true,Paint.Align.LEFT);text(c,objective,g.playerCount==1?750:640,120,20,CREAM,false,Paint.Align.CENTER);
        if(g.playerCount==1)text(c,timeText,1172,120,29,GOLD,true,Paint.Align.RIGHT);else text(c,status2,1172,120,20,0xfff1bf9a,true,Paint.Align.RIGHT);
        box(c,94,132,1092,528,0xff395447,20);box(c,101,139,1078,514,0xff889069,14);c.drawBitmap(terrain,108,144,paint);
        for(int n=0;n<YardGame.N;n++){float x=108+n%19*56,y=144+n/19*56;
            if(g.warnings[n]!=0&&g.fireUntil[n]<=g.clock)sprite(c,12,x,y,56);
            if(g.rubbleUntil[n]>g.clock)sprite(c,14,x,y,56);
            int item=g.drops[n];if(item!=0&&g.fireUntil[n]<=g.clock){sprite(c,item==1?9:item==4?11:15,x,y,56);if(item==2)text(c,"+1",x+28,y+36,18,0xff886331,true,Paint.Align.CENTER);}
            if(n==g.keyCell&&!g.key&&g.tiles[n]==YardGame.CRATE){box(c,x+28,y+2,26,22,0xfff2d793,7);sprite(c,9,x+27,y-1,28);}
        }
        for(int i=0;i<g.bombs.length;i++){YardGame.Bomb b=g.bombs[i];if(!b.live)continue;int x=108+b.cell%19*56,y=144+b.cell/19*56;
            if(b.due-g.clock<700&&g.clock/100%2==0)box(c,x+5,y+7,47,46,0xffffd084,20);sprite(c,8,x,y,56);int tenths=(int)Math.max(0,(b.due-g.clock+99)/100);chip(c,TIMERS[Math.min(24,tenths)],x-1,y-12,58,0xff78572b,17);}
        for(int i=0;i<g.enemies.length;i++){YardGame.Enemy en=g.enemies[i];if(!en.live)continue;float a=Math.min(1,(g.clock-en.moved)/140f),x=108+(en.fromX+(en.x-en.fromX)*a)*56,y=144+(en.fromY+(en.y-en.fromY)*a)*56;sprite(c,7,x,y,56);if(en.type==1){box(c,x+18,y+4,20,6,0xffd9b86d,3);}}
        for(int n=0;n<YardGame.N;n++)if(g.fireUntil[n]>g.clock)sprite(c,13,108+n%19*56,144+n/19*56,56);
        for(int i=0;i<g.playerCount;i++){YardGame.Player p=g.players[i];float a=Math.min(1,(g.clock-p.moved)/100f),x=108+(p.fromX+(p.x-p.fromX)*a)*56,y=144+(p.fromY+(p.y-p.fromY)*a)*56;
            if(p.hp==0){box(c,x+8,y+19,41,24,0xff866a55,12);text(c,"救",x+28,y+39,19,CREAM,true,Paint.Align.CENTER);if(p.rescueMs>0)box(c,x+2,y+51,52*p.rescueMs/1200f,5,0xffbad2aa,2);}
            else if(p.immune<=g.clock||g.clock/100%2==0)sprite(c,5+i,x,y,56);
            chip(c,i==0?"P1":"P2",x+7,y-17,42,i==0?0xff286a65:0xff934e35,17);
            if(p.stun>g.clock&&p.hp>0){text(c,"*  *",x+28,y+2,22,GOLD,true,Paint.Align.CENTER);}
        }
        if(g.key&&g.kills==g.totalEnemies){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(3);paint.setColor(GOLD);rect.set(1111,533,1171,596);c.drawRoundRect(rect,10,10,paint);paint.setStyle(Paint.Style.FILL);text(c,"集合",1084,574,18,INK,true,Paint.Align.RIGHT);}
        if(g.chainUntil>g.clock&&g.chainCount>1)chip(c,CHAINS[Math.min(12,g.chainCount)],550,416,180,0xff71452d,24);
        if(touch){String[] labels=CONTROL_LABELS;for(int i=0;i<4;i++){box(c,108+i*62,664,54,46,0xff304f45,9);text(c,labels[i],135+i*62,697,25,CREAM,true,Paint.Align.CENTER);}box(c,1000,664,172,46,0xffd5aa60,10);text(c,"放炸弹",1086,696,23,BG,true,Paint.Align.CENTER);text(c,"触控操纵 P1",640,695,20,MUTED,false,Paint.Align.CENTER);}
        else {text(c,"方向键 移动    确定 放炸弹",108,702,21,MUTED,false,Paint.Align.LEFT);String hint=g.clock<g.noticeUntil?g.notice:g.key&&g.kills==g.totalEnemies?"小怪清光了！到右下院门集合":"躲开十字火焰，点按底栏可展开触控";text(c,hint,1172,702,20,GOLD,false,Paint.Align.RIGHT);}
        if(!assetsOk)chip(c,"素材加载失败，请重进游戏",440,146,400,0xff714c36,20);
    }
    static final String[] CONTROL_LABELS={"←","→","↑","↓"};
    static final String[] TIMERS=new String[25],CHAINS=new String[13];
    static {for(int i=0;i<TIMERS.length;i++)TIMERS[i]=(i/10)+"."+(i%10)+"s";for(int i=0;i<CHAINS.length;i++)CHAINS[i]="连锁 ×"+i;}
}
