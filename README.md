# wanban-apps

源配置只维护 [sources/](sources/README.md)。旧根 JSON/M3U 与 music/shelves 为生成出口；根目录不再新增源。手工编辑后运行 python tools/source_catalog.py，再运行 --check；正式配置与对应出口一同提交。工程放在 src/apps/<module>/，展示图片放在 covers/apps/<module>/，历史 WBA 保持 apps/<id>/<version>.wba。

本轮迁移仅在本地实现，尚未推送或发布；先发布分发源，再发布引用新路径的宿主。下方既有应用版本记录保留作背景，当前目录以 sources/apps/index.json 为准。





本地新增工具小应用“平台能力验收”0.1.0（src/apps/platformprobe），联合验证宿主 0.5.5.14 的 players / device.info / tasks。测试 Debug APK 离线自带入口；当前分包与 index.json 改动仅在本地，尚未发布市场。[验收操作](src/apps/platformprobe/README.md)



玩伴 TV 的**小应用渠道仓库**：存放分发小应用包（`.wba`）、包内清单与渠道索引。

协议口径以知识库 `技术方案/C-01-清单协议`、`C-02-小应用接入与宿主能力契约`、`E-07-DEX运行时与阶段2试点` 为准。



## 目录结构

2027-01-02 第二步本地迁移：19 个工程已与分发包分离；逻辑 Gradle 任务仍为 :apps:<module>，根 settings 映射到 src/apps/<module>。统一 check/build/publish、手工 pack.py、专属检查及源码归档入口使用新路径。运行 python tools/app_layout.py 检查工程和图片引用。图片元数据单独更新，旧 WBA 不重打；迁移尚未提交或上线。完整边界与验证见 [目录迁移说明](tools/APP_DIRECTORIES.md)。



```

sources/apps/index.json          渠道索引（FC 同构外壳：version/repo/base/proxy/items[]，条目含 file/size/sha256）

sources/fc/all.json              FC 游戏白名单清单（v1 外壳：version/repo/base/proxy/items[]，宿主在线拉取）

sources/apps/webapps.json        在线网页应用清单（v2 外壳：items[] 含 source 声明）

sources/plugins/index.json       插件清单（v1 外壳：items[] 用 kind 区分 pad-h5 / pad-layout / core）

plugins/pad-h5/<version>/handheld.html   手机手柄 H5 页面插件（宿主 0.5.2+ 可在设置›扩展与插件在线更新）

plugins/pad-layout/<version>/layout.json  虚拟手柄布局参数包（宿主 0.5.2.2+ 可在设置›扩展与插件在线更新）

plugins/pad-layout/README.md              布局包格式、校验与发布流程（设计与开发对接用）

apps/<id>/<version>.wba          小应用包（manifest.json + app.dex + assets/）

src/apps/<module>/               小应用工程（如 src/apps/maze）

covers/apps/<module>/            独立分发的图标与展示图

  manifest.json                  工程清单源（version/items，单条，不含 file/size/sha256）

  src/main/java/...              入口类（实现 tv.wanban.sdk.GameApp）

  build.gradle.kts               Android library，compileOnly(:sdk/pinnedSdk)

sdk/                             SDK v1 契约模块（compileOnly，不打进 dex）

tools/pack.py                    构建 → dex → .wba → 回写 sources/apps/index.json 并生成兼容出口

```



## FC 游戏白名单清单 `fc-rom.json`



FC 模拟器游戏的白名单放在`sources/fc/all.json`（根 fc-rom.json 为自动生成兼容出口），宿主**不内置副本**，只保留在线拉取能力：



- 外壳：`version: 1` + `repo/base/proxy` + `input` + `items[]`（字段 `id/name/file/size/type/year/controls`，可选 `remote`）；条目 `id` 统一为 `fc.<slug>`（如 `fc.contra`、`fc.battle-city`），顺序即市场页顺序。

- `input.turbo` 是通用的分发连发声明：当前 `{"default":["b"],"core":["b"]}` = FC 的 B 键默认连发且脉冲由 NES 核心按帧翻转；宿主不再按游戏类型硬编码连发，新增/调整只改这里。

