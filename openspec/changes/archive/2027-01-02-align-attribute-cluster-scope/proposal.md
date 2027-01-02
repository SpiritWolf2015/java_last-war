# Proposal

## Why

`align-framework-session-scope` 销项后规则 7 基线剩 8 条，其中属性簇
`AttributeModifier` / `AttributeValue` / `HeroAttribute` 与 `Vector3` 四条
单独改契约的连锁各为 (2,0) / (3,1) / (1,3) / (2,1)，且 4 条一起改会产生
4 处 X3 + 3 处 X1 + 5 个 J10 目标。本轮按「成对预检 → 跨族调用预收口 →
整簇同族化」三步，把销项成本压到零连锁。

## What Changes

- **成对预检**：7 组成对/成组组合临时改契约并跑第 17/14 步，得到连锁成本表；
  选 `AM+AV+HA` 三元组（销项 3 条）为落地目标。
- **跨族调用预收口**：28 处 `AttributeValue` / `AttributeModifier` 的直接
  getter/setter 调用，改为经 12 个 dao 具名入口 + service 转发方法访问；
  预收口后第 17 步 X3 连锁从 4 处（20+2+5）降到 1 处 X1。
- **整簇同族化**：7 个类契约改为 `ProcessPojo` / `ProcessService` / `ProcessDao`，
  其中 4 个 service/dao 从 `battle/system`、`battle/world` 移包到
  `sceneserver/attribute/`（process 作用域），与 `scope_of()` 一致。
- **X1 消除**：`BattleValueFactoryDao.attributeValue` 工厂返回迁移后
  的 `ProcessPojo` 会成异族返回；把该工厂从 `BattleValueFactoryAccess` /
  `BattleValueFactoryDao` 移除，改由 `AttributeValueWriteDao.create` +
  `AttributeValueService.createAttributeValue` 承接唯一调用点。
- **销项 3 条**：`thread_ownership_contract_scope_allowlist.txt` 8 → 5，
  同步 `MessageHandlerManagerScopeContractTest` 计数锁与
  `BattleLayerContractTest` 两处 pojo 契约判定语义锁。

## Capabilities

无（纯契约作用域对齐与调用点收口，`.openspec.yaml` 设 `skip_specs: true`）。

## Impact

- 代码：17 个文件（4 个移包、7 个契约变更、28 处调用点、工厂迁移、测试夹具）；
  5 个 `.proto` 与只读外部源码零改动。
- 门禁：第 3 步 `contract-scope: declared=407 allowlist=5 violations=0 stale=0`；
  第 14 步 `refs=133 → 128`、`targets=38 → 36`、`allowlist=1` 不变；
  第 17 步 `violations=0 mode=full`；第 18/20 步计数零变化。
- 文档：纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。
