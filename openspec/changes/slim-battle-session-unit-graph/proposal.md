# Proposal

## Why

change `break-battle-session-facade-chain`（2026-12-04 归档）完成声明层断链后，`BattleSession` 仍为
**289 public 方法**：全库实测 179 个纯委托方法 + 110 个复杂体（33 处 `gateHelper`、28 处
`guardVoid`）。A 引入的 `BattleUnitCapabilitySource` 只是 213 个方法逐字委托回根对象的万能转发类，
`GameUnit` / `Hero` / `NPC` / `BattleNpc` / `BattleUnitFactory` 仍靠 `BattleUnitContext` 单字段句柄，
锁住 `GameUnitUtils` **1410 个调用点**（生产 719 / 测试 691 / 195 文件），生产代码另有 **251 个
不同方法名**以 `BattleSession` 具体类型直接调用契约方法。A 的 D6 边界「方法体瘦身不可达」是
「行为逐字不变」约束下的结论；本 change 经用户 2026-12-04 裁定接受行为等价性风险，执行真正瘦身。

## What Changes

- **B1 能力域承载者**：把 A 的万能转发类按窄接口拆开，新建 5 个 GAP 承载者
  （`BattleEffectChainAccess` / `BattleUnitSpaceLookup` / `BattleGuideAccess` /
  `BattleLifecycleAccess` / `BattlePlayerIntentLookup`）+ 出站/消息句柄，每个只实现 1 个窄接口、
  早构造、运行期经 `BattleSession` 装配 getter 延迟解引用具名承载者；`BattleSession` 新增约 25 个
  装配 getter（A1 白名单）。
- **B2 单位对象图拆分**：`GameUnit` 改持按能力域的多个窄接口字段，由 `BattleUnitFactory` 注入
  `BattleCapabilityBundle`；`GameUnitUtils` typed getter 改从对应字段取用（1410 调用点签名不变）；
  删除 `BattleUnitContext` 聚合接口与 `BattleUnitCapabilitySource` 万能转发类。
- **B3 根对象真正瘦身**：删除 `BattleSession` 的 209 个契约委托方法，收敛为 DI 根 + 生命周期 +
  线程边界 + 装配 + 少量多态；生产代码 251 个具体类型调用点改由承载者/装配 getter 提供。
- **B4 多态与收尾**：`GuideBattleSession` 4 个覆写迁移；源码锁与测试适配；全量门禁；归档。
- **BREAKING（行为等价性风险已接受）**：28 处 `gateHelper` 门禁按裁定去掉，能力由具名承载者/
  service 直接提供，battle 单虚拟线程 actor 下靠全量测试兜底；不改 C++ 对齐语义 / 协议 / 线格式。

## Capabilities

### New Capabilities
- `battle-session-real-slimming`：根对象真正瘦身、单位对象图按能力域拆分、承载者职责单一、
  门禁按裁定退场的可回归契约。

### Modified Capabilities
- `battle-session-capability-chain-decoupling`：演进 A 的「方法数不减为合法终态 /
  capabilitySource 委托回根对象 / 单字段句柄保留」为 B 的终态（保留全部原 scenario 名称）。
  （`battle-context-residual-closure` 的窄接口声明约束断链后仍成立，不改。）

## Impact

- 仅 `scene-server`；主落点 `battle/world/`（新建承载者 + bundle，删 2 个类）、
  `battle/di/BattleAssembler.java`、`battle/manager/BattleSession.java` / `GuideBattleSession.java`、
  `gameobject/unit/` 与 `gameobject/factory/` 构造链、`gameobject/unit/GameUnitUtils.java`、
  `battle/system/` 与 `battle/combat/` 消费点、`src/test` 大量测试桩与源码锁。
- 用户裁定：连续做完 B1~B4、彻底拆分对象图、接受行为等价性风险；仅本地 commit，不 push。
- 门禁：编译期 0 环、四层契约、线程零额外加锁、热更形态 H1/H2/H3、规模门禁、CRLF、源码锁真红、
  `check_all.py` 12 步。B1~B4 逐批本地 commit，全部完成后才同步主 spec 并归档。
