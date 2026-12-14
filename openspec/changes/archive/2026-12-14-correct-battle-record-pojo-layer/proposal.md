# Proposal

## Why

1. `scene-server/.../battle/model/BattleRecord.java` 是 `@Data` + `@NoArgsConstructor` +
   `@AllArgsConstructor` 的 18 字段纯数据载体（对应 C++ `SSBattle.h:49` 的 `SBattleResult`，
   后者是 10 个 `UINT32` 字段 + 零初始化构造器的纯结构体、无任何方法），按
   `.codebuddy/rules/BattleSession拆分开发规则.md` 4.1 的目录落点（`battle/model/` → pojo）
   与职责，SHALL 声明 `InBattlePojo`，实际却声明 `InBattleService`。
2. 错标的历史原因在归档里可查：`openspec/changes/archive/2026-11-08-complete-battle-layer-coverage/design.md:590`
   写「`BattleRecord` 有 6 个被拦方法，若归 pojo 需按 D13 登记；**建议归 service 免扩清单**」，
   即当轮为规避 POJO 手写方法门禁（D13 登记）按「充血无 service 字段」组做的规避性归类，
   不是按职责判定。现 `KNOWN_POJO_HANDWRITTEN_CLASSES` 已清成 `Set.of()`，
   该规避已无必要且构成「用层次声明绕开门禁」的坏先例。
3. 全库实测（`grep -rn` + `git status --short`）：这 6 个 `add*` 方法与 `BattleRecord` 本身
   均**零调用点、零使用点**，C++ 侧无对应逻辑，属 Java 自造充血死代码。
   按 `openspec/config.yaml` 的 "never copy code that has no call site in C++" 与
   `.codebuddy/rules/` 的死代码约束，SHALL 直接删除而非迁到新的零调用 service。

## What Changes

- `BattleRecord` 的层次契约由 `InBattleService` 归位为 `InBattlePojo`（唯一契约，仍恰好一个）。
- 删除 6 个零调用点手写方法：`addWinnerPlayer` / `addLoserPlayer` / `addKill` /
  `addDeath` / `addDamage` / `addHealing`；源码只保留字段、构造器与 Lombok 注解，
  满足 4.1.1「POJO 严格判据」。
- 补一条语义锁定测试，锁定 `BattleRecord` 归 pojo、零手写方法、未登记在
  `KNOWN_POJO_HANDWRITTEN_CLASSES`，防止回退。
- **BREAKING**：无。零调用点方法删除不改变任何生产行为；类本身零使用点，
  无协议 / 线格式 / 配置键 / 线程模型 / 消息 ID 变化。

## Capabilities

### New Capabilities

（无）

### Modified Capabilities

（无）

> 纯层次归类纠正 + 死代码删除，无 spec 级行为契约变更；既有
> `battle-layer-contract` / `battle-pojo-anemia` / `layer-hygiene` 三份 spec 已完整覆盖
> 「恰好一个契约」「POJO 零手写方法」「按职责声明契约」，无需新增或改动 requirement。
> 按项目先例以 `.openspec.yaml` 的 `skip_specs: true` 声明，SHALL NOT 为通过校验硬造 requirement。

## Impact

- **代码**：仅 1 个生产 Java 文件 + 1 个门禁测试文件；`BattleRecord.java` 保持纯 CRLF、
  UTF-8 无 BOM、末尾单换行。
- **门禁**：`BattleLayerContractTest.pojoClassesHoldNoHandwrittenMethods` 新增覆盖该类；
  `scripts/ci/check_layer_hygiene.py` J1–J8、`check_thread_ownership_no_lock.py` 的契约作用域
  交叉校验（`battle/model` 判 battle，与 `InBattlePojo` 契约族一致）、
  `check_di_contract_coverage.py`（无 DI 构造点）均不受负面影响。
- **C++ 语义**：**无 C++ 语义变更**。类注释引用的 `SBattleResult` 仅用于确认「C++ 侧无对应方法」，
  本轮不改任何移植结论。按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节，
  不适用「回写对应服务器知识库」，SHALL NOT 派 `doc-syncer`；归档说明中注明。
- **架构原则**：A10（一文件一主体、禁 lambda / switch）不触及；未新增 Java 类型。
