# lastwar-java-executable Specification

## Purpose

保证统一运维入口启动 Java 时用已校验的 JDK 25 绝对路径，不依赖调用进程 PATH，
使任一终端都能直接启动 all-in-one 而不受系统默认 JDK 版本影响。

## Requirements

### Requirement: 统一运维入口 SHALL 使用已校验 JDK 25 的 java 绝对路径

`run` 与 `run-cluster`/`start` 启动 Java SHALL 用 `java_executable(env)` 从 `env["JAVA_HOME"]` 拼出的绝对路径，且该 `JAVA_HOME` SHALL 先经版本校验确认为 JDK 25，SHALL NOT 依赖调用进程 PATH 解析裸 `java`。

#### Scenario: 绝对路径与源码锁

- **WHEN** 检查 `scripts/lastwar.py` 的两处 Java 启动点
- **THEN** argv 首元素 SHALL 为 `java_executable(env)`，helper SHALL 按 `os.name` 区分 `java.exe` / `java`，SHALL NOT 出现 `["java", "-jar"` 形态
- **AND THEN** 独立检查脚本 SHALL 以 `--self-test` 真红验证回退到裸 `java` 即失败
- **AND THEN** 版本校验 SHALL 只接受 JDK 25，对 JDK 21 / JDK 11 SHALL 报明确错误并给出指向 JDK 25 的修正提示

### Requirement: 不设父进程 PATH SHALL 仍能起齐 5 服

用户终端 PATH 里即使仍是 JDK 11 等非 25 版本，`python scripts/lastwar.py run` SHALL 通过已校验的 JDK 25 绝对路径正常启动。

#### Scenario: 直接启动

- **WHEN** 不改 PATH 直接执行 `run` 并等待编排完成
- **THEN** 31001 / 40001 / 50001 / 60001 / 7001 SHALL 全部 OPEN，日志 SHALL NOT 含 `UnsupportedClassVersionError` / `[CONFIG ERROR]` / `NoClassDefFoundError`，按精确 pid 停止后不残留进程
- **AND THEN** `mvn test`（8 模块）、`python scripts/ci/check_all.py` 12 步与 `openspec validate` SHALL 全绿
