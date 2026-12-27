# DYQuiet 交接说明

> 面向后续接手维护的开发者或新对话。先读本文件与根目录 `README.md`，再读当前源码和 `git log`。本文件记录状态、边界和风险，不替代源码。

## 1. 项目定位与硬约束

- **目标**：在普通版抖音中安静地收起指定社交打扰，保留正常评论与私聊体验。
- **使用范围**：只按机主本人的一加 13、Android 16（API 36）、LSPosed 2.2.3（API 102）、普通版抖音 `com.ss.android.ugc.aweme` 41.6.0 维护；不承诺其他机型、系统或抖音版本兼容。
- **模块**：包名 `io.lselisi.dyquiet`，应用名 `DYQuiet`，当前版本 **0.0.35（35）**。
- **工作区**：仅为 `C:\Users\lselisi\Downloads\DYQuiet项目`。不要读取或写入其他项目的工作区；早期的 CX 项目只作过只读参考，不属于本项目。
- **轻量原则**：无桌面启动图标、无设置页、无配置页、无网络权限；LSPosed 中使用 `docs/cover.png` 作封面，模块作用域只声明普通抖音。
- **默认策略**：内置规则全部启用；未知或无法识别的数据默认放行；不以破坏性方式修改抖音数据或服务器消息。
- **保护对象**：对我的评论、回复、@、访客、私聊、普通聊天/群消息不屏蔽。内置隐藏项为用户确认过的关注、点赞（作品/评论等）、收藏以及个人主页“发作品让更多人看到”发布引导；匹配的点赞/关注/收藏推送也应屏蔽。
- **工程要求**：结构清晰、轻量、模块化、易维护，优先在策略层扩展，不在旧逻辑上叠补丁。行为不确定时先确认；不要杜撰 API、测试结果或真机验证结论。

## 2. 当前状态

- 源码与文档在 `main`，当前正式版本 **0.0.35（35）**；本机已安装并启用。
- 正式构建为静默模式：`Diag.VERBOSE = false`；只保留异常时的 `warn` 诊断出口。开发时临时打日志可以，但提交和发布前必须恢复静默。
- 回归测试：`DyQuietCoreTest` **94 项通过**。
- 真机已确认：
  - 主消息页：关注条目不计入未读；互动消息最新原始事件是隐藏类别时，不泄露其文本、不显示其带来的红点/未读数；有可复用的上一条可见摘要时沿用，冷启动无安全摘要时显示中性文案“查看评论与回复”。
  - 互动消息明细：只把命中行折叠为零高度，原始适配器数据不动；隐藏行导致列表无法继续滚动时，模块通过适配器原生回调请求下一页。诊断包中已观察到原始条目持续增长以及较早的评论、回复、@ 消息正常加载；正式包滑动也确认可加载更早历史。
  - 个人主页：“发作品让更多人看到”卡片隐藏，作品区与私密作品入口保留；停留和切页再返回保持隐藏。
  - 未读计数：诊断包真机日志确认互动计数读取前会同步读取 44 评论分组；评论值缺失或为负时已改为放行原始互动计数，计数器存储实例切换时会清空缓存。
- 尚无真实点赞/关注/收藏推送样本完成端到端真机验证；推送部分只有策略测试和静态分析，这是当前最大的未验证面。互动列表到达历史最末端时的停止行为也尚未在本机大数据量账号上实际滑到尽头确认。

## 3. 目录与职责

| 路径 | 职责 |
| --- | --- |
| `app/src/main/java/io/lselisi/dyquiet/DyQuietModule.java` | LSPosed 入口；再次校验抖音包名，装配各 feature。 |
| `app/src/main/java/io/lselisi/dyquiet/HookSupport.java` | 反射查找并安装 Hook；当前按类名、方法名、参数个数匹配，异常模式为透传。 |
| `rules/DyQuietRules.java` | 明确列出的通知类型规则：33 关注、41 点赞、458 收藏；31 评论/回复/@ 必须保留。 |
| `rules/UnreadRules.java` | 未读计数纯策略及进程内原始值缓存；关注清零，互动类以评论未读数为上限，评论值未知时 fail-open。 |
| `rules/PushRules.java` | 推送类别及保守渲染文案规则；共享 `shouldSuppress` 统一两类入口的判定。 |
| `core/NoticeAccess.java` | 对抖音 `BaseNotice` 字段读取的反射边界。 |
| `core/PushCategoryExtractor.java` | 应用内与系统通知共享的结构化推送类别提取。 |
| `core/NoticePreviewPolicy.java` | 主消息页互动摘要的选择策略与中性兜底文案。 |
| `features/NoticeListFeature.java` | 绑定后视图折叠，保留抖音原生列表，并在无可滚动距离时调用原生加载更多回调。 |
| `features/NoticeCountFeature.java` | 读计数时计算展示值；同步读取评论分组，不写回存储。 |
| `features/NoticePreviewFeature.java` | Hook 互动消息摘要生成，保留可见摘要、阻断隐藏摘要。 |
| `features/PromoCardFeature.java` | 屏蔽主页发布引导控制器展示并隐藏原生气泡。 |
| `features/InAppPushFeature.java` | 应用内推送入口的类别/文案判断与批量过滤。 |
| `features/NotificationPushFeature.java` | `NotificationManager` 通知的最后过滤网。 |
| `util/Diag.java` | 默认静默诊断出口。 |
| `tests/src/io/lselisi/dyquiet/core/DyQuietCoreTest.java` | 无第三方测试框架的纯 JVM 策略回归。 |
| `scripts/test.ps1` / `scripts/build.ps1` | 无 Gradle 的测试与构建脚本。 |
| `libs/libxposed-api-102.0.0.jar`、`compile-stubs/` | 编译依赖与最小存根，不把存根打进 APK。 |
| `docs/cover.png`、`scripts/draw_cover.py` | LSPosed 封面及生成脚本。 |
| `dist/`、`signing/`、`.tmp/`、`.build/` | 本地生成物，均被 `.gitignore` 忽略，不入库。 |

