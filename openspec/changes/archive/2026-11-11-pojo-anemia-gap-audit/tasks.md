## 1. 定稿（本轮）

- [x] 1.1 承认并纠正「四层架构闭环」结论：只是自我梳理的候选清单做完，POJO 贫血化从未按方法体验收
- [x] 1.2 实证门禁根因：`isAccessorOrValueQuery`（:540）只按 `get/set/is/has/can` 前缀判定，不看方法体
- [x] 1.3 实证用户点名方法：`GameUnit.getRecentAttackerObjGuidsForAssist`（:960）含 synchronized / 时间窗 / Set 聚合，不在任何登记清单，有生产调用点 `BattleUnitEventBridgeService:317`
- [x] 1.4 实证代码内自认：`getShieldValueRaw` Javadoc 明写避开 `getShieldValue` 的系统时间副作用
- [x] 1.5 全库盘点：45 个 `InBattlePojo` 类；`GameUnit` 1923 行 / 236 方法 / 223 靠前缀过关；粗筛 62 → 确定性违反 req1 **28 个**
- [x] 1.6 逐方法附全库生产/测试调用点，剔除枚举查表 / 语言结构 / 多字段 setter / 纯字段分发误报
- [x] 1.7 写 proposal / design / tasks / delta spec，`openspec validate --strict`

## 2. 实施（留后续轮次，本轮不勾选、不实施）

- [x] 2.1 批 0：落地 D1 门禁改造（按方法体特征而非前缀），让门禁报出 28 个漏网；不改生产代码
- [x] 2.2a 护盾组 + summon 组（本轮：删 getShieldValue/hasShield、去 summon 系统时间回退）
- [x] 2.2b AttributeModifier 过期组（本轮：判定搬 service、删 2 个时间源方法）
- [x] 2.2c-0 1d 方案定稿（本轮：方案 B tick 刷新 + getter 纯读，62+50 调用点分组、C++ 核对、分批与验收准则写入 design）
- [x] 2.2c-1a 批 0 实施（本轮）：复用既有 updateControlStates 补 disarmed、5 个 getter 净化、登记 22->17
- [x] 2.2c-1b 批 1（本轮）：新增 2 个 heartBeat 刷新验收测试，含负向验证
- [x] 2.2c-1c 批 2（本轮）：行为复核完成，时间基准同源、无 tick 外依赖，方案 B 成立不回退，1d 闭环
- [x] 2.3 批 2（本轮）：4 个查询方法迁 BattleUnitBehaviorService，6 调用点 + 测试改造，门禁双登记各移除 2 项
- [x] 2.4a 批 3a：碰撞 / Impact 组（含 C++ SSNPC::GetDefalutImpactGruopID 对齐；GameUnit 4 方法迁静态规则 service）
- [x] 2.4b 批 3b：阵营组（GameObjectCamp.isEnemy/isAlly、GameUnit.isEnemy/isAlly；口径定为完整迁移，见 design D6）
- [x] 2.5 批 4：掉落 / 随机组（口径改为删除死代码，见 design D7；原拟迁 service）
- [x] 2.6 批 5：状态机 / 槽位组（Hero / NPC / GameObject 三小组，按 5a/5b/5c 拆分，见 design D8）
  - [x] 2.6a 批 5a：GameObject 组（setPosition 时间源去除）
  - [x] 2.6b 批 5b：NPC 组（口径改为纠正盘点误报，见 design D9；原拟迁 service）
  - [x] 2.6c 批 5c：Hero 组（拆 5c-1/5c-2 两块，见 design D10）
    - [x] 2.6c-2 Fury 组（本轮：setFuryState 去冗余时间源 + setCurrentFuryValue 误报纠正）
    - [x] 2.6c-1 道具槽组（静态规则 service 全迁 + 补门禁跨对象协作判定，见 design D11）
- [x] 2.7 批 6：策略类 DefaultHatePolicy（口径：重新判层为 service，见 design D12）
- [x] 2.8 批 7：门禁验收、放行清单与 `battle-pojo-anemia` 主 spec 例外口径复核、全库残留归零、全量回归、同步主 spec、归档
- [x] 2.9 每批独立定向 / 模块全量 / 全模块回归 + 单独本地 commit（不 push）

