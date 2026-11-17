## Context

### C++ 心跳的分层（只读考古，路径根为 `C:/lastWar/Server_2015021/`）

| 层 | 位置 | 内容 |
|---|---|---|
| 协议定义 | `cpp_lastwar/ThirdFunc/ProtoFile/*.proto` | 6 个按方向拆分的 proto：`GSToCS.proto:6` 8193 / `:18-22` `message Asking`、`SSToCS.proto:6` 8193、`GSToSS.proto:6` 16385、`CSToGS.proto`、`CSToSS.proto`、`SSToGS.proto:6` 24577 |
| 发送与接收逻辑 | `cpp_lastwar/GateServer/GSKernel/GSKernel_MainThread.cpp:127` `CheckCSConnect`、`:142` `CheckSSConnect`；`cpp_lastwar/CentralServer/CSBattleMgr/CSKernel_MainThread.cpp:146` `OnMsgFromSS_AskPing`、`:243` `OnMsgFromGS_AskPing`；`cpp_lastwar/SceneServer/SSBattleMgr/SSWorkThreadMgr.cpp:297` `CheckCSConnect` | 各服自己写定时器 Check 函数、消息注册表、`On*AskPing*` 处理函数 |
| 公共模块 | `cpp_lastwar/Share/Net/`（通用会话基类）、`cpp_lastwar/UCore/src/net/`（bufpool / ucconnection） | grep `ping\|heart` 零命中；`cpp_lastwar/ELogging/ELogging/Timer.h:15` 的 `HeartbeatCallback` 是通用定时器回调 typedef，不含 ping/pong 语义 |

结论：C++ 是「协议层共享、处理层归服」，且各服分散、没有公共 HeartbeatHandler 抽象。

### C++ ping 新鲜判据（本 change 补齐对象）

- `cpp_lastwar/CommonCPlus/Include/FBAll_Const.h:40`：`c_tSSPingCSCDTick = 1000 * 10`（10 秒），
  同行注释「20秒CS未收到SS消息则不分配战斗」。`:39` `c_tDefaultPingCDTick = 1000 * 160` 是 Gate 侧周期。
- `cpp_lastwar/SceneServer/SSBattleMgr/SSWorkThreadMgr.cpp:30-32`：构造期用
  `AddTimer(..., c_tSSPingCSCDTick, true)` 注册 `CheckCSConnect`，即 SS 每 10 秒 ping 一次 CS。
- `cpp_lastwar/CentralServer/CSBattleMgr/CSKernel_MainThread.cpp:146-159`：
  `OnMsgFromSS_AskPing(ICSSSInfo *piSSInfo, ...)` 解析 `SSToCS::AskPing`、用请求里的 time 组
  `CSToSS::PingRet`、`:156` 调 `piSSInfo->ResetPing()`、`:158` 回包。
- `cpp_lastwar/CentralServer/CSBattleMgr/CSSSInfo.cpp:58-60`：`ResetPing()` 即
  `m_tLastPingMilSec = GetUTCMiliSecond()`（**服务器本地当前时间**，不是请求里的 time）。
- `cpp_lastwar/CentralServer/CSBattleMgr/Net/SceneSession.cpp:120`：连接建立时
  `m_tLastPingMilSec = m_tLastConnMilsec`，避免刚注册就被判假死。
- `cpp_lastwar/CentralServer/CSBattleMgr/CSKernel_MainThread.cpp:300-334`
  `GetMiniBattleNumSS()`：`:316` `if (rsSSInfo.m_tLastPingMilSec + c_tSSPingCSCDTick * 2 < curTime) continue;`
  —— 判据是**选路时过滤**，不是定时剔除连接；只作用于 SS 实例池。
- **判据只对 SS 生效**：`OnMsgFromGS_AskPing`（`:243-257`）只回包，不更新任何 ping 时间；
  GS 侧 `m_tLastPingMilSec` 只在注册时初始化一次（`:212`），不参与 SS 选路。
  `CSUser::ResetPingTimer()`（`CSUser.cpp:516`）是客户端 ping 的另一套机制，不在本 change 范围。

### Java 现状

- 三个按方向拆分的 handler 在 `common/src/main/java/.../common/heartbeat/`，
  注解 `serverTypes` 分别为 CENTRAL / CENTRAL / SCENE，`peer` 分别为 GS / SS / GS。
- 注册链与包路径无关：`common/.../registry/MessageHandlerRegistry.java:43-54` 按注解分组，
  `common/.../scanner/MessageHandlerScanner.java:55-66` 按进程取组。