## 4. 关键实现与易错点

### 4.1 通知列表

- 只 Hook `com.ss.android.ugc.aweme.socialnotice.view.adapter.NotificationAdapterV2.onBindBasicViewHolder`。
- 原实现改写 `setData` / `LJLL` 的列表导致分页失效，**不要恢复这种做法**。现在原始 `x` 列表和位置完全保留，仅对命中的 holder `itemView` 做 `GONE`、高度/最小高度/边距归零，并用 `WeakHashMap` 保存原布局，在视图复用于可见行时恢复。
- 隐藏行仍占适配器位置，只是高度为零。不要假设 RecyclerView 的滚动/无障碍行为等同于真正移除数据项。
- 41.6.0 的通知列表没有安装原生上滑加载触摸监听（footer 的 `a` 为 `null`），因此隐藏行过多时不会自行触发加载。`NoticeListFeature` 在绑定行后检查：原始列表含隐藏项、RecyclerView 非空可见、`canScrollVertically(1)` 为 false、适配器 `q` 回调存在且 `currentStatus()` 为 `2`（可上拉/错误重试）或 `-1`（空闲），才调用 `q.loadMore()`；每个适配器在原始列表条目数不变时最多请求一次，`0`（加载中）和 `1`（已无更多）一律跳过。异常全部 fail-open。

### 4.2 主消息页预览

- Hook `AbsInteractiveNoticeSessionInteract.LJJIJIL(String)`。先让原生 `chain.proceed()` 生成文本，再读取 `this.v`；抖音在生成过程中填充该字段，调用前读可能还是 `null`。
- `u` 是计数分组，默认按 456。允许且非空的可见通知用原生文本并写入进程内 `LAST_VISIBLE`；隐藏或缺失通知绝不复用抖音原生缓存中可能属于隐藏项的文本，只取我们缓存的上一条可见文本；无缓存用 `通知预览策略.FALLBACK = "查看评论与回复"`。
- 该缓存是进程内、按分组保存的展示文本，不持久化，不区分账号，不会自动过期。详情分页和主摘要走不同路径，改摘要逻辑不应再改适配器列表。

### 4.3 未读与推送

- 计数 Hook 针对混淆类 `X.1I85.LIZIZ(int,int)`、`X.1I85.LIZ(int)`、`X.1I1u.LJFF()`；只改读出的返回值，不写存储。原始评论未读分组为 44，关注 401，其他互动别名列表见 `UnreadRules`。读取互动分组前会同步调用计数存储的 `LIZ(44)` 取得真实评论数；评论数缺失或为负时不压互动计数，避免评论红点被误隐藏。存储实例切换时清空进程内原始值缓存；重入调用直接放行。
- 推送规则以 `aggr_notice_type` 等结构化字段为主，缺失时才用渲染文案，且文案匹配故意保守。两条通道共用 `PushCategoryExtractor` 提取全部类别，并共用 `PushRules.shouldSuppress`：只要类别集合中出现允许或未知类别就整条保留，仅当类别非空且全部属于隐藏集合时才屏蔽。总计数方法 `X.1I1u.LJFF()` 仍只记录，不调整。
- LSPosed 当前版本安装更新后，偶发出现管理器里开关看似开启、实际抖音进程仍加载旧模块或未激活。更新后建议在 LSPosed 详情页确认，必要时开关一次，随后 `am force-stop com.ss.android.ugc.aweme` 再启动测试。

### 4.4 主页发布引导

