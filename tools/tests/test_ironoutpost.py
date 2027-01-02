#!/usr/bin/env python3
"""Run Iron Front rules, input, simulation and desktop-render checks (JDK 17).
Graphics adapters are test-only. Previews always stay in the formal design directory.
"""
import ast
import os
from pathlib import Path
import shutil
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / 'build/ironoutpost-check'
PREVIEW = Path(sys.argv[1]) if len(sys.argv) > 1 else Path('D:/AI/Codex/wanban/design/铁甲防线/铁甲防线-运行预览-v0.2.0')
PREVIEW = PREVIEW.resolve()
FORMAL = Path('D:/AI/Codex/wanban/design/铁甲防线').resolve()
if not PREVIEW.is_relative_to(FORMAL):
    raise SystemExit('Preview output must stay under ' + str(FORMAL))
OUT.mkdir(parents=True, exist_ok=True)
PREVIEW.mkdir(parents=True, exist_ok=True)

# Reuse the existing desktop Canvas implementation without running its game tests.
tree = ast.parse((ROOT / 'tools/tests/test_frozenwinter.py').read_text(encoding='utf-8'))
sources = next(ast.literal_eval(n.value) for n in tree.body if isinstance(n, ast.Assign)
               and any(isinstance(t, ast.Name) and t.id == 'SOURCES' for t in n.targets))
sources = {k: v for k, v in sources.items() if k.startswith('android/graphics/')}
sources['android/graphics/Typeface.java'] = '''
package android.graphics; public final class Typeface {
 public static final int NORMAL=0,BOLD=1; public boolean serif,bold;
 public static Typeface create(String name,int style){Typeface t=new Typeface();t.serif=name.equals("serif");t.bold=style==1;return t;}
}
'''
sources['android/graphics/Canvas.java'] = sources['android/graphics/Canvas.java'].replace(
    'Font.PLAIN,(int)p.size', 'p.face!=null&&p.face.bold?Font.BOLD:Font.PLAIN,(int)p.size')
sources['android/graphics/IronOutpostDesktop.java'] = '''
package android.graphics;
import javax.swing.*;import java.awt.*;import java.awt.event.*;
import tv.wanban.apps.ironoutpost.IronOutpostGame;
/** Desktop preview only. Uses the exact production engine and renderer. */
public final class IronOutpostDesktop extends JPanel {
 final Canvas canvas=new Canvas();final IronOutpostGame game=new IronOutpostGame();boolean paused;
 IronOutpostDesktop(){
  setPreferredSize(new Dimension(1280,720));setBackground(new Color(0x101c22));setFocusable(true);
  addKeyListener(new KeyAdapter(){public void keyPressed(KeyEvent e){key(e,true);}public void keyReleased(KeyEvent e){key(e,false);}});
  addFocusListener(new FocusAdapter(){public void focusLost(FocusEvent e){paused=true;game.setHostPaused(true);}});
  new Timer(16,e->{game.draw(canvas,System.nanoTime()/1000000);repaint();}).start();
 }
 void key(KeyEvent e,boolean down){
  int code=e.getKeyCode();
  if(code==KeyEvent.VK_ESCAPE||code==KeyEvent.VK_P){if(down){paused=!paused;game.setHostPaused(paused);}return;}
  if(paused)return;String action;
  switch(code){case KeyEvent.VK_UP:case KeyEvent.VK_W:action="move.up";break;case KeyEvent.VK_RIGHT:case KeyEvent.VK_D:action="move.right";break;
   case KeyEvent.VK_DOWN:case KeyEvent.VK_S:action="move.down";break;case KeyEvent.VK_LEFT:case KeyEvent.VK_A:action="move.left";break;
   case KeyEvent.VK_ENTER:case KeyEvent.VK_SPACE:action="confirm";break;default:return;}game.onAction(action,down);
 }
 protected void paintComponent(Graphics graphics){super.paintComponent(graphics);Graphics2D g=(Graphics2D)graphics.create();
  double scale=Math.min(getWidth()/1280.0,getHeight()/720.0);g.translate((getWidth()-1280*scale)/2,(getHeight()-720*scale)/2);g.scale(scale,scale);
  g.drawImage(canvas.image,0,0,null);if(paused){g.setColor(new Color(8,20,25,225));g.fillRect(330,270,620,160);
   g.setColor(new Color(0x7de0c3));g.setFont(new Font("Microsoft YaHei",Font.BOLD,32));g.drawString("已暂停 · 按 Esc / P 继续",420,338);
   g.setColor(Color.WHITE);g.setFont(new Font("Microsoft YaHei",Font.PLAIN,20));g.drawString("桌面试玩：方向键 / WASD 移动，空格 / Enter 震荡",381,385);}g.dispose();
 }
 public static void main(String[] args){SwingUtilities.invokeLater(()->{JFrame f=new JFrame("铁甲防线 0.2.0 · 桌面试玩（Esc 暂停）");
  IronOutpostDesktop p=new IronOutpostDesktop();f.setContentPane(p);f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);f.pack();
  f.setMinimumSize(new Dimension(960,570));f.setLocationRelativeTo(null);f.setVisible(true);p.requestFocusInWindow();});}
}
'''
files = []
for name, content in sources.items():
    p = OUT / 'src' / name
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(content, encoding='utf-8')
    files.append(str(p))
files += [str(p) for p in (ROOT / 'src/apps/ironoutpost/src/main/java').rglob('*.java')]
files += [str(p) for p in (ROOT / 'sdk/src/main/java').rglob('*.java')]
files.append(str(ROOT / 'tools/tests/IronOutpostChecks.java'))
java_bin = Path(os.environ.get('JAVA_HOME', '')) / 'bin'
javac = str(java_bin / 'javac.exe') if (java_bin / 'javac.exe').exists() else shutil.which('javac')
java = str(java_bin / 'java.exe') if (java_bin / 'java.exe').exists() else shutil.which('java')
subprocess.run([javac, '-encoding', 'UTF-8', '-d', str(OUT / 'classes'), *files], check=True)
subprocess.run([java, '-Djava.awt.headless=true', '-Dpreview.dir=' + str(PREVIEW),
                '-cp', str(OUT / 'classes'), 'tv.wanban.apps.ironoutpost.IronOutpostChecks'], check=True)
jar = str(java_bin / 'jar.exe') if (java_bin / 'jar.exe').exists() else shutil.which('jar')
jar_temp = OUT / 'iron-front-desktop.jar'
subprocess.run([jar, '--create', '--file', str(jar_temp), '--main-class',
                'android.graphics.IronOutpostDesktop', '--date=2027-01-01T00:00:00Z',
                '-C', str(OUT / 'classes'), '.'], check=True)
data = jar_temp.read_bytes()
dest = FORMAL / '铁甲防线-桌面试玩-v0.2.0.jar'
version = 2
while dest.exists() and dest.read_bytes() != data:
    dest = FORMAL / ('铁甲防线-桌面试玩-v0.2.0-r' + str(version) + '.jar')
    version += 1
if not dest.exists():
    dest.write_bytes(data)
print('Desktop playable: ' + str(dest))
print('Desktop previews: ' + str(PREVIEW))
