# 小应用统一开发工具

工程目录第二步（2027-01-02，本地实现）：工程为 src/apps/<module>/；展示图片独立放 covers/apps/<module>/。Gradle 任务名保持 :apps:<module>，根工程与隔离候选均设置 projectDir。历史包仍在 apps/<id>/。先提交并发布完整目录迁移，再使用新版 publish；工具遇到远端仍有 apps/<module>/manifest.json 时停止，避免游戏发布顺手复制出两套工程。旧候选不改快照，按新版工具重新 build。细节见 APP_DIRECTORIES.md。

源归集（2027-01-02）：check/build 读取 sources/apps/index.json；隔离候选同时生成根 index.json。publish 在独立 checkout 同时提交正式索引/根出口，动态同时提交 sources/apps/news.json/app-news.json，并公开核对两套地址字节一致。先发布源目录迁移，再使用新版发布工具；旧候选不改快照绕过校验，需按新版工具重建。手工改源后运行 python tools/source_catalog.py 和 --check。

从 wanban-apps 仓库运行。当前支持 DEX 小应用；首个接入游戏为六边消消（hextris）。
桌面试玩、截图和源码审阅压缩包均不是前置条件。

主线工程与公开 SDK 的 minSdk 为 26，统一工具及 pack.py 均用 D8 --min-api 26；运行宿主仅支持 arm64-v8a。构建时核对新 AAR 合并清单、DEX 未捆绑 SDK 和实际宿主引用。工程基线迁移不要求重打历史 WBA，设备实测与发布分别记录。

~~~powershell
python tools/app.py check hextris
python tools/app.py build hextris
# 用户要求发布本次游戏版本时，直接检查、构建并发布：
python tools/app.py publish hextris --summary "本次更新亮点" --release-notes "实际内容变化"
~~~

check 快照指定模块、SDK、所需资源和检查代码；检查清单与图片，独立编译SDK核对冻结公开面、常量和依赖边界，同时验证sdk/sdk.lock.json及不可变版本记录，再运行模块规则回归。SDK 1.0.0 JAR由prepareSdkArtifact供应用pinnedSdk compileOnly与D8共用；首次重建要求锁定javac/Android jar，见sdk/README.md。实现变化须新产物版本，不原地改锁或覆盖。
build 在隔离工程中运行 Release、Lint、D8，复用 pack.py 的构包和预算校验，再核对资源字节、
工程／包内／独立索引，以及配置的真实宿主 APK 的 SDK 类、方法和字段引用。
模块工程清单、工作区 sources/apps/index.json 和历史 WBA 不随 check/build 改动。

check/build 离线读取本地 sources/apps/index.json，build 以其当前渠道版本为基准加 patch，首次为 0.1.0；
只在隔离快照中调整，不把源目录里的任意版本号当作发布基准。
直接 publish 会先在隔离目录读取远端分支索引，按远端版本选择下一版；
构建后推送前再次核对，期间同游戏版本已经前进则停止，需要按当前渠道重新构建。
当前 --version 也要求遵循这一递增规则；跨 minor/major 的迁移另行处理。

## 本机配置

复制 tools/app.local.example.json 为 tools/app.local.json，核对实际路径；后者已忽略，不发布。
支持 JAVA_HOME、ANDROID_HOME、GRADLE_USER_HOME；local 配置优先于环境。
没有指定 gradle 时使用快照内 Wrapper；可显式指定已核实的 Gradle 可执行文件，
不自动换工具版本。当前本机配置沿用已验证的 Gradle 8.9／AGP 8.7.3 组合。
默认离线，需要下载依赖时显式传 --online。

host_apk 指向本次兼容性基线，不自动把磁盘上的任意 APK 当成最新版本。
metadata_checker 指向知识库 skill 的 scripts/check_release_metadata.py，
host_repo 用于读取当前分类字典；缺少这些检查会在报告中明确提示。
design_root 指向正式 design 目录，游戏目录名由 dev.json 的 designName 提供，沿用已有目录。

## 游戏只配置专属内容

src/apps/<module>/dev.json 示例：

