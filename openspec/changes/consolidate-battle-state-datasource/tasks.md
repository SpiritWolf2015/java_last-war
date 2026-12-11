# Tasks

## 0. 公共约束（适用于本文件所有创建 / 编辑 Java 源文件的任务）

- 环境与验证前缀：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。
- A10：每个 `.java` 恰好一个顶层类型，无 lambda / 方法引用 / 匿名类 / 嵌套类型 / 任何 switch 语法；每个任务在正文声明该文件的单一顶层类型，验证含 `python scripts/ci/check_hotswap_shape.py --all`。
- 线程归属：新增运行态类 scope=`battle`、owner=`BattleActorRuntime` 单虚拟线程；容器一律普通 `HashMap`，SHALL NOT 加锁 / volatile / 原子类 / 并发容器；验证含 `python scripts/ci/check_thread_ownership_no_lock.py --self-test` 与 `python scripts/ci/check_all.py` 第 3 步。
- 规模：单类 ≤2000 有效行、单方法 ≤200 有效行（只剔除注释与空行），新类均为短小门面 / 表 / 视图 / 判据，SHALL NOT 把新违规加入 `java_size_allowlist.txt`；验证含 `python scripts/ci/check_java_size.py --all`。
- 层次：新增 dao 类 SHALL `implements InBattleDao` 且只声明这一个契约；视图与身份接口不带四层契约；满足 J1~J5 与新增 J6/J7；验证含 `python scripts/ci/check_layer_hygiene.py --all --self-test`。
- 每个测试类 / 方法名或紧邻短注释 SHALL 携带其对应场景引用（见 §5 追溯表），使 requirement → scenario → test 可追溯。

## 1. 批 1 · 骨架与门禁（零存量调用点改动）

- [x] 1.1 新增 `scene-server/.../battle/layer/InBattleEntity.java`：单一顶层类型 `InBattleEntity`，只声明 `long getId()`，类级中文 Javadoc 明确「角色接口，非四层契约」；验证：`mvn -pl scene-server -Dtest=InBattleEntityContractTest test` + `check_hotswap_shape.py --all` + `check_java_size.py --all`。
  - 落点 `battle/layer/`；规模：接口仅 1 方法，远低于阈值；不持有运行态，无线程归属约束。
- [x] 1.2 新增 `scene-server/.../battle/world/BattleDataSource.java`（单一顶层类型 `BattleDataSource`，`implements InBattleDao`）与 `UnitTable.java`（单一顶层类型 `UnitTable`，`implements InBattleDao`）：门面只做路由、`find` / `allOf` 只读视图、`register` / `unregister` / `clear`；表以普通 `HashMap<Long, GameUnit>` 存引用并提供首批具名 `updateXxx(long id, ...)`；两处 `@BattleScope` 由 `BattleContextModule` 提供；验证：`mvn -pl scene-server -Dtest=BattleDataSourceTest,UnitTableTest test` + `check_hotswap_shape.py --all` + `check_java_size.py --all` + `check_thread_ownership_no_lock.py --self-test`。
  - 落点 `battle/world/`（dao 行状态仓储）；scope=`battle`、owner=`BattleActorRuntime`；撞号拒绝与整表清空语义对应 `battle-state-datasource` R2；`allOf` 返回只读 Collection，SHALL NOT 返回可写容器。
- [x] 1.3 新增首批只读视图 `scene-server/.../battle/world/UnitVitalsView.java`（单一顶层类型 `UnitVitalsView`）：只暴露内聚字段 getter、无 setter、接口方法数 ≤15；门面 `find` 返回该视图类型；验证：`mvn -pl scene-server -Dtest=UnitVitalsViewTest test` + `check_hotswap_shape.py --all` + `check_layer_hygiene.py --all`。
  - 落点 `battle/world/`（能力域窄接口）；不持有运行态。
- [x] 1.4 扩 `scripts/ci/check_layer_hygiene.py` 增 J6（实体类字段类型 ∈ 声明 `InBattleEntity` 的类型集合）与 J7（controller / service 层源码出现由实体字段名推导的 `.setXxx(` 调用），两者纯全量硬门禁、无基线；`--self-test` 各补一组真红；验证：`python scripts/ci/check_layer_hygiene.py --all --self-test` 与 `mvn -pl common -Dtest=LayerHygieneContractTest test`。
  - 真红验证：临时从脚本删掉 J6 的字段类型匹配（或 J7 的 setter 调用匹配），`--self-test` 对应断言 SHALL FAIL；逐字恢复后 GREEN；另在 `src/main` 注入一处 J6 / J7 违规，门禁 SHALL 以非零码失败，删除后 GREEN。
