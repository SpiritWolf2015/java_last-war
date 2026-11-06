## 1. 调研与决策定稿

- [x] 1.1 全量固化 52 个残留文件的能力域清单（按跨组数 0/1/2/3/4/5/6/7 分组），
      写入 `design.md` 的「1.1 调研定稿」，脚本 `target/refine_1_1_full.py` 可重跑；
      分类结论：7 个契约提供方 / 实现类 / 纯声明、2 个单组
      （`BattleEffectManager` identity / `SkillEffect` effect，D2/D3 目标）、
      43 个跨组消费方（D1 分批收窄对象）
- [x] 1.2 四维复核 `getSkillFactory`：生产调用 0 处、测试仅 1 处隔离断言方法引用、
      全限定名字符串 0 处、反射 0 处；`BattleSkillFactory` 本身被
      `UnitRegistry` / `SkillManager` 真实使用；结论「删除 getter
      （接口声明 + `BattleSession` getter / 字段 / 赋值），保留工厂与注入链」，
      测试断言调整移交 2.2；结论写入 `design.md` 的「1.2 复核结论」
- [x] 1.3 统计 `submitMessage` 20 处调用（main 16 / test 4），14 个文件含该调用；
      独立成第 9 组后 54 文件组数不变、3 文件 +1（含 1 个实现类本身），总组数 147→150，
      不触发 D4 回退；11 个 ai 节点由 10 方法接口精确收窄到 2 方法接口；
      结论「独立成第 9 组」写入 `design.md`
- [x] 1.4 复核：仅 `FlyEffect` 调 `resolveBattleSession()`（3 处），4 个子类持有
      `BattleUnitContext` 字段；`bindBattleSession` 生产 1 处 / 测试 2 处（测试传
      `RecordingSession extends BattleSession`）；最小改法定为「`BattleEffectManager`
      收窄为 `BattleIdentityAccess` + 删除生产 `bindBattleSession` 调用 + 保留方法供测试」，
      待验证点与妥协方案写入 `design.md`

## 2. 零调用方法清理（落点 `battle/world/`、`battle/manager/`）

- [x] 2.1 按 1.2 结论移除 `getSkillFactory`：接口声明、`BattleSession` getter / 字段 /
      赋值 / 孤立 Javadoc 全删；保留 `BattleAssembler.skillFactory` 与工厂注入链；
      全库字样归零；压缩删除留下的连续空行
- [x] 2.2 `BattleConcurrentLifecycleTest` 移除 `"SkillFactory"` 断言行，其余 3 条工厂断言保留
- [x] 2.3 定向 8/8（契约测试 5 + 生命周期测试 3）；全模块 `mvn test` BUILD SUCCESS
      （scene-server 1058、0 error）；checkstyle 无新增 WARN；validate --changes 13/13

## 3. 消息边界独立成第 9 组（落点 `battle/world/`）

- [x] 3.1 新增 `BattleMessageGateway`（2 个 `submitMessage` 重载 + `ChannelHandlerContext` import），
      从 `BattleIdentityAccess` 移除两个重载 / netty import / 改 Javadoc；
      连带把 4 个只调 `submitMessage` 的 ai 节点收窄为新接口，
      `RobotBuyItemAction.nowMillis` 改走 `sessionOf(unit)` 传参（编译通过）
- [x] 3.2 `BattleUnitContext` extends 9 个窄接口（含 `BattleMessageGateway`）；`BattleSession` 增加 implements 与 import
- [x] 3.3 `BattleUnitContextContractTest` 的 `CAPABILITY_INTERFACES` 加入第 9 个接口，
      3 处 DisplayName / 类级 Javadoc「8 个」改「9 个」；5 个用例全过，
      「9 个窄接口之间不重复声明」锁住 `submitMessage` 已从 identity 移出
- [x] 3.4 定向 53/53（契约 5 + `AIControllerNpcStrategyTest` 10 +
      `RobotHighFreqNodesSemanticTest` 38）；全模块 `mvn test` BUILD SUCCESS
      （scene-server 1058、0 error）；checkstyle 无新增 WARN、`openspec validate --changes` 13/13

## 4. 继承体系回补（落点 `battle/effect/`、`skill/`）

- [x] 4.1 `BattleEffectManager` 收窄为 `BattleIdentityAccess`（import / 字段 / 构造），
      删除 `addEffect` 里的绑定调用；绑定职责上移到 `BattleSession.addEffect`
      （`effect.bindBattleSession(this)`，行为严格等价、不依赖 caster 有 session）；
      `BattleAssembler` 无需改；`SkillEffect` 基类与 8 个子类不变；3.2 回退解除
- [x] 4.2 定向 80/80（`FlyEffectTest` 13/13 证明 `resolveBattleSession` 回退链行为不变）；
      全模块 `mvn test` BUILD SUCCESS（1058、0 error）；checkstyle 无新增 WARN；
      `BattleEffectManagerTest` 传 null 仍兼容
