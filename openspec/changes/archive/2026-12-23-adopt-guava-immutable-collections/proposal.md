# Proposal

## Why

上一轮 change `enforce-cross-scope-immutable-di-dep` 把进程级只读快照的裸数组改成了 `List.copyOf` 产生的 JDK 不可变集合，但字段声明仍是 `List<Boolean>` / `List<TriBlockDir>`：不可变性只体现在构造期实现里，读者必须追到构造器才能确认，类型本身不自证。更重要的是，该轮新写的 `check_cross_scope_dependency.py` 用带单词边界的 `\b(?:Map|List|Set|...)\s*<` 识别集合字段，对 `ImmutableList<...>` 与 `ArrayList<...>` 这类「前缀 + 集合名」的类型名均不成立，构成判据盲区：把字段改成 Guava 不可变集合后门禁表面全绿，实则是没看见该字段，且日后退回可变实现也抓不到。本 change 用工程已有的 Guava `Immutable*` 让不可变性在类型上自证，同时补齐判据识别范围。

## What Changes

- 把进程级只读快照类型的不可变集合字段从 JDK 接口类型改为 Guava `ImmutableList` / `ImmutableMap`，构造期仍做归一化与防御性拷贝；构造器入参保留 `List` / `Map` 接口类型，避免波及既有测试构造点。
- 扩展 `check_cross_scope_dependency.py` 的集合类型识别与不可变初始化识别，覆盖 Guava `Immutable*` 及常见可变集合实现；补 `--self-test` 具名真红与语义锁断言，消除"没看见即合规"的盲区。
- 同步现行规则文档、`openspec/config.yaml`、评审维度、agent 检查表与架构原则检查项的措辞，使"不可变集合"口径同时覆盖 JDK 与 Guava 两类实现；归档的 change 文档按只增不改留档不动。
- **BREAKING**（仅对补丁发布）：字段类型与方法返回类型变化属 P1 结构变更，须走停服更新而非 JVM 热更 patch；日常开发不受限。

## Capabilities

### New Capabilities

（无。）

### Modified Capabilities

- `cross-scope-di-immutability`: 新增一条 requirement——门禁 SHALL 识别 Guava 不可变集合与常见可变集合实现，SHALL NOT 因类型名前缀导致集合字段漏判；既有 4 条 requirement 文本不改。

## Impact

- 触及 A10（一文件一主体与热更友好源码形态）、A1（线程边界与职责边界不得下沉）与 `线程归属与零额外加锁规则` 规则 2「跨线程只投递不可变命令或快照」：只改变"发布后只读"的表达方式与判据精度，不改变线程模型与共享语义。
- 触及 `.codebuddy/rules/BattleSession拆分开发规则.md` 4.1.3 的 J10 条款与 4.1.2 表格：J10 判据从"JDK 不可变集合"扩为"JDK 或 Guava 不可变集合"，既有 J1~J9 条款与 Why / How to apply 结构不变。
- **不新增外部依赖**：`com.google.guava:guava:33.0.0-jre` 已是 root pom 的 compile 依赖（`pom.xml:74-75`、`pom.xml:409-410`），因 Dagger 生成代码引用 `ImmutableSet` 而必须打进各 `-exec.jar`。本 change 只是首次在业务源码里使用其公开 API，属已有依赖的合理复用，不是新增第三方库。
- 改动面：`scene-server` 的 `move/astar` 包 3 个文件；`scripts/ci/check_cross_scope_dependency.py` 与 `common/.../CrossScopeDependencyContractTest.java`；现行规则文档与执行点配置。不触及 `BattleSession`、不改协议 / 线格式、不新增 Spring 容器注解、不放宽任何既有门禁与基线语义。
- 与 `cross_scope_dependency_allowlist.txt` 的 47 条待收口目标不冲突：本轮只读快照目标已销项，基线计数不变。