## 3. 验证与归档（留后续）

- [x] 3.1 全部批次完成后：全量回归、`spotless:check` / `checkstyle:check` / `git diff --check` / `openspec validate`
- [x] 3.2 同步 `battle-pojo-anemia-gap-closure` 主 spec 并归档 change
- [x] 3.3 归档说明注明：纯 Java 贫血化重构；若涉及 C++ 语义核对，按 `.codebuddy/rules/移植文档沉淀规则.md` 回写 `SceneServerAnalysis`

（定稿批验证：`openspec validate --strict` valid、`--changes` / `--specs` 通过、tasks 勾选复核、行尾与 git status 复核；纯盘点定稿按 `fix-battle-spec-purpose-sections` 先例不跑 mvn。后续批次各自追加验证记录）

### 批 0 验证记录（2026-11-09）

- 实施（2.1）：`BattleLayerContractTest.java` **单文件 184 增 / 29 删**、纯 CRLF（703/703），

  门禁由名字前缀判定改为源码方法体特征扫描 + 28 项已知缺口登记双向核对；

  删除 `isAccessorOrValueQuery`；production 代码零改动。

- 精确复核：detected=19、登记=28、0 项未登记；9 项 stale 为盘点 45 行窗口噪声，

  按「不隐形放过」原则保留完整登记，反向校验改为「登记项仍有方法声明」（详见 design 批 0 实施修正）。

- 负向验证：① 临时删 `GameUnit.getRecentAttackerObjGuidsForAssist` 登记项 → 定向失败并报出该方法；

  ② 临时加不存在登记项 `__NEG_VERIFY__` → 定向失败并报出占位名；两次恢复后基线全绿。

- 回归（JDK 21）：D6 `mvn -pl scene-server -am clean test-compile` **BUILD SUCCESS**；

  定向 `BattleLayerContractTest` **15 / 0 / 0**（门禁条数不变）；模块全量 **BUILD SUCCESS**；

  全模块 `mvn test` **BUILD SUCCESS**。

- 静态校验：`spotless:check` / `checkstyle:check`（契约测试零新增 WARN）/

  `git diff --check` / `openspec validate`（--changes 13/0、--specs 94/0）全通过；

  无探针 / 临时脚本残留。

- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。

  28 项缺口仍开放，后续批次继续在此 change 推进。

### 批 1（1a+1b）验证记录（2026-11-09）

- 实施：3 文件 / 8 增 19 删、纯 CRLF（1913/1913、764/764、702/702）；production 行为零变化，

  零签名改动、零调用点改动（护盾生产调用点本就为 0，summon 调用方都已传 nowMillis）。

- 门禁同步：移除 `getShieldValue` / `hasShield` / `setSummonTotalLife` / `getSummonRestLifeTimeMs` 4 项登记，

  **28 -> 24**；detected 随方法删除 / 时间源清零同步减少，双向核对仍绿。

- 残留复核：`getShieldValue()` / `hasShield()` 全库归零；`GameUnit` 剩余 9 处 `System.currentTimeMillis`

  中 1 处在构造器（合规）、1 处 D1 登记例外、2 处属批 2、5 处属 1d，护盾/summon 两组已清零（design 已登记）。

- 回归（JDK 21）：D6 `mvn -pl scene-server -am clean test-compile` **BUILD SUCCESS**；

  定向 `BattleLayerContractTest,GameUnitTest,SightNewWatcherSnapshotTest` **58 / 0 / 0**；

  模块全量 `mvn -pl scene-server test` **BUILD SUCCESS**；全模块 `mvn test` **BUILD SUCCESS**。

- 静态校验：`spotless:check` / `checkstyle:check`（3 个改动文件零新增 WARN）/

  `git diff --check` / `openspec validate`（--changes 13/0、--specs 94/0）全通过；无临时脚本残留。

- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。

  1c（AttributeModifier）与 1d（控制状态组）仍开放，后续子批继续在此 change 推进。

### 批 1（1c）验证记录（2026-11-10）

