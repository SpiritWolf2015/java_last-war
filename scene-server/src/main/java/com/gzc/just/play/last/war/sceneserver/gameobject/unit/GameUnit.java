package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObject;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 游戏单位基类 - 具有战斗属性的游戏对象
 * 
 * 对应C++ SSGameUnit
 * 继承自GameObject，表示可以在战斗中参与的单位（英雄、NPC、士兵等）
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-11-22
 */
public abstract class GameUnit extends GameObject {
    
    private static final Logger log = LoggerFactory.getLogger(GameUnit.class);
    private static final long serialVersionUID = 1L;

    // 战斗属性
    private int maxHealth;              // 最大生命值
    private int currentHealth;          // 当前生命值
    private int maxMana;                // 最大魔力
    private int currentMana;            // 当前魔力
    
    // 攻防属性
    private double attack;              // 攻击力
    private double defense;             // 防御力
    private double speed;               // 速度
    private double criticalRate;        // 暴击率（0-1）
    
    // 状态
    private boolean alive;              // 是否活着
    private boolean dead;               // 是否已死亡
    private boolean underControl;       // 是否被控制
    private boolean silent;             // 是否沉默（无法施法）
    private long deathTime;             // 死亡时间
    
    // 移动
    private boolean moving;             // 是否正在移动
    private double moveSpeed;           // 移动速度
    
    // 战斗相关
    private GameUnit currentTarget;     // 当前目标
    private int totalDamageDealt;       // 总伤害输出
    private int totalDamageReceived;    // 总伤害承受
    private int killCount;              // 击杀数
    private int deathCount;             // 死亡次数
    
    // 监听器
    private transient List<GameUnitListener> listeners;
    
    // 恢复管理
    private long lastHealthRecoverTime; // 最后恢复生命值的时间
    private long lastManaRecoverTime;   // 最后恢复魔力的时间
    private double healthRecoverRate;   // 生命恢复速率（每秒）
    private double manaRecoverRate;     // 魔力恢复速率（每秒）

    // Getter和Setter方法
    public int getMaxHealth() {
        return maxHealth;
    }
    
    public void setMaxHealth(int maxHealth) {
        this.maxHealth = maxHealth;
    }
    
    public int getCurrentHealth() {
        return currentHealth;
    }
    
    public void setCurrentHealth(int currentHealth) {
        this.currentHealth = currentHealth;
    }
    
    public int getMaxMana() {
        return maxMana;
    }
    
    public void setMaxMana(int maxMana) {
        this.maxMana = maxMana;
    }
    
    public int getCurrentMana() {
        return currentMana;
    }
    
    public void setCurrentMana(int currentMana) {
        this.currentMana = currentMana;
    }
    
    public double getAttack() {
        return attack;
    }
    
    public void setAttack(double attack) {
        this.attack = attack;
    }
    
    public double getDefense() {
        return defense;
    }
    
    public void setDefense(double defense) {
        this.defense = defense;
    }
    
    public double getSpeed() {
        return speed;
    }
    
    public void setSpeed(double speed) {
        this.speed = speed;
    }
    
    public double getCriticalRate() {
        return criticalRate;
    }
    
    public void setCriticalRate(double criticalRate) {
        this.criticalRate = criticalRate;
    }
    
    public boolean isAlive() {
        return alive;
    }
    
    public void setAlive(boolean alive) {
        this.alive = alive;
    }
    
    public boolean isDead() {
        return dead;
    }
    
    public void setDead(boolean dead) {
        this.dead = dead;
    }
    
    public boolean isUnderControl() {
        return underControl;
    }

    public void setUnderControl(boolean underControl) {
        this.underControl = underControl;
    }




    /**
     * 是否正在施法/读条（AI 使用，当前简化实现）
     */
    public boolean isCasting() {
        return false;
    }

    public boolean isSilent() {
        return silent;
    }
    
    public void setSilent(boolean silent) {
        this.silent = silent;
    }
    
    public long getDeathTime() {
        return deathTime;
    }
    
    public void setDeathTime(long deathTime) {
        this.deathTime = deathTime;
    }
    
