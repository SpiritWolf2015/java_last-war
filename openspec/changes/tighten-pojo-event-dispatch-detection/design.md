## 决策 1 · 不引入 Lombok，用门禁实现「强制」

用户诉求的本质是「强制保证 POJO 里的业务逻辑必须迁到 service/dao」。Lombok 只减少样板代码，
不产生约束：加了 `@Data` 的类照样可以手写 `setSummonTotalLife`。三个具体冲突：

1. `@Slf4j` 生成 `log` 字段，违反 `.codebuddy/rules/Java代码格式规范.md` 规则 19
   （日志字段一律 `LOGGER`）。
2. Lombok 生成的 `equals` / `hashCode` / `toString` 会进入 `getDeclaredMethods()`，
   与 `BattleLayerContractTest.detectPojoBusinessMethodsByBody()` 的按方法体扫描相互影响，
   需逐一复核 `isLanguageStructure` 白名单（当前已覆盖）。
3. `GameUnit` 1664 行、222 个 public 方法，是 `GameObject → GameUnit → Hero/NPC` 继承根类；
   全量改造是巨型重构，按既定分批节奏需拆多批，收益仅「少写 getter/setter」。

项目已有更强的机制：`BattleLayerContractTest.hasBusinessFeature`（`:561-573`）按**方法体特征**
判定而非名字前缀（2026-11-11 专门修过「按 get 前缀放行领域逻辑」的漏洞），
`KNOWN_POJO_BUSINESS_METHODS = Map.of()`（零缺口）、`D1_ALLOWED_METHODS` 收敛到最小集合。
该门禁名字匹配 `*ContractTest`，已在 `scripts/ci/check_all.py` 第 4 步的 CI 里跑。

## 决策 2 · `setSummonTotalLife` 是治理后合规，不是遗漏

`2026-11-11-pojo-anemia-gap-audit/design.md:422`：
> 1b summon 组 | `setSummonTotalLife` / `getSummonRestLifeTimeMs` | 2 个生产 + 1 个测试调用点
> **全部已传 nowMillis** … 方法体里的 `System.currentTimeMillis()` 只是回退 | **已完成**

当前 `GameUnit.java:577-588`：
`Math.max(0, totalLifeTimeMs)` → 写 `summonTotalLifeTimeMs` → 计算 `summonExpireAtMillis = now + life`。
调用方 `SkillEffectFactory.java:371` 与 `SightNewWatcherSnapshotTest.java:294` 均显式传入时间。
无时间/随机源、无 `synchronized`、无跨对象协作、控制流 1 个 if，`hasBusinessFeature` 不命中。
**结论：无需迁移，用户举的例子恰好是治理闭环后的合规状态。**

## 决策 3 · 补 `.forEach(` 特征，实测精确无伤

现状 `cross`（`:570-571`）：
```java
boolean cross = b.contains("getBehaviorAccess().") || b.contains("getCombatAccess().")
    || b.contains("getImpactAccess().");
```
7 个 `notifyXxx`（`:1112-1144`）方法体形如
`listeners.forEach(listener -> listener.onDamageTaken(this, damage));`：
- 不含三种 `*Access().` 前缀 → `cross = false`
- `forEach` 不是 `if/for/while/switch/synchronized/try/catch` 关键字 → 不计入 `control`
- 方法名不以 `get/set/is/has/can` 开头，但 `control = 0` → `nonAccessorName` 要求 `control >= 3`，不命中

故门禁放行。本轮把 `cross` 扩展为追加 `|| b.contains(".forEach(")`。

**实测**（改特征、暂不登记，`mvn -pl scene-server -Dtest=BattleLayerContractTest test`）：
`pojoClassesHaveNoBusinessMethods` FAIL，报
`[GameUnit.notifyDamageTaken, notifyHealthRestored, notifyManaRestored, notifyDead,
notifyRevived, notifyMoved, notifyKillAchieved]` —— **正好 7 个，零误伤**。
这组数据同时是「未登记会被拦下」的真红证据（组 A）。

## 决策 4 · 按 spec req1 登记 7 个事件通知，不是放宽

`battle-pojo-anemia` req1 明确：
> 按类显式登记且由契约静态断言守卫的状态刷新、**事件通知**、容器增删、值对象原语与对象复制
> SHALL 视为访问器等价形态 … 该登记名单 SHALL 为经逐方法论证的最小集合，
> SHALL NOT 用于放行跨对象协作、触达时间或随机源、重控制流或状态机业务方法

7 个 `notifyXxx` 逐方法论证：方法体均为单行 `listeners.forEach(...)`，只做 listener 事件派发，
不读时间/随机源、不写自身状态、无状态机、无重控制流、不做业务计算 → 属 req1 允许的「事件通知」。
登记到 `D1_ALLOWED_METHODS`（`isRegisteredException` 查的正是该集合），并同步修订 Javadoc：
保留「SHALL NOT 用于放行时间/随机源、重控制流、状态机或状态变更业务方法」的约束。

**为什么是收紧**：此前任何新增的 lambda 事件派发都不受约束；现在未登记项必被拦下，
而 7 项既有登记是经论证的最小集合，且由 `d1AllowedMethodsAreDeclaredAndNonRedundant` 校验
「每项在目标类确有声明、不被访问器前缀白名单覆盖」。

## 决策 5 · 语义锁定测试与真红验证

新增 2 个 `@Test`（用例数 14 → 16）：
- `unregisteredEventDispatchShallBeDetected`：直接断言
  `hasBusinessFeature("notifySomethingNew", "listeners.forEach(...)")` 为 true。
- `gameUnitEventNotificationsShallBeRegistered`：断言 7 个 notify 均在 `D1_ALLOWED_METHODS`。

真红验证：
- **组 A**（已实测）：保留 `.forEach(` 特征、去掉 D1 登记 →
  `pojoClassesHaveNoBusinessMethods` FAIL，精确列出 7 个未登记方法。
- **组 B**（已实测）：去掉 `.forEach(` 特征 →
  `unregisteredEventDispatchShallBeDetected` FAIL（16 例中仅 1 例失败，其余 15 例绿），
  `RESTORED=1` 后 EXIT=0。证明新增特征被语义锁定测试精确锁住。

## 边界（Non-Goals）

- 不改 `GameUnit` 生产代码、不迁移/删除任何方法、不引入 Lombok。
- 不改 `battle-pojo-anemia` req1 文本；本轮只新增一条 ADDED requirement 固化门禁新能力。
- 不动 `SceneServerAnalysis`（纯 Java 门禁改动，无 C++ 语义变更，按
  `移植文档沉淀规则.md` 第 4 节的工程化例外处理）。
- 不把 `checkstyle` 收紧为硬门禁（仍属待办）。

## 验收准则

- 定向 `BattleLayerContractTest` 16 例全绿；全量 `mvn test` 通过。
- `python scripts/ci/check_all.py` EXIT=0（确认 `*ContractTest` CI 门禁仍绿）。
- `openspec validate --changes` 通过；归档后主 spec 与 ADDED delta 一致。
- 修改既有文件保持纯 CRLF（该测试文件实测 CR=LF=611）。
