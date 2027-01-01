#!/usr/bin/env python3
"""JDK-only rule/input regression tests and 1280x720 desktop render previews.
Usage: python tools/tests/test_frozenwinter.py [output-directory]
Android graphics adapters below are test-only and never enter the .wba.
"""
import os
from pathlib import Path
import shutil
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[2]
OUT = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else ROOT / "build/guanshan-check"
OUT.mkdir(parents=True, exist_ok=True)
PREVIEW=Path(sys.argv[2]).resolve() if len(sys.argv)>2 else Path("D:/AI/Codex/wanban/design/关山争雄/关山争雄-0.2.0-预览-v3")
PREVIEW.mkdir(parents=True,exist_ok=True)
SOURCES = {
"android/graphics/Paint.java": r"""
package android.graphics;
public final class Paint {
 public static final int ANTI_ALIAS_FLAG=1;
 public enum Style {FILL,STROKE} public enum Align {LEFT,CENTER,RIGHT}
 public Style style=Style.FILL; public Align align=Align.LEFT;
 public int color;public float width=1,size=20; public Shader shader; public Typeface face;
 public void setShader(Shader s){shader=s;}public void setTypeface(Typeface t){face=t;}
 public Paint(int flags){} public void setColor(int c){color=c;}
 public void setStrokeWidth(float w){width=w;}public void setStyle(Style s){style=s;}
 public void setTextAlign(Align a){align=a;}public void setTextSize(float s){size=s;}
}
""",
"android/graphics/RectF.java": r"""
package android.graphics;
public final class RectF {public RectF(){} public RectF(float l,float t,float r,float b){set(l,t,r,b);}public float l,t,r,b;public void set(float a,float y,float x,float z){l=a;t=y;r=x;b=z;}}
""",
"android/graphics/Bitmap.java": r"""
package android.graphics;
public class Bitmap {final java.awt.image.BufferedImage image; Bitmap(java.awt.image.BufferedImage image){this.image=image;}
 public enum Config{ARGB_8888} public static Bitmap createBitmap(int w,int h,Config c){return new Bitmap(new java.awt.image.BufferedImage(w,h,java.awt.image.BufferedImage.TYPE_INT_ARGB));}}
""",
"android/graphics/Typeface.java": r"""
package android.graphics;public class Typeface {public static final int NORMAL=0;public boolean serif;
 public static Typeface create(String name,int style){Typeface t=new Typeface();t.serif=name.equals("serif");return t;}}
""",
"android/graphics/Path.java": r"""
package android.graphics;public class Path {final java.awt.geom.Path2D.Float value=new java.awt.geom.Path2D.Float();
 public void reset(){value.reset();}public void moveTo(float x,float y){value.moveTo(x,y);}public void lineTo(float x,float y){value.lineTo(x,y);}
 public void cubicTo(float a,float b,float c,float d,float x,float y){value.curveTo(a,b,c,d,x,y);}public void close(){value.closePath();}}
""",
"android/graphics/Matrix.java": r"""
package android.graphics;public class Matrix {java.awt.geom.AffineTransform value;
 public void setValues(float[] m){value=new java.awt.geom.AffineTransform(m[0],m[3],m[1],m[4],m[2],m[5]);}}
""",
"android/graphics/Shader.java": r"""
package android.graphics;public class Shader {public enum TileMode{CLAMP}java.awt.Paint value;}
""",
"android/graphics/LinearGradient.java": r"""
package android.graphics;public class LinearGradient extends Shader {
 public LinearGradient(float x,float y,float a,float b,int c,int d,TileMode t){this(x,y,a,b,new int[]{c,d},new float[]{0,1},t);}
 public LinearGradient(float x,float y,float a,float b,int[] colors,float[] positions,TileMode t){java.awt.Color[] cs=new java.awt.Color[colors.length];for(int i=0;i<colors.length;i++)cs[i]=new java.awt.Color(colors[i],true);value=new java.awt.LinearGradientPaint(x,y,a,b,positions,cs);}}
""",
"android/graphics/Canvas.java": r"""
package android.graphics;
import java.awt.*;import java.awt.geom.*;import java.awt.image.*;import java.nio.file.*;
public final class Canvas {
 final BufferedImage image;
 final Graphics2D g; public static int overflows; final java.util.Stack<java.awt.geom.AffineTransform> transforms=new java.util.Stack<>(); final java.util.ArrayList<Shape> clips=new java.util.ArrayList<>();
 public Canvas(){this(new Bitmap(new BufferedImage(1280,720,BufferedImage.TYPE_INT_RGB)));}
 public Canvas(Bitmap b){image=b.image;g=image.createGraphics();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);}
 public void save(){transforms.push(g.getTransform());clips.add(g.getClip());}public void restore(){g.setTransform(transforms.pop());g.setClip(clips.remove(clips.size()-1));}public void clipRect(float x,float y,float r,float b){g.clip(new Rectangle2D.Float(x,y,r-x,b-y));}
 public void scale(float a,float b){g.scale(a,b);}public void concat(Matrix m){g.transform(m.value);}
 public void drawPath(Path p,Paint paint){shape(p.value,paint);}
 public void drawOval(RectF r,Paint p){shape(new Ellipse2D.Float(r.l,r.t,r.r-r.l,r.b-r.t),p);}
 public void drawBitmap(Bitmap b,float x,float y,Paint p){g.drawImage(b.image,(int)x,(int)y,null);}
 void setup(Paint p){if(p.shader!=null)g.setPaint(p.shader.value);else g.setColor(new Color(p.color,true));g.setStroke(new BasicStroke(p.width));}
 void shape(Shape s,Paint p){setup(p);if(p.style==Paint.Style.FILL)g.fill(s);else g.draw(s);}
 public void drawColor(int color){g.setColor(new Color(color,true));g.fillRect(0,0,1280,720);}
 public void drawRect(float x,float y,float r,float b,Paint p){shape(new Rectangle2D.Float(x,y,r-x,b-y),p);}
 public void drawRoundRect(RectF r,float rx,float ry,Paint p){shape(new RoundRectangle2D.Float(r.l,r.t,r.r-r.l,r.b-r.t,rx*2,ry*2),p);}
 public void drawLine(float x,float y,float a,float b,Paint p){setup(p);g.draw(new Line2D.Float(x,y,a,b));}
 public void drawCircle(float x,float y,float r,Paint p){shape(new Ellipse2D.Float(x-r,y-r,2*r,2*r),p);}
 public void drawText(String s,float x,float y,Paint p){
  setup(p);g.setFont(new Font(p.face!=null&&p.face.serif?"SimSun":"Microsoft YaHei",Font.PLAIN,(int)p.size));int w=g.getFontMetrics().stringWidth(s);
  float left=x-(p.align==Paint.Align.CENTER?w/2f:p.align==Paint.Align.RIGHT?w:0);
  if(left<0||left+w>1280||y>720){overflows++;System.err.println("TEXT OVERFLOW: "+s);}
  g.drawString(s,left,y);
 }
 public void save(String name)throws Exception{
  java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();javax.imageio.ImageIO.write(image,"png",bytes);byte[] data=bytes.toByteArray();
  java.nio.file.Path dir=java.nio.file.Path.of(System.getProperty("preview.dir")),dest=dir.resolve(name+".png");int version=2;
  while(java.nio.file.Files.exists(dest)&&!java.util.Arrays.equals(java.nio.file.Files.readAllBytes(dest),data))dest=dir.resolve(name+"-v"+(version++)+".png");
  java.nio.file.Files.write(dest,data);
 }
}
""",
"tv/wanban/apps/frozenwinter/FrozenWinterChecks.java": r"""
package tv.wanban.apps.frozenwinter;
import android.graphics.Canvas;import java.util.*;
public final class FrozenWinterChecks {
 static int checks; static long now;
 static void require(boolean condition,String message){checks++;if(!condition)throw new AssertionError(message);}
 static void key(FrozenWinterApp a,String key){a.onKeyDown(key,now);}
 static void frames(FrozenWinterApp a,int n){for(int i=0;i<n;i++){now+=50;a.draw(new Canvas(),now);}}
 static void shot(FrozenWinterApp a,String name)throws Exception{Canvas c=new Canvas();a.draw(c,now);c.save(name);}
 static void integrity(GameEngine g){
  for(int i=0;i<12;i++){require(g.troops[i]>=0&&g.troops[i]<=12,"troop bounds");require(g.owner[i]>=0&&g.owner[i]<3,"owner bounds");}
  for(int i=0;i<3;i++)require(g.scrap[i]>=0&&g.fuel[i]>=0,"resource bounds");
 }
 static class PreviewContext implements tv.wanban.sdk.AppContext {
  public int designWidth(){return 1280;} public int designHeight(){return 720;}
  public java.io.InputStream openAsset(String name)throws java.io.IOException{return new java.io.FileInputStream(System.getProperty("asset.dir")+"/"+name);}
  public String saveGet(String k){return null;}public void savePut(String k,String v){}public void saveRemove(String k){}
  public int bestScore(){return 0;}public void submitScore(int n){}public void playAudio(String n){}
 }
 static void rules(){
  Set<String> layouts=new HashSet<>();
  for(int s=0;s<3;s++){GameEngine g=new GameEngine();g.reset(s);for(int o=0;o<3;o++){require(g.countTowns(o)==4,"start fairness");require(g.countType(o,GameEngine.FACTORY)==1&&g.countType(o,GameEngine.OIL)>=1,"resource start fairness");}layouts.add(Arrays.toString(g.owner));}
  require(layouts.size()==3,"distinct starts");
  for(int from=0;from<2;from++)for(int atk=2;atk<=12;atk++)for(int def=0;def<=12;def++)for(int t=0;t<3;t++)for(int enemy=1;enemy<=2;enemy++){
   GameEngine g=new GameEngine();g.reset();int to=from+1;g.owner[from]=0;g.owner[to]=enemy;g.troops[from]=atk;g.troops[to]=def;g.fuel[0]=100;
   boolean predicted=g.wouldWin(from,to,t);int remaining=g.survivors(from,to,t),loss=g.failedLoss(from,to,t),wear=g.defenderLoss(from,to),cost=g.attackCost(0,t);
   require(g.attackBlock(from,to,t).isEmpty(),"legal preview");boolean won=g.attack(from,to,t);
   require(won==predicted,"preview outcome");require(g.fuel[0]==100-cost&&g.attacksLeft==1,"order cost");
   require(g.troops[from]==(won?1:atk-loss),"origin garrison");
   require(g.owner[to]==(won?0:enemy),"capture ownership");if(won)require(g.troops[to]==remaining,"preview survivors");else require(g.troops[to]==def-wear,"preview defender attrition");integrity(g);
  }
  GameEngine g=new GameEngine();g.reset();g.phase=1;int before=g.troops[0];require(!g.march(0,1,1)&&g.troops[0]==before,"no marching in AI phase");
  g.reset();g.fuel[0]=0;g.owner[1]=1;int[] original=g.troops.clone();require(!g.attack(0,1,2)&&Arrays.equals(original,g.troops)&&g.attacksLeft==2,"blocked orders atomic");
  g.reset();require(!g.march(0,1,-1),"negative transfer rejected");require(g.march(0,1,2)&&g.troops[0]==1&&g.troops[1]==5,"bulk transfer");
  g.reset();g.troops[0]=11;require(g.buildTroop(0)&&g.troops[0]==12&&g.scrap[0]==6,"reinforcement cap");require(!g.buildTroop(0),"once per town");
  g.reset();require(!g.linked(1,6),"thawed river closed");g.phase=1;g.aiIndex=4;g.endAiTurn();
  require(g.winter&&g.linked(1,6)&&g.attacksLeft==3,"winter transition");require(g.attackCost(0,0)==0&&g.attackCost(1,0)==1&&g.attackCost(2,0)==1&&g.attackCost(0,2)==1,"winter fuel");
  g.reset();g.owner[8]=0;g.troops[5]=10;require(g.attack(5,6,1)&&g.coalition,"six towns announces coalition");
  g.reset();g.coalition=true;g.phase=1;g.aiIndex=1;for(int i=0;i<12;i++){g.owner[i]=i<6?0:2;g.troops[i]=12;}g.owner[2]=1;g.troops[2]=1;
  g.aiStep();require(g.countTowns(1)==1,"coalition cannot capture with one troop");integrity(g);
  g.reset();for(int i=0;i<12;i++)g.troops[i]=3;g.turn=10;g.phase=1;g.aiIndex=4;g.endAiTurn();require(g.phase==2&&g.winner==-1&&g.turn==10,"fair draw at ten turns");
  g.reset();for(int i=0;i<12;i++)g.owner[i]=1;g.owner[0]=0;g.checkVictory();require(g.phase==2&&g.winner==1,"eight town victory");
  g.reset();for(int i=0;i<12;i++){g.owner[i]=1;g.troops[i]=1;}g.owner[0]=g.owner[1]=g.owner[4]=0;g.troops[0]=5;int total=g.totalTroops(0);g.autoAdvance(0);
  require(g.troops[0]==4&&g.totalTroops(0)==total,"automatic advance conserves troops");require(g.troops[1]+g.troops[4]==3,"advance takes adjacent friendly step");
 }
 static void act(GameEngine g,Random rng,boolean smart){
  for(int n=0;n<2;n++){
   int chosen=-1,best=-999;
   for(int i=0;i<12;i++)if(g.buildBlock(i).isEmpty()){
    int score=smart?-g.troops[i]:rng.nextInt(30);
    if(smart)for(int j=0;j<12;j++)if(g.owner[j]!=0&&g.linked(i,j))score=Math.max(score,20+g.troops[i]-g.troops[j]);
    if(score>best){best=score;chosen=i;}
   }
   if(chosen>=0)g.buildTroop(chosen);
  }
  if(smart)for(int move=0;move<2;move++){
   int bestFrom=-1,bestTo=-1,bestAmount=0,bestGain=0;
   for(int i=0;i<12;i++)for(int j=0;j<12;j++){
    int amount=g.marchAmount(i,j,2);if(!g.marchBlock(i,j,amount).isEmpty())continue;
    int before=-99,after=-99;
    for(int k=0;k<12;k++)if(g.owner[k]!=0&&g.linked(j,k))for(int t=0;t<3;t++)before=Math.max(before,g.attackPower(j,k,t)-g.defensePower(k,t));
    boolean exposed=g.threatened(i);g.troops[i]-=amount;g.troops[j]+=amount;
    for(int k=0;k<12;k++)if(g.owner[k]!=0&&g.linked(j,k))for(int t=0;t<3;t++)after=Math.max(after,g.attackPower(j,k,t)-g.defensePower(k,t));
    g.troops[i]+=amount;g.troops[j]-=amount;
    int gain=after>0?(after-before)*2+after-(exposed?8:0):0;
    if(gain>bestGain){bestGain=gain;bestFrom=i;bestTo=j;bestAmount=amount;}
   }
   if(bestFrom>=0)g.march(bestFrom,bestTo,bestAmount);else break;
  }
  for(int n=0;n<3&&g.phase==0;n++){
   int from=-1,to=-1,tactic=0,best=-999;
   for(int i=0;i<12;i++)for(int j=0;j<12;j++)for(int t=0;t<3;t++)if(g.attackBlock(i,j,t).isEmpty()&&(!smart||g.wouldWin(i,j,t))){
    int score=smart?(g.wouldWin(i,j,t)?100:0)+g.survivors(i,j,t)*3+(GameEngine.TYPES[j]==GameEngine.FACTORY?6:0)-g.attackCost(g.attacksUsed,t):rng.nextInt(100);
    if(score>best){best=score;from=i;to=j;tactic=t;}
   }
   if(from>=0)g.attack(from,to,tactic);else break;
  }
 }
 static void simulations(){
  for(int policy=0;policy<3;policy++){
   int wins=0,draws=0;
   for(int run=0;run<90;run++){
    GameEngine g=new GameEngine();g.reset(run%3);Random rng=new Random(run);int turns=0;
    while(g.phase!=2&&turns++<10){if(policy>0)act(g,rng,policy==2);if(g.phase==2)break;g.endPlayerTurn();while(g.phase==1&&g.aiStep()){}g.endAiTurn();integrity(g);}
    require(g.phase==2,"game terminates within ten turns");if(g.winner==0)wins++;if(g.winner<0)draws++;
   }
   if(policy==2)require(wins>0,"reinforcement, transfer and tactics can win the ten-turn game");
   System.out.println("Policy "+policy+" (idle/random/greedy): "+wins+" wins, "+draws+" draws / 90");
  }
 }
 static void inputsAndScreens()throws Exception{
  FrozenWinterApp a=new FrozenWinterApp(new PreviewContext());a.start(0);shot(a,"01-start");
  key(a,"move.up");require(a.screen==FrozenWinterApp.HELP,"start help");shot(a,"02-help");key(a,"cancel");require(a.screen==0,"help back");key(a,"confirm");require(a.screen==1,"start game");shot(a,"03-map");
  key(a,"confirm");require(a.overlay==FrozenWinterApp.COMMAND,"city command panel");shot(a,"04-city");key(a,"move.down");key(a,"move.down");key(a,"confirm");require(a.engine.troops[0]==5,"remote reinforce");
  key(a,"confirm");key(a,"move.down");key(a,"confirm");key(a,"move.right");key(a,"confirm");require(a.overlay==FrozenWinterApp.TRANSFER,"direct friendly transfer");shot(a,"05-transfer");key(a,"cancel");
  a.engine.selected=1;a.engine.cursor=2;a.engine.troops[1]=7;key(a,"confirm");require(a.overlay==FrozenWinterApp.BATTLE,"direct enemy battle");shot(a,"06-battle");
  int turns=a.engine.attacksLeft;key(a,"cancel");require(a.engine.attacksLeft==turns,"cancel costs nothing");
  a.engine.winter=true;a.engine.turn=2;a.engine.selected=1;a.engine.cursor=6;shot(a,"07-winter");
  a.engine.phase=1;a.engine.aiIndex=0;key(a,"menu");frames(a,25);require(a.engine.aiIndex==0&&a.engine.phase==1,"menu freezes AI");shot(a,"08-menu");
  key(a,"move.down");key(a,"confirm");require(a.engine.phase==1&&a.overlay==1,"cannot end AI turn through menu");key(a,"cancel");frames(a,17);require(a.engine.aiIndex==1,"AI resumes");
  a.pause(now);int step=a.engine.aiIndex;frames(a,25);require(a.engine.aiIndex==step,"host pause freezes AI");a.resume(now);frames(a,17);require(a.engine.aiIndex>step,"host resumes AI");
  a.engine.phase=0;key(a,"menu");key(a,"move.down");key(a,"confirm");require(a.overlay==FrozenWinterApp.END_TURN,"end turn confirmation");shot(a,"09-end-turn");
  key(a,"confirm");require(a.engine.phase==1,"end turn order");
  a.overlay=0;a.engine.phase=2;a.engine.winner=0;a.engine.resultReason="我军控制8座城镇";shot(a,"10-result");key(a,"confirm");require(a.screen==0,"result returns to scenarios");
  require(Canvas.overflows==0,"no text outside viewport");
  a=new FrozenWinterApp(new PreviewContext());a.start(now);key(a,"move.right");key(a,"move.down");shot(a,"11-start-regular");key(a,"confirm");require(a.engine.regular&&a.engine.scenario==1,"home mode and layout selection");
  require(!a.engine.settleRegular(),"cannot settle early");a.engine.turn=10;require(!a.engine.settleRegular(),"must finish full tenth turn");
  a.engine.phase=1;a.engine.aiIndex=4;for(int i=0;i<12;i++)a.engine.troops[i]=3;a.engine.endAiTurn();require(a.engine.phase==0&&a.engine.turn==11&&a.engine.canSettle(),"regular continues after tenth");
  key(a,"menu");key(a,"move.up");key(a,"confirm");require(a.overlay==FrozenWinterApp.SETTLE,"regular settlement confirmation");shot(a,"12-settle");key(a,"cancel");require(a.engine.phase==0,"cancel settlement atomic");
  key(a,"menu");key(a,"move.up");key(a,"confirm");key(a,"confirm");require(a.engine.phase==2,"regular manual settlement executes");shot(a,"13-regular-result");
  a=new FrozenWinterApp(new PreviewContext());a.start(now);key(a,"confirm");a.engine.cursor=5;a.engine.turn=4;a.engine.winter=true;a.engine.troops[5]=5;key(a,"confirm");shot(a,"14-approved-command");
  VectorArt art=new VectorArt(new PreviewContext());android.graphics.Bitmap bitmap=art.image();require(bitmap!=null&&bitmap==art.image(),"native art decodes once and caches");
  require(new VectorArt(null).image()==null,"missing art context falls back safely");
  require(Canvas.overflows==0,"regular screens fit viewport");
 }
 public static void main(String[] args)throws Exception{rules();simulations();inputsAndScreens();System.out.println("PASS: "+checks+" assertions; rule, AI, remote input, pause and render checks");}
}
"""
}
files=[]
for name, content in SOURCES.items():
    path=OUT / "src" / name
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding="utf-8")
    files.append(str(path))
files += [str(p) for p in (ROOT / "apps/frozenwinter/src/main/java").rglob("*.java")]
files += [str(p) for p in (ROOT / "sdk/src/main/java").rglob("*.java")]
java_bin=Path(os.environ.get("JAVA_HOME", "")) / "bin"
javac=str(java_bin / "javac.exe") if (java_bin / "javac.exe").exists() else shutil.which("javac")
java=str(java_bin / "java.exe") if (java_bin / "java.exe").exists() else shutil.which("java")
subprocess.run([javac,"-encoding","UTF-8","-d",str(OUT / "classes"),*files],check=True)
subprocess.run([java,"-Djava.awt.headless=true",f"-Dpreview.dir={PREVIEW}",f"-Dasset.dir={ROOT / 'apps/frozenwinter/src/main/assets'}","-cp",str(OUT / "classes"),"tv.wanban.apps.frozenwinter.FrozenWinterChecks"],check=True)
print(f"Preview images: {PREVIEW}")