- [x] 1.5 扩 `scripts/ci/check_di_contract_coverage.py` 的 `BUSINESS_SUFFIXES` 补 `Table`，`--self-test` 增加表类构造点 CASE；验证：`python scripts/ci/check_di_contract_coverage.py --self-test` 与 `mvn -pl common -Dtest=DiContractCoverageContractTest test`。
  - 真红验证：临时去掉 `Table` 后缀，`--self-test` 的 S11 用例 SHALL FAIL；恢复后 GREEN。
- [x] 1.6 同步执行点：`openspec/config.yaml` 的 context / design / tasks rules、`.codebuddy/workflows/change-review.js` 的 architecture-principles 维度、`.codebuddy/agents/{architecture-reviewer,rule-compliance-reviewer,java-implementer,hotswap-reviewer}.md` 检查表、`.codebuddy/rules/BattleSession拆分开发规则.md` 4.1 dao 行与 4.1.2 判据表、`openspec/architecture-principles.md` 检查项 19；验证：`python scripts/ci/check_all.py` 与 `openspec validate --changes`。
  - 不涉及 `docs/` 下 `.md`，不触发 docs-information-architecture 契约。
- [x] 1.7 补 `scene-server/src/test/.../layer/LayerHygieneJ6J7Test.java` 与 `InBattleEntityContractTest.java`：语义锁断言 J6/J7 接线、身份接口零手写方法、视图非拷贝；验证：`mvn -pl scene-server -Dtest=LayerHygieneJ6J7Test,InBattleEntityContractTest,BattleDataSourceTest,UnitTableTest,UnitVitalsViewTest,BattleLayerContractTest test`，并记录 §6 证据。

## 2. 批 2 · 变更入口收口与身份契约接入

> 范围调整（用户 2026-12-10 决策）：采用「J7 精确化 + 能力域提供者注入」，一次性改完实体实例写再接入身份契约，
> 不做 15 个类的构造参数改造（实测会牵动 139 处构造点）。

- [x] 2.1 精确化 J7 判据：排除 `*Utils` 静态工具调用、非实体类型接收者与继承子类自有字段，setter 名只由身份契约直接声明者的字段名推导；J6 收窄到 spec 定义的「声明身份契约的类」；同步修订 `layer-hygiene` delta spec、`--self-test`（30 断言）与 `LayerHygieneJ6J7Test`；验证：`python scripts/ci/check_layer_hygiene.py --all --self-test` + `mvn -pl scene-server -Dtest=LayerHygieneJ6J7Test test`。
  - 真红：临时删 J6/J7 判据 → 自测 FAIL；注入 `unit.setCurrentHealth(1)` 到 service 层 → 全量门禁报 J7 并以非零码失败；恢复后 GREEN。
- [x] 2.2 落 65 个具名更新入口：`UnitTable` 65 个 `updateXxx(long id, ...)` 与 `GameUnitUtils` 65 个 `updateXxx(GameUnit, ...)`（表未命中时回退直接写，保证实体尚未接入数据源时行为不变）；`UnitTable` 由 `BattleContextModule` 提供、经 `BattleAssembler` 绑定到 `BattleCapabilityBundle`，`UnitCapabilityProvider#getUnitTable` 与 `GameUnitUtils#getUnitTable` 提供取用途径；验证：`mvn -pl scene-server -am compile -DskipTests` + `check_hotswap_shape.py --all` + `check_java_size.py --all`。
  - 规模：每个 update 方法 ≤10 有效行；scope=`battle`、owner=`BattleActorRuntime`；普通 `HashMap`，无锁 / 原子类 / 并发容器。
- [x] 2.3 一次性把 131 处实体实例写（8 个 service 契约文件）改为 `GameUnitUtils.updateXxx(...)`；随后 `InBattleEntity` 主键访问器改为 `getObjectId()`、`GameUnit` 接入身份契约、`currentTarget` 对象字段改为 `long currentTargetObjGuid`（J6 反例销项），同步 `GameUnitTest` / `BattleLayerContractTest` / `BattleContextViewContractTest` 结构锁；验证：`mvn -pl scene-server test`（1353 用例）+ `python scripts/ci/check_all.py`，证据见 §6。

