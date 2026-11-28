# Design：DI 契约覆盖率门禁手写 `new` 构造点盲区评估

## 定位

本 change 只做评估：量化 `check_di_contract_coverage.py` 的构造点识别盲区，
判定「直接把装配类里的 `new Xxx()` 纳入构造点」是否可行，并给出分批治理路径。
SHALL NOT 在本 change 内改脚本、补契约或扩 allowlist。

## 实证结论（2026-11-27，只读全库扫描）

扫描口径：8 个模块 `src/main/java` 下文件名含
`Bootstrap / Configuration / GraphEntry / Factory / Module / Assembler / Wiring`
的装配类，剔除注释后提取 `new ([A-Z]\w+)\s*\(` 类型；与脚本
`collect_points(Path('.'))` 的构造点集合对比；按「是否 POINT × 是否声明作用域
契约」分四象限（已排除无源码的外部类、纯接口、装配类自身）。

| 指标 | 实测 |
|---|---|
| 装配类文件 | **69** |
| `new Xxx(` 去重类型 | **335** |
| 当前 DI 构造点（POINT） | **89** |
| A `NOT_A_POINT` 且未声明契约 | **187** |
| B `NOT_A_POINT` 但已声明契约 | **52** |
| C `POINT` 但未声明契约 | **32**（全部命中 `di_contract_allowlist.txt`） |
| D `POINT` 且已声明契约（compliant） | **11** |

A 类按模块分布：`scene-server` 70、`central-server` 48、`robot-client` 23、
`common` 17、`gate-server` 9、`login-server` 8、`balance-server` 7、
`all-in-one` 5。

门禁现状（`check_all.py` 第 4 步，本轮 push 后实测）：
`di-contract: points=89 compliant=21 exempt=11 allowlisted=57 changed=5 violations=0 stale=0`
（`allowlisted=57` 是清单条目总数，非「被放行的点数」；C 类 32 个都在清单内）。

### 构造点识别的边界

- `collect_points`（`check_di_contract_coverage.py:96-137`）只遍历 4 类锚点：
  `PROVIDES_RE`、`BINDS_INSTANCE_RE`、`*Seed` 文件的 `SEED_FIELD_RE`、
  `INJECT_CTOR_RE`。`CentralRuntimeBootstrap.java` 等手写装配里的
  `new BattleManager()` / `new SceneServerRegistry()` 等**不产生任何锚点**。
- `classify`（`:159-190`）把无契约、非接口、非装配类的 POINT 判为
  `violating`；`:247-257` 中 violating 点若在 `changed`（相对 `origin/main` 有变更）
  或不在 allowlist 就报 `VIOLATION`；`:259-267` 对已合规/不再违规的清单项报 `STALE`。
  `禁止手写进程级单例.md` §6 明确 SHALL NOT 通过新增 allowlist 条目放行新增违规构造点。

### 两个必须先修的口径缺陷

1. **`scope` 判定用路径子串**：`:119-120` 的 `battle = "/battle/" in "/" + rel`
   → `scope = "battle" if battle else "process"`。实测数十个路径含 `/battle/`
   的 NOT_POINT 类型，其中既有 `scene-server/.../battle/`（真战斗内），
   也有 `central-server/.../battle/`（`BattleReconciliationService` /
   `BattleSettlementService` / `BattleAchievementFacade` 等业务域包，语义上是
   **进程级**）。若把这些 `new` 直接纳入构造点，会被要求实现 `InBattle*`
   契约，产生系统性误判。
2. **335 个 `new` 里混入大量非 DI 对象**：handler（`*Handler`）、
   Runnable 定时任务（`UpdateMatchMgrTask` / `BattleCleanupTask`）、
   POJO / 配置值对象（`BattleRewardProperties` / `MatchAiFillWaitConfig`）、
   JDK / 第三方（`JdbcTemplate` / `CaffeineStatusCache`）、网络服务器
   （`CentralNettyServer`）。按规则「装配类 / 第三方 / JDK / 集合 / protobuf
   生成类 / 纯接口按脚本豁免」，这些本不该纳入「DI 图构造对象」判据。

## 评估结论

**不能直接「把所有手写 `new` 纳入构造点」**：粗算会一次性新增 187 个
`violating` 点；规则禁止新增 allowlist 条目，且其中相当一部分按职责本不该
纳入，强推会产生大面积误报与无业务价值的巨量 diff。可行路径是「先定判据、
再修 scope、后按模块分批」：

1. **判据先行**：在脚本里显式定义「哪些 `new` 算 DI 构造点」——
   只纳入进程级 / TCP 会话级 / 战斗内的 service / dao / registry / manager，
   排除 handler、Runnable task、POJO、配置值对象、第三方 / JDK、集合、
   protobuf 生成类、纯接口、装配类自身。判据 SHALL 可枚举、可回归。
