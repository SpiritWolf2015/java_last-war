## 1. 连接池可枚举（只增不改）

- [x] 1.1 `common/src/main/java/com/gzc/just/play/last/war/common/connection/ServerConnectionManager.java`：
      `ConnectionPool` 新增 `getConnections()` 返回当前连接快照（不可变副本），不动 `getConnection()` 语义
- [x] 1.2 同文件：`ServerConnectionManager` 新增 `getChannels(ServerType)` 转发到连接池

## 2. SS 实例注册表（central 新增）

- [x] 2.1 新增 `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/connection/SceneServerRegistry.java`：
      `LinkedHashMap<Integer, Entry>` 按注册顺序保存 ssid →（channel、lastActiveMillis、battleNum）
- [x] 2.2 `register(int ssid, Channel)`：登记/覆盖实例；`unregister(int ssid)` 供后续使用
- [x] 2.3 `selectLeastLoadedSsid()`：只取 `channel.isActive()` 的实例，取 battleNum 最小者，平局取先注册者
- [x] 2.4 `findChannel(int ssid)`：返回该实例当前连接；未注册或不可用返回 null
- [x] 2.5 `addBattleNum(Integer ssid, int delta)`：归属为空时不动任何计数；结果不为负

## 3. 注册入口

- [x] 3.1 改 `central-server/.../handler/SsAskRegisteHandler.java`：注册成功时 `registry.register(ssid, channel)`

## 4. 按实例下发建战

- [x] 4.1 改 `central-server/.../service/MatchmakingService.java` 的 `sendCreateBattleToScene`：
      `selectLeastLoadedSsid()` → `findChannel(ssid)` → `NetUtils.sendServerMessage(...)`
- [x] 4.2 选不到实例（未注册或连接不可用）时返回 false 并记 warn，不退回 `trySendMsg` 的队首行为
- [x] 4.3 下发成功后 `addBattleNum(ssid, +1)`；归属 ssid 继续写入 `Battle.ssId`

## 5. 承载计数回收

- [x] 5.1 改 `central-server/.../battle/BattleManager.java` 的 `destroyBattle`：`battle.getSsId()` 非空时 -1
- [x] 5.2 改同文件 `removeOrphanBattle`：`battle.getSsId()` 非空时 -1

## 6. 测试

- [x] 6.1 新增 `central-server/src/test/.../connection/SceneServerRegistryTest.java`：
      跳过不可用连接 / 取承载数最小 / 平局取先注册者 / 无实例返回空 / 计数不为负 / 归属为空不动计数
- [x] 6.2 确认既有 `MatchmakingServiceCreateBattleTest` 等建战相关用例仍通过

## 7. 验证

- [x] 7.1 先导出 JDK 21：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
- [x] 7.2 定向回归：`mvn -pl central-server "-Dtest=SceneServerRegistryTest,BattleReconciliationServiceTest,MatchmakingServiceCreateBattleTest" test`
- [x] 7.3 全模块：`mvn test`
- [x] 7.4 `openspec validate align-cpp-ss-instance-routing` 通过

## 8. 收尾

- [x] 8.1 派 `doc-syncer` 回写 `docs/cppToJava/battle/SceneServerAnalysis/`（C++ `GetMiniBattleNumSS()` 原型、
      Java 落点、以及「不做 ping 新鲜判据」「计数双向」两处刻意差异）
- [x] 8.2 复核后提交（不 push）并归档