## 3. 批 3 · 数据所有权收口（用户 2026-12-10 决策：数据所有权先行）

> 实测 125 处查询入口 / 63 文件（getUnit 79、getAllUnits 31、getUnitsMap 15），其中 65 处赋值需要 `GameUnit`
> 完整能力、15 处传给需要 `Map<Long, GameUnit>` 的方法；门面只读视图 `UnitVitalsView` 只有 12 个 getter，
> 直接视图化会破坏调用点。用户选择「数据所有权先行」，调用点改用能力域视图另开后续 change。

- [x] 3.1 `UnitTable` 补 dao 级只读 / 遍历方法（`getUnit` / `allUnits` / `unitCount` / `snapshotIds` / `asMap`）；新增 `PlayerBindingTable`（`InBattleDao`，普通 `HashMap`，具名 `bind` / `unbind` / `find` / `allOf` / `clear`），由 `BattleContextModule` 按 `@BattleScope` 提供；新增 `PlayerBindingTableTest`；验证：`mvn -pl scene-server -Dtest=UnitTableTest,PlayerBindingTableTest test` + `check_hotswap_shape.py --all` + `check_java_size.py --all` + `check_layer_hygiene.py --all`。
- [x] 3.2 `UnitRegistry` 删除自有 `units` Map、构造注入 `UnitTable` 并全面委托，使 `UnitTable` 成为本场唯一持有单位实体引用的存储；`getUnitsMap()` 改为 `UnitTable.asMap()` 的只读 Map 视图，消除可写容器泄漏；125 处查询调用点保持 `GameUnit` 类型、行为不变；同步 `BattleContextModule` / `BattleAssembler` / `RemoveUserFromSightCallTest` 4 处构造点；验证：`mvn -pl scene-server test`（1358 用例）+ `check_layer_hygiene.py --all` + `check_hotswap_shape.py --all`。
  - 真红：`PlayerBindingTableTest#allOfIsReadOnly` 与 `BattleDataSourceTest#allOfReturnsReadOnlyView_R1S1` 断言只读视图不可写（真红：改回可写容器 SHALL FAIL）。
- [x] 3.3 同步 `src/test` 构造点（`RemoveUserFromSightCallTest` 两处 `new UnitRegistry(...)` 补 `new UnitTable()`）；验证：`mvn -pl scene-server test`（1358 用例，覆盖构造点同步后的测试结构锁），证据见 §6。
- [x] 3.4 补 `BattleIsolationContractTest`：两场战斗同主键实体互不干扰、无静态全局表 / 按战斗标识反查入口（`battle-state-datasource` R4、`battle-layer-isolation-gate`）；验证：`mvn -pl scene-server -Dtest=BattleIsolationContractTest test`，证据见 §6。

## 4. 批 4 · 收口与全量验证

- [x] 4.1 把 `PlayerRegistry` / `BattlePlayerRuntimeService` 状态迁入 `PlayerBindingTable` 与门面表（`getUnitsMap()` 可写视图泄漏已在批 3 消除）（触及文件保持单一顶层类型、A10 合规、落点 `battle/world/`）；验证：批 4 定向集 `mvn -pl scene-server -Dtest=BattleDataSourceThreadContractTest,BattleLifecycleCoordinatorTest,BattleDataSourceTest,BattleIsolationContractTest,PlayerBindingTableTest,BattlePlayerRuntimeServiceTest,BattlePlayerMembershipServiceTest,RemoveUserFromSightCallTest,BattleOpeningEconomySyncTest test`（29 用例）+ `python scripts/ci/check_all.py`。
- [x] 4.2 门面 `clear()` 接入 `BattleLifecycleCoordinator` 既有清理点，不改 tick 时序；验证：`mvn -pl scene-server -Dtest=BattleLifecycleCoordinatorTest,BattleDataSourceTest test`。
  - 真红验证：临时跳过 `clear()` 调用，整表清空测试 SHALL FAIL；恢复后 GREEN。
- [x] 4.3 补 `BattleDataSourceThreadContractTest`：跨线程命令只带主键、数据源零额外同步原语（scope=`battle`、owner=`BattleActorRuntime`）；验证：`mvn -pl scene-server -Dtest=BattleDataSourceThreadContractTest test` + `python scripts/ci/check_thread_ownership_no_lock.py --self-test` + `check_all.py` 第 3 步。
- [x] 4.4 全量回归与门禁复核（ broader integration ）：`python scripts/ci/check_all.py`、`mvn test`（与定向测试同一 commit），勾选时按 §6 记录命令、exit code、用例数与被测 commit hash；SHALL NOT 把不可测区域写成已覆盖。

