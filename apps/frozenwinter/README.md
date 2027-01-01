# 关山争雄 0.2.0

延续 `tv.wanban.frozenwinter`，从《残冬争霸》0.1.3升级。只发布小应用渠道，不需要重发宿主。定稿与设计导出正式目录为 `D:/AI/Codex/wanban/design/关山争雄/`，源文件 `关山争雄-UI风格探索-v5.figcraft`；正式运行预览在 `关山争雄-0.2.0-预览-v3/`。v1、v2预览是过程中保留的历史版本。

## 对局与操作

- 首页左右切换速战／常规，向下切换西关起兵／南营集结／东岸突围，向上打开手册，OK出征。
- 速战：十回合自动比较城数、总兵力；完全相同则平局。
- 常规：完整第十回合后，即第十一回合起，可在菜单选择“按战况结算”，也可继续战斗。约十分钟是体验目标，未作实测承诺。
- 两种模式均以控制8城提前获胜；我军失去全部据点则失败。
- 地图OK选择己城，进入侧栏：进攻、调兵、补兵、结束回合。前两项退出侧栏后用方向键选相邻目标，再OK选择战术或数量。返回取消；菜单暂停。结束回合、换局和主动结算均另行确认。
- 城池、势力与线路为玩法压缩示意；第二主题塞上争垒尚未开放。

资源名称改为军资／军粮，据点类型为粮仓／军营／关隘；收入、战术克制、原城留兵、冰道和联盟延续原有规则。底层字段保留旧名，避免无关规则重写。此模块原本没有持久化对局存档，本版不新增存档能力。

## 原生矢量素材

`VectorArt` 通过 `AppContext.openAsset` 读取 `art/guanshan-home-v1.gsv.gz`，使用 Android自带 Path、Paint、LinearGradient绘制，无SVG依赖。格式为gzip压缩的大端流：GSV1魔数、指令数、形状（矩形／椭圆／路径）、尺寸与仿射矩阵、画笔样式与渐变、move／line／cubic曲线。仅供可信的随包素材使用，不是任意SVG解析器。

首页山河6,029 B，四字题名轮廓6,356 B，合并后12,527 B。运行时只绘制一次，缓存1280×720 ARGB位图，约3.52 MiB；降低包体积不等于降低相同尺寸的位图缓存内存。其余城池、旗帜、界河、焦点和按钮直接用Canvas绘制。题字由定稿所用STXingkai的四字轮廓导出，不打包字体文件；动态文字使用系统字体。

设计导出工具：

```powershell
java '-Djava.awt.headless=true' tools/TitleOutlineExport.java C:/Windows/Fonts/STXINGKA.TTF 'D:/AI/Codex/wanban/design/关山争雄/assets-v1/关山争雄-首页题字-v2.gsv.gz'
python tools/export_guanshan_art.py 'D:/AI/Codex/wanban/design/关山争雄/关山争雄-UI风格探索-v5.figcraft' 'D:/AI/Codex/wanban/design/关山争雄/assets-v1' 'D:/AI/Codex/wanban/design/关山争雄/assets-v1/关山争雄-首页题字-v2.gsv.gz'
```

运行素材对应导出的 `关山争雄-首页合成-v2.gsv.gz`，二者SHA-256必须相同。工具拒绝覆盖内容不同的同名设计导出；设计改动需新版本目录和名称。

照片或复杂栅格插画仍适合预先压成WebP；Squoosh可作为人工预览和压缩工具，不需要集成进小应用。市场封面为单独640×360 WebP，22,690 B，不计入WBA。

## 验证与发布

```powershell
python tools/tests/test_frozenwinter.py
./gradlew.bat :apps:frozenwinter:lintRelease --console=plain
python tools/pack.py --app frozenwinter --version 0.2.0
```

规则与遥控器回归102,320项断言通过，含270局模拟、预览结算一致、资源边界、三种开局、十回合截止、常规主动结算的限制与取消、暂停恢复、矢量首次加载与缓存、14张桌面渲染检查。Lint无问题；WBA为36,447 B，SHA-256 `c69b038ee6c0b4962a20244319da9b78a171d34fc5c46cc916b8b0c8d1eec1d7`。未连接电视，桌面适配器不代表Android字体和GPU实机验收。