- 实施：3 文件 / 8 增 27 删、纯 CRLF（194/194、420/420、701/701）；production 行为零变化，

  零签名改动、4 处 HeroAttribute 测试零改动。

- 门禁同步：移除 `AttributeModifier.isExpired` / `getRemainingDuration` 2 项登记，**24 -> 22**；

  detected 随方法删除同步减少，双向核对仍绿（15 条断言全过）。

- 残留复核：`AttributeModifier` 的 `isExpired/getRemainingDuration` 声明归零、两个方法的时间源清零；

  3 处构造器时间源按 spec 显式允许保留并如实登记（15 个 new 调用点留后续，design 已记录）。

- 回归（JDK 21）：D6 `mvn -pl scene-server -am clean test-compile` **BUILD SUCCESS**；

  定向 `BattleLayerContractTest,HeroAttributeTest,BuffRuleTest` **53 / 0 / 0**；

  模块全量 `mvn -pl scene-server test` **BUILD SUCCESS**；全模块 `mvn test` **BUILD SUCCESS**。

- 静态校验：`spotless:check` / `checkstyle:check`（3 个改动文件零新增 WARN）/

  `git diff --check` / `openspec validate`（--changes 13/0、--specs 94/0）全通过；无临时脚本残留。

- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。

  1d 控制状态组（2.2c-0 方案定稿 + 2.2c-1 实施）与构造器时间源仍开放。

### 2.2c-0 方案定稿验证记录（2026-11-10）

- 本轮**不改 Java / 不跑 mvn**（纯方案定稿，按 `fix-battle-spec-purpose-sections` 先例）。

- 实测纠正上轮误判：`Skill.java` 12 处调用里 8 处所在方法已有 `currentTime` 参数，

  并非「拿不到战斗时间」；`isBlockedByRuntimeStatus()` 仅 1 处调用链。

- C++ 只读核对：`cpp_lastwar/SceneServer` 无 5 个控制状态对应字段，属 Java 自造，

  「完整复刻 C++ 语义」不适用，方案以行为不变 + pojo 贫血 + 最小改动为准。

- 现成刷新点：`BattleUnitTickSystem.tick(nowMillis, deltaMillis)` 遍历所有单位（:98/:120）。

- 方案定稿：**B（tick 显式刷新 + getter 纯读）**；排除 A（getter 仍写字段、门禁无法销项）；

  刷新逻辑放 service、GameUnit 零新增方法、112 调用点零改动；2.2c-1 拆批 0/1/2 并含回退到 A 的准则。

- 验证：`openspec validate pojo-anemia-gap-audit --strict` valid、`--changes` / `--specs` 通过、

  tasks 勾选复核、文档纯 LF、git status 复核。

- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。

  2.2c-1 实施仍开放，下轮继续。

### 2.2c-1a 验证记录（2026-11-10）

- 实施：3 文件 / 9 增 17 删、纯 CRLF（1903/1903、954/954、700/700）；production 行为零变化，

  112 个调用点零改动、零签名改动；GameUnit 新增 1 个纯 getter `getDisarmEndTime`。

- 纠偏：定稿的「新增 refreshControlStates」改为「复用既有 `BattleUnitCombatService.updateControlStates`

  补 disarmed 分支」（design 已如实登记，为本 change 第三处实测纠错）。

- 门禁：移除 5 项登记，**22 -> 17**；5 个 getter 方法体均为 `return field;`，detected 不再命中，双向核对仍绿。

- 负向验证：临时把 `isStunned()` 改回惰性过期 → 定向失败并报出该方法名，恢复后基线绿。

- 回归（JDK 21）：D6 `mvn -pl scene-server -am clean test-compile` **BUILD SUCCESS**；

  定向 8 个测试类 **93 / 0 / 0**；模块全量 **BUILD SUCCESS**；全模块 `mvn test` **BUILD SUCCESS**。

- 静态校验：`spotless:check` / `checkstyle:check`（3 个改动文件零新增 WARN）/

  `git diff --check` / `openspec validate`（--changes 13/0、--specs 94/0）全通过；无临时文件残留。

- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。

  2.2c-1b 验收测试与 2.2c-1c 行为复核仍开放。

