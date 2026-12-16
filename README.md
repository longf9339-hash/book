# LeafBooks · 书页

一款受 Apple Books 简洁阅读体验启发的独立安卓离线阅读器。无广告、无需账号，不使用苹果商标素材，不申请网络权限。

## v0.2.0
- 默认简体中文，可切换日本語、English，保存语言偏好。
- 自适应手机、平板与横竖屏书架，动态调整封面和阅读边距。
- 支持左右滑动、点击屏幕两侧翻页，手势可分别启停，并可反转方向。
- EPUB/TXT 按可视阅读区域翻动，EPUB 在章节边界跳转；PDF 按页翻动。
- 保留导入、搜索、最近阅读、字号、三种阅读主题及阅读位置。
- Android 8.0+；原生 Java，无第三方运行库。

## APK
前往 [Actions](https://github.com/longf9339-hash/book/actions)，选择成功的 Build APK，下载 LeafBooks-0.2.0-APK，解压安装。

## 签名及覆盖安装
应用 ID 保持为 io.leafbooks.reader，版本号递增。要覆盖安装，必须使用与已安装 APK 相同的私钥。v0.1.0 的 CI 使用临时 debug 签名，未保存私钥，无法保证与其覆盖安装兼容。
在 GitHub 仓库 Settings → Secrets and variables → Actions 中添加以下 repository secrets（不要把私钥提交到公开仓库）：
- LEAFBOOKS_KEYSTORE_BASE64：原 JKS/keystore 文件的 Base64
- LEAFBOOKS_STORE_PASSWORD：密钥库密码
- LEAFBOOKS_KEY_ALIAS：密钥别名
- LEAFBOOKS_KEY_PASSWORD：密钥密码

如果无法取得旧私钥，可为后续版本创建新的专用私钥并安全备份。所有后续构建使用同一私钥。未配置时构建仍会生成临时 debug APK，但不保证覆盖升级。切勿直接卸载仍有书籍数据的旧版本；先备份原始文件。当前版本没有书库导出功能。

## 本地编译
JDK 17、Android SDK 35、Build Tools 35.0.0、Gradle 8.9。配置 ANDROID_HOME 或 local.properties，运行 `gradle :app:assembleDebug`。

## 当前限制
EPUB 为无 DRM 文本阅读，尚不支持完整富文本排版、图片、笔记、云同步。TXT 使用 UTF-8。PDF 使用 PdfRenderer。书籍导入后保存在应用私有目录。页面翻动为视口滚动，不是仿真翻书动画。

MIT License.
