# Design（2026-12-05 · 修复可执行 fat jar 两项构建缺陷）

## 立项实测（动手前）

| 项 | 实测 |
|---|---|
| 缺类 | `all-in-one-1.0.0-exec.jar` 中 `com/google/common/` 条目数 0；`ImmutableSet.class` / `ImmutableList.class` 均不存在；`dagger/internal/SetBuilder.class` 存在 |
| 生成代码引用 | 6 个模块（balance / central / gate / login / robot-client / scene-server）的 `target/generated-sources/annotations` 共 6 处 `import com.google.common.collect.ImmutableSet`，全都只用该类；`DaggerLoginRootComponent.java:102` 为 `ImmutableSet.<SimpleMessageHandler>copyOf(provideHandlers())` |
| Guava 来源 | `mvn -pl all-in-one dependency:tree`：`com.google.dagger:dagger-compiler:2.51.1:provided` → `com.google.guava:guava:33.0.0-jre:provided`；各模块把 `dagger-compiler` 声明为 `provided`，传递依赖也是 `provided` |
| 本地仓库 | `D:/soft/green/mavenRepo/com/google/guava/guava/33.0.0-jre/guava-33.0.0-jre.jar` 已存在；root `pom.xml` 的 `dependencyManagement` 无 guava 条目，`<dependencies>`（385 行起）为所有模块继承 |
| 插件缓存 | 137 个 classpath jar 中 2 个含 `META-INF/org/apache/logging/log4j/core/config/plugins/Log4j2Plugins.dat`：`nacos-log4j2-adapter-2.5.2.jar` 129 字节、`log4j-core-2.23.1.jar` 21343 字节 |
| 覆盖结果 | exec jar 内该文件 129 字节 ⇒ 留下 Nacos 适配器的小缓存，`log4j-core` 的 `%d` / `%thread` / `%level` 等转换器全丢 |
| shade 配置 | `maven-shade-plugin` 3.6.0，`filters` 只排签名文件与 `module-info.class`，`transformers` 只有 `ServicesResourceTransformer` 与 `ManifestResourceTransformer`；3.6.0 自身无 Log4j2 缓存转换器 |
| 可用转换器 | `com.github.edwgiz:maven-shade-plugin.log4j2-cachefile-transformer:2.15.0` 已可下载，类 `com.github.edwgiz.maven_shade_plugin.log4j2_cache_transformer.PluginsCacheFileTransformer` |
| 启动方式 | `scripts/lastwar.py run` 前台执行 `java -jar all-in-one/.../all-in-one-1.0.0-exec.jar --mode=ALL_IN_ONE`；需 JDK 21 与 Nacos 8848 |

## 决策

### D1 · Guava 提升为 compile 依赖

在 root `pom.xml` 的 `<dependencies>` 增加 `com.google.guava:guava:33.0.0-jre`（compile），
版本同时登记到 `dependencyManagement`，与 `dagger-compiler` 的传递版本一致，避免版本漂移。
放 root 而非 `all-in-one/pom.xml`：6 个模块各自的 `-exec.jar` 也需要该类。
SHALL NOT 改 Dagger 生成策略或 `dagger-compiler` 的 scope。

### D2 · 合并 Log4j2Plugins.dat

在 `maven-shade-plugin` 的 `<dependencies>` 里加
`com.github.edwgiz:maven-shade-plugin.log4j2-cachefile-transformer:2.15.0`（仅 plugin classpath），
并在 `<transformers>` 加 `PluginsCacheFileTransformer`，把两份缓存合并为一份。
SHALL NOT 用 `AppendingTransformer`（二进制索引拼接无效）、SHALL NOT 用 filters 排除
Nacos 适配器的缓存（会丢 Nacos 插件）。该 artifact 的 `maven-shade-plugin`（provided）与
`junit-jupiter-api`（test）不会传递进 plugin classpath，其余 `log4j-*` 与 `commons-io`
是转换器自身所需，无需排除。

### D3 · 验收口径

