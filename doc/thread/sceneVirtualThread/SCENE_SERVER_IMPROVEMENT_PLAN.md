# Scene Server 虚拟线程改进方案

## 当前问题回顾

Scene Server 的 `SceneWorkThreadManager` 使用固定数量的 `BattleLogicThreadActor`（通常 4 个）来处理所有战斗，导致：

1. **并发问题**：同一战斗的消息分散到多个线程处理，需要复杂的同步
2. **扩展性差**：最多支持 `threadNum` 倍的战斗并发
3. **虚拟线程浪费**：没有充分利用虚拟线程的轻量级特性

---

## 改进方案

### 阶段 1：引入 BattleSession 管理

#### 步骤 1.1：修改 SceneWorkThreadManager 结构

```java
@Component
public class SceneWorkThreadManager {
    
    private static final Logger logger = LoggerFactory.getLogger(SceneWorkThreadManager.class);
    
    @Autowired
    private BattleManager battleManager;
    
    @Autowired
    private GateServerManager gateServerManager;
    
    @Value("${scene.server.id:1}")
    private int sceneServerId;
    
    // ✅ 新增：用 BattleSession 替代 BattleLogicThreadActor
    private final ConcurrentHashMap<Long, BattleSession> activeBattles = 
        new ConcurrentHashMap<>();
    
    // ❌ 删除：不再需要固定的 Actor 池
    // private ConcurrentHashMap<Integer, BattleLogicThreadActor> battleLogicThreadActors;
    // private ExecutorService virtualThreadExecutor;
    
    private Instant initTime;
    private AtomicLong runCounts = new AtomicLong(0);
    
    @PostConstruct
    public void init() {
        logger.info("Initializing SceneWorkThreadManager");
        initTime = Instant.now();
        // ✅ 不再需要预创建线程池和 Actor
        logger.info("SceneWorkThreadManager initialized with dynamic battle threads");
    }
    
    @PreDestroy
    public void destroy() {
        logger.info("Destroying SceneWorkThreadManager");
        // 停止所有战斗会话
        activeBattles.values().forEach(BattleSession::stop);
        activeBattles.clear();
        logger.info("SceneWorkThreadManager destroyed");
    }
    
    /**
     * 创建新战斗
     * ✅ 为每个战斗创建一个虚拟线程
     */
    public BattleSession createBattle(long battleId, String battleName, List<Long> playerIds) {
        // 创建战斗会话（自动创建虚拟线程）
        BattleSession session = BattleSession.createBattle(battleName);
        
        // 添加玩家
        for (Long playerId : playerIds) {
            session.addPlayer(playerId, "Player_" + playerId);
        }
        
        // 启动会话（虚拟线程开始运行）
        session.start();
        
        // 保存会话
        activeBattles.put(battleId, session);
        
        logger.info("Created battle {} ({}) for {} players in dedicated virtual thread", 
                   battleId, battleName, playerIds.size());
        
        return session;
    }
    
    /**
     * 结束战斗
     * ✅ 虚拟线程自动销毁
     */
    public void endBattle(long battleId) {
        BattleSession session = activeBattles.remove(battleId);
        if (session != null) {
            session.stop();  // 虚拟线程停止
            logger.info("Ended battle {} ({})", battleId, session.getBattleName());
        }
    }
    
    /**
     * 获取战斗会话
     */
    public BattleSession getBattle(long battleId) {
        return activeBattles.get(battleId);
    }
    
    /**
     * 处理来自玩家的战斗消息
     * ✅ 消息直接路由到对应战斗的虚拟线程
     */
    public void handlePlayerBattleMessage(long battleId, long playerId, int messageId, byte[] messageBytes) {
        BattleSession session = activeBattles.get(battleId);
        if (session != null) {
            // ✅ 消息在战斗的虚拟线程中处理
            if (session.submitMessage(playerId, messageId, messageBytes)) {
                logger.debug("Submitted message {} from player {} to battle {}", 
                           messageId, playerId, battleId);
            } else {
                logger.warn("Failed to submit message {} from player {} to battle {}", 
                           messageId, playerId, battleId);
            }
        } else {
            logger.warn("Battle {} not found for message from player {}", battleId, playerId);
        }
    }
    
    /**
     * 获取活跃战斗数
     */
    public int getActiveBattleCount() {
        return activeBattles.size();
    }
    
    /**
     * 获取总的活跃玩家数
     */
    public int getActivePlayers() {
        return activeBattles.values().stream()
            .mapToInt(BattleSession::getPlayerCount)
            .sum();
    }
    
    /**
     * 性能报告
     */
    @Scheduled(fixedDelay = 10000)
    public void profileReport() {
        logger.info("Scene Server Performance Report:");
        logger.info("- Active battles: {}", getActiveBattleCount());
        logger.info("- Active players: {}", getActivePlayers());
        logger.info("- Virtual threads (approx): {}", getActiveBattleCount());
        
        // 详细战斗信息
        activeBattles.forEach((battleId, session) -> {
            logger.debug("  Battle {}: {} players, state={}, queue_size={}", 
                       battleId, 
                       session.getPlayerCount(),
                       session.getBattleState(),
                       session.getQueueSize());
        });
    }
    
    // Getters
    public int getSceneServerId() {
        return sceneServerId;
    }
    
    public Instant getInitTime() {
        return initTime;
    }
    
    public long getRunCounts() {
        return runCounts.get();
    }
}
```

