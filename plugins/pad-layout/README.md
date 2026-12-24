# pad-layout · 虚拟手柄布局参数包

手机独立安装「玩伴 TV」APK 时，游戏内虚拟按键（十字键 / 摇杆 / A / B / X / Y / L1 / R1 / L2 / R2 / START / SELECT / BACK / M）的**位置与尺寸**由本目录的 `layout.json` 描述，宿主在线拉取生效，改布局不用重发宿主 APK。

- 宿主消费方：`0.5.2.2` 及以上（设置 › 扩展与插件 › 「虚拟手柄布局」按 OK 检查并更新；「恢复内置布局」回到随包布局）。
- 完整规范（坐标系、14 个元素字典、校验规则、设计验收清单、测试步骤）：玩伴 TV 知识库 `技术方案/E-11-虚拟手柄布局包设计与分发`（本地镜像 `E:\Users\Documents\Nutstore\OS\wanban-tv\技术方案\E-11-虚拟手柄布局包设计与分发.md`）。
- 设计同事只产出 `layout.json`（+ 一张标注图）；开发同事负责按下文改 `plugins.json` 合入。

## 目录

```
plugins.json                          仓库根插件清单（tv.wanban.pad.layout 条目）
plugins/pad-layout/README.md          本文件
plugins/pad-layout/<version>/layout.json   布局参数包（当前 1.0.0）
```

## layout.json 格式（v1）

```json
{
  "version": 1,
  "name": "标准布局",
  "elements": {
    "dpad":   { "anchor": "left-bottom",  "x": 191, "y": 216, "size": 96, "arm": 100 },
    "stick":  { "anchor": "left-bottom",  "x": 191, "y": 216, "size": 132, "thumb": 56 },
    "a":      { "anchor": "right-bottom", "x": 163, "y": 177, "size": 120 },
    "b":      { "anchor": "right-bottom", "x": 407, "y": 177, "size": 108 },
    "m":      { "anchor": "center-top",   "x": 0,   "y": 107, "size": 36 }
  }
}
```

- 元素 id（14 个）：`dpad` `stick` `a` `b` `x` `y` `l1` `r1` `l2` `r2` `start` `select` `back` `m`；**按需只写要覆盖的键，其余沿用宿主默认**。
- 坐标单位：短边 720 单位（`unit = 短边像素 / 720`），**从安全区内侧量起**。
- `anchor`：`left|center|right` + `top|middle|bottom`，如 `left-bottom`、`center-top`。`x / y` 是元素中心到锚点的距离：左/右锚点 `x` 取 `0~720`，上/下锚点 `y` 取 `0~720`，`center/middle` 取 `-360~360`。
- `size` 含义：`dpad` = 单个方向键边长；`stick` = 底盘半径（`thumb` 杆头半径，≤ `size × 0.9`）；其余为圆形按键半径。`dpad.arm` = 十字中心到单个方向键中心的距离（默认 100，范围 40~220）。
- 硬校验（宿主 `PadLayoutParser`）：`version` 必须为 `1` 且 `elements` 非空对象；未知 id 记 warning 忽略；元素锚点非法、缺 `x`/`y`、坐标或 `size`/`arm`/`thumb` 超范围的，**只跳过该元素**并记 warning；整包没有可用元素时返回失败，宿主保留旧布局 / 内置布局。
- 仅在手机独立安装 APK、且游戏 `input` 声明了 `pad` 时显示；电视端不显示。
- 布局包**只决定位置与尺寸**：显示哪些键由游戏的 `input` 声明决定；不能改文案、键值、颜色、摇杆手感参数（四向 + 10° 滞回）或连发参数。

## 发布流程（改布局不动宿主）

1. 新建目录 `plugins/pad-layout/<新版本>/layout.json`（版本号必须形如 `x.y.z` 且**严格大于**当前线上版本 `1.0.0`；只升不降，改错只能继续升版本）。
2. 算字节数与 SHA-256（Git Bash）：

   ```bash
   stat -c '%s' plugins/pad-layout/1.0.1/layout.json
   sha256sum plugins/pad-layout/1.0.1/layout.json
   ```

3. 改仓库根 `plugins.json` 中 `id: "tv.wanban.pad.layout"` 条目的 `version` / `file` / `size` / `sha256`（`kind` 保持 `pad-layout`，`api` 保持 `1`）。
4. 提交推送 `main`（宿主固定拉 `https://raw.githubusercontent.com/Qign/wanban-apps/main/plugins.json`，raw 不通时自动走 `gh-proxy.org`）。
5. 手机验证：设置 › 扩展与插件 › 「虚拟手柄布局」显示「可更新 vX.Y.Z」→ 按 OK 下载校验 → 提示「布局包已更新到 vX.Y.Z」→ 进游戏看按键位置/尺寸；不重启即生效。旧版仍保留在旧宿主，兼容不受影响。
6. 回滚：宿主「只升不降」，不能把 `plugins.json` 条目改回旧版本号（宿主不会降级）；需另发一个更高版本号的回退布局（内容为旧布局），或让用户在设置 › 扩展与插件点「恢复内置布局」。**不要**原地修改已发布版本目录里的 `layout.json`——已下载用户与线上 `sha256` 会对不上。

## 宿主侧关键实现（排查用）

| 文件 | 作用 |
| --- | --- |
| `app/src/main/java/tv/wanban/core/input/PadLayout.java` | 布局纯数据模型（`Element(id,horizontal,vertical,x,y,size,arm,thumb)`） |
| `app/src/main/java/tv/wanban/service/plugin/PadLayoutParser.java` | JSON 解析校验（`parse`） |
| `app/src/main/java/tv/wanban/service/plugin/PluginCenter.java` | 下载 → `size` / `sha256` 校验 → 激活（`files/plugins/pad-layout/<version>/layout.json` + `active-layout.json`）；失败保留旧布局 |
| `app/src/main/java/tv/wanban/core/hall/ArcadeView.java` | `syncPadLayout()`：布局包版本变化时注入 `VirtualPadInput` |
| `app/src/test/java/tv/wanban/arcade/V0522ChangesTest.java` | 解析器、布局覆盖位置/尺寸、设置布局行取值等单测 |

单测约定：`V0522ChangesTest.padLayoutParserAcceptsElementsAndSkipsBadOnes`、`padLayoutOverridesPositionsAndSizes` 等覆盖本包解析与注入路径。
