# Proposal

## Why

1. `enforce-cross-thread-dispatch-only` 的 proposal 已明确要求批 2「由编译期 Dagger 图注入实际依赖
   （窄接口 / 子域服务），**SHALL NOT 注入或传递 `BattleSession` 根对象**」，但批 2（`9faf3e31`）
   落地时把 session 从 `runXxx(BattleSession session, ...)` 的方法参数上提为 `@BattleScope` 服务的
   构造器字段，原有 `session.getXxx()` 转发一字未改。`BattleGoodsService.java:18` 即由此而来：
   12 处使用全是「取子服务再调」或「单行委托壳」，没有任何根域独有语义。
2. 根因是**装配双轨**：`BattleSessionModule.provideBattleSession` 里 `new BattleAssembler(...)` +
   `attachServices` 手工装配 `BattleGoodsRuleService`（`BattleAssembler.java:266`）、
   `BattleNotifyService`（:279）、`BattleCapabilityBundle`（:236）、`notifyGateway`（:306），
   它们没有 `@Inject` 构造器也没有 `@Provides`，不在编译期图里；图内子域 service 唯一可达的
   battle 级注入点就是根对象。同子域的 `BattleGoodsMessageService.java:32` 反而是正常 DI
   （注入 `BattleGoodsService` + `BattleCombatAppService`），同一链路上层用 DI、下层退回根对象转发。
3. 现有 13 步 CI 门禁没有任何一步管「子域是否反向依赖根域」：J5 只管 pojo/dao 经窄接口引用
   上层实现类，J6/J7 只管实体引用与 setter 写入，靠 review 口头约定挡不住
   `shrink-battle-session-facade` B2 留下的 accessor 转发中间态回潮。
4. 全库实测：`src/main/java` 中 16 个类在类体字段持有 `BattleSession`，全部声明
   `InBattleService`（`InBattleDao` 零命中）——8 个 app/message/协调 service 与
   8 个 `battle/world` 早构造句柄（6 个 `*Impl` + 2 个 `*Handle`）。前者 97 处根对象方法调用，
   后者 150 处；后者类注释直写「早构造、只依赖战斗根对象；运行期把能力方法委托回根对象」，
   `BattleAssembler` 的 `attachServices` 被调两次（:247 中段、:317 末尾）实现延迟解析，
   `BattleCapabilityBundle` 又实现 16 个窄接口并委托回这批句柄，构成 `bundle ↔ 句柄 ↔ session`
   的双向委托。因此解耦 SHALL 采用后置 bind 收敛装配时序，而非机械替换字段类型。

## What Changes

- 在 `scripts/ci/check_layer_hygiene.py`（`check_all.py` 第 11 步）新增 **J9** 判据：
  声明 `InBattle*` 四层契约（含继承链）的类 SHALL NOT 以字段持有 `BattleSession`；
  判据只按契约族判定，SHALL NOT 按包路径开可扩充豁免口。
- 新增只减不增临时基线 `scripts/ci/layer_hygiene_j9_allowlist.txt`：16 条存量以 `fields=N`
  登记，已消除 J9 的条目报 `STALE` 强制销项，未登记的新违规 / 字段数回升 / 与硬判据叠加
  一律 `VIOLATION` 阻断；`--self-test` 增加 J9 具名真红，`LayerHygieneContractTest` 增 S7 源码锁。
- 同步五处执行点：`openspec/config.yaml` 的 context / design rules、
  `.codebuddy/workflows/change-review.js` 的 architecture-principles 维度、
  四个只读评审 / 实施 agent 检查表、`openspec/architecture-principles.md` 检查项 19、
  `.codebuddy/rules/BattleSession拆分开发规则.md` 4.1.2 与 `check_all.py` 第 11 步注释。
- **批 2 及以后（本 change 后续子批，本轮不实施）**：按后置 bind 解掉 8 个
  `battle/world` 早构造句柄对根对象的反向构造依赖，把所需承载者纳入 `@BattleScope @Provides`，
  再把 8 个 service 逐个改成注入子域服务 / 只读窄接口，逐批销减 J9 基线至 0，
  最后同步主 spec 并归档。
- **BREAKING**：本轮（批 1）零 Java 生产源码改动、零运行时行为变更，只新增门禁、基线、
  语义锁与文档；后续批次的结构变更随常规停服更新生效，patch 发布前按
  `JVM热更友好编码规范.md` 3.2 审查。

## Capabilities

### New Capabilities

（无）

### Modified Capabilities

- `layer-hygiene`: 增加 J9「子域不得持有战斗根对象」判据、只减不增基线销项与真红自测；
  与 J5（隐性反向依赖）、J6/J7（实体引用 / 写入入口）、J8（Utils 职责边界）互补，
  判据互不替代。

## Impact

- **代码（本轮批 1）**：改 1 个 CI Python 脚本、新增 1 个基线文件、改 1 个语义锁测试；
  Java 生产源码零改动。改动文档与配置：规则文档 4.1.2、`check_all.py` 注释、
  `openspec/config.yaml`、`change-review.js`、4 个 agent 检查表、架构原则检查项 19。
- **门禁**：`check_all.py` 仍为 13 步，第 11 步由 J1~J8 扩为 J1~J9；`--self-test` 由
  十四组三十七断言扩为十五组四十五断言。
- **架构原则**：A1（职责边界 / 依赖单向）、A10（热更友好形态）口径不变；本轮不新增
  Java 类型，不触碰线程归属与跨线程投递门禁。
- **C++ 语义**：**无 C++ 语义变更**。本轮是架构卫生门禁与工程化约束，不改任何移植结论。
  按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节，不适用「回写对应服务器知识库」，
  SHALL NOT 派 `doc-syncer`；归档说明中注明。
