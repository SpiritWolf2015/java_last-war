# hotswap-no-switch Specification

## Purpose

把 JVM 热更友好形态门禁从「按枚举常量集合推断 switch-on-enum」改为「无条件禁止一切 switch 语法」，并以临时基线 + STALE 逐批销项把存量收口到全库零 switch，使 retransform 不再受 $SwitchMap$ 与 tableswitch 结构变更影响。

## Requirements

### Requirement: CI 形态门禁 SHALL 禁止 src/main/java 出现任何 switch 语法

`check_hotswap_shape.py` 的 H3 SHALL 对 `switch (` 的每个词法命中无条件报违规，SHALL NOT 依赖枚举常量名集合、case 标签大小写或 case 标签类型做例外推断；不论 enum / int / String、不论 `:` / `->`、不论 switch 语句或 switch 表达式一律 SHALL NOT 使用，替代写法为 if-else / 等值比较 / 策略类；`src/test` 不进线上 JVM 保持豁免。

#### Scenario: S1 int/String/箭头/表达式 switch SHALL 一律被拦且可真红拒绝回退

- **WHEN** 运行 `check_hotswap_shape.py --self-test` 与 `--all`，并分别注入冒号 enum-switch、int 常量 switch、箭头 switch 表达式、无 switch 源码
- **THEN** 前三者 SHALL 报 H3、后者 SHALL 绿；把 H3 改回枚举常量集合推断 SHALL 令自测与 `HotswapShapeContractTest#s1_gateShallBanAllSwitchForms` FAIL，字节级恢复后 GREEN

### Requirement: 存量 switch SHALL 经临时基线逐批销项到全库零残留

`hotswap_shape_allowlist.txt` SHALL 临时登记存量含 switch 文件且 SHALL 只豁免 H3（H1/H2 违规仍拦），文件已无 switch 的条目 SHALL 报 STALE 强制销项，条目数 SHALL 只减不增并最终清空为 0，全库 `src/main/java` SHALL 零 `switch (` 命中。

#### Scenario: S2 基线只豁免 H3 且 STALE 销项可判定

- **WHEN** 在基线文件里新增一种 H1/H2 形态违规、或制造一条已无 switch 的基线条目
- **THEN** 前者 SHALL 仍报违规、后者 SHALL 报 STALE 并 FAIL，恢复后 GREEN；`check_hotswap_shape.py --self-test` SHALL 覆盖这两类

#### Scenario: S3 全库零 switch 与基线清空 SHALL 被语义锁锁定

- **WHEN** 检查全库 `src/main/java` 与 `hotswap_shape_allowlist.txt` 有效条目
- **THEN** 前者 SHALL 零 `switch (` 命中、后者 SHALL 为 0；在生产源码插一个 `switch` 或从基线删一条未收口项 SHALL 令门禁 / `HotswapShapeContractTest#s3_noSwitchShallRemain` FAIL，恢复后 GREEN

### Requirement: 规则 SHALL 有强制执行点与 test 豁免口径

规则文档 SHALL 写明禁止所有 switch 语法与 `src/test` 豁免理由，SHALL 至少挂到 `check_all.py` 第 5 步、`openspec/config.yaml`、`.codebuddy/workflows/change-review.js`、相关 agent 与 `openspec/architecture-principles.md` 检查项 17/18，SHALL NOT 只留文档；`--self-test` SHALL 接入 `--all` 门禁先跑。

#### Scenario: S4 注入点缺失 SHALL 被语义锁拦截

- **WHEN** 删除 `config.yaml` 规则注入、删 `check_all.py` 第 5 步、或删 `--self-test` 接入
- **THEN** `HotswapShapeContractTest#s4_injectionPointsShallExist` 对应验收项 SHALL FAIL，恢复后 GREEN；`openspec validate --strict` SHALL 通过