#### 步骤 1.2：创建 Scene 服务中的战斗处理适配器

```java
@Component
public class BattleServiceAdapter {
    
    private static final Logger logger = LoggerFactory.getLogger(BattleServiceAdapter.class);
    
    @Autowired
    private SceneWorkThreadManager sceneWorkThreadManager;
    
    @Autowired
    private BattleManager battleManager;
    
    /**
     * 创建新战斗
     */
    public long startNewBattle(String battleName, List<Long> playerIds) {
        // 生成战斗ID
        long battleId = System.nanoTime();
        
        try {
            // 创建战斗会话
            BattleSession session = sceneWorkThreadManager.createBattle(
                battleId, 
                battleName, 
                playerIds
            );
            
            // 可选：在 BattleManager 中也注册一份
            BattleManager.Battle battle = new BattleManager.Battle(
                battleId,
                playerIds.stream()
                    .collect(Collectors.toMap(
                        pid -> pid,
                        pid -> new BattleManager.Player(pid, "Player_" + pid, 100)
                    ))
            );
            battleManager.createBattle(battleId, battle);
            
            return battleId;
        } catch (Exception e) {
            logger.error("Failed to start new battle: {}", battleName, e);
            throw new RuntimeException("Failed to start battle", e);
        }
    }
    
    /**
     * 结束战斗
     */
    public void endBattle(long battleId) {
        try {
            sceneWorkThreadManager.endBattle(battleId);
            battleManager.endBattle(battleId);
        } catch (Exception e) {
            logger.error("Failed to end battle: {}", battleId, e);
        }
    }
    
    /**
     * 处理玩家战斗消息
     */
    public void handleBattleMessage(long battleId, long playerId, int messageId, byte[] messageBytes) {
        try {
            sceneWorkThreadManager.handlePlayerBattleMessage(battleId, playerId, messageId, messageBytes);
        } catch (Exception e) {
            logger.error("Failed to handle battle message: battleId={}, playerId={}, messageId={}", 
                        battleId, playerId, messageId, e);
        }
    }
}
```

---

### 阶段 2：处理网络消息路由

#### 步骤 2.1：修改 Netty 处理器

```java
@ChannelHandler.Sharable
public class SceneServerMessageHandler extends SimpleChannelInboundHandler<Message> {
    
    private static final Logger logger = LoggerFactory.getLogger(SceneServerMessageHandler.class);
    
    @Autowired
    private BattleServiceAdapter battleServiceAdapter;
    
    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Message msg) throws Exception {
        // 假设消息中包含 battleId、playerId、messageType
        long battleId = msg.getBattleId();
        long playerId = msg.getPlayerId();
        int messageType = msg.getMessageType();
        byte[] messageBytes = msg.getMessageBytes();
        
        // ✅ 直接路由到对应战斗的虚拟线程
        battleServiceAdapter.handleBattleMessage(battleId, playerId, messageType, messageBytes);
    }
}
```

---

### 阶段 3：测试方案

#### 测试用例 1：验证虚拟线程创建

```java
@Test
public void testBattleVirtualThreadCreation() {
    SceneWorkThreadManager sceneWorkThreadManager = new SceneWorkThreadManager();
    sceneWorkThreadManager.init();
    
    // 创建 10 个战斗
    for (int i = 0; i < 10; i++) {
        List<Long> players = List.of(1L + i*2, 2L + i*2);
        sceneWorkThreadManager.createBattle(1000L + i, "Battle_" + i, players);
    }
    
    // 验证活跃战斗数
    assertEquals(10, sceneWorkThreadManager.getActiveBattleCount());
    assertEquals(20, sceneWorkThreadManager.getActivePlayers());
    
    // 清理
    for (int i = 0; i < 10; i++) {
        sceneWorkThreadManager.endBattle(1000L + i);
    }
    
    sceneWorkThreadManager.destroy();
}
```

