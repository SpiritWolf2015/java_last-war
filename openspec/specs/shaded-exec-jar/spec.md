# shaded-exec-jar Specification

## Purpose

保证可执行 fat jar 自带编译期生成代码所需的运行期依赖，并合并各依赖的 Log4j2 插件缓存，
使 `-exec.jar` 能独立启动且日志格式可用，改动收敛在构建配置层。

## Requirements

### Requirement: 可执行 fat jar SHALL 自带编译期生成代码的运行期依赖

Dagger 编译期生成代码引用的 Guava 类 SHALL 由 compile 依赖提供并打进每个 `-exec.jar`，SHALL NOT 因 `provided` 传递依赖导致运行期 `NoClassDefFoundError`。

#### Scenario: 依赖随包分发

- **WHEN** 重新构建 7 个 `-exec.jar`（`common` 无 main 不生成）并检查产物
- **THEN** 每个 jar SHALL 含 `com/google/common/collect/ImmutableSet.class`
- **AND THEN** `dagger-compiler` 的 scope 与 Dagger 生成代码 SHALL 保持不变

### Requirement: shaded jar SHALL 合并完整的 Log4j2 插件缓存

多个依赖含同名 `Log4j2Plugins.dat` 时 SHALL 用专用 transformer 合并，SHALL NOT 互相覆盖，SHALL NOT 用追加或排除的方式丢失任一份插件定义。

#### Scenario: 缓存合并与日志可用

- **WHEN** 重新构建并检查 `-exec.jar` 的插件缓存
- **THEN** SHALL 存在合并后的 `META-INF/org/apache/logging/log4j/core/config/plugins/Log4j2Plugins.dat`，包含 `log4j-core` 与 Nacos 适配器两侧插件，SHALL NOT 是单份 129 字节缓存
- **AND THEN** 启动 `-exec.jar` 时 SHALL NOT 出现 `Unrecognized format specifier` 或 `Unrecognized conversion specifier`

### Requirement: 修复 SHALL 由构建配置与产物断言闭环

改动 SHALL 收敛在构建配置层，并以产物内容、启动实测、全量测试与门禁共同验证，SHALL NOT 改动 Java 源码、proto 或线格式。

#### Scenario: 全量验证

- **WHEN** 完成构建与产物检查后启动 all-in-one
- **THEN** 启动日志 SHALL NOT 出现 `NoClassDefFoundError` 与 `Unrecognized format specifier`，SHALL 出现正常启动与编排日志，按精确 pid 停止后不残留进程
- **AND THEN** `mvn test`（8 模块）、`python scripts/ci/check_all.py` 12 步与 `openspec validate` SHALL 全绿
