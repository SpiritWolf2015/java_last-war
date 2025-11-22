# 战斗系统快速参考指南

## 快速开始

### 1. 创建战斗
```bash
curl -X POST "http://localhost:8085/api/battle/create?battleType=PVP&mapId=1&maxPlayers=2"
```

### 2. 玩家加入
```bash
# 玩家1加入
curl -X POST "http://localhost:8085/api/battle/1001/join?userId=1&nickname=Player1&characterId=100"

# 玩家2加入
curl -X POST "http://localhost:8085/api/battle/1001/join?userId=2&nickname=Player2&characterId=101"
```

### 3. 开始战斗
```bash
curl -X POST "http://localhost:8085/api/battle/1001/start"
```

### 4. 记录操作
```bash
# 玩家1杀死玩家2
curl -X POST "http://localhost:8085/api/battle/player/1/kill/2"

# 玩家2受到伤害
curl -X POST "http://localhost:8085/api/battle/player/2/damage?damage=100"
```

### 5. 结束战斗
```bash
curl -X POST "http://localhost:8085/api/battle/1001/end?winnerTeamId=1"
```

---

## 核心类速查表

### BattleInfo
```java
// 创建战斗
BattleInfo battle = new BattleInfo();
battle.setBattleId(1001L);
battle.setStatus(BattleInfo.BattleStatus.WAITING);
battle.setBattleType(BattleInfo.BattleType.PVP);

// 查询战斗
BattleInfo battle = battleService.getBattleInfo(1001L);
```

### BattleUserInfo
```java
// 创建玩家信息
BattleUserInfo userInfo = new BattleUserInfo();
userInfo.setUserId(1L);
userInfo.setCharacterId(100L);
userInfo.setTeamId(1);

// 记录操作
userInfo.addKill();        // 增加杀敌
userInfo.addDeath();       // 增加死亡
userInfo.takeDamage(50);   // 受伤
userInfo.recoverHealth(30); // 恢复
```

### BattleService
```java
// 创建战斗
BattleInfo battle = battleService.createBattle(
    BattleInfo.BattleType.PVP, 1, 2, null, null);

// 玩家加入
battleService.joinBattle(battleId, userId, nickname, characterId);

// 玩家离开
battleService.leaveBattle(userId);

// 开始战斗
battleService.startBattle(battleId);

// 结束战斗
BattleRecord record = battleService.endBattle(battleId, 1);

// 查询
BattleInfo battle = battleService.getBattleInfo(battleId);
BattleUserInfo stats = battleService.getPlayerBattleStats(userId);
List<BattleInfo> battles = battleService.getActiveBattles();
```

### BattleSessionManager
```java
// 创建战斗
BattleInfo battle = manager.createBattle(BattleType.PVP, mapId, 2);

// 管理玩家
manager.addPlayerToBattle(battleId, userInfo);
manager.removePlayerFromBattle(userId);

// 查询
BattleInfo battle = manager.getBattle(battleId);
BattleInfo userBattle = manager.getUserBattle(userId);

// 统计
int count = manager.getActiveBattleCount();
```

---

## API速查表

| 方法 | 路径 | 参数 | 返回值 |
|------|------|------|--------|
| POST | /api/battle/create | battleType, mapId, maxPlayers | battleId, battle |
| GET | /api/battle/{battleId} | battleId | battle |
| GET | /api/battle/user/{userId} | userId | battle |
| GET | /api/battle/active | - | battles[], count |
| GET | /api/battle/active/count | - | activeBattleCount |
| POST | /api/battle/{battleId}/join | userId, nickname, characterId | success, battle |
| POST | /api/battle/{battleId}/leave | userId | success |
| POST | /api/battle/{battleId}/start | battleId | success, battle |
| POST | /api/battle/{battleId}/end | winnerTeamId | success |
| GET | /api/battle/player/{userId}/stats | userId | stats |
| POST | /api/battle/player/{userId}/kill/{targetId} | - | success |
| POST | /api/battle/player/{userId}/damage | damage | success, currentHealth |