- `common/.../connection/ServerConnectionManager.java:697`：心跳调度
  `scheduleAtFixedRate(this::heartbeatTick, 5, 30, TimeUnit.SECONDS)`，**周期 30 秒**。
- `central-server/.../connection/SceneServerRegistry.java:152-154` `isUsable()` 只判
  `channel.isActive()`；`:75-90` `selectLeastLoadedSsid()` 与 `:98-106` `findChannel()` 共用它。
- `central-server/.../connection/SceneServerIdentity.java:30-35` 已提供 `readSsid(Channel)`，
  由 `SsAskRegisteHandler.java:59` 在注册时写入，无需自造全局反查表。
- `SsAskRegisteHandler.java:26-27` 以 `@Autowired(required = false)` 注入
  `SceneServerRegistry`，由 `CentralMiscConfiguration.java:55-56` 提供 bean；可作注入形态模板。
- `docs/.../details/02-Battle主循环-CS到SS建战实例选路与归属绑定.md:264`：明确记录
  「因 `SsToCsHeartbeatHandler` 在 common 无法回调 central 的注册表，改用
  `channel.isActive()` + 重连」——这是本次要推翻的结论。

## Goals / Non-Goals

**Goals：**

- 三个心跳入站处理器按各自 `serverTypes` 归到对应服务器模块，`common` 只保留协议层与发送层。
- 补齐 C++ 的 SS ping 新鲜判据：SS→CS 心跳刷新实例新鲜时间，SS 选路按两倍心跳周期过滤假死实例。
- 选路行为与 C++ 口径一致，8193 两个来源仍按 `(peer, msgId)` 分表互不覆盖。
- 同步 `SceneServerAnalysis`，推翻上述「刻意差异 1」。

**Non-Goals：**

- 不改任何 proto、线格式、心跳消息 ID、心跳周期（30s 保持）。
- 不补 GS→CS 的新鲜判据（C++ 的 `OnMsgFromGS_AskPing` 没有同等机制）。
- 不引入 C++ 没有的定时剔除 / 主动断连；判据只作用于选路过滤点。
- 不动 `BattleSession`，不新增 `getInstance()` / 容器反查桥接，不新建虚拟线程。
- 不新增三套四层契约的声明（详见决策 6）。
- 不改心跳回包的 time 字段：C++ 的 `OnMsgFromSS_AskPing` 回显请求里的 time
  （`CSKernel_MainThread.cpp:155`），Java 现状用 `System.currentTimeMillis()`。
  这是既有偏差，与「模块归属 + ping 新鲜判据」无关，本 change 不扩范围，另开 change 处理。

## Decisions

**决策 1：按 `serverTypes` 归服，注解 `serverTypes` / `peer` / msgId 全部不变。**

理由：Java 的收敛机制是 `MessageHandlerRegistry` 按注解分组 + `MessageHandlerScanner` 按进程取组，
与类所在包无关。搬移不破坏 A5 唯一归属；`central-server/pom.xml:28-31` 虽依赖 scene-server，
classpath 上会出现 SCENE_SERVER 的 handler，但中心服进程只取 CENTRAL_SERVER 组，天然隔离。

**决策 2：三样东西留在 `common`，不随 handler 搬移。**

| 项 | 理由 |
|---|---|
| proto 定义（`common/src/main/proto/`） | 全服共享契约，对应 C++ `ThirdFunc/ProtoFile` |
| `ServerConnectionManager`（心跳发送侧与回包解析） | 每个进程都要用，不是某服私有 |
| `ServerHeartbeatDeserializerConfig` + `CommonDeserializerConfigContribution` | 8193 请求由 CS 解、24577 回包由 GS 解，跨进程共用；拆到各服只会重复声明 |

`common/.../di/ExplicitCollectionConfig.java:44-51` 仍按 `List<HandlerCollectionContribution>` 聚合，
7 个模块的 `*ProcessGraphEntry` 已全部实现该接口；搬移后 handler 作为各模块的 Spring bean 进入
`springHandlers`（`CentralProcessGraphEntry.java:108`、`ProcessGraphEntry.java:60`），注册链不断。

**决策 3：handler 落点与显式装配。**

- `GsToCsHeartbeatHandler`、`SsToCsHeartbeatHandler` → `central-server/src/main/java/.../centralserver/handler/`
- `GsToSsHeartbeatHandler` → `scene-server/src/main/java/.../sceneserver/handler/`
- `CentralHandlerConfiguration`（`central-server/.../config/`）补 2 个 `@Bean`、
  `SceneHandlerConfiguration`（`scene-server/.../config/`）补 1 个 `@Bean`，与两处现存的
  显式 bean 清单形态一致；`AllInOneImportConfiguration.java:120-122` 删去 3 行按类 `@Import`
  （两个配置类本就在清单里），并同步 `AllInOneImportCoverageTest` 的登记数组。