- 宿主 `assets/market/sources.json` 的 `fc-rom` 源固定指向 `https://raw.githubusercontent.com/Qign/wanban-apps/main/sources/fc/all.json`；启动先读上次缓存 `files/market/fc-rom.json`，再后台拉取一次，成功后原子写缓存并整表替换（raw 不通时回退 `gh-proxy.org` 再试）。

- `repo/base/proxy` 指向 ROM 文件来源（上游 `qizhuocai/FCEmulator_Qizhuo@1.0.0` 的 `ROM/CN/`，下载经 `gh-proxy.org` 加速、失败回退 raw）。

- **改这个文件即可新增/下架/调整 FC 条目，不用重发宿主包**；断网首启且无缓存时市场不显示 FC 条目。

- 规范：知识库 `技术方案/C-01-清单协议`、`E-06-ROM元数据扩展`。



## 插件清单 `plugins.json`



插件（宿主侧可在线更新的能力/页面）统一放在`sources/plugins/index.json`（根 plugins.json 为自动生成兼容出口），旧宿主 0.5.2 起通过根 plugins.json 拉取；新宿主源码使用正式目录：



- 外壳：`version: 1` + `repo/base/proxy` + `items[]`（字段 `id/name/kind/version/api/desc/file/size/sha256`）。

- 条目用 `kind` 分品类：`pad-h5` = 手机手柄页面（0.5.2+）；`pad-layout` = 虚拟手柄布局参数包（v2 多样式：左摇杆/方向键 + 顶部切换键，短边 720 单位 + 边锚点，改布局/样式不用发宿主）；`core`（模拟器核心）为后续预留，宿主不认识的 kind 直接跳过。

- `api` 是接口版本（当前 1）：宿主只取 `api ≤ 宿主支持版本` 的条目；下载后校验 `size` + `sha256`，通过才生效，读不到或校验不过回退宿主内置页面。

- 新宿主源码拉取 `https://raw.githubusercontent.com/Qign/wanban-apps/main/sources/plugins/index.json`（raw 不通时走 `gh-proxy.org`），本地缓存 `files/plugins/plugins.json`；插件文件落 `files/plugins/<kind>/<version>/`。

- **改手机手柄页只需替换/新增 `plugins/pad-h5/<version>/handheld.html` 并更新 `plugins.json` 的 `version/file/size/sha256`**，宿主不用重新发版（老宿主继续用内置页）。

- **改虚拟手柄布局同理**：新增 `plugins/pad-layout/<version>/layout.json` 并改 `plugins.json` 里 `kind: pad-layout` 条目的 `version/file/size/sha256`（只升不降；版本号必须比当前高，内核才认更新）。



## 在线网页应用清单 `webapps.json`



在线型网页应用（`kind=WEB`、`source.mode=online`）不打包、不进 `index.json`，单独放在`sources/apps/webapps.json`（根目录同名文件为自动生成兼容出口）：



- 外壳：`version: 2` + `items[]`（字段复用 C-01 清单条目，`source` 声明 `url/ua/governance/allowHosts`）。

- 新宿主源码拉取 `https://raw.githubusercontent.com/Qign/wanban-apps/main/sources/apps/webapps.json`，本地缓存 `files/market/webapps.json`；**改这个文件即可新增/更新在线网页应用，不用重发宿主包**。

- 只能声明命名档位：`source.ua` = `tv | desktop`；`source.governance` 目前只认 `media-unmute`；`source.allowHosts` 是域名白名单（等于或子域）。清单不允许携带任意 UA 或 JS 文本。

- 离线 H5（页面在 `www/` 的包）仍走 `apps/<id>/<version>.wba` 包，不进这个文件。

- 规范：知识库 `技术方案/E-02-网页应用封装`。



## 当前应用



| id | 名称 | 版本 | 包 |

| --- | --- | --- | --- |

| tv.wanban.cavetreasure | 矿洞探宝 | 0.2.2 | apps/tv.wanban.cavetreasure/0.2.2.wba |

