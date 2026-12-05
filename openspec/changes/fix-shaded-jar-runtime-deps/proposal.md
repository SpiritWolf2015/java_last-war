# Proposal（修复可执行 fat jar 的两项运行期缺类/插件缓存缺陷）

## Why

`python scripts/lastwar.py run` 启动 `all-in-one-1.0.0-exec.jar` 时暴露两项构建缺陷：

1. 启动即 `NoClassDefFoundError: com/google/common/collect/ImmutableSet`，调用栈在
   `DaggerLoginRootComponent$LoginRootComponentImpl.handlers` → 无法启动。
   Guava 是 `dagger-compiler`（`provided`）的传递依赖，Dagger 编译期生成代码引用了
   `ImmutableSet`，但 `provided` 不打进 shaded jar。
2. 启动日志先刷一屏 `Unrecognized format specifier [d]` / `[thread]` / `[level]` 等，
   Log4j2 的 PatternLayout 转换器未注册。shade 把两个依赖的同名
   `META-INF/org/apache/logging/log4j/core/config/plugins/Log4j2Plugins.dat` 直接覆盖，
   留下 `nacos-log4j2-adapter` 的 129 字节缓存，丢掉 `log4j-core` 的 21343 字节缓存。

两项都在 `pom.xml` 的构建配置层，与业务代码无关。

## What Changes

- root `pom.xml` 把 `com.google.guava:guava:33.0.0-jre` 提升为所有模块继承的 compile 依赖，
  让 7 个 `-exec.jar`（`common` 无 main 不生成）都含 `com/google/common/collect/ImmutableSet.class`。
- `maven-shade-plugin` 增加 `PluginsCacheFileTransformer`（`com.github.edwgiz` 提供的
  plugin 依赖）作为 transformer，合并各依赖的 `Log4j2Plugins.dat` 而不是互相覆盖。
- 新增构建产物断言与启动实测作为验证口径；不改任何 Java 源码、proto 与线格式。

## Capabilities

### New Capabilities
- `shaded-exec-jar`：可执行 fat jar SHALL 自带运行期所需的编译期生成代码依赖与
  完整的 Log4j2 插件缓存。

## Impact

- 改动面：`pom.xml` 一处（依赖 + shade plugin 配置），以及 openspec 产物。
- 需重新 `build` 生成 7 个 `-exec.jar`（`common` 无 main 不生成）；验证覆盖产物内容、启动实测、全量测试与 12 步门禁。
- 无 C++ 语义变更，按 `移植文档沉淀规则.md` 不同步对应服务器知识库。
- 仅本地 commit，SHALL NOT `git push`。
