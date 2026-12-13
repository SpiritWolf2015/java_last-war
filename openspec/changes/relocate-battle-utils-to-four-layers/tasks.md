# Tasks

## 1. 门禁先行（批 0）

- [x] 1.1 在 `scripts/ci/check_layer_hygiene.py`（落点 `scripts/ci/`）新增 J8 判据：按 design D1 的四条耦合信号识别业务 `*Utils`；新增 `scripts/ci/utils_hygiene_allowlist.txt` 登记 44 个存量（只减不增 + STALE 销项 + 相对 `origin/main` 变更文件 CHANGED 阻断）。`--self-test` 增具名真红 CASE：`J8_BUSINESS_UTILS_TRUE_RED`（对应 scenario「业务 Utils 被 J8 拦截」）、`J8_GENERIC_UTILS_GREEN`（「通用工具类放行」）、`J8_STALE_TRUE_RED`（「归位后基线销项」）、`J8_CHANGED_TRUE_RED`（「改动过的存量错位被阻断」）。验证：`python scripts/ci/check_layer_hygiene.py --self-test` 与 `--all` 退出码 0；把 J8 的匹配判据从脚本删掉后对应 CASE SHALL FAIL，逐字恢复后 SHALL 回 GREEN。
- [x] 1.2 在 `scene-server/src/test/java/.../battle/layer/LayerHygieneContractTest.java` 补 J8 语义锁：锁定脚本含 J8 判据、基线文件存在、44 条登记、检查项 19 接线。真红验证方式：删除 `check_layer_hygiene.py` 的 `J8` 字符串或删掉基线文件后该测试 SHALL FAIL；在旧的（无 J8）行为上测试 SHALL NOT 通过。验证：`./mvnw -q -pl scene-server -Dtest=LayerHygieneContractTest test`（先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`），记录命令 / 退出码 / 用例数 / 被测树 commit hash。
- [x] 1.3 接线五处执行点：`.codebuddy/rules/BattleSession拆分开发规则.md` 4.1.2 补 J8 条款与存量说明；`openspec/config.yaml` 的 context / design / tasks rules 补「`*Utils` 只承载与游戏业务逻辑无关的通用工具」；`.codebuddy/workflows/change-review.js` 的 architecture-principles 维度、`.codebuddy/agents/{architecture-reviewer,rule-compliance-reviewer,java-implementer,hotswap-reviewer}.md` 检查表补 J8；`openspec/architecture-principles.md` 检查项 19 补 J8；`scripts/ci/check_all.py` 第 11 步注释补 J8。验证：`python scripts/ci/check_all.py` 12 步 `ALL CHECKS PASSED`，记录退出码与被测树 commit hash。
- [x] 1.4 批 0 集成验证：映射 MODIFIED requirement「按职责应声明四层契约的业务类…」的 scenario「Controller 后缀的游离类被拦截」与「继承契约基类不重复声明」、MODIFIED requirement「业务侧 SHALL NOT 直接调用实体的状态写入方法（J7）」的 scenario「业务侧直接写实体被拦截」与「改用具名更新入口后恢复绿灯」，确认既有 `--self-test` 对应 CASE 仍绿。验证：全套 `python scripts/ci/check_all.py` + `./mvnw -q -pl scene-server -Dtest='LayerHygieneContractTest,LayerHygieneJ6J7Test' test`，记录命令 / 退出码 / 用例数 / 被测树 commit hash；本地 commit 后注明「未 push」。

## 2. 首批样板：`battle/goods`（批 1）

- [x] 2.1 新增 `scene-server/src/main/java/.../sceneserver/battle/world/GoodsSlotTable.java`：单一顶层类型 `GoodsSlotTable implements InBattleDao`，提供以 `long heroId` 定位的道具槽位具名更新入口（读 / 设槽位 / 清槽 / 计数），SHALL NOT 接受函数式参数或 lambda。落点依据 design D3「状态仓储 → `battle/world`」；scope = 战斗内，owner = 每 battle 的 `BattleActorRuntime` 虚拟线程，运行态用普通 `HashMap`，不加锁 / volatile / 原子类 / 并发容器。A10 与规模：一文件一主体、无嵌套类型 / 匿名类 / lambda / 方法引用 / switch，≤2000 有效行 / ≤200 有效行每方法。验证：`python scripts/ci/check_hotswap_shape.py --all`、`python scripts/ci/check_java_size.py --all`、`python scripts/ci/check_thread_ownership_no_lock.py --self-test` 与 `check_all.py` 第 3 步，均退出码 0。
- [x] 2.2 把 `scene-server/src/main/java/.../sceneserver/battle/goods/BattleGoodsRuleUtils.java` 归位为 `scene-server/src/main/java/.../sceneserver/battle/system/BattleGoodsRuleService.java`：单一顶层类型 `BattleGoodsRuleService implements InBattleService`，`buyGoods(long heroId, int itemTypeId)` 等入口只收主键；规则编排留在本类，状态写全部委托 `GoodsSlotTable` / `UnitTable` 具名入口，源码 SHALL NOT 出现实体 setter 调用。落点依据 design D3「非 tick 业务编排 → `battle/system/*Service`」；`BattleSession` 不加业务实现。A10 与规模同上。验证：`check_hotswap_shape.py --all`、`check_java_size.py --all`、`check_layer_hygiene.py --all`（J7/J8 绿）、`check_thread_ownership_no_lock.py --self-test` + `check_all.py` 第 3 步。
- [x] 2.3 改造 `scene-server/src/main/java/.../sceneserver/battle/goods/BattleGoodsService.java` 与 `BattleGoodsMessageService.java`、`BuyGoodsAction` / `SellGoodsAction` / `MoveGoodsAction` / `UseGoodsAction`：命令对象只携带 `heroId` / 位置 / 类型 id，SHALL NOT 持有 `Hero` / `GameUnit` 引用；`resolveHero()` 改为经 DAO 只读视图按主键取快照。每个文件单一顶层类型、A10 与规模同上；不改线格式 / 消息 ID / C++ 语义。验证：同 2.2 的门禁集合 + `./mvnw -q -pl scene-server -Dtest='GoodsAbsorbTest,BattleGoodsServiceTest' test`。
- [x] 2.4 补定向回归测试并给测试方法名 / 注释带上 scenario 引用：scenario「业务侧直接写实体被拦截」→ `J7` 真红；「改用具名更新入口后恢复绿灯」→ `should_write_goods_slot_via_named_dao_update`；「归位后基线销项」→ 断言 `utils_hygiene_allowlist.txt` 不含 `BattleGoodsRuleUtils`。验证：`./mvnw -q -pl scene-server -Dtest='GoodsAbsorbTest,BattleGoodsServiceTest,LayerHygieneContractTest' test`，记录命令 / 退出码 / 用例数 / 被测树 commit hash。
- [x] 2.5 销项 `utils_hygiene_allowlist.txt` 中 `BattleGoodsRuleUtils` 条目并跑批 1 全套验证：`python scripts/ci/check_all.py` 12 步、`./mvnw -q -pl scene-server test`（全量 mvn test 与定向跑基于同一 commit），记录命令 / 退出码 / 用例数 / 被测树 commit hash；单独本地 commit 并注明「未 push，由用户推送」。

## 3. 后续批次（按外部引用点从少到多）

- [x] 3.1b 小引用点批子批 2（5 个含 `static final` 常量的纯静态类）：常量迁就近现有 `XxxConsts`（`BattleMoveConsts` / `BattleModelConsts` / `RobotAiConsts` / `BattleSystemConsts`，零重复），5 个类归位 `battle/system/*Service` 并声明 `InBattleService`、实例方法、调用方构造期实例；J8 基线销 5 条（29→24）；`BattleMovementAppUtils` 混合类留子批 3。`check_all.py` 12 步 + scene-server 全量 1364 例通过。
- [x] 3.1a 小引用点批子批 1（14 个纯静态、无常量、无字段的类）：统一归位到 `sceneserver/battle/system/*Service`、`implements InBattleService`、实例方法、调用方构造期创建实例；J8 基线销 14 条（43→29）；调用方适配期 `adapter` 标记 7 条；`check_all.py` 12 步 + scene-server 全量 1364 例通过。剩余 7 个常量类与 `BattleMovementAppUtils` 混合类留子批 2。
- [ ] 3.1 小引用点批（2~20 处：`passive/`、`effect/`、`skill/`、`battle/model/`、`battle/move/`、`attribute/` 等）：按 design D3 落点纪律归位为 `InBattleService` / `InBattleDao` / `InBattlePojo`，每类恰好一个契约、类名后缀与层次一致；逐类销基线项。每个改动的 Java 文件单一顶层类型、A10 与规模同 2.1。验证：每批 `check_all.py` 12 步 + 对应 `-Dtest=` 定向回归 + 本地 commit（未 push）。
- [ ] 3.2 中引用点批（20~283 处：`damage/`、`ai/`、`battle/combat/`、`battle/space/`、`GameObjectUtils` / `HeroUtils` / `Vector3Utils` 等）：同 3.1；`GameUnitUtils` 不在此批。验证同 3.1。
- [ ] 3.3 `GameUnitUtils` 单批（1684 处）：按职责拆成多个 `InBattleService` / `InBattleDao`，落在 `battle/system/` 与 `battle/world/`，SHALL NOT 靠 `java_size_allowlist.txt` 放行；1071 有效行拆分后每类 ≤2000 / 每方法 ≤200 有效行。验证：`check_java_size.py --all`、`check_hotswap_shape.py --all`、全套 `check_all.py` 12 步、`./mvnw -q -pl scene-server test`，记录证据与 commit hash。
- [ ] 3.4 基线清零（0 条）后把 J8 转为纯全量硬门禁（无基线读取 / 无销项分支），同步 `openspec/specs/layer-hygiene/spec.md` 与 `openspec/architecture-principles.md` 检查项 19；`--self-test` 与 `LayerHygieneContractTest` SHALL 锁定无基线。验证：删掉基线文件后门禁仍绿；注入一个业务 `*Utils` 后 SHALL 报 J8 并以非零码失败。

## Workflow follow-up

- 全部分批完成、tasks 全部勾选后，按项目流程归档 change 并同步 delta spec 到主 spec（归档不自动触发文档收尾时显式派 doc-syncer）。
- 本 change 不涉及 C++ 语义移植，`移植文档沉淀规则.md` 不适用；归档说明中注明「无 C++ 语义变更，不同步对应服务器知识库」。
- 只允许本地 commit，推送由用户手动执行。
