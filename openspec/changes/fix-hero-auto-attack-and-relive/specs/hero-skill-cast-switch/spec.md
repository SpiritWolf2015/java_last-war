## MODIFIED Requirements

### Requirement: 英雄技能与普攻请求 SHALL 只在同名技能正在运行时被拒绝

系统 SHALL 只因为「与请求技能同 ID 的技能正在运行」而拒绝一次施放请求；
存在其它（不同 ID 的）运行中的技能 SHALL NOT 成为拒绝理由，系统 SHALL 按 C++ StopAllSkill() 的语义先打断它们再施放本次请求的技能。
自动攻击（普攻）SHALL 适用同一口径：只有同名技能正在运行才拒绝，SHALL NOT 因其它技能在运行而禁止普攻。
施放路径 SHALL 尝试打断后继续施放，遇到不可打断的技能时 SHALL NOT 拒绝本次请求（C++ 在该路径丢弃 StopAllSkill 的返回值）。

#### Scenario: 有其它技能在跑时 SHALL 打断并施放新技能

- **WHEN** 英雄身上有 ID 为 A 的技能处于 running，玩家请求施放 ID 为 B 的技能（B 与 A 不同，B 可施放且可打断 A）
- **THEN** 系统 SHALL 打断 A 并开始施放 B，SHALL NOT 记录 request not allowed

#### Scenario: 同名技能在跑时 SHALL 拒绝重复施放

- **WHEN** 玩家请求施放的技能与当前 running 技能同 ID
- **THEN** 系统 SHALL 拒绝本次请求，SHALL NOT 重新起一次该技能

#### Scenario: 不可打断的技能在跑时 SHALL 拒绝本次请求并留下日志

> **本 change 重定义此情形（标题为兼容既有主 spec scenario 名的遗留措辞，非当前语义）**：
> 主 spec 原同名 scenario 要求「拒绝本次请求并记录含技能 ID 的日志」，与 C++ `AskUseSkill` 施放路径
> （`SSAI_Hero.cpp:248-266` 丢弃 `StopAllSkill()` 返回值）相反。本 change 按 C++ 语义改为「尝试打断后继续施放」，
> 归档时整块替换后主 spec 不再含「拒绝 + 日志」语义；保留标题仅为满足 OpenSpec MODIFIED
> 「scenario 名集合须覆盖主 spec」的校验规则，SHALL NOT 据此标题推断行为。

- **WHEN** 当前 running 技能不可被打断（config 不可中断或状态不允许中断），玩家请求施放另一个技能
- **THEN** 系统 SHALL 仍然施放本次请求的技能，不可打断的技能 SHALL 继续运行
- **AND** 该情形 SHALL NOT 被记为拒绝、SHALL NOT 产生「拒绝」日志（对齐 C++ AskUseSkill 施放路径丢弃 StopAllSkill 返回值）

#### Scenario: 放了任意技能后 SHALL 仍能普攻

- **WHEN** 英雄施放过某个技能且该技能已结束或仍在运行，玩家请求普攻（自动攻击）
- **THEN** 系统 SHALL 允许本次普攻，SHALL NOT 因为有别的技能记录而禁止普攻

#### Scenario: 前摇或引导中的请求 SHALL 被排队而不是丢弃

- **WHEN** 当前技能处于前摇（PREPARING）或引导（USING）状态，玩家请求施放另一个技能
- **THEN** 该请求 SHALL 被排队，在当前技能结束后自动施放，SHALL NOT 被静默丢弃

#### Scenario: 控制类与资源类拒绝项 SHALL 保持不变

- **WHEN** 玩家请求施放技能，且英雄处于眩晕、被沉默（请求非普攻）、被致盲（请求普攻）、被缴械（请求普攻）、技能在 CD 中或蓝量不足
- **THEN** 系统 SHALL 拒绝本次请求，行为与本 change 之前保持一致
