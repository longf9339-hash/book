# LeafBooks · 书页

[![下载 Android APK](https://img.shields.io/badge/Android-下载最新版-896747?style=for-the-badge)](https://github.com/longf9339-hash/book/releases/latest)

## 最新版下载

- [下载 LeafBooks v0.5.0 APK](https://github.com/longf9339-hash/book/releases/download/v0.5.0/LeafBooks-0.5.0.apk)
- [所有发布版本 / Releases](https://github.com/longf9339-hash/book/releases)
- [构建记录 / Actions](https://github.com/longf9339-hash/book/actions)

Android 8.0+，支持 arm64-v8a、armeabi-v7a、x86_64。正式发布使用固定 LeafBooks 签名，可覆盖使用相同签名的旧版；请勿卸载旧版来尝试升级。

一款受 Apple Books 简洁阅读体验启发的独立安卓离线阅读器。无广告、无需应用账号，不使用苹果商标素材。在线书源使用 HTTPS，网站账号由网站管理。

## v0.4.1
- 横屏紧凑主页，动态书架列数及封面尺寸；窄高屏幕也能自适应。
- 横竖屏切换保留当前阅读文字位置，PDF/漫画横屏整页适配。
- 旋转时保持 WebView、登录会话和下载任务，不重建 Activity。
- 构建产物名区分 signed（固定私钥）和 preview-debug（临时签名）。首次配置私钥可运行 scripts/setup-signing.ps1，脚本自动写入 GitHub Secrets 并触发编译。

## v0.4.0
- 主页合并书库与最近阅读筛选，保留独立书源入口；可将常用授权书源固定到主页底部。
- 网页加载进度条；下载显示文件大小、百分比（服务器提供总大小时）、平均速度，可取消、重试。
- 改善 HTTPS 跳转、同站 Referer、Cookie、响应文件名识别、超时与错误提示；支持长按链接下载。
- 脚本生成或临时 blob 下载仍可能需要系统浏览器下载后手动导入。
- 新增 Windows 一次性签名配置脚本 [scripts/setup-signing.ps1](scripts/setup-signing.ps1)，在安装 JDK 17 与 GitHub CLI 并登录后运行。私钥仅保存在本机及 GitHub Actions Secrets，禁止提交到公开仓库。新密钥不能匹配之前的临时 debug 签名。

## v0.3.0
- 新增沉浸式全屏阅读，取消底部翻页栏；点击中间呼出顶部菜单，手势继续有效。
- 支持 EPUB、PDF、TXT、Markdown、HTML/XHTML、FB2、DOCX、CBZ 和 JPG/PNG/WebP 等图片。DOCX、FB2、HTML 采用文本阅读，不保证原始排版。
- EPUB/FB2 提取内嵌封面，PDF 使用第一页，CBZ 使用首张图片；没有封面时保留替代封面。旧书库自动补充封面缓存。
- 内置合法书源：Project Gutenberg、Standard Ebooks、青空文庫、DOAB、OpenStax、Wikisource；可配置自己的授权 HTTPS 书源。
- WebView 保留网站 Cookie 和本地存储，网站会话过期时仍需重新登录。HTTPS 下载经确认后自动导入支持格式；不绕过 DRM 或访问限制。
- 新增 INTERNET 权限仅用于在线书源，阅读与本地书库依然可离线使用。
- 暂不支持 MOBI、AZW/AZW3、KFX、CBR、DjVu、CHM、RTF 及带 DRM 文件，建议使用有权转换的 EPUB/PDF。

## v0.2.0
- 默认简体中文，可切换日本語、English，保存语言偏好。
- 自适应手机、平板与横竖屏书架，动态调整封面和阅读边距。
- 支持左右滑动、点击屏幕两侧翻页，手势可分别启停，并可反转方向。
- EPUB/TXT 按可视阅读区域翻动，EPUB 在章节边界跳转；PDF 按页翻动。
- 保留导入、搜索、最近阅读、字号、三种阅读主题及阅读位置。
- Android 8.0+；原生 Java，无第三方运行库。

## APK
从页面顶部的 Releases 下载独立 APK，无需解压。Actions 保留开发构建记录。

## 签名及覆盖安装
应用 ID 保持为 io.leafbooks.reader，版本号递增。要覆盖安装，必须使用与已安装 APK 相同的私钥。v0.1.0 的 CI 使用临时 debug 签名，未保存私钥，无法保证与其覆盖安装兼容。
在 GitHub 仓库 Settings → Secrets and variables → Actions 中添加以下 repository secrets（不要把私钥提交到公开仓库）：
- LEAFBOOKS_KEYSTORE_BASE64：原 JKS/keystore 文件的 Base64
- LEAFBOOKS_STORE_PASSWORD：密钥库密码
- LEAFBOOKS_KEY_ALIAS：密钥别名
- LEAFBOOKS_KEY_PASSWORD：密钥密码

如果无法取得旧私钥，可为后续版本创建新的专用私钥并安全备份。所有后续构建使用同一私钥。未配置时构建仍会生成临时 debug APK，但不保证覆盖升级。切勿直接卸载仍有书籍数据的旧版本；先备份原始文件。v0.5.0 支持本地 ZIP 备份与恢复。

## 本地编译
JDK 17、Android SDK 35、Build Tools 35.0.0、Gradle 8.9。配置 ANDROID_HOME 或 local.properties，运行 `gradle :app:assembleDebug`。

## 当前限制
支持无 DRM EPUB 原版资源渲染及纯文本模式；复杂排版仍需兼容性测试，笔记与标记在纯文本模式下使用，尚无云同步。TXT 支持 UTF-8、带 BOM 的 UTF-16 及 GB18030 回退；其他字符编码可能需要转换。PDF 使用 PdfRenderer。书籍导入后保存在应用私有目录。页面翻动为视口滚动，不是仿真翻书动画。

MIT License.

<!-- Rebuild v0.4.1 after signing configuration. -->

## v0.4.2
- 优化主页视觉层次、封面间距、搜索框、导入按钮和书源卡片；保留横屏及签名配置。

- v0.4.2：取消书源收藏及主页书源卡片，仅保留底部书源入口；自定义书源仍可使用。

## v0.5.0 initial implementation
底部三栏、阅读排版调节、OLED/系统阅读主题、音量键翻页、章节列表、文本搜索、系统朗读、自动滚动、书签笔记、ODT 文本提取。其他计划功能尚未实现；不宣称 MOBI/AZW3 或完整 EPUB 排版支持。

### v0.5.0 扩展
- EPUB 本地资源渲染、竖排、横屏双栏；纯文本模式保留标记及朗读。
- PDF 白边裁剪、双指缩放；OPDS 1.x Atom 基础浏览与下载；下载记录、网页翻译、估算阅读时间、过渡动画。
- 平板书库双栏、封面取色。
- Kindle MOBI/AZW/AZW3：CI 通过固定版本 LGPL libmobi 独立动态库提取无 DRM 正文。RTF 为基础文本提取。详见 third_party/LIBMOBI.md；本地构建需同样获取 libmobi 源码。
- 原生解析、复杂 EPUB、跨设备显示和签名均需编译及真机验证。尚不支持真正纸张卷曲动画、应用内翻译模型或后台多任务下载队列。

- 新增 OPDS 多选顺序下载队列、应用内在线翻译网页（发送前确认）。下载队列仅在应用前台有效；仍不是离线翻译或后台断点续传。翻页使用滑动过渡而非纸张卷曲。
