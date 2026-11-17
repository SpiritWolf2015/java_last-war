## Why

上一轮源码考古确认：C++ 服务器间心跳的**收发逻辑分散在各服务器自己的目录**里
（GateServer 的 `CheckCSConnect` / `CheckSSConnect`、CentralServer 的
`OnMsgFromGS_AskPing` / `OnMsgFromSS_AskPing`、SceneServer 的 `CheckCSConnect`），
`Share/` 与 `UCore/` 里没有任何 ping/pong 逻辑；真正共享的只有协议定义
（`ThirdFunc/ProtoFile/*.proto`）和通用定时器。Java 侧把三个心跳 handler 收进
`common/heartbeat/` 是移植时主动做的框架层收敛，但收敛靠的是注解 +
按 `serverTypes` 分组的显式注册表，**与类所在模块无关**，因此放在 common 并非必需。

放 common 带来一个真实的能力损失：`common` 不能反向依赖 `central-server`，
导致 SS→CS 心跳处理器无法回调中心服的 SceneServer 实例注册表。
移植时因此**放弃**了 C++ 的 ping 新鲜判据，改用连接活性兜底，并在
`docs/cppToJava/battle/SceneServerAnalysis/details/02-Battle主循环-CS到SS建战实例选路与归属绑定.md:264`
记为「刻意差异 1」。这不是设计取舍，而是模块位置造成的语义缺口。

C++ 的判据是：SS 周期性 ping 时刷新会话的最后 ping 时间，中心服在**为战斗选择 SS 实例时**
跳过超过阈值未 ping 的实例（防止把战斗分配到假死连接上）。补齐它可以让 Java
的选路口径与 C++ 一致，同时消除上述「刻意差异」。

## What Changes

- **第一批（模块归属）**：把三个按方向拆分的心跳入站处理器从 `common` 移到各自生效的
  服务器模块（两个中心服、一个场景服），注解的 `serverTypes` / `peer` 保持不变；
  对应调整各服显式 bean 清单、all-in-one 的显式导入清单与相关回归测试。
  协议定义、心跳发送侧、跨进程共用的反序列化声明**留在 common**。
- **第二批（补齐 C++ 语义）**：让 SS→CS 心跳在中心服侧刷新该实例的新鲜时间；
  中心服为战斗选择 SS 实例时按「两倍心跳周期」过滤假死实例；注册时初始化新鲜时间，
  避免新连接被立即过滤。
- **收尾**：按 `移植文档沉淀规则.md` 同步 `SceneServerAnalysis`（推翻「因放 common
  无法回调 central」这条结论），主 agent 复核后随 change 一起归档。

## Capabilities

### New Capabilities

（无）

### Modified Capabilities

- `server-to-server-heartbeat`：新增两条可观察要求——SS→CS 心跳刷新实例新鲜时间、
  SS 实例选路按新鲜阈值过滤假死实例。

## Impact

触及的项目级约束：

- **A2（业务单例由图持有、依赖方向单向）**：本次把「只在某进程生效」的入站处理器
  从底层 common 归还上层模块，消除 common 对业务模块的潜在反向依赖诉求；
  不新增任何 `getInstance()` / 容器按类型反查桥接。
- **A5（共享连接路由唯一归属）**：三个 handler 仍按 `(peer, msgId)` 分表，
  8193 的两个来源互不覆盖；搬移不改变注册分组机制，路由唯一归属不变。
- **A6（完整复刻 C++ 语义 + 文档回写）**：补齐此前被迫放弃的 ping 新鲜判据，
  并按规则回写 `SceneServerAnalysis`。
- **A9（外部源码只读）**：C++ 原件仅作只读引用，引用一律用绝对路径。

**刻意偏离（按 config.yaml 要求在 Impact 显式声明）**：不照抄 C++ 的
`c_tSSPingCSCDTick * 2 = 20s` 字面阈值。C++ 的 SS 心跳周期是 10s，Java 是 30s，
照抄 20s 会让所有 SS 在两次心跳之间都被判为假死、选路永远失败。
本 change 沿用 C++ 的「两倍周期」判据形态，按 Java 实际周期调足为 60s；
理由与数值推导写在 `design.md` 的决策章节。