1. `python scripts/lastwar.py build` 重新生成 7 个 `-exec.jar`（`common` 无 main 不生成）。
2. 逐包断言：每个 jar SHALL 含 `com/google/common/collect/ImmutableSet.class` 与
   `META-INF/org/apache/logging/log4j/core/config/plugins/Log4j2Plugins.dat`，且缓存 SHALL NOT
   仍是单份 129 字节。
3. 带超时启动 `all-in-one` 实测：SHALL NOT 出现 `Unrecognized format specifier` 或
   `NoClassDefFoundError`，SHALL 出现正常启动日志；按精确 pid 停止，SHALL NOT 批量杀 java。
4. `mvn test`（8 模块）、`python scripts/ci/check_all.py` 12 步、`openspec validate` 全绿。

## Risks / Trade-offs

- **[新增 plugin 依赖]** 转换器来自第三方 artifact，只在构建期进 plugin classpath，不进业务 jar；
  已在本地仓库验证可用。其传递依赖需显式排除以免拉入 log4j 2.15.0 与 shade 3.2.4。
- **[jar 体积]** Guava 约 3 MB，会进每个 exec jar；这是运行期真实需要的依赖，不算冗余。
- **[范围]** 不动任何 Java 源码、proto、线格式与启动脚本。

## 实施复核（2026-12-05 · 收尾前）

- root `pom.xml` 增加 guava 的 `dependencyManagement` 版本与 root `<dependencies>` compile 条目；
  `maven-shade-plugin` 增加 `PluginsCacheFileTransformer` 的 plugin 依赖与 transformer。
  `python scripts/lastwar.py --java-home D:/soft/green/jdk/konaJdk/21 build` 全 8 模块 BUILD SUCCESS。
- 产物实测：7 个 `-exec.jar` 全部含 `com/google/common/collect/ImmutableSet.class`，
  且 `Log4j2Plugins.dat` 均为合并后的 21456 字节（修复前 129 字节）；缓存字节里同时含
  `NacosClientPropertiesLookup` 与 `PatternLayout` / `converter`，确认两侧插件都在。
- 启动实测用 JDK 21 绝对路径带超时启动 `all-in-one-1.0.0-exec.jar`，按精确 pid 停止：
  两次日志中 `Unrecognized format specifier` / `Unrecognized conversion specifier` /
  `NoClassDefFoundError` / `Exception in thread` 均为 0，日志格式恢复正常
  （`日期 [线程] 级别 logger - 消息`），出现 `Starting Last War All-in-One Server Application`
  与 5 服编排日志；进程退出后 5 个业务端口全部释放，无残留进程。
- 立项表述订正：`common` 无 main 不生成 exec jar，实际是 7 个而非 8 个；转换器 artifact 的
  provided/test 传递依赖不进 plugin classpath，无需排除。
- 验证：`mvn test`（8 模块）exit=0、`check_all.py` 12 步 `ALL CHECKS PASSED`、
  `openspec validate --changes --specs` 152 passed 0 failed。

### 越界发现（范围外，仅登记不改）

加长启动到 28 秒后 `GateServer` 启动因**独立缺口**失败：
`MessageHandlerManager.checkMissingDeserializers` 报 `MatchMessageForwarder` 的 8286 / 8500
缺 deserializer。原因是上一个 change `port-login-profile-completion` 给
`gate-server/.../CentralMessageForwarder.java:37-38` 的 `@GcForward` 补了 8286 / 8500，
但 `gate-server/.../config/GateServerDeserializerConfig.java` 没有对应的
`@MessageDeserializer` 登记。这与本轮两项构建缺陷无关，SHALL 另开 change 处理，
本轮不静默扩范围，也不把「5 个端口全部 OPEN」写进验收口径。

## 架构原则对照

- 编译期 DI 图：不改 Dagger 生成代码与图结构，只补其运行期依赖。
- 冻结线格式 / C++ 语义：无涉；本轮为纯构建配置修复。