---

## 状态流转

### 战斗状态
```
WAITING (等待中)
  ↓ startBattle()
IN_PROGRESS (进行中)
  ↓ endBattle()
FINISHED (已结束)

WAITING
  ↓ cancelBattle()
CANCELLED (已取消)
```

### 玩家状态
```
未加入 → 加入(WAITING)
       → 选择角色(LOADING)
       → 加载完成(IN_PROGRESS)
       → 战斗结束(FINISHED)
       → 离开(未加入)
```

---

## 消息处理速查

| 消息 | 处理方法 | 参数 |
|------|----------|------|
| 进入战斗 | handleAskEnterBattle | userId, battleId, nickname, characterId |
| 选择角色 | handleSelectCharacter | userId, characterId, heroTypeId |
| 加载完成 | handleLoadBattleComplete | userId |
| 攻击 | handlePlayerAttack | userId, targetId, skillId |
| 移动 | handlePlayerMove | userId, direction, posX, posY |
| 停止移动 | handleStopMove | userId |
| 购买物品 | handleBuyGoods | userId, goodsId, quantity |
| 使用物品 | handleUseGoods | userId, goodsId, targetId |
| 锁定目标 | handleLockTarget | userId, targetId |
| 掉线 | handlePlayerDisconnect | userId |
| 快速结束 | handleQuickBattleEnd | userId |

---

## 配置项

### BattleSessionManager
```java
// 战斗ID生成 - 从1000开始
battleIdGenerator.incrementAndGet()

// 超时时间
long timeoutThreshold = 5 * 60 * 1000; // 5分钟
```

### BattleHeartbeatManager
```java
// 心跳间隔
private static final long HEARTBEAT_INTERVAL = 1000; // 1秒

// 日志输出频率
if (heartbeatCount % 10 == 0) { // 每10秒输出一次
    logHeartbeatStatus();
}
```

---

## 常见操作

### 创建2v2战斗并开始
```java
// 创建
BattleInfo battle = battleService.createBattle(
    BattleInfo.BattleType.PVP, 1, 4, null, null);

// 玩家1加入
battleService.joinBattle(battle.getBattleId(), 1, "Player1", 100);

// 玩家2加入
battleService.joinBattle(battle.getBattleId(), 2, "Player2", 101);

// 玩家3加入
battleService.joinBattle(battle.getBattleId(), 3, "Player3", 102);

// 玩家4加入
battleService.joinBattle(battle.getBattleId(), 4, "Player4", 103);

// 开始
battleService.startBattle(battle.getBattleId());
```

### 记录战斗过程
```java
// 玩家1击杀玩家2
battleService.recordPlayerKill(1, 2);

// 玩家3受伤
battleService.playerTakeDamage(3, 100);

// 玩家4恢复生命
battleService.playerRecoverHealth(4, 50);

// 检查玩家统计
BattleUserInfo stats = battleService.getPlayerBattleStats(1);
System.out.println("击杀: " + stats.getKillCount());
System.out.println("生命: " + stats.getCurrentHealth());
```

### 查询战斗信息
```java
// 获取特定战斗
BattleInfo battle = battleService.getBattleInfo(1001);

// 获取用户所在战斗
BattleInfo userBattle = battleService.getUserBattle(1);

// 获取所有活跃战斗
List<BattleInfo> battles = battleService.getActiveBattles();
System.out.println("活跃战斗数: " + battles.size());

// 获取活跃战斗数量
int count = battleService.getActiveBattleCount();
```

---

## 数据结构

### 战斗包含的信息
```
BattleInfo {
  battleId: 1001
  status: IN_PROGRESS
  battleType: PVP
  mapId: 1
  maxPlayers: 2
  startTime: 1700000000000
  duration: 120000
  
  team1Players: [1]
  team2Players: [2]
  
  battleUsers: [
    {
      userId: 1, nickname: "Player1", teamId: 1, 
      killCount: 5, deathCount: 0, currentHealth: 100
    },
    {
      userId: 2, nickname: "Player2", teamId: 2,
      killCount: 0, deathCount: 1, currentHealth: 0
    }
  ]
}
```