2. **修 `scope` 判定**：SHALL NOT 用 `/battle/` 子串；改用模块 + 包路径
   （例如 `scene-server/.../battle/` 才判战斗级，`central-server/.../battle/`
   判进程级），或由显式 `@BattleScope` / 契约族反推作用域。
3. **按模块分批补契约**：先 `central-server`（48 个 A 类，进程级为主），
   再 `scene-server`（70 个，需区分战斗内 vs 进程级），最后其余 6 个模块。
   每批：全库实测范围 → 逐类定契约（controller/service/dao/pojo）→
   改源码 → 跑 `check_all.py` 第 4 步 → 单独本地 commit（不 push）→
   allowlist STALE 销项。
4. **门禁自身回归**：补 `check_di_contract_coverage.py` 的单元测试
   （迷你仓库 fixture），覆盖「手写 new 被捕获」「scope 不误判」「STALE 销项」
   三个场景；SHALL NOT 放宽既有判据或绕过增量 ratchet。

## 【待确认】

- 187 个 A 类里「按职责应声明契约」与「应豁免」的最终划分需逐类人工判定，
  本轮只给出粗筛与判据方向，**SHALL NOT 写成已定清单**。
- 契约族归属（`ProcessController/Service/Dao/Pojo` 等）逐类的取值需按
  `BattleSession拆分开发规则.md` §4.2 与各类职责判定，无法自动推断。
- 真机行为与运行时装配等价性无法由静态扫描实证，留待实施阶段的
  `*LayerContractTest` 与全量回归验证。

## 文档沉淀声明

本 change 为纯工程化评估（门禁判据与覆盖率），不产生 C++ 语义结论；
按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节不适用按 server token
回写知识库，SHALL 在归档说明里注明「无 C++ 语义变更」。

## 2026-11-28 实施态订正（用户裁定，只增不改）

用户裁定「实施 DI 契约门禁治理 + 一次问完一路做完」，本 change 由评估态
转为实施态：移除 `.openspec.yaml` 的 `skip_specs: true`，补
`specs/di-contract-coverage/spec.md` delta（S8~S10），执行第 2 章 2.1~2.8。

- 上文「定位」与【待确认】里「SHALL NOT 在本 change 内改脚本 / 补契约 /
  扩 allowlist」是**评估阶段的约束**，仅适用第 0-1 章；实施阶段允许改门禁脚本、
  补契约声明、allowlist STALE 销项，但 SHALL NOT 新增 allowlist 放行条目。
- **scope 口径**：既有 Dagger 锚点按锚点文件所在路径反推（仅 `scene-server`
  模块的 `sceneserver/battle/` 业务包判战斗内）；手写 new 按被构造类型的
  业务包反推（`central-server/.../battle/` 判进程级）。两者各自有依据，
  且保持既有 compliant 不被破坏（实测改用类型路径重判会破坏 4 个 compliant）。
- **判据落地实测**：`points=153 compliant=40 exempt=11 violating=102`，
  其中 57 个存量在 allowlist、45 个新增 `MISSING` 必须补契约而非加 allowlist。
  102 个 violating 分 3 个子批（central / scene / 其余 6 模块）逐类定契约并补齐，
  每批单独验证与单独本地 commit（不 push），最后 allowlist STALE 销项清零。
- 契约层取值按职责：`*Handler` → Controller、`*Repository` / `*Registry` /
  `*ConfigManager` / `*CfgManager` → Dao、其余 `*Service` / `*Manager` /
  `*Facade` → Service；族按 scope 取 `InBattle*` 或 `Process*`。

## 实施结果（2026-11-28，只增不改）

第 2 章 2.1~2.8 已全部完成，逐项结果、真红与验证证据见 `tasks.md`
「实施验证证据」。口径落地时有三点修正，SHALL 显式留档：

- **两项可枚举豁免**：6 个 `*GlobalActorRuntime` 继承
  `ProcessGlobalActorRuntime` 已带 process 契约，重复声明会违反「恰好一个」，
  故新增 `inherited-layer-contract` 豁免；`BattleSession` 按
  `BattleSession拆分开发规则.md` 职责白名单属线程边界 / 系统装配 / facade，
  补任一 `InBattle*` 契约都会破坏既有 `BattleLayerContractTest` 分层断言，
  故新增 `battle-state-facade` 豁免并恢复源码。两者都有 `--self-test` CASE
  覆盖，SHALL NOT 视为临时放行。
- **可选依赖反射兜底**：`scene-server` 刻意从 common 排除 Caffeine / SQLite，
  `ProcessLayerContractTest` 反射 common 包里 `CaffeineCacheService` 字段时
  抛 `NoClassDefFoundError`；已为 `dependenciesAreOneWay` 加 `LinkageError`
  兜底，SHALL NOT 放宽依赖单向判据本身。
- **语义锁同步**：`DiContractCoverageContractTest` S2 的 `entries >= 50` 断言
  与「allowlist 销项清零」冲突，订正为 `entries <= 57`（只缩不增），
  使「SHALL NOT 新增 allowlist 放行条目」仍被守住。
