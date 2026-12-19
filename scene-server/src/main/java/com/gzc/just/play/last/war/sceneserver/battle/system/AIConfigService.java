package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.AIType;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * AI配置类
 *
 * 定义AI的行为参数
 */
@BattleScope
public class AIConfigService implements InBattleService {
    @Inject
    public AIConfigService() {
    }
    // 检测和攻击范围
    private float detectionRange = 300.0f;      // 检测范围

    private float attackRange = 150.0f;         // 攻击范围

    private float chaseRange = 500.0f;          // 追击范围

    private float patrolRadius = 200.0f;        // 巡逻半径

    // 行为间隔（毫秒）
    private long attackInterval = 1000;         // 攻击间隔

    private long skillInterval = 3000;          // 技能使用间隔

    private long moveInterval = 500;            // 移动间隔

    // 威胁系统
    private float threatDecayRate = 0.95f;      // 威胁值衰减率（每次心跳）

    private float attackThreatIncrease = 2.0f;  // 攻击时威胁值增加

    private float forcedTargetThreat = 10.0f;   // 强制目标的威胁值

    // 行为概率
    private float skillUseProbability = 0.3f;   // 技能使用概率

    private float fleeHealthThreshold = 0.2f;   // 逃跑血量阈值

    // 行为开关
    private boolean canPatrol = true;           // 是否可以巡逻

    private boolean canChase = true;            // 是否可以追击

    private boolean canFlee = false;            // 是否可以逃跑

    private boolean canUseSkills = true;        // 是否可以使用技能

    // AI类型
    private AIType aiType = AIType.NORMAL;      // AI类型

    /**
     * 创建默认配置
     */
    public AIConfigService createDefault() {
        return new AIConfigService();
    }

    /**
     * C++ Soldier：沿路径推进、允许追击，归位后继续压线。
     */
    public AIConfigService createSoldierDefault() {
        AIConfigService config = new AIConfigService();
        config.patrolRadius = 0.0f;
        config.canPatrol = true;
        config.canChase = true;
        config.skillUseProbability = 0.2f;
        return config;
    }

    /**
     * C++ Wild：被动唤醒、允许追击，但回出生点时不做随机巡逻。
     */
    public AIConfigService createWildDefault() {
        AIConfigService config = new AIConfigService();
        config.patrolRadius = 0.0f;
        config.canPatrol = false;
        config.canChase = true;
        config.skillUseProbability = 0.2f;
        return config;
    }

    /**
     * C++ Building：站桩找敌，不做巡逻/追击。
     */
    public AIConfigService createBuildingDefault() {
        AIConfigService config = new AIConfigService();
        config.patrolRadius = 0.0f;
        config.canPatrol = false;
        config.canChase = false;
        config.canFlee = false;
        config.skillUseProbability = 0.2f;
        return config;
    }

    /**
     * 创建被动型AI配置
     */
    public AIConfigService createPassive() {
        AIConfigService config = new AIConfigService();
        config.aiType = AIType.PASSIVE;
        config.detectionRange = 100.0f;
        config.chaseRange = 200.0f;
        config.canChase = false;
        config.skillUseProbability = 0.1f;
        return config;
    }

    /**
     * 创建激进型AI配置
     */
    public AIConfigService createAggressive() {
        AIConfigService config = new AIConfigService();
        config.aiType = AIType.AGGRESSIVE;
        config.detectionRange = 500.0f;
        config.chaseRange = 800.0f;
        config.attackInterval = 800;
        config.skillInterval = 2000;
        config.skillUseProbability = 0.5f;
        config.threatDecayRate = 0.98f; // 威胁值衰减更慢
        return config;
    }

    /**
     * 创建防御型AI配置
     */
    public AIConfigService createDefensive() {
        AIConfigService config = new AIConfigService();
        config.aiType = AIType.DEFENSIVE;
        config.detectionRange = 200.0f;
        config.chaseRange = 300.0f;
        config.attackInterval = 1200;
        config.skillUseProbability = 0.4f;
        config.canFlee = true;
        config.fleeHealthThreshold = 0.3f;
        return config;
    }

    /**
     * 创建狂战士型AI配置
     */
    public AIConfigService createBerserker() {
        AIConfigService config = new AIConfigService();
        config.aiType = AIType.BERSERKER;
        config.detectionRange = 400.0f;
        config.chaseRange = 600.0f;
        config.attackInterval = 600;
        config.skillInterval = 1500;
        config.skillUseProbability = 0.7f;
        config.canFlee = false;
        return config;
    }

