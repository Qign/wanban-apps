# 小应用工程与分发目录

2027-01-02，迁移已上线并公开核验；设备验证另记。

| 用途 | 位置 |
| --- | --- |
| 工程、工程清单、dev.json、可选专属审阅入口 | src/apps/<module>/ |
| 独立分发的图标、展示图 | covers/apps/<module>/ |
| 原有封面 | covers/，沿用已有文件名 |
| 不可变分发包 | apps/<id>/<version>.wba |
| 渠道清单和动态 | sources/apps/index.json、webapps.json、news.json |
| 旧清单 URL | 根目录生成出口，source_catalog.py 管理 |

Gradle 模块名继续使用 :apps:<module>。根 settings.gradle.kts 将工程映射到 src/apps/<module>；新增工程只需登记 include。单应用隔离快照、发布 checkout 及源码审阅归档设置明确的 projectDir，不能仅移动文件而沿用 Gradle 默认目录。pack.py 的 --app 参数仍是模块名，例如 maze，不能传完整路径。

迁移包含 19 个工程、12 张原图标，保留当前源码及未提交修改。迁移前文件快照、原目录哈希、Git 状态和迁移后核对记录保存在 build/directory-migration/20270102-213719/。93 个历史 WBA 路径和 SHA-256 不变；工程清单版本、应用 ID、SDK 公开面和包地址规则不变。

工程和渠道的旧 artwork 图片引用已直接改为 covers/apps/<module>/，不建立旧图片兼容副本；图片字节和原文件名保留。已发布包中的旧图片字段不重写、不因此重发。属性检查器将工程/渠道一致且新本地图片存在的旧包图片差异列为明确警告，其他元数据差异仍报错。新构建的工程、包内清单与索引应保持一致。

2027-01-02 用户收敛兼容范围：以迁移后目录为准，仅小应用（DEX/WEB）、FC、音乐、直播四类源保留旧 URL；动态、插件索引、旧工程路径和图片不保留兼容出口。蚀刻在线图案库仅维护 src/apps/etching/src/main/assets/templates-v1.json，旧 WBA 的旧图案库 URL 不再承诺；历史 WBA 保留原字节。退役出口移入本地 .dev-trash/20270102-source-scope。

在仓库根运行：

~~~powershell
python tools/app_layout.py
python tools/source_catalog.py --check
python tools/app.py check hextris
python tools/app.py build hextris
~~~

app_layout.py 检查工程与分发目录分离、工程/渠道图片文件、dev.json 专属检查路径；CI 同步运行。统一工具在隔离目录编译、Lint、D8、核对资源与元数据，候选按现有规则归档到正式 design 游戏目录，不改主渠道和历史包。

发布前先提交、推送并核验完整目录迁移，包含源码移动、图片、渠道、工具及说明。随后才能用新版 publish 发布单个游戏；远端仍存在 apps/<module>/manifest.json 时工具停止，防止生成两套工程。单游戏发布不会自动删除旧目录或推送其它工作。工作区有大量既有未提交内容，应按实际来源审阅提交，不运行全仓自动暂存。SDK 单一来源和固定版本依赖留后续独立工作。

迁移前候选与正式交付归档保持原样；不要编辑旧快照绕过哈希检查。后续用新版工具重新 build，再按该次 state.json 复用或恢复发布。旧源码归档的属性检查仍支持原布局，只做只读回看。

验证记录完成后补入下节；编译和工具通过不代表电视或手机已实测。

## 本地验证

19 个工程 Release 编译/Lint、API 26 D8 转换通过；12 张图标逐字节一致，93 个历史包哈希不变。统一发布工具 29 项、源出口 9 项、目录规则 4 项、包预算 4 项、属性检查器 4 项回归通过。六边消消完整隔离构建、14 个规则场景、36 组种子回放、SDK 公开面/依赖检查、包资源和真实宿主引用通过。

根工程离线环境缺少 AGP 插件 marker 缓存，验证通过本地 init script 将同版 com.android.library:8.7.3 映射到已缓存的 com.android.tools.build:gradle:8.7.3；未升级 Wrapper、Gradle 或 AGP。逐工程产物与哈希详见 build/directory-migration/20270102-213719/validation.json，完整构建日志为 gradle-offline.log。未发布，设备刷新渠道、图片缓存和游戏运行待实测。


## 迁移上线核验（2027-01-02）

2027-01-02 分发目录迁移已上线：提交 42489ab；20 对四类源新旧出口逐字节一致，main 和固定提交共 184 个文件／368 次匿名读取通过，含 97 个历史 WBA、19 个工程清单、新源配置、渠道图片及插件版本资源。旧动态/插件索引/蚀刻工程数据出口已退役并本地归档；设备刷新、图片缓存与游戏运行仍待实测。
此前“本地／未发布”段落为实施阶段历史。后续只维护新目录与四类生成出口。