| `tv.wanban.maze` | 迷宫追逐 | 0.1.1 | `apps/tv.wanban.maze/0.1.1.wba` |

| `tv.wanban.plane` | 飞机大战 | 0.1.4 | `apps/tv.wanban.plane/0.1.4.wba` |

| `tv.wanban.rhythmcatch` | 节奏接物 | 0.1.2 | `apps/tv.wanban.rhythmcatch/0.1.2.wba` |

| `tv.wanban.ironoutpost` | 铁甲防线 | 0.2.0 | `apps/tv.wanban.ironoutpost/0.2.0.wba` |

| `tv.wanban.petrush` | 萌宠大暴走 | 0.1.6 | `apps/tv.wanban.petrush/0.1.6.wba` |

| `tv.wanban.embertrain` | 余烬列车 | 0.1.3 | `apps/tv.wanban.embertrain/0.1.3.wba` |

| `tv.wanban.hextris` | 六边消消 | 0.1.5 | `apps/tv.wanban.hextris/0.1.5.wba` |

| `tv.wanban.hexwar` | 远征小队（原六角战棋） | 0.1.2 | `apps/tv.wanban.hexwar/0.1.2.wba` |

| `tv.wanban.kitchenclash` | 厨房大乱斗 | 0.1.4 | `apps/tv.wanban.kitchenclash/0.1.4.wba` |

| `tv.wanban.dianbing` | 点兵三国 | 0.1.5 | `apps/tv.wanban.dianbing/0.1.5.wba` |

| `tv.wanban.etching` | 蚀刻：流失的形状 | 0.1.2 | `apps/tv.wanban.etching/0.1.2.wba` |

| `tv.wanban.hextd` | 文字兵棋塔防 | 0.1.7 | `apps/tv.wanban.hextd/0.1.7.wba` |

| `tv.wanban.memorywarehouse` | 记忆仓库 | 0.2.1 | `apps/tv.wanban.memorywarehouse/0.2.1.wba` |

| `tv.wanban.frozenwinter` | 关山争雄 | 0.2.1 | `apps/tv.wanban.frozenwinter/0.2.1.wba` |

| `tv.wanban.zizhenmozhan` | 字阵：墨战 | 0.5.0 | `apps/tv.wanban.zizhenmozhan/0.5.0.wba` |



> 宿主侧身份就是这里的字符串 `id`：数字槽位（原 `300..499` 段、`slotRange`、`AppIdRegistry`）已于 2026-12-23 内测期整体删除，见 C-01 变更记录。



### 记忆仓库 0.2.1 五种不限时记忆

新增逐件物品归位（轻松2～3件、标准4～5件、挑战6～8件）和亲自重走路线（轻松3～5步、标准6～10步、挑战11～15步），支持调整、撤回、双图回顾与续玩。六篇短故事每篇4题；211,062项断言、Release／D8／Lint及宿主0.6.0／0.6.0.1 SDK引用通过；电视／手机待实测。[模块说明](src/apps/memorywarehouse/README.md)

### 记忆仓库 0.2.0 图案与故事记忆



图案先看完 3／4／5 个盒子，再从第一个盒子开始四选一；新增五篇故事，每篇四段、十二题，人名、关系、物品归属和地点等随机。保留五十条成语与三种题型。全部模式不限时，答完统一揭晓，支持原文回顾、同局重练与自动续玩，旧版最高分保留。



127,830 项规则、输入、存档与排版断言通过，覆盖 450 个图案局、640 篇随机故事和 128 个成语局；Android Release、Lint 与宿主 0.5.6.4／0.5.6.5 实际 APK 的 SDK 引用核对通过。桌面试玩、预览、分包和源码归档于正式设计目录。尚未连接电视实测。[模块说明](src/apps/memorywarehouse/README.md)



### 点兵三国 0.1.5 箭雨与追击玩法验证



新增可换道躲避的 25% 比例伤害箭雨，标出区域和预计损失，主队经过时触发，派兵会减少主队损失。90 秒首次突围后继续追击，三阶提升速度与波次密度，每波保留空道，穿插无补兵压力段和补兵缓冲。延续宿主 0.5.6.4 输入、暂停菜单与存档，迁移 0.1.4 本局进度。详见 [模块说明](src/apps/dianbing/README.md)，本版优先验证玩法，未连接电视实测。



