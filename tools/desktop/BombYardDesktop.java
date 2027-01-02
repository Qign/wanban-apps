package android.graphics;

import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;
import javax.sound.sampled.*;
import tv.wanban.sdk.*;
import tv.wanban.sdk.InputEvent;
import tv.wanban.apps.bombyard.BombYardApp;

/** Runs the production app, with two separate logical keyboard devices for desktop review. */
public final class BombYardDesktop extends JPanel {
    final Canvas canvas=new Canvas();final Context context=new Context();final BombYardApp app=new BombYardApp(context);
    final Set<Integer> held=new HashSet<Integer>();final long[][] next=new long[2][4];final int[][] repeats=new int[2][4];
    final javax.swing.Timer timer; boolean paused; static final String[] MOVES={"move.left","move.right","move.up","move.down"};
    BombYardDesktop(){setPreferredSize(new Dimension(1280,720));setFocusable(true);app.start(now());
        addKeyListener(new KeyAdapter(){public void keyPressed(KeyEvent e){key(e,true);}public void keyReleased(KeyEvent e){key(e,false);}});
        addFocusListener(new FocusAdapter(){public void focusLost(FocusEvent e){clear();if(!paused){paused=true;app.pause(now());context.silence();}}public void focusGained(FocusEvent e){if(paused){app.resume(now());paused=false;}}});
        MouseAdapter mouse=new MouseAdapter(){public void mousePressed(MouseEvent e){pointer(e,"pointer.down",InputEvent.DOWN);}public void mouseDragged(MouseEvent e){pointer(e,"pointer.move",InputEvent.AXIS);}public void mouseReleased(MouseEvent e){pointer(e,"pointer.up",InputEvent.UP);}};addMouseListener(mouse);addMouseMotionListener(mouse);
        timer=new javax.swing.Timer(16,e->{if(!paused){long n=now();for(int p=0;p<2;p++)for(int d=0;d<4;d++)if(next[p][d]>0&&n>=next[p][d]){send(p,MOVES[d],true,++repeats[p][d]);next[p][d]=n+140;}app.draw(canvas,n);repaint();}});timer.start();}
    static long now(){return System.nanoTime()/1000000;}
    void clear(){held.clear();for(int p=0;p<2;p++){Arrays.fill(next[p],0);Arrays.fill(repeats[p],0);}app.releaseInputs();}
    void send(int p,String action,boolean down,int repeat){int id=101+p;app.onInput(new InputEvent(action,down?InputEvent.DOWN:InputEvent.UP,"keyboard",0,0,repeat,now(),id,context.playerFor(id)));}
    void key(KeyEvent e,boolean down){int code=e.getKeyCode();if(down&&!held.add(code))return;if(!down)held.remove(code);if(code==KeyEvent.VK_ESCAPE||code==KeyEvent.VK_P){if(down)menu();return;}
        int p=(code==KeyEvent.VK_A||code==KeyEvent.VK_D||code==KeyEvent.VK_W||code==KeyEvent.VK_S||code==KeyEvent.VK_SPACE)?1:0;
        int d=code==KeyEvent.VK_LEFT||code==KeyEvent.VK_A?0:code==KeyEvent.VK_RIGHT||code==KeyEvent.VK_D?1:code==KeyEvent.VK_UP||code==KeyEvent.VK_W?2:code==KeyEvent.VK_DOWN||code==KeyEvent.VK_S?3:-1;
        String a=d>=0?MOVES[d]:code==KeyEvent.VK_ENTER||code==KeyEvent.VK_SPACE?"confirm":null;if(a==null)return;if(d>=0){next[p][d]=down?now()+140:0;repeats[p][d]=0;}send(p,a,down,0);}
    void pointer(MouseEvent e,String action,int phase){if(paused)return;requestFocusInWindow();double scale=Math.min(getWidth()/1280.0,getHeight()/720.0);float x=(float)((e.getX()-(getWidth()-1280*scale)/2)/scale),y=(float)((e.getY()-(getHeight()-720*scale)/2)/scale);app.onInput(InputEvent.pointer(action,phase,"mouse",x,y,now()));}
    void menu(){if(paused)return;paused=true;clear();app.pause(now());context.silence();int pick=JOptionPane.showOptionDialog(this,"P1：方向键 + Enter。P2：WASD + 空格。\n双人首页按向下选合作，两组各按确定加入。\n鼠标可点菜单、底栏方向与炸弹；也可滑动棋盘走一步。\n失焦会冻结游戏。","炸弹小院 0.1.0 · 桌面试玩",JOptionPane.DEFAULT_OPTION,JOptionPane.PLAIN_MESSAGE,null,new String[]{"继续","回游戏首页",context.sound?"关闭音效":"开启音效"},"继续");if(pick==1)app.start(now());if(pick==2)context.sound=!context.sound;app.resume(now());paused=false;requestFocusInWindow();}
    @Override protected void paintComponent(Graphics g){super.paintComponent(g);Graphics2D copy=(Graphics2D)g.create();double scale=Math.min(getWidth()/1280.0,getHeight()/720.0);copy.translate((getWidth()-1280*scale)/2,(getHeight()-720*scale)/2);copy.scale(scale,scale);copy.drawImage(canvas.image,0,0,null);copy.dispose();}
    public static class Context implements AppContext,AppPlayers {
        final Map<String,String> memory=new HashMap<String,String>();final int[] slots={0,0};final Clip[] clips=new Clip[6];
        public boolean sound=true;int best;boolean persist=true;
        final java.nio.file.Path save=Paths.get(System.getProperty("user.home"),".wanban-bombyard-desktop-v1.properties");
        final String[] names={"place.wav","boom.wav","pickup.wav","hurt.wav","clear.wav","rescue.wav"};
        public Context(){try{if(Files.isRegularFile(save)){Properties props=new Properties();try(InputStream in=Files.newInputStream(save)){props.load(in);}for(String key:props.stringPropertyNames())memory.put(key,props.getProperty(key));best=Integer.parseInt(memory.getOrDefault("best","0"));}}catch(IOException|NumberFormatException ex){System.err.println("桌面存档读取失败，使用初始进度");}}
        public int designWidth(){return 1280;}public int designHeight(){return 720;}
        public InputStream openAsset(String name)throws IOException{InputStream in=getClass().getResourceAsStream("/assets/"+name);if(in==null)throw new FileNotFoundException(name);return in;}
        public String saveGet(String s){return memory.get(s);}public void savePut(String s,String v){memory.put(s,v);write();}public void saveRemove(String s){memory.remove(s);write();}
        public int bestScore(){return best;}public void submitScore(int s){if(s>best){best=s;savePut("best",Integer.toString(s));}}
        void write(){if(!persist)return;Properties props=new Properties();props.putAll(memory);try(OutputStream out=Files.newOutputStream(save)){props.store(out,"BombYard desktop progress only");}catch(IOException ex){System.err.println("桌面存档写入失败："+ex.getMessage());}}
        public boolean canIUse(String s){return s.equals("players")||s.equals("audio")||s.equals("save")||s.equals("bestscore");}
        public AppPlayers players(){return this;}
        public boolean bind(int p,int id){if(p<1||p>2||id<101||id>102)return false;int i=id-101;for(int j=0;j<2;j++)if(j!=i&&slots[j]==p)return false;slots[i]=p;return true;}
        public void unbind(int p){for(int i=0;i<2;i++)if(slots[i]==p)slots[i]=0;}public int playerFor(int id){return id>=101&&id<=102?slots[id-101]:0;}
        public AppController[] controllers(){return new AppController[]{new AppController(101,"方向键 / Enter","keyboard",slots[0]),new AppController(102,"WASD / 空格","keyboard",slots[1])};}
        public void playAudio(String name){if(!sound)return;for(int i=0;i<names.length;i++)if(names[i].equals(name))try{if(clips[i]==null){try(AudioInputStream in=AudioSystem.getAudioInputStream(new BufferedInputStream(openAsset("audio/"+name)))){clips[i]=AudioSystem.getClip();clips[i].open(in);}}clips[i].stop();clips[i].setFramePosition(0);clips[i].start();}catch(Exception ex){sound=false;System.err.println("桌面音效不可用："+ex.getClass().getSimpleName());}}
        void silence(){for(Clip clip:clips)if(clip!=null)clip.stop();}void close(){for(Clip clip:clips)if(clip!=null)clip.close();}
    }
    public static void main(String[] args){if(args.length>0&&args[0].equals("--smoke-test")){Context ctx=new Context();ctx.sound=false;ctx.persist=false;BombYardApp app=new BombYardApp(ctx);app.start(0);app.draw(new Canvas(),16);app.onKeyDown("confirm",17);app.onKeyUp("confirm",18);app.draw(new Canvas(),32);app.pause(33);app.resume(1000);app.draw(new Canvas(),1016);app.stop();System.out.println("BombYard desktop smoke passed");return;}SwingUtilities.invokeLater(()->{BombYardDesktop panel=new BombYardDesktop();JFrame frame=new JFrame("炸弹小院 0.1.0 · P1 方向+Enter / P2 WASD+空格 / Esc 暂停");frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);frame.setContentPane(panel);frame.pack();frame.setLocationRelativeTo(null);frame.addWindowListener(new WindowAdapter(){public void windowClosed(WindowEvent e){panel.timer.stop();panel.app.stop();panel.context.close();}});frame.setVisible(true);panel.requestFocusInWindow();});}
}
