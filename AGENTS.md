# 玩伴小应用开发与出包

- 工程统一在 src/apps/<module>/，逻辑 Gradle 模块仍为 :apps:<module>，由 settings.gradle.kts 映射物理位置；apps/<id>/<version>.wba 仅放分发包，禁止把工程放回 apps/。图片分发副本放 covers/apps/<module>/，清单和 dev.json 检查路径同步。迁移与发布边界见 tools/APP_DIRECTORIES.md；提交前执行 python tools/app_layout.py。

- 源配置唯一人工维护位置为 sources/<业务>/；根目录旧 JSON/M3U 与 music/shelves 为自动生成兼容出口，不手工修改或新增。手工维护后执行 python tools/source_catalog.py 和 --check；正式配置与对应出口一起提交。发布分发源并验证后，才发布使用新地址的宿主；源 ID、协议和 repo/base/file 不变。详见 sources/README.md。

- 项目技能唯一来源为 `D:/Users/Documents/OS/wanban Wiki/Skills/`。新增/修改应用、打包 `.wba`、分发、改清单或排查属性时，先读取 `wanban-apps-dev/SKILL.md`。
- 按该 skill 的「开工先选入口」核对模块 README 与 `src/apps/<module>/dev.json`；已接入 DEX 优先用 `tools/app.py check/build/publish`（场景 A0，六边消消 `hextris` 首接入）。未接入应用走手工路径，WEB 走场景 C；桌面试玩按需启用，开发／构建不自动发布。
- 接入指南为 `D:/Users/Documents/OS/wanban Wiki/01-最新指导/技术方案/F-01-外部Java游戏开发指南.md`；字段真源为同目录 `C-01-清单协议.md`，输入见 `C-03-交互协议.md`。每次出包按现行文档核对主分类、三段说明、触屏与音效，执行 skill 的包后元数据检查。
- 清单、SDK 能力、输入/触屏、音效、打包器或发布流程变化，当次更新受影响协议、F-01 和相关 skill 的步骤、示例、检查单与日期，不能只记日志或改日期。技能入口需能解析到当前知识库，避免旧目录或复制件。
- 保留已发布版本包；修改工程清单或指南不代表包内/索引/已安装数据已更新。不要用已发布版本覆盖打包。未实测项如实记录。
- 设计源稿、素材、截图与正式交付预览统一按 `D:/AI/Codex/wanban/AGENTS.md` 存到 `design/<游戏名>/`，先读 `design/README.md`，保留历史版本。
- 出包前检查模块 README、covers/apps/<module>/ 和工程清单的 icon / cover。已有 UIv2.1 图标在covers/apps/<module>/icon-uiv2.1-v1.png；清单路径相对源仓库根，图片须与新包、索引一起提交发布。没有独立图标的应用保留默认展示，用于比较两种视觉效果，无须补齐。未重发的旧包保留原状。


2027-01-02 源 URL 兼容范围按用户最新确认及 C-01 §2.1：迁移后目录为准，仅小应用（含 WEB）、FC、音乐、直播保留旧源出口。动态只发布 sources/apps/news.json，插件只发布 sources/plugins/index.json；旧工程/图片/运行数据 URL 不保留。旧 WBA 与版本包仍保留；发布宿主前先公开核验四类源新旧地址和新目录资源。
