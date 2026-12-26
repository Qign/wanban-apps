# pad-layout · 虚拟手柄布局参数包

手机独立安装「玩伴 TV」APK 时，游戏内虚拟按键（十字键 / 摇杆 / A / B / X / Y / L1 / R1 / L2 / R2 / START / SELECT / BACK / M）的**位置、尺寸与手柄样式**由本目录的 `layout.json` 描述，宿主在线拉取生效，改布局不用重发宿主 APK。

- 宿主消费方：`0.5.2.2` 及以上支持 v1 单布局；v2 多样式（左摇杆 / 方向键）+ 顶部切换键需最新内测宿主。
- 完整规范（坐标系、元素字典、校验规则、设计验收清单、测试步骤）：玩伴 TV 知识库 `技术方案/E-11-虚拟手柄布局包设计与分发`。
- 设计同事只产出 `layout.json`（+ 一张标注图）；开发同事负责按下文改 `plugins.json` 合入。

## 目录

```
plugins.json                             仓库根插件清单（tv.wanban.pad.layout 条目）
plugins/pad-layout/README.md             本文件
plugins/pad-layout/1.0.0/layout.json     旧版单布局（保留兼容，不再原地改）
plugins/pad-layout/2.0.0/layout.json     多样式布局（当前线上，默认左摇杆）
```

## layout.json 格式（v2）

```json
{
  "version": 2,
  "name": "标准布局",
  "styles": [
    { "id": "stick", "name": "左摇杆", "mode": "stick", "elements": { "stick": { ... }, "a": { ... } } },
    { "id": "dpad",  "name": "方向键", "mode": "dpad",  "elements": { "dpad": { ... },  "a": { ... } } }
  ],
  "switch": { "anchor": "center-top", "x": 0, "y": 36, "size": 24 }
}
```

- `styles`：非空数组，最多 8 套，按顺序即切换顺序，**第一套为默认样式**（线上 2.0.0 第一套是 `stick` 左摇杆）。
- 每套样式：`id`（必填、唯一）、`name`（可选）、`mode`（`stick` 或 `dpad`，缺省 `stick`）、`elements`（可省略，省略时全部走宿主内置位置尺寸）。
- `switch`：可选，顶部切换样式的小按键（`anchor / x / y / size`，缺省 `center-top`、`x=0`、`y=36`、`size=24`；宿主 `0.5.2.7+` 起另支持可选 `color` / `textColor`）。**只有多于一套样式时才显示**；单击按顺序切到下一套并落盘，下次进游戏保持玩家选择。

### 按键颜色（宿主 `0.5.2.7+` 起支持，逐键 + 全局兜底）

`color`（底色）与 `textColor`（字色）为可选字段，支持 `#RGB` / `#RRGGBB` / `#AARRGGBB`：

1. 元素自身（`styles[].elements.<id>`）写 `color` / `textColor` → 优先使用该键配色；
2. 根级顶层写 `"color"` / `"textColor"` → 作为全局默认色，给未单独配色的键兜底（`switch` 的 `color`/`textColor` 也先取自身、再回退全局）；
3. 都不写 → 沿用宿主默认半透明灰底 / 浅字色，按下态高亮色仍由宿主统一给出，保证按压反馈可见。

优先级示例（A 键红底白字、其余键统一深灰蓝底浅字）：

```json
{
  "version": 2,
  "name": "标准布局",
  "color": "#2B3548",
  "textColor": "#E6ECF2",
  "styles": [
    { "id": "stick", "name": "左摇杆", "mode": "stick",
      "elements": { "a": { "anchor": "right-bottom", "x": 163, "y": 177, "size": 120, "color": "#C83E3E", "textColor": "#FFFFFF" } } }
  ]
}
```

- 摇杆若只配了 `dpad` 的颜色，摇杆底盘也会沿用 `dpad` 配色；单独给 `stick` 配色则优先。
- 颜色格式非法时只记 warning 并回退默认色，**不会跳过该键的位置尺寸**。
- 旧宿主（`< 0.5.2.7`）解析时会直接忽略未知的 `color`/`textColor` 字段，位置尺寸照常生效，不会报错。
- **不要原地修改已发布的 `2.0.0/layout.json`**（已下载用户会与线上 `sha256` 对不上）。要下发配色请新建 `plugins/pad-layout/2.1.0/layout.json` 并升 `plugins.json` 条目。
- 向下兼容：`version: 1` 仍可解析，自动展开成「左摇杆（默认）/ 方向键」两套共用元素表的样式。

v1 单布局格式（仅兼容参考）：

```json
{ "version": 1, "name": "标准布局",
  "elements": { "dpad": { "anchor": "left-bottom", "x": 191, "y": 216, "size": 96, "arm": 100 }, "a": { ... } } }
```

