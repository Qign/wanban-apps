package android.graphics;

import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.file.*;
import java.util.Properties;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.*;
import tv.wanban.apps.doudizhu.DouDizhuApp;
import tv.wanban.sdk.*;
import tv.wanban.sdk.InputEvent;

/** Desktop-only host adapter. Runs the production app, not a second game implementation. */
public final class DouDizhuDesktop extends JPanel {
    private final Canvas canvas=new Canvas();
    private final DesktopContext context=new DesktopContext(false);
    private final DouDizhuApp app=new DouDizhuApp(context);
    private final Set<Integer> held=new HashSet<Integer>();
    private boolean menu;
    private final javax.swing.Timer timer;
    DouDizhuDesktop(){
        setPreferredSize(new Dimension(1280,720));setBackground(new Color(0x23433c));setFocusable(true);app.start(now());
        addKeyListener(new KeyAdapter(){
            public void keyPressed(KeyEvent e){key(e,true);}public void keyReleased(KeyEvent e){key(e,false);}
        });
        addFocusListener(new FocusAdapter(){public void focusLost(FocusEvent e){held.clear();app.releaseInputs();}});
        MouseAdapter mouse=new MouseAdapter(){
            public void mousePressed(MouseEvent e){pointer(e,"pointer.down",InputEvent.DOWN);}
            public void mouseDragged(MouseEvent e){pointer(e,"pointer.move",InputEvent.AXIS);}
            public void mouseReleased(MouseEvent e){pointer(e,"pointer.up",InputEvent.UP);}
        };addMouseListener(mouse);addMouseMotionListener(mouse);
        timer=new javax.swing.Timer(33,e->{if(!menu)app.draw(canvas,now());repaint();});timer.start();
    }
    static long now(){return System.nanoTime()/1000000;}
    private void key(KeyEvent e,boolean down){
        int code=e.getKeyCode();
        if(down&&!held.add(code)&&code!=KeyEvent.VK_LEFT&&code!=KeyEvent.VK_RIGHT)return;if(!down)held.remove(code);
        if(code==KeyEvent.VK_ESCAPE||code==KeyEvent.VK_P){if(down&&!menu)pauseMenu();return;}
        String action;switch(code){
            case KeyEvent.VK_LEFT:case KeyEvent.VK_A:action="move.left";break;
            case KeyEvent.VK_RIGHT:case KeyEvent.VK_D:action="move.right";break;
            case KeyEvent.VK_UP:case KeyEvent.VK_W:action="move.up";break;
            case KeyEvent.VK_DOWN:case KeyEvent.VK_S:action="move.down";break;
            case KeyEvent.VK_ENTER:case KeyEvent.VK_SPACE:action="confirm";break;default:return;
        }
        if(!menu)app.onInput(InputEvent.key(action,down?InputEvent.DOWN:InputEvent.UP,"keyboard",now()));
    }
    private void pointer(MouseEvent e,String action,int phase){
        if(menu)return;requestFocusInWindow();double scale=Math.min(getWidth()/1280.0,getHeight()/720.0);
        float x=(float)((e.getX()-(getWidth()-1280*scale)/2)/scale),y=(float)((e.getY()-(getHeight()-720*scale)/2)/scale);
        app.onInput(InputEvent.pointer(action,phase,"mouse",x,y,now()));
    }
    private void pauseMenu(){
        menu=true;held.clear();app.pause(now());
        while(true){
            PauseAction[] actions=context.actions;String[] choices=new String[actions.length+3];
            choices[0]="继续";choices[1]="重新开始";choices[2]="返回首页";for(int i=0;i<actions.length;i++)choices[i+3]=actions[i].label;
            int hit=JOptionPane.showOptionDialog(this,"本局已经自动保存","斗地主 · 宿主暂停面板（桌面模拟）",JOptionPane.DEFAULT_OPTION,JOptionPane.PLAIN_MESSAGE,null,choices,choices[0]);
            if(hit<=0)break;
            if(hit==1){int confirm=JOptionPane.showConfirmDialog(this,"放弃当前对局并回到准备页？","重新开始",JOptionPane.OK_CANCEL_OPTION);
                if(confirm==JOptionPane.OK_OPTION){String blob=context.saveGet("doudizhu.v1");if(blob!=null)context.savePut("doudizhu.v1",blob.split("#",-1)[0]+"#");app.stop();app.start(now());break;}}
            else if(hit==2){app.stop();app.start(now());break;}
            else if(actions[hit-3].enabled&&context.callback!=null)context.callback.onResult(actions[hit-3].id,null);
        }menu=false;app.resume(now());requestFocusInWindow();
    }
    @Override protected void paintComponent(Graphics graphics){
        super.paintComponent(graphics);Graphics2D g=(Graphics2D)graphics.create();double scale=Math.min(getWidth()/1280.0,getHeight()/720.0);
        g.translate((getWidth()-1280*scale)/2,(getHeight()-720*scale)/2);g.scale(scale,scale);g.drawImage(canvas.image,0,0,null);g.dispose();
    }
    private void close(){timer.stop();app.pause(now());app.stop();context.worker.shutdownNow();}
    static final class DesktopContext implements AppContext {
        final Properties saves=new Properties();final java.nio.file.Path file;
        final ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"doudizhu-desktop-ai");t.setDaemon(true);return t;});
        PauseAction[] actions=new PauseAction[0];AppCallback<String> callback;
        DesktopContext(boolean smoke){
            java.nio.file.Path path=null;try{
                java.nio.file.Path jar=smoke?null:Paths.get(DouDizhuDesktop.class.getProtectionDomain().getCodeSource().getLocation().toURI());
                if(jar!=null){
                path=(Files.isDirectory(jar)?jar:jar.getParent()).resolve("斗地主-桌面存档-v1.properties");
                if(Files.exists(path))try(InputStream in=Files.newInputStream(path)){saves.load(in);}
                }
            }catch(Exception e){System.err.println("Save read failed: "+e.getClass().getSimpleName());}file=path;
        }
        private void flush(){if(file==null)return;try(OutputStream out=Files.newOutputStream(file)){saves.store(out,"DouDizhu desktop saves");}catch(IOException e){System.err.println("Save write failed: "+e.getMessage());}}
        public int designWidth(){return 1280;}public int designHeight(){return 720;}
        public InputStream openAsset(String s)throws IOException{throw new FileNotFoundException(s);}
        public String saveGet(String key){return saves.getProperty(key);}public void savePut(String key,String value){saves.setProperty(key,value);flush();}
        public void saveRemove(String key){saves.remove(key);flush();}public int bestScore(){return 0;}public void submitScore(int n){}public void playAudio(String name){}
        public boolean canIUse(String s){return s.equals("tasks")||s.equals("save")||s.equals("ui")||s.equals("pause.menu");}
        public AppJobs jobs(){return new AppJobs(){
            public <T> AppTask run(final Callable<T> work,final AppCallback<T> callback){
                final AtomicBoolean cancelled=new AtomicBoolean();Future<?> f=worker.submit(()->{
                    try{final T result=work.call();SwingUtilities.invokeLater(()->{if(!cancelled.get())callback.onResult(result,null);});}
                    catch(Exception e){SwingUtilities.invokeLater(()->{if(!cancelled.get())callback.onResult(null,"IO_ERROR");});}
                });return ()->{cancelled.set(true);f.cancel(true);};
            }
            public AppTask after(long ms,AppCallback<Long> cb){throw new UnsupportedOperationException();}
            public AppTask repeat(long a,long b,AppCallback<Long> cb){throw new UnsupportedOperationException();}
        };}
        public void setPauseActions(PauseAction[] a,int cols,AppCallback<String> cb){actions=a;callback=cb;}
        public void showMessage(String title,String message){JOptionPane.showMessageDialog(null,message,title,JOptionPane.PLAIN_MESSAGE);}
    }
    public static void main(String[] args){
        if(args.length>0&&args[0].equals("--smoke-test")){
            DesktopContext context=new DesktopContext(true);DouDizhuApp app=new DouDizhuApp(context);
            app.start(now());app.draw(new Canvas(),now());app.onKeyDown("confirm",now());
            if(context.saveGet("doudizhu.v1")==null)throw new AssertionError("Desktop package start/save failed");
            app.stop();context.worker.shutdownNow();System.out.println("Packaged desktop smoke test passed");return;
        }
        SwingUtilities.invokeLater(()->{JFrame frame=new JFrame("斗地主 0.1.0 · 鼠标滑选 / 方向键+Enter · Esc 暂停");
            DouDizhuDesktop panel=new DouDizhuDesktop();frame.setContentPane(panel);frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            frame.pack();frame.setMinimumSize(new Dimension(960,570));frame.setLocationRelativeTo(null);frame.setVisible(true);panel.requestFocusInWindow();
            frame.addWindowListener(new WindowAdapter(){public void windowClosed(WindowEvent e){panel.close();}});});
    }
}
