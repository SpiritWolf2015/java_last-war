package com.gzc.just.play.last.war.sceneserver.ai;

/**
 * AI配置类
 * 
 * 定义AI的行为参数
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
public class AIConfig {
    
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
     * AI类型枚举
     */
    public enum AIType {
        PASSIVE,    // 被动型：不主动攻击
        NORMAL,     // 普通型：正常攻击和追击
        AGGRESSIVE, // 激进型：主动攻击，追击距离更远
        DEFENSIVE,  // 防御型：优先防御，不主动追击
        BERSERKER   // 狂战士型：血量越低攻击越猛
    }   

    /**     * 创建默认配置     */
    public static AIConfig createDefault() {
                return new AIConfig();
                }
                    /**
                     *      * 创建被动型AI配置     */
                        public static AIConfig createPassive() {
                                   AIConfig config = new AIConfig();
                                           config.aiType = AIType.PASSIVE;        config.detectionRange = 100.0f;
                                                   config.chaseRange = 200.0f;
                                                           config.canChase = false;
                                                                   config.skillUseProbability = 0.1f;
                                                                           return config;
                                                                            }
                                                                                
                                                                            /**\   * 创建激进型AI配置     */
                                                                                public static AIConfig createAggressive() {
                                                                                            AIConfig config = new AIConfig();
                                                                                                    config.aiType = AIType.AGGRESSIVE;
                                                                                                            config.detectionRange = 500.0f;
                                                                                                                    config.chaseRange = 800.0f;
                                                                                                                            config.attackInterval = 800;
                                                                                                                                    config.skillInterval = 2000;
                                                                                                                                            config.skillUseProbability = 0.5f;
                                                                                                                                                    config.threatDecayRate = 0.98f; // 威胁值衰减更慢
                                                                                                                                                            return config;
                                                                                                                                                            }    
                                                                                                                                                                /**     * 创建防御型AI配置     */
                                                                                                                                                                    public static AIConfig createDefensive() {
                                                                                                                                                                                AIConfig config = new AIConfig();
                                                                                                                                                                                        config.aiType = AIType.DEFENSIVE;
                                                                                                                                                                                                config.detectionRange = 200.0f;
                                                                                                                                                                                                        config.chaseRange = 300.0f;
                                                                                                                                                                                                                config.attackInterval = 1200;
                                                                                                                                                                                                                        config.skillUseProbability = 0.4f;
                                                                                                                                                                                                                                config.canFlee = true;
                                                                                                                                                                                                                                        config.fleeHealthThreshold = 0.3f;
                                                                                                                                                                                                                                                return config;
                                                                                                                                                                                                                                                }    
                                                                                                                                                                                                                                                    /**     * 创建狂战士型AI配置\n     */    public static AIConfig createBerserker() {
                                                                                                                                                                                                                                                                AIConfig config = new AIConfig();
                                                                                                                                                                                                                                                                        config.aiType = AIType.BERSERKER;
                                                                                                                                                                                                                                                                                config.detectionRange = 400.0f;
                                                                                                                                                                                                                                                                                        config.chaseRange = 600.0f;
                                                                                                                                                                                                                                                                                                config.attackInterval = 600;
                                                                                                                                                                                                                                                                                                        config.skillInterval = 1500;
                                                                                                                                                                                                                                                                                                                config.skillUseProbability = 0.7f;
                                                                                                                                                                                                                                                                                                                        config.canFlee = false;
                                                                                                                                                                                                                                                                                                                                return config;
                                                                                                                                                                                                                                                                                                                                }    
                                                                                                                                                                                                                                                                                                                                    /**     * 根据血量百分比调整行为参数（用于狂战士型）     */
                                                                                                                                                                                                                                                                                                                                        public void adjustForHealthPercentage(float healthPercentage) {
                                                                                                                                                                                                                                                                                                                                                    if (aiType == AIType.BERSERKER) {
                                                                                                                                                                                                                                                                                                                                                                    // 血量越低，攻击越频繁
                                                                                                                                                                                                                                                                                                                                                                                float healthFactor = 1.0f - healthPercentage;
                                                                                                                                                                                                                                                                                                                                                                                            attackInterval = (long) (1000 * (1.0f - healthFactor * 0.5f));
                                                                                                                                                                                                                                                                                                                                                                                                        skillUseProbability = Math.min(0.9f, 0.3f + healthFactor * 0.6f);\n        }\n    }\n    \n    /**\n     * 验证配置有效性\n     */\n    public boolean isValid() {\n        return detectionRange > 0 && attackRange > 0 && chaseRange >= attackRange &&\n               attackInterval > 0 && skillInterval > 0 && moveInterval > 0 &&\n               threatDecayRate > 0 && threatDecayRate <= 1.0f &&\n               skillUseProbability >= 0 && skillUseProbability <= 1.0f &&\n               fleeHealthThreshold >= 0 && fleeHealthThreshold <= 1.0f;\n    }\n    \n    // ==================== Getter和Setter方法 ====================\n    \n    public float getDetectionRange() {\n        return detectionRange;\n    }\n    \n    public void setDetectionRange(float detectionRange) {\n        this.detectionRange = detectionRange;\n    }\n    \n    public float getAttackRange() {\n        return attackRange;\n    }\n    \n    public void setAttackRange(float attackRange) {\n        this.attackRange = attackRange;\n    }\n    \n    public float getChaseRange() {\n        return chaseRange;\n    }\n    \n    public void setChaseRange(float chaseRange) {\n        this.chaseRange = chaseRange;\n    }\n    \n    public float getPatrolRadius() {\n        return patrolRadius;\n    }\n    \n    public void setPatrolRadius(float patrolRadius) {\n        this.patrolRadius = patrolRadius;\n    }\n    \n    public long getAttackInterval() {\n        return attackInterval;\n    }\n    \n    public void setAttackInterval(long attackInterval) {\n        this.attackInterval = attackInterval;\n    }\n    \n    public long getSkillInterval() {\n        return skillInterval;\n    }\n    \n    public void setSkillInterval(long skillInterval) {\n        this.skillInterval = skillInterval;\n    }\n    \n    public long getMoveInterval() {\n        return moveInterval;\n    }\n    \n    public void setMoveInterval(long moveInterval) {\n        this.moveInterval = moveInterval;\n    }\n    \n    public float getThreatDecayRate() {\n        return threatDecayRate;\n    }\n    \n    public void setThreatDecayRate(float threatDecayRate) {\n        this.threatDecayRate = threatDecayRate;\n    }\n    \n    public float getAttackThreatIncrease() {\n        return attackThreatIncrease;\n    }\n    \n    public void setAttackThreatIncrease(float attackThreatIncrease) {\n        this.attackThreatIncrease = attackThreatIncrease;\n    }\n    \n    public float getForcedTargetThreat() {\n        return forcedTargetThreat;\n    }\n    \n    public void setForcedTargetThreat(float forcedTargetThreat) {\n        this.forcedTargetThreat = forcedTargetThreat;\n    }\n    \n    public float getSkillUseProbability() {\n        return skillUseProbability;\n    }\n    \n    public void setSkillUseProbability(float skillUseProbability) {\n        this.skillUseProbability = skillUseProbability;\n    }\n    \n    public float getFleeHealthThreshold() {\n        return fleeHealthThreshold;\n    }\n    \n    public void setFleeHealthThreshold(float fleeHealthThreshold) {\n        this.fleeHealthThreshold = fleeHealthThreshold;\n    }\n    \n    public boolean isCanPatrol() {\n        return canPatrol;\n    }\n    \n    public void setCanPatrol(boolean canPatrol) {\n        this.canPatrol = canPatrol;\n    }\n    \n    public boolean isCanChase() {\n        return canChase;\n    }\n    \n    public void setCanChase(boolean canChase) {\n        this.canChase = canChase;\n    }\n    \n    public boolean isCanFlee() {\n        return canFlee;\n    }\n    \n    public void setCanFlee(boolean canFlee) {\n        this.canFlee = canFlee;\n    }\n    \n    public boolean isCanUseSkills() {\n        return canUseSkills;\n    }\n    \n    public void setCanUseSkills(boolean canUseSkills) {\n        this.canUseSkills = canUseSkills;\n    }\n    \n    public AIType getAiType() {\n        return aiType;\n    }\n    \n    public void setAiType(AIType aiType) {\n        this.aiType = aiType;\n    }\n    \n    @Override\n    public String toString() {\n        return String.format(\"AIConfig{type=%s, detection=%.1f, attack=%.1f, chase=%.1f}\",\n                aiType, detectionRange, attackRange, chaseRange);\n    }\n}