# Spec Delta

## ADDED Requirements

### Requirement: 剩余 4 条运行期兜底 SHALL 归位编译期图

`RobotBtUtil` 两个配置管理器 `new` 兜底、`SightSystem new SightNotifyService` 与
`BattlePlayerRuntimeService new PlayerRegistry` SHALL 全部退场，改由 `@BattleScope`
编译期图经 `@Inject` 构造提供，双向依赖经后置 bind 解环。行为树节点 SHALL 经
`BattleAiNodeDeps` 下传的 `BattleConfigLookup` 取配置，SHALL NOT 凭空 `new`
进程级配置管理器，SHALL NOT 新增第 14 步跨族引用计数或扩具名例外集合。

#### Scenario: S39 剩余 4 条 SHALL 可回归

- **WHEN** 恢复任一处手写 `new`，或把节点配置访问改回静态兜底、
  `SightNotifyService` / `PlayerRegistry` 改回手工构造
- **THEN** 第 18 步 SHALL 报 `VIOLATION UNDECLARED_DI_NEW`，
  或第 14 步报 `REFS_INCREASE`、编译期图报 `[Dagger/DependencyCycle]`，
  归位形态恢复后 GREEN
- **AND** `RUNTIME_OWNER_CREATIONS`（22 条）与 `NAMED_ASSEMBLY_FACTORIES`（4 条）
  SHALL 零变化，`cross_scope_dependency_allowlist.txt` 计数 SHALL NOT 被抬高，
  仅未接入编译期图的单测夹具允许配置承载者不可达
- **AND THEN** 其余 17 步门禁与全库测试 SHALL 保持绿