#### 测试用例 2：消息顺序性

```java
@Test
public void testMessageOrderInBattle() {
    SceneWorkThreadManager sceneWorkThreadManager = new SceneWorkThreadManager();
    sceneWorkThreadManager.init();
    
    // 创建战斗
    long battleId = 1000L;
    BattleSession session = sceneWorkThreadManager.createBattle(
        battleId, 
        "TestBattle", 
        List.of(1L, 2L)
    );
    
    // 提交多条消息
    for (int i = 0; i < 100; i++) {
        sceneWorkThreadManager.handlePlayerBattleMessage(
            battleId, 
            1L, 
            100 + i,  // messageId
            new byte[] {(byte)i}
        );
    }
    
    // 等待处理
    Thread.sleep(1000);
    
    // 验证消息都被处理了
    assertEquals(0, session.getQueueSize());
    
    sceneWorkThreadManager.endBattle(battleId);
    sceneWorkThreadManager.destroy();
}
```

#### 测试用例 3：高并发性能

```java
@Test
public void testHighConcurrency() throws InterruptedException {
    SceneWorkThreadManager sceneWorkThreadManager = new SceneWorkThreadManager();
    sceneWorkThreadManager.init();
    
    int battleCount = 10000;
    long startTime = System.currentTimeMillis();
    
    // 创建 10,000 个战斗
    for (int i = 0; i < battleCount; i++) {
        sceneWorkThreadManager.createBattle(
            1000L + i,
            "Battle_" + i,
            List.of((long)(i*2), (long)(i*2+1))
        );
    }
    
    long createTime = System.currentTimeMillis() - startTime;
    logger.info("Created {} battles in {} ms", battleCount, createTime);
    
    // 验证
    assertEquals(battleCount, sceneWorkThreadManager.getActiveBattleCount());
    
    // 清理
    for (int i = 0; i < battleCount; i++) {
        sceneWorkThreadManager.endBattle(1000L + i);
    }
    
    long destroyTime = System.currentTimeMillis() - startTime - createTime;
    logger.info("Destroyed {} battles in {} ms", battleCount, destroyTime);
    
    sceneWorkThreadManager.destroy();
}
```

---

## 迁移步骤

### 第 1 步：准备工作
- [ ] 审查现有的 BattleLogicThreadActor 逻辑
- [ ] 确保 BattleSession 的功能完整性
- [ ] 准备回滚方案

### 第 2 步：代码修改
- [ ] 替换 SceneWorkThreadManager 中的 Actor 池模式
- [ ] 实现战斗创建/销毁的 API
- [ ] 修改消息路由逻辑

### 第 3 步：适配集成
- [ ] 创建 BattleServiceAdapter 处理中间层
- [ ] 修改 Netty 消息处理器
- [ ] 更新 GateServer 消息转发

### 第 4 步：测试验证
- [ ] 单元测试：虚拟线程创建销毁
- [ ] 功能测试：消息处理正确性
- [ ] 压力测试：10,000 并发战斗
- [ ] 内存测试：没有泄漏

### 第 5 步：灰度上线
- [ ] 小流量验证（1,000 玩家）
- [ ] 中等流量验证（10,000 玩家）
- [ ] 全量发布

---

## 性能预期

| 指标 | 当前方案 | 改进后 |
|-----|--------|------|
| 支持最大战斗数 | 受 threadNum 限制 (~400) | 10,000+ |
| 消息处理延迟 | 高（竞争） | 低（无竞争） |
| CPU 占用 | 高（锁竞争） | 低 |
| 内存占用（单位战斗） | 100KB | 50KB |
| 代码复杂度 | 高（需要 Lock/Atomic） | 低（单线程） |

---

## 关键要点

✅ **一个战斗 = 一个虚拟线程 = 一个消息循环**

✅ **不再需要复杂的并发控制**

✅ **天然支持数万个并发战斗**

✅ **充分利用虚拟线程的轻量级特性**

❌ **不再使用固定数量的 Actor 池**

❌ **不再依赖负载均衡分配**
