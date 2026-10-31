## 1. 删除 scene 侧 battleId 水位

- [x] 1.1 删除 `scene-server/.../battle/manager/EnhancedBattleSessionManager.java:48` 的
      `private static final AtomicLong BATTLE_ID_GENERATOR = new AtomicLong(1000);`
- [x] 1.2 删除 `:71` 的 `BATTLE_ID_GENERATOR.updateAndGet(cur -> Math.max(cur, battleId));`
- [x] 1.3 若 `java.util.concurrent.atomic.AtomicLong` 因此不再被使用，删除该 import
- [x] 1.4 删除前用 `grep -rn BATTLE_ID_GENERATOR` 复核 `src/main` 与 `src/test` 零读取点

## 2. 验证

- [x] 2.1 先导出 JDK 21：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
- [x] 2.2 定向回归：
      `mvn -pl scene-server "-Dtest=EnhancedBattleSessionManagerDuplicateBattleTest,BattleSessionRuntimeFactoryTest,BattleActorRuntimeTest" test`
- [x] 2.3 全模块：`mvn test`
- [x] 2.4 `openspec validate remove-dead-battle-id-generator` 通过

## 3. 收尾

- [x] 3.1 `docs/cppToJava/battle/SceneServerAnalysis/08-Java迁移代码对照表.md` 登记条目
      （本 change 无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节注明不同步 details）
- [x] 3.2 同步更新同文件 §12/§16 中「重复建战路径无运行日志实证」的【待确认】段落：
      35 个 .log（95 MB）里 `CreateBattleResponse` 94 次、`EnterBattle` 93 次，而三条 marker 零命中，
      且 `com.gzc.just.play.last.war` 日志级别为 INFO（marker 是 INFO/WARN，触发必留下）
- [x] 3.3 提交（不 push）后归档
