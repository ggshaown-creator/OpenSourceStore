# 开源商店 · OpenSource Store

独立开发的 Android 多源项目发现与管理工具。目标是三星 One UI 风格，但不隶属于三星或其他软件商店。

## v1.0.0 初版（待 CI 与真机验证）
- Kotlin / Compose / Android SDK 35 / JDK 17；包名 com.ggshaown.opensourcestore。
- GitHub、GitLab.com 公开项目搜索、仓库导入、正式 Release 查看、APK 下载入口。
- 本地收藏、手动绑定本机应用包名、基于可比较数字版本的候选更新检查；后台每日检查最多 20 个绑定项目。
- 从本机选择单体 APK，检查 packageName、versionCode 与已安装版本的签名一致性；系统安装器负责最终安装校验。签名轮换暂不自动接受。
- 首页多源入口、分类搜索、设置、浅色/深色/系统主题、半透明悬浮导航。
- APKMirror、F-Droid、IzzyOnDroid、Google Play 等初版仅外部网页入口，未实现原生索引或跨源自动匹配。
- 不使用 ONE STORE 的私有源码，不复制其服务器接口，不内置账号令牌。

## 后续
Room 数据库、原生 F-Droid 索引、自动包名匹配、GitHub OAuth、APK 拆分包提取、完善下载管理、真正实时背景模糊、正式版签名与独立更新均待实现。
本版使用 SharedPreferences，Android 系统下载管理器，手动 APK 检查及系统安装确认。系统后台调度并非精确时钟；公开 API 有请求额度限制。版本候选不等于验证过的更新。

## 构建
Actions → Build OpenSourceStore Debug APK → Run workflow → main。
需要 Android SDK 35、JDK 17、Gradle 8.10.2。CI 会执行版本比较单测并打包。
测试包使用临时 debug 签名，不保证未来覆盖升级。正式签名配置完成后再正式发布。
本仓库目前尚未选择开源许可证；代码为独立编写，第三方依赖各自遵循其许可证。
