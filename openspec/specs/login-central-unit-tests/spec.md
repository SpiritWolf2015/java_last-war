# login-central-unit-tests Specification

## Purpose

分批补齐 login-server 与 central-server 的定向单测，使两个模块的 JaCoCo INSTRUCTION 覆盖率都达到 0.80，并让此前显式留白的 80% check 真正可用，同时保持生产代码与既有门禁不变。

## Requirements

### Requirement: 两模块覆盖率 SHALL 达到 0.80

login-server 与 central-server 的 INSTRUCTION 覆盖率 SHALL 分别不低于 0.80，且 SHALL 以 `jacoco.csv` 实测值记录每批增量。

#### Scenario: 分批达标（C1.1）
- **WHEN** 每批定向测试后执行 `./mvnw verify` 并读取两个模块的 `jacoco.csv`
- **THEN** 每批 SHALL 记录 covered / missed / ratio 与增量
- **AND THEN** 全部批次完成后两者 ratio SHALL 均不低于 0.80

### Requirement: 80% check SHALL 可用且验证通过

三个模块 pom 中 check execution 的留白注释 SHALL 解除，规则文本与 0.80 阈值 SHALL 保持不变；启用后 `./mvnw verify` SHALL 成功，SHALL NOT 出现 `Rule violated`。

#### Scenario: check 启用（C2.1）
- **WHEN** 覆盖率达标后取消留白注释并跑 `./mvnw verify`
- **THEN** 三处 `jacoco:0.8.16:check` SHALL 执行且 BUILD SUCCESS
- **AND THEN** `check` 绑定 `verify` 使日常 `install` 也 SHALL NOT 因覆盖率失败

### Requirement: 生产代码与全量回归 SHALL 不变

`src/main/java` SHALL NOT 出现改动；定向测试、全量 verify、`check_all.py` 12 步、`openspec validate` 与容器 smoke SHALL 全绿。

#### Scenario: 回归（C3.1）
- **WHEN** 每批提交前与最终收尾跑回归
- **THEN** 测试 SHALL 全绿、`check_all.py` 12 步 SHALL ALL CHECKS PASSED、容器 6 端口 SHALL LISTENING
