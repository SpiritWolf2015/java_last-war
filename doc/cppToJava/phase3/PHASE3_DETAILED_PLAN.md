# Phase 3 详细实现计划 - C++ 到 Java 代码迁移

**版本**: 1.0.0  
**状态**: 规划中  
**更新日期**: 2025-11-22  
**目标**: 完整的战斗系统深化和相关子系统迁移

---

## 📋 总体目标

根据C++服务器代码（SSBattle、SSGameUnit、SSHero等）的分析，完成以下核心模块的Java移植：

### Phase 3 核心任务分解

```
Phase 3 总体框架
├─ 3.1 战斗逻辑系统深化 (当前优先级：高)
│  ├─ 伤害计算系统 (DamageCalculator)
│  ├─ 技能系统 (SkillSystem)
│  ├─ 属性管理系统 (AttributeManager)
│  ├─ 异常状态系统 (EffectSystem)
│  └─ 英雄系统 (HeroSystem)
│
├─ 3.2 游戏对象管理系统 (当前优先级：高)
│  ├─ GameUnit基类 (GameUnit)
│  ├─ Hero英雄类 (Hero)
│  ├─ NPC单位类 (NPC)
│  ├─ 视野管理 (SightManager)
│  └─ 移动管理 (MoveManager)
│
├─ 3.3 物品系统 (当前优先级：中)
│  ├─ 物品配置管理 (GoodsManager)
│  ├─ 物品使用系统 (GoodsUseSystem)
│  └─ 背包管理 (InventoryManager)
│
├─ 3.4 实时状态同步 (当前优先级：中)
│  ├─ WebSocket集成 (WebSocketHandler)
│  ├─ 消息广播系统 (MessageBroadcaster)
│  └─ 增量同步机制 (DeltaSync)
│
└─ 3.5 数据持久化 (当前优先级：低)
   ├─ 战斗记录存储 (BattleRecordStorage)
   ├─ 玩家统计存储 (PlayerStatsStorage)
   └─ 数据分析 (DataAnalytics)
```

---

## 🎯 Module 1: 战斗逻辑系统深化

### 1.1 伤害计算系统

**目标**: 替代C++的伤害计算逻辑（SSGameUnit、SSHero中的伤害相关方法）

**关键类**:
- `DamageCalculator.java` - 伤害计算引擎
- `DamageType.java` - 伤害类型枚举
- `DamageResult.java` - 伤害结果DTO

**核心功能**:
```java
// 基础伤害计算
calculateBaseDamage(attacker, defender, skillId);

// 加成计算
calculateDamageWithBonus(baseDamage, attacker, skillId);

// 防御抵消
calculateDamageAfterDefense(damage, defender);

// 暴击处理
calculateCriticalDamage(damage, attacker);

// 最终伤害
calculateFinalDamage(attacker, defender, skillId);
```

**实现方式**:
- 基础伤害 = 攻击力 * 技能倍率 - 防御值
- 属性相克系数
- 暴击概率和倍率
- 装备加成
- BUFF影响

**C++ 映射**:
```
SSGameUnit::OnGameUnitHeartBeat()   → HeroHeartbeatProcessor
SSHero::TakeDamage()                → DamageReceiver.takeDamage()
SSGameUnit::ActuelDamageCalculate() → DamageCalculator.calculate()
```

---

### 1.2 技能系统

**目标**: 替代C++的技能系统（SSSkill相关类）

**关键类**:
- `Skill.java` - 技能基础类
- `SkillManager.java` - 技能管理器
- `SkillEffect.java` - 技能效果
- `SkillCooldown.java` - 技能冷却

**核心功能**:
```java
// 技能释放
castSkill(caster, skillId, targetId, position);

// 技能冷却
updateSkillCooldown(heroId);

// 技能伤害计算
calculateSkillDamage(skill, caster, targets);

// 技能效果应用
applySkillEffect(skill, targets);
```

**技能类型**:
- 普通攻击 (Normal Attack)
- 法术技能 (Spell Skill)
- 群体技能 (AOE Skill)
- 增强技能 (Buff Skill)
- 治疗技能 (Heal Skill)
- 控制技能 (Control Skill)

