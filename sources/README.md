# 分发源配置

所有源配置只在本目录维护。仅小应用（含 WEB）、FC、音乐、直播四类源保留根目录旧 JSON、M3U 和 music/shelves/*.json 生成出口。动态和插件索引只使用新目录，旧工程与图片 URL 不保留。

| 正式配置 | 兼容出口 |
| --- | --- |
| `apps/index.json` | `/index.json` |
| `apps/webapps.json` | `/webapps.json` |
| `fc/all.json` | `/fc-rom.json` |
| `fc/curated.json` | `/fc-rom1.json` |
| `live/config.json` | `/live-probe.json` |
| `live/webview.m3u` | `/webview.m3u` |
| `music/shelves/*.json` | `/music/shelves/*.json` |

在仓库根运行：

```text
python tools/source_catalog.py          # 正式配置 → 兼容出口
python tools/source_catalog.py --check  # 只读校验，不一致返回 1
python tools/music_catalog.py           # 电台元数据本地检查，不播放或请求音频
```

新增业务放 `sources/<业务>/`，使用明确的用途名；根目录不再新增源配置。需要旧 URL 时先在 `tools/source_catalog.py` 登记映射。JSON/M3U 保持现有协议；源 ID、应用 ID、协议版本、`repo/base/file`、图片与已发布包地址均保持原义。电台索引与各书架同目录，相对解析行为不变。

`pack.py`、统一 `app.py` 和电台刷新自动生成四类源的兼容出口；动态只维护 sources/apps/news.json，插件索引只维护 sources/plugins/index.json。手工修改源后先生成，再检查；提交时将正式配置及对应兼容出口一起纳入。CI 拒绝缺失或不一致的出口。不要只改根目录，也不要从旧出口反向覆盖正式配置。电台移除书架时保留旧出口供旧收藏使用，新索引不再引用；文件不自动删除。

部署顺序：先发布本仓库的正式配置、兼容出口及维护工具，核验新旧公开地址一致，再发布引用新地址的宿主。迁移状态以本轮公开核验记录为准；旧宿主继续使用原 URL，新宿主源码使用本目录 URL。统一发布工具要求远端已具有正式索引且与旧出口一致，避免半迁移状态丢失目录。迁移前已生成的候选保持原样，后续使用新工具重新构建候选，不修改旧快照绕过校验。

应用工程已迁到 `src/apps/<module>/`，图片独立放在 `covers/apps/<module>/`，历史包仍在 `apps/<id>/<version>.wba`。工程与渠道中的旧图片引用已一起修正；已发布 WBA 原字节保留。


## 本地验证（2027-01-02）

22 个正式配置与兼容出口逐字节一致，93 个既有 WBA 哈希保持。8 项源迁移检查、28 项统一工具回归、4 项包预算检查通过；check hextris 的 14 场景/36 种子通过；当前宿主 833 项单测通过。未构建新的 APK/WBA，未提交推送或发布，电视与公开新地址待部署后验证。


2027-01-02 用户收敛兼容范围：以迁移后目录为准，仅小应用（DEX/WEB）、FC、音乐、直播四类源保留旧 URL；动态、插件索引、旧工程路径和图片不保留兼容出口。蚀刻在线图案库仅维护 src/apps/etching/src/main/assets/templates-v1.json，旧 WBA 的旧图案库 URL 不再承诺；历史 WBA 保留原字节。退役出口移入本地 .dev-trash/20270102-source-scope。


## 迁移上线核验（2027-01-02）

2027-01-02 分发目录迁移已上线：提交 42489ab；20 对四类源新旧出口逐字节一致，main 和固定提交共 184 个文件／368 次匿名读取通过，含 97 个历史 WBA、19 个工程清单、新源配置、渠道图片及插件版本资源。旧动态/插件索引/蚀刻工程数据出口已退役并本地归档；设备刷新、图片缓存与游戏运行仍待实测。
此前“本地／未发布”段落为实施阶段历史。后续只维护新目录与四类生成出口。