### 点兵三国 0.1.4 最新宿主适配



以宿主 0.5.6.4 的公开 SDK 接入新版输入和清键回调、宿主暂停面板与公共弹窗。增加完整突围进度保存、明确续局入口、上次战报、可保存的战斗预判设置；宿主重新开始回到准备页。保持 0.1.3 的派遣验证玩法。详见 [模块说明](src/apps/dianbing/README.md)，未连接电视实测。



### 点兵三国 0.1.3 派遣玩法验证



90 秒一局，一支主队加临时援队。上下换道收兵，OK 派出约三分之一兵力救援侧路，4 秒自动归队；取消自动拆合与随机树林，增加明确人数、派遣目标、战斗净结果预判。合兵和派遣都能完成一局，救援与带兵突围计分。本版优先验证玩法，尚未连接电视实测。详见 [模块说明](src/apps/dianbing/README.md)。



### 矿洞探宝 0.2.2 暖色格道与可选委托



每趟随机矿洞，每局一个可选委托，安全带出指定宝物才发额外奖励；未完成不扣分，原图重试保留委托。沙土道路保持中暗亮度，用方格边线和缝隙标出每一步，深色岩壁、黄色可炸岩块与塌方叉号各自区分。保留 40 次行动、6 格背包、1 包炸药和最高分身份。



116,951 项回归断言、512 个委托实际交付回放、150 局随机操作、20 次暂停复位、原始已发布 SDK v1 兼容回归、桌面 JAR 自检、Android Release 与 Lint 通过。WBA 19,241 字节；尚未连接电视实测。桌面试玩、历史包、源码与 F-01 交接记录归档于正式设计目录。[模块说明](src/apps/cavetreasure/README.md)



### 萌宠大暴走 0.1.6 九十秒高压箱阵



20 / 45 / 70 / 90 秒逐段加压，45 秒起每组切换安全车道，70 秒连续双箱，90 秒起双路连续三箱；补给同步收紧，70 秒两条鱼补一猫，90 秒三条鱼补一猫。保留连躲奖励与全部操作反馈，每组仍有可通过的路线。



527,523 项规则与路线断言、5 项新旧难度对照断言通过。384 次合成输入模拟中，从 90 秒满编 20 猫开始、每五组固定看错一组，新版中位结束时刻为局内 125.6 秒，旧版多数到 300 秒上限仍未结束；这是数值对照，并非真人试玩结论。Release、Lint 和当前新宿主 SDK 验证通过，分包 12,771 字节，未电视实测。[模块说明](src/apps/petrush/README.md)



### 萌宠大暴走 0.1.5 连躲奖励与操作反馈（历史版本）



障碍每组保留安全车道，相邻组之间留足跨两条车道的时间；无伤通过整组累积连躲，每五组额外加 5 分，受撞断连但保留已得分数。新增吃鱼跳动、换道拉伸、受撞闪白与轻震、连躲庆祝，结算分别显示总分、鱼干和最高连躲。沿用上下键和原有最高分，未增加按键。



523,496 项断言通过，包括 5,000 组障碍、24 局五分钟变帧率路线和一小时连续避障，均用实际游戏逻辑验证；Release 与 Lint 通过。最终分包使用当前宿主 0.5.6.4 对应 SDK 与标准打包流程，WBA 12,374 字节，尚未连接电视实测。[模块说明](src/apps/petrush/README.md)



### 铁甲防线 0.2.0 一图三波



原《铁甲据点》沿用应用 ID，改为出击抢补给、回防守核心的三波街机原型。方向键即时移动并自动开火，确认键震荡清弹；撤掉房间选门和三选一升级。27443 项回归断言通过，主动控制器能完成三波；桌面试玩、预览与验收说明归档在正式设计目录，尚未连接电视实测。详见 [模块说明](src/apps/ironoutpost/README.md)。



### 关山争雄 0.2.1 操作体验优化



