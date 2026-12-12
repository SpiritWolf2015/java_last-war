# Proposal

## Why

上一轮补了 Maven Wrapper 锁定 3.9.9 后，实证核对发现该组合能完整跑通 JDK 25 的编译 / 测试 / 打包 / 运行链路，但三处版本都早于 JDK 25（2025-09）且不在上游验证范围：

- Maven **3.9.9**（2024-08）：官方只维护最近两个 GA 系列的最新版（当前 3.10.3 与 3.9.16）；**3.9.12** 起才 "Build by JDK 25" 并移除 Guice 中 terminally deprecated 方法以消除 JDK 25+ 告警。本机 `./mvnw -v` 仍可见 Jansi / Guava 的 restricted / deprecated 方法告警。
- `maven-compiler-plugin` **3.11.0**（2023）：3.15.0 才含 "Fix Java 25 compatibility" 与 "Enable Java 25 in CI"，当前文档版 3.16.0。
- JaCoCo **0.8.8**：在 `login-server` / `central-server` / `balance-server` 的 pom 中被注释禁用（覆盖率 80% INSTRUCTION check 随之缺失）；**0.8.14** 起官方支持 Java 25 / class file 69，当前 0.8.16。

另外编译级别用 `<source>/<target>25` 而非 `<release>25</release>`，官方推荐后者（前两者不校验 API 面）。Maven 4 仍是 RC（4.0.0-rc-7）且破坏性变更多，3.10.x 换 Resolver 2.0，均不在本轮范围。

## What Changes

- `.mvn/wrapper/maven-wrapper.properties` 的 `distributionUrl` 锁定 **apache-maven-3.9.16-bin.zip**；不改 wrapper 脚本与 `.gitattributes`。
- root `pom.xml`：`maven-compiler-plugin` 升到 **3.16.0**，配置由 `<source>/<target>25` 改为 `<release>25</release>`；root 属性统一为 `<maven.compiler.release>25</maven.compiler.release>`（删除 source/target 属性），同步 `CODEBUDDY.md` 与 `scripts/ci/check_all.py` 的口径文案。
- 三个模块的 JaCoCo 升到 **0.8.16** 并取消注释恢复 `prepare-agent` / `report`；**评估** 80% INSTRUCTION `check`：实测达标则保留，不达标则显式留白并说明，SHALL NOT 静默降阈值或删掉 check 规则。
- 同步 `scripts/ci/check_all.py` 与 `scripts/lastwar.py` 中「锁定 3.9.9」的 docstring 文案。
- 不改 Lombok / Mockito / surefire / protobuf / shade 等已实测适配的版本，不升 Maven 4 / 3.10.x，不改 `.github/workflows/ci.yml`。

## Capabilities

### New Capabilities
- `maven-toolchain-jdk25`：构建工具链版本、编译级别形态与覆盖率门禁在 JDK 25 下的契约。

### Modified Capabilities
（无；`java-toolchain-version` 仍为活动 change `upgrade-jdk-to-25` 的 delta，尚未归档）

## Impact

- 代码面：`.mvn/wrapper/maven-wrapper.properties`、`pom.xml`、三个模块 `pom.xml`、两份口径文档与两个 Python 脚本注释；不改 Java 源码。
- 验证面：`./mvnw -v`、全量 `clean install`、全量 `test`、`verify`（JaCoCo check 评估）、`check_all.py` 12 步、`openspec validate`、重建 `-exec.jar` 后的容器 smoke。
- `git push` 由用户手动执行，本 change 只做本地 commit。
