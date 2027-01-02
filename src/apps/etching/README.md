

## 图标交接（UIv2.1）

[工程图标](../../../covers/apps/etching/icon-uiv2.1-v1.png) · [正式设计归档](../../../../Codex/wanban/design/蚀刻/图标-v1/蚀刻-图标-UIv2.1-v1.png)。复用宿主当前同 ID 的 240×240 PNG，来源为宿主 UIv2.1 的‘图标 / 蚀刻’组件（节点 55）。

工程 `manifest.json` 已配置 `icon: covers/apps/etching/icon-uiv2.1-v1.png`。该路径相对分发仓库根目录；`covers/apps/` 不会自动进入 WBA，宿主通过渠道图片地址加载。下次实际发版先按索引递增版本、正常打包，并将图片与代码、清单、新包及索引一起提交发布。只复制图片不会更新索引；只打包不会发布图片。本次仅准备工程，旧 WBA、索引与线上版本未更新。