## 5. 场景 → 测试追溯表

下表把 5 份 delta 的 32 个 `#### Scenario` 全部映射到具名测试；测试类名或方法名 / 紧邻短注释 SHALL 携带对应引用。

| Spec / Requirement | Scenario | 测试（名称含引用） |
|---|---|---|
| battle-state-datasource R1 | 可写容器视图不再外泄 | `BattleDataSourceTest#allOfReturnsReadOnlyView_R1S1` |
| battle-state-datasource R1 | 更新即时生效且无需写回 | `BattleDataSourceWriteContractTest#updateVisibleWithoutSave_R1S2` |
| battle-state-datasource R2 | 主键撞号被拒绝 | `UnitTableTest#duplicateIdRejected_R2S1` |
| battle-state-datasource R2 | 长期未访问实体仍存活 | `UnitTableTest#noEvictionDuringBattle_R2S2` |
| battle-state-datasource R2 | 战斗结束整表清空 | `BattleLifecycleCoordinatorTest#clearOnBattleEnd_R2S3` |
| battle-state-datasource R3 | 具名更新后读取一致 | `BattleDataSourceWriteContractTest#namedUpdateScopedToId_R3S1` |
| battle-state-datasource R3 | 业务侧直接写实体被阻断 | `LayerHygieneJ6J7Test#j7BlocksServiceSetter_R3S2` |
| battle-state-datasource R4 | 两场战斗同主键互不干扰 | `BattleIsolationContractTest#sameIdInTwoBattles_R4S1` |
| battle-state-datasource R4 | 无跨战斗反查入口 | `BattleIsolationContractTest#noCrossBattleLookup_R4S2` |
| battle-state-datasource R5 | 跨线程命令只带主键 | `BattleDataSourceThreadContractTest#commandCarriesIdOnly_R5S1` |
| battle-state-datasource R5 | 无额外同步原语 | `BattleDataSourceThreadContractTest#noSyncPrimitives_R5S2` |
| battle-entity-view-contract R1 | 实体以 Lombok 访问器满足身份契约 | `InBattleEntityContractTest#lombokIdAccessor_R1S1` |
| battle-entity-view-contract R1 | 值载体被排除 | `InBattleEntityContractTest#valueTypesExcluded_R1S2` |
| battle-entity-view-contract R2 | 单一万能视图被阻断 | `UnitVitalsViewTest#noGodView_R2S1` |
| battle-entity-view-contract R2 | 视图无写入能力 | `UnitVitalsViewTest#viewHasNoSetter_R2S2` |
| battle-entity-view-contract R3 | 视图不是拷贝 | `BattleDataSourceWriteContractTest#viewIsSameInstance_R3S1` |
| battle-entity-view-contract R3 | 更新后旧视图立即可见 | `BattleDataSourceWriteContractTest#heldViewSeesUpdate_R3S2` |
| battle-entity-view-contract R4 | 实体对象引用字段被拦截 | `LayerHygieneJ6J7Test#j6BlocksEntityField_R4S1` |
| battle-entity-view-contract R4 | 改为主键后恢复合规 | `LayerHygieneJ6J7Test#j6GreenAfterIdField_R4S2` |
| battle-pojo-anemia MODIFIED | 调用方经 service 访问状态变更 | `GameUnitUtilsMigrationTest#callerUsesNamedUpdate_M1S1` |
| battle-pojo-anemia MODIFIED | 迁移前后计数与联动结果一致 | `GameUnitUtilsMigrationTest#behaviorUnchanged_M1S2` |
| battle-pojo-anemia MODIFIED | service 经访问器操作状态 | `GameUnitUtilsMigrationTest#daoUsesAccessors_M1S3` |
| layer-hygiene ADDED J6 | 实体对象引用字段被拦截 | `LayerHygieneJ6J7Test#j6ViolationFails_J6S1` |
| layer-hygiene ADDED J6 | 改为主键后恢复绿灯 | `LayerHygieneJ6J7Test#j6GreenAfterFix_J6S2` |
| layer-hygiene ADDED J7 | 业务侧直接写实体被拦截 | `LayerHygieneJ6J7Test#j7ViolationFails_J7S1` |
| layer-hygiene ADDED J7 | 改用具名更新入口后恢复绿灯 | `LayerHygieneJ6J7Test#j7GreenAfterFix_J7S2` |
| layer-hygiene ADDED 接线 | 真红锁定 J6 与 J7 | `LayerHygieneJ6J7Test#selfTestLocksJ6J7_G1S1` |
| layer-hygiene ADDED 接线 | 无基线豁免 | `LayerHygieneJ6J7Test#noAllowlistForJ6J7_G1S2` |
| di-contract-coverage S8 | 手写 new 构造点 SHALL 被捕获且作用域不误判 | `--self-test` 的 `NEW_CAPTURED` / `SCOPE_NOT_MISJUDGED`（`DiContractCoverageContractTest#scenarioS2_gateKeepsFullJudgement` 锁接线） |
| di-contract-coverage S9 | 非 DI 对象 SHALL NOT 被纳入构造点 | `--self-test` 的 `NON_DI_EXCLUDED` |
| di-contract-coverage S10 | 门禁自身 SHALL 有可回归自测且 STALE 销项生效 | `--self-test` 的 `STALE_DETECTED` |
| di-contract-coverage S11 | 表类构造点 SHALL 被捕获且作用域与契约匹配 | `--self-test` 的 `S11_TABLE_CAPTURED` / `S11_TABLE_MISSING` / `S11_TABLE_COMPLIANT` |

