# camp-relation-semantics Specification

## Purpose
阵营敌对 / 友方判定的可观察行为契约：规定 `ALL_ENEMY(-1)` / `ALL_PEACE(0)` / `CAMP_1..6(1..6)` 全部组合的敌对与友方结果，对齐 C++ `CFunction::IfEnemy` 的奇偶分组规则，作为移植语义对齐与回归验收的依据。

## Requirements

### Requirement: 阵营敌对判定 SHALL 对齐 C++ 奇偶分组规则
系统 SHALL 按 C++ `CFunction::IfEnemy` 的规则判定两个阵营是否敌对：任一侧为 `ALL_PEACE(0)` 或两侧阵营值相同时 SHALL 判为不敌对；两侧均非 `ALL_PEACE(0)` 且数值模 2 相等（同奇偶分组）时 SHALL 判为不敌对；其余组合 SHALL 判为敌对。

#### Scenario: 同奇偶不同阵营不敌对
- **WHEN** 判定 `CAMP_1(1)` 与 `CAMP_3(3)`，或 `CAMP_2(2)` 与 `CAMP_4(4)` 是否敌对
- **THEN** 结果 SHALL 为不敌对

#### Scenario: 不同奇偶阵营敌对
- **WHEN** 判定 `CAMP_1(1)` 与 `CAMP_2(2)`、`CAMP_3(3)` 与 `CAMP_6(6)` 是否敌对
- **THEN** 结果 SHALL 为敌对

#### Scenario: ALL_PEACE 与相同阵营不敌对
- **WHEN** 任一侧为 `ALL_PEACE(0)`，或两侧为同一阵营值（含两侧同为 `ALL_ENEMY(-1)`）
- **THEN** 结果 SHALL 为不敌对

#### Scenario: ALL_ENEMY 参与判定
- **WHEN** 一侧为 `ALL_ENEMY(-1)`、另一侧为 `CAMP_1..6` 中任一值
- **THEN** 结果 SHALL 按奇偶分组判定为敌对（`-1` 模 2 为 `-1`，与 1..6 的模值均不同）

#### Scenario: null 输入与单位级委托
- **WHEN** 任一阵营入参缺失，或以两个单位为入参且被判定单位缺失
- **THEN** 结果 SHALL 为不敌对；单位级判定 SHALL 读取双方阵营后按同一规则得出结果

#### Scenario: 行为变更范围显式登记
- **WHEN** 该判定语义由「不同阵营即敌对」调整为 C++ 奇偶分组规则
- **THEN** 同奇偶不同阵营由敌对变不敌对、两侧同为 `ALL_ENEMY` 由敌对变不敌对的影响范围 SHALL 在验证结论中显式登记，并覆盖选敌、视野、技能命中与机器人决策调用面

### Requirement: 阵营友方判定 SHALL 与敌对判定语义一致
系统 SHALL 使友方判定与敌对判定覆盖同一组边界组合：`ALL_PEACE` 参与时 SHALL 为友方，其余组合 SHALL 与 C++ 以 `IfEnemy` 取反表达友方的语义一致，且 null 输入 SHALL 为不友方。

#### Scenario: ALL_PEACE 与相同阵营为友方
- **WHEN** 任一侧为 `ALL_PEACE(0)`，或两侧为同一阵营值
- **THEN** 结果 SHALL 为友方

#### Scenario: 不同阵营按奇偶结果取反
- **WHEN** 两侧为不同的 `CAMP_1..6` 值或一侧为 `ALL_ENEMY(-1)`
- **THEN** 友方结果 SHALL 与按 C++ 奇偶分组规则得到的敌对结果相反

#### Scenario: null 输入不友方
- **WHEN** 任一阵营入参缺失，或单位级判定的被判定单位缺失
- **THEN** 结果 SHALL 为不友方

### Requirement: 普通野怪阵营 SHALL 对齐 C++ eGOCamp_AllEnemy
系统生成普通野怪单位时 SHALL 赋予 `ALL_ENEMY(-1)` 阵营（对齐 C++ `SSBattle_Scene.cpp:350`），且以阵营值识别野怪的判断 SHALL 随之以 `ALL_ENEMY` 为准，SHALL NOT 依赖 `CAMP_3` 作为野怪标记。

#### Scenario: 野怪与两队英雄均敌对
- **WHEN** 普通野怪（`ALL_ENEMY(-1)`）与 `CAMP_1` 或 `CAMP_2` 英雄判定敌对
- **THEN** 结果 SHALL 均为敌对，两队行为对称

#### Scenario: 野怪标记判断
- **WHEN** 以阵营值判断目标是否为可吸附 / 可处理的普通野怪
- **THEN** 判断 SHALL 以 `ALL_ENEMY(-1)` 为准，SHALL NOT 依赖 `CAMP_3`
