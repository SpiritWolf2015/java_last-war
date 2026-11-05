## Context

现状（`align-battle-service-player-lookup` 归档后，2026-11-05 实测）：

- `battle/world/BattleUnitContext.java` 共 227 行、**87 个自有方法**，并继承
  `BattleUnitLookup` / `BattlePlayerLookup` / `BattleOutboundGateway` 三个契约。
- **8 处重复声明**：`getUnit` / `getAllUnits` / `getSkillManager`（与 `BattleUnitLookup`）、
  `isPlayerObserver` / `resolvePlayerGuidByHeroObjGuid`（与 `BattlePlayerLookup`）、
  `notifyCurCp` / `notifyPassitiveSkillRelease` / `sendMsgToAllWatcher`（与 `BattleOutboundGateway`）。
- 75 个源码文件引用该契约：`battle` 28、`ai` 23、`effect` 8、`gameobject` 4、`skill` 4、
  `buff` 2、`passive` 2、`sight` 2、`config` 1、`damage` 1。
- 前置依赖已稳定：Dagger `BattleComponent` 每场组件、`BattleAssembler` 集中装配、4 个运行时工厂
  （单位 / AI / 技能 / 效果）均已落地；两个 registry 句柄方法已删除。

方法按能力域初分（8 组，定稿见 1.1）：配置查询、出站通知、单位与空间、玩家意图、
效果链、身份与 ID、引导专属、生命周期与结束。

## Goals / Non-Goals

**Goals:**

- 把 87 个方法按能力域分组为窄接口，由 `BattleSession` 统一实现
- 消除 8 处重复声明，聚合契约改为纯继承组合
- 运行时对象与战斗级 service 按实际用到的方法组收窄字段 / 构造参数
- 保持战斗语义、协议、数值与 C++ 对齐结论完全不变

**Non-Goals:**

- 不改 `BattleSession` 的职责边界（A1：只保留门禁与单行委托）
- 不改 Dagger 装配拓扑、不动 `BattleAssembler` 的创建顺序
- 不引入新的进程级单例、全局反查表或裸虚拟线程
- 不做全库一次性重写（按引用目录分批，每批跑定向测试）

## Decisions

### D1 · 按能力域分组而非按调用方数量分组

按「方法语义归属」分 8 组，而不是按「哪个目录用得多」分。理由：同一能力可能被多个目录复用，
按语义分组才能让接口稳定；替代方案（按调用方分组）会随调用点增减反复调整，违背 OCP。

### D2 · 保留聚合契约作为过渡，不立即删除

`BattleUnitContext` 退化为「继承全部窄接口的空聚合契约」，让尚未收窄的调用方继续编译；
调用方逐个切换到窄接口后，再在 4.1 评估是否删除。替代方案（先删聚合、一次性改完 75 文件）
风险过高，且与「分批验证」约束冲突。

### D3 · 重复声明直接删除，由继承契约提供

8 个重复方法在聚合契约里删除后，`BattleSession` 仍实现继承契约的同名方法，二进制与源码调用
均不受影响。这一步零风险，放在第 2 章先做，作为后续收窄的基线。

### D4 · 分批顺序按引用密度从高到低

`ai`(23) → `battle`(28) → `effect`/`skill`/`buff`/`passive`/`gameobject`(20) → 其余(4)。
每批只改字段 / 构造参数类型，不改方法体；每批跑定向测试后再进下一批。

## Architecture Principles Compliance

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP | 触及并改善。宽契约按能力域拆分，每个接口只承载一组职责。 |
| 2 | OCP | 触及并改善。新增能力只需新增窄接口与实现，不改已有调用方。 |
| 3 | LSP | 不涉及。`BattleSession` 仍是唯一实现，替换语义不变。 |
| 4 | DIP | 触及并改善。调用方依赖抽象窄接口而非聚合宽契约。 |
| 5 | ISP | 触及并改善。这是本 change 的核心目标：调用方不再看到 87 个方法。 |
| 6 | LoD | 触及并改善。窄接口减少跨层可达面。 |
| 7 | CARP | 不涉及。接口继承组合，无组合/继承语义变化。 |
| 8 | A1 战斗根对象只加门禁与单行委托 | 满足。不改 `BattleSession` 的职责边界。 |
| 9 | A2 禁止 getInstance / 手写单例 | 满足。不引入静态入口，单例仍由 Spring 持有。 |
| 10 | A3 VirtualExecutors | 不涉及。线程模型不变。 |
| 11 | A4 Nacos 无本地兜底 | 不涉及。 |
| 12 | A5 路由唯一归属 | 不涉及。 |
| 13 | A6 C++ 语义 | 不涉及（纯重构）。 |
| 14 | A7 battle 内 ID 对齐 | 不涉及。 |
| 15 | A8 线格式 / msgpack | 不涉及。 |
| 16 | A9 外部源码只读 | 满足。不读写 `cpp_lastwar` / `unity_lastwar`。 |

## 落点（按 `BattleSession拆分开发规则.md` 第 4 节）

| 目标 | 目录 | 依据 |
|---|---|---|
| 能力域窄接口 | `battle/world/` | 属「运行态与数据模型」的对外契约 |
| 聚合契约收敛 | `battle/world/BattleUnitContext.java` | 同上 |
| 调用方收窄 | `ai/`、`battle/system/`、`effect/`、`skill/`、`gameobject/` 等 | 跟随被改类的领域归属 |
| 装配传参 | `battle/di/BattleAssembler.java` | 装配层，不进 `BattleSession` |
| 契约测试 | `scene-server/src/test/.../battle/world/` | 跟随被测契约 |

## Risks / Trade-offs

- [75 个引用文件分批改动，接口类型替换可能漏掉同包 / 跨模块引用] → 每批前全量 grep
  `BattleUnitContext` 并核对全部匹配（含 import、全限定名、反射），改完复核残留数。
- [部分方法跨能力域（如 `resetPos` 既属空间又属单位生命周期）] → 1.1 定稿时按主用途归类，
  边界方法允许被两个窄接口同时声明，评审时记录理由。
- [聚合契约保留期间仍有调用方依赖宽接口] → 过渡态显式登记，4.1 评估是否继续拆分，
  不把「已分组」误记为「已全部收窄」。
- [Mockito 测试按具体接口 mock，收窄后 stub 失效] → 每批跑定向测试，逐个补 stub。

## Migration Plan

1. 考古定稿（1.1-1.2）→ 2. 定义窄接口与删重复声明（2.1-2.3）→ 3. 分批收窄调用方
   （3.1-3.5）→ 4. 聚合契约收敛（4.1-4.2）→ 5. 验证 → 6. 归档。
2. 每批独立提交，回滚成本限于单批文件；不改动 Dagger 装配时序，无运行时迁移。
3. 纯 Java 重构，无数据 / 协议迁移，无需回滚脚本。

## Open Questions

- 聚合契约在全部调用方收窄后是删除，还是保留为「纯组合标记」？（4.1 依据残留调用点数决定）
- 8 组能力域是否为最终划分？部分小组（如「身份与 ID」）是否并入「生命周期与结束」？
  （1.1 定稿时按使用点聚类结果决定）
