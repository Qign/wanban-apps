# 斗地主 0.1.2

玩伴官方离线 Java DEX 小应用，ID为tv.wanban.doudizhu，入口为tv.wanban.apps.doudizhu.DouDizhuApp。一名玩家与两名标准电脑，1／2／3分叫地主，支持完整牌型、循环提示、整组同点数选牌、积分战绩与本局续玩。

本版使用暖象牙白牌面、焦点箭头／小幅抬牌、暖黄勾选与更高抬牌，并新增48条离线女声。全部语音由已确认WAV转成OGG Vorbis，沿用试听通过的libvorbis -q:a 3 -ar 24000 -ac 1 -map_metadata -1；音色、音量和编排保持原处理结果。48条OGG共346,065字节，WBA为352,159字节，较WAV候选1,230,056字节缩小71.4%。

## 操作与宿主

- 左右移动手牌焦点，OK勾选；上键进入出牌／提示／不出／清空／整组操作栏，下键回手牌。触屏点选／滑选，反向拖动缩小范围；出牌需点击提交，暂停／取消恢复手势前的选择。
- 返回键或手机宿主手势打开宿主暂停面板，应用提供“玩法与操作”“我的战绩”，不自绘暂停菜单或预留右下热区。
- input.pointer.mode=drag；依赖tasks、save、pause.menu、ui，语音声明audio并使用现有AppContext.playAudio。SDK仍为v1，无新增接口或协议字段。
- 完整48种样本建议宿主0.5.6.10及以上。设置“声音 → 小应用音效”及系统媒体音量决定是否可听；没有音效能力时正常进行对局。旧宿主可能缺失部分语音。

## 语音与维护

src/main/assets/audio/仅放48个OGG，voice/voice-lines-ogg-v1.json记录台词、时长、编码参数、OGG哈希、来源WAV哈希与解码PCM体积。voice-lines-v1.json保留原WAV溯源。语音来自Microsoft zh-CN-XiaoxiaoNeural，经edge-tts生成；不包含音乐或第三方斗地主录音。

应用按文件时长加140ms串行调度；电脑等待播报，事件顺序为出牌、剩牌或春天及胜负。主动过牌为“不要”，确实无牌可压为“要不起”。暂停／退出丢弃队列，内部新局保留当前短句剩余等待以防重叠。SDK没有单句完成或停止回调，实际设备首次解码、切后台和静音需联调。

原音MP3、处理WAV和历史候选都保留在正式目录D:/AI/Codex/wanban/design/斗地主/。离线转换运行python tools/convert_doudizhu_ogg.py；工具检查原WAV哈希，导出正式OGG素材／清单并更新Java引用，原runtime WAV移入build备份，不混入WBA。generate_doudizhu_voice.py默认仅维护原音归档；制作新台词后再转换，不用它将旧WAV重新混入生产assets。现有不同内容拒绝覆盖，新增音色或参数应另建素材版本。

## 验证与发布

按知识库C-01 §3.7–3.10、F-01 §4–5／§6.7及wanban-apps-dev技能执行，渠道基线0.1.1，本次发布0.1.2，历史包保留。没有独立图标，继续宿主默认展示。

~~~powershell
python tools/tests/test_doudizhu.py
.\gradlew.bat :apps:doudizhu:assembleRelease :apps:doudizhu:lintRelease :sdk:assembleRelease --offline --console=plain
python tools/pack.py --app doudizhu --version 0.1.2
python tools/tests/check_doudizhu_package.py --host-apk <实际宿主APK>
python tools/tests/test_pack_budgets.py
python 'D:/Users/Documents/OS/wanban Wiki/Skills/wanban-apps-dev/scripts/check_release_metadata.py' --repo . --app doudizhu
~~~

上例记录本次发布步骤，0.1.2发布后不可再次出包覆盖。后续以当前渠道patch加一。build_doudizhu_review.py仅用于未发布版本的本地审阅。

30,566项Java断言覆盖规则、完整对局、语音事件／排序／取消、抬牌命中和触屏；Release和Lint通过。包检查逐条校验48个OGG的哈希、格式、时长和实际解码、源码文件映射及宿主SDK链接；三处元数据核对0错误／0警告。OGG缩小存储和下载，解码后仍占约2.64MB PCM，不能当成运行内存同比降低。

桌面Java Sound没有内置Vorbis解码器：验证脚本将同一组出包OGG解码为桌面专用WAV放入JAR，适配器将.ogg请求映射到该副本；WBA中只有OGG。桌面启动／存档／资源读取通过，桌面效果不等于电视或手机实测。实际设备音质、冷加载、暂停／静音清场及完整对局仍待实测。
