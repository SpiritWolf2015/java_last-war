## 1. 调研与分组定稿

- [ ] 1.1 全量固化 28 个残留文件的清单（永久保留 10 / 可收窄 18），按文件形态
      （字段 / 构造参数 / 局部变量 / 方法参数 / 返回类型）与能力域调用量分组，写入 `design.md`
- [ ] 1.2 复核 10 个永久保留点的理由（契约本身 / `BattleSession` / `GameUnit.getSession()` /
      `SightContext` / `BattleUnitFactory` / `Hero`·`NPC` 构造参数 / `RobotBtUtil.sessionOf` /
      `SkillEffect` 基类契约 / `UnitRegistry` Javadoc），显式标注不收窄，登记到 `design.md`
- [ ] 1.3 复核 18 个可收窄文件的方法调用清单与工具方法间接依赖，按 D1 定稿 6 个批次的文件清单

## 2. 小文件先行：1·2 组残留与局部变量（落点跟随被改类，每批跑定向测试）

- [ ] 2.1 `effect/DamageEffect.java`、`buff/BuffManager.java`、`damage/DamageCalculator.java`、
      `ai/robot/RobotMoveByPathAction.java`：局部变量跨组，按「多窄接口局部变量」收窄
- [ ] 2.2 `skill/SkillManager.java`、`ai/robot/RobotUseSkillAction.java`、
      `battle/combat/HeroAutoAttackSupport.java`：1·2 组残留，字段 / 局部变量 / 方法参数分别收窄
- [ ] 2.3 跑 `mvn -pl scene-server "-Dtest=RangeEffectTest,DamageCalculatorTest,BuffManagerTest,GameUnitTest" test`
      （按实际测试类名调整）

## 3. 继承体系字段收窄（落点 `effect/`）

- [ ] 3.1 `effect/FlyEffect.java` / `LeadingEffect.java` / `LinkEffect.java` / `RangeEffect.java`：
      `private transient BattleUnitContext session` 拆为多个窄接口字段，各自由 `resolveBattleSession()` 赋值
- [ ] 3.2 复核 `SkillEffect` 基类 `boundSession` / `bindBattleSession` / `resolveBattleSession` 保持不变，
      8 个子类编译与行为不变
- [ ] 3.3 跑 `mvn -pl scene-server "-Dtest=FlyEffectTest,RangeEffectTest,LinkEffectTest,LeadingEffectTest" test`

## 4. 运行时对象收窄（落点 `skill/`）

- [ ] 4.1 `skill/Skill.java`：6 处局部变量按各自方法的能力域分别收窄
- [ ] 4.2 `skill/SkillEffectFactory.java`：16 处 BUC 字样（含多个方法参数）按方法签名逐个收窄，
      禁止整文件替换
- [ ] 4.3 跑 `mvn -pl scene-server "-Dtest=SkillManagerTest,SkillEffectFactoryTest,PassiveSkillSystemTest" test`

## 5. 跨组字段类收窄（落点 `battle/system/`、`ai/robot/`）

- [ ] 5.1 `battle/system/BattleUnitTickSystem.java`、`battle/manager/BattleMapNpcManager.java`：
      字段 + 构造参数按 D3 拆为多个窄接口，`BattleAssembler` 传参同步
- [ ] 5.2 `ai/robot/RobotPathRuntimeSupport.java`：7 个静态方法参数连锁，按各方法实际能力域收窄，
      同步 `RobotMoveByPathAction` 调用点
- [ ] 5.3 跑 `mvn -pl scene-server "-Dtest=BattleUnitTickSystemTickTest,StaticBuildingSpawnTest,SolderWaveSpawnTest" test`

## 6. 两个大文件逐段替换（每批跑 sight / spawn 回归）

- [ ] 6.1 `battle/system/SightSystem.java`（39 处调用、2700+ 行）：按方法组逐段收窄，
      每段跑 `mvn -pl scene-server "-Dtest=Sight*Test" test`
- [ ] 6.2 `battle/system/BattleSpawnSystem.java`（40 处调用、6 组）：按方法组逐段收窄，
      每段跑 `mvn -pl scene-server "-Dtest=SolderWaveSpawnTest,SolderBornHpAndMoveTest,BattleSpawnSystemDependencyTest" test`
- [ ] 6.3 复核 `BattleAssembler` 装配参数与全库 `BattleUnitContext` 残留数（目标：仅 10 个永久保留文件）

## 7. 验证

- [ ] 7.1 每批命令前置 JDK 21：
      `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
- [ ] 7.2 全模块 `mvn test`
- [ ] 7.3 `mvn -pl scene-server spotless:apply` → `spotless:check`；
      `mvn checkstyle:check` 本次改动文件无新增 WARN
- [ ] 7.4 复核接口 `extends` 无环、无 `getInstance()` / 手写单例 / 裸虚拟线程；
      `BattleUnitContextContractTest` 9 接口断言全过
- [ ] 7.5 `openspec validate finish-battle-context-narrowing --strict` 与 `openspec validate --changes` 通过

## 8. 收尾

- [ ] 8.1 勾选 tasks、同步主 spec、归档（纯重构无 C++ 语义变更，归档说明注明不同步 SceneServerAnalysis）
- [ ] 8.2 本地提交（不 push）
