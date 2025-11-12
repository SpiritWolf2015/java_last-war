package com.gzc.just.play.last.war.game;

import com.gzc.just.play.last.war.config.BattleConfigManager;
import com.gzc.just.play.last.war.config.BuffConfig;
import com.gzc.just.play.last.war.constants.GameConstants;
import com.gzc.just.play.last.war.manager.Battle;
import com.gzc.just.play.last.war.manager.BattleManager;
import com.gzc.just.play.last.war.manager.UnitParameterManager;
import com.gzc.just.play.last.war.model.Vector3D;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 游戏单位基类
 * 对应C++中的CSSGameUnit
 */
public abstract class GameUnit extends GameObject implements SightLight, SightObject, MoveObject {
    protected final UnitParameterManager parameterManager;
    protected final List<Buff> buffs = new ArrayList<>();
    protected final Map<PassiveSkillType, List<PassiveSkill>> passiveSkills = new ConcurrentHashMap<>();
    
    protected UnitCamp camp;
    protected MoveState moveState = MoveState.FREE;
    protected float sightDistance = 1000.0f; // 默认视野距离
    
    // 移动相关
    protected boolean ifActiveMove = true;
    protected int moveEffectId = 0;
    
    // 回复相关
    protected int lastRecHp;
    protected int lastShouldRecHp;
    protected int lastRecMp;
    protected int lastShouldRecMp;
    protected long recoverTickCounter = 0;
    protected long lastRecoverTime = 0;
    
    // 快速数组ID
    protected int fastArrayId;
    protected Battle battle;

    public GameUnit(long guid, UnitCamp camp, int objectId, long masterGuid, Battle battle, BattleManager battleManager) {
        super(guid, objectId, masterGuid);
        this.camp = camp;
        this.parameterManager = new UnitParameterManager();
        this.battle = battle;
    }
    
    /**
     * 心跳更新
     */
    @Override
    public abstract void update(long currentTime, long deltaTime);
    
    /**
     * 检查死亡状态
     */
    protected abstract void checkDeadState();
    
    /**
     * 获取视野距离
     */
    public abstract float getSight();
    
    /**
     * 寻找敌人
     */
    public GameUnit lookForEnemy(GameUnit oldEnemy) {
        return null; // 默认实现，子类可重写
    }
    
    /**
     * 检查是否为NPC
     */
    public boolean isNPC() {
        return false;
    }
    
    /**
     * 检查是否为NPC建筑
     */
    public boolean isNPC_Building() {
        return false;
    }
    
    /**
     * 检查是否为小兵
     */
    public boolean isSoldier() {
        return false;
    }
    
    /**
     * 检查是否为野怪
     */
    public boolean isWildNPC() {
        return false;
    }
    
    /**
     * 检查是否为英雄
     */
    public boolean isHero() {
        return false;
    }
    
    /**
     * 获取默认碰撞组ID
     */
    public byte getDefaultImpactGroupId() {
        return 0;
    }
    
    /**
     * 转换为NPC
     */
    public NPC tryCastToNPC() {
        if (isNPC()) {
            return (NPC) this;
        }
        return null;
    }
    
    /**
     * 转换为英雄
     */
    public Hero tryCastToHero() {
        if (isHero()) {
            return (Hero) this;
        }
        return null;
    }
    
    // 移动相关方法
    /**
     * 开始移动
     */
    public int beginMove(Vector3D dir, boolean notifyGC) {
        this.direction = dir.normalize();
        this.moveState = MoveState.RUNNING;
        if (notifyGC) {
            sendMoveStateToClient();
        }
        return 0;
    }
    
    /**
     * 开始空闲状态
     */
    public int beginFree(boolean notifyGC) {
        this.moveState = MoveState.FREE;
        if (notifyGC) {
            sendMoveStateToClient();
        }
        return 0;
    }
    
    /**
     * 开始准备技能
     */
    public int beginPrepareSkill(Skill skill, Vector3D dir, boolean notifyGC) {
        this.direction = dir.normalize();
        this.moveState = MoveState.PREPARE_SKILL;
        if (notifyGC) {
            sendSkillStateToClient(skill, SkillState.PREPARE);
        }
        return 0;
    }
    
    /**
     * 开始释放技能
     */
    public int beginReleaseSkill(Skill skill, Vector3D dir, boolean notifyGC) {
        this.direction = dir.normalize();
        this.moveState = MoveState.RELEASING_SKILL;
        if (notifyGC) {
            sendSkillStateToClient(skill, SkillState.RELEASING);
        }
        return 0;
    }
    
    /**
     * 开始使用技能
     */
    public int beginUsingSkill(Skill skill, Vector3D dir, boolean notifyGC) {
        this.direction = dir.normalize();
        this.moveState = MoveState.USING_SKILL;
        if (notifyGC) {
            sendSkillStateToClient(skill, SkillState.USING);
        }
        return 0;
    }
    
