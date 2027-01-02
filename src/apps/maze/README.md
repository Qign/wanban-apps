

## 图标交接（UIv2.1）

[工程图标](../../../covers/apps/maze/icon-uiv2.1-v1.png) · [正式设计归档](../../../../Codex/wanban/design/迷宫追逐/图标-v1/迷宫追逐-图标-UIv2.1-v1.png)。复用宿主当前同 ID 的 240×240 PNG，对应 UIv2.1 图标组件：迷宫追逐（节点 108）。

工程 manifest.json 已配置 icon: covers/apps/maze/icon-uiv2.1-v1.png，路径相对分发仓库根目录。covers/apps/ 不会自动进入 WBA，宿主通过渠道图片地址加载。下次实际发版按索引递增版本、正常打包，将图片与清单、新包、索引一起提交发布。只复制图片不会更新索引；只打包不会发布图片。本次仅准备工程，旧 WBA、索引与线上版本未更新。
