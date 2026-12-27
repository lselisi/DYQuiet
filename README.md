# DYQuiet

一个面向抖音的轻量 LSPosed 插件，按个人设备和当前版本自用维护，不承诺其他机型或抖音版本的兼容性。

- 当前版本：**0.0.35（35）**
- 运行环境：一加 13 / Android 16 / LSPosed 2.2.3
- 目标应用：普通版抖音 `com.ss.android.ugc.aweme` 41.6.0
- 包名：`io.lselisi.dyquiet`

接手维护请先阅读 [交接说明](docs/HANDOFF.md)。

## 功能概览

内置规则默认启用，无设置页、配置页或网络权限。

- 收起关注、点赞、收藏类的社交打扰，包括对应的列表条目、未读计数与摘要。
- 隐藏个人主页的发布引导提示，不影响作品列表与其他入口。
- 对匹配的推送同样进行过滤，未知或无法识别的数据默认放行。
- 保留评论、回复、@、访客和私聊。

修改仅发生在当前进程的展示层，不写入抖音数据，也不删除服务器消息。

## 项目结构

源码位于 `app/src/main/java/io/lselisi/dyquiet/`：

- `rules/`：纯 Java 策略，集中定义通知、未读计数和推送的过滤范围。
- `features/`：各入口的独立适配，包括消息列表、计数、摘要、发布引导及推送。
- `core/`：通知对象读取、推送类别提取与预览展示策略。
- `util/`：默认静默的诊断出口。

新增规则优先改 `rules/` 并在 `tests/` 补用例；独立界面组件新增一个 feature 文件，再在 `DyQuietModule` 注册，不在旧逻辑上叠补丁。

## 构建与测试

无需 Gradle，使用 Android SDK、JDK 与仓库内的编译期存根直接构建：

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\test.ps1
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\build.ps1
```

版本号只在 [AndroidManifest.xml](app/src/main/AndroidManifest.xml) 维护，产物输出到 `dist/DYQuiet-<version>.apk`。签名密钥不入库；脚本支持 `-Keystore`、`-KeystoreAlias`、`-KeystorePass`，未指定时使用标准 Android 调试密钥。封面为 `docs/cover.png`，模块作用域仅包含普通版抖音。

## 验证状态

- 规则与展示策略回归测试 94 项全部通过。
- 0.0.35 已在本机安装并启用：互动消息列表继续只折叠命中的行并保留原始适配器数据；隐藏行使列表无滚动距离时，通过抖音原生加载回调继续请求下一页，已观察到更早的评论、回复、@ 等允许内容正常加载。主消息页摘要与发布引导沿用已验证的过滤逻辑。
- 0.0.35 同时统一了应用内与系统通知的推送类别判定（含允许或未知类别时整条放行），并修复互动未读在评论计数尚未到达或为负值时的误压问题。
- 0.0.35 的正式构建已恢复静默，临时诊断代码与诊断包已清理。
- 推送通道尚无真实点赞/关注/收藏推送样本完成端到端真机验证；互动列表到达历史最末端时的停止行为也仍待小数据量账号进一步确认。
- 抖音升级后混淆名、分组 ID 或推送结构可能变化，需要重新采样并更新策略。

## 发布约定

- GitHub Release 只保留版本标签与对应的正式 APK，不附加说明、更新日志或自动生成的 Release Notes；已发布版本也遵循同一约定。
- 发布标签使用 `v<versionName>`，例如 `v0.0.34`；本地构建、验证和已知风险见 [交接说明](docs/HANDOFF.md)。
