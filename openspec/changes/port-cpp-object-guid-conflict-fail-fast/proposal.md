## Why

Java 侧 `UnitRegistry.registerUnit` 在 objguid 撞号时是「后注册的静默顶掉前一个 + 打一条 error 日志」，
而 C++ 原件的语义是「创建直接失败」：`EnterBattle` 命中已存在 GUID 即返回 `eEC_GameObjectAlreadyExist`，
`AddNPC` / `AddHero` 随后 `delete` 掉刚 new 出来的对象并返回 NULL，由调用方决定跳过。

两种语义的后果完全不同：覆盖语义下，撞号会让**已经在场上的单位凭空消失**（注册表里被换成新对象，
但视野 / AI / 巡线等仍持有旧引用），而且调用方完全感知不到失败，后续仍会执行 `SetOccupyPath`、
`SendMsgWhenAltarBornSolder`、`UpdateAltarBornSolder` 等「只有创建成功才应执行」的动作。
此前 change `remove-unit-to-session-global-registry` 把 ID 改为 C++ per-battle 序号时，design 里已明确登记
「是否需要完全对齐 C++ 直接失败语义，另开 change 讨论」——本 change 就是那次讨论的落地。

## What Changes

- **BREAKING（内部语义）**：`UnitRegistry.registerUnit` 撞号时不再覆盖，返回 `false` 表示注册失败；
  `BattleSession.registerUnit` 门面同步改为返回 `boolean`。
- 各创建调用点按 C++ 行为处理失败：
  - 静态建筑（`BattleMapNpcManager`）：失败则不入 `baseBuildings`、不返回该单位
  - 兵线（`BattleSpawnSystem` 兵线分支）：失败则记日志 + **推进出兵 CD** + 跳过
  - 野怪 / 祭坛兵 / 引导兵：失败即跳过（祭坛兵还需跳过发消息、更新祭坛状态、设置巡线路径）
  - 英雄（`BattleService`）：失败则跳过绑定，不把该英雄当作战力
- 新增单测覆盖：重复 objguid 注册被拒绝（原单位仍在表内不被顶掉）+ 上述四类调用点各自的失败分支

## Capabilities

### New Capabilities
- `battle-unit-registration-conflict`：单位注册撞号时的处理语义（拒绝注册而非覆盖），以及各创建路径在
  注册失败时应跳过哪些后续动作。

### Modified Capabilities
（无。已确认 `openspec/specs/` 现有 spec 均未对「重复注册是否覆盖」做过要求。）

## Impact

- 触及原则：**A6（完整复刻 C++ 语义）**——本次是向 A6 收敛；同时涉及 A1（`BattleSession` 只做门禁与
  单行委托，不得塞业务实现）。
- 受影响代码：`battle/world/UnitRegistry.java`、`battle/manager/BattleSession.java`（门面）、
  `battle/manager/BattleMapNpcManager.java`、`battle/service/BattleService.java`、
  `battle/system/BattleSpawnSystem.java` 与相关测试。
- 已知刻意偏离 C++ 两处（理由见 design）：兵线失败要推进 CD（C++ 不推，会刷屏）；静态建筑失败记日志
  而非 `Assert`（C++ 用 `Assert`，Java 不引入断言式崩溃）。
- 风险：需排查是否存在依赖「重复注册=覆盖」语义的路径（重连 / 复活 / 换 session 场景），
  排查结论记录在 design。