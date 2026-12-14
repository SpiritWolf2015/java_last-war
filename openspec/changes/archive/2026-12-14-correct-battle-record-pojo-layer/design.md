# Design

## Context

- 现状：`BattleRecord.java` 位于 `battle/model/`，注解 `@Data` / `@NoArgsConstructor` /
  `@AllArgsConstructor`，18 个纯数据字段（含 2 个 `List<Long>` 初值 `new ArrayList<>()`），
  声明 `InBattleService`，另有 6 个手写 `add*` 方法。动机与实测证据见 `proposal.md`。
- 约束一：`.codebuddy/rules/BattleSession拆分开发规则.md` 4.1 把 `battle/model/` 定为 pojo 层，
  4.1.1 要求 pojo 源码只保留字段 / 构造器 / Lombok 注解，SHALL NOT 声明任何手写方法；
  带逻辑的方法 SHALL 迁到 service / dao。
- 约束二：`BattleLayerContractTest.KNOWN_POJO_HANDWRITTEN_CLASSES` 现为 `Set.of()`，
  `knownPojoHandwrittenClassesAreStillImpure` 做 STALE 销项校验，规则明确清单只减不增——
  SHALL NOT 通过登记该类来放行 6 个方法。
- 约束三：`check_layer_hygiene.py` J1–J8 为纯全量硬门禁；`check_thread_ownership_no_lock.py`
  规则 7 按模块 + 包路径 `scope_of()` 反推作用域，`battle/model` → battle。

## Goals / Non-Goals

**Goals:**

- 把 `BattleRecord` 的层次声明与实际职责对齐；pojo 源码达到零手写方法。
- 用语义锁定测试把这次归类钉死，防止「为绕门禁标回 service」回潮。

**Non-Goals:**

- 不删除或改写 `BattleRecord` 类本身（它仍是预留的战斗结果 DTO）。
- 不新建任何 service / dao / facade，不为 6 个方法保留等价能力。
- 不改 `BattleLayerContractTest` 的判据代码、`KNOWN_POJO_HANDWRITTEN_CLASSES`、
  `KNOWN_POJO_BUSINESS_METHODS` 或任何 CI 基线文件。
- 不触碰 C++ 语义与 `docs/cppToJava/servers/` 知识库。

## Decisions

### D1 · 6 个方法直接删除，不迁到新建 service

- **决定**：删除 `addWinnerPlayer` / `addLoserPlayer` / `addKill` / `addDeath` /
  `addDamage` / `addHealing`，只留字段与 Lombok 注解。
- **依据**：全库 `grep -rn` 与 `git status --short` 实证，6 个方法及 `BattleRecord` 本身零调用点、
  零使用点；C++ `SSBattle.h:49` 的 `SBattleResult` 是纯结构体、无任何方法；
  `openspec/config.yaml` 明定 "never copy code that has no call site in C++"。
- **备选（已否决）**：新建 `BattleRecordService implements InBattleService` 承载 6 个方法，
  字面贴合 4.1.1「带逻辑的方法 SHALL 迁到 service / dao」。否决理由：迁出的目标类同样零生产
  调用点，只是把死代码从 pojo 换到 service，还新增一个 Java 类型与零调用 service，
  违反「不自造 C++ 没有的结构」与避免过度设计。该选择已由用户裁定「直接删除（推荐）」。
- **不扩清单**：`KNOWN_POJO_HANDWRITTEN_CLASSES` 保持 `Set.of()`，
  `pojoClassesHoldNoHandwrittenMethods` 自然放行，无需改判据。

### D2 · 契约改动只换 import 与 implements 一处

- **决定**：`import ...layer.InBattleService` → `...layer.InBattlePojo`，
  `implements InBattleService` → `implements InBattlePojo`；仍是恰好一个层次契约。
- **门禁交叉复核**：`InBattlePojo` 属 battle 契约族，与 `scope_of()` 对 `battle/model` 的
  battle 判定一致，不触发 `CONTRACT_SCOPE_MISMATCH` / `CONTRACT_SCOPE_CHANGED`；
  类无 `static final` 常量（J1）、类名无受管后缀（J2/J3）、无 `transient`（J4）、
  不声明 `InBattleEntity` 且字段不持有实体类型（J6）、不在 controller / service 层（J7）、
  非 `*Utils`（J8）；无 DI 构造点，`check_di_contract_coverage.py` 不涉及。
- **行尾**：目标文件实测 `CR=128 / LF=128`（纯 CRLF），Edit 工具保持 CRLF；
  改后复核 `CR == LF == 80`，`git diff --check` CLEAN。

### D3 · 语义锁定测试形态沿用既有先例

- **决定**：在 `BattleLayerContractTest` 补一个测试，断言 `BattleRecord` 被
  `layerClasses(InBattlePojo.class)` 扫到、不在 `KNOWN_POJO_HANDWRITTEN_CLASSES`、
  `handwrittenMethodNames(pojo)` 为空、且不再声明 `InBattleService`。
- **依据**：与既有 `lombokPilotClassShallBeClean` / `userNetInfoShallBeCleanAndUnregistered`
  同形态，不改判据代码，只加断言；`check_all.py` 第 11 步的 `*ContractTest` 会跑它。
- **备选（已否决）**：只靠现有 `pojoClassesHoldNoHandwrittenMethods` 覆盖。否决理由：
  该判据只拦「pojo 里有手写方法」，不拦「又标回 service」，无法防本次问题回潮。

### D4 · 走 `skip_specs: true`

- **决定**：`.openspec.yaml` 声明 `skip_specs: true`，不产 delta spec。
- **依据**：无 spec 级行为契约变更，既有 `battle-layer-contract` / `battle-pojo-anemia` /
  `layer-hygiene` 已覆盖全部约束；`openspec validate` 对零 delta change 要求该标记，
  且 SHALL NOT 为通过校验硬造 requirement。归档时无 delta spec 需同步主 spec。

## Risks / Trade-offs

- **[风险] 未来要给战斗结果做累加统计时没有现成入口** → 该场景应在实际出现调用点时
  按 4.1.1 迁到真正的 service / dao；当前 6 个方法无任何调用方，删除零成本。
- **[风险] 改契约后 `initLayerClasses()` 扫描口径变化触发其它断言** → 用
  `-Dtest=BattleLayerContractTest` 定向测试 + `python scripts/ci/check_all.py` 全量门禁验证。
- **[权衡] 保留一个全库零使用点的 DTO 类** → 用户明确只要求纠正层次与移走方法，
  不删类；它对应 C++ `SBattleResult`，作为预留数据载体保留。

## Migration Plan

无部署 / 回滚步骤：纯源码层次声明与死方法删除，随常规停服更新生效；
`src/main/java` 结构变化属 P1（方法删除 / 签名变化），仅 patch 发布前需按
`JVM热更友好编码规范.md` 3.2 阻断面审，日常停服更新不受限。
