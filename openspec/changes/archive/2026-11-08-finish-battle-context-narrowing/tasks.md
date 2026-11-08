## 1. 调研与分组定稿

- [x] 1.1 全量固化 28 个残留文件的清单（永久保留 10 / 可收窄 18），按文件形态
      （字段 / 构造参数 / 局部变量 / 方法参数 / 返回类型）与能力域调用量分组，写入 `design.md`
      —— design `Context` 第 3–35 行已固化分类表与 18 个可收窄文件降序清单；
      「28」为 2026-11-06 change 建立时快照，最终 15 个的构成见 D6 / D11 与 6.3
- [x] 1.2 复核 10 个永久保留点的理由（契约本身 / `BattleSession` / `GameUnit.getSession()` /
      `SightContext` / `BattleUnitFactory` / `Hero`·`NPC` 构造参数 / `RobotBtUtil.sessionOf` /
      `SkillEffect` 基类契约 / `UnitRegistry` Javadoc），显式标注不收窄，登记到 `design.md`
      —— design D5 逐点列明并列入 Non-Goals；6.1 另把 `SightSystem` 的 `SightContext`
      构造来源登记为「BUC 提供方边界」（见 D11）
- [x] 1.3 复核 18 个可收窄文件的方法调用清单与工具方法间接依赖，按 D1 定稿 6 个批次的文件清单
      —— D1 定 6 批顺序，D6–D11 逐批给出能力域映射表、间接依赖（工具方法参数链 /
      测试构造调用点 / `BattleAssembler` 装配）与实证结果；18 个文件全部收窄完成

## 2. 小文件先行：1·2 组残留与局部变量（落点跟随被改类，每批跑定向测试）

- [x] 2.1 4 个文件局部变量跨组收窄（见 design D6）：`DamageEffect` →
      `BattleEffectChainAccess` + `BattleUnitSpaceLookup`；`BuffManager` →
      `BattleEffectChainAccess` + `BattleIdentityAccess`；`DamageCalculator` →
      `BattleIdentityAccess` + `BattleUnitSpaceLookup`；`RobotMoveByPathAction` →
      `BattlePlayerIntentLookup` + `BattleIdentityAccess` + `BattleMessageGateway`，
      `selectInitialPathTarget` 按 D3 改传 `RobotBtUtil.sessionOf(unit)` 原始来源
- [x] 2.2 3 个文件字段 / 局部变量 / 方法参数收窄（见 design D6）：`SkillManager` →
      `BattleIdentityAccess`；`RobotUseSkillAction` → `BattleUnitLookup` + `BattleMessageGateway`；
      `HeroAutoAttackSupport` 三个方法参数 → `BattleConfigLookup` / `BattleUnitLookup` /
      `BattleUnitLookup` + `BattleConfigLookup` 双参数，同步 `BattleCombatAppService:269` 与
      `BattleUnitTickSystem:207` 两个调用点各多传一次同一 session
- [x] 2.3 定向回归 166 用例全绿（按实际类名调整）；模块全量 1086 / 0；全模块 9 模块 SUCCESS
- [x] 2.4 7 个文件零 `BattleUnitContext` 类型引用；全库引用文件数 32 → 25

## 3. 继承体系字段收窄（落点 `effect/`）

- [x] 3.1 4 个子类 `private transient BattleUnitContext session` 拆为多窄接口字段（见 design D7）：
      `FlyEffect` → 4 字段、`LeadingEffect` → 4 字段、`LinkEffect` → 2 字段、`RangeEffect` → 4 字段；
      各自由原赋值来源（`resolveBattleSession()` / `caster.getSession()`）赋值，懒加载块同步刷新所有字段
- [x] 3.2 `SkillEffect` 基类 `boundSession` / `bindBattleSession` / `resolveBattleSession` 未改
      （`git diff` 零输出），8 个子类编译与行为不变
- [x] 3.3 定向 56 用例全绿（含 4 个 Effect 子类测试 + 契约测试）；模块全量 1086 / 0；
      全模块 9 模块 SUCCESS
- [x] 3.4 4 个文件零 BUC 类型引用；全库引用文件数 25 → 21

## 4. 运行时对象收窄（落点 `skill/`）

- [x] 4.1 `Skill.java` 6 处局部变量按各自能力域收窄（见 design D8）：
      `BattleConfigLookup` / `BattleUnitSpaceLookup` + `BattleEffectChainAccess` /
      `BattleNotifyGateway` ×2 / `BattleOutboundGateway`