完成 P0、P1：地图直接选城下令，三键进攻或调兵、两键补兵，右栏实时显示推荐战术和结果；取消阵营克制，三方统一战力规则。返回交还大厅暂停，玩法、战报、统计和设置使用宿主面板。敌军默认约 1.5 秒行动，支持 OK 快进；速战不结盟，常规占 7 城触发合围。图标、市场背景采用 UI 2.1 宿主默认展示。



渠道包 38,702 B，构建与 Lint 通过，99,826 项断言及 270 局模拟通过；11 张桌面预览归档至 `D:/AI/Codex/wanban/design/关山争雄/关山争雄-0.2.1-预览-v3/`。尚未连接电视实测，详见 [模块说明](src/apps/frozenwinter/README.md)。



### 关山争雄 0.2.0 界河寒战（历史版本）



沿用原应用 ID，由《残冬争霸》直接升级。按第五版定稿实现雄关寒河首页、十二城战场、灰绢军令与旧金焦点；保留三种开局，军资／军粮与粮仓／军营／关隘对应原有资源规则。地图为区域改编示意，三方为玩法阵营。第二主题“塞上争垒”仍为后续内容。



速战改为十回合，到限按城数、总兵力结算；常规保持对局，完整第十回合后可在菜单确认按战况结算。两种模式均可控制8城提前获胜，完全同分为平局。OK 选己城打开侧边军令，进攻／调兵先选目标再确认战术或数量；结束回合另行确认。



山河插画与四字题名使用原生矢量路径，压缩素材 12,527 B；首次绘制后缓存为1280×720位图，约3.52 MiB，后续帧复用。城池、旗帜和界面也由 Canvas 绘制，无附加字体、SVG库或音频。小应用包36,447 B；市场封面22,690 B单独按需下载。构建、Android Lint（无问题）、270局模拟及102,320项断言通过；尚未连接电视实测。详见 [模块说明](src/apps/frozenwinter/README.md)。



### 残冬争霸 0.1.3 破冰出征（历史版本）



保留十二城、六回合短局，新增「西线破冰 / 南境争夺 / 东岸突围」三个开局，各方均从四城和一座工厂起步。控制8城立即获胜；六回合结束先比城数，再比总兵力，完全相同则平局。



- **直接下令**：OK 选己城，方向键选邻城，OK 对敌城出征、对友城调兵；再按本城可增援。调兵可选1人、一半或尽量调满，原城留1兵，目标最多12兵。每轮可调兵2次、增援2次，每城每轮增援一次，3废料增加最多2兵。

- **特色据点**：每城每轮收入1废料；油库额外提供1燃料；工厂额外提供1废料并补充1驻军；有驻军的堡垒防守战力+2。各方基础燃料收入1。后方自动增援沿友方连线走一步，不再越过敌城转移。

- **一次战术决策**：突击克迂回、坚守克突击、迂回克坚守，克制战力+2、被克制-2。突击战力+2但获胜多损耗1兵；坚守败战少损1兵；迂回额外消耗1燃料、战力+1并绕过堡垒。战前显示原城留兵、燃料、占领余兵或双方损失，预览与结算共用规则。败战消耗守军数量为出征兵力的三分之一向下取整，不超过守军数。

- **寒潮与对手**：偶数回合开放北炉—白湾冰道，玩家攻击次数增至3次；普通回合第1/2次攻击基础耗油1/2，寒潮为0/1/1。铁牙军优先争油库、守军突击；壁垒军优先控堡垒、守军坚守。我军堡垒守军坚守，其他城迂回。控制6城公开触发联盟；修复联盟评分覆盖胜负检查而强占城、出现负兵力的问题。

- **电视反馈**：可夺取与危险城镇描边、行动连线、前线战报、季节预告、规则手册和完整结算。菜单、规则页及宿主暂停均冻结敌军行动，结束回合与换局需要确认。



历史版本曾使用 JDK 17 检查战斗预览、资源、联盟、270 局模拟、遥控器流程和暂停恢复；当前检查入口为 `python tools/tests/test_frozenwinter.py`，预览输出到正式设计目录。图形适配器仅供测试，不进入小应用包。



