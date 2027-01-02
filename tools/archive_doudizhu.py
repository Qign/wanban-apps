#!/usr/bin/env python3
"""Archive reviewed sources, reports and launch helper, preserving older contents."""
import hashlib
import io
import json
from pathlib import Path
import zipfile

ROOT=Path(__file__).resolve().parents[1]
FORMAL=Path('D:/AI/Codex/wanban/design/斗地主')
def preserve(path,data):
    original=path;revision=2
    while path.exists() and path.read_bytes()!=data:
        path=original.with_name(original.stem+f'-r{revision}'+original.suffix);revision+=1
    if not path.exists():path.write_bytes(data)
    assert path.read_bytes()==data
    return path
def main():
    test=json.loads((ROOT/'build/doudizhu-check/test-report.json').read_text(encoding='utf-8'))
    package=json.loads((ROOT/'build/doudizhu-package/package-report.json').read_text(encoding='utf-8'))
    jar=Path(test['desktop_jar']);wba=Path(package['package'])
    assert jar.is_file() and wba.is_file()
    assert hashlib.sha256(wba.read_bytes()).hexdigest()==package['sha256']
    report=preserve(FORMAL/'斗地主-验证数据-v0.1.0.json',(json.dumps({'test':test,'package':package},ensure_ascii=False,indent=2)+'\n').encode('utf-8'))
    launch=('@echo off\nchcp 65001 >nul\nsetlocal\nset "DDZ_JAVA=javaw.exe"\n'
            'if defined JAVA_HOME if exist "%JAVA_HOME%\\bin\\javaw.exe" set "DDZ_JAVA=%JAVA_HOME%\\bin\\javaw.exe"\n'
            'start "" "%DDZ_JAVA%" -jar "%~dp0'+jar.name+'"\nendlocal\n')
    launcher=preserve(FORMAL/'斗地主-启动试玩-v0.1.0.cmd',launch.replace('\n','\r\n').encode('utf-8'))
    paths=sorted(p for p in (ROOT/'src/apps/doudizhu').rglob('*') if p.is_file() and 'build' not in p.relative_to(ROOT/'src/apps/doudizhu').parts)
    paths += [ROOT/p for p in ['tools/tests/DouDizhuChecks.java','tools/tests/test_doudizhu.py','tools/tests/test_frozenwinter.py',
              'tools/tests/check_memorywarehouse_package.py','tools/desktop/DouDizhuDesktop.java','tools/build_doudizhu_review.py','tools/archive_doudizhu.py','tools/pack.py']]
    paths += sorted((ROOT/'sdk/src/main/java').rglob('*.java'))
    stream=io.BytesIO()
    with zipfile.ZipFile(stream,'w',zipfile.ZIP_DEFLATED) as z:
        for path in paths:
            info=zipfile.ZipInfo(path.relative_to(ROOT).as_posix(),(2027,1,1,0,0,0));info.compress_type=zipfile.ZIP_DEFLATED;z.writestr(info,path.read_bytes())
        info=zipfile.ZipInfo('构建说明.txt',(2027,1,1,0,0,0));info.compress_type=zipfile.ZIP_DEFLATED
        z.writestr(info,('归档自 D:/AI/wanban-apps。将 src/apps/doudizhu 接入现有玩伴分发仓库并在 settings.gradle.kts 添加 include(":apps:doudizhu") 并设置 project(":apps:doudizhu").projectDir = file("src/apps/doudizhu")。'
                        '工程依赖宿主 SDK，使用 compileOnly；归档中的 SDK 源码仅供编译参考，不应打入 DEX。测试与桌面适配器不进入 WBA。'
                        '构建命令和已验证范围见 src/apps/doudizhu/README.md。').encode('utf-8'))
    source=preserve(FORMAL/'斗地主-源码与验证工具-v0.1.0.zip',stream.getvalue())
    md=f'''# 斗地主 0.1.0 · 开发与验证

状态：本地可试玩，尚未发布市场，未连接电视或手机实测。

## 试玩与工程

- 双击启动：[启动桌面试玩](./{launcher.name})，或运行 `java -jar "{jar.name}"`（JDK 17）。
- [桌面试玩 JAR](./{jar.name})、[小应用 WBA](./{wba.name})、[源码与验证工具](./{source.name})、[验证数据](./{report.name})。
- 生产工程：`D:/AI/wanban-apps/src/apps/doudizhu/`。
- 官方 ID：`tv.wanban.doudizhu`；入口：`tv.wanban.apps.doudizhu.DouDizhuApp`；版本：`0.1.0`。

## 已完成

离线一人对两名标准电脑，经典随机对局，1／2／3 分叫地主。完整牌型、两次不出恢复领出、炸弹和春天计分、本地战绩、自动存档及明确的续玩入口均已实现。

标准电脑采用有上限的拆牌规划、牌型完整性评分、控制牌保留和农民协作；只接收自己的手牌及公开信息。每次决策在宿主后台任务中执行，暂停不推进对局，旧局迟到结果不会作用到新局。

遥控器可完成全部操作。触屏支持点选、滑动范围预览、反向缩小范围及取消恢复；出牌仍需明确提交。提示可循环，整组用于选择当前焦点的同点数牌。

暖灰牌面 `#B8B3A0`，深墨色和暗红花色；花色为原生矢量。游戏使用完整画布，不自绘暂停入口、不预留右下角菜单区。玩法说明与战绩使用宿主可配置暂停按钮。

## 已执行验证

- Java 规则、策略、输入和存档：**{test['assertions']:,} 项断言通过**。
- 30 局标准电脑自对弈完成，逐步检查牌守恒、合法动作与存档往返。
- 36 局固定种子轮换座位的简单策略对照，标准策略所属阵营胜 24 局。样本仅用于回归，不代表真人胜率或已完成难度校准。
- 8 局通过实际应用入口驱动的完整对局，覆盖后台计算、玩家提交与结算保存。
- 覆盖全部牌型、子集候选完整性、隐藏手牌隔离、叫分、春天／反春天、触屏取消、遥控器混用、暂停中回调、重开迟到结果、续局与结算去重。
- Android `assembleRelease` 和 `lintRelease` 通过，Lint 报告为 `No issues found.`。
- 桌面 JAR 独立启动／保存冒烟检查通过。
- WBA 已核对宿主 **0.5.6.6 实际 Release APK** 的 SDK 类型、方法和字段；不包含 SDK 定义、桌面类或测试类。
- WBA：**{package['size']:,} 字节**；SHA-256：`{package['sha256']}`。
- 打包未修改市场索引，没有执行发布。
- 按知识库 `wanban-apps-dev` 技能执行包后检查：主分类为 `board-card`，简介／操作说明／首版说明分开；工程、WBA 和隔离的本地验收索引一致，0 错误、0 警告。实际发布索引尚无本应用条目，未将本地验收标为已发布。

桌面采样 {test['decisions']} 次策略决策，平均 {test['decision_mean_ms']:.3f} ms，最大 {test['decision_max_ms']:.3f} ms；这些是桌面数据，不能推定电视性能。

## 运行预览

同目录 `斗地主-运行预览-v0.1.0/` 是生产代码经桌面图形适配器绘制的 1280×720 画面。初稿和后续修订均保留，修订用 `-v2` 等后缀区分。它们不是设备截图。

## 尚待真机确认

本机 ADB 设备列表为空，未进行电视或手机上的安装、连续游玩、帧耗、牌面亮度、观看距离可读性或宿主手势实测。标准档强度还需真人试玩，颜色和触屏命中范围也应随设备反馈调整。首版没有加入音效、语音、其他难度和残局。

## 交接单

| 项目 | 值 |
| --- | --- |
| 名称／类型 | 斗地主／game／DEX |
| ID／版本 | tv.wanban.doudizhu／0.1.0 |
| entry | tv.wanban.apps.doudizhu.DouDizhuApp |
| 动作 | move.left/right/up/down、confirm；返回不消费，交宿主暂停 |
| 指针 | drag；pointer.down/move/up；取消走 releaseInputs |
| 能力 | input.dpad、save、pause、pause.menu、ui、tasks |
| 资源 | 原生 Canvas；无音频或位图素材 |
| 存档 | doudizhu.v1；整局和累计统计同一快照，支持校验与显式继续 |
| 首版规则 | 按 v0.1 设计稿；飞机附件、四带二等取舍见工程 README 和宿主说明 |
| 发布状态 | 仅本地审阅包，未发布 |

复现命令见源码归档中 `src/apps/doudizhu/README.md`。源码归档包含桌面验证所需的共享适配器源；这些工具不属于运行包。
'''
    doc=preserve(FORMAL/'斗地主-开发与验证-v0.1.0.md',md.encode('utf-8'))
    print(json.dumps({'launcher':str(launcher),'source':str(source),'report':str(report),'document':str(doc),'jar':str(jar),'wba':str(wba)},ensure_ascii=False,indent=2))
if __name__=='__main__':main()