- [x] 4.2 `SkillEffectFactory.java` 16 处 BUC 字样按方法签名逐个收窄（见 design D8）：
      局部变量拆多窄接口变量、`resolveInstantMoveLanding` 参数改 `BattleUnitSpaceLookup`；
      `computeOppositeDir` / `triggerMoveEndChainInBegin` 两个未使用 session 参数直接删除
      并同步 3 个调用点；4 个 `s` 局部变量按能力域改类型
- [x] 4.3 定向 150 用例全绿（按实际类名调整，无 `SkillEffectFactoryTest`）；
      模块全量 1086 / 0；全模块 9 模块 SUCCESS
- [x] 4.4 2 个文件零 BUC 类型引用；全库引用文件数 21 → 19；6 处超长行折行后
      checkstyle 回到 12 条存量

## 5. 跨组字段类收窄（落点 `battle/system/`、`ai/robot/`）

- [x] 5.1 两个字段类按既有「多窄接口构造参数」模式收窄（见 design D9）：
      `BattleUnitTickSystem` 与 `BattleMapNpcManager` 各拆 6 字段 / 6 构造参数，
      `BattleAssembler` 两处构造各多传 6 次 session；`applyToSession` 第二参改传 `lifecycle` 字段
- [x] 5.2 `RobotPathRuntimeSupport` 7 个静态方法参数按实际能力域拆
      `identity` / `config` / `intent` 三个窄接口（见 design D9），调用链层层传递；
      `RobotMoveByPathAction` 补 `BattleConfigLookup config` 并改传 5 参；
      8 处测试构造调用点（含 `RecordingBattleUnitTickSystem.super(...)`）同步
- [x] 5.3 定向 67 用例全绿（按实际类名调整）；模块全量 1086 / 0；全模块 9 模块 SUCCESS
- [x] 5.4 3 个目标文件零 BUC 类型引用；全库引用文件数 19 → 16；1 处超长行折行后
      checkstyle 回到 12 条存量

## 6. 两个大文件逐段替换（每批跑 sight / spawn 回归）

- [x] 6.1 `battle/system/SightSystem.java`（36 处调用、2872 行）按 D4 / D11 逐段收窄，
      每段跑 sight 定向 109 / 0 / 0：
      - [x] 6.1.1 段 1：加 `outbound` / `identity` 窄接口字段（保留 BUC 字段保证中间可编译）、
            `SightNotifyService` 改传 `outbound`，替换广播组 18 处
      - [x] 6.1.2 段 2：替换 `playerView` 组 9 处 + `identity` 组 4 处 + 2 处判空；
            首版误用既有 `playerLookup` 字段暴露 2 failures + 1 error，补 `playerView = session` 修正
      - [x] 6.1.3 段 3：删 `session` 字段与赋值，零 `session.<call>` 残留，构造内局部 BUC
            仅供 `new SightContext`；22 处构造调用点 / 装配零改动
      - [x] 6.1.4 经用户确认：「构造签名保留 BUC 参数、调用全收窄」务实收口，
            `SightContext` 是 D5 永久保留文件、lambda 捕获本类字段无法外移（见 design D11）
- [x] 6.2 `BattleSpawnSystem`（41 处调用、6 组）按 D4 逐段收窄（见 design D10）：
      段 1 骨架 + `config`/`identity` 组 → 定向 15 / 0；段 2 `space`/`effectChain` 组
      → 定向 15 / 0；段 3 `outbound`/`guide` 组 + 删 BUC 字段 / 构造参数改 6 窄接口
      + `BattleAssembler` 与 9 处测试构造同步 → 定向 17 / 0；模块全量 1086 / 0
- [x] 6.3 复核 `BattleAssembler` 装配参数与全库 `BattleUnitContext` 残留数：
      本批构造签名未改、装配与 22 处构造调用点零改动（无需同步）；最终残留数 **15**，
      目标按 design D11 如实修正为「10 个 D5 永久保留 + `SightSystem` 的 SightContext
      构造来源 + 4 个 `battle-pojo-anemia` 新增 service / 窄接口（后两者仅 Javadoc 文本）」，
      SHALL NOT 静默记为「仅 10 个永久保留文件」

## 7. 验证

