## Context

四层架构拆分系列（9 批）已闭环，`BattleLayerContractTest` 现有 14 条断言覆盖 req1/req2 与 req3 的浅层验证。本 change 只强化 req3「层次契约 SHALL NOT 引入跨战斗共享状态」的实证深度，不动 req1/req2、不动生产代码、不放宽任何既有断言。

### 现状与缺口（实测）

| 断言 | 现状 | 缺口 |
|---|---|---|
| `contractsAreEmptyMarkersWithoutGlobalLookup` | 只查 4 个契约接口自身零方法零字段 | 不检查实现类是否持有静态运行态 |
| `twoBattlesHaveIsolatedPojoState` | new 两个不可变 `BattleSeed` 比 battleId / battleType | 无写入、无「互不影响」验证 |

旧梳理里「req2 未覆盖方法参数」的结论已不成立：`assertNoUpperLayerTypes` 实际查了字段 / 构造参数 / 方法返回与参数签名。本 change 不涉及 req2。

### 前置实测结论

- python 源码正则实测：四清单 **247 类** 零 `static` 非 final 字段、零 `static` 初始化块、零多行 `static` 非 final 字段、零反查形态 `public static` 方法。
- `static final` 可变容器仅 1 项：`DamageCalculator.LEGACY_DAMAGE_API_WARNED`（`AtomicBoolean`，进程级「告警只打印一次」开关，不承载战斗运行态）→ 登记为**合法豁免**。
- 全库唯一 `static` 非 final 字段 `ApplicationContextProvider.context` 属进程级 Spring 框架桥接，不在四清单，按 §4.1「进程级 Spring 入口类不纳入」不约束。
- **反射实测修正正则结论**：新增断言首次定向即抓到 `RobotSkillMemory.MEM`（`RobotSkillMemory.java:86`，`private static final ConcurrentHashMap<Long, Memory>`），按 objGuid 存机器人行为树运行时黑板，`of()` / `clear()` 被 12+ 个 `Robot*Condition/Action` 与 `BattleSession:2190` 调用。这是进程级全局反查表 + 跨战斗共享运行态，正命中 req3 禁止项与「禁止自造全局结构」红线。python 正则因多行 / 容器初始化漏报，反射更准。
- 可写 pojo 候选：`BattleInfo`（无参构造 + 19 setter）、`BattleUserInfo`（无参构造 + 30 setter）；`BattleSeed` 无 setter 故只保留其身份差异断言。
- 目标测试文件纯 CRLF（757/757）；`Modifier` / `BattleInfo` / `BattleState` / `BattleUserInfo` / `BattleSeed` / `DamageCalculator` 均已 import，零新增类型 import。

## Decisions

### D1 · 检查集用四清单而非全库扫描

req3 约束对象是「四层实现类」，四清单即其权威定义；P1-4 的 `everyContractImplementorIsRegistered` 已保证实现契约的 public 类都在清单。用全库扫描会把 `ApplicationContextProvider` 等进程级框架类纳入，需额外豁免且语义失焦。

### D2 · 断言一：四层实现类零跨战斗共享运行态

新增 `fourLayerClassesHoldNoCrossBattleState()`：遍历四清单全部 `getDeclaredFields()`，静态字段满足以下任一即失败——(a) 非 `final`；(b) `final` 但类型是可变容器（`Collection` / `Map` 的子类型、`java.util.concurrent.atomic.*`、`Cache` / `Registry` 命名）。`static final` 的常量与 `Logger` 不受影响。

两类登记分开，语义不混淆，均为 `Map<Class<?>, Set<String>>`（与既有 `D1_ALLOWED_METHODS` / `VALUE_OBJECT_PRIMITIVES` 同风格）：

- `ALLOWED_STATIC_STATE`：**合法豁免**，唯一项 `DamageCalculator.LEGACY_DAMAGE_API_WARNED`（进程级无状态用途）。
- `KNOWN_CROSS_BATTLE_STATE_GAPS`：**已知违规**，唯一项 `RobotSkillMemory.MEM`（待后续 change 修复后移除），Javadoc 明写「SHALL NOT 新增登记项」。

