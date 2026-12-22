# wanban-apps

玩伴 TV 的**小应用渠道仓库**：存放分发小应用包（`.wba`）、包内清单与渠道索引。
协议口径以知识库 `技术方案/C-01-清单协议`、`C-02-小应用接入与宿主能力契约`、`E-07-DEX运行时与阶段2试点` 为准。

## 目录结构

```
manifest.json                    渠道索引（schemaVersion 2，apps[]，含 url/size/sha256）
apps/<id>/<version>.wba          小应用包（manifest.json + app.dex + assets/）
apps/<module>/                   小应用工程（如 apps/maze）
  manifest.json                  工程清单源（不含 url/size/sha256）
  src/main/java/...              入口类（实现 tv.wanban.sdk.GameApp）
  build.gradle.kts               Android library，compileOnly(:sdk)
sdk/                             SDK v1 契约模块（compileOnly，不打进 dex）
tools/pack.py                    构建 → dex → .wba → 回写根 manifest.json
```

## 当前应用

| id | 名称 | 版本 | 包 | 槽位段 |
| --- | --- | --- | --- | --- |
| `tv.wanban.maze` | 迷宫追逐 | 0.1.0 | `apps/tv.wanban.maze/0.1.0.wba` | 300..499 |

## 出包（改一行逻辑到电视可玩）

环境：JDK 17（`JAVA_HOME`）、Android SDK（`ANDROID_HOME` 或 `local.properties` 的 `sdk.dir`）、Python 3。

```bash
# 改 apps/maze 下代码并同步 apps/maze/manifest.json 的 version 后：
python tools/pack.py --app maze --version 0.1.0
```

脚本会：`assembleRelease` → 从 AAR 取 `classes.jar` → `d8` 生成 `app.dex` → 校验（id 命名空间、entry 存在于 dex、dex 内不得含 `Ltv/wanban/sdk/` 类）→ 打包 `.wba` → 计算 `size`/`sha256` 并回写根 `manifest.json`。

## 约定（摘要）

- **id**：`tv.wanban.<name>` 为官方保留命名空间；外部开发者用 `github.<owner>.<app>` 或反向域名；不超过 64 字符。
- **版本**：`major.minor.patch`；同 id 升级必须升 version，不得覆盖已发布版本文件。
- **包内容**：根目录 `manifest.json` + `app.dex` + `assets/**`；禁止 `.so`、额外 dex、`.jar`、`.apk`；单包 ≤ 8 MB。
- **SDK**：应用 `compileOnly(project(":sdk"))`，只用 `tv.wanban.sdk.*` 与 Android/Java 系统 API。
- **信任**：仅内置可信源分发；首版无签名，靠 https + sha256 + 只读落盘 + 入口校验。

## sdk/ 说明

`sdk/` 是 C-02 冻结的 SDK v1 公开面（`GameApp`/`AppContext`/`AppMeta`/`AppPalette`/`Capabilities`/`BackPolicy`/`Input*`），供本仓库小应用编译期依赖。宿主 `wanban-tv` 的 `:sdk` 模块落地后以其为唯一源同步，本目录不单独演进。
