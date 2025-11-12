package com.gzc.just.play.last.war.game;

import com.gzc.just.play.last.war.config.BattleConfigManager;
import com.gzc.just.play.last.war.config.HeroConfig;
import com.gzc.just.play.last.war.manager.Battle;
import com.gzc.just.play.last.war.manager.BattleManager;
import com.gzc.just.play.last.war.model.Vector3D;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * NPC类（野怪、小兵、建筑等）
 * 对应C++中的CSSNPC
 */
public class NPC extends GameUnit {
    private static final Logger logger = LoggerFactory.getLogger(NPC.class);
    
    private boolean isMainBuilding = false;
    private boolean isSoldier = false;
    private boolean isWildMonster = false;
    
    private NPCType npcType;
    private int moveSpeed;
    private float attackRange;
    private long lastAttackTime = 0;
    private long attackInterval = 1000; // 攻击间隔1秒
    private GameUnit attackTarget = null;
    
    public NPC(long guid, UnitCamp camp, int objectId, long masterGuid, Battle battle, BattleManager battleManager) {
        super(guid, camp, objectId, masterGuid, battle, battleManager);
        
        // 根据对象ID确定NPC类型
        determineNPCType();
        
        // 初始化属性
        initNPCAttributes();
    }
    
    /**
     * 确定NPC类型
     */
    private void determineNPCType() {
        // 这里应该从配置中获取
        // 简化处理，根据ID范围判断
        if (objectId >= 1000 && objectId < 2000) {
            npcType = NPCType.SOLDIER;
            isSoldier = true;
        } else if (objectId >= 2000 && objectId < 3000) {
            npcType = NPCType.WILD_MONSTER;
            isWildMonster = true;
        } else if (objectId >= 3000 && objectId < 4000) {
            npcType = NPCType.BUILDING;
            isMainBuilding = (objectId == 3001 || objectId == 3002); // 假设3001和3002是主基地
        } else {
            npcType = NPCType.NEUTRAL;
        }
    }
    
    /**
     * 初始化NPC属性
     */
    private void initNPCAttributes() {
        switch (npcType) {
            case SOLDIER:
                // 小兵属性
                setFPData(EffectType.MAX_HP, 500);
                setFPData(EffectType.CUR_HP, 500);
                setFPData(EffectType.MAX_MP, 0);
                setFPData(EffectType.CUR_MP, 0);
                setFPData(EffectType.ATTACK_POWER, 20);
                setFPData(EffectType.MOVE_SPEED, 250);
                moveSpeed = 250;
                attackRange = 100;
                attackInterval = 1000;
                break;
                
            case WILD_MONSTER:
                // 野怪属性
                setFPData(EffectType.MAX_HP, 1000);
                setFPData(EffectType.CUR_HP, 1000);
                setFPData(EffectType.MAX_MP, 200);
                setFPData(EffectType.CUR_MP, 200);
                setFPData(EffectType.ATTACK_POWER, 50);
                setFPData(EffectType.MOVE_SPEED, 0); // 野怪不移动
                moveSpeed = 0;
                attackRange = 200;
                attackInterval = 1500;
                break;
                
            case BUILDING:
                // 建筑属性
                setFPData(EffectType.MAX_HP, 2000);
                setFPData(EffectType.CUR_HP, 2000);
                setFPData(EffectType.MAX_MP, 0);
                setFPData(EffectType.CUR_MP, 0);
                setFPData(EffectType.ATTACK_POWER, 100);
                setFPData(EffectType.MOVE_SPEED, 0); // 建筑不移动
                moveSpeed = 0;
                attackRange = 800;
                attackInterval = 2000;
                break;
                
            case NEUTRAL:
            default:
                // 中立对象属性
                setFPData(EffectType.MAX_HP, 100);
                setFPData(EffectType.CUR_HP, 100);
                setFPData(EffectType.MAX_MP, 0);
                setFPData(EffectType.CUR_MP, 0);
                setFPData(EffectType.ATTACK_POWER, 0);
                setFPData(EffectType.MOVE_SPEED, 0);
                moveSpeed = 0;
                attackRange = 0;
                attackInterval = 0;
                break;
        }
        
        // 设置视野
        sightDistance = 500; // NPC视野500
    }
    
    @Override
    public void update(long currentTime, long deltaTime) {
        // 更新Buff
        buffs.forEach(buff -> buff.update(currentTime, deltaTime));
        
        // 如果是小兵，执行移动和攻击逻辑
        if (isSoldier && !isDead()) {
            updateSoldierAI(currentTime);
        }
        
        // 如果是野怪，执行攻击逻辑
        if (isWildMonster && !isDead()) {
            updateMonsterAI(currentTime);
        }
        
        // 如果是建筑，执行攻击逻辑
        if (npcType == NPCType.BUILDING && !isDead()) {
            updateBuildingAI(currentTime);
        }
        
        // 检查死亡状态
        checkDeadState();
    }
    