~~~json
{
  "designName": "六边消消",
  "checks": [{
    "type": "java",
    "sources": [
      "src/apps/hextris/src/main/java/tv/wanban/apps/hextris/GameCore.java",
      "tools/tests/HextrisChecks.java"
    ],
    "main": "tv.wanban.apps.hextris.HextrisChecks"
  }]
}
~~~

入口、版本、输入与能力继续读原 manifest.json；不在 dev.json 再复制一份。
v1 专属检查支持直接编译、运行纯 Java 规则代码，没有图形界面依赖。
其他游戏可逐步登记，现有桌面和专用检查脚本保留；本轮未批量替换。

## 产物和发布恢复

工作目录：build/app-tool/<module>/<时间与随机标识>/，包含快照、阶段日志与 state.json。
正式候选：design/<原游戏目录>/开发工具-候选-v<版本>-r<序号>/，只生成 WBA 和 report.json。
同版再次构建新增 r 序号，历史不覆盖。没有自动生成 JAR、截图或审阅 ZIP。

已构建候选可以直接复用；发布失败后也是同一条命令恢复：

~~~powershell
python tools/app.py publish hextris --run "<工作目录>/state.json" --summary "与首次一致的亮点"
~~~

--run 明确选择该次源码快照，后续工作区的新改动不会悄悄混入它。
改动了快照、工具、图片或包字节会拒绝复用，需重新 build。
候选中的可选字段缺项或实际兼容性警告要先处理；合理省略时通过
--warning-reason "具体原因" 写入该次报告，恢复沿用已有理由。
这一记录不把设备待测或缺失的音效变成验证通过。

publish 使用新的 Git checkout 获取远端 main，只复制该游戏、图片与对应工具／检查代码，
保留其他远端条目；不读取或提交原工作区的 Git 暂存区，也不回写原工作区索引。
先提交并推送源码／同一个 WBA／索引，公开核对包和图片，再更新、推送及核对动态。
publishedAt 保存首次公开包核验的 UTC 时间；重试不重置同版动态时间。
每步保存耗时和结果，公开核验失败只补后续步骤；已推送但响应丢失时识别远端已有提交。
任何推送都不强制覆盖远端。完成后工作区可能仍显示旧渠道；下一次直接 publish 仍会读远端。
离线 build 想跟随已发布渠道时，先正常同步 Git；不要用旧本地候选覆盖远端。

当前发布边界：远端必须已有相同 SDK 与共享构建配置；仅支持 base=apps/；
源文件相对远端被删除时需显式迁移，不自动删除。遇到并行发版导致非快进推送，
停止并保留候选与日志，先核对远端，不 force push。
report.json 的 published 和 television_tested 分别记录，自动工具不关闭设备验收项。

2027-01-02 构建基线增量：pack.py 与统一入口的 D8 均使用 --min-api 26；
本次分发 SDK 和六边消消工程的 minSdk 为 26。其他应用工程与宿主未在此轮批量迁移，
该句只记录当时的六边消消批次；随后平台任务已将宿主及全部 19 个应用工程迁至 API 26。每次构建仍按实际模块检查，历史包没有重打。
发布前共享文本核对仅统一 LF/CRLF，避免 Windows Git 自动换行误报；
真实 SDK／构建内容变化仍须先发布。候选快照和包、资源的完整性核对继续按原始字节进行。

## 工具回归

SDK Gradle 的 preBuild/check 自动执行 verifyPublicApi；宿主 testDebugUnitTest/check 执行 verifySdkApi。InputSpec 精确差异、宿主兼容类型及手工检查命令见 ../sdk/README.md。审计全部旧 WBA 时使用 tools/sdk_api.py --host-apk <实际新宿主APK> --report <报告路径>，当前渠道取 sources/apps/index.json 的 base + file，核验大小/哈希并标记当前 18 包，历史包仍全部扫描。报告不替代设备实测。

~~~powershell
python tools/tests/test_app_tool.py
python tools/tests/test_sdk_api.py
~~~

使用真实临时 bare Git 仓库验证提交、推送、失败恢复与工作区隔离；公共 CDN 用本地夹具替身，
不会向生产 GitHub 推送。真实 Android 构建与宿主基线检查由 build 完成。
协议字段和验收口径仍以 C-01 §3.6–3.10、E-07 和 F-01 §八为准。
