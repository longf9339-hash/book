# LeafBooks · 书页

一款受 Apple Books 阅读体验启发的轻量级安卓阅读器。免费开源、无广告、无需应用账号，支持离线阅读。

## 下载 v0.5.3

- **[国内下载（Gitee）](https://gitee.com/van0917/leafbook/releases/download/v0.5.3/LeafBooks-0.5.3.apk)**
- [国际下载（GitHub）](https://github.com/longf9339-hash/book/releases/download/v0.5.3/LeafBooks-0.5.3.apk)
- [历史版本与更新记录](https://github.com/longf9339-hash/book/releases)

Android 8.0+，支持 arm64-v8a、armeabi-v7a、x86_64。

## v0.5.3 更新

- 解析 EPUB3 nav 目录、嵌套章节与锚点，兼容 EPUB2 NCX。
- 阅读工具栏覆盖显示，呼出、关闭不改变阅读区域大小。
- EPUB 横向分页使用实际 CSS 页宽绝对定位，减少累积偏移。
- 保留 TXT 完整行分页与阅读数据。

- 文本按完整行分页，按原文字符区间定位，支持左右、上下翻页和连续滚动。
- TXT 自动识别章节标题（第一章、Chapter 1、序章等），支持目录跳转；默认尽量填满页面，可在阅读设置中开启章节另起一页；原文、书签和标记位置不变。
- 优化 EPUB 原版排版、漫画图片适配、文字搜索及阅读位置保存。

## 主要功能

- **多格式阅读**：EPUB、PDF、TXT、MOBI、AZW/AZW3、FB2、DOCX、ODT、RTF、Markdown、HTML、CBZ 及常见图片。
- **沉浸式阅读**：全屏、字号、行距、字距、页边距、主题、日语竖排、横屏双栏及平板适配。
- **阅读辅助**：书签、笔记、多色标记、搜索、系统朗读、自动滚动及在线翻译。
- **私人书库**：封面提取、分类、批量导入、重复检测、阅读统计及本地 ZIP 备份恢复。
- **在线书源**：公开图书资源、自定义授权 HTTPS 书源、OPDS 及前台下载队列。
- **多语言**：简体中文、日本語、English。

## 安装与升级

官方发行版使用固定签名，可覆盖安装同签名旧版。早期临时签名版本可能不兼容；升级前请备份书籍和阅读数据，避免直接卸载旧版。

## 使用说明

仅支持无 DRM 文件。部分格式采用正文提取，复杂排版兼容性仍在完善；标记及朗读需使用纯文本阅读模式。在线书源与翻译需要联网，暂不支持云同步及后台断点续传。

## 开源与反馈

- [GitHub 主仓库](https://github.com/longf9339-hash/book)
- [Gitee 国内镜像](https://gitee.com/van0917/leafbook)
- [问题反馈](https://github.com/longf9339-hash/book/issues)

原生 Android Java 开发，MIT License。Kindle 格式解析使用 LGPL libmobi，详见 [第三方许可及源码说明](third_party/LIBMOBI.md)，对应源码随发行版提供。

欢迎体验、反馈与贡献。