    /**
     * 更新小兵AI
     */
    private void updateSoldierAI(long currentTime) {
        // 寻找最近的敌人
        GameUnit nearestEnemy = findNearestEnemy();
        
        if (nearestEnemy != null) {
            float distance = getPosition().distanceTo(nearestEnemy.getPosition());
            
            // 如果在攻击范围内，攻击
            if (distance <= attackRange) {
                attack(nearestEnemy, currentTime);
            } else {
                // 否则向敌人移动
                moveToward(nearestEnemy.getPosition());
            }
        } else {
            // 没有敌人，沿着兵线前进
            moveAlongLane();
        }
    }
    
    /**
     * 更新野怪AI
     */
    private void updateMonsterAI(long currentTime) {
        // 如果没有攻击目标，寻找范围内的敌人
        if (attackTarget == null || attackTarget.isDead()) {
            attackTarget = findEnemyInRange(attackRange);
        }
        
        // 如果有攻击目标，攻击
        if (attackTarget != null) {
            attack(attackTarget, currentTime);
        }
    }
    
    /**
     * 更新建筑AI
     */
    private void updateBuildingAI(long currentTime) {
        // 如果没有攻击目标，寻找范围内的敌人
        if (attackTarget == null || attackTarget.isDead()) {
            attackTarget = findEnemyInRange(attackRange);
        }
        
        // 如果有攻击目标，攻击
        if (attackTarget != null) {
            attack(attackTarget, currentTime);
        }
    }
    
    /**
     * 寻找最近的敌人
     */
    private GameUnit findNearestEnemy() {
        GameUnit nearestEnemy = null;
        float minDistance = Float.MAX_VALUE;
        
        for (GameUnit unit : battle.getGameObjectMap().values()) {
            if (unit == this || unit.isDead() || unit.getCamp() == this.camp) {
                continue;
            }
            
            float distance = getPosition().distanceTo(unit.getPosition());
            if (distance < minDistance) {
                minDistance = distance;
                nearestEnemy = unit;
            }
        }
        
        return nearestEnemy;
    }
    
    /**
     * 寻找攻击范围内的敌人
     */
    private GameUnit findEnemyInRange(float range) {
        for (GameUnit unit : battle.getGameObjectMap().values()) {
            if (unit == this || unit.isDead() || unit.getCamp() == this.camp) {
                continue;
            }
            
            float distance = getPosition().distanceTo(unit.getPosition());
            if (distance <= range) {
                return unit;
            }
        }
        return null;
    }
    
    /**
     * 向目标移动
     */
    private void moveToward(Vector3D targetPos) {
        if (moveSpeed <= 0) {
            return;
        }
        
        Vector3D direction = targetPos.subtract(getPosition()).normalize();
        beginMove(direction, true);
    }
    
    /**
     * 沿着兵线移动
     */
    private void moveAlongLane() {
        if (moveSpeed <= 0) {
            return;
        }
        
        // 根据阵营确定前进方向
        Vector3D direction;
        if (camp == UnitCamp.TEAM_1) {
            direction = new Vector3D(1, 0, 0); // 向右移动
        } else {
            direction = new Vector3D(-1, 0, 0); // 向左移动
        }
        
        beginMove(direction, true);
    }
    
    /**
     * 攻击目标
     */
    private void attack(GameUnit target, long currentTime) {
        // 检查攻击间隔
        if (currentTime - lastAttackTime < attackInterval) {
            return;
        }
        
        // 执行攻击
        int damage = getFPData(EffectType.ATTACK_POWER);
        int[] finalDamage = new int[1];
        target.applyHurt(this, damage, EffectType.PHYSICAL_DAMAGE, finalDamage, true, false);
        
        // 更新攻击时间
        lastAttackTime = currentTime;
        
        // 发送攻击消息
        sendAttackMessageToClient(target, finalDamage[0]);
    }
    
    @Override
    protected void checkDeadState() {
        if (getCurrentHp() <= 0 && !isDead()) {
            die(this); // 自己杀死自己
        }
    }
    
    @Override
    public float getSight() {
        return sightDistance;
    }
    
    @Override
    public boolean isNPC() {
        return true;
    }
    
    @Override
    public boolean isNPC_Building() {
        return npcType == NPCType.BUILDING;
    }
    
    @Override
    public boolean isSoldier() {
        return isSoldier;
    }
    
    @Override
    public boolean isWildNPC() {
        return isWildMonster;
    }
    
    @Override
    public int getMaxHp() {
        return getFPData(EffectType.MAX_HP);
    }
    
    @Override
    public int getMaxMp() {
        return getFPData(EffectType.MAX_MP);
    }
    
    @Override
    public int getCollideRadius() {
        if (npcType == NPCType.BUILDING) {
            return 100; // 建筑碰撞半径大
        } else {
            return 30; // 其他NPC碰撞半径
        }
    }
    
    @Override
    public int beginDead(boolean notifyGC, GameUnit reasonGO) {
        setMoveState(MoveState.DEAD);
        
        // 发送死亡消息
        sendDeathMessageToClient(reasonGO);
        
        // 如果是野怪，给予奖励
        if (isWildMonster && reasonGO instanceof Hero) {
            Hero killer = (Hero) reasonGO;
            giveRewards(killer);
        }
        
        // 如果是主建筑，触发游戏结束条件
        if (isMainBuilding) {
            battle.checkGameEnd();
        }
        
        return 0;
    }
    
