## 1. SS 身份的连接级载体

- [x] 1.1 新增 `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/connection/SceneServerIdentity.java`：
      持有 `io.netty.util.AttributeKey<Integer> SS_ID` 与 `readSsid(Channel)` / `writeSsid(Channel, int)` 静态方法
- [x] 1.2 改 `central-server/.../handler/SsAskRegisteHandler.java`：注册成功时把 `request.getSsid()` 写入连接
      （对齐 C++ `ICSSSInfo::GetSSID()` 的来源）

## 2. 战斗归属字段与写入

- [x] 2.1 改 `central-server/.../battle/model/Battle.java`：新增 `private Integer ssId;`（`null` = 未登记）与 getter/setter，
      字段注释用 Javadoc 说明「null 表示未登记，对账清理时跳过」
- [x] 2.2 改 `central-server/.../battle/BattleManager.java` 的 `registerSceneBattle(...)`：增加 `Integer ssId` 入参并写入 battle
- [x] 2.3 改 `central-server/.../service/MatchmakingService.java`：`sendCreateBattleToScene` 发送成功后
      读取目标 SCENE_SERVER 连接的 ssid，透传给 `registerBattleSnapshot` → `registerSceneBattle`

## 3. 对账过滤

- [x] 3.1 改 `central-server/.../battle/BattleReconciliationService.java` 的 `reconcile(...)`：增加上报方 ssid 入参
- [x] 3.2 按归属过滤：只把「battle.getSsId() 等于上报方 ssid」的战斗纳入孤儿差集；
      上报方 ssid 为 null 或 battle.getSsId() 为 null 时跳过清理并记 warn
- [x] 3.3 续号保持无条件：`battleIdGenerator.raiseTo(maxBattleId)` 不受归属过滤影响
- [x] 3.4 改 `central-server/.../handler/SyncAllBattleInfoHandler.java`：从 ctx.channel() 读 ssid 并传入，
      日志补充 ssid 字段

## 4. 测试

- [x] 4.1 更新 `central-server/src/test/.../battle/BattleReconciliationServiceTest.java` 现有 4 个用例以适配新签名
- [x] 4.2 新增用例：多 SS 场景下只清上报方名下的孤儿，其它 SS 的战斗保留
- [x] 4.3 新增用例：上报方身份未知时不清理任何战斗（漏删优于误删）
- [x] 4.4 新增用例：战斗归属未登记时该战斗被跳过

## 5. 验证

- [x] 5.1 先导出 JDK 21：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
- [x] 5.2 定向回归：`mvn -pl central-server "-Dtest=BattleReconciliationServiceTest,MatchmakingServiceCreateBattleTest" test`
- [x] 5.3 全模块：`mvn test`
- [x] 5.4 `openspec validate align-cpp-reconcile-ss-ownership` 通过

## 6. 收尾

- [x] 6.1 派 `doc-syncer` 回写 `docs/cppToJava/battle/SceneServerAnalysis/`（把 `08` §17 的
      「孤儿对账的 SS 归属过滤」改为已对齐；`02-Battle主循环-battleId来源与CS-SS对账.md` §13.3 标注已修复）
- [x] 6.2 复核后提交（不 push）并归档