- 拆 `ServerHeartbeatHandlersTest`：注解/msgId/peer/共存用例按模块拆到
  `central-server/src/test/.../heartbeat/` 与 `scene-server/src/test/.../heartbeat/`；
  反射断言 `ServerConnectionManager` 心跳表的用例留在 `common`（被测类在 common）。

**决策 4：删除 `common/.../di/CommonHandlerModule`、`CommonHandlerComponent` 与其测试。**

`CommonHandlerModule.java:25-41` 的三个 `@Provides @IntoSet` 方法 import 的三个类被搬走后，
该文件若不改会编译失败。它与其 `@Component` 接口、`CommonHandlerComponentTest:30`
（断言「图集合恰好 3 个心跳处理器」）是 8.2b-2a 的「图提供显式集合」编译期模板，
**仅服务于当时 common 自带的这 3 个 handler，全库无生产调用点**。handler 归服后 common
不再自带 handler，模板失去承载对象；各模块 `*ProcessGraphEntry` 已全面实现
`HandlerCollectionContribution`，模板使命完成，故删除而非留空壳。
`ExplicitCollectionConfig` 的装配链不受影响。

**决策 5：补齐判据的落点与形态。**

- `SceneServerRegistry`（`central-server/.../connection/`）：`Entry` 增加
  `lastPingTimeMillis`；`register()` 时初始化为当前时间（对齐 `SceneSession.cpp:120`）；
  新增 `touchPing(int ssid)` 刷新；`selectLeastLoadedSsid()` 在遍历时按新鲜阈值过滤。
- `isUsable()` 与 `findChannel()` **保持不变**（仍只判 `channel.isActive()`）：
  C++ 的判据只出现在 `GetMiniBattleNumSS()` 的选路循环里，若在 `findChannel` 也过滤，
  会新增「选路成功但取不到连接」的失败路径，属于自造语义。
- `SsToCsHeartbeatHandler`（搬移后）：按 `SsAskRegisteHandler` 的形态以
  `@Autowired(required = false)` 注入 `SceneServerRegistry`；用
  `SceneServerIdentity.readSsid(ctx.channel())` 取 ssid，非空且 registry 非 null 时 `touchPing`。
  顺序对齐 C++：按现有实现组回包 → 刷新新鲜时间 → 发送（回包 time 字段沿用现状，见 Non-Goals）。
- 不新增类：判据落在既有 `SceneServerRegistry` 内，不引入全局反查表或新状态容器
  （对齐 A2 与「移植不得自造 C++ 没有的全局结构」）。

**决策 6：阈值沿用 C++ 机制、按 Java 周期调足为 60s。**

C++ 是 `c_tSSPingCSCDTick * 2` = 10s × 2 = 20s；Java 心跳周期是 30s
（`ServerConnectionManager.java:697`）。照抄 20s 会让所有 SS 在两次心跳之间都被判假死、
选路永远失败。本 change 保留「两倍周期」的判据形态，取 `30s × 2 = 60s`，
在 `SceneServerRegistry` 内以 `private static final long SS_PING_STALE_THRESHOLD_MILLIS = 60_000L`
声明，并在 Javadoc 写清 C++ 来源与 Java 周期推导；单测锁死「阈值 = 2 × 周期」关系。
不把 30s 提取成 common 的 public 常量：那会为单一消费点扩大 common 的公开 API，
且本次主题是把东西从 common 移出。

**决策 7：本次不新增 layer contract 声明。**

