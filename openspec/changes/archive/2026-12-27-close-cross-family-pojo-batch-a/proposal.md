# Proposal

## Why

X2 清零后第 17 步剩 X3 22 文件 836 处。实证：834 处宿主是 `scene-server/process/`
的 `ProcessService`，接收者是 `InBattlePojo`（GameUnit 421 / Hero 136 / BattleUserInfo 83 /
BattleInfo 59 / NPC 35 等）的 getter / setter；另有 39 处 `new` 异族 pojo。
按规则 4.2.3「唯一合规路径是把 pojo 访问收口到 dao 具名入口」，
SHALL NOT 靠改契约声明或移包绕过。

其中 13 处是 `declared_vars` 全文件变量名→类型覆盖造成的词法误报
（调用的方法名在该 pojo 及继承链上不存在），按「误报补例外并同步 CI 脚本」处理。

## What Changes

- **X3 判据精确化**：只统计「异族 pojo 接收者 + 该 pojo 及其继承链上真实存在的方法」；
  Lombok 生成的访问器由字段与注解静态推导；补具名真红锁定。
- **新建 14 个 `ProcessXxxQueryDao`**（`ProcessDao`，静态具名入口）承接 782 处跨族
  getter / setter 调用；`BattleValueFactoryDao`（`InBattleDao`，同族返回合法）扩展
  工厂方法承接 39 处 `new` 异族 pojo。
- **按 D3 分批替换**：M1-4 处理 X3 前 3 个大文件（`BattleUnitCombatService` /
  `BattleUnitBehaviorService` / `BattleService`），其余留 M1-5 / M1-6。
- 基线按实测销项；第 17 步仍为只减不增基线形态，M1-7 转纯全量硬门禁。

## Capabilities

### Modified Capabilities

- `cross-family-pojo-access-gate`：新增「X3 SHALL 只统计 pojo 上真实存在的方法」Requirement。

## Impact

- 代码：14 个新 dao + `BattleValueFactoryDao` 扩展 + 3 个大文件调用点；
  判据脚本、语义锁、基线。
- 门禁：第 17 步 X3 存量按批销项；第 18 步 201 条、第 14 步 refs=155 等不变。
- **BREAKING**：新增 public 方法与调用点形态变化属 P1 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。

## 归档说明（2026-12-27）

- 里程碑 A / M1-4，纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。
- X3 判据精确化为「pojo 及继承链上真实方法」，补 2 个具名真红；X1 补 enum 返回豁免与 1 个真红；
  语义锁用例同步。
- 新建 14 个 `ProcessXxxQueryDao`、`BattlePojoQueryDao`，扩展 `BattleValueFactoryDao` 工厂入口；
  前 3 个 X3 大文件 450 处调用收口到 dao 具名入口，补全 javap 推导的 dao 方法。
- 基线 22 → 18 条（仅 X3 存量）；Checkstyle 行宽由 `spotless:apply@format-full` 收敛，
  3 个源码语义锁断言同步为 dao 形态。
- 验证：全 18 步 exit=0、全库测试通过、`openspec validate --changes --strict` / `--specs` 通过；
  第 18 步 201 条、第 14 步 refs=155、5 个 `.proto` 零改动。
- **BREAKING**：新增 public 方法与调用点形态变化属 P1 结构变更，发布 SHALL 走停服更新。
