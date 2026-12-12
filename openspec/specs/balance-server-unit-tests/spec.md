# balance-server-unit-tests Specification

## Purpose

用定向单测覆盖 balance-server 的服务器视图与 handler 行为，把 JaCoCo 覆盖率从实测基线明显提升，且保持生产代码与既有门禁不变。

## Requirements

### Requirement: balance-server 核心类 SHALL 有定向单测

`ServerManager` / `ServerInfo` / `ServerIdAllocator` / `ServiceRefreshListener` 与 `ServerListHandler` / `HealthCheckHandler` / `ServerStatusHandler` / `LoadBalanceHandler` SHALL 有同包定向测试，覆盖主要行为分支与契约方法。

#### Scenario: 视图与查询行为（B1.1）
- **WHEN** 运行 `ServerManagerTest` 等定向测试
- **THEN** SHALL 覆盖 tcpReady 过滤、实例 ID 分配与消失实例清理、maxLoad / serverType 归一化、状态更新、按类型查询、最小负载选择与订阅异常分支
- **AND THEN** `ServerInfo` 的 getter / setter / `getLoadPercentage` 边界 SHALL 被断言

### Requirement: 覆盖率 SHALL 有量化提升且生产代码 SHALL NOT 改变

升级后的 JaCoCo 报告 SHALL 显示 balance-server 的 INSTRUCTION 覆盖率显著高于基线 0.273；`git diff` SHALL NOT 含 `src/main/java` 改动。

#### Scenario: 覆盖率与改动边界（B2.1）
- **WHEN** 执行 `./mvnw verify` 并读取 `balance-server/target/site/jacoco/jacoco.csv`
- **THEN** 覆盖率 SHALL 高于 0.273，且 SHALL 记录本轮新增覆盖指令数
- **AND THEN** 改动文件 SHALL 只在 `balance-server/src/test/java` 与本 change 目录

### Requirement: 全量回归与门禁 SHALL 不变

定向测试、全量构建、`check_all.py` 12 步与 `openspec validate` SHALL 全绿；80% check 的显式留白状态 SHALL NOT 被改动。

#### Scenario: 回归（B3.1）
- **WHEN** 跑定向 `-Dtest=` 测试、全量 `verify` 与门禁
- **THEN** 测试 SHALL 全绿，`check_all.py` 12 步 SHALL ALL CHECKS PASSED，`openspec validate` SHALL 通过