- 元素 id（14 个）：`dpad` `stick` `a` `b` `x` `y` `l1` `r1` `l2` `r2` `start` `select` `back` `m`；**按需只写要覆盖的键，其余沿用宿主默认**。
- 坐标单位：短边 720 单位（`unit = 短边像素 / 720`），**从安全区内侧量起**。
- `anchor`：`left|center|right` + `top|middle|bottom`，如 `left-bottom`、`center-top`。`x / y` 是元素中心到锚点的距离：左/右锚点 `x` 取 `0~720`，上/下锚点 `y` 取 `0~720`，`center/middle` 取 `-360~360`。
- `size` 含义：`dpad` = 单个方向键边长；`stick` = 底盘半径（`thumb` 杆头半径，≤ `size × 0.9`）；其余为圆形按键半径。`dpad.arm` = 十字中心到单个方向键中心的距离（默认 100，范围 40~220）。
- 硬校验（宿主 `PadLayoutParser`）：`version` 为 `1` 或 `2`；v1 要求 `elements` 非空对象，v2 要求 `styles` 非空数组至少有一套合法样式；未知 id 记 warning 忽略；元素锚点非法、缺 `x`/`y`、坐标或 `size`/`arm`/`thumb` 超范围的，**只跳过该元素 / 该样式**并记 warning；整包没有可用元素时返回失败，宿主保留旧布局 / 内置布局。
- 仅在手机独立安装 APK、且游戏 `input` 声明了 `pad` 时显示；电视端不显示。
- 布局包决定**位置、尺寸、手柄样式**，以及（宿主 `0.5.2.7+` 起）可选的**按键底色 / 字色**：显示哪些键由游戏的 `input` 声明决定；不能改文案、键值、摇杆手感参数（四向 + 10° 滞回）或连发参数。
- 顶部 `m`（连发修饰键）与 `switch` 不要重叠：默认 `switch` 在 `center-top y=36 size=24`，`m` 在 `y=104` 左右。

## 连发声明（与布局包无关）

默认连发 / 核心侧连发由游戏侧的**分发声明**给出，宿主不识别游戏类型：

```json
// fc-rom.json 根级 input；DEX/网页小应用写在自己的 manifest input 块
"input": { "turbo": { "default": ["b"], "core": ["b"] } }
```

- `turbo.default`：进游戏默认开启连发的按键名（`a/b/x/y/l1/r1/l2/r2`），宿主负责 M 键切换与脉冲。
- `turbo.core`：由游戏核心按帧翻转的连发键（FC 的 B 由 `NesGameModule` 负责），宿主不再重复脉冲。
- 连发状态**不做颜色或「连」字角标区分**；M 键只在按住时高亮。

## 发布流程（改布局不动宿主）

1. 新建目录 `plugins/pad-layout/<新版本>/layout.json`（版本号必须形如 `x.y.z` 且**严格大于**当前线上版本 `2.0.0`；只升不降，改错只能继续升版本）。
2. 算字节数与 SHA-256（Git Bash）：

   ```bash
   stat -c '%s' plugins/pad-layout/2.0.1/layout.json
   sha256sum plugins/pad-layout/2.0.1/layout.json
   ```

3. 改仓库根 `plugins.json` 中 `id: "tv.wanban.pad.layout"` 条目的 `version` / `file` / `size` / `sha256`（`kind` 保持 `pad-layout`，`api` 保持 `1`）。
4. 提交推送 `main`（宿主固定拉 `https://raw.githubusercontent.com/Qign/wanban-apps/main/plugins.json`，raw 不通时自动走 `gh-proxy.org`）。
5. 手机验证：设置 › 扩展与插件 › 「虚拟手柄布局」显示「可更新 vX.Y.Z」→ 按 OK 下载校验 → 提示「布局包已更新到 vX.Y.Z」→ 进游戏看按键位置/尺寸与顶部切换键；不重启即生效。旧版仍保留在旧宿主，兼容不受影响。
6. 回滚：宿主「只升不降」，不能把 `plugins.json` 条目改回旧版本号（宿主不会降级）；需另发一个更高版本号的回退布局（内容为旧布局），或让用户在设置 › 扩展与插件点「恢复内置布局」。**不要**原地修改已发布版本目录里的 `layout.json`——已下载用户与线上 `sha256` 会对不上。

## 宿主侧关键实现（排查用）

| 文件 | 作用 |
| --- | --- |
| `app/src/main/java/tv/wanban/core/input/PadLayout.java` | 布局纯数据模型（`Style(id,name,mode,elements)` + `switchElement`） |
| `app/src/main/java/tv/wanban/service/plugin/PadLayoutParser.java` | JSON 解析校验（v1 展开两样式 / v2 多 styles + switch） |
| `app/src/main/java/tv/wanban/service/plugin/PluginCenter.java` | 下载 → `size` / `sha256` 校验 → 激活（`files/plugins/pad-layout/<version>/layout.json` + `active-layout.json`）；失败保留旧布局 |
| `app/src/main/java/tv/wanban/core/hall/ArcadeView.java` | `syncPadLayout()`：布局包版本变化时注入 `VirtualPadInput`；样式选择落盘 `pad_style` |
| `app/src/main/java/tv/wanban/core/input/VirtualPadInput.java` | 样式切换（顶部 `switch` 键）、M 键连发、`input.turbo` 默认 / 核心连发 |
| `app/src/test/java/tv/wanban/arcade/V0522ChangesTest.java` | 解析器、布局覆盖、v2 样式切换、连发声明等单测 |

单测约定：`V0522ChangesTest.padLayoutParserAcceptsElementsAndSkipsBadOnes`、`padLayoutV2ParsesStylesAndIgnoresBadOnes`、`switchKeyCyclesStylesAndPersistsSelection`、`padLayoutOverridesPositionsAndSizes` 等覆盖本包解析与注入路径。