## 6. 验证证据记录（勾选验证任务时填写）

- 每个验证任务勾选时 SHALL 记录：完整命令、exit code、测试用例数、被测树的 commit hash；全量 `mvn test` SHALL 与定向测试基于同一 commit。
- 不可测区域 SHALL 保持未勾选并写明原因，SHALL NOT 声称全覆盖。
- 按 `Git操作边界规则.md` 只做本地 commit，不 push；每批单独本地 commit，change 保持活动直到 4 批全部完成。

### 批 1 证据（2026-12-10）

- 被测树：HEAD `3ec7c2a5`（规格变更）之后的本地工作树，未 push。
- `mvn -pl scene-server -am compile -DskipTests`：exit 0；`mvn spotless:apply`：exit 0。
- `mvn -pl scene-server "-Dtest=InBattleEntityContractTest,LayerHygieneJ6J7Test,BattleDataSourceTest,UnitTableTest,UnitVitalsViewTest,BattleLayerContractTest" test`：exit 0，`Tests run: 55, Failures: 0, Errors: 0, Skipped: 0`，BUILD SUCCESS。
- `mvn -pl common -Dtest=LayerHygieneContractTest test`：exit 0；`mvn -pl common -Dtest=DiContractCoverageContractTest test`：exit 0。
- `python scripts/ci/check_all.py`：exit 0，12 步 `ALL CHECKS PASSED`；第 11 步 self-test `cases=26 failed=0`、`scanned=1301 violations=0`；第 12 步 `cases=10 failed=0`、`violations=0 stale=0`；第 4 步 di-contract `cases=14 failed=0`、`violations=0 stale=0`。
- `python scripts/ci/check_layer_hygiene.py --all --self-test`：exit 0，`cases=26 failed=0`；`python scripts/ci/check_di_contract_coverage.py --self-test`：exit 0，`cases=14 failed=0`。
- 真红验证：临时删除 J6/J7 判据 → `--self-test` `cases=26 failed=2`（`J6_ENTITY_FIELD_TRUE_RED` / `J7_SERVICE_SETTER_TRUE_RED` FAIL）；临时去掉 `Table` 后缀 → `cases=14 failed=3`（`S11_*` FAIL）；逐字恢复后两者均 `failed=0`。
- `openspec validate --changes`：exit 0（1 passed, 0 failed）。
- 未测区域：批次 2~4 的存量调用点改造与全量 `mvn test` 未执行，相关验证任务保持未勾选。

### 批 2 证据（2026-12-10）

