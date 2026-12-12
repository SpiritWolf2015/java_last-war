# Proposal

## Why

JaCoCo 0.8.16 实测：balance-server 已由上一批单测推到 0.8132，但 login-server **0.283**（1202 / 4246，达 0.80 还差 2194 指令）、central-server **0.535**（18936 / 35395，还差 9380 指令），两者仍不达标，导致 80% INSTRUCTION check 只能以注释显式留白。缺口明细：login 的 `AuthService` 680、12 个 0-covered 类共 920、3 个 handler ~700；central 的 47 个 0-covered 类共 4480、`JdbcStatusRepository` 1286、`GuildManager` 950 等。用户选择连续执行模式，分多批补齐两模块并使 check 可用。

## What Changes

- 分批新增 login-server / central-server 的定向单测，只改 `src/test`，不动生产代码、wrapper / 插件版本与 CI workflow。
- 每批独立跑 `-Dtest=` 定向测试与 JaCoCo 覆盖率对比，单独本地 commit；全部达标后取消三个模块 pom 中 check execution 的留白注释，启用 80% INSTRUCTION check 并跑 `verify` 验证。
- 测试代码按项目规则：CRLF 行尾、中文注释、import 分组（静态 import 在前）、4 空格 / 120 行宽；`src/test` 豁免 A10 与 Java 源文件规模。

## Capabilities

### New Capabilities
- `login-central-unit-tests`：两模块定向单测覆盖率达标、80% check 可用、生产代码与门禁不变的契约。

### Modified Capabilities
（无；不改动既有 capability 的行为）

## Impact

- 代码面：`login-server/src/test/java`、`central-server/src/test/java`，以及三份模块 pom 中 check execution 的注释解除。
- 验证面：分批 `-Dtest=`、`./mvnw verify` 的 `jacoco.csv` 对比、启用 check 后的 `verify`、`check_all.py` 12 步、`openspec validate`、容器 smoke。
- `git push` 由用户手动执行，本 change 只做本地 commit。
