# DYQuiet

一个面向个人自用场景的轻量 Android 小模块，只针对自己的设备和环境维护，不作通用适配或使用指导。

当前版本：**0.0.25（25）**

运行环境：一加 13 / Android 16（API 36）/ LSPosed 2.2.3（API 102）/ 抖音 41.6.0。
项目按当前设备上的版本编写，不承诺其他版本的兼容性。

## 功能范围

内置规则默认全部启用，不提供设置页、配置页或网络权限。

| 场景 | 行为 |
| --- | --- |
| 关注、回关类通知（含合并展示） | 隐藏整条通知，不贡献未读计数 |
| 作品 / 评论 / 弹幕被点赞（含粉丝、合并点赞） | 隐藏整条通知，不贡献互动未读计数 |
| 作品被收藏（含合并收藏） | 隐藏整条通知，不贡献互动未读计数 |
| 主消息页“互动消息”摘要 | 最新事件属于被隐藏类型时不显示该摘要；仍可点入处理保留下来的评论和回复 |
| 个人主页“发作品让更多人看到”等发布引导气泡 | 隐藏气泡及其独立外层容器，不留空卡片 |
| 应用内社交推送 | 按服务端结构化 `aggr_notice_type` 拦截；无分类时才使用保守文案兜底 |
| Android 系统通知 | 在 `NotificationManager` 发送入口拦截，检查通知 extras 中的结构化分类 |
| 评论、评论回复、@、访客、未知类型 | 保留；未知数据默认放行 |
| 私聊消息与未读红点 | 不修改 |

被隐藏的计数只影响当前进程内的展示，不写入抖音数据，不删除服务器上的消息，也不改写通知已读状态。

## 设计

```text
app/src/main/java/io/lselisi/dyquiet/
├── DyQuietModule.java             唯一入口：包名守卫与功能注册
├── HookSupport.java               libxposed 方法 / 构造器适配与失败隔离
├── core/
│   ├── NoticeAccess.java          反射读取抖音通知对象，不依赖编译期混淆类
│   └── NoticeFilter.java          非破坏性过滤列表
├── rules/                         纯 Java 策略层，可脱离设备单测
│   ├── DyQuietRules.java          通知类型 → 隐藏规则
│   ├── UnreadRules.java           未读分组 → 保留计数
│   └── PushRules.java             推送结构化分类与保守文案兜底
├── features/                      每个原生入口一个独立功能文件
│   ├── NoticeListFeature.java     互动消息列表
│   ├── NoticeCountFeature.java    未读计数
│   ├── NoticePreviewFeature.java  主消息页互动摘要
│   ├── PromoCardFeature.java      主页发布引导气泡
│   ├── InAppPushFeature.java      应用内推送
│   └── NotificationPushFeature.java 系统通知最终闸门
└── util/Diag.java                 默认静默的诊断出口
```

### 如何增加规则

- **新增要隐藏的原生通知类型**：先在真机采样，再在 `rules/DyQuietRules.java` 的 `NOTICE_RULES` 增加一行，并在 `tests` 中补正反用例。原生列表、互动摘要和计数策略共享这一定义。
- **新增需要从互动计数中扣除的分组**：在 `rules/UnreadRules.java` 的 `INTERACTION` 中加入分组；关注类放 `FOLLOW`。评论原始未读来自分组 `44`，作为互动未读的最低保留值。
- **新增要隐藏的推送分类**：改 `rules/PushRules.java`，应用内和系统通知两个推送入口共享；结构化分类命中时不再猜测文案。若同一业务同时出现在原生通知和推送中，应分别按两边的真实结构补充规则并各自验证。
- **新增独立的界面组件**：在 `features/` 新建一个内聚类，封装该组件所需的入口，再在 `DyQuietModule.onPackageLoaded` 注册一行；不要把新逻辑塞进已有功能类。

依赖方向固定为 `features → core / rules`，`rules` 不反向依赖 Android 或 Xposed；所有 hook 异常都放行原始调用。

## 构建与测试

项目不依赖 Gradle，脚本直接使用 Android SDK、JDK 与仓库内的编译期 API 存根：`aapt2 → javac → d8 → zipalign → apksigner`。

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\test.ps1
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\build.ps1
```

默认 SDK 路径为 `C:\Users\lselisi\AndroidSdk`，可通过 `build.ps1` 的 `-AndroidSdk`、`-Jdk`、`-BuildTools`、`-Platform` 覆盖。版本号只在 `app/src/main/AndroidManifest.xml` 维护，发布物输出到 `dist/DYQuiet-<version>.apk`。签名密钥不入库：脚本优先使用本机 `signing/dyquiet-debug.jks`，否则回退到标准 Android 调试密钥；也可通过 `-Keystore`、`-KeystoreAlias`、`-KeystorePass` 指定自己的密钥。

- 包名：`io.lselisi.dyquiet`；应用名：`DYQuiet`。
- 版本从 `0.0.1（1）` 起逐次递增到 `0.0.25（25）`；`0.0.25` 是首个正式公开版本。
- `docs/cover.png` 是 LSPosed 列表中显示的模块封面，`scripts/draw_cover.py` 可重新绘制各密度图标。
- APK 仅 70,463 字节；封面、策略与全部功能均编译进同一模块，无原生库、无第三方运行时依赖。

## 验证状态

已在本机完成：

1. 纯规则回归测试 **80 项全部通过**。
2. 干净重装并启用 `0.0.25（25）` 后，在抖音 41.6.0 真机确认：
   - 主消息页不再出现关注行，仅剩的互动消息若最新事件是点赞，摘要被收起且不显示互动计数；
   - 点入互动消息后，点赞、收藏、关注条目消失，评论、评论回复、访客条目保持原顺序；
   - “我”页的发布引导气泡消失，下方作品区正常上移，没有残留空卡片或影响其他入口。
3. LSPosed 静态作用域与清单均只声明 `com.ss.android.ugc.aweme`，模块无启动 Activity。

边界说明：

- 应用内推送与系统通知通道已实现并通过纯策略测试，**尚未获得可控的真实点赞/关注推送样本做端到端验证**；对于不带结构化分类的旧式推送，只对非常明确的完整短句启用文案兜底，拿不准就放行。
- 升级抖音后混淆名、分组 ID 或推送结构可能变化；此时应重新采样并更新对应策略，不要通过叠加入口补丁绕过设计。
- 安装新版本后若 LSPosed 将模块开关复位，请在 LSPosed 中重新启用并强行停止、重开抖音。