按 `BattleSession拆分开发规则.md` 4.2，进程级/TCP 会话类 SHALL 恰好声明一套契约；
但门禁是「声明契约即自动纳入」（`ProcessLayerContractTest` 扫描声明者），
同目录存量 handler（`SsAskRegisteHandler`、`AskEnterBattleHandler` 等）均只
`implements SimpleMessageHandler`、未声明任何契约。本次搬移保持与同目录一致的形态，
不新增声明，避免把「存量未覆盖」变成「本 change 引入的契约义务」而扩大范围。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 / 如何满足 |
|---|---|---|
| 1 | SRP 单一职责 | 触及。搬移后每个 handler 只属于一个服务器模块；`SceneServerRegistry` 新增的 `touchPing` / 新鲜过滤仍属「SS 实例状态与选路」这一既有职责，未混入协议解析或网络收发 |
| 2 | OCP 开闭 | 触及。新增判据通过 `SceneServerRegistry` 内部方法扩展，未改 `selectLeastLoadedSsid` 的对外签名；handler 归服不改 `MessageHandlerRegistry` 的分组机制 |
| 3 | LSP 里氏替换 | 不触及。无继承体系变化，三个 handler 仍实现 `SimpleMessageHandler` |
| 4 | DIP 依赖倒置 | 触及且改善。消除 common 对业务模块的反向依赖诉求；`SsToCsHeartbeatHandler` 依赖 `SceneServerRegistry` 具体类，与同目录 `SsAskRegisteHandler` 一致（进程级状态仓储，无抽象必要） |
| 5 | ISP 接口隔离 | 不触及。无新增接口；`SimpleMessageHandler` 契约不变 |
| 6 | LoD 迪米特 | 触及。心跳 handler 经 `SceneServerIdentity.readSsid` 只取连接上的身份，再调 registry 的窄方法，不穿透到 `Entry` 或其它服务 |
| 7 | CARP 组合复用 | 不触及。无继承复用变化 |
| 8 | A1 `BattleSession` 边界 | 不触及。本次不改 `BattleSession` |
| 9 | A2 业务单例由图持有 | 不触及（无新增违规）。未新增 `static INSTANCE` / `getInstance()` / 容器按类型反查；`SceneServerRegistry` 仍由 `CentralMiscConfiguration` 的 `@Bean` 构造 |
| 10 | A3 虚拟线程走 `VirtualExecutors` | 不触及。无新建线程或调度器；心跳调度仍是既有 `ServerConnectionManager` 的 scheduler |
| 11 | A4 Nacos 无本地兜底 | 不触及。未改服务发现 |
| 12 | A5 路由唯一归属 | 触及且保持。三个 handler 的 `(peer, msgId)` 分表不变；8193 的 GS/SS 两来源仍互不覆盖；搬移不改 `MessageHandlerRegistry` 分组 |
| 13 | A6 完整复刻 C++ 语义 + 文档回写 | 触及。补齐此前被迫放弃的 ping 新鲜判据，且只复刻 C++ 有调用点的部分（选路过滤、注册初始化）；不照抄 GS 侧不存在的判据；收尾按 `移植文档沉淀规则.md` 派 doc-syncer 同步 `details/02`、`00`、`08` |
| 14 | A7 实体 GUID | 不触及 |
| 15 | A8 协议/线格式 | 不触及。proto 与两种线格式均未改动 |
| 16 | A9 外部源码只读 | 触及且遵守。`cpp_lastwar` 仅只读引用，引用用绝对路径；未写入 |

## Risks / Trade-offs

- **阈值与心跳周期耦合**：Java 周期若从 30s 调整，60s 常量需同步。
  缓解：常量 Javadoc 写明推导，单测锁死「2 倍」关系与 60s 结果。
- **注册后首次 ping 前的窗口**：SS 注册即入池，30s 内还没有 ping。
  缓解：`register()` 初始化新鲜时间（对齐 `SceneSession.cpp:120`），首次 ping 前视为新鲜。
- **all-in-one 收窄扫描**：`@ComponentScan` 只扫启动壳包。
  缓解：handler 由 `CentralHandlerConfiguration` / `SceneHandlerConfiguration` 的 `@Bean` 提供，
  这两个配置类已在 `AllInOneImportConfiguration` 的显式清单内；删去 3 行按类 import 后仍需
  `AllInOneImportCoverageTest` 复核无遗漏。
- **central-server 依赖 scene-server**：编译期可见 SCENE_SERVER 的 handler bean。
  缓解：`MessageHandlerRegistry` 按 `serverTypes` 分组，中心服进程只取 CENTRAL 组（A5）。
- **删除 Dagger 模板**：`CommonHandlerModule` / `CommonHandlerComponent` / 测试被删。
  缓解：全库 grep 确认无生产调用点；各模块 `*ProcessGraphEntry` 已承接显式集合贡献；
  删除作为第一批内的独立可核验步骤，跑 `mvn -pl common test` 验证 common 仍编译通过。
- **handler 注入 registry 为 null 的场景**：单测直接 `new` handler 时 registry 为 null。
  缓解：沿用 `SsAskRegisteHandler` 的 `@Autowired(required = false)` + null 判断形态。

## Migration / Rollback

无数据迁移、无配置变更、无线格式变更。回滚即恢复三个 handler 到 `common/heartbeat/`、
恢复 `CommonHandlerModule` 模板、去掉 `SceneServerRegistry` 的新鲜过滤与 `touchPing` 调用；
心跳消息与回包协议不变，回滚不会造成协议不兼容，但会重新出现「假死 SS 仍可被选中」的行为。