### 2.2c-1b 验证记录（2026-11-10）

- 实施：`GameUnitTest.java` 单文件 46 增、纯 CRLF（810/810）；新增

  `heartBeatShouldRefreshExpiredControlStates` / `heartBeatShouldKeepActiveControlStates`，

  @Test 数 39 -> 41；production 代码零改动、门禁登记保持 17 项。

- 负向验证：临时删 `disarmed` 刷新分支 → 验收用例断言失败（无编译错误），恢复后基线绿。

- 回归（JDK 21）：D6 `mvn -pl scene-server -am clean test-compile` **BUILD SUCCESS**；

  定向 `GameUnitTest,BattleLayerContractTest` **56 / 0 / 0**；模块全量 **BUILD SUCCESS**；

  全模块 `mvn test` **BUILD SUCCESS**。

- 静态校验：`spotless:check` / `checkstyle:check`（零新增 WARN）/ `git diff --check` /

  `openspec validate`（--changes 13/0、--specs 94/0）全通过；无临时文件残留。

- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。

  2.2c-1c 行为复核及批 2–7 仍开放。

### 2.2c-1c 验证记录（2026-11-10）

- 本轮纯复核，**不改 Java / 不跑 mvn**（按 `fix-battle-spec-purpose-sections` 先例）；

  复用 2.2c-1a/1b 的三级回归结论，新增调用链与时间基准实证。

- 关键证据：`BattleActorRuntime:129` 用 `System.currentTimeMillis()` 驱动主循环，

  tick 的 `nowMillis` 与 buff `startTime/endTime`、护盾、summon 同源；

  62 个生产调用点无 sight/网络下行/handler 的 tick 外直读；

  `Skill.isBlockedByRuntimeStatus()` 在 `Skill.heartBeat(currentTime, ...)` tick 链上。

- 结论：方案 B 成立，SHALL NOT 回退方案 A；1d 控制状态组闭环（门禁 22->17，本组销 5 项）。

- 验证：`openspec validate pojo-anemia-gap-audit --strict` valid、`--changes` / `--specs` 通过、

  tasks 勾选复核、文档纯 LF、git status 复核。

- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。

  批 2–7 仍开放。

### 批 2 验证记录（2026-11-10）

- 实施：11 文件 / 147 增 137 删、纯 CRLF；production 行为零变化（方法体逐句迁移），

  6 个生产调用点 + 1 处测试改走 `getBehaviorAccess()`；`GameUnit` 删 4 方法、剩构造器 1 处合规时间源。

- 门禁：KNOWN 17->15、D1 19->17，detected 同步减少，双向核对绿；负向验证（临时加已失效登记项）

  如预期失败并恢复基线绿。

- 过程纠错两处：① 重复分节注释导致误删 515 行 → `git checkout` 恢复后精确删 122 行；

  ② 接口新增方法致 `BattleSession` 未实现 → 补 4 个委托（design 已如实登记）。

- 回归（JDK 21）：D6 `mvn -pl scene-server -am clean test-compile` **BUILD SUCCESS**；

  定向 `BattleLayerContractTest,BattleUnitEventBridgeServiceTest,RobotHighFreqNodesSemanticTest,GameUnitTest`

  **100 / 0 / 0**；模块全量 **BUILD SUCCESS**；全模块 `mvn test` **BUILD SUCCESS**。

- 静态校验：`spotless:check` / `checkstyle:check`（零新增 WARN）/ `git diff --check` /

  `openspec validate`（--changes 13/0、--specs 94/0）全通过；无临时文件残留。

- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。

  批 3 碰撞/阵营/Impact 组起仍开放。

### 批 3（3a）验证记录（2026-11-10）

- 实施：13 文件改动 + 1 新增（共 14 个 Java 文件）；`GameUnit` 删 4 个充血方法、加 2 个纯 getter，
  新增 `battle/space/BattleUnitImpactService`（4 个静态纯判定，C++ 对齐注释随迁保留）。