**C++ 映射**:
```
SSSkill                      → Skill
SSHero::UseSkill()           → SkillManager.castSkill()
SSSkillEffect                → SkillEffect
SSSkillEffect_Buf            → BuffEffect
```

---

### 1.3 属性管理系统

**目标**: 替代C++的参数管理系统（SSGUParameterMgr）

**关键类**:
- `HeroAttribute.java` - 英雄属性容器
- `AttributeModifier.java` - 属性修改器
- `AttributeCalculator.java` - 属性计算

**核心属性**:
```java
// 基础属性
int level;           // 等级
int experience;      // 经验
int health;          // 血量
int mana;            // 魔力
double attackPower;  // 攻击力
double defensePower; // 防御力
double speed;        // 速度
double criticalRate; // 暴击率

// 战斗属性
int currentHealth;   // 当前血量
int currentMana;     // 当前魔力
double realAttack;   // 实际攻击（含加成）
double realDefense;  // 实际防御（含加成）
```

**属性修改器**:
- 装备加成
- 技能加成
- BUFF效果
- 临时加成/减少
- 百分比加成

**C++ 映射**:
```
SSGUParameterMgr           → HeroAttribute
SSGUParameterMgr::GetParam() → HeroAttribute.getAttribute()
参数改变回调             → AttributeChangeListener
```

---

### 1.4 异常状态系统

**目标**: 替代C++的效果系统（SSPassitiveEffect等）

**关键类**:
- `StatusEffect.java` - 状态效果基类
- `StatusEffectManager.java` - 状态管理器
- `StatusType.java` - 状态类型枚举

**状态类型**:
- 昏迷 (Stun)
- 沉默 (Silence)
- 中毒 (Poison)
- 灼烧 (Burn)
- 冻结 (Frozen)
- 眩晕 (Dizziness)
- 沉睡 (Sleep)
- 虚弱 (Weak)

**效果类型**:
- 即时效果 (Instant)
- 持续效果 (Duration)
- 触发效果 (Trigger)
- 被动效果 (Passive)

**C++ 映射**:
```
SSPassitiveEffect           → StatusEffect
SSPassitiveEffect_BloodSeek → BloodSeekEffect
SSPassitiveEffect_Rebound   → ReboundEffect
```

---

### 1.5 英雄系统

**目标**: 替代C++的英雄系统（SSHero）

**关键类**:
- `Hero.java` - 英雄类
- `HeroManager.java` - 英雄管理器
- `HeroAI.java` - 英雄AI基类

**核心功能**:
```java
// 英雄操作
selectHero(heroTypeId);
moveHero(direction, distance);
attackTarget(targetId);
castSkill(skillId, targetPosition);

// 英雄状态
takeDamage(damage);
restoreHealth(amount);
gainExperience(amount);
levelUp();

// 英雄管理
getHeroInfo();
updateHeroStats();
calculateTotalPower();
```

**英雄属性**:
- 英雄类型ID
- 当前等级
- 当前经验
- 生命值
- 技能集
- 装备
- 成就
- 战绩统计

**C++ 映射**:
```
SSHero              → Hero
SSHero::OnHeartBeat() → Hero.processHeartbeat()
SSHero::BeginAction_Dead() → Hero.die()
SSAI_Hero           → HeroAI
```

---

## 🎮 Module 2: 游戏对象管理系统

### 2.1 GameUnit基础类

**目标**: 替代C++的SSGameUnit类

**关键类**:
- `GameUnit.java` - 游戏对象基类
- `GameUnitType.java` - 对象类型
- `GameObjectPool.java` - 对象池

**继承体系**:
```
GameUnit (基础类)
├─ Hero (英雄)
├─ NPC (非玩家角色)
│  ├─ MonsterNPC
│  ├─ BuildingNPC
│  └─ WildNPC
├─ Soldier (士兵)
└─ Effect (效果对象)
```