    /**
     * 死亡处理
     */
    public int die(GameUnit reasonGO) {
        setMoveState(MoveState.DEAD);
        return 0;
    }
    
    @Override
    public int changeCurHp(GameUnit reasonGO, HpMpChangeReason reason, int changeValue, int skillId, EffectType effectType) {
        int newHp = Math.max(0, Math.min(getMaxHp(), getCurrentHp() + changeValue));
        int actualChange = newHp - getCurrentHp();
        
        if (actualChange != 0) {
            setFPData(EffectType.CUR_HP, newHp);
            sendHpChangeToClient(reasonGO, reason, actualChange);
            
            if (newHp <= 0 && !isDead()) {
                die(reasonGO);
            }
        }
        
        return 0;
    }
    
    /**
     * 给予奖励
     */
    private void giveRewards(Hero killer) {
        // 金币和经验奖励
        int goldReward = 50;
        int expReward = 100;
        
        killer.setGold(killer.getGold() + goldReward);
        killer.setExperience(killer.getExperience() + expReward);
        
        // 检查是否升级
        int requiredExp = killer.getLevel() * 200; // 假设每级需要200经验
        if (killer.getExperience() >= requiredExp) {
            killer.levelUp();
        }
        
        sendRewardToClient(killer, goldReward, expReward);
    }
    
    // 发送消息到客户端的方法
    private void sendAttackMessageToClient(GameUnit target, int damage) {
        // 实现发送攻击消息到客户端
    }
    
    private void sendDeathMessageToClient(GameUnit killer) {
        // 实现发送死亡消息到客户端
    }
    
    private void sendRewardToClient(Hero killer, int gold, int exp) {
        // 实现发送奖励消息到客户端
    }
    
    // 其他必须实现的抽象方法
    @Override
    protected void sendMoveStateToClient() {
        // 实现发送移动状态到客户端
    }
    
    @Override
    protected void sendSkillStateToClient(Skill skill, SkillState state) {
        // 实现发送技能状态到客户端
    }
    
    @Override
    protected void sendControlStateToClient(boolean isControlled, GameUnit reasonGO) {
        // 实现发送控制状态到客户端
    }
    
    @Override
    protected void sendHpChangeToClient(GameUnit reasonGO, HpMpChangeReason reason, int changeValue) {
        // 实现发送血量变化到客户端
    }
    
    @Override
    protected void sendMpChangeToClient(GameUnit reasonGO, HpMpChangeReason reason, int changeValue) {
        // 实现发送魔法值变化到客户端
    }
    
    @Override
    protected void sendBuffAddToClient(Buff buff) {
        // 实现发送Buff添加到客户端
    }
    
    @Override
    protected void sendBuffRemoveToClient(int buffProjectId) {
        // 实现发送Buff移除到客户端
    }
    
    // Getters and Setters
    public boolean isMainBuilding() {
        return isMainBuilding;
    }
    
    public void setMainBuilding(boolean mainBuilding) {
        isMainBuilding = mainBuilding;
    }
    
    public NPCType getNpcType() {
        return npcType;
    }
    
    public void setNpcType(NPCType npcType) {
        this.npcType = npcType;
    }

    @Override
    public boolean canImpact() {
        return false;
    }

    @Override
    public CollisionSphere getCollisionSphere() {
        return null;
    }

    @Override
    public CollisionVector getCollisionVector() {
        return null;
    }

    @Override
    public int getCollisionRadius() {
        return 0;
    }

    @Override
    public float getSpeed() {
        return 0;
    }

    @Override
    public MoveObjectImpactType getImpactType() {
        return null;
    }

    @Override
    public void onStartMove(CollisionVector dir) {

    }

    @Override
    public void onMoved(CollisionVector pos) {

    }

    @Override
    public void onMoveBlock() {

    }

    @Override
    public void onChangeDir(CollisionVector dir) {

    }

    @Override
    public void onDizziness() {

    }

    @Override
    public void onDisDizziness() {

    }

    @Override
    public float getSightX() {
        return 0;
    }

    @Override
    public float getSightY() {
        return 0;
    }

    @Override
    public float getLightDistance() {
        return 0;
    }

    @Override
    public SightObjectType getSightObjectType() {
        return null;
    }

    @Override
    public boolean isInvisible() {
        return false;
    }
    
    @Override
    public int getSightPosX() {
        return (int) getPosition().x;
    }
    
    @Override
    public int getSightPosY() {
        return (int) getPosition().z;
    }
}

/**
 * NPC类型枚举
 */
enum NPCType {
    SOLDIER(1, "小兵"),
    WILD_MONSTER(2, "野怪"),
    BUILDING(3, "建筑"),
    NEUTRAL(4, "中立");
    
    private final int value;
    private final String description;
    
    NPCType(int value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public int getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    public static NPCType fromValue(int value) {
        for (NPCType type : values()) {
            if (type.value == value) {
                return type;
            }
        }
        return NEUTRAL; // 默认中立
    }
}