    public boolean isMoving() {
        return moving;
    }
    
    public void setMoving(boolean moving) {
        this.moving = moving;
    }
    
    public double getMoveSpeed() {
        return moveSpeed;
    }
    
    public void setMoveSpeed(double moveSpeed) {
        this.moveSpeed = moveSpeed;
    }
    
    public GameUnit getCurrentTarget() {
        return currentTarget;
    }
    
    public void setCurrentTarget(GameUnit currentTarget) {
        this.currentTarget = currentTarget;
    }
    
    public int getTotalDamageDealt() {
        return totalDamageDealt;
    }
    
    public void setTotalDamageDealt(int totalDamageDealt) {
        this.totalDamageDealt = totalDamageDealt;
    }
    
    public int getTotalDamageReceived() {
        return totalDamageReceived;
    }
    
    public void setTotalDamageReceived(int totalDamageReceived) {
        this.totalDamageReceived = totalDamageReceived;
    }
    
    public int getKillCount() {
        return killCount;
    }
    
    public void setKillCount(int killCount) {
        this.killCount = killCount;
    }
    
    public int getDeathCount() {
        return deathCount;
    }
    
    public void setDeathCount(int deathCount) {
        this.deathCount = deathCount;
    }
    
    public List<GameUnitListener> getListeners() {
        return listeners;
    }
    
    public void setListeners(List<GameUnitListener> listeners) {
        this.listeners = listeners;
    }
    
    public long getLastHealthRecoverTime() {
        return lastHealthRecoverTime;
    }
    
    public void setLastHealthRecoverTime(long lastHealthRecoverTime) {
        this.lastHealthRecoverTime = lastHealthRecoverTime;
    }
    
    public long getLastManaRecoverTime() {
        return lastManaRecoverTime;
    }
    
    public void setLastManaRecoverTime(long lastManaRecoverTime) {
        this.lastManaRecoverTime = lastManaRecoverTime;
    }
    
    public double getHealthRecoverRate() {
        return healthRecoverRate;
    }
    
    public void setHealthRecoverRate(double healthRecoverRate) {
        this.healthRecoverRate = healthRecoverRate;
    }
    
    public double getManaRecoverRate() {
        return manaRecoverRate;
    }
    
    public void setManaRecoverRate(double manaRecoverRate) {
        this.manaRecoverRate = manaRecoverRate;
    }

