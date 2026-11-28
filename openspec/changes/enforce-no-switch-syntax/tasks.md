# Tasks：enforce-no-switch-syntax（实施阶段）

把 H3 从「按枚举常量集合推断 switch-on-enum」改为「无条件禁止一切 switch 语法」，用临时基线 + STALE 逐批销项把 38 文件 / 59 switch 收口到全库零残留。每阶段独立验证、独立本地 commit（不 push），change 保持 ACTIVE 待用户手动 push 后同步主 spec 并归档。C++ / Unity 只读；`.proto` 零改动。

## 0. 前置实证复核（已完成，只读）

- [x] 0.1 全库实测 `src/main/java`：38 文件 / 59 switch / 358 case / 57 default；箭头 25 / 冒号 34 / 疑似 switch 表达式 20；scene-server 29 文件 48 switch、central 6/7、common 2/3、login 1/1。
- [x] 0.2 实证漏报根因：`ENUM_CASE`（`:54`）只认全大写 case 标签；`ENUM_DECL`/`ENUM_CONST`（`:59-60`）收集枚举常量残缺（size=223 但 `VsAI/Nomal/MAGICAL/PREPARING/MATCH` 全不在）；`all(...)`（`:191`）一票放行。全库 H3 报出 0 个。
- [x] 0.3 实证 `src/test/java` 2 文件 / 3 switch；`--include-test` 会牵连 lambda/匿名类存量，故保持 test 豁免。
- [x] 0.4 实证现行引用点：规则文档、4 个 agent、change-review.js、architecture-principles.md、config.yaml、check_all.py 第 5 步、2 条既有主 spec；`hotswap_shape_allowlist.txt` 有效条目 0。
- [x] 0.5 用户裁定（AskUserQuestion）：临时基线 + 逐批销项到 0（推荐）、保持 test 豁免（推荐）。

## 1. change 产物

- [x] 1.1 新建 `.openspec.yaml` / `proposal.md` / `design.md` / `tasks.md` / `specs/hotswap-no-switch/spec.md`；`openspec validate --strict` valid。

## 2. 门禁改造与真红

- [x] 2.1 `scripts/ci/check_hotswap_shape.py`：H3 改为对 `SWITCH.finditer(cleaned)` 每个命中无条件报违规；删除 `ENUM_CASE` / `ENUM_DECL` / `ENUM_CONST` / `ENUM_CONSTANTS` / `collect_enum_constants()`；保留 H2 箭头 switch 标签跳过逻辑。
- [x] 2.2 新增 `--self-test`（冒号 enum-switch / int 常量 switch / 箭头 switch 表达式 / 无 switch 绿 / 字符串不误报 / lambda 回归六类），并让 `--all` 门禁先跑自测。
- [x] 2.3 `hotswap_shape_allowlist.txt` 临时登记 38 个存量文件；脚本改为 allowlist **只豁免 H3**（H1/H2 仍拦）、已无 H3 报 `STALE` 强制销项。
- [x] 2.4 新增 `common/src/test/.../HotswapShapeContractTest.java`（S1/S3/S4 源码语义锁）。

### Scenario → 命名验收项 / 测试映射

| Scenario | 命名验收项 | 测试 / 门禁 |
|---|---|---|
| S1 所有 switch 一律被拦 | 2.1 / 2.2 / 2.4 | `check_hotswap_shape.py --self-test`、`HotswapShapeContractTest#s1_gateShallBanAllSwitchForms` |
| S2 基线只豁免 H3 + STALE | 2.3 | `check_hotswap_shape.py --self-test`、`HotswapShapeContractTest#s2_allowlistShallOnlyExemptH3` |
| S3 全库零 switch / 基线清空 | 4.1~4.4 / 2.4 | `check_hotswap_shape.py --all`、`HotswapShapeContractTest#s3_noSwitchShallRemain` |
| S4 注入点强制 | 2.2 / 3.1~3.3 / 2.4 | `HotswapShapeContractTest#s4_injectionPointsShallExist` |

每个语义锁用例 SHALL 在方法名或 `@DisplayName` 携带对应 S 编号；真红口径见 5.3。

## 3. 注入点与现行规范同步

