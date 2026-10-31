## Context

当前 battle 域的并发模型是**事实上的**而非**成文的**：

- **稳态**：每场战斗一条 battle actor 虚拟线程，所有 GC 驱动业务经 `battleCommandExecutor.executeInBattle`
  落到该线程（`BattlePhaseAppService` / `BattleCombatAppService` / `BattleMovementAppService` /
  `BattleGoodsService` / `BattleSpecialActionAppService` / `BattleRecoveryAppService` 全部走这条通道）。
  这一段**确实没有并发**，用户的直觉是对的。
- **生命周期与阶段推进**：三条路径绕过了上面这条通道，直接在别的线程上写战斗状态：
  1. **装配/刷新路径**：CS 下发 `CreateBattle` 由 `ss-Session-N` 连接虚拟线程（`ServerSession.java:206`）执行，
     经 `BattleSessionRuntimeFactory` 写 `battleInfo` / `mapId` / `navMap`；其中 `refreshExistingRuntime`
     （`EnhancedBattleSessionManager.java:77`）会在**战斗已运行**后重设这三个字段。
  2. **心跳阶段推进路径**：`scene-battle-heartbeat` 1s 调度线程（`BattleHeartbeatManager.java:46`）执行
     `BattleService.processBattleHeartbeat`，直接改 `BattleInfo` 的阶段状态与截止时间
     （`BattleService.java:483/502/852`），并驱动 `bootstrapBattleWorldIfNeeded`。
  3. **生命周期终止路径**：`endBattle` / `removePlayerFromBattle`（`EnhancedBattleSessionManager.java:455/479`）
     在连接线程上写 `battleState` 并 `stop()`。

`volatile` 就是在这三条路径存在的前提下被逐步加上的（git 考古：`volatile GridNavMap` 随 `45d757e2` 地图注入引入、
`volatile Integer mapId` 随 `cb9d3c83` 机器人 AI 引入，都是顺手的防御性写法）。

**关键判断**：`volatile` 既没保护住真正被跨线程写的东西（`BattleInfo` 内部 20+ 字段零 `volatile`），
又让稳态路径背上了不必要的内存语义开销和认知负担。本 change 只做审计与立规范，不动行为。

## Goals / Non-Goals

**Goals:**

- 把“battle 状态由谁写”从口头约定变成可判定的成文规则（新 spec `battle-thread-ownership`）。
- 给出 battle 域 `volatile` 字段的**逐字段分类清单**（保留 / 冗余待删 / 改为 command 收口），带判定依据。
- 登记三条越界写入路径的**缺口清单**（入口、执行线程、被写状态、风险等级、收口方向）。
- 让后续“删 `volatile`”、“收口越界写入”两类 change 有据可依，不必重新考古。

**Non-Goals:**

- **不删除任何 `volatile` 字段**，不改任何控制流、协议与运行时行为。
- **不收口越界写入**（不改心跳线程、不改装配路径、不改 `endBattle`），只登记。
- **不改动 `BattleInfo` 的字段结构或可见性修饰**。
- **不覆盖 battle 域之外的 `volatile`**（`GameUnit` 30 处、`NettyRobotClient` 15 处、`Hero` 8 处等 34 个文件），
  本次按用户确认只锁 battle 域。
- **不涉及 C++ 语义移植**，不回写 `SceneServerAnalysis`。

## Decisions

**决策 1：先立规范 + 出清单，收口留后续 change。**
理由：三条越界路径都活着，其中 `refreshExistingRuntime` 是后加的——说明“不要越界写”没有执行点，
先改代码也挡不住下一条路径。而“删 `volatile`”是**收口之后**才安全的动作：
只要越界写入还在，删掉 `volatile` 就会把一个“可能读到旧值”的隐患变成确定的数据竞争。
因此顺序固定为：立规范 → 收口越界写入 → 按清单删冗余 `volatile`。

**决策 2：分类口径用“发布边”而不是“感觉有没有并发”。**
判定 `volatile` 是否必要，只看两件事：① 写与读是否落在不同线程；② 两者之间是否已有发布边。
装配期写入发生在 owner 线程启动之前，`Thread.start()` 已建立发布边 → 判“冗余待删”；
`refreshExistingRuntime` 的无同步运行期写入 → 判“应改为 command 收口”。
替代方案（全部保留 `volatile`）被否决：它会让稳态路径继续背上无意义的开销，
并掩盖 `BattleInfo` 内部字段完全没有保护这一真问题。

