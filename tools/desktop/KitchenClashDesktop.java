package android.graphics;
import java.awt.*;
import java.awt.event.*;
import java.util.*;
import javax.swing.*;
import javax.sound.sampled.*;
import tv.wanban.sdk.*;
import tv.wanban.sdk.InputEvent;
import tv.wanban.apps.kitchenclash.KitchenClashApp;
/** Local desktop adapter running the production app and original packaged effects. */
public final class KitchenClashDesktop extends JPanel {
    final Canvas canvas=new Canvas();final Context context=new Context();
    final KitchenClashApp app=new KitchenClashApp(context);
    final Set<Integer> held=new HashSet<Integer>();
    final int[] repeats=new int[4];final long[] nextRepeat=new long[4];
    final javax.swing.Timer timer;boolean paused;
    static final String[] MOVES={"move.left","move.right","move.up","move.down"};
    KitchenClashDesktop(){
        setPreferredSize(new Dimension(1280,720));setFocusable(true);app.start(now());
        addKeyListener(new KeyAdapter(){public void keyPressed(KeyEvent e){key(e,true);}public void keyReleased(KeyEvent e){key(e,false);}});
        addFocusListener(new FocusAdapter(){public void focusLost(FocusEvent e){clear();}});
        MouseAdapter mouse=new MouseAdapter(){public void mousePressed(MouseEvent e){pointer(e,"pointer.down",InputEvent.DOWN);}public void mouseDragged(MouseEvent e){pointer(e,"pointer.move",InputEvent.AXIS);}public void mouseReleased(MouseEvent e){pointer(e,"pointer.up",InputEvent.UP);}};
        addMouseListener(mouse);addMouseMotionListener(mouse);
        timer=new javax.swing.Timer(16,e->{if(!paused){long n=now();for(int i=0;i<4;i++)if(nextRepeat[i]>0&&n>=nextRepeat[i]){app.onInput(InputEvent.key(MOVES[i],InputEvent.DOWN,"keyboard",++repeats[i],n));nextRepeat[i]=n+140;}app.draw(canvas,n);repaint();}});timer.start();
    }
    static long now(){return System.nanoTime()/1000000;}
    void clear(){held.clear();Arrays.fill(nextRepeat,0);Arrays.fill(repeats,0);app.releaseInputs();}
    void key(KeyEvent e,boolean down){
        int c=e.getKeyCode();if(down&&!held.add(c))return;if(!down)held.remove(c);
        if(c==KeyEvent.VK_ESCAPE||c==KeyEvent.VK_P){if(down)pauseMenu();return;}
        int d=c==KeyEvent.VK_LEFT||c==KeyEvent.VK_A?0:c==KeyEvent.VK_RIGHT||c==KeyEvent.VK_D?1:c==KeyEvent.VK_UP||c==KeyEvent.VK_W?2:c==KeyEvent.VK_DOWN||c==KeyEvent.VK_S?3:-1;
        String action=d>=0?MOVES[d]:c==KeyEvent.VK_ENTER||c==KeyEvent.VK_SPACE?"confirm":c==KeyEvent.VK_M?"menu":null;if(action==null)return;
        if(d>=0){repeats[d]=0;nextRepeat[d]=down?now()+140:0;}
        app.onInput(InputEvent.key(action,down?InputEvent.DOWN:InputEvent.UP,"keyboard",0,now()));
    }
    void pointer(MouseEvent e,String a,int phase){if(paused)return;requestFocusInWindow();double s=Math.min(getWidth()/1280.0,getHeight()/720.0);float x=(float)((e.getX()-(getWidth()-1280*s)/2)/s),y=(float)((e.getY()-(getHeight()-720*s)/2)/s);app.onInput(InputEvent.pointer(a,phase,"mouse",x,y,now()));}
    void pauseMenu(){if(paused)return;paused=true;clear();app.pause(now());int choice=JOptionPane.showOptionDialog(this,"左右走位，上下换厨具，Enter 锁定。再调弹道，Enter 投掷。鼠标可点击底部按钮和拖动滑杆。","厨房大乱斗 0.1.4",JOptionPane.DEFAULT_OPTION,JOptionPane.PLAIN_MESSAGE,null,new String[]{"继续","重新开始","切换音效"},"继续");if(choice==1)app.start(now());if(choice==2)context.sound=!context.sound;app.resume(now());paused=false;requestFocusInWindow();}
    @Override protected void paintComponent(Graphics g){super.paintComponent(g);Graphics2D copy=(Graphics2D)g.create();double s=Math.min(getWidth()/1280.0,getHeight()/720.0);copy.translate((getWidth()-1280*s)/2,(getHeight()-720*s)/2);copy.scale(s,s);copy.drawImage(canvas.image,0,0,null);copy.dispose();}
    static final class Context implements AppContext {
        int best;boolean sound=true;final Clip[] clips=new Clip[4];
        final String[] names={"pan_throw.wav","plate_break.wav","pan_land.wav","round_end.wav"};
        public int designWidth(){return 1280;}public int designHeight(){return 720;}
        public java.io.InputStream openAsset(String s)throws java.io.IOException{java.io.InputStream in=getClass().getResourceAsStream("/assets/"+s);if(in==null)throw new java.io.FileNotFoundException(s);return in;}
        public String saveGet(String s){return null;}public void savePut(String s,String v){}public void saveRemove(String s){}
        public int bestScore(){return best;}public void submitScore(int n){best=Math.max(best,n);}public boolean canIUse(String s){return s.equals("audio");}
        public void playAudio(String name){if(!sound)return;for(int i=0;i<names.length;i++)if(names[i].equals(name))try{
            if(clips[i]==null){try(AudioInputStream in=AudioSystem.getAudioInputStream(new java.io.BufferedInputStream(openAsset("audio/"+name)))){clips[i]=AudioSystem.getClip();clips[i].open(in);}}
            clips[i].stop();clips[i].setFramePosition(0);clips[i].start();
        }catch(Exception e){sound=false;System.err.println("Desktop sound unavailable: "+e.getClass().getSimpleName());}}
        void close(){for(Clip c:clips)if(c!=null)c.close();}
    }
    public static void main(String[] args){
        if(args.length>0&&args[0].equals("--smoke-test")){KitchenClashApp a=new KitchenClashApp(new Context());a.start(0);a.draw(new Canvas(),16);a.onKeyDown("confirm",17);a.onKeyUp("confirm",17);a.draw(new Canvas(),33);a.pause(34);a.resume(100);a.stop();System.out.println("Kitchen desktop smoke passed");return;}
        SwingUtilities.invokeLater(()->{KitchenClashDesktop panel=new KitchenClashDesktop();JFrame frame=new JFrame("厨房大乱斗 0.1.4 · 桌面试玩");frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);frame.setContentPane(panel);frame.pack();frame.setLocationRelativeTo(null);frame.addWindowListener(new WindowAdapter(){public void windowClosed(WindowEvent e){panel.timer.stop();panel.app.stop();panel.context.close();}});frame.setVisible(true);panel.requestFocusInWindow();});
    }
}
