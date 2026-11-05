## 1. 考古与分组定稿

- [x] 1.1 全量统计 87 个声明 / 81 个方法名的生产使用点，按能力域定稿 8 组
      （81 / 81 全覆盖、无遗漏无跨组重复）；分组表、8 处重复声明分布、零调用方法
      （`getSkillFactory`）、9 类跨边界方法归属理由均写入 `design.md` 的「1.1 能力域分组定稿」；
      脚本 `target/split_ctx_groups.py` 校验通过；Open Questions 同步更新
- [x] 1.2 复核 8 个方法名 / 11 个声明行：三处签名（聚合契约 / 继承契约 / `BattleSession` public 实现）
      全部一一对应；`sendMsgToAllWatcher` 4 个重载在 `BattleOutboundGateway` 完整存在、
      `getAllUnits` 的类型写法等价、`BattleSession` 直接 implements 三个契约，
      删除零风险且调用方零改动；结论与排除的风险点写入 `design.md` 的「1.2 重复声明复核」

## 2. 定义能力域窄接口（落点 `battle/world/`）

- [x] 2.1 新增 8 个能力域窄接口（`BattleConfigLookup` / `BattleNotifyGateway` /
      `BattleUnitSpaceLookup` / `BattlePlayerIntentLookup` / `BattleEffectChainAccess` /
      `BattleIdentityAccess` / `BattleGuideAccess` / `BattleLifecycleAccess`），
      组 2/3/4 分别 extends 三个既有契约；`BattleSession` 加 implements（零新增实现）；
      复核更正 1.1 遗漏的 5 个多行声明方法，78/78 全覆盖、7 组重载不丢失；
      `mvn -pl scene-server test-compile` BUILD SUCCESS
- [x] 2.2 从 `battle/world/BattleUnitContext.java` 删除 8 个方法名 / 11 个声明行
      （含 `sendMsgToAllWatcher` 4 个重载）；spotless 清理未用 `Message` import、压缩连续空行；
      全模块 `mvn test` BUILD SUCCESS（scene-server 1053、0 error）实证调用方零改动；
      聚合契约仍保留其余自有声明，「纯继承组合」是 4.1 的目标，不在本步完成
- [x] 2.3 新增 `BattleUnitContextContractTest`（5 个用例，反射比对方法签名）：
      `BattleSession` 实现 8 个窄接口、窄接口 + 3 个父契约覆盖聚合契约全部方法、
      聚合契约自有声明全有归属、无重复声明、窄接口之间不重叠；定向 5/5 通过
- [x] 2.4 `mvn -pl scene-server -Dtest=BattleUnitContextContractTest test` 5/5 BUILD SUCCESS；
      全模块 `mvn test` BUILD SUCCESS（scene-server 1058、0 error）；
      checkstyle 本次文件无新增 WARN；`openspec validate --changes` 13/13

## 3. 分批收窄调用方（落点跟随被改类，每批跑定向测试）

- [x] 3.1 `ai/` 与 `ai/robot/`：调研 23 个引用文件，10 个单组收窄为
      `BattleIdentityAccess`(6) / `BattleUnitSpaceLookup`(3) / `BattlePlayerIntentLookup`(1)；
      13 个跨组因 Java 无交集类型暂留聚合契约（已登记，后续批次处理）；
      `RobotBtUtil.nowMillis` 参数收窄为 `BattleIdentityAccess`；
      前置让 `BattleUnitContext` 退化为纯继承组合（extends 8 个窄接口、零自有声明）；
      定向 17/17（含契约测试 5）、全模块 `mvn test` BUILD SUCCESS（1058、0 error）
- [x] 3.2 `battle/`：调研 28 文件，收窄 9 个单组（identity 4 / space 3 / notify 1 / cfg 1），
      `HatePolicy` 接口与 `DefaultHatePolicy` 同步改；回退 `BattleEffectManager`
      （经 `SkillEffect.bindBattleSession` 间接依赖聚合契约）；跳过实现类 / 契约本身，
      其余 15 个跨组保留并登记；定向 34/34（含契约测试 5）、
      全模块 `mvn test` BUILD SUCCESS（1058、0 error）
- [x] 3.3 五个目录共 20 文件，收窄 3 个单组局部变量
      （`HealEffect` → `BattleUnitSpaceLookup`；`SwitchEffect` / `BuffInstance` → `BattleEffectChainAccess`）；
      17 个因契约提供方 / 继承基类 / 跨组保留并登记；
      定向 102/102（含契约测试 5）、全模块 `mvn test` BUILD SUCCESS（1058、0 error）
- [x] 3.4 `sight/` `config/` `damage/`：调研 4 文件，收窄 1 个
      （`CommonWildMonsterConfigManager.applyToSession` 参数 → `BattleLifecycleAccess`）；
      3 个登记保留（`SightContext` 契约提供方、`DamageCalculator` / `RangeSightObject` 跨组）；
      sight 定向 77/77
- [x] 3.5 复核：`BattleAssembler` 0 处 `BattleUnitContext`（用 `BattleSession` 具体类装配）、
      `BattleSession` 仅 implements 声明与 Javadoc 引用，无字段 / 构造参数遗漏；
      全库剩余 52 个引用均为已登记项，清单写入 `design.md`

## 4. 聚合契约收敛

- [x] 4.1 全量 grep `BattleUnitContext` 残留调用点（聚合契约已在 3.1 前置退化为
      纯组合标记，本步不再评估删 / 留），重点评估 13 个 ai 跨组调用方与后续批次
      是否进一步拆分，结论写入 `design.md`
- [x] 4.2 复核无循环依赖、无新增 `getInstance()` / 手写单例 / 裸虚拟线程

## 5. 验证

- [x] 5.1 每批命令前置 JDK 21：
      `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
- [x] 5.2 全模块 `mvn test`
- [x] 5.3 `mvn -pl scene-server spotless:apply` → `spotless:check`；
      `mvn checkstyle:check` 本次改动文件无新增 WARN
- [x] 5.4 `openspec validate split-battle-unit-context --strict` 与 `openspec validate --changes` 通过

## 6. 收尾

- [x] 6.1 勾选 tasks、同步主 spec、归档（纯重构无 C++ 语义变更，归档说明注明不同步 SceneServerAnalysis）
- [x] 6.2 本地提交（不 push）