- Hook 控制器 `PandaCardEntriesRichExt` 的三个展示方法并返回 `null`，同时 Hook `ProfileBubbleLayout` 构造后隐藏该气泡及其唯一子视图包装层。只隐藏目标气泡，不隐藏其他主页卡片、作品标签页或页面入口。

## 5. 构建、测试与安装

无需 Gradle，使用本机 Android SDK、JDK 与仓库内编译期库：

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\test.ps1
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\build.ps1
adb install -r .\dist\DYQuiet-0.0.35.apk
```

- 版本号只在 `app/src/main/AndroidManifest.xml` 的 `versionName` / `versionCode` 维护；正常迭代从 `0.0.1（1）` 递增。产物为 `dist/DYQuiet-<version>.apk`。
- 本地签名密钥在 `signing/dyquiet-debug.jks`（已被忽略），**保留好，不要提交、外传或误删**。丢失后新包签名不一致，无法覆盖升级本机已装模块。脚本在未传 `-Keystore` 时也支持标准 Android 调试密钥；个人正式发布使用本地 `signing/` 密钥。
- 构建脚本默认 `C:\Users\lselisi\AndroidSdk`、JDK 在 `%USERPROFILE%\.jdks`、BuildTools `36.0.0`、平台 `android-36`，换机器可用参数覆盖。
- 只保留当前正式版 APK，不把 `0.0.26`–`0.0.33` 等开发包当正式包分发；`.build/`、`.tmp/`、`dist/*.idsig`、旧 APK 均为可清理本地文件。
- 真机验证前确认：`adb devices` 在线、`dumpsys package io.lselisi.dyquiet` 的版本正确、LSPosed 中模块已启用且作用域仅抖音；需要观察模块内部诊断时临时打开 `Diag.VERBOSE`，验证后关闭并重新构建。

## 6. 已知风险与建议优先级

以下为代码审查发现的可预见风险，不代表当前目标版本已全部复现为故障；修复前先真机采样验证。

1. **已处理（仍需真实推送样本）：混合类型推送与双通道不一致。**
   - 0.0.35 已把应用内与系统通知的类别提取、判定收敛到共享组件；包含允许/未知类别时整条保留，只有全部为隐藏类别才屏蔽。已补策略测试，但仍缺真实聚合点赞+评论推送样本端到端验证。
2. **已处理（仍需更多真机样本）：未读评论计数依赖缓存时机与静态状态。**
   - 0.0.35 在读取互动分组前同步读取 44 评论计数；缺失或负值时 fail-open，原始值缓存随存储实例切换清空。总计数 `X.1I1u.LJFF()` 仍只记录不调整，账号切换与异步时序仍需更多样本验证。
3. **已处理（边界待补样本）：隐藏行过多时分页可能无滚动距离。**
   - 0.0.35 通过适配器原生 `loadMore()` 回调主动请求下一页，每个数据批次最多一次，且排除加载中与已无更多状态。真机已确认列表可继续加载；本机历史很长，尚未实际滑到最末端确认停止边界。
4. **中：预览缓存的时效与兜底体验。**
   - 不区分账号，旧评论删除/已读后仍可能显示旧摘要。冷启动即使有未读评论但最新是隐藏项，也只能显示通用兜底。可考虑从已读取原始列表提取最新允许未读项，并在账号切换/清空时失效。
5. **中：发布引导 Hook 范围较宽。** 整个控制器和全部原生气泡构造均被 Hook；目标版本实测只命中目标卡片，升级后需确认没有误伤其他主页提示。
6. **中：Hook 仅按名称与参数个数匹配。** 抖音更新出现同参数数量重载时可能静默挂错方法；可在保留可读性的前提下增加签名核验。
7. **可维护性：规则分散。** 数字通知类型、未读分组、推送字符串分别在三个规则类；新增规则可能漏改一处，可收敛成规则目录。
8. **测试缺口。** 94 项都是纯 JVM 策略测试，已覆盖推送混合类别判定和未读计数 fail-open/清缓存，但仍不覆盖 Android Hook、JSON 载荷提取、跨通道实际执行、零高度分页和视图复用。

## 7. 发布与交接约定

- GitHub 仓库：<https://github.com/lselisi/DYQuiet>。
- 版本标签沿用 `v0.0.xx`；当前已发布标签：`v0.0.25`、`v0.0.34`。
- GitHub Releases 区**只保留版本标题/标签和对应正式 APK 附件，不填写说明、更新日志或自动生成 Release Notes**。新建发布时显式传空正文并关闭自动生成说明；整理历史发布时也清空旧版本说明。
- Release 附件命名与 `dist/DYQuiet-<version>.apk` 一致；不附加 `.idsig`、诊断包、密钥或测试日志。
- 交接时工作区只保留源码、文档、编译依赖和本地签名材料；`.build/`、`.tmp/` 已清理。重新构建会生成 `.build/`，再次交接前可删除。
