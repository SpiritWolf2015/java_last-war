# 四层架构卫生规范：静态常量归位、契约声明覆盖、命名一致与 transient 清理

## Why

用户 review `Hero` 类时指出三类问题，实测确认均属**规范与门禁空白**，而非现存违规被漏报：

1. `Hero`（`InBattlePojo`）里混排 14 个 `public static final` 常量（复活 5 / Fury 4 / 物品 5），
   与实例字段、构造器同列，可读性差。同类形态全库实测 **66 个四层架构类 / 194 个静态常量**
   （scene-server 44 类/104、central-server 12 类/72、common 7 类/13、robot-client 2 类/4、
   gate-server 1 类/1）。现行规则只管常量命名与声明顺序，不约束常量位置。
2. `Hero#heroAi` 的 `transient` 是**无效修饰符**：`Hero → GameUnit → GameObject` 继承链无任何类
   `implements Serializable`，Java 原生序列化与 protobuf/JDBC 都不读它；该习惯已在 `GameUnit`
   （十余字段）、`UnitMovementState`（7 字段）扩散。
3. `HeroAiController` 类名带 `Controller` 却**未声明任何四层契约**，实为英雄 AI 运行态组件，
   有 27 个全手写方法（16 getter + 11 状态机方法），非 Lombok 纯 POJO；`AIController` 同形态
   （50 个手写方法）。用户看名误以为是 controller 层类。

CI 全绿的根因是两套门禁都按「声明 / 构造点即纳入」，不按职责全覆盖：
`BattleLayerContractTest.initLayerClasses()` 只纳入已声明契约的类；
`check_di_contract_coverage.py` 只按 DI 构造点 + `BUSINESS_SUFFIXES` 后缀纳入，`Controller` 后缀
不在白名单；`check_hotswap_shape.py --all` 虽全量扫但只查 H1/H2/H3。类名语义与 `transient`
有效性无任何脚本或规则校验。规则 4.2 自己也承认「覆盖率 SHALL NOT 用它判定『按职责应声明
却未声明』的类」——这是设计缺口，不是 bug。

## What Changes

- 新增四层架构卫生判据 J1~J4，落为 `scripts/ci/check_layer_hygiene.py` 并接入
  `check_all.py` 第 11 步（全量硬门禁 + 临时基线 + STALE 销项 + `--self-test` 真红）：
  - **J1 静态常量位置**：声明四层契约的类 SHALL NOT 声明 `static final` 基本类型 / String 常量
    （Logger、`serialVersionUID`、常量类自身豁免），须集中到各游戏逻辑模块的 `XxxConsts`。
  - **J2 未声明契约的业务类**：类名带四层后缀（Controller/Service/Dao/Pojo/Facade/Registry/
    Manager/Repository）却未声明任何契约 SHALL 报违规；装配类 / 框架 / `*Utils` 按既有豁免。
  - **J3 类名后缀与契约一致**：`Controller` 后缀须声明 `*Controller` 契约，`Service`/`Dao`
    后缀同理；`Pojo`/`State`/`Info` 等不得带 `Controller`/`Service` 后缀。
  - **J4 transient 无序列化语义**：未实现 `Serializable` / `Externalizable` 的类上 SHALL NOT
    出现 `transient` 字段。
- 在 `.codebuddy/rules/BattleSession拆分开发规则.md` 补 4.1.2 节把 J1~J4 写成规则，并同步
  `openspec/config.yaml`、`.codebuddy/workflows/change-review.js`、4 个 agent 检查表、
  `openspec/architecture-principles.md` 五处强制执行点。
- 批 1（Hero 试点，本轮）：
  - 新建 `HeroConsts` 承载 14 个常量，改全部生产 / 测试调用点。
  - 删 `Hero#heroAi` 的 `transient` 并订正注释。
  - `HeroAiController` → `HeroAiState implements InBattlePojo`（Lombok 纯状态、零手写方法）；
    `HeroRobotAiController` → `HeroRobotAiState`（继承基类契约、Lombok 纯状态）；
    15 个状态变更 / 行为树方法迁到新建 `HeroAiStateUtils` 静态工具，保留
    `Hero#heroAi` 的多态升级语义与全部 `instanceof` 判定。
  - 其余存量（J1 65 类 / J2 与 J3 的游离类 / J4 的 transient 扩散）登记临时基线，逐批销项。
- 后续批次（本 change 保持 ACTIVE，逐批本地 commit）：按模块收口剩余常量、游离 AI / Manager
  类、`GameUnit` / `UnitMovementState` / effect / skill 的 transient，最终基线清零。

## Capabilities

### New Capabilities
- `layer-hygiene`：四层架构类的静态常量位置、契约声明覆盖、类名后缀一致性、
  `transient` 有效性四项可判定判据及其 CI 门禁与渐进销项机制。

### Modified Capabilities
- `battle-pojo-anemia`：`check_all.py` 步骤数由 10 变为 11，第 5 步 hotswap 形态门禁
  （`--all` 全量）口径不变。

## Impact

- 新增 1 个 CI 脚本、1 个基线文件、1 个 Java `*ContractTest` 源码语义锁、2 个常量 / 状态类、
  1 个 Utils 类；改动 `check_all.py`、规则文档、5 处注入点、约 20 个 Java 生产文件与
  10 个测试文件的机械引用。
- 不改变任何战斗语义：常量仅换宿主、状态机方法仅从实例方法改为静态工具方法（参数等价）、
  `transient` 为无效果修饰符、类名与契约声明为结构性标注。
- 涉及 C++ 语义？否。常量值与状态机语义逐字保留 C++ 对齐注释，无新增 / 删除 C++ 行为，
  按 `移植文档沉淀规则.md` 第 4 节「无 C++ 语义变更，不同步对应服务器知识库」。
