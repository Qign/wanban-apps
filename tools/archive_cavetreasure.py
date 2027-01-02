"""Pack and preserve versioned playable artifacts in the game's formal directory."""
from pathlib import Path
import hashlib
import io
import json
import os
import subprocess
import sys
import zipfile

ROOT=Path(__file__).resolve().parents[1]
FORMAL=Path('D:/AI/Codex/wanban/design/矿洞探宝')
FORMAL.mkdir(parents=True,exist_ok=True)
VERSION=json.loads((ROOT/'src/apps/cavetreasure/manifest.json').read_text(encoding='utf-8'))['items'][0]['version']
report=json.loads((ROOT/'build/cavetreasure-check/test-report.json').read_text(encoding='utf-8'))
assert report['version']==VERSION
lint=ROOT/'src/apps/cavetreasure/build/reports/lint-results-release.txt'
assert lint.read_text(encoding='utf-8').strip()=='No issues found.'

def keep(path,data):
    path.parent.mkdir(parents=True,exist_ok=True);dest=path;revision=2
    while dest.exists() and dest.read_bytes()!=data:
        dest=path.with_name(path.stem+f'-r{revision}'+path.suffix);revision+=1
    if not dest.exists():dest.write_bytes(data)
    assert dest.read_bytes()==data
    return dest

wba=ROOT/f'apps/tv.wanban.cavetreasure/{VERSION}.wba'
if '--skip-pack' not in sys.argv:
    if wba.exists():raise SystemExit('Version already has a package; preserve it and use --skip-pack after verifying its source.')
    subprocess.run([sys.executable,str(ROOT/'tools/pack.py'),'--app','cavetreasure','--version',VERSION],cwd=ROOT,check=True)
assert wba.exists()

