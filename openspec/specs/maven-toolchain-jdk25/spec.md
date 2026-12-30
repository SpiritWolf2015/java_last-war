# maven-toolchain-jdk25 Specification

## Purpose

保证构建工具链的每个版本都是上游在 JDK 25 上验证过或明确支持的，编译级别用严格 API 面校验形态，覆盖率门禁有实证结论，同时不改变既有构建产物与运行时行为。

## Requirements

### Requirement: 构建工具链 SHALL 使用上游验证过 JDK 25 的版本

Maven Wrapper SHALL 锁定官方维护的 3.10.3（3.9.12 起由 JDK 25 构建并消除 Guice 告警，3.10.3 同为官方维护版本）；`maven-compiler-plugin` SHALL 不低于 3.15.0；JaCoCo SHALL 不低于 0.8.14；口径文案 SHALL 与实际版本一致。

#### Scenario: 版本与口径一致（T1.1）
- **WHEN** 检查 wrapper 属性、插件版本与注释文案，并跑 `./mvnw -v`
- **THEN** `distributionUrl` SHALL 为 3.10.3、`maven-compiler-plugin` SHALL 为 3.16.0、JaCoCo SHALL 为 0.8.16，运行时 SHALL 报 JDK 25
- **AND THEN** `CODEBUDDY.md` / `check_all.py` / `lastwar.py` 中 SHALL NOT 残留 3.9.9 口径

### Requirement: 编译级别 SHALL 用 release 25 而非 source/target

编译配置 SHALL 用 `<release>25</release>` 校验 API 面，root 属性 SHALL 收敛为 `maven.compiler.release` 单一来源；`--release` 后注解处理器链 SHALL 仍可用，产物 SHALL 仍为 class file 69。

#### Scenario: release 形态与产物不变（T2.1）
- **WHEN** 全量编译并检查 class 主版本
- **THEN** SHALL NOT 出现 `<source>25</source>` / `<target>25</target>` 配置，编译日志 SHALL 为 `release 25`
- **AND THEN** 全部 class SHALL 仍为 major 69，Lombok / Dagger 注解处理器链 SHALL NOT 报错

### Requirement: 覆盖率门禁 SHALL 有实证评估结论

三个模块 SHALL 恢复 JaCoCo `prepare-agent` / `report`；80% INSTRUCTION `check` SHALL 以 `verify` 实测结果决定去留，不达标时 SHALL 保留规则文本与阈值、显式留白并在证据中记录实测覆盖率，SHALL NOT 静默降低阈值或删除规则。

#### Scenario: check 评估（T3.1）
- **WHEN** 升级 JaCoCo 后执行 `verify` 并读取 check 结果
- **THEN** 达标则 SHALL 保留 80% check，不达标则 SHALL 保留规则与阈值、注释 check execution 并显式留白说明原因与差距
- **AND THEN** `jacoco:report` SHALL 能在 Java 25 的 class file 69 上正常产出报告，日常 `install` SHALL NOT 因覆盖率失败

### Requirement: 全量回归与部署形态 SHALL 不变

全量构建、全量测试、12 步规则门禁与容器 5 服 SHALL 与升级前一致，Maven 4 / 3.10.x 的破坏性变更 SHALL NOT 引入。

#### Scenario: 回归与容器（T4.1）
- **WHEN** 升级后跑全套回归并重建 `-exec.jar` 在虚拟机执行 compose 验证
- **THEN** `check_all.py` 12 步与 `openspec validate` SHALL 全绿，5 端口 SHALL 全部 LISTENING
- **AND THEN** 5 服日志 SHALL NOT 命中版本类 / 依赖缺失 / OOM / SQLite 路径 / 注册失败错误