**核心接口**:
```java
// 生命周期
void initialize();
void processHeartbeat(long currentTime, long deltaTime);
void destroy();

// 属性操作
AttributeValue getAttribute(String name);
void setAttribute(String name, AttributeValue value);

// 位置移动
void setPosition(Vector3 position);
Vector3 getPosition();
void move(Vector3 direction, float speed);

// 战斗相关
void takeDamage(int damage);
void restoreHealth(int amount);
void die();
void revive();
```

**C++ 映射**:
```
SSGameObject        → GameObject
SSGameUnit          → GameUnit
SSGameUnit::OnHeartBeat() → GameUnit.processHeartbeat()
```

---

### 2.2 Hero英雄类

**实现**:
- 继承GameUnit
- 特有属性：等级、经验、技能、装备
- 特有方法：学习技能、装备物品、升级

---

### 2.3 NPC类

**实现**:
- 继承GameUnit
- 包括MonsterNPC、BuildingNPC、WildNPC
- AI行为树系统

**C++ 映射**:
```
CSSNPC              → NPC
CSSMonster          → MonsterNPC
CSSBuild            → BuildingNPC
```

---

### 2.4 视野管理系统

**目标**: 替代C++的SSight视野系统

**关键类**:
- `SightManager.java` - 视野管理
- `SightObject.java` - 可见对象
- `FOVCalculator.java` - 视野计算

**核心功能**:
```java
// 获取视野内的对象
List<GameUnit> getVisibleUnits(GameUnit observer, float sightRange);

// 检查可见性
boolean isVisible(GameUnit observer, GameUnit target);

// 视野范围计算
float calculateSight(GameUnit unit);

// 视野变化通知
notifySightChange(GameUnit observer, GameUnit target, boolean visible);
```

**视野类型**:
- 英雄视野 (Hero Sight)
- 控制野怪视野 (Minion Sight)
- 敌方视野 (Enemy Sight)

---

### 2.5 移动管理系统

**目标**: 替代C++的SSMoveMgr移动系统

**关键类**:
- `MoveManager.java` - 移动管理
- `MoveObject.java` - 可移动对象
- `PathFinder.java` - 路径查找

**核心功能**:
```java
// 移动操作
move(GameUnit unit, Vector3 direction, float speed);
moveToTarget(GameUnit unit, Vector3 targetPosition);
stopMove(GameUnit unit);

// 碰撞检测
checkCollision(GameUnit unit);
handleCollision(GameUnit unit1, GameUnit unit2);

// 路径寻找
List<Vector3> findPath(Vector3 start, Vector3 end);
```

**C++ 映射**:
```
SSMoveMgr           → MoveManager
ISSMoveObject       → MoveObject
SSAStar             → AStarPathFinder
```

---

## 💾 Module 3: 物品系统

### 3.1 物品配置管理

**关键类**:
- `GoodsConfig.java` - 物品配置
- `GoodsConfigManager.java` - 配置管理
- `GoodsType.java` - 物品类型

**物品类型**:
- 装备 (Equipment)
- 消耗品 (Consumable)
- 材料 (Material)
- 任务物品 (Quest Item)
- 宝物 (Treasure)

---

### 3.2 物品使用系统

**关键类**:
- `GoodsUseSystem.java` - 物品使用系统
- `GoodsEffectHandler.java` - 物品效果处理

**核心功能**:
```java
// 购买物品
buyGoods(heroId, goodsId, quantity);

// 使用物品
useGoods(heroId, goodsId, targetId);

// 售卖物品
sellGoods(heroId, goodsId, quantity);

// 移动物品
moveGoods(fromSlot, toSlot);
```

**C++ 映射**:
```
SGoodsCfg           → GoodsConfig
CSSHero::BuyGoods() → GoodsUseSystem.buyGoods()
```

---

## 🔄 Module 4: 实时状态同步

### 4.1 WebSocket集成

**关键类**:
- `WebSocketHandler.java` - WebSocket处理器
- `WebSocketSession.java` - 会话管理
- `MessageCodec.java` - 消息编解码

