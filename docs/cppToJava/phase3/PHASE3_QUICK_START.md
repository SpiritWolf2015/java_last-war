# Phase 3 快速开始指南

**版本**: 1.0.0-alpha  
**更新时间**: 2025-11-22

---

## 🚀 快速开始

### 1. 创建英雄单位

```java
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;

// 创建英雄
Hero hero = new Hero(
    1001L,                          // 对象ID
    100L,                           // 用户ID
    1,                              // 英雄类型ID
    "剑士",                          // 英雄名称
    "玩家1",                         // 玩家昵称
    GameObjectCamp.TEAM_1,          // 阵营
    1000,                           // 最大生命值
    500                             // 最大魔力
);

// 初始化
hero.initialize();

// 激活
hero.activate();

// 选择英雄
hero.selectHero();
hero.completeLoading();
```

### 2. 处理单位伤害

```java
import com.gzc.just.play.last.war.sceneserver.damage.DamageCalculator;
import com.gzc.just.play.last.war.sceneserver.damage.DamageResult;

// 计算普通攻击伤害
DamageResult result = DamageCalculator.calculateNormalAttackDamage(attacker, defender);

// 应用伤害
defender.takeDamage(result.getFinalDamage());

// 输出结果
System.out.println(result.getDescription());
```

### 3. 释放技能

```java
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

// 创建技能
Skill skill = new Skill(1, "突斩", SkillType.SINGLE_TARGET, 1);
skill.setManaCost(100);
skill.setBaseDamage(150);
skill.setDamageMultiplier(1.5f);
skill.setCooldownTime(3000); // 3秒

// 检查是否可以释放
long currentTime = System.currentTimeMillis();
if (skill.canCast(currentTime, hero.getCurrentMana())) {
    // 释放技能
    skill.cast(currentTime);
    
    // 消耗魔力
    hero.restoreMana(-100);
    
    // 计算伤害
    DamageResult result = DamageCalculator.calculateSkillDamage(
        attacker, defender, 1, skill.getDamageMultiplier());
    
    defender.takeDamage(result.getFinalDamage());
}
```

### 4. 监听单位事件

```java
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

class MyGameUnitListener implements GameUnitListener {
    @Override
    public void onDamageTaken(GameUnit unit, int damage) {
        System.out.println(unit.getObjectId() + " 受到 " + damage + " 伤害");
    }
    
    @Override
    public void onDead(GameUnit unit) {
        System.out.println(unit.getObjectId() + " 已死亡");
    }
    
    @Override
    public void onKillAchieved(GameUnit attacker, GameUnit victim) {
        System.out.println(attacker.getObjectId() + " 击杀了 " + victim.getObjectId());
    }
    
    // 其他事件方法...
}

// 添加监听器
hero.addListener(new MyGameUnitListener());

// 当伤害时，监听器会被自动调用
```

### 5. 英雄升级

```java
// 获得经验
hero.gainExperience(1000);

// 自动升级（如果经验足够）

// 获得金币
hero.gainGold(500);

// 消费金币购买装备
if (hero.spendGold(300)) {
    System.out.println("购买成功");
} else {
    System.out.println("金币不足");
}
```

### 6. 心跳处理

```java
// 在游戏主循环中
long lastHeartbeatTime = System.currentTimeMillis();

while (true) {
    long currentTime = System.currentTimeMillis();
    long deltaTime = currentTime - lastHeartbeatTime;
    
    // 处理单位心跳（包含自动恢复）
    hero.processHeartbeat(currentTime, deltaTime);
    
    lastHeartbeatTime = currentTime;
    
    Thread.sleep(16); // 60 FPS
}
```

---

## 📚 核心类参考

### GameObject - 基础游戏对象
```java
// 位置操作
Position pos = gameObject.getPosition();
gameObject.setPosition(new Position(100, 100, 0));

// 距离计算
double distance = gameObject1.getDistance(gameObject2);

// 激活/停用
gameObject.activate();
gameObject.deactivate();
```

### GameUnit - 战斗单位
```java
// 属性查询
int hp = gameUnit.getCurrentHealth();
int maxHp = gameUnit.getMaxHealth();
double attack = gameUnit.getAttack();
double defense = gameUnit.getDefense();

// 战斗操作
gameUnit.takeDamage(100);
gameUnit.restoreHealth(50);
gameUnit.die();
gameUnit.revive(50); // 50% HP复活

// 移动
gameUnit.startMove(direction, speed);
gameUnit.stopMove();

// 目标
gameUnit.setTarget(enemy);
GameUnit target = gameUnit.getCurrentTarget();
```