### 字阵：墨战 0.5.0 征战山河

新增第一章“江南定墨”六关、章节地图与三波敌军情报，包含夺墨、重甲、急行、援军和墨关首领狂暴。三难度章节进度独立保存，保留经典 99 关与旧档，永久强化共用；章节选卷与重试规则见[模块说明](src/apps/zizhenmozhan/README.md)。

492 项桌面断言、新档普通六关通关与双特效档压力检查通过；工程／包内／索引元数据一致。0.5.0 包与 UIv2.1 图标随 main 分发，保留 0.4.1。遥控器／手柄和电视性能待设备实测。

### 字阵：墨战 0.4.1 无损素材压缩



七张运行时 PNG 全部改为无损 WebP，分辨率保持原样，逐张解码验证 RGBA 像素完全一致。图片合计从 709,520 B 降至 404,434 B，减少 43.0%；小应用包从 728,258 B 降至 432,026 B，减少 40.7%。玩法和存档沿用 0.4.0。原始 PNG 保留在 Git 历史与正式设计目录，安装包仅带 WebP，无新增运行时依赖。



复现与校验：`python tools/optimize_mozhan_webp.py --archive <正式设计版本目录> --install`，需要带 libwebp 的 FFmpeg；该工具先校验七张图片的可见像素、透明度及压缩后大小，全部通过后才安装。压缩报告、原图和新素材归档于 `D:/AI/Codex/wanban/design/字阵墨战/字阵墨战-WebP压缩-v0.4.1/`。



验证：Release 构建和 Android Lint 通过；桌面适配器读取七张 WebP，存档、暂停、六种阵法、兵法与夺墨流程回归通过，16 张回归截图与原版逐字节一致。桌面 WebP 解码使用 FFmpeg；未连接电视，Android 实机显示尚未验证。



### 蚀刻：流失的形状 0.1.2 宿主公共能力接入



支持宿主暂停菜单中的操作说明、图案与工具选择、网格和目标显示、本局统计、在线图案库与缓存管理。SDK v1 以默认方法增加 `pause.menu`、`network`、`files`、`ui` 可选能力，使用前查询能力；旧宿主保留原有游戏流程。



### 字阵：墨战 0.4.0 兵法谋略



首关获胜后，按 **← →** 选兵法，按 **OK** 领卷出战。厚甲使盾兵生命提高 30%，疾风使弓兵攻速提高 25%，墨泉使自然回墨提高 20%。每逢偶数关重选一卷，持续到下一关结束。重试和继续游戏保留兵法，新游戏清空该难度的兵法，永久强化保留。暂停和军令面板可查看效果与期限。



偶数关进入「月夜江南」。第三波敌将「蚀」登场后蓄力 4 秒，随后夺走最多 30 墨。可以提前出兵，也可以蓄满后按 **↑** 破阵打断。打开军令或暂停时，倒计时也会暂停。第 99 关获胜后按 **OK** 回主菜单。



### 字阵：墨战 0.3.0 排兵布阵



战场天空调暗，保留兵字、血条和卡牌的亮度。大厅新增横版封面。按 **返回** 暂停、重新挑战或切换标准和精简特效，按 **菜单** 打开战术军令，查看技能冷却、字库和阵谱。



连续成功召唤三字可自动成阵。左下角显示最近的兵字，选中能成阵的第三张卡时会预告阵名。成阵后重新计数，召唤失败不计入阵序。



| 召唤顺序 | 阵法 | 效果 |

|---|---|---|

| 盾盾盾 | 铁壁阵 | 全军减伤 40% |

| 弓弓弓 | 万箭齐发 | 箭雨打击全体敌军，空场时保留一轮 |

| 骑骑骑 | 铁骑冲锋 | 击退敌军，敌将退距减半 |

| 医医医 | 妙手回春 | 全军恢复 35% 最大生命 |

| 盾弓医 | 固若金汤 | 全军减伤 25%，每秒回复 3 点生命 |

| 盾弓骑 | 三军破阵 | 全军攻击提高 35% |



