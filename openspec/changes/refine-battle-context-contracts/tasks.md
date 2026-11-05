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

- [ ] 4.1 按 1.4 结论调整 `SkillEffect.bindBattleSession` 与 `BattleEffectManager` 的依赖，解除 3.2 回退
- [ ] 4.2 复核 `FlyEffect` 等子类编译与行为不变，跑 effect / skill 定向测试集
- [ ] 4.3 若子类体系需彻底拆分，登记为后续候选 change，不在本 change 静默放过

## 5. 跨组消费方分批收窄（落点跟随被改类，每批跑定向测试）

- [ ] 5.1 2 组文件（24 个）：按 D1 拆为多个窄接口字段 / 构造参数，`BattleAssembler` 传参同步
- [ ] 5.2 3 组文件（10 个）：同上，逐批跑定向测试
- [ ] 5.3 4 组及以上文件（12 个）：同上；若某文件拆分收益过低，登记理由并保留
- [ ] 5.4 复核 `battle/di/BattleAssembler.java` 装配参数与全库 `BattleUnitContext` 残留数

## 6. 验证

- [ ] 6.1 每批命令前置 JDK 21：
      `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
- [ ] 6.2 全模块 `mvn test`
- [ ] 6.3 `mvn -pl scene-server spotless:apply` → `spotless:check`；
      `mvn checkstyle:check` 本次改动文件无新增 WARN
- [ ] 6.4 `openspec validate refine-battle-context-contracts --strict` 与 `openspec validate --changes` 通过

## 7. 收尾

- [ ] 7.1 勾选 tasks、同步主 spec、归档（纯重构无 C++ 语义变更，归档说明注明不同步 SceneServerAnalysis）
- [ ] 7.2 本地提交（不 push）
