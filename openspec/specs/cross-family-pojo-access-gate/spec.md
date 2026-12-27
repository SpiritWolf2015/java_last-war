# cross-family-pojo-access-gate Specification

## Purpose

约定三族交叉 pojo 所有权门禁的可判定性：X1（dao 方法返回 pojo）/ X2（上层同族写或构造 pojo）/ X3（上层跨族碰 pojo）由全库词法扫描检出，存量以只减不增基线逐批销项。

## Requirements

### Requirement: 跨族 pojo 所有权门禁 SHALL 可判定并逐批销项

`check_cross_family_pojo_access.py` SHALL 按 implements 识别三族十二个契约并检出 X1（dao 方法返回 pojo）、X2（上层同族写或构造 pojo）、X3（上层跨族碰 pojo）；存量 SHALL 由只减不增基线登记，未登记违规 / 调用数增加 / STALE 均 SHALL 阻断，SHALL NOT 追加新违规文件放行。

#### Scenario: S11 门禁判据 SHALL 具名真红

- **WHEN** 运行 `--self-test` 并人为制造 X1/X2/X3 违规或抬高基线计数
- **THEN** 具名真红用例 SHALL 检出且基线一致性用例 SHALL 报违规，恢复后 GREEN

### Requirement: X1 SHALL 只检 dao 对外方法的异族 pojo 返回

`check_cross_family_pojo_access.py` 的 X1 判据 SHALL 只统计 dao 的 public / protected 方法签名，且只统计返回异族 pojo 类型的情形；private 内部辅助方法与同族 dao 数据源形态 SHALL 判为合法，SHALL NOT 为过门禁破坏 InBattle 数据源架构；判据订正 SHALL 由具名真红用例锁定。

#### Scenario: S13 X1 口径 SHALL 可回归

- **WHEN** 运行 `--self-test` 并制造异族返回、同族返回、private 辅助三类样本
- **THEN** 仅异族返回 SHALL 报 X1，另两类 SHALL 为 GREEN
