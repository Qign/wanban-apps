# 电台目录

人工维护 sources/music/shelves/；music/shelves/ 为生成兼容出口。刷新工具会同步出口，手工编辑后运行 python tools/source_catalog.py 与 --check，提交两套文件。旧宿主继续读旧地址，新宿主源码使用新地址；本次归集尚未发布，先发布分发目录再发布宿主。

已发布宿主 0.5.5.12 起默认读取本仓库 main 分支的 music/shelves/index.json；新宿主源码改为 sources/music/shelves/index.json；歌单文件与索引同目录。更新分类、电台名称或直链只需提交本仓库，不需要重发 APK，也不需要安装插件。宿主每次打开大厅音乐面板刷新目录，播放前再读取所选歌单；浏览目录不自动播放。

首批扩充为 13 类、每类 20 条，共 260 个分类条目，同一台可属于多个类别。华语流行以中文台为主；老歌怀旧包含华语与海外经典；儿童音乐明确为多语种。新增钢琴、Lo-Fi 陪伴和自然环境。这里的歌单是电台分组，每条内容是连续直播台，不是点播歌曲。

只保存名称、地址、编码、语言和来源信息，不存储或分发音频文件。元数据来源为 Radio Browser 社区目录（https://www.radio-browser.info/；API 说明 https://docs.radio-browser.info/），按主题筛选，保留 stationuuid 和其最后检查时间以便维护。lastcheckok 是目录服务的检查结果，不等于电视播放验证；地区、时段与设备解码会影响实际可用性。当前各台均待电视实测。

## 维护

- 默认本地检查：python tools/music_catalog.py
- 更新已选电台的元数据：python tools/music_catalog.py --refresh
- 新增或替换：按主题人工审阅 name、stationuuid、url_resolved 等字段，同步分类 count 与索引 count，再运行本地检查。
- 刷新只访问目录 JSON API，不请求电台流或音频文件。检查失败会保留现有文件，交由维护者审阅失效条目；没有自动替换和每日健康检查承诺。
- 审阅 git diff 后提交并推送 main；先发布目录，再发布引用新路径的宿主。

协议保持 shelves 数组、shelf 名称、count、stations 与 url_resolved 字段兼容。文件名使用 shelf 原文加 .json，由宿主进行 UTF-8 路径转义。分类名改变会改变歌单标识，应谨慎重命名。离线时宿主仍保留上次载入的歌单目录和当前队列。
