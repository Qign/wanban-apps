# 炸弹小院

玩伴自发原创小游戏。固定 ID `tv.wanban.bombyard`，入口 `tv.wanban.apps.bombyard.BombYardApp`，首个分发版本 `0.1.0`。电视／手机待实测。

沿用用户确认的 FigCraft 暖色小院风格，五座完整小院，支持单人和两个独立控制器的本地双人合作。放炸弹炸箱清怪，找到标记箱里的钥匙后靠近右下院门；双人需全员集合。自己的火焰扣血，队友火焰只眩晕，靠近可救援。单／双人分别解锁关卡，退出后重新开局。

正式源稿、原创素材、运行截图、桌面 JAR、电视 WBA 候选与验证记录统一保存在 `D:/AI/Codex/wanban/design/炸弹小院/`。没有独立大厅 icon／cover，清单按现行协议省略，使用宿主默认展示。16 张精灵来自该目录的可编辑 FigCraft 原稿；六个 WAV 为原创确定性噪声拟音，溯源见 `src/main/assets/audio-sources-v1.json`。

操作：方向键移动，确定放炸弹，返回交给宿主。双人加入时两台独立控制器各按确定；设备断开冻结本关。直接触屏目前支持单人，点按底栏按钮或在棋盘滑动一步。

桌面：P1 方向键＋Enter；P2 WASD＋空格；Esc／P 暂停，可回首页或切换音效。桌面将同一键盘的两组按键模拟成两个逻辑设备，不能证明电视真手柄映射。

验证入口：`python tools/tests/test_bombyard.py`。运行原生产 Java 和真实 SDK，包含规则、输入、绑定／断连、暂停、触屏取消、存档、素材解码和五关合法动作自动通关。自动规划采用完整状态预测，不能当成人工难度／胜率；部分针对性截图使用独立构造场景，`12-合法通关中途实景.png` 来自正常生成的第三关与合法动作。

出包先读取知识库 `Skills/wanban-apps-dev/SKILL.md`，按 F-01 §四、§五、§6.7、§七与 C-01 §3.7–3.9 核对。构建 `:apps:bombyard:assembleRelease :apps:bombyard:lintRelease`，使用 `tools/pack.py --app bombyard --version 0.1.0`；候选必须放独立工作区，禁止写入主渠道索引或覆盖已发布版本。

首发沿用已验证的0.1.0试玩候选WBA字节，SHA-256 f19f2b1209ceb6793348362b9f9f9130711006a87b7c2bc98917bae518eabd93，116,062 B。没有修改玩法／输入／素材；包内releaseNotes保留首个试玩候选的说明。发布渠道为GitHub main，动态在公开索引与WBA核验后单独更新。