- 形态纠错两处（design 已如实登记）：① 先按批 2 的 access 模式实现，模块全量暴露 23 failures / 10 errors
  （7+ 测试类 `mock(GameUnit.class)` 的 `getImpactAccess()` 返回 null 导致 NPE +
  `BattleContextViewContractTest` 硬编码 13 接口清单未同步）；② 改为静态规则 service 直调，
  撤销 access 间接层，7+ 测试类零改动、门禁零放宽。
- 连带扩展：`ifCanImpact()` 作为 `getImpactType()` 的内部调用方一并迁出（避免残留 POJO 跨对象协作），
  相对 28 项清单 +1，理由见 design。
- 门禁：KNOWN **15 -> 12**、D1 **17 -> 16**，15 条断言全绿；负向验证（临时加已失效登记项
  `GameUnit.getImpactType`）如预期失败并精确报出，恢复后基线绿。
- 回归（JDK 21）：D6 `mvn -pl scene-server -am clean test-compile` **BUILD SUCCESS**；
  定向 14 类 **152 / 0 / 0**；模块全量 **1091 / 0 / 0**；全模块 `mvn test` **BUILD SUCCESS**。
- 静态校验：`spotless:check` / `checkstyle:check`（改动文件 0 新增 WARN）/ `git diff --check` /
  `openspec validate pojo-anemia-gap-audit --strict` valid 全通过；纯 CRLF、无临时文件残留。
- 如实登记：`openspec validate --changes --specs` 有 1 个**既有** failed
  （`fix-hero-auto-attack-and-relive` 的 overview Purpose placeholder，已提交历史 change，与本批无关）。
- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。
  3b 阵营组及批 4–7 仍开放。

### 批 3（3b）验证记录（2026-11-10）

- 口径：用户拍板「完整迁移」（design D6），排除「值对象原语放行」（重演 P1-5 制度化）。
- 实施：2 新增文件（`CampRelationService` / `CampRelationServiceTest`）+ 31 改动文件；
  `GameObjectCamp` 收敛纯值枚举、`GameUnit` 删 2 实例方法；生产 39 处调用点改静态直调、
  30 处 mock 桩改 `markEnemies`；门禁 KNOWN **12 -> 11**（移除 `GameObjectCamp.isEnemy` stale 登记）。
- C++ 核对：`CFunction::IfEnemy`（FBAll_Const.h:2935）/ `CSSGameObject::IfEnemy`（SSGameObject.cpp:118）
  为原型，发现奇偶分组 vs 不同即敌对的既有语义差异；本轮行为不变、不修，
  design 留【待确认】，归档时按 tasks 3.3 回写 `SceneServerAnalysis` 并另开 change。
- 回归（JDK 21）：D6 `clean test-compile` **BUILD SUCCESS**；定向 14 类 **134 / 0 / 0 / 0**；
  模块全量 **1094 / 0 / 0 / 0**（3a 基线 1091 + 新增 3）；全模块 `mvn test` **BUILD SUCCESS**。
  门禁负向验证（加回 stale 登记）如预期失败并精确报出方法名，恢复后基线绿。
- 静态校验：`spotless:check` / `checkstyle:check`（改动文件 0 新增 WARN）/ `git diff --check` /
  `openspec validate pojo-anemia-gap-audit --strict` valid 全通过；改动与新增 Java 文件纯 CRLF、
  文档纯 LF、无临时文件残留。
- 如实登记：`openspec validate --changes --specs` 报 **106 passed / 1 failed**，唯一 failed 是
  `fix-hero-auto-attack-and-relive` 的 overview Purpose placeholder（已提交的历史 change，与本批无关），
  留该 change 自行处理；本批不因此放宽或改他人 change。
- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。
  批 4–7 与 C++ 阵营语义【待确认】差异仍开放。

### 批 4 验证记录（2026-11-10）

- 口径：用户拍板「删除死代码」（design D7）。实测推翻 D2 定稿假设：4 方法生产零调用、
  4 字段零外部引用、C++ 无对应实现、`battle/spawn` 目录不存在、`ThreadLocalRandom` 回退被测试依赖。