两者都由 `assertStaticStateRegistrationsAreDeclared` 校验登记项在目标类确有声明，防止登记腐化；断言对两类登记项跳过，其余静态可变字段一律失败。登记不等于合规，见 D7。

### D3 · 断言二：四层实现类零静态全局反查入口

新增 `fourLayerClassesExposeNoGlobalLookup()`：遍历 `public static` 方法，按名字关键词（getInstance / getByBattle / forBattle / ofBattle / findBy / getCurrent / global / lookup / resolveBattle / getBattle）或返回战斗状态容器判定。**不**把「返回自身类型的静态工厂」判为反查（实测 `AIConfig.createDefault()` 等 76 个纯函数/工厂均合法），避免误报。

### D4 · 断言三：运行时真实写入隔离

改造 `twoBattlesHaveIsolatedPojoState()`：保留两个 `BattleSeed` 的 battleId / battleType 身份差异；新增两组可写实例——`BattleInfo` 写入不同 battleId / status，`BattleUserInfo` 写入不同 userId / kills——逐项断言另一实例不受影响。只加断言，不删原有断言。

### D5 · 负向验证

临时清空 `ALLOWED_STATIC_STATE` 后跑定向，断言 SHALL 精确报出 `DamageCalculator.LEGACY_DAMAGE_API_WARNED`；恢复后重跑全绿。证明新增断言不是「空扫描假通过」。

### D6 · 行尾与编码

目标文件纯 CRLF，插入内容按 CRLF 构造；新建 change artifacts 纯 LF / UTF-8 无 BOM。改完 `git diff --check` 与 `spotless:check` 兜底。

### D7 · 已知违规的处置：另开 change，不静默放过

`RobotSkillMemory.MEM` 是真实违规，按 `.codebuddy/rules/移植文档沉淀规则.md` 规则 5「发现既往 change 记为完成但实际有缺口的，SHALL 另开 change 登记，不静默放过」：

- 本轮以 `KNOWN_CROSS_BATTLE_STATE_GAPS` 显式登记，让新断言在当前基线可闭环；登记不代表合规，Javadoc 与 tasks 均注明待修。
- 另建活动 change `remove-robot-skill-memory-global-map`，把「按 battle 注入实例状态、移除全局 Map」的修复方案定稿，change 保持活动、后续批次实施。
- 本轮**不改生产代码**（用户本轮约定为纯测试改动、一次闭环）。

### Architecture Principles Compliance

| 原则 | 结论 |
|---|---|
| SRP | 三条断言职责分离（静态状态 / 反查入口 / 运行时隔离），不改生产代码 |
| OCP | 豁免 Map 对新增静态字段开放登记，不改断言逻辑 |
| LSP / ISP / DIP | 不触及契约接口与实现类层次，无影响 |
| A1-A9（项目级） | 不引入全局反查表、不自造全局结构、不改线程模型、不放宽既有断言、不引入新依赖 |
| 门禁 | 与 P1-4 的扫描断言、P0-1 的空标记断言并存，互不覆盖 |

## Risks / Trade-offs

- 关键词匹配无法覆盖所有「伪装的」全局反查形态，但零存量 + 显式登记已把常见形态钉死；后续如需更强可引入字节码扫描（本轮不引入依赖）。
- `ALLOWED_STATIC_STATE` 与 `KNOWN_CROSS_BATTLE_STATE_GAPS` 是仅有的两类人工登记，均在 design 与 tasks 显式登记；后者是已知违规，修复后 SHALL 从登记与主 spec 口径中移除。
- 反射比源码正则更准（本次多抓到 1 个真违规），后续同类门禁 SHALL 优先用反射 / 编译期信息而非文本匹配。

## Non-Goals

不改 req1/req2 断言、不做全库扫描、不查方法体 / 局部变量、不动生产代码（含不修 `RobotSkillMemory.MEM`，另开 change）、不改既有主 spec requirement 文本、不做 P1-5 / P2-6 等其它候选。
