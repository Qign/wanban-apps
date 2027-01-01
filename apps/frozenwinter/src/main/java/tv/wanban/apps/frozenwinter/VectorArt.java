package tv.wanban.apps.frozenwinter;

import android.graphics.*;
import java.io.*;
import java.util.zip.GZIPInputStream;
import tv.wanban.sdk.AppContext;

/** Approved native vector commands, rendered once so idle frames only blit. */
final class VectorArt {
    private Bitmap image;
    private AppContext context;
    private boolean attempted;
    VectorArt(AppContext context){this.context=context;}
    Bitmap image(){
        if(attempted)return image;
        attempted=true;
        if(context==null)return null;
        try(InputStream asset=context.openAsset("art/guanshan-home-v1.gsv.gz");
            DataInputStream in=new DataInputStream(new GZIPInputStream(asset))){
            if(in.readInt()!=0x47535631)throw new IOException("Invalid art");
            int count=in.readInt();if(count<0||count>2000)throw new IOException("Art too large");
            Bitmap bitmap=Bitmap.createBitmap(1280,720,Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(bitmap);canvas.scale(2f/3,2f/3);
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);Path path=new Path();Matrix m=new Matrix();
            for(int i=0;i<count;i++){
                int kind=in.readUnsignedByte();float w=in.readFloat(),h=in.readFloat();
                float a=in.readFloat(),b=in.readFloat(),c=in.readFloat(),d=in.readFloat(),x=in.readFloat(),y=in.readFloat();
                m.setValues(new float[]{a,c,x,b,d,y,0,0,1});
                int type=in.readUnsignedByte();float stroke=in.readFloat();
                p.setStyle((type&1)==1?Paint.Style.STROKE:Paint.Style.FILL);p.setStrokeWidth(stroke);p.setShader(null);
                if(type>=2){
                    float x1=in.readFloat()*w,y1=in.readFloat()*h,x2=in.readFloat()*w,y2=in.readFloat()*h;
                    int stops=in.readUnsignedShort();if(stops<2||stops>16)throw new IOException("Invalid gradient");
                    float[] positions=new float[stops];int[] colors=new int[stops];
                    for(int k=0;k<stops;k++){positions[k]=in.readFloat();colors[k]=in.readInt();}
                    p.setColor(0xFFFFFFFF);p.setShader(new LinearGradient(x1,y1,x2,y2,colors,positions,Shader.TileMode.CLAMP));
                }else p.setColor(in.readInt());
                path.reset();
                if(kind==2){
                    int parts=in.readUnsignedShort();
                    for(int k=0;k<parts;k++){
                        int op=in.readUnsignedByte();
                        if(op==0)path.moveTo(in.readFloat(),in.readFloat());
                        else if(op==1)path.lineTo(in.readFloat(),in.readFloat());
                        else if(op==2)path.cubicTo(in.readFloat(),in.readFloat(),in.readFloat(),in.readFloat(),in.readFloat(),in.readFloat());
                        else throw new IOException("Invalid curve");
                    }
                }
                canvas.save();canvas.concat(m);
                if(kind==0)canvas.drawRect(0,0,w,h,p);
                else if(kind==1)canvas.drawOval(new RectF(0,0,w,h),p);
                else if(kind==2)canvas.drawPath(path,p);
                else throw new IOException("Invalid shape");
                canvas.restore();
            }
            image=bitmap;
        }catch(IOException|RuntimeException ignored){image=null;}
        context=null;return image;
    }
}
