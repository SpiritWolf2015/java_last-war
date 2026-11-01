## 1. 补齐路由

- [x] 1.1 改 `scene-server/.../handler/ReportGCMsgHandler.java`：新增常量 `MSG_ID_ASK_QUICK_BATTLE_END = 16412`、
      switch 分支、以及 `handleQuickBattleEnd(nsid, bytes, ctx)`（解析 + resolveGuid + `submitPlayerMessageByUser`）
- [x] 1.2 改 `scene-server/.../battle/processor/VirtualThreadBattleMessageProcessor.java`：新增 case →
      `virtualThreadBattleMessageHandler.handleQuickBattleEnd(playerId)`

## 2. 测试

- [x] 2.1 `ReportGCMsgHandlerRoutingTest`：新增 `AskQuickBattleEnd` 从 Gate 入口转发的用例
- [x] 2.2 `VirtualThreadBattleMessageProcessorRoutingTest`：新增战斗线程分发用例

## 3. 验证

- [x] 3.1 先导出 JDK 21：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
- [x] 3.2 定向回归：
      `mvn -pl scene-server "-Dtest=ReportGCMsgHandlerRoutingTest,VirtualThreadBattleMessageProcessorRoutingTest" test`
- [x] 3.3 全模块：`mvn test`
- [x] 3.4 `openspec validate fix-quick-battle-end-routing` 通过

## 4. 收尾

- [x] 4.1 提交（不 push）并归档
