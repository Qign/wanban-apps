package android.graphics;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;
import tv.wanban.apps.embertrain.EmberTrainApp;
import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.InputEvent;

/** Desktop review runs the production app; these adapters never enter the WBA. */
public final class EmberTrainDesktop extends JPanel {
    private final Canvas canvas=new Canvas();
    private final Context context=new Context(true);
    private final EmberTrainApp app=new EmberTrainApp(context);
    private final Set<Integer> held=new HashSet<Integer>();
    private boolean paused,menuOpen;
    EmberTrainDesktop(){
        setPreferredSize(new Dimension(1280,720));setFocusable(true);app.start(now());
        addKeyListener(new KeyAdapter(){public void keyPressed(KeyEvent e){key(e,true);}public void keyReleased(KeyEvent e){key(e,false);}});
        MouseAdapter mouse=new MouseAdapter(){public void mousePressed(MouseEvent e){pointer(e,"pointer.down",InputEvent.DOWN);}public void mouseDragged(MouseEvent e){pointer(e,"pointer.move",InputEvent.AXIS);}public void mouseReleased(MouseEvent e){pointer(e,"pointer.up",InputEvent.UP);}};
        addMouseListener(mouse);addMouseMotionListener(mouse);
        addFocusListener(new FocusAdapter(){public void focusLost(FocusEvent e){held.clear();paused=true;app.pause(now());}public void focusGained(FocusEvent e){if(!menuOpen){paused=false;app.resume(now());}}});
        new javax.swing.Timer(16,e->{if(!paused){app.draw(canvas,now());repaint();}}).start();
    }
    static long now(){return System.nanoTime()/1000000;}
    private void key(KeyEvent e,boolean down){
        int k=e.getKeyCode();if(down&&!held.add(k))return;if(!down)held.remove(k);
        if(k==KeyEvent.VK_P){if(down)menu();return;}
        String action=k==KeyEvent.VK_UP||k==KeyEvent.VK_W?"move.up":k==KeyEvent.VK_DOWN||k==KeyEvent.VK_S?"move.down":k==KeyEvent.VK_ENTER||k==KeyEvent.VK_SPACE?"confirm":k==KeyEvent.VK_ESCAPE||k==KeyEvent.VK_BACK_SPACE?"cancel":null;
        if(action==null||paused)return;
        if(down){if(!app.onInput(InputEvent.key(action,InputEvent.DOWN,"keyboard",now()))&&action.equals("cancel"))menu();}
        else app.onInput(InputEvent.key(action,InputEvent.UP,"keyboard",now()));
    }
    private void pointer(MouseEvent e,String action,int phase){
        if(paused)return;requestFocusInWindow();double scale=Math.min(getWidth()/1280.0,getHeight()/720.0);
        float x=(float)((e.getX()-(getWidth()-1280*scale)/2)/scale),y=(float)((e.getY()-(getHeight()-720*scale)/2)/scale);
        app.onInput(InputEvent.pointer(action,phase,"mouse",x,y,now()));
    }
    private void menu(){
        if(menuOpen)return;menuOpen=true;paused=true;held.clear();app.pause(now());
        int choice=JOptionPane.showOptionDialog(this,"进度已保存。上下 / WS 选择，Enter / 空格确认；也可直接点击。\nEsc / 退格逐级返回，本站返回打开暂停。","余烬列车 · 桌面试玩暂停",JOptionPane.DEFAULT_OPTION,JOptionPane.PLAIN_MESSAGE,null,new String[]{"继续旅程","回到游戏标题"},"继续旅程");
        if(choice==1)app.start(now());app.resume(now());menuOpen=false;paused=false;requestFocusInWindow();
    }
    @Override protected void paintComponent(Graphics graphics){
        super.paintComponent(graphics);Graphics2D g=(Graphics2D)graphics.create();double scale=Math.min(getWidth()/1280.0,getHeight()/720.0);
        g.translate((getWidth()-1280*scale)/2,(getHeight()-720*scale)/2);g.scale(scale,scale);g.drawImage(canvas.image,0,0,null);g.dispose();
    }
    public static final class Context implements AppContext {
        public final Map<String,String> data=new HashMap<String,String>();
        public int writes,submits;private java.nio.file.Path file;
        public Context(boolean persist){
            if(persist)try{java.nio.file.Path origin=Paths.get(EmberTrainDesktop.class.getProtectionDomain().getCodeSource().getLocation().toURI());
                file=(Files.isDirectory(origin)?origin:origin.getParent()).resolve("余烬列车-三站旅程-桌面存档-v1.properties");
                if(Files.isRegularFile(file)){Properties p=new Properties();try(InputStream in=Files.newInputStream(file)){p.load(in);}for(String k:p.stringPropertyNames())data.put(k,p.getProperty(k));}
            }catch(Exception ex){file=null;System.err.println("桌面存档读取失败，使用临时进度："+ex.getClass().getSimpleName());}
        }
        private void flush(){
            writes++;if(file==null)return;Properties p=new Properties();p.putAll(data);java.nio.file.Path tmp=file.resolveSibling(file.getFileName()+".tmp");
            try{try(OutputStream out=Files.newOutputStream(tmp)){p.store(out,"EmberTrain desktop review only");}Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(IOException ex){System.err.println("桌面存档写入失败："+ex.getMessage());}
        }
        public int designWidth(){return 1280;}public int designHeight(){return 720;}
        public InputStream openAsset(String name)throws IOException{throw new FileNotFoundException(name);}
        public String saveGet(String key){return data.get(key);}public void savePut(String key,String value){data.put(key,value);flush();}public void saveRemove(String key){data.remove(key);flush();}
        public int bestScore(){try{return Integer.parseInt(data.getOrDefault("best","0"));}catch(NumberFormatException ex){return 0;}}
        public void submitScore(int value){submits++;if(value>bestScore())savePut("best",Integer.toString(value));}
        public void playAudio(String name){}public boolean canIUse(String name){return name.equals("save")||name.equals("bestscore");}
    }
    public static void main(String[] args){
        if(args.length>0&&args[0].equals("--smoke-test")){Context c=new Context(false);EmberTrainApp a=new EmberTrainApp(c);a.start(0);a.draw(new Canvas(),16);a.pause(17);a.resume(18);a.stop();System.out.println("EmberTrain desktop smoke passed");return;}
        SwingUtilities.invokeLater(()->{EmberTrainDesktop panel=new EmberTrainDesktop();JFrame frame=new JFrame("余烬列车 0.1.4 · 三站旅程本地试玩 · 方向+Enter / 点击 / Esc暂停");
            frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);frame.addWindowListener(new WindowAdapter(){public void windowClosed(WindowEvent e){panel.app.stop();System.exit(0);}});frame.setContentPane(panel);frame.pack();frame.setLocationRelativeTo(null);frame.setVisible(true);panel.requestFocusInWindow();});
    }
}