**核心功能**:
```java
// 连接管理
onConnect(Session session);
onDisconnect(String sessionId);

// 消息处理
onMessage(String sessionId, String message);
sendMessage(String sessionId, Message message);
broadcastMessage(Message message);
```

---

### 4.2 消息广播系统

**关键类**:
- `MessageBroadcaster.java` - 消息广播
- `SubscriptionManager.java` - 订阅管理
- `BroadcastQueue.java` - 广播队列

**核心功能**:
```java
// 订阅管理
subscribe(battleId, userId);
unsubscribe(battleId, userId);

// 消息广播
broadcastToAll(Message message);
broadcastToBattle(battleId, Message message);
broadcastToTeam(battleId, teamId, Message message);
sendToPlayer(userId, Message message);

// 队列管理
enqueueMessage(Message message);
processMessageQueue();
```

---

### 4.3 增量同步机制

**关键类**:
- `DeltaSync.java` - 增量同步
- `StateSnapshot.java` - 状态快照
- `DeltaCalculator.java` - 差异计算

**核心功能**:
```java
// 状态快照
takeSnapshot();
calculateDelta(newSnapshot);

// 增量同步
syncDelta(clientState, serverState);
mergeSnapshots(delta);
```

---

## 💾 Module 5: 数据持久化

### 5.1 战斗记录存储

**关键类**:
- `BattleRecordStorage.java` - 战斗记录存储
- `BattleRecordRepository.java` - 数据仓库
- `BattleRecordQueryService.java` - 查询服务

**存储内容**:
- 战斗基本信息
- 参战玩家列表
- 操作记录（击杀、死亡、伤害等）
- 最终战绩

---

### 5.2 玩家统计存储

**关键类**:
- `PlayerStatsStorage.java` - 玩家统计存储
- `PlayerStatsRepository.java` - 数据仓库

**统计内容**:
- 战斗次数
- 胜场数
- 败场数
- 总杀敌数
- 总死亡数
- 平均伤害
- 平均收益

---

### 5.3 数据分析

**关键类**:
- `DataAnalytics.java` - 数据分析
- `ReportGenerator.java` - 报告生成
- `StatisticsCalculator.java` - 统计计算

---

## 📂 文件结构规划

```
scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/
├── battle/
│   ├── model/               # 数据模型 (已有)
│   ├── manager/             # 管理层 (已有)
│   ├── service/             # 服务层 (已有)
│   ├── controller/          # 控制层 (已有)
│   ├── handler/             # 处理器 (已有)
│   ├── heartbeat/           # 心跳管理 (已有)
│   └── dto/                 # DTO (已有)
│
├── gameobject/              # 游戏对象系统 (新增)
│   ├── unit/
│   │   ├── GameUnit.java
│   │   ├── Hero.java
│   │   ├── NPC.java
│   │   ├── Soldier.java
│   │   └── GameUnitType.java
│   ├── pool/
│   │   └── GameObjectPool.java
│   └── base/
│       ├── GameObject.java
│       └── Position.java
│
├── damage/                  # 伤害系统 (新增)
│   ├── DamageCalculator.java
│   ├── DamageResult.java
│   ├── DamageType.java
│   └── DamageFormula.java
│
├── skill/                   # 技能系统 (新增)
│   ├── Skill.java
│   ├── SkillManager.java
│   ├── SkillEffect.java
│   ├── SkillCooldown.java
│   ├── SkillType.java
│   └── SkillConfig.java
│
├── attribute/              # 属性系统 (新增)
│   ├── HeroAttribute.java
│   ├── AttributeModifier.java
│   ├── AttributeCalculator.java
│   └── AttributeListener.java
│
├── effect/                 # 效果系统 (新增)
│   ├── StatusEffect.java
│   ├── StatusEffectManager.java
│   ├── StatusType.java
│   ├── effect/
│   │   ├── StunEffect.java
│   │   ├── SilenceEffect.java
│   │   ├── PoisonEffect.java
│   │   └── ...
│   └── trigger/
│       ├── EffectTrigger.java
│       └── ...
│
├── sight/                  # 视野系统 (新增)
│   ├── SightManager.java
│   ├── SightObject.java
│   ├── FOVCalculator.java
│   └── SightListener.java
│
├── move/                   # 移动系统 (新增)
│   ├── MoveManager.java
│   ├── MoveObject.java
│   ├── PathFinder.java
│   ├── AStarPathFinder.java
│   └── Collision.java
│
├── goods/                  # 物品系统 (新增)
│   ├── GoodsConfig.java
│   ├── GoodsConfigManager.java
│   ├── GoodsUseSystem.java
│   ├── GoodsEffectHandler.java
│   └── GoodsType.java
│
├── sync/                   # 同步系统 (新增)
│   ├── websocket/
│   │   ├── WebSocketHandler.java
│   │   ├── WebSocketSession.java
│   │   └── MessageCodec.java
│   ├── broadcast/
│   │   ├── MessageBroadcaster.java
│   │   ├── SubscriptionManager.java
│   │   └── BroadcastQueue.java
│   └── delta/
│       ├── DeltaSync.java
│       ├── StateSnapshot.java
│       └── DeltaCalculator.java
│
└── persistence/            # 持久化系统 (新增)
    ├── BattleRecordStorage.java
    ├── PlayerStatsStorage.java
    ├── DataAnalytics.java
    └── repository/
        ├── BattleRecordRepository.java
        └── PlayerStatsRepository.java

central-server/src/main/java/com/gzc/just/play/last/war/centralserver/
├── user/                   # 用户系统 (已有框架，需深化)
├── character/              # 角色系统 (已有框架，需深化)
├── battle/                 # 战斗匹配 (需实现)
│   ├── BattleMatchmaker.java
│   ├── MatchmakingService.java
│   └── MatchQueue.java
└── leaderboard/            # 排行榜 (需实现)
    ├── LeaderboardManager.java
    └── LeaderboardService.java
```

