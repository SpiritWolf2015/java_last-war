## Context

Unity 联调：地图上**看不到野怪**，但服务端刷出来了。

日志实证（`logs/scene-server.log` 2026-10-27，battleId=1793074690286，mapId=1001）：
野怪按 `SS_DelayConfig` 的 MonsterDelay / AdvancedmonsterDelay 到期刷出（20001~20009），
`BATTLE_TICK` 的 units 从 6 涨到 16 并保持 —— 刷新驱动是通的。

服务端下发链路已排查无类型过滤：

- `SightSystem#onUnitRegistered`（:441-454）不做类型过滤，任何单位都 `addSightObject` + `registerLight`；
- `SightNotifyService#buildAppearInfo`（:523-547）`unit instanceof NPC` → `ObjType_NPC` + `npcTypeId`，含 pos/dir/hp/camp。

因此断点在更下游，候选（尚未定位到具体一处）：

1. `GOAppear` 字段与 C++ 不一致：`masterguid = unit.getMasterGuid()` 对野怪恒为 0；
2. GS 转发：`OrderPostToGC` 的 `usernetinfo` 覆盖与 `gcnid` 正确性；
3. Unity 侧按 `obj_type_id` 20001-20009 建实体的资源/配置是否存在（Unity 源码只读）。

**本轮只做第一步：可观测性**，把「SS 是否真的发了 GOAppear、发了什么」变成可查的结构化日志，
并用一条定向测试锁住「野怪注册后会进入 GOAppear 下发」这一事实。

## Goals / Non-Goals

**Goals:**

- 补 GOAppear 下发的结构化日志（watcher / objguid / objType / objTypeId / camp / masterguid）。
- 用测试锁住「野怪注册后进入 GOAppear」，并把 `masterguid` 恒为 0 记录为已知缺口。

**Non-Goals:**

- 本轮**不修改** `GOAppear` 字段语义（待与 C++ 逐字段核对后再改）。
- 不改 GS 转发、不改 Unity 侧（后者只读）。

## Decisions

**决策 1：日志用 debug 级别。**
下发是每个单位每次视野变化都会走的热路径；info 级会刷屏。联调时把
`com.gzc.just.play.last.war` 调到 debug 即可拿到全量证据。

**决策 2：新增 `SightNotifyService` 的 LOGGER，而不是复用别处的。**
该类此前没有 logger（本次新增字段与 import），放在下发处才能覆盖所有出口。

**决策 3：测试同时断言「已知缺口」而不是回避它。**
`assertEquals(0L, info.getMasterguid())` 把现状写成显式契约：一旦将来给野怪赋了 masterguid，
测试会失败并提醒同步更新文档——比让它默默变化更可控。

## Risks / Trade-offs

- **[风险] debug 日志在高频视野变化下有开销**：
  → 缓解：只在 `sendUnitsAppear` 单观察者路径记录（批量路径 `sendUnitsAppearToWatchers` 未加），
  且默认级别不输出。
- **[权衡] 不修只观测**：本轮不解决问题，只把定位成本降到最低；后续按日志结论再开 change。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 | 说明 |
|---|---|---|---|
| 1 | 只做一件事（SRP） | 触及 | 只加可观测性日志与一条测试 |
| 2 | 扩展而非修改（OCP） | 触及 | 不改下发语义 |
| 3 | 子类可替换（LSP） | 不触及 | — |
| 4 | 依赖接口/抽象（DIP） | 不触及 | — |
| 5 | 接口精简（ISP） | 不触及 | — |
| 6 | 跨层访问（LoD） | 不触及 | — |
| 7 | 组合优于继承（CARP） | 不触及 | — |
| 8 | `BattleSession` 只加门禁与单行委托（A1） | 不触及 | — |
| 9 | 无 `static INSTANCE`（A2） | 不触及 | — |
| 10 | 虚拟线程走 `VirtualExecutors`（A3） | 不触及 | — |
| 11 | 服务发现无静态兜底（A4） | 不触及 | — |
| 12 | 路由唯一归属（A5） | 不触及 | — |
| 13 | 完整复刻 C++ 语义（A6） | 触及 | 仅排查与观测，无 C++ 语义变更；按规则第 4 节注明不同步 `SceneServerAnalysis` |
| 14 | battle 内 ID 对齐 C++（A7） | 不触及 | — |
| 15 | 序列化/线格式一致（A8） | 不触及 | 协议与字段不变 |
| 16 | 只读外部源码（A9） | 不触及 | — |

## Migration Plan

1. `SightNotifyService` 加 LOGGER 与 debug 日志；抽 `resolveObjTypeId`。
2. 新增 `WildMonsterAppearVisibilityTest`。
3. 全模块回归；保持 change 活动，等联调日志定位后再开后续 change。
4. 回滚：回退 commit 即可（无行为变更，仅多打日志）。

## Open Questions

- C++ `GOAppear` 的 `masterguid` 对野怪填什么？（需与 `SSBattle_MsgPoster.cpp` 的 GOAppear 拼装逐字段核对）
- GS 转发时 `usernetinfo` 是否覆盖到目标玩家、`gcnid` 是否正确？
- Unity 侧 20001-20009 的资源/配置是否存在？