- [x] 3.1 `.codebuddy/rules/JVM热更友好编码规范.md`：H3 改为禁止所有 switch 语法；删除 §3.3「真 enum-switch 不会漏报」精确化例外段；写明 `src/test` 豁免与理由；执行点表编号订正为第 5 步；§5 新增代码口径同步。
- [x] 3.2 `.codebuddy/agents/{architecture-reviewer,hotswap-reviewer,java-implementer,rule-compliance-reviewer}.md`、`.codebuddy/workflows/change-review.js`、`openspec/architecture-principles.md`（A10 正文与检查项 17/18）、`openspec/config.yaml`（3 处）全部把 `enum-switch` / `switch-on-enum` 改为「switch 语法」。
- [x] 3.3 `scripts/ci/check_all.py:140` 第 5 步标题改 `no lambda/anon/switch`；2 条既有主 spec（`battle-pojo-anemia/spec.md`、`startup-cli-options/spec.md`）的 `enum-switch` 文字口径同步；`node --check` 与 `openspec validate --specs` 通过。
- [x] 3.4 归档 `openspec/changes/archive/` 历史文字 SHALL NOT 改动；生产代码注释里的「SHALL NOT 用 enum-switch」属更弱约束、不矛盾，按不扩范围保留。

## 4. 分批收口存量（4 批，本轮全部销项到 0）

- [x] 4.1 批 1：central-server（6 文件 7 switch）+ common（2/3）+ login-server（1/1）= 9 文件 11 switch；改 if-else、销项基线、定向测试 + `--all` 绿、独立 commit。
- [x] 4.2 批 2：scene-server 冒号语法配置 / 工具类（SkillConfigManager、SkillConfig、DamageUtils、BattleUnitCombatService、SightSystem、BuffManager、StatusEffectManager、GoodsUseSystem、PassiveSkillConfigManager、ReportGCMsgHandler 等）。
- [x] 4.3 批 3：scene-server 箭头 switch 表达式 / 条件动作类（HeroUtils、RobotAiConfigManager、BattleGoodsRuleUtils、GuideBattleEventRule、Robot*Condition、BattleReconnectAssembler、HeroGoodsSlotUtils、BattleTypeUtils、GoodsCostType、GridNavMap、PassiveEffectUtils、RobotUseSkillAction、BattleSpecialActionAppUtils 等）。
- [x] 4.4 批 4：scene-server 战斗核心（AIController、Skill、BattleService、BattleGuideEventService 等剩余文件）；全库 `src/main/java` 零 `switch (`、基线有效条目 0。

## 5. 全量验证、真红与门禁

- [x] 5.1 定向回归（JDK 21）：每批 `mvn -pl <模块> -am "-Dtest=<相关测试类>" -Dsurefire.failIfNoSpecifiedTests=false test` + `python scripts/ci/check_hotswap_shape.py --all`。
- [x] 5.2 `mvn clean test`（全 8 模块）+ `python scripts/ci/check_all.py`（10 步）+ `openspec validate --changes` / `--specs` + `git diff --check`；编码 / 行尾复核。
- [x] 5.3 六点真红（逐点破坏 + 字节级恢复）：① H3 改回枚举推断、② 生产源码插一个 switch、③ 基线删一条未收口项、④ 删 `--self-test` 接入、⑤ 删 config.yaml 注入、⑥ 删 check_all 第 5 步；每点 SHALL 令对应测试 / 门禁 FAIL（exit 1），恢复后 GREEN，最后 `git status --short` 为空。临时脚本执行后删除。

## 6. 逐阶段本地 commit 与收尾

- [x] 6.1 分阶段本地 commit（不 push）：阶段 0-1（产物）、阶段 2-3（门禁 + 真红 + 注入点）、阶段 4（4 批收口，每批独立 commit）、阶段 5-6（验证证据 + tasks 勾选）；tasks.md 写入验证证据与 commit hash。
- [ ] 6.2 change 保持 ACTIVE，待用户手动 push 后按同一流程同步主 spec `hotswap-no-switch` 并归档；归档说明注明「无 C++ 语义变更，不适用移植文档沉淀规则」。

## 验证步骤

```bash
export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"

python scripts/ci/check_hotswap_shape.py --self-test
python scripts/ci/check_hotswap_shape.py --root . --all
mvn clean test
python scripts/ci/check_all.py
openspec validate --changes
openspec validate --specs
git diff --check
```

## 约束