    /**
     * 根据血量百分比调整行为参数（用于狂战士型）
     */
    public void adjustForHealthPercentage(float healthPercentage) {
        if (aiType == AIType.BERSERKER) {
            // 血量越低，攻击越频繁
            float healthFactor = 1.0f - healthPercentage;
            attackInterval = (long) (1000 * (1.0f - healthFactor * 0.5f));
            skillUseProbability = Math.min(0.9f, 0.3f + healthFactor * 0.6f);
        }
    }

    /**
     * 验证配置有效性
     */
    public boolean isValid() {
        return detectionRange > 0 && attackRange > 0 && chaseRange >= attackRange
            && attackInterval > 0 && skillInterval > 0 && moveInterval > 0
            && threatDecayRate > 0 && threatDecayRate <= 1.0f
            && skillUseProbability >= 0 && skillUseProbability <= 1.0f
            && fleeHealthThreshold >= 0 && fleeHealthThreshold <= 1.0f;
    }

    // ==================== Getter和Setter方法 ====================

    public float getDetectionRange() {
        return detectionRange;
    }

    public void setDetectionRange(float detectionRange) {
        this.detectionRange = detectionRange;
    }

    public float getAttackRange() {
        return attackRange;
    }

    public void setAttackRange(float attackRange) {
        this.attackRange = attackRange;
    }

    public float getChaseRange() {
        return chaseRange;
    }

    public void setChaseRange(float chaseRange) {
        this.chaseRange = chaseRange;
    }

    public float getPatrolRadius() {
        return patrolRadius;
    }

    public void setPatrolRadius(float patrolRadius) {
        this.patrolRadius = patrolRadius;
    }

    public long getAttackInterval() {
        return attackInterval;
    }

    public void setAttackInterval(long attackInterval) {
        this.attackInterval = attackInterval;
    }

    public long getSkillInterval() {
        return skillInterval;
    }

    public void setSkillInterval(long skillInterval) {
        this.skillInterval = skillInterval;
    }

    public long getMoveInterval() {
        return moveInterval;
    }

    public void setMoveInterval(long moveInterval) {
        this.moveInterval = moveInterval;
    }

    public float getThreatDecayRate() {
        return threatDecayRate;
    }

    public void setThreatDecayRate(float threatDecayRate) {
        this.threatDecayRate = threatDecayRate;
    }

    public float getAttackThreatIncrease() {
        return attackThreatIncrease;
    }

    public void setAttackThreatIncrease(float attackThreatIncrease) {
        this.attackThreatIncrease = attackThreatIncrease;
    }

    public float getForcedTargetThreat() {
        return forcedTargetThreat;
    }

    public void setForcedTargetThreat(float forcedTargetThreat) {
        this.forcedTargetThreat = forcedTargetThreat;
    }

    public float getSkillUseProbability() {
        return skillUseProbability;
    }

    public void setSkillUseProbability(float skillUseProbability) {
        this.skillUseProbability = skillUseProbability;
    }

    public float getFleeHealthThreshold() {
        return fleeHealthThreshold;
    }

    public void setFleeHealthThreshold(float fleeHealthThreshold) {
        this.fleeHealthThreshold = fleeHealthThreshold;
    }

    public boolean isCanPatrol() {
        return canPatrol;
    }

    public void setCanPatrol(boolean canPatrol) {
        this.canPatrol = canPatrol;
    }

    public boolean isCanChase() {
        return canChase;
    }

    public void setCanChase(boolean canChase) {
        this.canChase = canChase;
    }

    public boolean isCanFlee() {
        return canFlee;
    }

    public void setCanFlee(boolean canFlee) {
        this.canFlee = canFlee;
    }

    public boolean isCanUseSkills() {
        return canUseSkills;
    }

    public void setCanUseSkills(boolean canUseSkills) {
        this.canUseSkills = canUseSkills;
    }

    public AIType getAiType() {
        return aiType;
    }

    public void setAiType(AIType aiType) {
        this.aiType = aiType;
    }

    @Override
    public String toString() {
        return String.format("AIConfigService{type=%s, detection=%.1f, attack=%.1f, chase=%.1f}",
            aiType, detectionRange, attackRange, chaseRange);
    }
}
