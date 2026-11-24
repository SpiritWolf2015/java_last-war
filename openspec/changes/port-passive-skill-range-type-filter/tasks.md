## 1. 配置承接（射程类型进入 SS 侧配置对象）

- [x] 1.1 新增枚举 PassiveSkillRangeType（ALL=0 / NEAR=1 / RANGE=2，对齐 C++ EPassiveRangeType：FBAll_Const.h:2545-2548），放在 scene-server 的 passive 包
- [x] 1.2 PassiveSkillConfig 新增 rangeType 字段与 getter/setter（默认 ALL=0）
- [x] 1.3 PassiveSkillConfigManager 解码 SPassiveSkillCfg 时调用 setRangeType(src.rangeType)（POJO 字段已存在，wire 无需改动）

## 2. 挂载前过滤（对齐 C++ AddPassiveSkill）

- [x] 2.1 注入入口（已实证）：复用 `configLookup.getUnitConfig()`（BattleConfigLookup.java:19 / BattleSession.java:522），SHALL NOT 新增字段注入或静态获取入口
- [x] 2.2 新增私有判定方法：rangeType 为 ALL 时放行；否则取 UnitConfigManager.getConfig(owner).attackWay 比较，一致放行、不一致拒绝（含 attackWay=0 的 Building，严格对齐 C++ SSPassiveSkillMgr.cpp:117-118）
- [x] 2.3 仅对 Java 特有兜底放行：configLookup 为 null、getUnitConfig() 为 null、getConfig(owner) 返回 null；attackWay=0 SHALL 拒绝，SHALL NOT 当作「未下发」放行（用户裁定 2026-11-24）
- [x] 2.4 addPassiveSkill 在创建 PassiveSkillInstance、注册触发索引、onAdd 之前插入过滤；拒绝时返回 0 并记 debug 日志（含 passiveSkillId、rangeType、ownerAttackWay）

## 3. 测试

- [x] 3.1 配置承接单测：下发的 rangeType 能读到，缺省为 ALL
- [x] 3.2 过滤分支单测：ALL 放行、NEAR+NEAR 放行、RANGE+RANGE 放行、NEAR+RANGE 拒绝、RANGE+NEAR 拒绝、NEAR+0 拒绝、RANGE+0 拒绝（attackWay=0 按 C++ 拒绝）
- [x] 3.3 兜底单测：configLookup 为 null 放行（源码形态锁，见 S4）、getUnitConfig() 为 null 放行、UnitConfig 查不到放行且不抛异常
- [x] 3.4 回归：PassiveSkillChildSightTest 等既有的被动相关测试全部通过

## 4. 验证与文档沉淀

- [x] 4.1 全量 mvn test BUILD SUCCESS
- [x] 4.2 all-in-one 冒烟：确认被动挂载正常，抽查 Hero/NPC 的 attackWay 实际取值（该字段此前无消费点，首次被使用）。本轮以静态配置抽查 + 定向测试替代真机冒烟，真机 all-in-one 联调留待人工
- [x] 4.3 按 .codebuddy/rules/移植文档沉淀规则.md 同步 SceneServerAnalysis（details 新增被动射程过滤条目、08 对照表、00 索引）
- [x] 4.4 `openspec validate --changes` 通过；归档按用户节奏留待 push 后指示（沿用前批节奏，本批 change 保持活动）

## 验证证据（2026-11-24，Java 21）

被验证树基线 HEAD=31158fc3（归档 6 个 wire-runtime-assembly 后续 change 并提交、用户已 push）；本批 commit hash 见最终提交。

### 开工前实证（不照抄 tasks.md 行号）

- C++：`FBAll_Const.h:2545-2548`（EPassiveRangeType 0/1/2）、`:2560`（eRangeType 注释）、`:2066-2069`（EAttackWay Building=0/Near=1/Range=2）；`SSPassiveSkillMgr.cpp:117-118`（全库唯一过滤点，原式双条件）、`:109-137`（AddPassiveSkill 时机）；`SSGameUnit.h:162-165`（基类 GetAttackWay 默认 Building=0）、`SSHero.h:517-520`（英雄 override 配置值）、`SSNPC.h:199`（override 被注释）。
- 口径分歧：spec/design 原写「attackWay=0 放行」，与 C++ 实证冲突；2026-11-24 用户裁定「严格对齐 C++」→ attackWay=0 也拒绝，仅 Java 特有的「配置取不到」放行。spec.md 的 Requirement/Scenario、design.md 的 D4 / Open Question 1/3 / 全部行号、tasks.md 的 2.3/3.2/3.3 已按裁定订正；proposal.md / design.md 的 `CsSkillCfgManager:432` 按实测订正为 `:455`，`SSPassiveSkillMgr.cpp:111-112` 订正为 `:117-118`。
- Java：`BattleConfigLookup.java:19` 已返回 `UnitConfigManager`（`BattleSession.java:522` 实现），`PassiveSkillManager` 构造器已持有 configLookup，无需新增注入；`UnitConfig.java:50` 的 attackWay 由 `UnitConfigManager.java:473/:561` 填充、此前零消费点。

