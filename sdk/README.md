# SDK v1 公开边界与一致性检查

2027-01-02 本地落地，设备待实测。SDK 最低 API 26；apiVersion 仍为 1。

公共 SDK 目前仍有宿主、小应用两份源码。本轮先固定接口检查与宿主适配边界，尚未产出版本化公共依赖或删除任何旧签名。

## 自动入口

- 小应用统一工具的 check/build/publish 在隔离快照中执行 SDK 检查；只运行 check 不构包、不发布。
- SDK Gradle 的 preBuild/check 依赖 verifyPublicApi；手工 pack.py 的构建也执行该任务。
- 宿主的 testDebugUnitTest/check 依赖 verifySdkApi，先编译真实宿主类再对照。固定 release.py 的单测阶段沿用该入口。
- 双仓工具位于 tools/sdk_api.py。JDK 17、Android 35 android.jar、Python 3 必须可用。Gradle 可通过 -PpythonExecutable=<解释器绝对路径> 指定 Python。

在分发仓库运行：

~~~powershell
python tools/sdk_api.py
# 可选：对照刚完成 compileDebugJavaWithJavac 的宿主输出，并审计全部保留 WBA
python tools/sdk_api.py --host-classes ../wanban-tv/app/build/intermediates/javac/debug/compileDebugJavaWithJavac/classes --host-apk <实际宿主APK> --report build/reports/sdk-api-wba-audit.json
~~~

在宿主运行 gradlew :app:verifySdkApi --offline。默认对照 ../wanban-apps；另一布局用 -PwanbanAppsDir=<分发仓库路径>。两仓必须来自本次准备核对的源码，不能拿旧 class 输出替代新编译。

## 检查内容与剩余冲突

sdk/api/public-v1.json 固定 20 个顶层公开类型、24 个含嵌套类型的公开类，记录 JVM 描述符、可见性/static/final 等标记、泛型、throws、编译期常量及 InputActions 的四组数组值。SDK 单独编译，禁止依赖宿主兼容类型、core/service 或第三方库。它不验证全部方法体行为或 Android API 运行可用性；Lint、真实 WBA 链接与设备回归继续分别执行。

InputActions 的六个扩展动作、PAD_KEYS、isPadKey 及 BUTTONS 与现有宿主一致；这是补齐已有词表，没有新增宿主动作。

19 个顶层类型与宿主公开面一致。InputSpec 仍有 17 条精确差异：

| 范围 | 现状与使用边界 |
| --- | --- |
| gameId / builder / fallback | 分发侧使用 int，宿主使用 String，合计六个不同描述符。属于历史二进制冲突；不能声称可互换，也不能静默改返回类型 |
| InputSpec 及 Builder 的另外 11 个成员 | HALL、buttons/turbo、padBits、注册查询和旧元数据转换等宿主兼容扩展，逐成员列入基线，不整体排除 InputSpec |
| GameModule、GameMetadata、GamePalette、GameRegistry 及两个嵌套类型 | 仅在宿主保留原全限定名，不属于应用 SDK，不供新应用引用 |

每条差异同时保存两侧实际定义和说明。新增、减少或变化都会失败，已经消失的例外也会失败。工具没有自动重写基线的开关；接口有意演进时应先更新现行协议并审阅 JSON。两个仓库同时改错仍会被独立的冻结基线阻止。

新应用用清单声明输入、用 AppMeta.id 的字符串 ID；不要调用分发旧 InputSpec 的数字 ID 工厂或 gameId()。SDK v1 的删改规则继续见知识库 C-02；本次没有据“现存 WBA 未引用”推导可随意删除公开方法。

## 宿主适配与旧 D8 包

宿主 core.input.HostInputSpecs 承担注册查询和旧 GameMetadata 转换。生产调用已迁入该入口；旧 InputSpec.of/fromMetadata 保留转发，其他宿主兼容类型与数据、回调保持原样。

API 26 构建默认使用原生接口默认方法，旧 min-API-23 D8 包可能仍引用 GameApp$-CC。本轮审计发现五个旧版本需要该类：frozenwinter 0.2.1、ironoutpost 0.2.0、petrush 0.1.5/0.1.6、zizhenmozhan 0.5.0。宿主用 tools/sdk/GenerateLegacySdkBridge.java 在构建目录可复现生成两条静态转发；onInput 仍按 DOWN/UP 调用旧按键回调，其余阶段返回 false，releaseInputs 默认空操作。桥只打进宿主，不进入公共 AAR 或 WBA，不降低平台基线。

93 个保留 WBA 在补桥后的实际 Debug APK 上全部链接通过，无 SDK 类捆绑，也没有 InputSpec 或四个宿主兼容类型的引用。包文件哈希与补桥前审计一致。该结论只覆盖本地保留样本，不代表未知外部分包或设备输入已经验收。

渠道真源为 sources/apps/index.json。审计以 base + file 定位本地包，核对索引大小/哈希并逐包标记 current_channel/channel_entry；本轮 18 个当前渠道包全部包含在 93 包中。报告同时保留实际 APK 的哈希和每包哈希，根 index.json 仅为生成兼容出口。运行 python tools/tests/test_sdk_api.py 可验证 12 项公开面、依赖及渠道路径/完整性回归。

## 后续版本化抽取

源码单一来源和固定版本产物留下一项。抽取前须明确解决 InputSpec 的 ID 描述符冲突，继续保留必要的旧二进制入口；SDK 产物版本与清单 apiVersion 分开管理。不得因本轮检查通过就移除兼容类型、重打历史 WBA 或宣布两份 SDK 完全一致。