---

## 错误处理

### 检查战斗是否存在
```java
BattleInfo battle = battleService.getBattleInfo(battleId);
if (battle == null) {
    // 战斗不存在
    log.warn("战斗不存在: battleId={}", battleId);
}
```

### 检查玩家是否在战斗中
```java
BattleInfo battle = battleService.getUserBattle(userId);
if (battle == null) {
    // 玩家不在任何战斗中
    log.warn("玩家不在战斗中: userId={}", userId);
}
```

### 检查战斗是否已满
```java
BattleInfo battle = battleService.getBattleInfo(battleId);
if (battle.isFull()) {
    // 战斗已满
    log.warn("战斗已满: battleId={}", battleId);
}
```

---

## 日志检查

### 查看战斗创建日志
```
[BattleSessionManager] 创建新战斗: battleId=1001, type=PVP, mapId=1
```

### 查看玩家加入日志
```
[BattleSessionManager] 玩家加入战斗: userId=1, battleId=1001, 战斗人数=1
```

### 查看战斗开始日志
```
[BattleSessionManager] 战斗开始: battleId=1001, 玩家数=2
```

### 查看战斗结束日志
```
[BattleSessionManager] 战斗结束: battleId=1001, 持续时间=120000ms
```

### 查看心跳日志
```
[BattleHeartbeatManager] 战斗心跳状态 - 心跳计数: 10, 活跃战斗数: 2, 时间: 2025-11-22 12:34:56
```

---

## 性能建议

### 内存优化
```
- 定期检查和清理已完成的战斗
- 使用战斗记录而不是长期保存战斗对象
- 考虑使用Redis缓存活跃战斗列表
```

### 查询优化
```
- 使用userId直接查询用户战斗 (O(1))
- 避免遍历所有战斗 (O(n))
- 使用活跃战斗列表而不是所有战斗
```

### 并发优化
```
- 使用ConcurrentHashMap保证线程安全
- 心跳处理使用@Scheduled异步执行
- 数据库操作使用异步处理（待实现）
```

---

## 扩展点

### 添加新的消息处理
```java
// 在BattleMessageHandler中添加
public void handleNewOperation(Long userId, ...) {
    var userInfo = battleService.getPlayerBattleStats(userId);
    // 处理逻辑
}

// 在BattleController中添加对应的API
@PostMapping("/player/{userId}/newop")
public ResponseEntity<Map<String, Object>> newOperation(...) {
    // API逻辑
}
```

### 添加新的统计指标
```java
// 在BattleUserInfo中添加
private Integer damageDealt;
private Integer damageReceived;
private Integer healsProvided;

// 在战斗结束时统计
record.addDamage(userInfo.getDamageDealt());
```

### 集成数据库存储
```java
// 在BattleService中添加
@Autowired
private BattleRecordRepository repository;

public void saveBattleRecord(BattleRecord record) {
    repository.save(record);
}
```

---

## 常见问题

### Q: 如何验证战斗是否开始？
A: 检查 `battle.getStatus() == BattleStatus.IN_PROGRESS`

### Q: 如何获取玩家的当前生命值？
A: `battleService.getPlayerBattleStats(userId).getCurrentHealth()`

### Q: 如何检查战斗是否已满？
A: `battle.isFull()` 或 `battle.getPlayerCount() >= battle.getMaxPlayers()`

### Q: 心跳间隔是多少？
A: 1秒（1000毫秒），可在BattleHeartbeatManager中配置

### Q: 战斗超时时间是多少？
A: 5分钟（300秒），可在BattleSessionManager中配置

---

**最后更新**: 2025-11-22  
**版本**: 1.0.0  
**维护者**: AI助手
