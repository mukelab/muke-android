# muke-android

木刻（[muke](https://github.com/xxyangyoulin/muke)）的 Android 原生客户端，Kotlin + Jetpack Compose 实现。

后端通过 `/api/v1` 提供接口，路径、方法与传输模型以 OpenAPI 契约为唯一来源。`contracts/` 与 `scripts/generate-clients.py` 在本仓库和服务端仓库各存一份；修改契约后需在两个仓库分别运行生成并同步提交。

## 构建

需要 JDK 21 与 Android SDK（compileSdk 36）。

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

APK 输出：`app/build/outputs/apk/debug/app-debug.apk`。首次登录填写动态后端地址；静态导出站点不能提供登录和管理接口。debug 构建允许局域网 HTTP 便于本地联调，release 构建仅允许 HTTPS。

## 功能概览

- 动态、文章、草稿、图片上传与全屏查看，搜索与书签
- 原生评论与审核、点赞、通知列表
- 站点设置、模型配置、任务日志、导出与部署
- 插件管理、同步与插件原生描述页面
- 设备登录（Bearer 令牌 + 刷新轮换 + 设备撤销）
- 事件补拉与 UnifiedPush 后台推送（无需 Google Play 服务）

接口约定、设备认证与推送设计见服务端仓库 `docs/native-client.md`。
