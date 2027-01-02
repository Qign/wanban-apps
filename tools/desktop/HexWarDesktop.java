package android.graphics;

import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;
import javax.sound.sampled.*;
import tv.wanban.apps.hexwar.MyGameApp;
import tv.wanban.sdk.*;
import tv.wanban.sdk.InputEvent;

/** Desktop preview only; all game rules, drawing and pointer handling are production code. */
public final class HexWarDesktop extends JPanel {
    private final Canvas canvas=new Canvas();
    private final Context context=new Context(false);
    private final MyGameApp app=new MyGameApp(context);
    private final Set<Integer> held=new HashSet<>();
    private String repeating;
    private long repeatAt;
    private boolean paused;
    private final javax.swing.Timer timer;
    HexWarDesktop(){
        app.start(now());setPreferredSize(new Dimension(1280,720));setBackground(new Color(0x142d32));setFocusable(true);
        addKeyListener(new KeyAdapter(){public void keyPressed(KeyEvent e){key(e,true);}public void keyReleased(KeyEvent e){key(e,false);}});
        addFocusListener(new FocusAdapter(){public void focusLost(FocusEvent e){held.clear();repeating=null;app.releaseInputs();}});
        MouseAdapter mouse=new MouseAdapter(){public void mousePressed(MouseEvent e){pointer(e,"pointer.down",0);}public void mouseDragged(MouseEvent e){pointer(e,"pointer.move",2);}public void mouseReleased(MouseEvent e){pointer(e,"pointer.up",1);}};
        addMouseListener(mouse);addMouseMotionListener(mouse);
        timer=new javax.swing.Timer(16,e->{if(!paused){long t=now();if(repeating!=null&&t>=repeatAt){app.onKeyDown(repeating,t);repeatAt=t+140;}app.draw(canvas,t);}repaint();});timer.start();
    }
    private static long now(){return System.nanoTime()/1000000;}
    private void key(KeyEvent e,boolean down){
        int code=e.getKeyCode();if(down&&!held.add(code))return;if(!down)held.remove(code);
        String action=switch(code){case KeyEvent.VK_UP,KeyEvent.VK_W->"move.up";case KeyEvent.VK_DOWN,KeyEvent.VK_S->"move.down";case KeyEvent.VK_LEFT,KeyEvent.VK_A->"move.left";case KeyEvent.VK_RIGHT,KeyEvent.VK_D->"move.right";case KeyEvent.VK_ENTER,KeyEvent.VK_SPACE->"confirm";case KeyEvent.VK_ESCAPE->"cancel";case KeyEvent.VK_M->"menu";case KeyEvent.VK_P->"pause";default->null;};
        if(action==null||paused)return;
        if(down){if(action.equals("pause")||(action.equals("cancel")&&!app.onKeyDown(action,now()))){pauseMenu();return;}if(!action.equals("cancel"))app.onKeyDown(action,now());if(action.startsWith("move.")){repeating=action;repeatAt=now()+300;}}
        else{app.onKeyUp(action,now());if(action.equals(repeating))repeating=null;}
    }
    private void pointer(MouseEvent e,String action,int phase){
        if(paused)return;requestFocusInWindow();double scale=Math.min(getWidth()/1280.0,getHeight()/720.0);
        float x=(float)((e.getX()-(getWidth()-1280*scale)/2)/scale),y=(float)((e.getY()-(getHeight()-720*scale)/2)/scale);
        app.onInput(InputEvent.pointer(action,phase,"mouse",x,y,now()));
    }
    private void pauseMenu(){
        paused=true;held.clear();repeating=null;app.pause(now());context.silence();
        int choice=JOptionPane.showOptionDialog(this,"征途动作与经典关卡进度会保留。", "远征小队 · 桌面暂停",JOptionPane.DEFAULT_OPTION,JOptionPane.PLAIN_MESSAGE,null,new String[]{"继续","重开至标题","退出试玩"},"继续");
        if(choice==2){timer.stop();app.stop();SwingUtilities.getWindowAncestor(this).dispose();return;}
        if(choice==1)app.start(now());app.resume(now());paused=false;requestFocusInWindow();
    }
    @Override protected void paintComponent(Graphics graphics){super.paintComponent(graphics);Graphics2D g=(Graphics2D)graphics.create();double scale=Math.min(getWidth()/1280.0,getHeight()/720.0);g.translate((getWidth()-1280*scale)/2,(getHeight()-720*scale)/2);g.scale(scale,scale);g.drawImage(canvas.desktopImage(),0,0,null);g.dispose();}
    static final class Context implements AppContext {
        final Properties saves=new Properties();final Map<String,Clip> sounds=new HashMap<>();final java.nio.file.Path file;
        Context(boolean smoke){java.nio.file.Path dest=null;if(!smoke)try{java.nio.file.Path jar=Paths.get(HexWarDesktop.class.getProtectionDomain().getCodeSource().getLocation().toURI());dest=(Files.isDirectory(jar)?jar:jar.getParent()).resolve("六角战棋-桌面存档-v1.properties");if(Files.exists(dest))try(InputStream in=Files.newInputStream(dest)){saves.load(in);}}catch(Exception error){System.err.println("Desktop save unavailable: "+error.getClass().getSimpleName());}file=dest;}
        public int designWidth(){return 1280;}public int designHeight(){return 720;}
        public InputStream openAsset(String name)throws IOException{InputStream in=HexWarDesktop.class.getResourceAsStream("/assets/"+name);if(in==null)throw new FileNotFoundException(name);return in;}
        public String saveGet(String key){return saves.getProperty(key);}
        public void savePut(String key,String value){saves.setProperty(key,value);flush();}public void saveRemove(String key){saves.remove(key);flush();}
        private void flush(){if(file!=null)try(OutputStream out=Files.newOutputStream(file)){saves.store(out,"HexWar desktop progress");}catch(IOException error){System.err.println("Desktop save failed: "+error.getMessage());}}
        public int bestScore(){try{return Integer.parseInt(saves.getProperty("best","0"));}catch(NumberFormatException invalid){return 0;}}
        public void submitScore(int score){if(score>bestScore())savePut("best",Integer.toString(score));}
        public boolean canIUse(String capability){return capability.equals("audio")||capability.equals("save");}
        public void playAudio(String name){if(file==null)return;try{Clip clip=sounds.get(name);if(clip==null){try(InputStream raw=openAsset("audio/"+name);AudioInputStream in=AudioSystem.getAudioInputStream(new BufferedInputStream(raw))){clip=AudioSystem.getClip();clip.open(in);}sounds.put(name,clip);}clip.stop();clip.setFramePosition(0);clip.start();}catch(Exception error){System.err.println("Desktop audio unavailable: "+error.getClass().getSimpleName());}}
        void silence(){for(Clip c:sounds.values())c.stop();}
    }
    public static void main(String[] args){
        if(args.length>0&&args[0].equals("--smoke-test")){MyGameApp app=new MyGameApp(new Context(true));app.start(0);app.draw(new Canvas(),0);app.onKeyDown("confirm",1);app.draw(new Canvas(),2);app.stop();System.out.println("HexWar desktop smoke passed");return;}
        SwingUtilities.invokeLater(()->{JFrame frame=new JFrame("远征小队 0.1.2 · 桌面试玩（Enter / 方向 / Esc / M）");frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);HexWarDesktop panel=new HexWarDesktop();frame.setContentPane(panel);frame.pack();frame.setLocationRelativeTo(null);frame.addWindowListener(new WindowAdapter(){public void windowClosed(WindowEvent e){panel.timer.stop();panel.app.stop();panel.context.silence();}});frame.setVisible(true);panel.requestFocusInWindow();});
    }
}