### Hero - 英雄
```java
// 等级和经验
hero.gainExperience(1000);
hero.gainGold(500);
hero.spendGold(300);

// 统计
hero.addKillStreak();
hero.resetKillStreak();
hero.addAssist();

// 状态
hero.selectHero();
hero.completeLoading();
hero.setOffline(true);

// 计算
double power = hero.calculateBattlePower();
```

### DamageCalculator - 伤害计算
```java
// 普通攻击
DamageResult result = DamageCalculator.calculateNormalAttackDamage(attacker, defender);

// 技能伤害
result = DamageCalculator.calculateSkillDamage(attacker, defender, skillId, rate);

// 真实伤害
result = DamageCalculator.calculateTrueDamage(attacker, defender, 100);

// 治疗
result = DamageCalculator.calculateHealing(healer, target, 50);
```

### Skill - 技能
```java
// 创建技能
Skill skill = new Skill(1, "突斩", SkillType.SINGLE_TARGET, 1);

// 配置
skill.setManaCost(100);
skill.setBaseDamage(150);
skill.setDamageMultiplier(1.5f);
skill.setCooldownTime(3000);
skill.setMaxTargets(1);
skill.setTargetEnemy(true);

// 使用
if (skill.canCast(System.currentTimeMillis(), hero.getCurrentMana())) {
    skill.cast(System.currentTimeMillis());
}

// 查询
long cooldown = skill.getRemainingCooldown(System.currentTimeMillis());
boolean inCooldown = skill.isInCooldown(System.currentTimeMillis());
```

---

## 🎮 完整示例 - 一场战斗

```java
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.*;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.*;
import com.gzc.just.play.last.war.sceneserver.damage.*;
import com.gzc.just.play.last.war.sceneserver.skill.*;

public class BattleExample {
    public static void main(String[] args) {
        // 1. 创建两个英雄
        Hero hero1 = new Hero(1001L, 100L, 1, "剑士", "玩家1", 
                             GameObjectCamp.TEAM_1, 1000, 500);
        Hero hero2 = new Hero(1002L, 101L, 2, "法师", "玩家2",
                             GameObjectCamp.TEAM_2, 800, 800);
        
        // 2. 初始化
        hero1.initialize();
        hero2.initialize();
        
        // 3. 创建技能
        Skill skill1 = new Skill(1, "突斩", SkillType.SINGLE_TARGET, 1);
        skill1.setManaCost(100);
        skill1.setBaseDamage(150);
        skill1.setDamageMultiplier(1.5f);
        skill1.setCooldownTime(3000);
        
        Skill skill2 = new Skill(2, "火球", SkillType.AOE, 1);
        skill2.setManaCost(150);
        skill2.setBaseDamage(120);
        skill2.setDamageMultiplier(2.0f);
        skill2.setCooldownTime(4000);
        skill2.setEffectRange(100);
        
        // 4. 战斗开始
        long battleStartTime = System.currentTimeMillis();
        System.out.println("=" * 50);
        System.out.println("战斗开始!");
        System.out.println("玩家1 (HP: " + hero1.getCurrentHealth() + ")");
        System.out.println("vs");
        System.out.println("玩家2 (HP: " + hero2.getCurrentHealth() + ")");
        System.out.println("=" * 50);
        
        // 5. 战斗循环
        long currentTime = battleStartTime;
        int round = 0;
        
        while (hero1.isAlive() && hero2.isAlive() && round < 10) {
            round++;
            System.out.println("\n=== 第 " + round + " 回合 ===");
            currentTime += 1000; // 每回合1秒
            
            // 玩家1攻击
            if (hero1.isAlive()) {
                System.out.println("玩家1 攻击!");
                
                if (skill1.canCast(currentTime, hero1.getCurrentMana())) {
                    // 释放技能
                    skill1.cast(currentTime);
                    hero1.restoreMana(-skill1.getManaCost());
                    
                    DamageResult result = DamageCalculator.calculateSkillDamage(
                        hero1, hero2, 1, skill1.getDamageMultiplier());
                    
                    hero2.takeDamage(result.getFinalDamage());
                    System.out.println("技能命中! 伤害: " + result.getFinalDamage());
                    System.out.println("玩家2 HP: " + hero2.getCurrentHealth());
                } else {
                    // 普通攻击
                    DamageResult result = DamageCalculator.calculateNormalAttackDamage(hero1, hero2);
                    hero2.takeDamage(result.getFinalDamage());
                    System.out.println("普通攻击! 伤害: " + result.getFinalDamage());
                    System.out.println("玩家2 HP: " + hero2.getCurrentHealth());
                }
            }
            
            // 玩家2攻击
            if (hero2.isAlive()) {
                System.out.println("玩家2 攻击!");
                
                if (skill2.canCast(currentTime, hero2.getCurrentMana())) {
                    // 释放技能
                    skill2.cast(currentTime);
                    hero2.restoreMana(-skill2.getManaCost());
                    
                    DamageResult result = DamageCalculator.calculateSkillDamage(
                        hero2, hero1, 2, skill2.getDamageMultiplier());
                    
                    hero1.takeDamage(result.getFinalDamage());
                    System.out.println("技能命中! 伤害: " + result.getFinalDamage());
                    System.out.println("玩家1 HP: " + hero1.getCurrentHealth());
                } else {
                    // 普通攻击
                    DamageResult result = DamageCalculator.calculateNormalAttackDamage(hero2, hero1);
                    hero1.takeDamage(result.getFinalDamage());
                    System.out.println("普通攻击! 伤害: " + result.getFinalDamage());
                    System.out.println("玩家1 HP: " + hero1.getCurrentHealth());
                }
            }
            
            // 心跳处理（恢复）
            hero1.processHeartbeat(currentTime, 1000);
            hero2.processHeartbeat(currentTime, 1000);
        }
        
        // 6. 战斗结束
        System.out.println("\n" + "=" * 50);
        if (hero1.isAlive()) {
            System.out.println("玩家1 胜利!");
            hero1.addKillStreak();
        } else {
            System.out.println("玩家2 胜利!");
            hero2.addKillStreak();
        }
        System.out.println("=" * 50);
    }
}
```