- 实施：3 文件 / 201 行净删除（`NPC.java` 119、`NPCTest.java` 82、门禁 1 增 1 删）；
  删 4 字段 + 8 访问器 + 4 方法 + 构造器初始化 + 仅本组 import；门禁 KNOWN **11 -> 9**。
  `NPCTest.TestNPC` 的既有零调用结构不在本批范围，如实登记。
- 行为：生产零调用，production 行为零变化；`NPCTest` 删 2 个专门测掉落的 @Test（15 -> 13）。
- 回归（JDK 21）：D6 `clean test-compile` **BUILD SUCCESS**；定向 8 类 **77 / 0 / 0 / 0**；
  模块全量 **1092 / 0 / 0 / 0**（3b 基线 1094 - 2）；全模块 `mvn test` **BUILD SUCCESS**。
  门禁负向验证（加回已删方法登记）如预期失败并精确报出，恢复后基线绿。
- 静态校验：`spotless:check` / `checkstyle:check`（改动文件 0 新增 WARN）/ `git diff --check` /
  `openspec validate pojo-anemia-gap-audit --strict` valid 全通过；改动 Java 文件纯 CRLF、
  文档纯 LF、无临时文件残留。
- C++ 语义：纯 Java 死代码清理、无 C++ 语义变更，归档说明按 tasks 3.3 注明，不回写 SceneServerAnalysis。
- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。
  批 5–7 与批 3b 的 C++ 阵营语义【待确认】差异仍开放。

### 批 5a 验证记录（2026-11-10）

- 范围：用户拍板「本轮只做 GameObject 组」（design D8）；2.6 展开为 5a/5b/5c 子项，5b/5c 留后续。
- 实施：2 文件 / 3 行删除；`GameObject.setPosition` 删掉 `System.currentTimeMillis()` 一行
  （`lastUpdateTime` 已由 service 层维护、`getLastUpdateTime` 生产零调用、无测试依赖），
  零调用点改动；门禁 KNOWN **9 -> 8**，并删不再使用的 `GameObject` import。
- 行为：production 零变化；12 main / 122 test 调用点零改动、无 @Test 增删。
- 回归（JDK 21）：D6 `clean test-compile` **BUILD SUCCESS**；定向 7 类 **88 / 0 / 0 / 0**；
  模块全量 **1092 / 0 / 0 / 0**（批 4 基线持平）；全模块 `mvn test` **BUILD SUCCESS**。
  负向验证（临时把时间源加回 setPosition）如预期失败并精确报出未登记的充血方法，恢复后基线绿。
- 静态校验：`spotless:check` / `checkstyle:check`（改动文件 0 新增 WARN）/ `git diff --check` /
  `openspec validate pojo-anemia-gap-audit --strict` valid 全通过；改动 Java 文件纯 CRLF、
  文档纯 LF、无临时文件残留。
- C++ 语义：纯 Java 时间源净化、无 C++ 语义变更，归档说明按 tasks 3.3 注明，不回写 SceneServerAnalysis。
- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。
  批 5b NPC / 5c Hero、批 6 策略类、批 7 收尾仍开放。

### 批 5b 验证记录（2026-11-10）

- 口径：用户拍板「纠正盘点误报」（design D9）。实测 + 门禁判定模拟证实 5 个方法
  （getWmBornPos/setWmBornPos/getOccupyPath/setOccupyPath/setHoldNpcState）detected 全 false，
  3 项 KNOWN 为批 0 明确的 stale 登记；按更严规则逐方法复核为值对象原语 / 多字段 setter。
- 实施：**零生产代码改动**（`NPC.java` 与 HEAD 一致）；门禁 KNOWN **8 -> 5**（移除 NPC 3 项）
  并删不再使用的 `NPC` import；未新增任何放行登记项。
- 行为：production 零变化；12 生产 / 9 测试调用点零改动、无 @Test 增删。
- 回归（JDK 21）：D6 `clean test-compile` **BUILD SUCCESS**；定向 8 类 **55 / 0 / 0 / 0**；
  模块全量 **1092 / 0 / 0 / 0**（批 5a 基线持平）；全模块 `mvn test` **BUILD SUCCESS**。
  门禁基线绿实证 detected 不命中；负向验证（临时给 getOccupyPath 加时间源）如预期失败
  并精确报出未登记的充血方法，恢复后基线绿。