**决策 3：`volatile` 引用不等于对象线程安全，单列一条需求。**
`BattleInfo` 是被 `volatile` 字段引用的对象，其内部字段被心跳线程写却零可见性修饰——
这是本次审计最有价值的发现，必须写成显式需求，否则下次还会有人认为“外层加了 `volatile` 就安全了”。

**决策 4：规范落点是 openspec spec，不新写代码级执行点。**
理由：本次范围内没有可自动判定的代码钩子（线程归属无法靠静态检查枚举），
先由 spec 承载判定口径，评审时人工核对；后续若收口完成，再评估是否补检查脚本。

## Risks / Trade-offs

- **[风险] 清单与代码脱节**：分类清单是快照，代码改动后可能失效。
  → 缓解：spec 要求新增 `volatile` 必须同时登记分类；清单标注审计基准 commit。
- **[风险] 只登记不收口，越界写入继续存在**：本次不降低也不提高现有风险等级。
  → 缓解：缺口清单逐条标注风险等级与收口方向，并作为后续 change 的输入；
  spec 明确“已登记缺口在收口前不得新增同类路径”。
- **[风险] 分类误判**：某字段实际有跨线程读但被判为“冗余待删”，后续删除引入数据竞争。
  → 缓解：每条分类必须写出“写线程 / 读线程 / 发布边”三要素，删除动作单独成 change 并跑定向回归。
- **[权衡] 不删 `volatile` 意味着本次没有性能收益**：
  收益在可判定性与后续收口的前置条件，不在本次的运行时表现。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 | 说明 |
|---|---|---|---|
| 1 | 只做一件事（SRP） | 触及 | 本 change 只做“审计 + 立规范”一件事；收口与删字段被明确划出范围 |
| 2 | 扩展而非修改（OCP） | 触及 | 新增 `battle-thread-ownership` spec，不修改既有 spec 的需求 |
| 3 | 子类可替换（LSP） | 不触及 | 无继承结构变更 |
| 4 | 依赖接口/抽象（DIP） | 不触及 | 无依赖方向变更 |
| 5 | 接口精简（ISP） | 不触及 | 无接口变更 |
| 6 | 跨层访问（LoD） | 触及 | 越界写入本质上是跨层直写状态；本 change 用 spec 明令禁止并登记现存越界 |
| 7 | 组合优于继承（CARP） | 不触及 | 无继承/组合变更 |
| 8 | `BattleSession` 只加门禁与单行委托（A1） | 触及 | 与本 change 同源：`BattleSession` 的线程门禁需要可判定口径；本 change 为其提供事实基线，不向 `BattleSession` 塞业务逻辑 |
| 9 | 无 `static INSTANCE` / `getInstance()`（A2） | 不触及 | 不涉及单例 |
| 10 | 虚拟线程走 `VirtualExecutors`（A3） | 触及 | battle actor 线程与每连接线程属于该规则的已知例外；本 change 明确这两类例外的**状态所有权边界**，不改其创建方式 |
| 11 | 服务发现无静态兜底（A4） | 不触及 | 与服务发现无关 |
| 12 | 路由唯一归属（A5） | 不触及 | 与消息路由无关 |
| 13 | 完整复刻 C++ 语义（A6） | 不触及 | 非移植类改动 |
| 14 | battle 内 ID 对齐 C++（A7） | 不触及 | 与 ID 分配无关 |
| 15 | 序列化/线格式一致（A8） | 不触及 | 无协议变更 |
| 16 | 只读外部源码（A9） | 不触及 | 本次引用 C++/Unity 仅限既有考古结论，不写入 |

## Migration Plan

1. 本 change 只新增 `openspec/specs/battle-thread-ownership/` 下的 spec 与一份审计报告文档，无代码迁移。
2. 无回滚需求：不产生运行时行为变更；若需撤回，删除 change 目录与 spec 目录即可。
3. 后续（不在本 change 范围）：按缺口清单逐条收口越界写入 → 按分类清单删除冗余 `volatile` → 跑定向回归。

## Open Questions

- 心跳线程驱动的 `bootstrapBattleWorldIfNeeded`（会建静态建筑与英雄）是否必须整体搬进 owner 线程，
  还是只把状态写入部分收口？本次只登记，不决策。
- `refreshExistingRuntime` 在业务上是否真的会发生（同一 battleId 二次 `CreateBattle`）？
  若只是防御分支，其收口优先级可降低；需联调日志确认后再定。
- battle 域之外的 34 个文件（`GameUnit` / `Hero` / `NettyRobotClient` 等）是否按同一口径再走一轮？
  本次按用户确认不覆盖。