    /**
     * 构造函数
     */
    public GameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp, 
                    int maxHealth, int maxMana, double attack, double defense, double speed) {
        super(objectId, objectType, camp);
        this.maxHealth = maxHealth;
        this.currentHealth = maxHealth;
        this.maxMana = maxMana;
        this.currentMana = maxMana;
        this.attack = attack;
        this.defense = defense;
        this.speed = speed;
        this.criticalRate = 0.0;
        
        this.alive = true;
        this.dead = false;
        this.underControl = false;
        this.silent = false;
        this.deathTime = 0;
        
        this.moving = false;
        this.moveSpeed = speed;
        
        this.currentTarget = null;
        this.totalDamageDealt = 0;
        this.totalDamageReceived = 0;
        this.killCount = 0;
        this.deathCount = 0;
        
        this.listeners = new CopyOnWriteArrayList<>();
        
        // 初始化Buff管理器
        this.buffManager = new com.gzc.just.play.last.war.sceneserver.buff.BuffManager(this);
        
        this.lastHealthRecoverTime = System.currentTimeMillis();
        this.lastManaRecoverTime = System.currentTimeMillis();
        this.healthRecoverRate = 1.0;  // 每秒1点
        this.manaRecoverRate = 1.0;    // 每秒1点
    }

    /**
     * 初始化单位
     */
    @Override
    public void initialize() {
        log.info("初始化GameUnit: {}", getObjectId());
        this.alive = true;
        this.dead = false;
        this.currentHealth = maxHealth;
        this.currentMana = maxMana;
        this.activate();
    }

    /**
     * 销毁单位
     */
    @Override
    public void destroy() {
        log.info("销毁GameUnit: {}", getObjectId());
        this.alive = false;
        this.dead = true;
        this.listeners.clear();
        this.deactivate();
    }

    /**
     * 处理心跳（包含恢复逻辑）
     */
    @Override
    public void processHeartbeat(long currentTime, long deltaTime) {
        if (!isAlive() || !alive) {
            return;
        }

        // 处理恢复
        recoverHealth(currentTime, deltaTime);
        recoverMana(currentTime, deltaTime);
        
        // 处理移动
        if (moving) {
            updateMove(currentTime, deltaTime);
        }
        
        // 检查死亡状态
        checkDeadState();
    }

    /**
     * 受到伤害
     */
    public void takeDamage(int damage) {
        takeDamage(damage, null);
    }
    
    /**
     * 受到伤害（带攻击者信息）
     */
    public void takeDamage(int damage, GameUnit attacker) {
        if (!alive || dead) {
            return;
        }

        if (damage < 0) {
            damage = 0;
        }

        int actualDamage = Math.max(1, damage - (int)defense);
        currentHealth -= actualDamage;
        totalDamageReceived += actualDamage;

        log.debug("单位 {} 受到伤害 {}, 当前血量 {}", getObjectId(), actualDamage, currentHealth);

        notifyDamageTaken(actualDamage);

        if (currentHealth <= 0) {
            die();
            
            // 通知攻击者击杀事件
            if (attacker != null) {
                log.info("单位 {} 被 {} 击杀", getObjectId(), attacker.getObjectId());
            }
        }
    }

    /**
     * 受到最终伤害（不再二次扣除防御）。
     *
     * 说明：战斗/技能系统里通常已经计算过减伤，这里只做最终扣血与事件派发。
     */
    public void takeFinalDamage(int damage, GameUnit attacker) {
        if (!alive || dead) {
            return;
        }
        if (damage <= 0) {
            return;
        }

        int actualDamage = Math.max(1, damage);
        currentHealth -= actualDamage;
        totalDamageReceived += actualDamage;

        log.debug("单位 {} 受到最终伤害 {}, 当前血量 {}", getObjectId(), actualDamage, currentHealth);

        notifyDamageTaken(actualDamage);

        if (currentHealth <= 0) {
            die();
            if (attacker != null) {
                log.info("单位 {} 被 {} 击杀", getObjectId(), attacker.getObjectId());
            }
        }
    }

    public void takeFinalDamage(int damage) {
        takeFinalDamage(damage, null);
    }

    /**
     * 恢复生命值
     */
    public void restoreHealth(int amount) {
        if (!alive || dead) {
            return;
        }

        if (amount <= 0) {
            return;
        }

        int oldHealth = currentHealth;
        currentHealth = Math.min(currentHealth + amount, maxHealth);
        int actualRestore = currentHealth - oldHealth;

        if (actualRestore > 0) {
            log.debug("单位 {} 恢复生命值 {}, 当前血量 {}", getObjectId(), actualRestore, currentHealth);
            notifyHealthRestored(actualRestore);
        }
    }

    /**
     * 恢复魔力值
     */
    public void restoreMana(int amount) {
        if (!alive || dead) {
            return;
        }

        if (amount == 0) {
            return;
        }

        int oldMana = currentMana;
        int next = currentMana + amount;
        if (next < 0) {
            next = 0;
        } else if (next > maxMana) {
            next = maxMana;
        }
        currentMana = next;

        int delta = currentMana - oldMana;
        if (delta != 0) {
            log.debug("单位 {} 魔力变化 {}, 当前魔力 {}", getObjectId(), delta, currentMana);
            notifyManaRestored(delta);
        }
    }

    /**
     * 死亡
     */
    public void die() {
        if (dead) {
            return;
        }

        log.info("单位 {} 已死亡", getObjectId());
        this.alive = false;
        this.dead = true;
        this.deathTime = System.currentTimeMillis();
        this.currentHealth = 0;
        this.moving = false;
        this.deathCount++;

        notifyDead();
    }

    /**
     * 复活
     */
    public void revive(int healthPercent) {
        if (!dead) {
            return;
        }

        log.info("单位 {} 已复活", getObjectId());
        this.alive = true;
        this.dead = false;
        this.currentHealth = Math.max(1, (int)(maxHealth * healthPercent / 100.0));
        this.currentMana = maxMana;

        notifyRevived();
    }

    /**
     * 开始移动
     */
    public void startMove(Vector3 direction, double speed) {
        if (!alive || dead) {
            return;
        }

        this.moving = true;
        this.moveSpeed = Math.min(speed, this.speed);
        direction.normalize();
        Vector3 normalized = new Vector3(direction.x, direction.y, direction.z);
        this.setDirection(normalized);

        log.debug("单位 {} 开始移动，方向: {}, 速度: {}", getObjectId(), normalized, moveSpeed);
    }

    /**
     * 停止移动
     */
    public void stopMove() {
        this.moving = false;
        log.debug("单位 {} 停止移动", getObjectId());
    }

    /**
     * 设置目标
     */
    public void setTarget(GameUnit target) {
        this.currentTarget = target;
        if (target != null) {
            log.debug("单位 {} 设置目标为 {}", getObjectId(), target.getObjectId());
        } else {
            log.debug("单位 {} 清除目标", getObjectId());
        }
    }

    /**
     * 加入击杀统计
     */
    public void addKill(GameUnit victim) {
        this.killCount++;
        log.debug("单位 {} 击杀了 {}, 总击杀数: {}", getObjectId(), victim.getObjectId(), killCount);
        notifyKillAchieved(victim);
    }

    /**
     * 是否为英雄
     */
    public boolean isHero() {
        return false;
    }

    /**
     * 是否为NPC
     */
    public boolean isNPC() {
        return false;
    }

    /**
     * 是否为士兵
     */
    public boolean isSoldier() {
        return false;
    }

    /**
     * 添加监听器
     */
    public void addListener(GameUnitListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    /**
     * 移除监听器
     */
    public void removeListener(GameUnitListener listener) {
        listeners.remove(listener);
    }

    // 内部方法

    /**
     * 生命值自动恢复
     */
    private void recoverHealth(long currentTime, long deltaTime) {
        if (currentHealth >= maxHealth) {
            return;
        }

        long timeSinceLastRecover = currentTime - lastHealthRecoverTime;
        if (timeSinceLastRecover >= 1000) { // 每秒恢复一次
            int recoverAmount = (int)(healthRecoverRate * timeSinceLastRecover / 1000.0);
            if (recoverAmount > 0) {
                restoreHealth(recoverAmount);
                lastHealthRecoverTime = currentTime;
            }
        }
    }

    /**
     * 魔力自动恢复
     */
    private void recoverMana(long currentTime, long deltaTime) {
        if (currentMana >= maxMana) {
            return;
        }

        long timeSinceLastRecover = currentTime - lastManaRecoverTime;
        if (timeSinceLastRecover >= 1000) { // 每秒恢复一次
            int recoverAmount = (int)(manaRecoverRate * timeSinceLastRecover / 1000.0);
            if (recoverAmount > 0) {
                restoreMana(recoverAmount);
                lastManaRecoverTime = currentTime;
            }
        }
    }

    /**
     * 更新移动
     */
    private void updateMove(long currentTime, long deltaTime) {
        Vector3 dir = getDirection();
        if (dir == null) {
            return;
        }
        if (dir.x == 0.0 && dir.y == 0.0 && dir.z == 0.0) {
            return;
        }

        double moveDistance = moveSpeed * deltaTime / 1000.0;
        Vector3 movement = dir.scale((float) moveDistance);

        double newX = getPosX() + movement.getX();
        double newY = getPosY() + movement.getY();
        double newZ = getPosZ() + movement.getZ();

        setPosX(newX);
        setPosY(newY);
        setPosZ(newZ);

        notifyMoved();
    }

    /**
     * 检查死亡状态
     */
    protected abstract void checkDeadState();

    // 通知方法

    private void notifyDamageTaken(int damage) {
        listeners.forEach(listener -> listener.onDamageTaken(this, damage));
    }

    private void notifyHealthRestored(int amount) {
        listeners.forEach(listener -> listener.onHealthRestored(this, amount));
    }

    private void notifyManaRestored(int amount) {
        listeners.forEach(listener -> listener.onManaRestored(this, amount));
    }

    private void notifyDead() {
        listeners.forEach(listener -> listener.onDead(this));
    }

    private void notifyRevived() {
        listeners.forEach(listener -> listener.onRevived(this));
    }

    private void notifyMoved() {
        listeners.forEach(listener -> listener.onMoved(this));
    }

    private void notifyKillAchieved(GameUnit victim) {
        listeners.forEach(listener -> listener.onKillAchieved(this, victim));
    }

    /**
     * 获取属性值（用于通用属性访问）
     * @param type 属性类型
     * @return 属性值
     */
    public double getAttribute(com.gzc.just.play.last.war.sceneserver.attribute.AttributeType type) {
        if (type == null) {
            return 0;
        }
        
        switch (type) {
            case ATTACK:
                return attack;
            case DEFENSE:
                return defense;
            case SPEED:
                return speed;
            case MAX_HEALTH:
                return maxHealth;
            case CURRENT_HEALTH:
                return currentHealth;
            case MAX_MANA:
                return maxMana;
            case CURRENT_MANA:
                return currentMana;
            case CRITICAL_RATE:
                return criticalRate;
            case GOLD:
                // 这是一个占位符，实际的金币应该存储在其他地方
                return 0;
            default:
                return 0;
        }
    }

    /**
     * 修改属性值（用于通用属性修改）
     * @param type 属性类型
     * @param delta 变化量
     */
    public void modifyAttribute(com.gzc.just.play.last.war.sceneserver.attribute.AttributeType type, double delta) {
        if (type == null) {
            return;
        }
        
        switch (type) {
            case ATTACK:
                this.attack += delta;
                break;
            case DEFENSE:
                this.defense += delta;
                break;
            case SPEED:
                this.speed += delta;
                break;
            case MAX_HEALTH:
                this.maxHealth = Math.max(1, (int)(maxHealth + delta));
                if (currentHealth > maxHealth) {
                    currentHealth = maxHealth;
                }
                break;
            case CURRENT_HEALTH:
                this.currentHealth = Math.max(0, Math.min(maxHealth, (int)(currentHealth + delta)));
                break;
            case MAX_MANA:
                this.maxMana = Math.max(0, (int)(maxMana + delta));
                if (currentMana > maxMana) {
                    currentMana = maxMana;
                }
                break;
            case CURRENT_MANA:
                this.currentMana = Math.max(0, Math.min(maxMana, (int)(currentMana + delta)));
                break;
            case CRITICAL_RATE:
                this.criticalRate = Math.max(0, Math.min(1, criticalRate + delta));
                break;
            case GOLD:
                // 这是一个占位符，实际的金币应该存储在其他地方
                log.warn("尝试修改GameUnit中的金币属性，但此属性不在此类中管理");
                break;
        }
    }

    // ==================== 技能系统支持方法 ====================
    
    // Buff管理器
    private com.gzc.just.play.last.war.sceneserver.buff.BuffManager buffManager;
    
    // 扩展属性（用于技能系统）
    private int physicalAttack = 100;       // 物理攻击力
    private int magicAttack = 100;          // 魔法攻击力
    private int physicalDefense = 20;       // 物理防御力
    private int magicDefense = 20;          // 魔法防御力
    private int attackSpeed = 100;          // 攻击速度
    private float lifeSteal = 0.0f;         // 生命偷取
    private float spellVamp = 0.0f;         // 法术吸血
    private int critRate = 500;             // 暴击率（万分比）
    private int critDamage = 2000;          // 暴击伤害（万分比）
    private int dodgeRate = 0;              // 闪避率（万分比）
    
    // 控制状态
    private boolean stunned = false;        // 眩晕
    private boolean silenced = false;       // 沉默
    private boolean rooted = false;         // 定身
    private boolean blinded = false;        // 致盲
    private long stunEndTime = 0;
    private long silenceEndTime = 0;
    private long rootEndTime = 0;
    private long blindEndTime = 0;
    
    /**
     * 检查是否为敌人
     */
    public boolean isEnemy(GameUnit other) {
        if (other == null) return false;
        return GameObjectCamp.isEnemy(this.getCamp(), other.getCamp());
    }
    
    /**
     * 检查是否为友军
     */
    public boolean isAlly(GameUnit other) {
        if (other == null) return false;
        return GameObjectCamp.isAlly(this.getCamp(), other.getCamp());
    }
    
    /**
     * 治疗
     */
    public void heal(int amount) {
        if (amount <= 0 || isDead()) return;
        
        int oldHealth = currentHealth;
        currentHealth = Math.min(maxHealth, currentHealth + amount);
        int actualHeal = currentHealth - oldHealth;
        
        if (actualHeal > 0) {
            notifyHealthRestored(actualHeal);
        }
    }
    
    /**
     * 获取物理攻击力
     */
    public int getPhysicalAttack() {
        return physicalAttack;
    }
    
    /**
     * 获取魔法攻击力
     */
    public int getMagicAttack() {
        return magicAttack;
    }
    
    /**
     * 获取生命偷取
     */
    public float getLifeSteal() {
        return lifeSteal;
    }
    
    /**
     * 获取法术吸血
     */
    public float getSpellVamp() {
        return spellVamp;
    }
    
    // 属性修改方法（用于Buff/Debuff）
    public void addPhysicalAttack(int value) {
        this.physicalAttack += value;
    }
    
    public void multiplyPhysicalAttack(float multiplier) {
        this.physicalAttack = Math.round(this.physicalAttack * multiplier);
    }
    
    public void addMagicAttack(int value) {
        this.magicAttack += value;
    }
    
    public void multiplyMagicAttack(float multiplier) {
        this.magicAttack = Math.round(this.magicAttack * multiplier);
    }
    
    public void addPhysicalDefense(int value) {
        this.physicalDefense += value;
    }
    
    public void multiplyPhysicalDefense(float multiplier) {
        this.physicalDefense = Math.round(this.physicalDefense * multiplier);
    }
    
    public void addMagicDefense(int value) {
        this.magicDefense += value;
    }
    
    public void multiplyMagicDefense(float multiplier) {
        this.magicDefense = Math.round(this.magicDefense * multiplier);
    }
    
    public void addMoveSpeed(int value) {
        this.moveSpeed += value;
    }
    
    public void multiplyMoveSpeed(float multiplier) {
        this.moveSpeed *= multiplier;
    }
    
    public void addAttackSpeed(int value) {
        this.attackSpeed += value;
    }
    
    public void multiplyAttackSpeed(float multiplier) {
        this.attackSpeed = Math.round(this.attackSpeed * multiplier);
    }
    
    // 控制效果应用方法
    public void applyStun(int duration) {
        this.stunned = true;
        this.stunEndTime = System.currentTimeMillis() + duration;
    }
    
    public void applySilence(int duration) {
        this.silenced = true;
        this.silenceEndTime = System.currentTimeMillis() + duration;
    }
    
    public void applySlow(int duration, float slowPercent) {
        // 减速效果通过修改移动速度实现
        multiplyMoveSpeed(1.0f - slowPercent);
        // 这里应该记录减速效果，以便在持续时间结束后恢复
    }
    
    public void applyRoot(int duration) {
        this.rooted = true;
        this.rootEndTime = System.currentTimeMillis() + duration;
    }
    
    public void applyBlind(int duration) {
        this.blinded = true;
        this.blindEndTime = System.currentTimeMillis() + duration;
    }
    
    // 控制状态检查方法
    public boolean isStunned() {
        if (stunned && System.currentTimeMillis() >= stunEndTime) {
            stunned = false;
        }
        return stunned;
    }
    
    public boolean isSilenced() {
        if (silenced && System.currentTimeMillis() >= silenceEndTime) {
            silenced = false;
        }
        return silenced;
    }
    
    public boolean isRooted() {
        if (rooted && System.currentTimeMillis() >= rootEndTime) {
            rooted = false;
        }
        return rooted;
    }
    
    public boolean isBlinded() {
        if (blinded && System.currentTimeMillis() >= blindEndTime) {
            blinded = false;
        }
        return blinded;
    }
    
    // 设置控制状态的方法
    public void setStunned(boolean stunned, long endTime) {
        this.stunned = stunned;
        this.stunEndTime = endTime;
    }
    
    public void setSilenced(boolean silenced, long endTime) {
        this.silenced = silenced;
        this.silenceEndTime = endTime;
    }
    
    public void setRooted(boolean rooted, long endTime) {
        this.rooted = rooted;
        this.rootEndTime = endTime;
    }
    
    public void setBlinded(boolean blinded, long endTime) {
        this.blinded = blinded;
        this.blindEndTime = endTime;
    }
    
    // Getter方法
    public int getPhysicalDefense() { return physicalDefense; }
    public int getMagicDefense() { return magicDefense; }
    public int getAttackSpeed() { return attackSpeed; }
    public int getCritRate() { return critRate; }
    public int getCritDamage() { return critDamage; }
    public int getDodgeRate() { return dodgeRate; }
    
    // Setter方法
    public void setPhysicalAttack(int physicalAttack) { this.physicalAttack = physicalAttack; }
    public void setMagicAttack(int magicAttack) { this.magicAttack = magicAttack; }
    public void setPhysicalDefense(int physicalDefense) { this.physicalDefense = physicalDefense; }
    public void setMagicDefense(int magicDefense) { this.magicDefense = magicDefense; }
    public void setAttackSpeed(int attackSpeed) { this.attackSpeed = attackSpeed; }
    public void setLifeSteal(float lifeSteal) { this.lifeSteal = lifeSteal; }
    public void setSpellVamp(float spellVamp) { this.spellVamp = spellVamp; }
    public void setCritRate(int critRate) { this.critRate = critRate; }
    public void setCritDamage(int critDamage) { this.critDamage = critDamage; }
    public void setDodgeRate(int dodgeRate) { this.dodgeRate = dodgeRate; }
    
    /**
     * 获取Buff管理器
     */
    public com.gzc.just.play.last.war.sceneserver.buff.BuffManager getBuffManager() {
        return buffManager;
    }
    
    /**
     * 心跳更新（包含Buff更新）
     */
    public void heartBeat(long currentTime, int tickSpan) {
        // 更新Buff管理器
        if (buffManager != null) {
            buffManager.heartBeat(currentTime, tickSpan);
        }
        
        // 更新控制状态
        updateControlStates();
    }
    
    /**
     * 更新控制状态
     */
    private void updateControlStates() {
        long currentTime = System.currentTimeMillis();
        
        if (stunned && currentTime >= stunEndTime) {
            stunned = false;
        }
        if (silenced && currentTime >= silenceEndTime) {
            silenced = false;
        }
        if (rooted && currentTime >= rootEndTime) {
            rooted = false;
        }
        if (blinded && currentTime >= blindEndTime) {
            blinded = false;
        }
    }

    @Override
    public String toString() {
        return String.format("GameUnit{id=%d, type=%s, camp=%s, hp=%d/%d, alive=%b, dead=%b, kill=%d, death=%d}",
                getObjectId(), getObjectType(), getCamp(), currentHealth, maxHealth, alive, dead, killCount, deathCount);
    }
    
    // ===== 位置相关方法 =====

    /**
     * 获取X坐标
     */
    public float getX() {
        return (float) getPosX();
    }

    /**
     * 获取Y坐标
     */
    public float getY() {
        return (float) getPosY();
    }

    /**
     * 获取Z坐标
     */
    public float getZ() {
        return (float) getPosZ();
    }

    /**
     * 获取朝向角度（弧度值）
     */
    public float getDirectionAngle() {
        Vector3 dir = super.getDirection();
        if (dir == null) {
            return 0.0f;
        }
        return (float) Math.atan2(dir.z, dir.x);
    }

    /**
     * 获取当前血量百分比
     */
    public float getHpPercent() {
        if (maxHealth <= 0) return 0.0f;
        return (float) currentHealth / maxHealth;
    }

    /**
     * 检查是否在指定范围内
     */
    public boolean isInRange(GameUnit other, float range) {
        if (other == null) {
            return false;
        }
        return getDistance(other) <= range;
    }
}