- 静态校验：`spotless:check` / `checkstyle:check`（改动文件 0 新增 WARN）/ `git diff --check` /
  `openspec validate pojo-anemia-gap-audit --strict` valid 全通过；门禁文件纯 CRLF、
  文档纯 LF、无临时文件残留。
- C++ 语义：无 Java 生产代码改动、无 C++ 语义变更，归档说明按 tasks 3.3 注明，不回写 SceneServerAnalysis。
- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。
  批 5c Hero、批 6 策略类、批 7 收尾仍开放。

### 批 5c-2 验证记录（2026-11-10）

- 范围：用户拍板「只做 Fury 组·去冗余时间源」（design D10）；2.6c 展开为 5c-1/5c-2 子项，5c-1 道具槽组留后续。
- 实施：2 文件 / 4 行删除；`Hero.setFuryState` 删 `System.currentTimeMillis()` 一块
  （service 3 处调用点已显式设 `furyRunStartTimeMillis`，生产行为不变），`setCurrentFuryValue`
  按误报纠正（生产零调用、方法保留）；门禁 KNOWN **5 -> 3**，`setGoodsSlot` 登记保留
  （门禁跨对象协作判定缺口留 5c-1 补），未新增任何放行登记项。
- C++ 对齐：`CSSHero::ChangeFuryState` 的 `m_tFuryMilsec = GetUTCMiliSecond()` 由
  service 传入 `currentTime` 承担，时间基准未变、无 C++ 语义变更。
- 回归（JDK 21）：D6 `clean test-compile` **BUILD SUCCESS**；定向 8 类 **145 / 0 / 0 / 0**
  （含全部 7 处 `setFuryRunState` 测试，无需补偿）；模块全量 **1092 / 0 / 0 / 0**（批 5b 基线持平）；
  全模块 `mvn test` **BUILD SUCCESS**。负向验证（时间源加回 setFuryState）如预期失败
  并精确报出未登记的充血方法，恢复后基线绿。
- 静态校验：`spotless:check` / `checkstyle:check`（改动文件 0 新增 WARN）/ `git diff --check` /
  `openspec validate pojo-anemia-gap-audit --strict` valid 全通过；改动 Java 文件纯 CRLF、
  文档纯 LF、无临时文件残留。
- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。
  批 5c-1 道具槽组、批 6 策略类、批 7 收尾仍开放。

### 批 5c-1 验证记录（2026-11-10）

- 范围：用户拍板「静态规则 service 全迁 + 补门禁」（design D11）；2.6 / 2.6c / 2.6c-1 全部勾选，
  批 5 完整闭环。
- 实施：新增 `HeroGoodsSlotService`（6 静态重载 + 2 helper），`Hero` 删 65 行；21 处调用点
  （3 生产 + 18 测试）改静态直调；门禁 KNOWN 销 2 项 + 登记 2 项真实跨对象协作缺口、
  D1 Hero 移除 2 helper、`hasBusinessFeature` 补跨对象协作判定。
- 实施纠错：原拟 `GameUnit.setAttackSpeed` 补 D1 登记，实测 `d1AllowedMethods...` 禁止 set 前缀
  → 经用户拍板改登记 KNOWN 缺口，D1 恢复原样、门禁断言零放宽（design D11 如实登记）。
- 行为：逐句迁移，production 行为不变；`getGoodsNotifyCountAt` / `setAbsorbSlot` 方法保留。
- 回归（JDK 21）：D6 `clean test-compile` **BUILD SUCCESS**（首次同包 import 被 spotless 拦下，
  删除后通过）；定向 8 类 **144 / 0 / 0 / 0**；模块全量 **1092 / 0 / 0 / 0**（批 5c-2 基线持平）；
  全模块 `mvn test` **BUILD SUCCESS**。负向验证（移除 setAttackSpeed 登记）如预期失败
  并精确报出，恢复后基线绿。
- 静态校验：`spotless:check` / `checkstyle:check`（改动文件 0 新增 WARN）/ `git diff --check` /
  `openspec validate pojo-anemia-gap-audit --strict` valid 全通过；改动 Java 文件纯 CRLF、
  文档纯 LF、无临时文件残留；全库残留复核归零、21 处静态调用全覆盖。
