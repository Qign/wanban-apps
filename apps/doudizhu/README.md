# 斗地主 0.1.0

玩伴官方离线 Java DEX 小应用。ID 固定为 `tv.wanban.doudizhu`，入口为 `tv.wanban.apps.doudizhu.DouDizhuApp`。

一名玩家与两名标准电脑，1／2／3 分叫地主，仅经典随机对局。支持完整牌型、提示循环、整组同点数选牌、本地积分、战绩与本局续玩。使用暖灰牌面和原生矢量花色，不依赖字体是否包含花色字符。

## 操作与宿主

- 遥控器：左右移动手牌焦点，OK 勾选，下键进入操作栏，上键返回手牌。操作栏包含出牌、提示、不出、清空、整组。
- 触屏：点选或滑动选择范围，反向拖动可缩小范围；取消或暂停恢复手势前的选择。滑动不自动出牌，须点击出牌提交。
- 暂停由宿主返回键／手机宿主手势处理，游戏不自绘暂停入口，也不预留右下角菜单区域。
- 宿主暂停面板注册“玩法与操作”“我的战绩”两个按钮。
- 声明 `input.pointer.mode=drag`，直接接收 `pointer.down/move/up`。宿主取消触摸时调用 `releaseInputs()`。
- 电脑与提示计算依赖 `tasks`，缺少时显示升级提示；存档使用 `save`，暂停扩展使用 `pause.menu` 与 `ui`。

## 结构

- `Rules`：唯一牌型识别、比较和候选生成实现，人类输入与电脑共用。
- `Game`：物理牌、叫分、轮转、结算和可校验存档。
- `StandardAi`：只接收自身手牌与公开信息，做有上限的拆牌规划、风险评估和农民协作。首版未做隐藏手牌抽样搜索。
- `DouDizhuApp`：输入、后台工作、存档与宿主生命周期。迟到结果按会话与请求序号丢弃，暂停中不推进对局。
- `TableRenderer`：1280×720 Canvas 牌桌，绘制热路径复用 Paint、RectF、Path。

后续难度可沿用规则和观察接口，单独添加策略配置；当前仅开放标准档。

## 本地验证与打包

在仓库根执行：

```powershell
python tools/tests/test_doudizhu.py
.\gradlew.bat :apps:doudizhu:assembleRelease :apps:doudizhu:lintRelease :sdk:assembleRelease --offline --console=plain
python tools/build_doudizhu_review.py --host-apk D:\AI\wanban-tv\app\build\outputs\apk\release\WanbanTV-arm64-v0.5.6.6-release.apk
python tools/archive_doudizhu.py
```

打包脚本只生成正式目录内的本地审阅 WBA，不修改市场索引或执行发布。测试脚本输出同一套生产代码的桌面 JAR 和预览，桌面使用 AWT 图形适配器，适配器不进入 WBA。

元数据按 C-01 §3.7–3.9 和 F-01 §4–5 核对：主分类 board-card，简介、操作说明、版本说明分开。审阅打包器会在构建目录生成隔离的本地验收索引，调用知识库 wanban-apps-dev 的 check_release_metadata.py，核对工程／包内／验收索引三处一致；不将它混同为发布索引。

正式产物目录：`D:/AI/Codex/wanban/design/斗地主/`。同名产物内容不同时增加修订后缀，保留历史。

## 规则取舍

无癞子，不设抢地主、加倍和明牌。飞机带单附件点数互异且不得同时带双王；飞机带对的对子点数互异；四带二单可带一对，但不能带双王。顺子、连对和飞机主体不含 2 与王。炸弹、王炸和春天各翻倍。更完整说明见正式目录设计稿。

## 已验证和限制

已通过规则／候选枚举、牌守恒、完整模拟对局、信息隔离、触屏／遥控器、异步暂停／重开、存档和结算去重检查。Android Release 与 Lint 通过，WBA 的 SDK 引用已与宿主 0.5.6.6 实际 APK 核对。

未连接电视或手机实测；桌面性能、颜色和选牌体验不能替代真机结论。标准档当前采用手工评分，强度仍需真人试玩调整。没有接入音频或新增美术资源。
