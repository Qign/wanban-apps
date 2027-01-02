package tv.wanban.apps.doudizhu;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Path;
import android.graphics.Typeface;

/** Bright warm ivory cards. Geometry is shared with hit tests; no pause button in the game. */
final class TableRenderer {
    static final float HAND_Y=524,SELECTED_LIFT=36,FOCUS_LIFT=12,BUTTON_Y=408;
    static final int TABLE=0xFF23433C,PANEL=0xFF1B352F,CARD=0xFFF2EBDD,INK=0xFF202B29,RED=0xFF7D2634,
            GOLD=0xFFE0B86E,TEXT=0xFFD7D6C8,MUTED=0xFFA2B2A5,EDGE=0xFF537064,
            FOCUS=0xFFFFE5A8,SELECTED=0xFFE5D19C;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private final RectF rect=new RectF();
    private final Path suitPath=new Path();
    private final Path markerPath=new Path();
    private final Typeface rankTypeface=Typeface.create("sans-serif-condensed",Typeface.BOLD);
    static float handStep(int n){return n<=1?0:Math.min(66,1102f/(n-1));}
    static float handStart(int n){return (1280-82-handStep(n)*(n-1))/2;}
    static boolean handFocused(DouDizhuApp a,int i){return !a.inButtons&&a.cardFocus==i&&a.humanTurn()&&a.game.phase==Game.PLAYING;}
    static float handTop(DouDizhuApp a,int i){return handTop(a,i,a.selection);}
    static float handTop(DouDizhuApp a,int i,long selectedMask){return HAND_Y-((selectedMask&(1L<<a.cards[i]))!=0?SELECTED_LIFT:handFocused(a,i)?FOCUS_LIFT:0);}
    static float buttonX(int n){return (1280-n*144-(n-1)*16)/2f;}
    static int buttonHit(float x,float y,int n){if(y<BUTTON_Y||y>BUTTON_Y+52)return -1;for(int i=0;i<n;i++){float left=buttonX(n)+i*160;if(x>=left&&x<=left+144)return i;}return -1;}
    static int homeHit(float x,float y,int n){if(x<440||x>840)return -1;for(int i=0;i<n;i++)if(y>=360+i*82&&y<=422+i*82)return i;return -1;}
    private void text(Canvas c,String s,float x,float y,float size,int color){paint.setColor(color);paint.setTextSize(size);paint.setTextAlign(Paint.Align.LEFT);c.drawText(s,x,y,paint);}
    private void center(Canvas c,String s,float x,float y,float size,int color){paint.setColor(color);paint.setTextSize(size);paint.setTextAlign(Paint.Align.CENTER);c.drawText(s,x,y,paint);paint.setTextAlign(Paint.Align.LEFT);}
    private void box(Canvas c,float x,float y,float w,float h,int color,float radius){paint.setColor(color);paint.setStyle(Paint.Style.FILL);rect.set(x,y,x+w,y+h);c.drawRoundRect(rect,radius,radius,paint);}
    private void border(Canvas c,float x,float y,float w,float h,int color,float radius,float width){paint.setColor(color);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(width);rect.set(x,y,x+w,y+h);c.drawRoundRect(rect,radius,radius,paint);paint.setStyle(Paint.Style.FILL);}
    void draw(Canvas c,DouDizhuApp a){
        c.drawColor(TABLE);border(c,24,18,1232,684,EDGE,26,2);
        if(a.game==null){home(c,a);return;}
        text(c,"斗地主",48,61,34,TEXT);text(c,"经典对局 / 标准",49,91,19,MUTED);
        paint.setTextAlign(Paint.Align.RIGHT);paint.setColor(TEXT);paint.setTextSize(20);c.drawText(a.scoreText,1232,56,paint);paint.setTextAlign(Paint.Align.LEFT);
        for(int i=0;i<3;i++){if(a.game.phase==Game.BIDDING)cardBack(c,565+i*53,27,45,62);else card(c,a.bottomCards[i],565+i*53,27,45,62,false,false);}
        center(c,a.game.phase==Game.BIDDING?"地主底牌":"公开底牌",640,111,17,MUTED);
        opponent(c,a,2,48,155);opponent(c,a,1,1096,155);
        showPlayed(c,a,2,190,218);showPlayed(c,a,1,770,218);
        if(a.shownSize[0]>0)showPlayed(c,a,0,470,296);
        else if(a.game.passed[0])center(c,"不出",640,355,28,MUTED);
        center(c,a.status,640,155,27,a.game.seat==0?GOLD:TEXT);
        if(a.game.phase==Game.PLAYING)center(c,a.trickText,640,190,20,MUTED);
        if(a.game.phase==Game.BIDDING){
            center(c,"按牌力叫分，最高叫分者成为地主",640,305,23,MUTED);
            center(c,a.game.highBid==0?"当前尚未有人叫分":a.game.highBid==1?"当前最高 1 分":"当前最高 2 分",640,347,25,TEXT);
        }
        if(a.game.phase==Game.PLAYING)center(c,a.selectionText,640,390,21,MUTED);
        if(a.game.phase!=Game.FINISHED){
            int n=a.buttonCount();for(int i=0;i<n;i++)button(c,a.buttonLabel(i),buttonX(n)+i*160,BUTTON_Y,144,52,a.inButtons&&a.buttonFocus==i,a.buttonEnabled(i));
        }
        float start=handStart(a.cardCount),step=handStep(a.cardCount);
        for(int i=0;i<a.cardCount;i++){boolean selected=(a.selection&(1L<<a.cards[i]))!=0;
            card(c,a.cards[i],start+i*step,handTop(a,i),82,122,handFocused(a,i),selected);}
        if(a.cardCount>0&&handFocused(a,a.cardFocus)){
            float x=start+a.cardFocus*step+22,y=handTop(a,a.cardFocus);
            box(c,x-15,y-27,30,24,PANEL,7);
            markerPath.reset();markerPath.moveTo(x-10,y-21);markerPath.lineTo(x+10,y-21);
            markerPath.lineTo(x,y-7);markerPath.close();paint.setColor(FOCUS);c.drawPath(markerPath,paint);
        }
        text(c,"你",48,672,22,TEXT);text(c,a.roles[0],98,672,21,GOLD);text(c,a.countText[0],170,672,20,MUTED);
        text(c,"触屏点选 / 滑选",950,672,20,MUTED);
        center(c,a.footer,640,698,18,MUTED);
        if(a.game.phase==Game.FINISHED)result(c,a);
        if(a.taskFailed){box(c,295,169,690,58,PANEL,12);center(c,a.status,640,207,23,GOLD);}
    }
    private void home(Canvas c,DouDizhuApp a){
        center(c,"斗地主",640,182,78,TEXT);center(c,"一桌好牌，慢慢琢磨",640,236,27,GOLD);
        center(c,a.status,640,294,24,MUTED);
        if(a.confirmNew)center(c,"还有未完成的对局，开始新局将放弃当前进度",640,332,22,TEXT);
        for(int i=0;i<a.homeCount;i++)button(c,a.homeButtons[i],440,360+i*82,400,62,a.homeFocus==i,a.hasTasks);
        center(c,a.scoreText,640,580,23,TEXT);
        center(c,"方向键选择 · OK 确认 · 支持触屏操作",640,640,23,MUTED);
    }
    private void opponent(Canvas c,DouDizhuApp a,int seat,float x,float y){
        box(c,x,y,136,113,PANEL,16);border(c,x,y,136,113,a.game.seat==seat&&a.game.phase!=Game.FINISHED?GOLD:EDGE,16,2);
        center(c,seat==1?"右侧牌友":"左侧牌友",x+68,y+30,22,TEXT);
        center(c,a.roles[seat],x+68,y+63,24,a.game.landlord==seat?GOLD:MUTED);
        center(c,a.game.phase==Game.BIDDING?a.bidText[seat]:a.countText[seat],x+68,y+94,22,TEXT);
    }
    private void showPlayed(Canvas c,DouDizhuApp a,int seat,float x,float y){
        int n=a.shownSize[seat];if(n==0){if(a.game.passed[seat])center(c,"不出",x+140,y+40,25,MUTED);return;}
        float step=Math.min(38,260f/Math.max(1,n-1));float total=45+(n-1)*step;
        float left=x+(305-total)/2;for(int i=0;i<n;i++)card(c,a.shown[seat][i],left+i*step,y,45,67,false,false);
    }
    private void button(Canvas c,String label,float x,float y,float w,float h,boolean focus,boolean enabled){
        box(c,x,y,w,h,focus&&enabled?0xFF476B55:PANEL,12);
        border(c,x,y,w,h,focus?GOLD:EDGE,12,focus?3:1);center(c,label,x+w/2,y+h/2+9,25,enabled?TEXT:0xFF718579);
    }
    private void cardBack(Canvas c,float x,float y,float w,float h){box(c,x,y,w,h,0xFF426258,6);border(c,x+5,y+5,w-10,h-10,0xFF6D8C78,4,1);}
    private void card(Canvas c,int id,float x,float y,float w,float h,boolean focus,boolean selected){
        box(c,x+2,y+3,w,h,0xFF172E29,7);box(c,x,y,w,h,selected?SELECTED:CARD,7);border(c,x,y,w,h,focus?FOCUS:0xFF777C70,7,focus?5:1);
        int rank=Rules.rank(id);boolean red=id>=52?id==53:id%4==1||id%4==3;int ink=red?RED:INK;
        float font=w>=80?44:26;
        paint.setTypeface(rankTypeface);
        if(rank>=13){text(c,rank==14?"大":"小",x+7,y+font+3,font,ink);text(c,"王",x+7,y+font*2+3,font,ink);}
        else{text(c,Rules.RANK[rank],x+7,y+font+4,font,ink);suit(c,id%4,x+8,y+font+14,w>=80?27:17,ink);}
        paint.setTypeface(null);
        if(selected){
            box(c,x+7,y+h-25,23,19,0xFF315444,4);
            markerPath.reset();markerPath.moveTo(x+12,y+h-16);markerPath.lineTo(x+17,y+h-11);markerPath.lineTo(x+25,y+h-21);
            paint.setColor(0xFFFFF4D8);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(3);c.drawPath(markerPath,paint);paint.setStyle(Paint.Style.FILL);
        }
    }
    /** Native vector suits also work on boxes whose default font lacks suit glyphs. */
    private void suit(Canvas c,int kind,float x,float y,float s,int color){
        paint.setColor(color);paint.setStyle(Paint.Style.FILL);float mid=x+s/2;
        suitPath.reset();
        if(kind==3){suitPath.moveTo(mid,y);suitPath.lineTo(x+s,y+s/2);suitPath.lineTo(mid,y+s);suitPath.lineTo(x,y+s/2);suitPath.close();}
        else if(kind==1){
            suitPath.moveTo(mid,y+s*.22f);
            suitPath.cubicTo(x+s*.1f,y-s*.22f,x-s*.2f,y+s*.3f,x+s*.1f,y+s*.56f);
            suitPath.cubicTo(x+s*.22f,y+s*.72f,mid,y+s*.92f,mid,y+s);
            suitPath.cubicTo(mid,y+s*.92f,x+s*.78f,y+s*.72f,x+s*.9f,y+s*.56f);
            suitPath.cubicTo(x+s*1.2f,y+s*.3f,x+s*.9f,y-s*.22f,mid,y+s*.22f);suitPath.close();
        }else if(kind==0){
            suitPath.moveTo(mid,y);suitPath.cubicTo(x+s*.38f,y+s*.23f,x-s*.12f,y+s*.43f,x+s*.05f,y+s*.69f);
            suitPath.cubicTo(x+s*.18f,y+s*.91f,x+s*.43f,y+s*.75f,mid,y+s*.6f);
            suitPath.cubicTo(x+s*.57f,y+s*.75f,x+s*.82f,y+s*.91f,x+s*.95f,y+s*.69f);
            suitPath.cubicTo(x+s*1.12f,y+s*.43f,x+s*.62f,y+s*.23f,mid,y);suitPath.close();
        }else{
            c.drawCircle(mid,y+s*.25f,s*.24f,paint);c.drawCircle(x+s*.24f,y+s*.58f,s*.24f,paint);c.drawCircle(x+s*.76f,y+s*.58f,s*.24f,paint);
        }
        if(kind!=2)c.drawPath(suitPath,paint);
        if(kind==0||kind==2){suitPath.reset();suitPath.moveTo(mid,y+s*.52f);suitPath.lineTo(x+s*.25f,y+s);suitPath.lineTo(x+s*.75f,y+s);suitPath.close();c.drawPath(suitPath,paint);}
    }
    private void result(Canvas c,DouDizhuApp a){
        box(c,290,178,700,323,0xFF162F28,24);border(c,290,178,700,323,GOLD,24,2);
        center(c,a.resultTitle,640,254,46,TEXT);center(c,a.resultDetail,640,306,23,GOLD);center(c,a.scoreText,640,350,23,MUTED);
        button(c,"再来一局",buttonX(1),BUTTON_Y,144,52,true,true);
    }
}