- C++ 语义：无 C++ 语义变更，归档说明按 tasks 3.3 注明，不回写 SceneServerAnalysis。
- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。
  批 6 策略类、批 7 收尾、以及新登记的 GameUnit.setAttackSpeed / NPC.isSoldier 缺口仍开放。

### 批 6 验证记录（2026-11-10）

- 范围：用户拍板「重新判层为 service」（design D12）；实测确认 `DefaultHatePolicy`
  是无状态策略对象、被错判为 pojo，`getHateLevel` 真违规（57 行 / 14 if / control≥6）、
  有生产调用链与 C++ `CSSGameUnit::GetHateLevel` 对应，非死代码。
- 实施：2 文件 / 2 行改动；`DefaultHatePolicy` 的 `implements InBattlePojo` →
  `InBattleService`（含 import），类与策略体原地保留、C++ 注释不变、零调用点改动；
  门禁 KNOWN **3 -> 2** 并删未用 import。
- 行为：production 零变化；判层后类归入 service 组、不再被 pojo 门禁扫描。
- 回归（JDK 21）：D6 `clean test-compile` **BUILD SUCCESS**；定向 6 类 **120 / 0 / 0 / 0**；
  模块全量 **1092 / 0 / 0 / 0**（批 5c-1 基线持平）；全模块 `mvn test` **BUILD SUCCESS**。
  负向验证（临时改回 InBattlePojo）如预期失败并精确报出未登记充血方法，恢复后基线绿。
- 静态校验：`spotless:check` / `checkstyle:check`（改动文件 0 新增 WARN）/ `git diff --check` /
  `openspec validate pojo-anemia-gap-audit --strict` valid 全通过；改动 Java 文件纯 CRLF、
  文档纯 LF、无临时文件残留。
- C++ 语义：零逻辑改动、无 C++ 语义变更，归档说明按 tasks 3.3 注明，不回写 SceneServerAnalysis。
- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。
  批 7 收尾/归档与两项跨对象协作缺口仍开放。

### 批 7 收尾归档验证记录（2026-11-10）

- 范围：用户拍板「完整收尾归档」（design D13）；2.8 / 2.9 / 3.1 / 3.2 / 3.3 全部勾选，change 归档。
- 实施：迁移 2 项 KNOWN 缺口（`GameUnit.setAttackSpeed` 通知移 service / `NPC.isSoldier`
  改 `NpcAiKindService` 静态判定）使 KNOWN 归零；6 + 3 处调用点全覆盖、行为等价；
  按 D3 收敛 `battle-pojo-anemia` req1 例外表述；按移植文档沉淀规则派 doc-syncer 回写
  SceneServerAnalysis（details/10、00 索引、08 §23、03/04/06 附录，3 处【待确认】），主 agent 复核。
- 回归（JDK 21）：D6 `clean test-compile` **BUILD SUCCESS**；定向 8 类 **139 / 0 / 0 / 0**
  （含攻速时序与 isSoldier 判定断言）；模块全量 **1092 / 0 / 0 / 0**；全模块 `mvn test` **BUILD SUCCESS**。
  负向验证（通知加回 setAttackSpeed）如预期失败并精确报出，恢复后基线绿。
- 静态校验：`spotless:check` / `checkstyle:check` / `git diff --check` /
  `openspec validate pojo-anemia-gap-audit --strict` valid 全通过；Java 纯 CRLF、文档按各自行尾保持、
  无临时文件残留。
- 归档：`openspec archive pojo-anemia-gap-audit` 同步 `battle-pojo-anemia-gap-closure` 主 spec
  并移入 `openspec/changes/archive/`；归档生成的 Purpose placeholder 已手动补全并复验 `--specs`。
- C++ 语义：无 C++ 语义变更；全部核对结论已回写 SceneServerAnalysis，
  规则 3 的「归档前确认文档已提交」由同一批 commit 满足。
- 提交：见归档 commit 的本地 hash（**未 push，由用户推送**）。