铁壁阵、固若金汤、三军破阵持续 10 秒，仅交战时计时。同阵刷新时长，减伤取最高值。原有字库进度可沿用，花 30 字片能解锁骁骑，新召唤的骑兵攻击提高 25%，移速提高 20%。



### 字阵：墨战 0.2.0 更新说明



首页和战场换上水墨山河。红巾是我军，蓝巾是敌军。战场右上角会提示敌方兵种和克制它的字兵。



- **连克蓄力**。弓克盾、盾克骑、骑克弓。每次克制命中都会蓄力，3 秒内连续命中可加快蓄力。断连后，已攒的能量仍保留到本关结束。

- **泼墨破阵**。蓄满后按 **↑** 清除场上小兵，并对敌将造成其最大生命值 25% 的伤害。场上没有敌人时，按键不会消耗能量。

- **行军与治疗**。部队离交战区较远时加速行军，医兵会跟随前线。结算时可查看最高连克和破阵次数。



战斗中按 **← / →** 选兵，按 **OK** 召唤，按 **菜单键** 打开战术面板。



## 出包（改一行逻辑到电视可玩）



环境：JDK 17（`JAVA_HOME`）、Android SDK（`ANDROID_HOME` 或 `local.properties` 的 `sdk.dir`）、Python 3。



```bash

# 改 src/apps/<module> 下代码并同步 src/apps/<module>/manifest.json 的 version 后：

python tools/pack.py --app maze --version 0.1.1

python tools/pack.py --app plane --version 0.1.1

python tools/pack.py --app rhythmcatch --version 0.1.2

python tools/pack.py --app ironoutpost --version 0.2.0

python tools/pack.py --app petrush --version 0.1.6

python tools/pack.py --app hextris --version 0.1.5

python tools/pack.py --app embertrain --version 0.1.3

python tools/pack.py --app kitchenclash --version 0.1.4

# 六角战棋0.1.1已发布；下次升版后出包，禁止覆盖旧包

python tools/pack.py --app hexwar --version 0.1.2

python tools/pack.py --app dianbing --version 0.1.5

python tools/pack.py --app etching --version 0.1.2

python tools/pack.py --app hextd --version 0.1.5

python tools/pack.py --app memorywarehouse --version 0.2.0

python tools/pack.py --app frozenwinter --version 0.2.1

# 字阵墨战 0.5.0 已发布；下次先升工程版本，禁止覆盖历史包
python tools/pack.py --app zizhenmozhan --version 0.5.1

```



脚本会：`assembleRelease` → 从 AAR 取 `classes.jar` → `d8` 生成 `app.dex` → 校验（id 命名空间、entry 存在于 dex、dex 内不得含 `Ltv/wanban/sdk/` 类）→ 打包 `.wba` → 计算 `size`/`sha256` 并回写 `sources/apps/index.json` 并生成根兼容出口。



## 宿主接入（一次配置，之后仓库更新不用再打宿主包）



宿主 `assets/market/sources.json` 里的小应用源只需写清单地址：



```json

{

  "id": "wanban-apps",

  "name": "玩伴小应用",

  "schema": "wanban-v2",

  "manifest": "https://raw.githubusercontent.com/Qign/wanban-apps/main/sources/apps/index.json",

  "enabled": true

}

```



宿主取包地址 = `repo + base + file`（可选 `proxy` 前缀加速，失败回退 raw），与 FC ROM 源完全同一套规则：



```

https://raw.githubusercontent.com/Qign/wanban-apps/main/ + apps/ + tv.wanban.ironoutpost/0.1.1.wba

```



- 之后本仓库新增/升级小应用只改 `sources/apps/index.json`（`pack.py` 自动回写），宿主**不需要重新打包**，启动拉一次清单即可看到新条目。

- 字段口径见知识库 `C-01-清单协议`；包内清单与渠道索引条目共用同一张字段表，只是渠道索引多了 `file/size/sha256` 与顶层 `repo/base/proxy`。