### 定向测试与回归

- `mvn -pl scene-server -am -Dtest=PassiveSkillRangeTypeFilterTest -Dsurefire.failIfNoSpecifiedTests=false test` → exit 0，`Tests run: 4 / Failures: 0 / Errors: 0 / Skipped: 0`（S1 配置承接 / S2 过滤分支 / S3 兜底放行 / S4 诊断日志与源码形态）。
- 既有回归：`mvn -pl scene-server -am "-Dtest=PassiveSkillSystemTest,PassiveSkillSightSnapshotTest,PassiveSkillChildSightTest,SkillModelAndPassiveCfgParseTest,PassiveSkillRangeTypeFilterTest,RangeEffectTest" -Dsurefire.failIfNoSpecifiedTests=false test` → exit 0，23 tests / 0 failures / 0 errors。

### 真红验证（S1 / S2 / S3 / S4）

- S1 删 `cfg.setRangeType(src.rangeType)` → `scenarioS1_configRangeTypeIsCarried` FAIL（mvn_exit=1，Tests run: 1 / Failures: 1）。
- S2 把双条件 return 改为 `return true` → `scenarioS2_rangeTypeFilteringBranches` FAIL（mvn_exit=1，Failures: 1）。
- S3 首个破坏点（哨兵 `-1→0`）**未触发失败**：`isRangeTypeAllowed` 的 `ownerAttackWay == ATTACK_WAY_UNKNOWN` 把 0 也吸收为「未知」，兜底仍放行——该实证已写入 design.md（哨兵 SHALL NOT 取 0）。改用「`unitConfigManager==null` 兜底返回 RANGE(2)」破坏点后 → `scenarioS3_missingConfigDoesNotBlock` FAIL（mvn_exit=1，Failures: 1）。
- S4 改掉 debug 日志字符串 → `scenarioS4_rejectionLeavesDiagnosticLog` FAIL（mvn_exit=1，Failures: 1）。
- `python scripts/_passive_red.py restore` 后完整测试类 → exit 0，`Tests run: 4 / Failures: 0`。临时脚本 `scripts/_passive_red.py` 与备份目录 `scripts/_passive_red_backup/` 已删除。

### 门禁与全量

- `python scripts/ci/check_all.py` → exit 0，8 步 `ALL CHECKS PASSED`：encoding 2882 / language 1551 / battle-no-lock 663（allowlist 22 used 22）/ hotswap-shape mode=all 1243 均 0 违规；第 5 步 structural diff mode=report files=4 compared=3 changes=3（P1 报告，停服更新范围）；spotless:check、checkstyle:check、layer contract gate tests 全过。
- `mvn clean test -q` → exit 0，surefire 汇总 300 报告 / **1518 tests / 0 failures / 0 errors / 0 skipped**（较基线 1514 增加 4 个，正是本批新增测试）。
- `openspec validate --changes` → 11 passed / 0 failed；`openspec validate --specs` → 116 passed / 0 failed。
- `git diff --check` → CLEAN。
- 行尾 / 编码终检：5 个 Java 文件纯 CRLF、change 产物 4 个 md 纯 LF、UTF-8 无 BOM；`git diff --stat` 无整文件重写。

### 4.2 静态配置抽查（替代真机冒烟）

- `central-server/src/main/resources/CSBattleMgr/HeroCfg.xml` 22 条 + `NPCCfg.xml` 52 条 `eAttackWay`，共 74 条；取值分布 `0:31 / 1:23 / 2:20`。证明 attackWay 确有 1/2（过滤有实际意义），且 0（Building）确实存在（严格 C++ 口径会拒其 NEAR/RANGE 被动）。
- 真机 all-in-one 冒烟（客户端观察被动挂载与战力）留待人工联调，本批未执行。

### 文档沉淀（涉及 C++ 语义，按移植文档沉淀规则执行）

- 派 `doc-syncer`（server token `ss`）回写 `docs/cppToJava/battle/SceneServerAnalysis/`，主 agent 已复核：
  - 新增 `details/05-被动技能-射程类型过滤与挂载前门禁.md`（280 行，固定 9 段结构，含 C++ 生产调用点 `SSSkillEffect_Buf.cpp:169` 证明非死代码）。
  - `details/00-索引与写作约定.md` 05 章节登记新条目；`08-Java迁移代码对照表.md` 末尾追加 §29（含对齐状态表与严格 C++ 口径 5 条、旧 §12.3 待办勘误）；`05-C++技能与效果系统.md` 末尾追加 §9。
  - 行尾实测：00 索引与 05 主文档保持 CRLF、08 对照表与新建 detail 保持 LF，全部 UTF-8 无 BOM；旧原文按「只增不改」保留，`:111-112` 与【待确认】字样仅为勘误说明与元描述，非待确认结论。
- 归档：本批 change 保持活动、未归档；按用户节奏留待 push 后指示。无独立的 C++ 语义遗留缺口。
