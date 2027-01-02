package android.graphics;

import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;
import tv.wanban.apps.zizhenmozhan.MozhanApp;
import tv.wanban.sdk.AppContext;

/** Desktop adapter; game rules, rendering and key handlers are production code. */
public final class MozhanDesktop extends JPanel {
    private final Canvas canvas = new Canvas();
    private final Context context = new Context(false);
    private final MozhanApp app = new MozhanApp(context);
    private final Set<Integer> held = new HashSet<>();
    private final javax.swing.Timer timer;
    private boolean paused;

    private MozhanDesktop() {
        canvas.active=true;app.start(now());setPreferredSize(new Dimension(1280,720));
        setBackground(new Color(0x111e22));setFocusable(true);
        addKeyListener(new KeyAdapter(){public void keyPressed(KeyEvent e){key(e,true);}public void keyReleased(KeyEvent e){key(e,false);}});
        addFocusListener(new FocusAdapter(){public void focusLost(FocusEvent e){held.clear();app.releaseInputs();}});
        timer=new javax.swing.Timer(16,e->{if(!paused)app.draw(canvas,now());repaint();});timer.start();
    }
    private static long now(){return System.nanoTime()/1000000;}
    private void key(KeyEvent event,boolean down) {
        int code=event.getKeyCode();if(down&&!held.add(code))return;if(!down)held.remove(code);
        String action=switch(code){
            case KeyEvent.VK_LEFT,KeyEvent.VK_A->"move.left";case KeyEvent.VK_RIGHT,KeyEvent.VK_D->"move.right";
            case KeyEvent.VK_UP,KeyEvent.VK_W->"move.up";case KeyEvent.VK_DOWN,KeyEvent.VK_S->"move.down";
            case KeyEvent.VK_ENTER,KeyEvent.VK_SPACE->"confirm";case KeyEvent.VK_ESCAPE->"cancel";
            case KeyEvent.VK_M->"menu";default->null;};
        if(action==null||paused)return;
        if(down){if(!app.onKeyDown(action,now())&&action.equals("cancel"))hostPause();}
        else app.onKeyUp(action,now());
    }
    private void hostPause() {
        paused=true;held.clear();app.pause(now());
        int option=JOptionPane.showOptionDialog(this,"章节进度与永久强化已保留。", "字阵：墨战 · 桌面试玩",
                JOptionPane.DEFAULT_OPTION,JOptionPane.PLAIN_MESSAGE,null,new String[]{"继续","退出试玩"},"继续");
        if(option==1){timer.stop();app.stop();SwingUtilities.getWindowAncestor(this).dispose();return;}
        app.resume(now());paused=false;requestFocusInWindow();
    }
    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);Graphics2D g=(Graphics2D)graphics.create();
        double scale=Math.min(getWidth()/1280.0,getHeight()/720.0);
        g.translate((getWidth()-1280*scale)/2,(getHeight()-720*scale)/2);g.scale(scale,scale);
        g.drawImage(canvas.desktopImage(),0,0,null);g.dispose();
    }
    private static final class Context implements AppContext {
        final Properties saves=new Properties();final Path file;
        Context(boolean smoke) {
            Path path=null;
            if(!smoke)try {
                Path jar=Paths.get(MozhanDesktop.class.getProtectionDomain().getCodeSource().getLocation().toURI());
                path=(Files.isDirectory(jar)?jar:jar.getParent()).resolve("字阵墨战-桌面存档-v0.5.0.properties");
                if(Files.exists(path))try(InputStream in=Files.newInputStream(path)){saves.load(in);}
            }catch(Exception error){System.err.println("Desktop save unavailable: "+error.getMessage());}
            file=path;
        }
        public int designWidth(){return 1280;}public int designHeight(){return 720;}
        public InputStream openAsset(String name)throws IOException {
            // Java2D preview uses decoded PNG copies; the production WBA retains original WebP assets.
            InputStream in=MozhanDesktop.class.getResourceAsStream("/desktop-assets/"+name.replace(".webp",".png"));
            if(in==null)throw new FileNotFoundException(name);return in;
        }
        public String saveGet(String key){return saves.getProperty(key);}
        public void savePut(String key,String value){saves.setProperty(key,value);}
        public void saveRemove(String key){saves.remove(key);}
        public int bestScore(){try{return Integer.parseInt(saves.getProperty("desktop_best","0"));}catch(NumberFormatException e){return 0;}}
        public void submitScore(int score){if(score>bestScore())saves.setProperty("desktop_best",Integer.toString(score));}
        public void playAudio(String name){}
        void flush(){if(file!=null)try(OutputStream out=Files.newOutputStream(file)){saves.store(out,"Mozhan desktop preview only");}catch(IOException error){System.err.println("Desktop save failed: "+error.getMessage());}}
    }
    public static void main(String[] args) {
        if(args.length>0&&args[0].equals("--smoke-test")){
            Context ctx=new Context(true);MozhanApp game=new MozhanApp(ctx);Canvas c=new Canvas();c.active=true;
            game.start(0);game.draw(c,0);game.onKeyDown("confirm",1);game.draw(c,2);game.onKeyDown("confirm",3);game.draw(c,4);game.stop();
            System.out.println("Mozhan desktop smoke passed");return;
        }
        SwingUtilities.invokeLater(()->{
            JFrame frame=new JFrame("字阵：墨战 0.5.0 · 征战山河试玩（方向 / Enter / Esc / M）");
            MozhanDesktop panel=new MozhanDesktop();frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);frame.setContentPane(panel);frame.pack();frame.setLocationRelativeTo(null);
            frame.addWindowListener(new WindowAdapter(){public void windowClosed(WindowEvent e){panel.timer.stop();panel.app.stop();panel.context.flush();}});
            frame.setVisible(true);panel.requestFocusInWindow();
        });
    }
}
