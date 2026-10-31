## ADDED Requirements

### Requirement: 格式批次不得越界处理其它 change 已登记的结构性问题

格式清理批次 SHALL 只改变排版与命名；遇到已由其它 change 登记的结构性问题
（如同名类、冗余实现、职责划分）时，SHALL 按既有口径规避，
SHALL NOT 在该批次内顺手删除、重命名或重构。

#### Scenario: 批次内遇到同名类

- **WHEN** 清理批次遇到跨模块同名类（如 central-server 的 BattleRoom、CacheManager、QuestManager）
- **THEN** SHALL 保留全限定名或用折行规避，SHALL NOT 删除或重命名其中任何一份

#### Scenario: 结构性改动需要独立核查

- **WHEN** 某个结构性问题需要反射 / Spring 注解 / 组件扫描等核查才能安全处理
- **THEN** SHALL 由独立 change 承载，SHALL NOT 混入 format-only commit

#### Scenario: 保持批次可单独回滚

- **WHEN** 一批清理提交完成
- **THEN** 每个 commit SHALL 保持「纯格式或等价改名」性质，任一 commit 可单独 git revert
  而不影响业务改动与其它 commit