- 被测树：HEAD `fbbd33d0`（批 1）之后的本地工作树，未 push。
- 实测基线：J7 原按 setter 名命中 231 处 / 15 文件（其中 100 处为 `GameUnitUtils.setXxx` 静态工具误报）、64 个 setter 名；15 个类的构造点共 139 处。精确化后实体实例写 131 处 / 8 文件。
- `python scripts/ci/check_layer_hygiene.py --all --self-test`：exit 0，`cases=30 failed=0`；全量 `scanned=1301 violations=0`（身份契约已接入、J6/J7 生效）。
- 真红：临时注入 `unit.setCurrentHealth(1)` 到 `BattleUnitCombatService` → `VIOLATION ... rules: J7`、`violations=1`、exit 1；删除后 `violations=0`。临时删 J6/J7 判据与 `Table` 后缀的真红已在批 1 验证并持续有效。
- `mvn -pl scene-server test`：exit 0，`Tests run: 1353, Failures: 0, Errors: 0, Skipped: 0`，BUILD SUCCESS。
- `python scripts/ci/check_all.py`：exit 0，12 步 `ALL CHECKS PASSED`；第 3 步 `violations=0 stale=0`、第 4 步 `violations=0 stale=0`、第 5 步 `violations=0`、第 11 步 `violations=0`、第 12 步 `violations=0 stale=0`。
- `openspec validate --changes`：exit 0。
- 未测区域：批次 3 的查询入口收口、批次 4 的 `UnitRegistry` 收口与全仓库 `mvn test` 未执行；`GameUnitUtils` 的 standalone 回退直接写按 design 留后续批次收敛。

### 批 3 证据（2026-12-10）

- 被测树：HEAD `ec461b36`（批 2）之后的本地工作树，未 push。
- 实测基线：查询入口 125 处 / 63 文件；`new UnitRegistry(` 构造点 4 处（2 生产 + 2 测试）；`getUnitsMap()` 外部调用点无 `put` / `remove`，改只读 Map 视图安全。
- `mvn -pl scene-server "-Dtest=PlayerBindingTableTest,BattleIsolationContractTest,UnitTableTest,BattleDataSourceTest,InBattleEntityContractTest,LayerHygieneJ6J7Test" test`：exit 0，`Tests run: 18, Failures: 0, Errors: 0, Skipped: 0`。
- `mvn -pl scene-server test`：exit 0，`Tests run: 1358, Failures: 0, Errors: 0, Skipped: 0`，BUILD SUCCESS（数据所有权切换后行为不变）。
- `python scripts/ci/check_all.py`：exit 0，12 步 `ALL CHECKS PASSED`；`scanned=1302`、各门禁 `violations=0 stale=0`；第 4 步 `points=177 compliant=153`（`PlayerBindingTable` 已声明 `InBattleDao`）。
- `openspec validate --changes`：exit 0。
- 未测区域：调用点改能力域视图（另开后续 change）、批次 4 的 `PlayerRegistry` 状态迁入与全仓库 `mvn test` 未执行。

### 批 4 证据（2026-12-10）

- 被测树：HEAD `b3723604`（批 3）之后的本地工作树，定向与全量测试基于同一棵树，未 push。
- `PlayerBindingTable` 扩为承载玩家级 5 类状态（正查 / 反查 / OB / AI / 英雄运行时），`PlayerRegistry` 与 `BattlePlayerRuntimeService` 删除自有 Map 改为委托；同步 `BattleContextModule` / `BattleAssembler.forStandalone` / `BattleSessionModule` 与 10 处测试构造点。
- `BattleDataSource.clear()` 接入 `BattleLifecycleCoordinator#stopInBattleThread()` 既有清理点，同时清 `UnitTable` 与 `PlayerBindingTable`，tick 时序未改。
- 批 4 定向集：exit 0，`Tests run: 29, Failures: 0, Errors: 0, Skipped: 0`（含 `BattleDataSourceThreadContractTest` 2 用例）。
- `mvn test`（全仓库 8 模块）：exit 0，各模块 `159 / 1360 / 25 / 15 / 229 / 13 / 18 / 16`，合计 **1835 用例，0 失败**，BUILD SUCCESS。
- `python scripts/ci/check_all.py`：exit 0，12 步 `ALL CHECKS PASSED`；`scanned=1302`，第 3 步 `violations=0 stale=0`、第 4 步 `violations=0 stale=0`、第 5 步 `violations=0`、第 11 步 `violations=0`、第 12 步 `violations=0 stale=0`。
- `openspec validate --changes`：exit 0。
- 真红/结构锁演进：`BattleContextGraphAcyclicTest#playerLookupBindsToServiceOwnedRegistry` 断言由「无参叶子构造」改为「由 dao 层 `PlayerBindingTable` 注入且无反向依赖」（`assertNoReverseDependency` 保留），随装配结构演进同步。
- 未测区域：调用点改用能力域视图另开后续 change；本 change 4 批任务已全部勾选，主 spec 同步与归档按流程单独执行。
