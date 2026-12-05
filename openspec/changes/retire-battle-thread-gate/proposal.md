# Proposal: D4 门禁退场（彻底迁到承载者）

## Why

归档 change `2026-12-05-slim-battle-session-unit-graph` 的 design D4 原定「28 处 `guardVoid`
门禁方法的能力改由对应承载者直接委托到 service（跳过 `shouldEnqueueToBattleThread`）」，
理由是 battle 逻辑层为单虚拟线程 actor、门禁在 owner 线程内本不触发。B3 实施时实证发现这些
方法属 A1 白名单生命周期 / 线程边界职责，D4 未执行，并把 spec delta 据实订正为
「线程门禁 SHALL 保留在根对象白名单职责」。

用户 2026-12-05 裁定：单独新建 change 处理 D4 门禁退场，且选择「彻底迁到承载者」——
28 个方法整体迁到对应承载者 / service，根对象删除这些 facade 方法，同步大改对象图、
调用点与测试，接受远超 D4 字面的规模；连续做完、不中途打断，可拆多个本地 commit，
最后归档，仅本地 commit **SHALL NOT `git push`**。

## What Changes

- 新建 `BattleCommandAccess` 窄接口（28 方法）与 `BattleCommandAccessImpl` 承载者
  （唯一字段 `final BattleSession session`，经装配 getter 延迟解引用真实 service），
  方法体保留原参数校验、去掉门禁投递，直接委托到对应 service。
- `BattleCapabilityBundle` 增第 16 个能力域字段、implements 新接口并补 28 个委托方法；
  `BattleAssembler` 早构造新承载者并注入 bundle。
- `BattleSession` 删除 28 个 facade 方法与 `gateHelper` 字段 / `BattleThreadGateHelper`
  依赖，补所需装配 getter；删除 36 个门禁 `*Command` 类与 `BattleThreadGateHelper`
  （`BattleCommand` 基类与 `BattleThreadContext` 的 actor 命令通道 SHALL 保留）。
- 生产与测试调用点从 `session.xxx(...)` 迁移到 `session.getCapabilityBundle().xxx(...)`；
  `TestCapabilitySource` 的 `session.xxx` 桥接委托改到 `bundle().xxx`。
- 同步修订 `.codebuddy/rules/BattleSession拆分开发规则.md` 第 5 节与
  `.codebuddy/agents/{architecture-reviewer,java-implementer}.md` 的门禁检查项；
  演进 3 个源码锁为真红终态（回添 `gateHelper.guardVoid` 或命令类即 FAIL）。
- MODIFIED 主 spec `battle-session-real-slimming` 的门禁 requirement，反转
  「保留」结论为「退场」，保留全部 scenario 名称。

## Capabilities

### New Capabilities

- `battle-command-access`：28 个战斗命令入口由能力域承载者承接，参数校验逐字保留，
  门禁命令类与 helper 退场，生命周期 / 线程边界白名单重新收敛。

### Modified Capabilities

- `battle-session-real-slimming`：演进「线程门禁」requirement 与「白名单职责保留」
  scenario 的边界描述；其余 requirement 与 scenario 名称逐字不变。

## Impact

- `scene-server` 的 `battle/manager/` / `battle/world/` / `battle/di/` 与约 145 个
  `src/test` 文件；不改协议、线格式、战斗数值与 C++ 对齐结论。
- 删除 36 个 `*Command` 类与 1 个 helper 类属结构变更，部署走停服更新，非 patch 热更。
- 纯 Java 结构重构、不涉及 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节
  **不同步**对应服务器知识库（归档说明注明理由）。
