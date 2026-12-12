# Design（升级 Maven 工具链到 JDK 25 验证组合）

## Context

实证（2026-12-12）：

- `./mvnw -v` → Apache Maven 3.9.9 / JDK 25.0.4；`./mvnw -q -v` 可见 Jansi `restricted method` 与 Guava `terminally deprecated method` 告警。
- `pom.xml:457-461` → `maven-compiler-plugin 3.11.0` + `<source>/<target>25`；`pom.xml:13-14` → `maven.compiler.source/target=25`。
- 三个模块 pom 的 JaCoCo 0.8.8 整块被注释（login/balance 76–116 行、central 113 行起两块注释），含 `BUNDLE / INSTRUCTION / COVEREDRATIO / minimum 0.80` 的 check 规则，注释原因写 "Java 21 incompatibility"。
- 口径文案：`CODEBUDDY.md:20`、`scripts/ci/check_all.py:115`（`JDK 25 required (pom.xml maven.compiler.source=25)`）、`check_all.py:8/70` 与 `scripts/lastwar.py:159` 的「锁定 3.9.9」docstring。
- 上游事实：官方维护 3.10.3 与 3.9.16；3.9.12 起 Build by JDK 25；compiler plugin 3.15.0 含 Java 25 CI 适配、当前文档版 3.16.0；JaCoCo 0.8.14 起正式支持 Java 25；Maven 4 仅 RC。

## Goals / Non-Goals

- Goals：工具链进入上游验证/维护范围；编译级别改用 release；覆盖率门禁有实证结论；口径一致；回归不变。
- Non-Goals：不升 Maven 4 / 3.10.x（Resolver 2.0 与 RC 破坏性变更）；不动 Lombok 1.18.38 / Mockito 5.18.0 / surefire 3.2.5 等已实测适配版本；不改 CI workflow、wrapper 脚本、`.gitattributes`、Java 源码。

## Decisions

### D1 · 同系列保守升级 3.9.16

选 3.9.16 而非 3.10.3 / 4.0.0-rc-7：3.9.x 保持 Resolver 1.9.x，插件兼容性面最小；3.9.12+ 已由 JDK 25 构建并消除 Guice 告警，是「受维护 + JDK 25 验证」的最小跨度。仅改 `distributionUrl`，wrapper 脚本（3.3.2 only-script）不动。

### D2 · `<release>25</release>` 单一来源

root 属性 `maven.compiler.source/target` 改为 `maven.compiler.release=25`，pluginManagement 的 compiler plugin 配置改 `<release>25</release>`；`--release` 严格校验 JDK API 面，且仍产出 class file 69。风险是注解处理器链（Lombok 1.18.38 → Dagger 2.51.1）在 `--release` 下异常，以全量编译实证为准。`CODEBUDDY.md` 与 `check_all.py` 的 `maven.compiler.source=25` 文案同步改为 release 口径。

### D3 · JaCoCo 0.8.16 + check 实证评估（结论：显式留白）

取消三处注释、版本改 0.8.16，恢复 `prepare-agent` / `report`（实测能在 class file 69 上产出报告）。`check` 默认绑定 `verify`，而 `install` 生命周期必经 verify，故启用 check 会让日常 `./mvnw clean install` / `lastwar.py build` 挂掉，必须以实测决定。

实测：`./mvnw verify` 在 login-server 因 `instructions covered ratio is 0.28, but expected minimum is 0.80` 直接 BUILD FAILURE；`./mvnw verify -Djacoco.haltOnFailure=false` 跑完 reactor 得到 login **0.28**、central **0.53**、balance **0.27**，全部未达 0.80。结论：**check execution 用注释显式留白**（规则文本与 0.80 阈值完整保留，注释写明实测值与原因），SHALL NOT 静默降阈值或删规则。插件本身保持启用，覆盖率报告可用。`check_all.py` 只跑 test/spotless/checkstyle，不跑 verify，门禁行为不变。

### D4 · 口径与门禁

`check_all.py` / `lastwar.py` 的「锁定 3.9.9」docstring 改 3.9.16；`check_all.py:115` 的 fail 文案改 `maven.compiler.release=25`；CODEBUDDY.md 的环境前提段同步。`check_all.py` 的 12 步结构与 `--self-test` 判据不变。

### D5 · 验收

本机 `./mvnw -v`、`clean install`、`test`、`verify`、`check_all.py` 12 步、`openspec validate`；重建 `-exec.jar` 后虚拟机 `docker compose up -d` smoke（5 端口 + 日志禁用扫描 + down 清理）。

## Risks / Trade-offs

- [JaCoCo 80% check 实测不达标] → 已按 D3 用注释显式留白并记入证据（0.28 / 0.53 / 0.27 < 0.80），不静默改阈值、不删规则；`prepare-agent` / `report` 仍启用，覆盖率报告可用。
- [compiler plugin 3.16.0 需从镜像下载] → 本机 settings.xml 走腾讯镜像，实测可解析；wrapper 的 3.9.16 发行包官方 URL 已实测 200。
- [与活动 change `upgrade-jdk-to-25` 的 delta 并存] → 归档顺序按依赖关系处理，本 change 只实施不归档。

## Migration Plan

1. 改 wrapper 属性、root pom、三个模块 pom 与口径文案。
2. 本机全量回归 + JaCoCo check 评估。
3. 重建 `-exec.jar`，虚拟机 compose smoke。
4. 勾选 tasks、本地 commit（不 push）。
