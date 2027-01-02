# SDK v1：单一来源与固定版本

2027-01-02，本地实现，未发布、设备待实测。

公共源码只维护 wanban-apps/sdk/src/main/java/tv/wanban/sdk。SDK 产物版本 1.0.0，清单 apiVersion 仍为 1，minSdk 26。宿主 implementation、应用 compileOnly 与 D8 classpath 使用相同 SHA-256 JAR。宿主重复源码已保留至 .dev-trash/sdk-step3-20270102/。

sdk/sdk.lock.json 选择当前版本，sdk/releases/1.0.0/sdk.lock.json 保存不可变版本记录；宿主 tools/sdk/sdk.lock.json 固定同一份记录。锁定源码、冻结 API、构建器、编译器、Android jar 与产物 SHA-256。tools/sdk_artifact.py 生成确定性 JAR，路径 sdk/build/releases/wanban-sdk-1.0.0.jar。JAR 为可再生产物，不进代码库；本轮没有上传 Maven/外部制品库，不引用不存在的坐标。

应用使用 compileOnly(project(path = ":sdk", configuration = "pinnedSdk"))。prepareSdkArtifact 自动生成/校验固定 JAR；SDK Android library 继续执行 Release/Lint，AAR 不再供应用或 D8 作为 SDK 真源。宿主 preparePublicSdk 核对宿主锁并 implementation 同一字节，默认 ../wanban-apps；换布局用 -PwanbanAppsDir=<路径>，Python 用 -PpythonExecutable=<绝对路径>。

首次从源码重建要求锁定的 javac 17.0.21.1 和 Android 35 jar，已存在且哈希匹配的 JAR 可复用。相同版本不同字节直接失败，不自动覆盖/更新锁/API 基线。实现变化即使 ABI 不变也须审阅并新增 SDK 产物版本，保留旧记录；apiVersion 按契约单独决定。

公开 InputSpec 保留应用 SDK 的原类名和全部成员，包括 int gameId()/builder(int)/fallback(int)；新应用仍用清单 input 与 AppMeta.id，不新增数字身份依赖。宿主 String 身份、buttons/turbo/padBits 模型迁入 core.input.HostInputSpec，注册查询/旧元数据适配由 HostInputSpecs 承担。GameRegistry 内部使用 registerInput/upsertInput/hostSpec；原 register/upsert/spec 的公开 InputSpec 描述符由适配入口保留，避免 null 重载歧义，字符串 ID 不映射成数字 ID。GameModule/GameMetadata/GamePalette/GameRegistry 及嵌套类仍保留原全限定名，仅宿主使用。

20 个顶层、24 个含嵌套公开类的冻结 API 不变，现行公开差异为 0。第二步 17 条历史差异保存在 sdk/api/history/step2-host-differences.json；原宿主同名 String 身份扩展已迁入内部模型，不再作为公开同名类型导出。公开 ABI 保留不代表支持未知分包越界调用过去的宿主私有扩展。

verifyPublicApi/SDK preBuild/check、统一 check/build/publish 与手工 pack.py 均核对契约/锁。宿主 testDebugUnitTest/check 依赖 verifySdkApi，对照实际宿主编译输出与实际固定 JAR；重复源码类、依赖越界、额外差异或锁不符均失败。旧 GameApp$-CC 的两个默认方法桥继续只进宿主，不捆绑进 SDK/WBA，不降低平台基线。

运行 SDK 工具：

    python tools/sdk_artifact.py --java-home D:/Developer/DevTools/jdk-17 --android-jar D:/Developer/DevTools/android-sdk/platforms/android-35/android.jar
    python -m unittest discover -s tools/tests -p 'test_sdk*.py'
    python tools/sdk_api.py --host-classes ../wanban-tv/app/build/intermediates/javac/debug/compileDebugJavaWithJavac/classes --host-sdk-jar ../wanban-tv/app/build/generated/public-sdk/wanban-sdk-1.0.0.jar --host-apk <实际新Release-APK> --report build/reports/sdk-api-wba-audit.json

--host-apk 先检查实际 APK 的全部冻结 SDK 定义，再扫描 apps/*/*.wba；渠道取 sources/apps/index.json 的 base + file 并核对大小/哈希。报告不替代设备实测。

## 本地验证

宿主 836 项单测全绿，Debug/Release 构建与 Lint 通过（各 0 错误、55 警告）；SDK 与 19 应用 Release/Lint、逐应用 API 26 D8、无 SDK 捆绑及实际 Release 链接通过。SDK/固定产物 19 项、统一工具 29 项、宿主发布/资源 30 项回归通过，六边消消统一入口隔离候选 r8 通过真实宿主及三处元数据检查。

实际 Release APK 上 93 个旧 WBA（当前渠道 18 包）全部链接通过，完整冻结 API 类/成员均存在；旧 WBA、索引/动态对照 Git 未变。未升宿主版本、未提交/推送/发布；宿主仍为 0.6.0.1 /107，本次同号开发验证 APK 不用于覆盖线上资产。电视/手机安装、旧/新 DEX、DOWN/UP、暂停/失焦释放、FC 和后台恢复待实测。后续先发布并公开核验分发源/目录迁移，再按固定 release.py 正常升号准备 Beta。