tv=keep(FORMAL/f'矿洞探宝-电视试玩-v{VERSION}.wba',wba.read_bytes())
desktop=max(FORMAL.glob(f'矿洞探宝-桌面试玩-v{VERSION}*.jar'),key=lambda p:p.stat().st_mtime_ns)
javaw=Path(os.environ.get('JAVA_HOME',''))/'bin/javaw.exe'
launcher=f'''@echo off
chcp 65001 >nul
if exist "{javaw}" (
  start "" "{javaw}" -jar "%~dp0{desktop.name}"
) else (
  java -jar "%~dp0{desktop.name}"
  if errorlevel 1 pause
)
'''.replace('\n','\r\n').encode('utf-8')
cmd=keep(FORMAL/f'矿洞探宝-启动桌面试玩-v{VERSION}.cmd',launcher)
doc=f'''# 矿洞探宝 v{VERSION} · 暖色格道与可选委托

双击“{cmd.name}”运行，启动同目录“{desktop.name}”。桌面试玩需要 Java 17；电视使用 WBA，由玩伴宿主运行。

## 本次升级

- 偏暗暖色沙土方格可走，每格一步、保留边线和格间缝隙；深色整片岩壁禁行。黄色带“炸”字岩块可爆破；裂缝仍可走，到标示剩余次数时封死；已塌方路口显示碎石和粗叉号。
- 每局一个可选委托：两金块 +120、三金块 +200、两翡翠 +200、一红宝石 +100、金块加翡翠 +140、翡翠加红宝石 +180。只投放本图可在行动与背包限制内、不依赖炸药完成的目标。
- 采齐只提示“待带出”，安全撤离才领取奖励；失败奖励为零，未完成不扣分。奖励不占背包，带出总分 = 宝物 + 委托，计入最高分。
- 原图重试保持地图和委托，清空进度；新版继续读取原应用 ID 的最高分。
- 沿用每趟随机地图、40 次行动、6 格背包、1 包炸药。回程寻路与动态文案改为状态变化时更新，图形坐标和路径复用。

## 操作

方向键 / WASD 逐格移动；Enter / 空格（电视 OK）挖脚下宝物，面向黄色岩块时消耗炸药。走回青绿色入口自动撤离，最后一次合法行动到家也成功。结算 OK 换新图，↑ 原图重试，← 首页。桌面 Esc / P 暂停、失焦自动暂停；电视返回交给宿主暂停。

移动、挖宝、爆破通常消耗 1 次，碎石每次经过消耗 3 次；思考、撞墙、空挖和背包不足不扣行动。金块 80 / 1 格、翡翠 190 / 2 格、红宝石 420 / 3 格，不能丢弃。裂缝分别在剩余 18、10 次时封死。回程提示包含碎石和未来封路，不预先使用炸药。

## 验证与局限

{report['assertions']:,} 项断言通过；512 张图与全部 512 个选中委托逐步回放可安全交付，六类目标均覆盖，150 局随机操作、20 次暂停复位、原图重试与输入去重通过。集齐未撤离不领奖、失败不领奖、未完成不扣分、最后一步领奖和最高分仅提交一次已覆盖。

桌面 JAR 启动自检、Android Release 与 Lint（无问题）通过，另以分发仓库原始 SDK v1 编译并跑完全套回归。未连接电视；电视遥控器、手柄、真实暂停面板、跨版本最高分落盘和连续三分钟帧耗 / GC 仍待实机验收。桌面预览不是电视截图。

分发结果以同目录“矿洞探宝-发布记录-v{VERSION}.md”为准。WBA 不更新宿主 APK。

## 文件

- {desktop.name}：桌面试玩。
- {tv.name}：电视 WBA。
- 矿洞探宝-源码与回归-v{VERSION}.zip：源码、原始已发布 SDK v1、构建和回归脚本、交接单。
- 矿洞探宝-运行预览-v{VERSION}/：六类委托、待带出、交付、失败和封路预览；同名变化以修订后缀保留。
- 矿洞探宝-交接与验收-v{VERSION}.md：按 F-01 交接与性能记录。

复现：python tools/tests/test_cavetreasure.py。
电视构建：gradlew.bat :apps:cavetreasure:assembleRelease :apps:cavetreasure:lintRelease。
版本按末尾号递增，旧版正式文件保留。
'''
notes=keep(FORMAL/f'矿洞探宝-试玩说明-v{VERSION}.md',doc.encode('utf-8'))
handoff_text=f'''# 矿洞探宝 {VERSION} · F-01 交接与验收

应用 ID：tv.wanban.cavetreasure（沿用团队官方应用身份）；名称：矿洞探宝；版本：{VERSION}。
入口：tv.wanban.apps.cavetreasure.CaveTreasureApp。单个 public GameApp，AppContext 构造，Java 8 语法 / minSdk 26 / compileSdk 35 / SDK v1 / 清单 v2。
源文件：CaveEngine.java、CaveMap.java、CaveCommission.java、CaveRenderer.java、CaveTreasureApp.java。
素材：无；Canvas 矢量，无音频、第三方库、网络、位图或额外 dex。SDK compileOnly，包内不含 SDK。
简介、操作、更新说明和 puzzle 分类见工程 manifest.json；图标与封面省略，使用宿主默认展示。

## 交互与能力

actions：move.up / move.down / move.left / move.right / confirm；repeat：空数组。confirm 标签：挖宝 / 炸开岩块。
单人，方向与 OK 完成全部操作；不使用 secondary、cancel、menu 或 pointer。backPolicy=hall，返回由宿主统一暂停；无自绘玩法操作面板。桌面仅适配 Esc/P 暂停。
capabilities：input.dpad、bestscore、pause。每次实体按下仅行动一次；releaseInputs / pause / resume / stop 清除按住状态，不依赖配对 UP。不使用设备身份或异步服务。
旧版 SDK 无 onInput / releaseInputs 默认方法时仍能编译；宿主可走旧按键回调。最高分仅成功撤离后提交一次；不在 draw 写入或在 stop 依赖关闭的上下文保存。

## 已测 / 待测 / 不适用

- 已测：{report['assertions']:,} 项桌面 JVM 断言，512 种地图 / 宝物安排，512 个委托实际交付回放，六类委托、奖励边界、重试、输入连发、暂停复位 20 次、150 局随机操作、独立回程算法比对、桌面 JAR 自检。
- 已测：Android Release、Lint 无问题；已发布原始 SDK v1 全套兼容回归。DEX 结构、entry、SDK 未打入、包体与清单校验随打包检查。
- 待测：真实电视 / Android 版本与型号、三分钟游玩、真实遥控器与手柄 / 手机手柄、宿主暂停 / 重开 / 回大厅、解绑 / 重连、杀进程最高分与升级沿用、卸载清档。
- 不适用：network、audio、files、save、toast、tasks、players、pause.menu 与弹窗交互。

## 性能与体积记录（F-01 §7.10）

设备型号 / Android 版本：未连接实机；桌面 Windows + JDK 17 逻辑与预览测试。
入口耗时：未测量实机。平均帧耗 / 最差帧（三分钟）：未测量实机。持续 GC：未观察实机。
位图常驻：0 MB（游戏不创建位图；桌面兼容层不进入 WBA）。
WBA：{tv.stat().st_size:,} 字节。电视三分钟掉帧 / 卡顿：待测。
绘制复用 Paint / Path / RectF 与图形顶点，输入 / 状态变化时更新文案与回程；正常静止帧不重复寻路或构造动态字符串，不将桌面结果视为电视性能验收。

本交接依据用户指定的 F-01 内部指南，不外发该指南正文；分发授权来自本次“帮我分发下小应用”。本次只分发矿洞探宝，不携带工作区其他小应用或 SDK 开发改动。
'''
handoff=keep(FORMAL/f'矿洞探宝-交接与验收-v{VERSION}.md',handoff_text.encode('utf-8'))
report.update(commission_deliveries=512,commission_types=6,pause_resume_cycles=20,published_sdk_v1_compatible=True,android_release=True,android_lint='No issues found.',tv_hardware_tested=False)
verification=keep(FORMAL/f'矿洞探宝-验证记录-v{VERSION}.json',(json.dumps(report,ensure_ascii=False,indent=2)+'\n').encode('utf-8'))
buffer=io.BytesIO()
with zipfile.ZipFile(buffer,'w',zipfile.ZIP_DEFLATED) as z:
    def add(name,data):
        info=zipfile.ZipInfo(name,(2027,1,1,0,0,0));info.compress_type=zipfile.ZIP_DEFLATED;z.writestr(info,data)
    files=list((ROOT/'src/apps/cavetreasure/src').rglob('*.java'))
    files += [ROOT/p for p in [
        'src/apps/cavetreasure/README.md','src/apps/cavetreasure/build.gradle.kts','src/apps/cavetreasure/manifest.json',
        'sdk/build.gradle.kts','build.gradle.kts','gradle.properties','gradlew','gradlew.bat',
        'gradle/wrapper/gradle-wrapper.jar','gradle/wrapper/gradle-wrapper.properties',
        'tools/tests/CaveTreasureChecks.java','tools/tests/test_cavetreasure.py','tools/tests/test_frozenwinter.py',
        'tools/desktop/CaveTreasureDesktop.java','tools/pack.py','tools/archive_cavetreasure.py']]
    for p in sorted(files):add(p.relative_to(ROOT).as_posix(),p.read_bytes())
    for name in subprocess.check_output(['git','ls-tree','-r','--name-only','HEAD','sdk/src/main/java'],cwd=ROOT,text=True).splitlines():
        if name.endswith('.java'):add(name,subprocess.check_output(['git','show','HEAD:'+name],cwd=ROOT))
    add('HANDOFF.md',handoff_text.encode('utf-8'))
    settings=(ROOT/'settings.gradle.kts').read_text(encoding='utf-8').split('include(":sdk")')[0]
    add('settings.gradle.kts',(settings+'include(":sdk")\ninclude(":apps:cavetreasure")\nproject(":apps:cavetreasure").projectDir = file("src/apps/cavetreasure")\n').encode('utf-8'))
    add('README-试玩说明.md',doc.encode('utf-8'))
source=keep(FORMAL/f'矿洞探宝-源码与回归-v{VERSION}.zip',buffer.getvalue())
with zipfile.ZipFile(source) as z:assert z.testzip() is None
with zipfile.ZipFile(tv) as z:
    assert z.testzip() is None
    entry=json.loads(z.read('manifest.json'))['items'][0]
    assert entry['id']=='tv.wanban.cavetreasure' and entry['version']==VERSION
row=next(i for i in json.loads((ROOT/'sources/apps/index.json').read_text(encoding='utf-8'))['items'] if i['id']=='tv.wanban.cavetreasure')
assert row['sha256']==hashlib.sha256(tv.read_bytes()).hexdigest() and row['size']==tv.stat().st_size
files=[cmd,desktop,tv,source,notes,handoff,verification]
sha='\n'.join(hashlib.sha256(p.read_bytes()).hexdigest()+'  '+p.name for p in files)+'\n'
keep(FORMAL/f'矿洞探宝-SHA256-v{VERSION}.txt',sha.encode('utf-8'))
for p in files:print(str(p)+' ('+str(p.stat().st_size)+' bytes)')
