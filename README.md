# 开源商店 · OpenSource Store

独立开发的 Android 多源项目发现与管理工具。目标是三星 One UI 风格，但不隶属于三星或其他软件商店。

## v1.0.3 内测版（待 CI 与真机验证）
- 新增 GitHub 官方设备授权（需自行注册 OAuth App 并启用 Device Flow，填写公开 Client ID）。仅公开资料与仓库，Android Keystore AES-GCM 加密令牌，不申请仓库写入权限。可读取本人公开仓库及公开星标（每项最多 500 个），导入本地收藏，保留已有应用绑定。退出本机不等于撤销 GitHub 授权。
- 发现页新增人工精选中文应用推荐，使用官方 GitHub 仓库及 Release。不是自动中文识别。
- 新增更新页面的添加绑定入口，导入仓库后直接选择本机应用；支持系统应用、明确的单选确认、刷新与绑定列表；导入失败保留输入及错误提示。
- 仍需手动关联 GitHub/GitLab 项目；更新候选仅作参考，尚未实现固定正式签名。
- 新增 APK 提取：选择系统/第三方应用、批量备份、目录选择、分享。单体 APK 原样复制；分包 ZIP 含全部当前安装的分包，不含应用数据，不支持 ZIP 直接安装。
- 首页新增显眼的 APK 提取入口；独立首页搜索状态；软件源图标改为通用功能符号（不是官方商标）；悬浮底栏半透明效果调整。
- Kotlin / Compose / Android SDK 35 / JDK 17；包名 com.ggshaown.opensourcestore。
- GitHub、GitLab.com 公开项目搜索、仓库导入、正式 Release 查看、APK 下载入口。
- 本地收藏、手动绑定本机应用包名、基于可比较数字版本的候选更新检查；后台每日检查最多 20 个绑定项目。
- 从本机选择单体 APK，检查 packageName、versionCode 与已安装版本的签名一致性；系统安装器负责最终安装校验。签名轮换暂不自动接受。
- 首页多源入口、分类搜索、设置、浅色/深色/系统主题、半透明悬浮导航。
- APKMirror、F-Droid、IzzyOnDroid、Google Play 等初版仅外部网页入口，未实现原生索引或跨源自动匹配。
- 不使用 ONE STORE 的私有源码，不复制其服务器接口，不内置账号令牌。

## 后续
Room 数据库、原生 F-Droid 索引、自动包名匹配、GitHub OAuth、分包 ZIP 恢复安装、完善下载管理、真正实时背景模糊、正式版签名与独立更新均待实现。
本版使用 SharedPreferences，Android 系统下载管理器，手动 APK 检查及系统安装确认。系统后台调度并非精确时钟；公开 API 有请求额度限制。版本候选不等于验证过的更新。

## 构建
Actions → Build OpenSourceStore Debug APK → Run workflow → main。
需要 Android SDK 35、JDK 17、Gradle 8.10.2。CI 会执行版本比较单测并打包。
测试包使用临时 debug 签名，不保证未来覆盖升级。正式签名配置完成后再正式发布。
本仓库目前尚未选择开源许可证；代码为独立编写，第三方依赖各自遵循其许可证。

- 收藏页新增 GitHub 网页书签，独立本地保存名称、HTTPS URL、自定义标签；支持搜索、筛选、复制、编辑、删除、浏览器打开。不需要账号授权；尚未实现云端同步。

## 固定签名与正式构建（待配置）
- 正式构建工作流 Build signed OpenSourceStore Release 仅手动触发，缺少密钥时明确失败，不生成伪正式包。管理员需安全生成并离线备份固定密钥库，通过 GitHub Actions Secrets 设置 OSS_SIGNING_STORE_BASE64、OSS_SIGNING_STORE_PASSWORD、OSS_SIGNING_KEY_ALIAS、OSS_SIGNING_KEY_PASSWORD。禁止在公开代码、聊天、构建日志或产物中泄露密钥。构建检查 APK 签名证书、包名、非 debug 属性及 SHA-256。当前仍未配置正式密钥，自动构建仍为 debug。权限全面审查和真机测试尚未完成。