---

## 📂 文件位置

```
scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/

gameobject/
  ├─ base/
  │   ├─ GameObject.java
  │   ├─ Position.java
  │   ├─ Vector3.java
  │   ├─ GameObjectType.java
  │   └─ GameObjectCamp.java
  │
  └─ unit/
      ├─ GameUnit.java
      ├─ GameUnitListener.java
      ├─ GameUnitType.java
      ├─ Hero.java
      └─ NPC.java

damage/
  ├─ DamageType.java
  ├─ DamageResult.java
  └─ DamageCalculator.java

skill/
  ├─ SkillType.java
  └─ Skill.java
```

---

## 🔗 相关文档

- [详细实现计划](./PHASE3_DETAILED_PLAN.md) - 完整的设计和规划
- [实现进度报告](./PHASE3_IMPLEMENTATION_PROGRESS.md) - 当前进度详情
- [battle目录](./phase2.3/) - Phase 2.3 战斗系统文档

---

## ❓ 常见问题

### Q: 伤害是如何计算的?
A: 伤害计算分为5个阶段：
1. 躲避检查 - 检查目标是否躲避
2. 加成应用 - 根据攻击者属性增加伤害
3. 防御计算 - 根据防御力减少伤害
4. 暴击处理 - 检查是否暴击并乘以倍数
5. 最小伤害 - 保证最低伤害值

### Q: 如何添加自己的游戏单位类型?
A: 继承GameUnit类：
```java
public class Soldier extends GameUnit {
    @Override
    protected void checkDeadState() {
        // 实现死亡检查
    }
    
    @Override
    public boolean isSoldier() {
        return true;
    }
}
```

### Q: 如何自定义NPC行为?
A: 继承NPC类并实现processAI方法：
```java
public class MonsterNPC extends NPC {
    @Override
    protected void processAI(long currentTime, long deltaTime) {
        // 实现AI逻辑：寻找目标、移动、攻击等
    }
}
```

### Q: 技能冷却是如何管理的?
A: 技能记录最后释放时间，判断当前时间与最后释放时间差是否超过冷却时间。

---

## 🚦 性能建议

1. **心跳频率**: 建议60-120 FPS (16-8毫秒周期)
2. **监听器数量**: 每个单位建议不超过10个监听器
3. **并发单位**: 建议不超过1000个活跃单位
4. **伤害计算**: 平均耗时 <1ms

---

## 📞 获取帮助

- 查看类的JavaDoc注释
- 查看本文件中的示例代码
- 查看详细实现计划文档
- 检查日志输出获取更多信息

---

**版本**: 1.0.0-alpha  
**最后更新**: 2025-11-22  
**维护者**: AI编程助手

🎮 **开始体验Phase 3战斗系统！**