    /**
     * 开始持续技能
     */
    public int beginLastingSkill(Skill skill, Vector3D dir, boolean notifyGC) {
        this.direction = dir.normalize();
        this.moveState = MoveState.LASTING_SKILL;
        if (notifyGC) {
            sendSkillStateToClient(skill, SkillState.LASTING);
        }
        return 0;
    }
    
    /**
     * 开始死亡
     */
    public abstract int beginDead(boolean notifyGC, GameUnit reasonGO);
    
    /**
     * 开始被控制
     */
    public int beginControlled(boolean notifyGC, GameUnit reasonGO) {
        this.moveState = MoveState.CONTROLLED;
        if (notifyGC) {
            sendControlStateToClient(true, reasonGO);
        }
        return 0;
    }
    
    /**
     * 结束被控制
     */
    public int endControlled(boolean notifyGC, GameUnit reasonGO) {
        this.moveState = MoveState.FREE;
        if (notifyGC) {
            sendControlStateToClient(false, reasonGO);
        }
        return 0;
    }
    
    /**
     * 开始复活
     */
    public int beginReliving(boolean notifyGC, GameUnit reasonGO) {
        // 子类实现具体逻辑
        return 0;
    }
    
    /**
     * 结束复活
     */
    public int endReliving(boolean notifyGC, GameUnit reasonGO) {
        // 子类实现具体逻辑
        return 0;
    }
    
    // 血量和魔法值相关
    /**
     * 获取当前血量
     */
    public int getCurrentHp() {
        return getFPData(EffectType.CUR_HP);
    }
    
    /**
     * 获取当前魔法值
     */
    public int getCurrentMp() {
        return getFPData(EffectType.CUR_MP);
    }
    
    /**
     * 改变血量
     */
    public abstract int changeCurHp(GameUnit reasonGO, HpMpChangeReason reason, int changeValue, int skillId, EffectType effectType);
    
    /**
     * 改变魔法值
     */
    public int changeCurMp(GameUnit reasonGO, HpMpChangeReason reason, int changeValue) {
        int newMp = Math.max(0, Math.min(getMaxMp(), getCurrentMp() + changeValue));
        int actualChange = newMp - getCurrentMp();
        
        if (actualChange != 0) {
            setFPData(EffectType.CUR_MP, newMp);
            sendMpChangeToClient(reasonGO, reason, actualChange);
        }
        
        return 0;
    }
    
    /**
     * 恢复满血
     */
    public int fullHp() {
        int maxHp = getMaxHp();
        setFPData(EffectType.CUR_HP, maxHp);
        sendHpChangeToClient(this, HpMpChangeReason.RECOVER, maxHp - getCurrentHp());
        return 0;
    }
    
    /**
     * 恢复满蓝
     */
    public int fullMp() {
        int maxMp = getMaxMp();
        setFPData(EffectType.CUR_MP, maxMp);
        sendMpChangeToClient(this, HpMpChangeReason.RECOVER, maxMp - getCurrentMp());
        return 0;
    }
    
    // Buff系统
    /**
     * 检查是否可以添加Buff
     */
    public boolean canAddBuff() {
        return buffs.size() < GameConstants.MAX_BUFFS;
    }
    
    /**
     * 添加Buff
     */
    public int addBuff(int buffTypeId) {
        if (!canAddBuff()) {
            return -1; // Buff数量已达上限
        }
        
        BuffConfig config = BattleConfigManager.getBuffConfig(buffTypeId);
        if (config == null) {
            return -1; // Buff配置不存在
        }
        
        Buff buff = new Buff(config, this);
        buffs.add(buff);
        buff.start();
        
        sendBuffAddToClient(buff);
        return 0;
    }
    
    /**
     * 移除Buff
     */
    public int removeBuff(int buffProjectId) {
        for (int i = 0; i < buffs.size(); i++) {
            Buff buff = buffs.get(i);
            if (buff.getProjectId() == buffProjectId) {
                buff.end();
                buffs.remove(i);
                sendBuffRemoveToClient(buffProjectId);
                return 0;
            }
        }
        return -1; // 未找到指定Buff
    }
    
    // 移动效果相关
    /**
     * 设置移动效果
     */
    public void setMoveEffect(int moveId, boolean activeMove) {
        this.moveEffectId = moveId;
        this.ifActiveMove = activeMove;
    }
    
    /**
     * 检查是否被强制移动
     */
    public boolean isForceMoved() {
        return !ifActiveMove && moveEffectId != 0;
    }
    
    /**
     * 移除移动效果
     */
    public void removeMoveEffect(int moveId) {
        if (this.moveEffectId == moveId) {
            this.moveEffectId = 0;
            this.ifActiveMove = true;
        }
    }
    
    // 被动技能相关
    /**
     * 添加被动技能
     */
    public int addPassiveSkill(PassiveSkillType type, int uniqueId) {
        passiveSkills.computeIfAbsent(type, k -> new ArrayList<>()).add(new PassiveSkill(uniqueId));
        return 0;
    }
    