- [x] 4.3 登记后续候选：`SkillEffect.resolveBattleSession()` 返回 `BattleUnitContext`，
      `FlyEffect` / `LeadingEffect` / `LinkEffect` / `RangeEffect` 各持有该字段，共 5 处
      全能力视图依赖；按 D2 不在本 change 重写子类体系，结论写入 `design.md`

## 5. 跨组消费方分批收窄（落点跟随被改类，每批跑定向测试）

- [x] 5.1 2 组消费方：按 9 组口径重新调研并纠正 1.1 的统计口径（只看 `session.` 调用），
      分 3 子批收窄 **18 个文件**（单组 9 + D1 多字段 3 + 多局部变量 6）；
      `BattleAssembler` / `BattleEffectFactory` / 测试 8 处构造同步；
      4 处工具方法间接依赖改传原始 session 来源；13 处 LineLength 折行；
      6 个登记保留（SightContext / LeadingEffect / LinkEffect / BuffManager /
      DamageCalculator / DamageEffect + RobotMoveByPathAction 局部变量）写入 `design.md`
      并作为后续候选；定向 201/201、全模块 BUILD SUCCESS（1058）、
      checkstyle 无新增 WARN、`openspec validate --changes` 13/13、BUC 残留 51→36
- [x] 5.2 3 组消费方：按 9 组口径 + 只统计 BUC 变量调用重新调研，当前 8 个；
      分 3 子批收窄 **5 个文件**（`RobotBtUtil` 局部变量单组、
      `BattleEffectChainService` / `BattleGoodsRuleService` / `PassiveSkillManager`
      的 D1 多字段、`TargetSelectionService` 按方法参数拆 3 参）；
      连带收窄 `BattleEffectFactory.createPassiveSkillInstance` 参数；
      `BattleAssembler` 3 处 + 测试构造/调用 9 处同步；
      3 个登记保留（`SightSystem` 大文件 / `RobotPathRuntimeSupport` 参数连锁 /
      `FlyEffect` 继承体系）写入 `design.md`；8 处 LineLength 折行；
      定向 218/218、全模块 BUILD SUCCESS（1058）、checkstyle 无新增 WARN、
      `openspec validate --changes` 13/13、BUC 残留 36→32
- [x] 5.3 4 组及以上：按 9 组口径重新调研，当前 9 个；评估「4+ 组拆多字段收益递减」后
      收窄 **3 个**（`BattleGuideEventService` / `BattleWorldLifecycleService` /
      `BattleUnitEventBridgeService`，后者补 `BattleIdentityAccess` 字段供
      `checkBaseDestroyed` 注入）；`BattleAssembler` 3 处 + 测试构造 6 处同步；
      6 个登记保留（`BattleSpawnSystem` / `BattleMapNpcManager` /
      `BattleUnitTickSystem` / `GameUnit` / `Skill` / `SkillEffectFactory`）
      按 tasks 允许条款写明理由并写入 `design.md`；3 处 LineLength 折行；
      定向 60/60、全模块 BUILD SUCCESS（1058）、checkstyle 无新增 WARN、
      `openspec validate --changes` 13/13、BUC 残留 32→29
- [x] 5.4 复核：`BattleAssembler` 46 个 public 字段（36 装配 + 10 构造注入配置）
      无遗漏；8 个收窄 service 的「窄接口字段数 = 装配 session 参数数」逐一核对一致；
      全库 BUC 残留 main 28 / test 1（契约测试合理引用）并按目录与组数分组；
      汇总 4.3/5.1/5.2/5.3 的统一后续候选清单（6 类，含 5.4 新发现的 1/2 组范围外残留）
      写入 `design.md`；顺带修复 `PassiveSkillManager` 过时注释使残留 29→28；
      全模块 `mvn test` BUILD SUCCESS（1058）、checkstyle 无新增 WARN、
      `openspec validate --changes` 13/13

## 6. 验证

- [x] 6.1 每个批次命令前置 JDK 21 覆盖；归档复核实测 `openjdk version "21.0.12"`
- [x] 6.2 全模块 `mvn test` BUILD SUCCESS（scene-server 1058、common 70 / gate 2 /
      login 3 / central 130 / balance 2，全部 0 失败 0 错误）；各批次定向测试另见 `design.md`
- [x] 6.3 `spotless:apply` → `spotless:check` 通过；`checkstyle` 本次改动文件无新增 WARN
      （`[WARN]` 12 为存量）；累计折行修复 24 处 `LineLength`
- [x] 6.4 `openspec validate --strict` valid；`--changes` 13/13（归档前）、12/12（归档后）；
      合规复核：接口 extends 无环、getInstance / 手写单例 0 处、裸虚拟线程仅规则例外

## 7. 收尾

- [x] 7.1 tasks 全部勾选（24/24）；同步主规格
      `openspec/specs/battle-context-residual-refinement/spec.md`（3 Requirement / 6 Scenario，
      除首行外与 delta 逐字一致）；归档至
      `openspec/changes/archive/2026-11-06-refine-battle-context-contracts/`；
      纯重构无 C++ 语义变更，不同步 SceneServerAnalysis
- [x] 7.2 本地提交（不 push，由程序员自行推送）
