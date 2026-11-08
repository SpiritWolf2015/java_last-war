## 1. 全库实测与子批划分（调研，不改生产代码）

- [x] 1.1 以**文件名**为权威类名重做全库实测：`scene-server` 374 个生产类型，
      74 个已声明四层契约（controller 3 + 23 间接、service 39、dao 2、pojo 7），
      300 个未声明；剔除既有边界个案约 80 个，得约 220 个待归类战斗内实现类
      —— 首次统计误把 `SightType.java` 报成 `ESightType`（Javadoc 文本误匹配），
      已用文件名口径复核更正，design `Context` 记录口径与更正说明
- [x] 1.2 按能力域拆 5 个子批并写入 proposal / design：A sight 18、B 空间/移动/道具/数据 22、
      C 战斗数值/效果 47、D AI 行为树 78、E battle 核心残留 55；逐类画像写入 design `Context`
- [x] 1.3 核实前置依赖：`battle/layer/` 四空标记接口、`battle-layer-contract` 主规格、
      `BattleLayerContractTest` 反射检查、Dagger 装配拓扑、`BattleUnitContext` 窄接口体系均已稳定
- [x] 1.4 用户确认：主线选「四层覆盖面闭环」，节奏选「拆子批只做一块」，首块选「A · sight 视野」

## 2. 批次 A · sight 视野（本轮）

- [x] 2.1 13 个实现类补唯一层次声明（落点均为既有包，见 design D6）：
      `sight/notify/SightNotifyService.java`、`sight/cssight/CssSightMgr.java`、
      `sight/bridge/CssSightSourceAdapter.java`、`sight/object/` 6 个 → `InBattleService`；
      `sight/cssight/CssSight.java`、`sight/registry/DefaultSightRegistryCenter.java` → `InBattleDao`；
      `sight/cssight/SightMsgType.java`、`sight/cssight/SightType.java` → `InBattlePojo`。
      每个文件只改 import + 类声明两处，保持原行尾（12 个纯 CRLF、1 个纯 LF）
- [x] 2.2 扩充 `battle/layer/BattleLayerContractTest.java`：
      `SERVICE_CLASSES` +9、`DAO_CLASSES` +2、`POJO_CLASSES` +2、补齐对应 import；
      按 design D4 在 `isAccessorOrValueQuery` 增加「枚举 `values` / `valueOf` 按 `isEnum()` 豁免」，
      实证依据是 JDK 21 实测 `values` / `valueOf` 的 `isSynthetic()` 为 false
- [x] 2.3 5 个边界个案显式定稿不纳入，登记到 design D3 与本文件：
      `ISSightLight`、`ISSightObject`、`SightContext`（BUC 提供方）、
      `SightLightRegistry`、`SightObjectRegistry`；留批次 E 与 `battle/world` 接口体系统一处理
- [x] 2.4 依赖单向基线复核（design D7）：sight 包零 `battle.processor` import、
      零 26 个 controller 实现类引用；2 个 dao 类零 service / controller 实现类引用；
      注释文本中的类名（`CssSight.java:140`、`DefaultSightRegistryCenter.java:15`）不算代码依赖
- [x] 2.5 定向回归：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
      后跑 `mvn -pl scene-server "-Dtest=BattleLayerContractTest" test`
- [x] 2.6 模块全量 `mvn -pl scene-server test` 与全模块 `mvn test`；
      `mvn spotless:check` / `mvn checkstyle:check` 无新增违规；
      `git diff --stat` / `git diff --check` 复核无整文件重写与行尾噪音
- [x] 2.7 `openspec validate complete-battle-layer-coverage` 单独跑通过（不看 `--changes` 汇总 Totals）
- [x] 2.8 回填本文件验证记录、proposal 批次进度（A → 已完成），单独本地 commit（不 push）；
      change 保持活动、不归档、不同步主 spec

## 3. 批次 B · 空间 / 移动 / 道具 / gameobject 数据类（待后续）

- [ ] 3.1 逐类画像与层次判定（约 22 个，含 `Vector3` 等有值计算方法的 pojo 候选）
- [ ] 3.2 补声明 + 扩充契约测试（含 `pojoClassesHaveNoBusinessMethods` 对值计算类的判定）
- [ ] 3.3 定向 + 模块 / 全模块回归，单独本地 commit

## 4. 批次 C · 战斗数值 / 效果体系（待后续）

- [ ] 4.1 逐类画像与层次判定（约 47 个，`effect/` `skill/` `buff/` `damage/` `attribute/` `passive/`）
- [ ] 4.2 补声明 + 扩充契约测试
- [ ] 4.3 定向 + 模块 / 全模块回归，单独本地 commit

## 5. 批次 D · AI 行为树（待后续）

- [ ] 5.1 先定稿 55 个贫血 Condition / Action 节点的层次归属（design Open Questions）
- [ ] 5.2 补声明 + 扩充契约测试
- [ ] 5.3 定向 + 模块 / 全模块回归，单独本地 commit

## 6. 批次 E · battle 核心残留与边界个案定稿（待后续）

- [ ] 6.1 统一处理 `battle/world` 16 个能力域窄接口 / 聚合契约、sight 4 个接口的层次归属
- [ ] 6.2 定稿 `BattleSession` / `GuideBattleSession` / `BattleActorRuntime`、
      `BattleSessionRegistry` / `UserNetRegistry`、`HeroRuntime` 是否纳入
- [ ] 6.3 补声明 + 扩充契约测试，定向 + 模块 / 全模块回归，单独本地 commit

## 7. 收尾：同步主 spec 并归档（全部批次完成后）

- [ ] 7.1 5 批全部完成且逐批回归通过后，把 `battle-layer-coverage-closure` 同步到 `openspec/specs/`
- [ ] 7.2 `openspec validate complete-battle-layer-coverage` 通过、`openspec archive` 归档
- [ ] 7.3 归档说明注明「纯 Java 重构，无 C++ 语义变更，不同步 SceneServerAnalysis」

## 验证记录

### 批次 A · sight 视野（2026-11-08）

- 2.1 13 个实现类补声明完成，逐文件复核 `implements` 与实际层次一致；5 个边界个案零改动
- 2.2 契约测试扩充完成：service +9、dao +2、pojo +2；枚举 `values` / `valueOf` 按 `isEnum()` 豁免
- 2.4 依赖单向基线核实完成：sight 包零 controller 实现类引用，2 个 dao 类零 service 实现类引用
- 2.5 定向 `mvn -pl scene-server "-Dtest=BattleLayerContractTest" test`：**12 tests / 0 errors / 0 failures**
- 2.6 模块全量 `mvn -pl scene-server test`：**1086 tests / 0 errors / 0 failures**；
      全模块 `mvn test`：BUILD SUCCESS；`mvn spotless:check` 通过；
      `mvn checkstyle:check` BUILD SUCCESS（仅存量 WARN/INFO，零新增）；
      `git diff --check` 无输出、`git diff --stat` 14 文件 / 52 增 / 15 删，无整文件重写与行尾噪音
- 2.7 `openspec validate complete-battle-layer-coverage` → `Change ... is valid`
- 2.8 见本 change 的本地 commit；change 保持活动、不归档、不同步主 spec

**新增实测发现（design D10）**：`DefaultSightRegistryCenter.java` 是唯一纯 LF 文件，
被 Spotless `ratchetFrom` 纳入检查后判整文件违规；已按 `core.autocrlf=true` 的工作区约定转回 CRLF，
`git diff` 仍只显示 2 行真实改动。
