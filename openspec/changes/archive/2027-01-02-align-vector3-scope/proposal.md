# Proposal

## Why

`align-attribute-cluster-scope` 销项后规则 7 基线剩 5 条，用户要求复用销项模式收口
`Vector3`。先做完整预检：单把 `Vector3` 改 `ProcessPojo` 会产生 2 处 X1
（`BattleValueFactoryDao.vector3` / `GameUnitQueryDao.sanitizeOffset` 返回异族 pojo）
与 1 个 J10 目标 `Vector3 refs=3`（`UnitMovementState` 1 处、`GameUnit` 2 处字段）。
`Vector3` 是 `@Data` 且 `Vector3WriteDao.normalized` 有 3 处 setter 调用，
无法靠「发布后只读化」消除 J10 引用；而 `GameUnit` 是剩余最难的错位条目
（39 处 X3），不适合本轮一并同族化。

因此复用 `align-framework-session-scope` 的第二种样板：**保持 `InBattlePojo`
契约族不变，移包到 battle 作用域目录**，使 `scope_of()` 的 `measured` 由
process 变 battle 与 `declared` 一致，契约族不变也就不重判第 14/17 步引用边。
预检确认除第 3 步的 STALE 销项信号外全绿。

## What Changes

- `Vector3` 从 `sceneserver/gameobject/base/` 移到 `sceneserver/battle/model/`
  （`BATTLE_PKGS` 内的作用域包），`InBattlePojo` 契约保持不变；
  84 个 FQN import 同步，3 个同包测试补 import。
- 规则 7 基线销掉 `Vector3` 一条（`allowlist` 5 → 4，只减不增）；
  同步 `MessageHandlerManagerScopeContractTest` 计数锁 5 → 4。
- 按规则 7 的 3.1 子批既有机制，给 `GameUnit.java` 基线条目加
  `adapter: Vector3 移包 import 适配` 标记：该文件因 import 同步相对
  `origin/main` 有变更，属「调用方适配期」，仍命中错位判据且 SHALL NOT 借此销项，
  后续批次销项时一并移除标记。

## Capabilities

无（纯移包与契约作用域对齐，`.openspec.yaml` 设 `skip_specs: true`）。

## Impact

- 代码：89 个文件（1 个移包、87 个 import 同步、2 个测试 import）；
  基线 1 个文件；5 个 `.proto` 与只读外部源码零改动。
- 门禁：第 3 步 `contract-scope: declared=407 allowlist=4 violations=0 stale=0`；
  第 14 步 `refs=128 targets=36 allowlist=1 violations=0`；
  第 17 步 `violations=0 mode=full`；第 18/20 步计数零变化。
- 文档：纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。
