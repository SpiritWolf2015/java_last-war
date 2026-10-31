## 1. 删除 network/broadcast 包

- [x] 1.1 删除 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/network/broadcast/MessageBroadcaster.java`
- [x] 1.2 删除同目录 `BattlePlayerConnection.java`（仅被 `MessageBroadcaster` 引用）
- [x] 1.3 删除同目录 `BroadcastQueue.java`（仅被 `MessageBroadcaster` 引用）
- [x] 1.4 删除同目录 `BroadcastMessage.java`（仅在该包内流转）
- [x] 1.5 删除前用全库 grep（含 `src/test`）复核四个类零外部引用，确认 `MessageBroadcasterBenchmark`
      使用的是自己的内部静态类而非被测类

## 2. 清理 BattleService 的注入与启动

- [x] 2.1 删除 `scene-server/.../battle/service/BattleService.java:81` 的 `messageBroadcaster` 字段与其 `@Autowired`
- [x] 2.2 删除 `:91-96` 的 `@PostConstruct public void startBroadcaster()`
- [x] 2.3 确认 `BattleService` 不再 import 被删包下的任何类型

## 3. 同步规则文本

- [x] 3.1 改 `.codebuddy/rules/虚拟线程使用规则.md` 第 6 节例外清单：移除 `MessageBroadcaster`，
      保留 `BattleActorRuntime` 的长期线程例外
- [x] 3.2 commit message 注明「MessageBroadcaster 已删除，例外条目同步移除」

## 4. 验证

- [x] 4.1 先导出 JDK 21：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
- [x] 4.2 全模块编译：`mvn clean compile -DskipTests`（确认无残留引用）
- [x] 4.3 测试编译 + 定向回归：
      `mvn -pl scene-server "-Dtest=BattleActorRuntimeTest,BattleLifecycleCoordinatorTest,BattlePlayerMembershipServiceTest" test`
- [x] 4.4 全模块：`mvn test`
- [x] 4.5 `openspec validate remove-unused-message-broadcaster` 通过

## 5. 收尾

- [x] 5.1 更新 `docs/cppToJava/battle/SceneServerAnalysis/08-Java迁移代码对照表.md` §15 的「广播线程」条目为已处理
      （本 change 无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节注明不同步 details）
- [x] 5.2 提交（不 push）
