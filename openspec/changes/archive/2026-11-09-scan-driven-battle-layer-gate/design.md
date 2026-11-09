## Context

四层声明门禁目前由四张手写静态清单驱动：`CONTROLLER_CLASSES` 25 / `SERVICE_CLASSES` 171 / `DAO_CLASSES` 6 / `POJO_CLASSES` 45，合计 **247 项**，对应约 247 行 import。P1-4 加的 `everyContractImplementorIsRegistered` 断言保证「实现契约的 public 类都在清单里」，但新增类仍需手工登记 + 加 import。本轮改为扫描驱动，彻底免维护。

### 反射探针实测（临时 JUnit 探针，跑完即删）

| 指标 | 值 |
|---|---|
| `sceneserver` 包顶层类（跳过内部类） | 651，unloadable 0 |
| `public && !isInterface && 实现任一契约` | **247** |
| 四清单合计 | **247** |
| `pub-not-listed` / `listed-not-pub` | **0 / 0** |
| 清单里未实现契约的项 | 0 |
| 边界 | 2 个 package-private（`RobotAlwaysCondition` / `RobotHasLockedTargetCondition`，既有 D16 豁免）+ 5 个接口（按 `isInterface()` 排除） |

**结论**：扫描口径与四清单**完全等价**。P1-4 的一致性断言一直在保证这一点，因此本轮不是改变门禁覆盖面，而是把「扫描结果」从校验对象提升为分类来源。

### 为什么不需要复杂排除表

`complete-battle-layer-coverage` D18 的 51 个永久排除（23 接口 + 13 根对象/装配 + 15 边界个案）都是**未实现层次契约**的类；扫描只收「实现任一契约」的类，这些类本就不在结果里。规则 §4.1 的进程级 Spring 入口（`service/` / `util/` 包）同理。重构后 SHALL NOT 引入新的排除表，保持口径简洁。

## Decisions

### D1 · 扫描口径

`public && !cls.isInterface() && CONTRACTS.anyMatch(c -> c.isAssignableFrom(cls))`。与 P1-4 的 `everyContractImplementorIsRegistered` 逐字一致，故探针结果 247 = 清单 247。扫描一次缓存在 `LAYER_CLASSES`（`Map<Class<?>, List<Class<?>>>`），避免每条断言重扫 651 个类；`scanSceneServerClasses()`（纯 JDK 目录遍历 + `Class.forName(..., false, ...)`，含加载失败与非空断言）原样保留。

### D2 · 逐处改动表

| 位置 | 改动 |
|---|---|
| 类 Javadoc | 「枚举清单 / 新增须同步加入清单」→「扫描自动分层 / 声明契约即自动纳入」 |
| 296–400 | 删 4 个清单定义（约 105 行） |
| `CONTRACTS` 后 | 新增 `LAYER_CLASSES` + `initLayerClasses()` + `layerClasses(contract)` |
| `everyContractImplementorIsRegistered` | **删除**（见 D3） |
| `everyTouchedClassDeclaresExactlyOneLayer` | 局部清单合并改为 `allLayerClasses()`（对扫描结果验证唯一层次） |
| `controllerClassesDeclareOnlyController` / `serviceClassesDeclareOnlyService` / `daoClassesDeclareOnlyDao` | 清单 → `layerClasses(对应契约)` |
| `pojoDoesNotDependOnUpperLayers` / `pojoClassesHaveNoBusinessMethods` | → `layerClasses(InBattlePojo.class)` |
| `serviceDoesNotDependOnController` / `daoDoesNotDependOnUpperLayers` | → `layerClasses(对应契约)` |
| `upperLayersDoNotBypassServiceBoundary` | controller 部分 → `layerClasses(InBattleController.class)`；显式列举的 7 个新 service 与 `UnitRegistry` / `BattleSession` / `EnhancedBattleSessionManager` 硬编码**保留**（与清单无关） |
| `fourLayerClassesHoldNoCrossBattleState` / `fourLayerClassesExposeNoGlobalLookup` | 已用 `allLayerClasses()`，仅改其实现 |
| `allLayerClasses()` | 4 行 `addAll(清单)` → 遍历 `CONTRACTS` 合并扫描结果 |
| import | 新增 `java.util.LinkedHashMap`；失效 import 由 `spotless:apply` 自动清理 |

4 个独立登记 Map（`D1_ALLOWED_METHODS` / `VALUE_OBJECT_PRIMITIVES` / `ALLOWED_STATIC_STATE` / `KNOWN_CROSS_BATTLE_STATE_GAPS`）、`CONTRACTS`、`GLOBAL_LOOKUP_NAMES`、全部辅助断言方法零改动。

### D3 · 删除一致性断言的论证

`everyContractImplementorIsRegistered` 的语义是「扫描发现的 public 实现类 SHALL 在手写清单里」。清单删除后该命题恒真、无防御价值；其原本防的「漏登记」在扫描驱动下**不可能发生**（分类即扫描结果）。`everyTouchedClassDeclaresExactlyOneLayer`（改为对扫描结果）继续保证「恰好一个层次契约」，`scanSceneServerClasses()` 的非空与 unloadable 断言继续保证扫描有效。故门禁 16 → 15 不是放宽，是移除冗余。

### D4 · 等价性验证

实施后跑第二次临时探针，读 `LAYER_CLASSES` 各层 size，SHALL 为 **25 / 171 / 6 / 45**（与原清单逐层一致）、合计 247；探针跑完即删，不入库。

### D5 · 零语义变更，不建 MODIFIED delta

按 `fix-battle-spec-purpose-sections` 先例，主 spec requirement 无新增 / 修改 / 删除，不建 `## MODIFIED Requirements`；delta spec 用新 capability `battle-layer-scan-driven-gate` 承载一条可校验约束（不编码类名，符合 `config.yaml` specs 规则）。

### D6 · 行尾与编码

目标文件纯 CRLF（876/876），插入内容按 CRLF 构造；新建 change artifacts 纯 LF / UTF-8 无 BOM。改完 `git diff --check`、`spotless:check` 兜底。

### Architecture Principles Compliance

| 原则 | 结论 |
|---|---|
| SRP / OCP | 分类职责从「手写清单」内聚为单一扫描入口，新增类对扩展开放、对修改关闭 |
| A2 | `LAYER_CLASSES` 是测试内 static final 缓存，不是进程级业务单例，不引入全局反查 |
| A1-A9 | 不改线程模型、不引入全局结构、不改层次契约、不放宽其余断言、不新增依赖 |
| 规则 4.1 | 「新增或重构触及的类 SHALL 实现且只实现一个层次契约」由扫描 + 唯一性断言继续强制 |

## Risks / Trade-offs

- 静态清单删除后不再有「可读的类名一览」，但 `LAYER_CLASSES` 运行时可打印、且有探针等价性验证；收益是零维护。
- 扫描依赖 `target/classes` 已编译产物；`mvn test` 的 test-compile 阶段保证产物存在，`scanSceneServerClasses()` 的 unloadable / 非空断言在缺失时会直接失败而非静默放行。
- 单文件 diff 较大（约 -350 行），但纯测试文件、可用本地 `git revert` 回滚；分三级回归 + 等价性探针兜底。

## Non-Goals

不改生产代码、不改四层契约接口、不改 4 个独立登记 Map、不引入排除表、不改 `battle-layer-scan-gate` 主 spec 文本、不做 P1-5 清单收敛试点等其它候选。
