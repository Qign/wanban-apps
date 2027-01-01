package android.graphics;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;
import tv.wanban.apps.memorywarehouse.MemoryWarehouseApp;
import tv.wanban.sdk.*;

/** Desktop preview uses the exact app and input callbacks. Never included in the WBA. */
public final class MemoryWarehouseDesktop extends JPanel {
    private final Canvas canvas = new Canvas();
    private final DesktopContext context = new DesktopContext(false);
    private final MemoryWarehouseApp app = new MemoryWarehouseApp(context);
    private final Set<Integer> held = new HashSet<>();
    private boolean paused, showingMenu;

    MemoryWarehouseDesktop() {
        app.start(now()); setPreferredSize(new Dimension(1280, 720)); setBackground(new Color(0x101a20)); setFocusable(true);
        addKeyListener(new KeyAdapter() {
            public void keyPressed(KeyEvent event) { key(event, true); }
            public void keyReleased(KeyEvent event) { key(event, false); }
        });
        addFocusListener(new FocusAdapter() { public void focusLost(FocusEvent event) { held.clear(); app.releaseInputs(); } });
        new javax.swing.Timer(33, event -> { app.draw(canvas, now()); repaint(); }).start();
    }
    static long now() { return System.nanoTime() / 1000000; }
    private void key(KeyEvent event, boolean down) {
        int code = event.getKeyCode();
        if (down && !held.add(code)) return;
        if (!down) held.remove(code);
        if (code == KeyEvent.VK_ESCAPE || code == KeyEvent.VK_P) { if (down && !showingMenu) menu(); return; }
        String action;
        switch (code) {
            case KeyEvent.VK_UP: case KeyEvent.VK_W: action = "move.up"; break;
            case KeyEvent.VK_DOWN: case KeyEvent.VK_S: action = "move.down"; break;
            case KeyEvent.VK_LEFT: case KeyEvent.VK_A: action = "move.left"; break;
            case KeyEvent.VK_RIGHT: case KeyEvent.VK_D: action = "move.right"; break;
            case KeyEvent.VK_ENTER: case KeyEvent.VK_SPACE: action = "confirm"; break;
            case KeyEvent.VK_M: action = "menu"; break;
            default: return;
        }
        if (paused) return;
        if (down) app.onKeyDown(action, now()); else app.onKeyUp(action, now());
    }
    private void menu() {
        showingMenu = paused = true; held.clear(); app.pause(now());
        while (true) {
            PauseAction[] actions = context.actions;
            String[] labels = new String[actions.length + 1]; labels[0] = "继续";
            for (int i = 0; i < actions.length; i++) labels[i + 1] = actions[i].label + (actions[i].enabled ? "" : "（当前不可用）");
            int selected = JOptionPane.showOptionDialog(this, "进度已经保存", "记忆仓库 · 暂停", JOptionPane.DEFAULT_OPTION,
                    JOptionPane.PLAIN_MESSAGE, null, labels, labels[0]);
            if (selected <= 0) break;
            PauseAction item = actions[selected - 1];
            if (item.enabled && context.callback != null) context.callback.onResult(item.id, null);
        }
        paused = showingMenu = false; held.clear(); app.resume(now()); requestFocusInWindow();
    }
    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics); Graphics2D g = (Graphics2D) graphics.create();
        double scale = Math.min(getWidth() / 1280.0, getHeight() / 720.0);
        g.translate((getWidth() - 1280 * scale) / 2, (getHeight() - 720 * scale) / 2); g.scale(scale, scale);
        g.drawImage(canvas.image, 0, 0, null); g.dispose();
    }
    static final class DesktopContext implements AppContext {
        final Properties saves = new Properties(); final java.nio.file.Path file;
        PauseAction[] actions = new PauseAction[0]; AppCallback<String> callback;
        DesktopContext(boolean smoke) {
            java.nio.file.Path location = null;
            if (!smoke) try {
                java.nio.file.Path jar = java.nio.file.Path.of(MemoryWarehouseDesktop.class.getProtectionDomain().getCodeSource().getLocation().toURI());
                location = (Files.isDirectory(jar) ? jar : jar.getParent()).resolve("记忆仓库-桌面试玩存档-v0.2.0.properties");
                if (Files.exists(location)) try (InputStream in = Files.newInputStream(location)) { saves.load(in); }
            } catch (Exception error) { System.err.println("Desktop save unavailable: " + error.getClass().getSimpleName()); }
            file = location;
        }
        private void flush() {
            if (file == null) return;
            try (OutputStream out = Files.newOutputStream(file)) { saves.store(out, "MemoryWarehouse desktop preview"); }
            catch (IOException error) { System.err.println("Desktop save failed: " + error.getClass().getSimpleName()); }
        }
        public int designWidth() { return 1280; } public int designHeight() { return 720; }
        public InputStream openAsset(String name) throws IOException { throw new FileNotFoundException(name); }
        public String saveGet(String key) { return saves.getProperty(key); }
        public void savePut(String key, String value) { saves.setProperty(key, value); flush(); }
        public void saveRemove(String key) { saves.remove(key); flush(); }
        public int bestScore() { try { return Integer.parseInt(saves.getProperty("best", "0")); } catch (NumberFormatException error) { return 0; } }
        public void submitScore(int value) { if (value > bestScore()) savePut("best", Integer.toString(value)); }
        public void playAudio(String name) { }
        public boolean canIUse(String capability) { return capability.equals("save") || capability.equals("pause.menu") || capability.equals("ui"); }
        public void setPauseActions(PauseAction[] actions, int columns, AppCallback<String> callback) { this.actions = actions; this.callback = callback; }
        public void showMessage(String title, String message) { JOptionPane.showMessageDialog(null, message, title, JOptionPane.PLAIN_MESSAGE); }
    }
    public static void main(String[] args) {
        if (args.length > 0 && args[0].equals("--smoke-test")) {
            DesktopContext context = new DesktopContext(true); MemoryWarehouseApp app = new MemoryWarehouseApp(context);
            app.start(now()); app.onKeyDown("confirm", now()); app.onKeyUp("confirm", now());
            app.onKeyDown("confirm", now()); app.onKeyUp("confirm", now()); app.draw(new Canvas(), now());
            if (context.saveGet("memory020.round") == null) throw new AssertionError("Packaged app input/save failed");
            app.stop(); System.out.println("Packaged desktop smoke test passed"); return;
        }
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("记忆仓库 v0.2.0 · 方向键 / WASD 选择 · Enter 确认 · M 说明 · Esc 暂停");
            MemoryWarehouseDesktop panel = new MemoryWarehouseDesktop(); frame.setContentPane(panel);
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE); frame.pack(); frame.setMinimumSize(new Dimension(960, 570));
            frame.setLocationRelativeTo(null); frame.setVisible(true); panel.requestFocusInWindow();
            frame.addWindowListener(new WindowAdapter() { public void windowClosing(WindowEvent event) { panel.app.stop(); } });
        });
    }
}