- **可选展示图 `icon` / `cover`（宿主 `0.5.2.7+` 起支持）**：在 `src/apps/<module>/manifest.json` 条目里写 `"icon"`（图标图）/ `"cover"`（封面/背景图），`pack.py` 出包时会原样带进 `sources/apps/index.json` 并生成根兼容出口（临时调图也可直接改 `sources/apps/index.json` 后生成兼容出口）。字段值支持 `https://` 绝对地址，或相对 `repo` 根目录的安全相对路径（建议图片放仓库根 `icons/`、`covers/` 目录，如 `"icon": "icons/tv.wanban.maze.png"`、`"cover": "covers/tv.wanban.maze.png"`，建议 icon 正方形 256~512px、cover 16:9 如 640×360）。宿主按 `proxy` 加速拉取、失败回退直连，并缓存到本地磁盘。展示规则：网格页有 cover 只铺 cover，只有 icon 走 icon+色块，都没配走首字色块；详情页有 cover 优先铺 cover，只有 icon 走色块+icon，都没配保留原 2 色块。



## 约定（摘要）



- **id**：`tv.wanban.<name>` 为官方保留命名空间；外部开发者用 `github.<owner>.<app>` 或反向域名；不超过 64 字符。FC 模拟器条目用 `fc.<slug>`（只含小写字母/数字/连字符，如 `fc.double-dragon1`），一旦发布不再改 id（改 id 会让旧收藏 `fav_ids` 失效）；`name`/`file` 可随时改。

- **版本**：`major.minor.patch`；同 id 升级必须升 version，不得覆盖已发布版本文件。

- **包内容**：根目录 `manifest.json` + `app.dex` + `assets/**`；禁止 `.so`、额外 dex、`.jar`、`.apk`；单包 ≤ 8 MB。

- **SDK**：应用 `compileOnly(project(path = ":sdk", configuration = "pinnedSdk"))`，只用 `tv.wanban.sdk.*` 与 Android/Java 系统 API。

- **信任**：仅内置可信源分发；首版无签名，靠 https + sha256 + 只读落盘 + 入口校验。



## sdk/ 说明



宿主平台基础一期：塔防 0.1.7 与飞机 0.1.4 通过公开 SDK 复用 save、bestscore 和 toast。同名 visits 键由宿主按 id 隔离；更新保留存档，移除只影响当前应用。根据试听反馈，两款新包已撤回全部六个音效文件、audio 声明和播放调用。



SDK v1 新增 supportsCapability(name) 查询宿主实现、canIUse(name) 查询实现且本包声明。查询及实际短音效要求宿主至少 0.5.5.11；新包两款试点已无音效查询或调用，其他应用查询旧宿主需捕获 NoSuchMethodError / AbstractMethodError。toast 要求宿主至少 0.5.2.9。静音不改变查询结果。



音效支持 WAV / OGG，每文件最多 256 KiB，每次运行最多 16 样本与 4 路并播。缺失或解码失败静默，宿主管理总开关、暂停和退出释放，与用户主动选择的背景音乐混音。打包时 D8 使用 SDK classpath，SDK 类不进入 dex。



`sdk/` 是 C-02 冻结的 SDK v1 公开面（`GameApp`/`AppContext`/`AppMeta`/`AppPalette`/`Capabilities`/`BackPolicy`/`Input*`），供小应用编译期依赖。公共源码现为唯一来源，宿主与应用/D8消费同一SDK 1.0.0固定JAR；apiVersion仍为1。通过 `sdk/api/public-v1.json` 和自动编译检查守住公开面及依赖边界；InputSpec的宿主扩展移入内部HostInputSpec，现行差异为0，历史差异仅归档。检查入口、旧 D8 桥和保留 WBA 审计见 [SDK 说明](sdk/README.md)。



## 音乐目录



已发布宿主 0.5.5.12 起从 music/shelves/index.json 读取电台分组，新宿主源码改为 sources/music/shelves/index.json，当前 13 类、每类 20 条，共 260 个分类条目。目录只含名称、元数据和直链，不包含音频文件。分类和电台更新只推送本仓库即可；维护与校验见 [music/README.md](music/README.md)。