- 改写 SHALL 保持业务语义等价（含 fall-through 合并为 `||`、default 落末尾 else、箭头表达式先声明结果变量），SHALL NOT 删分支 / 改返回值 / 顺手重构。
- 新增 / 修改的 Java 文件 SHALL 一文件一主体，SHALL NOT lambda / 方法引用 / 匿名类 / 嵌套类型 / `switch`（A10）。
- SHALL NOT 引入 `getInstance()` / 容器反查 / Spring 注解（A2）；SHALL NOT 改 `.proto`（A8）；C++ / Unity 只读（A9）。
- `src/test` 保持豁免，SHALL NOT 给 check_all 加 `--include-test`。
- 结构变更（改写方法体、新增分支）按停服更新发布，SHALL NOT 走热更 patch。
- 归档目录 `openspec/changes/archive/` 全程冻结，历史文字 SHALL NOT 修改。

## 验证证据与 commit 记录（2026-11-28 ~ 11-29）

### 验证结果

- 实测范围：全库 `src/main/java` 38 文件 / 59 switch / 358 case / 57 default（箭头 25 / 冒号 34 / switch 表达式 20）；`src/test/java` 2 文件 3 switch 保持豁免。
- 门禁整改：`check_hotswap_shape.py` H3 改为无条件禁止所有 switch、新增 `--self-test` 七类真红并接入 `--all`、allowlist 只豁免 H3 + STALE 销项；规则文档与 10 个注入点/主 spec 同步。
- 分批收口：批 1（9 文件 11 switch）→ 2a（5/11）→ 2b（5/5）→ 3（15/23）→ 4（4/7），合计 38 文件 59 switch；`hotswap_shape_allowlist.txt` 38 → 29 → 24 → 19 → 4 → 0。
- `mvn clean test`（全 8 模块）BUILD SUCCESS（03:52）；每批另有模块级测试（批 1 211 例、批 2/3/4 scene-server 1159 例）。
- `python scripts/ci/check_all.py` 10 步 ALL CHECKS PASSED：[5/10] `allowlist=0 skipped=0 violations=0 stale=0` + self-test 7 CASE；[9/10] `HotswapShapeContractTest` 4 例；[8/10] checkstyle 硬门禁通过。
- `openspec validate --changes --strict` 1/0；`--specs` 138/0；`node --check` change-review.js；`git diff --check` exit 0；编码复核 UTF-8 无 BOM/NUL；全库 `src/main/java` 实证 0 个 `switch (`。
- 5.3 六点真红（逐点字节级破坏 → FAIL → 恢复 → GREEN）：① H3 判据改空 → `--self-test` + `s1` FAIL；② 生产源码插 switch → 门禁 MISSING FAIL；③ 基线加已无 switch 条目 → STALE FAIL；④ 删 `--self-test` 接入 → `s1` FAIL；⑤ 删 config.yaml 注入 → `s4` FAIL；⑥ 删 check_all 第 5 步 → `s4` FAIL。`RED_SUMMARY cases=6 failed=0`，`git status unchanged: True`。

### 本地 commit（8 个，未 push）

- `eacb06c2` 阶段 0-3：change 产物 + 门禁改造 + 真红 + 注入点/规范同步。
- `771770c5` 批 1：central/common/login 9 文件。
- `190d34a1` 移除误提交的临时 dump 脚本（批次脚本改放仓库外 `/tmp/`）。
- `62738acf` 批 2a：scene-server 配置/战斗服务 5 文件 11 switch。
- `f91838ff` 批 2b：scene-server 剩余冒号语法 5 文件。
- `5c04de2f` 批 3：15 文件 23 个箭头 switch（自动转换 + 编译/测试修正）。
- `67baecd6` 批 4：最后 4 文件，全库零 switch、基线清空为 0。
- `108a811e` 修复批 3 自动转换的两处 checkstyle 违规（`}`/`else` 同行、超长条件折行）。
- 阶段 5-6（验证证据 + tasks 勾选）为本批最后一个本地 commit，hash 不自引用。

### 收尾状态

change 保持 **ACTIVE**（6.2 归档动作保留未勾），待用户手动 push 后按同一流程同步主 spec `hotswap-no-switch` 并归档。无 C++ 语义变更，不适用 `.codebuddy/rules/移植文档沉淀规则.md`，归档说明注明理由。