    /**
     * 移除被动技能
     */
    public int removePassiveSkill(PassiveSkillType type, int uniqueId) {
        List<PassiveSkill> skills = passiveSkills.get(type);
        if (skills != null) {
            skills.removeIf(skill -> skill.getUniqueId() == uniqueId);
            if (skills.isEmpty()) {
                passiveSkills.remove(type);
            }
        }
        return 0;
    }
    
    /**
     * 获取指定类型的被动技能列表
     */
    public List<PassiveSkill> getPassiveSkillList(PassiveSkillType type) {
        return passiveSkills.getOrDefault(type, new ArrayList<>());
    }
    
    // 受伤相关
    /**
     * 应用伤害
     */
    public int applyHurt(GameUnit enemyGO, int hurtValue, EffectType hurtType, int[] finalHurtValue, boolean isNormalAttack, boolean isBlast) {
        int actualHurt = calculateActualHurt(hurtValue, hurtType, isNormalAttack, isBlast);
        finalHurtValue[0] = actualHurt;
        
        changeCurHp(enemyGO, HpMpChangeReason.HURT, -actualHurt, 0, hurtType);
        
        return 0;
    }
    
    /**
     * 计算实际伤害
     */
    protected int calculateActualHurt(int baseHurt, EffectType hurtType, boolean isNormalAttack, boolean isBlast) {
        // 这里可以实现伤害计算逻辑
        return baseHurt;
    }
    
    // 辅助方法
    /**
     * 获取参数值
     */
    public int getFPData(EffectType type) {
        return parameterManager.getParameter(type);
    }
    
    /**
     * 设置参数值
     */
    public void setFPData(EffectType type, int value) {
        parameterManager.setParameter(type, value);
    }
    
    /**
     * 改变参数值
     */
    public int changeFPData(EffectType type, int changeNum, int percent, boolean ifAdd, int uniqueId) {
        int currentValue = getFPData(type);
        int newValue;
        
        if (ifAdd) {
            newValue = currentValue + changeNum + (currentValue * percent / 100);
        } else {
            newValue = currentValue - changeNum - (currentValue * percent / 100);
        }
        
        setFPData(type, newValue);
        return 0;
    }
    
    // 检查方法
    /**
     * 检查是否死亡
     */
    public boolean isDead() {
        return moveState == MoveState.DEAD || isExpired();
    }
    
    /**
     * 获取仇恨等级
     */
    public HateLevel getHateLevel(GameUnit go) {
        // 实现仇恨计算逻辑
        return HateLevel.NONE;
    }
    
    /**
     * 获取当前移动速度
     */
    public int getCurrentMoveSpeed() {
        // 基础速度可能受到Buff/技能影响
        return getFPData(EffectType.MOVE_SPEED);
    }
    
    // 抽象方法
    /**
     * 获取最大血量
     */
    public abstract int getMaxHp();
    
    /**
     * 获取最大魔法值
     */
    public abstract int getMaxMp();
    
    /**
     * 获取碰撞半径
     */
    public abstract int getCollideRadius();
    
    // 消息发送方法
    /**
     * 发送移动状态到客户端
     */
    protected abstract void sendMoveStateToClient();
    
    /**
     * 发送技能状态到客户端
     */
    protected abstract void sendSkillStateToClient(Skill skill, SkillState state);
    
    /**
     * 发送控制状态到客户端
     */
    protected abstract void sendControlStateToClient(boolean isControlled, GameUnit reasonGO);
    
    /**
     * 发送血量变化到客户端
     */
    protected abstract void sendHpChangeToClient(GameUnit reasonGO, HpMpChangeReason reason, int changeValue);
    
    /**
     * 发送魔法值变化到客户端
     */
    protected abstract void sendMpChangeToClient(GameUnit reasonGO, HpMpChangeReason reason, int changeValue);
    
    /**
     * 发送Buff添加到客户端
     */
    protected abstract void sendBuffAddToClient(Buff buff);
    
    /**
     * 发送Buff移除到客户端
     */
    protected abstract void sendBuffRemoveToClient(int buffProjectId);
    
    // MoveState getter和setter
    public MoveState getMoveState() {
        return moveState;
    }
    
    public void setMoveState(MoveState moveState) {
        this.moveState = moveState;
    }
    
    // Camp getter和setter
    public UnitCamp getCamp() {
        return camp;
    }
    
    public void setCamp(UnitCamp camp) {
        this.camp = camp;
    }
    
    // SightObject接口实现
    @Override
    public int getSightPosX() {
        return (int) getPosition().x;
    }
    
    @Override
    public int getSightPosY() {
        return (int) getPosition().z;
    }
    
    // SightLight接口实现
    @Override
    public float getSightX() {
        return getPosition().x;
    }
    
    @Override
    public float getSightY() {
        return getPosition().z;
    }
    
    // fastArrayId getter和setter
    public int getFastArrayId() {
        return fastArrayId;
    }
    
    public void setFastArrayId(int fastArrayId) {
        this.fastArrayId = fastArrayId;
    }
}