---

## 🔄 实现顺序

### 第1阶段：核心游戏对象系统（1-2周）
```
1. GameUnit基础框架
2. Hero英雄类实现
3. NPC类实现
4. 基础属性系统
```

### 第2阶段：战斗逻辑系统（2-3周）
```
1. 伤害计算系统
2. 技能系统框架
3. 状态效果系统
4. 技能配置管理
```

### 第3阶段：附加系统（1-2周）
```
1. 视野管理系统
2. 移动管理系统
3. 物品使用系统
```

### 第4阶段：同步和持久化（2周）
```
1. WebSocket集成
2. 消息广播系统
3. 增量同步
4. 数据存储
```

---

## 📊 与C++的映射关系

| 系统 | C++类 | Java类 | 说明 |
|------|------|--------|------|
| 游戏对象 | SSGameUnit | GameUnit | 基础类替换 |
| 英雄 | SSHero | Hero | 英雄类替换 |
| NPC | CSSNPC | NPC | NPC替换 |
| 伤害 | ActuelDamageCalculate | DamageCalculator | 伤害计算替换 |
| 技能 | SSSkill | Skill | 技能替换 |
| 属性 | SSGUParameterMgr | HeroAttribute | 属性管理替换 |
| 效果 | SSPassitiveEffect | StatusEffect | 效果替换 |
| 视野 | SSight | SightManager | 视野替换 |
| 移动 | SSMoveMgr | MoveManager | 移动替换 |
| 物品 | SGoodsCfg | GoodsConfig | 物品替换 |

---

## ✅ 验收标准

### 代码质量
- 所有public方法都有注释
- 遵循Google Java Style Guide
- 异常处理完整
- 线程安全

### 功能完整性
- 所有主要功能实现
- API接口完整
- 测试覆盖达到60%以上
- 性能达到预期

### 文档完整性
- 模块设计文档
- API文档
- 使用示例
- 集成指南

---

## 🚀 下一步

1. 按照实现顺序逐步推进
2. 每完成一个模块进行集成测试
3. 定期更新计划和进度
4. 记录遇到的问题和解决方案

---

**维护者**: AI编程助手  
**最后更新**: 2025-11-22  
**预计完成**: 2025-12-06