- [x] 7.1 每批命令前置 JDK 21：
      `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
      —— 6 批与本次收尾的所有 mvn 命令均按此前置执行
- [x] 7.2 全模块 `mvn test` —— 9 模块 SUCCESS；
      `mvn -pl scene-server test` 1086 / 0 / 0
- [x] 7.3 `mvn -pl scene-server spotless:apply` → `spotless:check` 通过；
      `mvn checkstyle:check` 12（scene-server）+ 2（central-server）条存量、零新增 WARN
- [x] 7.4 复核接口 `extends` 无环、无 `getInstance()` / 手写单例 / 裸虚拟线程；
      `BattleUnitContextContractTest` **12 个**能力域接口断言全过（定向 17 / 0 / 0）
      （原文「9 接口」为 change 建立时快照；`battle-pojo-anemia` 新增
      `BattleCombatAccess` / `BattleMovementAccess` / `BattleUnitBehaviorAccess` 后为 12；
      实证详见归档验证记录）
- [x] 7.5 `openspec validate finish-battle-context-narrowing --strict` 与 `openspec validate --changes` 通过
      （strict valid、`--changes` 13 passed / 0 failed）

## 8. 收尾

- [x] 8.1 勾选 tasks、同步主 spec、归档（纯重构无 C++ 语义变更，归档说明注明不同步 SceneServerAnalysis）
- [x] 8.2 本地提交（不 push）

## 验证记录（2026-11-07，第 1 批：小文件先行）

- **调研（design D6）**：实测全库 32 个文件引用 `BattleUnitContext`，比 change 建立时的 28 多 4 个
  （`battle-pojo-anemia` 新增的 2 个 service 与 2 个窄接口）；第 1 批 7 个文件均为局部变量 /
  方法参数，无字段 / 构造参数，按 D3 收窄到 9 个能力域接口与父契约 `BattleUnitLookup`。
- **2.1 实证**：4 个文件按「多窄接口局部变量」拆变量，`RobotPathRuntimeSupport.selectInitialPathTarget`
  仍属第 5 批（tasks 5.2），按 D3 改传 `RobotBtUtil.sessionOf(unit)` 原始来源、零签名改动。
- **2.2 实证**：`HeroAutoAttackSupport.processAutoAttack` 同时需要 `getSkillManager`（`BattleUnitLookup`）
  与 `getUnitConfig`/`getSkillConfig`（`BattleConfigLookup`），按 D3 拆为双窄接口参数；
  2 个调用点各多传一次同一 session（隐式转型成立，不改调用方字段，其字段收窄留第 5 批）。
- **残留**：7 个文件零 `BattleUnitContext` 类型引用（仅 `SkillManager` 一处过时 Javadoc 文本，
  已改为 `UnitRegistry.registerUnit`）；全库引用文件数 **32 → 25**。
- **定向 / 模块 / 全模块**：定向 `-Dtest=RangeEffectTest,DamageCalculatorTest,GameUnitTest,
  SkillManagerTest,HeroAutoAttackSupportTest,BuffRuleTest,SkillCastSwitchTest,
  RobotHighFreqNodesSemanticTest,BattleUnitContextContractTest,BattleLayerContractTest` →
  **166 / 0 / 0**；`mvn -pl scene-server test` → **1086 / 0 / 0**；全模块 9 模块 `SUCCESS`。
- **静态**：`spotless:apply` → `check` 通过、`git diff --check` 无错误；checkstyle 保持
  **12 条存量**（scene-server）+ 2 条（central-server 存量），零新增 WARN；
  9 个 Java 文件全 UTF-8 无 BOM / 纯 CRLF，2 个 md 纯 LF 无 BOM。
- **openspec**：`validate finish-battle-context-narrowing --strict` 通过；`--changes` 13 passed / 0 failed。
- **回写**：design 新增 D6（7 文件能力域映射与补充约束）；tasks 勾选 2.1–2.4 并追加本记录；
  1.x 全量清单定稿与 3–6 节批次仍留后续，change 保持活动不归档。
- **提交**：与 artifacts 同一批本地提交，未 push。

## 验证记录（2026-11-07，第 2 批：继承体系字段收窄）

- **调研（design D7）**：4 个子类各有 1 个 `private transient BattleUnitContext session` 字段，
  调用面覆盖 8 个能力域接口 / 父契约；`SkillEffect` 基类的 `boundSession` / `bindBattleSession` /
  `resolveBattleSession` 是 8 个子类共享入口，按 D2 明确不改。
- **3.1 实证**：按「多窄接口字段」拆为 4 / 4 / 2 / 4 个字段，各自由原赋值来源赋值；
  `FlyEffect:270` 与 `LeadingEffect:99` 两处懒加载块同步刷新所有字段；两处 BUC 局部变量
  （`FlyEffect` 与 `LinkEffect` 的 `s`）按 `BattleNotifyGateway` 收窄为 `notifier`。
- **3.2 实证**：`git diff -- skill/SkillEffect.java` 零输出（基类未改）；8 个子类 test-compile
  与全量测试均通过。
- **残留**：4 个文件零 `BattleUnitContext` 类型引用；全库引用文件数 **25 → 21**。
- **格式收口**：`RangeEffect` 一行因 `session` → `notifyGateway` 变长到 126 字符触发 1 条新增
  LineLength WARN，按「断在 `, ` 之后、续行 +4」折行后 checkstyle 回到 12 条存量。
- **定向 / 模块 / 全模块**：定向 `-Dtest=FlyEffectTest,RangeEffectTest,LinkEffectTest,
  LeadingEffectTest,EffectChainExpansionTest,EffectDependentStopOrderTest,
  BattleLayerContractTest,BattleUnitContextContractTest` → **56 / 0 / 0**；
  `mvn -pl scene-server test` → **1086 / 0 / 0**；全模块 9 模块 `SUCCESS`。
- **静态**：`spotless:apply` → `check` 通过、`git diff --check` 无错误；checkstyle 保持
  **12 条存量**（scene-server）+ 2 条（central-server 存量），零新增 WARN；
  4 个 Java 文件全 UTF-8 无 BOM / 纯 CRLF，2 个 md 纯 LF 无 BOM。
- **openspec**：`validate finish-battle-context-narrowing --strict` 通过；`--changes` 13 passed / 0 failed。
- **回写**：design 新增 D7（4 文件能力域映射、基类不变结论与补充约束）；
  tasks 勾选 3.1–3.4 并追加本记录；1.x 全量清单定稿与 4–6 节批次仍留后续，
  change 保持活动不归档。
- **提交**：与 artifacts 同一批本地提交，未 push。

## 验证记录（2026-11-07，第 3 批：运行时对象收窄）

- **调研（design D8）**：`Skill.java` 6 处 BUC 局部变量；`SkillEffectFactory.java` 16 处 BUC
  字样含 3 个方法参数与多个跨长代码块局部变量（SUMMON 261–390、ForceMove 469–610）。
- **4.1 实证**：`Skill.java` 6 处按能力域收窄，两张声明文本相同的作用域（836 / 922）
  一次替换成 `space` + `effectChain` 两变量，判空统一用 `space`；`Skill.java` 零 BUC 残留。
- **4.2 实证**：`computeOppositeDir(BattleUnitContext)` 与
  `triggerMoveEndChainInBegin(BattleUnitContext, long)` 的 session 参数经 grep 确认
  方法体零引用，按 D6 直接删除参数并同步 3 个调用点；`resolveInstantMoveLanding`
  参数收窄为 `BattleUnitSpaceLookup`；SUMMON 拆 5 个窄接口变量、ForceMove 拆 3 个；
  4 个 `s` 局部变量按 `BattleNotifyGateway` / `BattleUnitSpaceLookup` 改类型。
- **格式收口**：6 处因变量名变长触发的 121–124 字符行按「断在 `, ` 之后、续行 +4」折行，
  checkstyle 从 18 条（6 条新增）回到 12 条存量。
- **残留**：2 个文件零 `BattleUnitContext` 类型引用（仅日志字符串 `"no session"` 与
  2 条中性注释保留）；全库引用文件数 **21 → 19**。
- **定向 / 模块 / 全模块**：定向 `-Dtest=SkillManagerTest,PassiveSkillSystemTest,
  SkillCastSwitchTest,SkillMasterRemapTest,GameUnitTest,RangeEffectTest,FlyEffectTest,
  LinkEffectTest,LeadingEffectTest,EffectChainExpansionTest,EffectDependentStopOrderTest,
  BattleLayerContractTest,BattleUnitContextContractTest` → **150 / 0 / 0**；
  `mvn -pl scene-server test` → **1086 / 0 / 0**；全模块 9 模块 `SUCCESS`。
- **静态**：`spotless:apply` → `check` 通过、`git diff --check` 无错误；checkstyle 保持
  **12 条存量**（scene-server）+ 2 条（central-server 存量），零新增 WARN；
  2 个 Java 文件全 UTF-8 无 BOM / 纯 CRLF，2 个 md 纯 LF 无 BOM。
- **openspec**：`validate finish-battle-context-narrowing --strict` 通过；`--changes` 13 passed / 0 failed。
- **回写**：design 新增 D8（2 文件能力域映射、2 个死参数删除结论与补充约束）；
  tasks 勾选 4.1–4.4 并追加本记录；1.x 全量清单定稿与 5–6 节批次仍留后续，
  change 保持活动不归档。
- **提交**：与 artifacts 同一批本地提交，未 push。

## 验证记录（2026-11-07，第 4 批：跨组字段类收窄）

- **调研（design D9）**：确认项目既有「多窄接口构造参数 + BattleAssembler 多传 session」
  模式（`SkillStateSyncSystem` / `MovementSyncSystem`），本批对齐该模式；
  `BattleAssembler` 本身用 `BattleSession` 类型，不在 19 个 BUC 引用文件内。
- **5.1 实证**：`BattleUnitTickSystem` / `BattleMapNpcManager` 各拆 6 字段 / 6 构造参数；
  `BattleMapNpcManager` 的 `applyToSession(mapId, session)` 第二参按
  `BattleLifecycleAccess` 传 `lifecycle` 字段；`BattleAssembler` 两处构造各多传 6 次 session。
- **5.2 实证**：`RobotPathRuntimeSupport` 7 个静态方法参数按实际能力域拆
  `identity` / `config` / `intent`（`selectInitialPathTarget` 三个全用、`isAtHome` 只用 intent），
  `resolvePath(List, int)` 重载保持；`RobotMoveByPathAction` 补 `config` 变量并改传 5 参。
- **调用点同步**：8 处测试构造调用点多传 6 次 session；其中 1 处 `resolveNextNodeIndex`
  调用点（12 空格缩进）与 `RecordingBattleUnitTickSystem.super(...)` 旧签名由
  test-compile 暴露后补齐 —— 编译兜底再次生效。
- **残留**：3 个目标文件零 `BattleUnitContext` 类型引用；全库引用文件数 **19 → 16**。
- **格式收口**：`BattleUnitTickSystem:338` 一行 128 字符触发 1 条新增 LineLength WARN，
  折行后 checkstyle 回到 12 条存量。
- **定向 / 模块 / 全模块**：定向 `-Dtest=BattleUnitTickSystemTickTest,StaticBuildingSpawnTest,
  SolderWaveSpawnTest,SolderBornHpAndMoveTest,BattleSpawnSystemDependencyTest,
  BattleMapNpcManagerTest,BattleLayerContractTest,BattleUnitContextContractTest` →
  **67 / 0 / 0**；`mvn -pl scene-server test` → **1086 / 0 / 0**；全模块 9 模块 `SUCCESS`。
- **静态**：`spotless:apply` → `check` 通过、`git diff --check` 无错误；checkstyle 保持
  **12 条存量**（scene-server）+ 2 条（central-server 存量），零新增 WARN；
  8 个 Java 文件全 UTF-8 无 BOM / 纯 CRLF，2 个 md 纯 LF 无 BOM。
- **openspec**：`validate finish-battle-context-narrowing --strict` 通过；`--changes` 13 passed / 0 failed。
- **回写**：design 新增 D9（3 文件能力域映射、既有构造参数模式与调用点同步清单）；
  tasks 勾选 5.1–5.4 并追加本记录；1.x 全量清单定稿、第 6 节两个大文件与 7/8 节
  收尾仍留后续，change 保持活动不归档。
- **提交**：与 artifacts 同一批本地提交，未 push。

## 验证记录（2026-11-07，第 5 批：BattleSpawnSystem 逐段收窄）

- **调研（design D10）**：`BattleSpawnSystem` 1021 行、41 处 session 调用、9 处构造调用点；
  16 个方法按能力域归 6 个窄接口。按 D4「逐段替换、每段回归」拆 3 段，
  因 Java 编译原子性采用「先加窄接口字段并保留 BUC 字段 → 按组替换调用 → 最后收口删 BUC」
  的中间可编译形态。
- **段 1 实证**：加 6 个窄接口字段（构造时从 session 赋值，保留 BUC 字段与构造参数），
  按方法名替换 `config`（getAltarBornNpcConfig ×5 / getMapBaseConfig / getGuideBornNpcConfig /
  getUnitConfig）与 `identity`（getBattleId ×5 / nextSummonObjGuid ×4 / getMapId ×2 /
  getRandom）共 20 处 → spawn 定向 **15 / 0 / 0**。
- **段 2 实证**：替换 `space`（resetPos ×4 / registerUnit ×4 / nextStaticNpcObjGuid）
  与 `effectChain`（getUnitFactory ×4）共 13 处 → spawn 定向 **15 / 0 / 0**。
- **段 3 实证**：替换 `outbound`（notifyHeroInfoChanged / notifyAltarBSIco / notifyBornSoler）
  与 `guide`（supportsGuideBattleSpecialization）共 4 处；删除 BUC 字段、构造参数改为
  6 个窄接口、`BattleAssembler:159` 与 9 处测试构造（含
  `BattleSpawnSystemTickTest.RecordingBattleSpawnSystem.super(...)` 漏改由 test-compile
  暴露后补齐）各多传 6 次 session → spawn 定向 **17 / 0 / 0**。
- **残留**：`BattleSpawnSystem` 零 `BattleUnitContext` 类型引用；全库引用文件数 **16 → 15**
  （剩余 15 个含 6.1 `SightSystem` 与 14 个永久/其它保留文件）。
- **模块 / 全模块**：`mvn -pl scene-server test` → **1086 / 0 / 0**；全模块 9 模块 `SUCCESS`。
- **静态**：`spotless:apply` → `check` 通过、`git diff --check` 无错误；checkstyle 保持
  **12 条存量**（scene-server）+ 2 条（central-server 存量），零新增 WARN；
  6 个 Java 文件全 UTF-8 无 BOM / 纯 CRLF，2 个 md 纯 LF 无 BOM。
- **openspec**：`validate finish-battle-context-narrowing --strict` 通过；`--changes` 13 passed / 0 failed。
- **回写**：design 新增 D10 并补结果；tasks 勾选 6.2、把 6.3 拆为「本批装配复核已完成 /
  最终残留复核待 6.1」并追加本记录；6.1 `SightSystem`、1.x 全量清单定稿与 7/8 节
  收尾仍留后续，change 保持活动不归档。
- **提交**：与 artifacts 同一批本地提交，未 push。

## 验证记录（2026-11-07，第 6 批：SightSystem 逐段收窄）

- **调研（design D11）**：`SightSystem` 2872 行、22 处构造调用点、36 处 session 调用；
  发现 `SightContext` 构造首参必须是 `BattleUnitContext`（D5 永久保留文件，其 session 被
  `BuffSightObject` / `GameUnitSightAdapter` / `RangeSightObject` / `VirtualSightObject`
  4 个 sight 实现类使用，lambda `() -> lastTickNowMillis` 捕获本类字段无法外移），
  SightSystem 无法零 BUC 引用；经用户确认采用「构造签名保留 BUC 参数、删 session 字段、
  调用全收窄」务实收口，不改 D5 文件 / 装配拓扑 / 22 处调用点。
- **段 1 实证**：加 `outbound` / `identity` 字段（保留 BUC 字段与构造参数保证中间可编译）、
  `SightNotifyService` 改传 `outbound`、替换广播组 18 处（unicast 12 + outbound 6）
  → sight 定向 **109 / 0 / 0**。
- **段 2 实证**：替换 `playerLookup` 组 9 处 + `identity` 组 4 处 + 2 处判空；首版误把
  9 处改走既有 `playerLookup`（`session.getPlayerRegistry()`，测试里为 null / 未 stub）
  导致 2 failures + 1 error（`SendMsgToAllWatcherCallTest` NPE、
  `SightSystemTest.getObWatchers` expected 2 but was 0）；新增 `playerView = session`
  BUC 转型视图后回归 **109 / 0 / 0**；既有 `playerLookup.getPlayerToHeroObjGuidMap()`
  7 处保持不动。
- **段 3 实证**：删 `session` 字段与 `this.session = session;` 赋值，构造内局部 BUC 仅供
  `new SightContext(session, ...)`；零 `session.<call>` 残留、BUC 字段 0 / 构造参数 1
  → sight 定向 **109 / 0 / 0**。
- **残留**：全库 BUC 引用文件数仍为 **15**（10 个 D5 永久保留 + SightSystem 的 SightContext
  构造来源 + 4 个 `battle-pojo-anemia` 新增的 service / 窄接口，其中 2 个仅 Javadoc 文本，
  第 1 批 D6 已登记）；6.3 目标按 D11 如实修正，不静默记为「仅 10 个」。
- **定向 / 模块 / 全模块**：sight 定向 `-Dtest=SightSystemTest,SightSystemIntegrationTest,
  SightSystemDelaySendTest,SendMsgToAllWatcherCallTest,AddSightObjectCallTest,
  AddSightLightCallTest,AddChildSightObjectCallTest,AddUserToSightImmediateCheckTest,
  RemoveUserFromSightCallTest,RemoveUserFromSightTest,CssSightMgrDoSightDiffIntegrationTest,
  CssSightMgrExtraLightTest,CssSightSourceAdapterTest,BattleLayerContractTest,
  BattleUnitContextContractTest` 三段各 **109 / 0 / 0**；
  `mvn -pl scene-server test` → **1086 / 0 / 0**；全模块 9 模块 `SUCCESS`。
- **静态**：`spotless:apply` → `check` 通过、`git diff --check` 无错误；checkstyle 保持
  **12 条存量**（scene-server）+ 2 条（central-server 存量），零新增 WARN（本批无超长行）；
  1 个 Java 文件 UTF-8 无 BOM / 纯 CRLF，2 个 md 纯 LF 无 BOM。
- **openspec**：`validate finish-battle-context-narrowing --strict` 通过；`--changes` 13 passed / 0 failed。
- **回写**：design 新增 D11（SightContext 硬约束、3 字段同源映射、段 2 语义坑、6.3 目标
  修正）并补结果、Goals 加修正注记；tasks 勾选 6.1 / 6.3 并追加本记录；1.x 全量清单
  定稿与 7/8 节收尾仍留后续，change 保持活动不归档。
- **提交**：与 artifacts 同一批本地提交，未 push。

## 验证记录（2026-11-07，第 7/8 节收尾与归档）

- **1.x 复核**：design `Context` 第 3–35 行 28 文件分类表与 18 个可收窄文件降序清单、
  D5 十个永久保留点逐点理由、D1 六批顺序、D6–D11 逐批能力域映射与间接依赖均已落地；
  「28」「9 接口」为 2026-11-06 change 建立时快照，按实测在 1.1 / 7.4 / design 注记中校正。
- **7.4 架构门禁实证**：`BattleUnitContext` extends 12 个能力域窄接口、无接口反向 extends
  （无环）；`scene-server/src/main/java` 全库 `getInstance()` 0、手写单例 `INSTANCE` 0、
  `startVirtualThread(` 0；`Thread.ofVirtual()` 仅 1 处（`BattleActorRuntime.java:51`），
  属「虚拟线程使用规则」既有框架例外，非本 change 引入；
  `BattleUnitContextContractTest` 12 接口断言全过（契约定向 17 / 0 / 0）。
- **7.2 / 7.3 / 7.5 门禁**：契约定向 17 / 0 / 0；`mvn -pl scene-server test` 1086 / 0 / 0；
  全模块 9 模块 SUCCESS；`spotless:check` 通过；checkstyle 12（scene-server）+ 2
  （central-server）条存量、零新增 WARN；`git diff --check` 无错误；
  `openspec validate finish-battle-context-narrowing --strict` 通过、`--changes` 13 / 0。
- **编码**：本批仅 2 个 md 改动，均纯 LF / UTF-8 无 BOM；全 change 各批 Java 文件均
  UTF-8 无 BOM / 纯 CRLF。
- **8.1 归档说明**：纯 Java 重构，未改动任何战斗语义、协议、数值、C++ 对齐结论与线程模型；
  按「移植文档沉淀规则」第 4 节，不涉及 C++ 语义移植，**不适用 SceneServerAnalysis 回写**
  （details / 08 对照表 / 00 索引 / 01–07 主文档均不改动，不派 doc-syncer）。
- **主 spec**：归档生成 `openspec/specs/battle-context-residual-closure/spec.md`，
  archive 默认的 TBD Purpose 已补为真实描述。
- **8.2 提交**：与 artifacts 同一批本地提交，未 push。
