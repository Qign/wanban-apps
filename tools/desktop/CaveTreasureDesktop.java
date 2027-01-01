package android.graphics;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.*;
import java.io.*;
import java.util.HashSet;
import java.util.Set;
import java.util.prefs.Preferences;
import javax.swing.*;
import tv.wanban.apps.cavetreasure.CaveTreasureApp;
import tv.wanban.sdk.AppContext;

/** Desktop harness for the exact TV game. Never included in the Android package. */
public final class CaveTreasureDesktop extends JPanel {
    private final Canvas canvas=new Canvas();
    private final CaveTreasureApp app=new CaveTreasureApp(new DesktopContext());
    private final Set<Integer> held=new HashSet<>();
    private boolean paused;
    CaveTreasureDesktop(){
        app.start(now());setPreferredSize(new Dimension(1280,720));setBackground(new Color(0x10191e));setFocusable(true);
        addKeyListener(new KeyAdapter(){public void keyPressed(KeyEvent e){key(e,true);}public void keyReleased(KeyEvent e){key(e,false);}});
        addFocusListener(new FocusAdapter(){public void focusLost(FocusEvent e){held.clear();paused=true;app.pause(now());}});
        new Timer(33,e->{app.draw(canvas,now());repaint();}).start();
    }
    static long now(){return System.nanoTime()/1000000;}
    private void key(KeyEvent e,boolean down){
        int code=e.getKeyCode();
        if(down&&!held.add(code))return;
        if(!down)held.remove(code);
        if(code==KeyEvent.VK_ESCAPE||code==KeyEvent.VK_P){if(down){paused=!paused;if(paused)app.pause(now());else app.resume(now());}return;}
        String a=switch(code){
            case KeyEvent.VK_UP,KeyEvent.VK_W->"move.up";case KeyEvent.VK_RIGHT,KeyEvent.VK_D->"move.right";
            case KeyEvent.VK_DOWN,KeyEvent.VK_S->"move.down";case KeyEvent.VK_LEFT,KeyEvent.VK_A->"move.left";
            case KeyEvent.VK_ENTER,KeyEvent.VK_SPACE->"confirm";default->null;};
        if(a==null)return;
        if(down)app.onKeyDown(a,now());else app.onKeyUp(a,now());
    }
    @Override protected void paintComponent(Graphics graphics){
        super.paintComponent(graphics);Graphics2D g=(Graphics2D)graphics.create();
        double scale=Math.min(getWidth()/1280.0,getHeight()/720.0);
        g.translate((getWidth()-1280*scale)/2,(getHeight()-720*scale)/2);g.scale(scale,scale);g.drawImage(canvas.image,0,0,null);g.dispose();
    }
    static final class DesktopContext implements AppContext {
        final Preferences prefs=Preferences.userRoot().node("tv/wanban/cavetreasure");int best=read();
        private int read(){try{return Math.max(0,prefs.getInt("best",0));}catch(RuntimeException e){return 0;}}
        public int designWidth(){return 1280;}public int designHeight(){return 720;}
        public InputStream openAsset(String p)throws IOException{throw new FileNotFoundException(p);}
        public String saveGet(String k){return null;}public void savePut(String k,String v){}public void saveRemove(String k){}
        public int bestScore(){return best;}
        public void submitScore(int score){if(score<=best)return;best=score;try{prefs.putInt("best",score);prefs.flush();}catch(Exception ignored){}}
        public void playAudio(String p){}
    }
    public static void main(String[] args){
        if(args.length>0&&"--smoke-test".equals(args[0])){
            CaveTreasureApp game=new CaveTreasureApp(new DesktopContext());game.start(now());
            game.onKeyDown("confirm",now());game.onKeyUp("confirm",now());
            game.onKeyDown("move.down",now());game.onKeyUp("move.down",now());game.draw(new Canvas(),now());
            if(game.engine.remaining!=39||game.engine.y!=5)throw new AssertionError("Packaged desktop input/render failed");
            System.out.println("Packaged desktop smoke test passed");return;
        }
        SwingUtilities.invokeLater(()->{
        JFrame frame=new JFrame("矿洞探宝 v0.2.2 · 随机矿洞与可选委托 · 方向键 / WASD · Enter / 空格确认 · Esc 暂停");
        CaveTreasureDesktop panel=new CaveTreasureDesktop();frame.setContentPane(panel);frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.pack();frame.setMinimumSize(new Dimension(960,570));frame.setLocationRelativeTo(null);frame.setVisible(true);panel.requestFocusInWindow();
        frame.addWindowListener(new WindowAdapter(){@Override public void windowClosing(WindowEvent e){panel.app.stop();}});
    });}
}
