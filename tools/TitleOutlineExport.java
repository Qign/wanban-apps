import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.geom.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Convert only the four approved title glyphs, without bundling a font. */
class TitleOutlineExport {
  record Segment(int op,float[] values){}
  public static void main(String[] args)throws Exception{
    Font font=Font.createFont(Font.TRUETYPE_FONT,new File(args[0])).deriveFont(152f);
    ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);
    out.writeInt(0x47535631);out.writeInt(2);
    int row=0;
    for(String text:new String[]{"\u5173\u5c71","\u4e89\u96c4"}){
      var iterator=font.createGlyphVector(new FontRenderContext(null,true,true),text).getOutline().getPathIterator(null);
      List<Segment> segments=new ArrayList<>();float[] v=new float[6];float x=0,y=0,sx=0,sy=0;
      while(!iterator.isDone()){
        int type=iterator.currentSegment(v);
        if(type==PathIterator.SEG_MOVETO){segments.add(new Segment(0,new float[]{v[0],v[1]}));sx=x=v[0];sy=y=v[1];}
        else if(type==PathIterator.SEG_LINETO){segments.add(new Segment(1,new float[]{v[0],v[1]}));x=v[0];y=v[1];}
        else if(type==PathIterator.SEG_QUADTO){segments.add(new Segment(2,new float[]{x+2*(v[0]-x)/3,y+2*(v[1]-y)/3,v[2]+2*(v[0]-v[2])/3,v[3]+2*(v[1]-v[3])/3,v[2],v[3]}));x=v[2];y=v[3];}
        else if(type==PathIterator.SEG_CUBICTO){segments.add(new Segment(2,v.clone()));x=v[4];y=v[5];}
        else if(type==PathIterator.SEG_CLOSE){segments.add(new Segment(1,new float[]{sx,sy}));x=sx;y=sy;}
        iterator.next();
      }
      out.writeByte(2);for(float n:new float[]{0,0,1,0,0,1,65,330+205*row++})out.writeFloat(n);
      out.writeByte(0);out.writeFloat(1);out.writeInt(0xFFF4EDD8);out.writeShort(segments.size());
      for(Segment s:segments){out.writeByte(s.op());for(float n:s.values())out.writeFloat(n);}
    }
    Path dest=Path.of(args[1]);byte[] raw=bytes.toByteArray();ByteArrayOutputStream compressed=new ByteArrayOutputStream();
    try(GZIPOutputStream zip=new GZIPOutputStream(compressed)){zip.write(raw);}
    byte[] data=compressed.toByteArray();
    if(Files.exists(dest)&&!Arrays.equals(Files.readAllBytes(dest),data))throw new IOException("Different existing title; choose a new version");
    Files.write(dest,data);System.out.println("Title outlines: "+data.length+" bytes");
  }
}
