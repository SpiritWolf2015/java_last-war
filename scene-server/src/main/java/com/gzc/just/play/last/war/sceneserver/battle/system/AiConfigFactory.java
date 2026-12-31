package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.AIType;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * AI 配置的 service 层工厂（单轨化批 C 从原配置类拆出）。
 *
 * <p>承接 8 个按 AI 类型创建配置的入口，运行期配置值对象 AIConfig 不是四层契约类，
 * 由本工厂构造。本类由 @BattleScope 编译期图构造，SHALL NOT 由 new 产生。
 */
@BattleScope
public final class AiConfigFactory implements InBattleService {

    @Inject
    public AiConfigFactory() {
    }

    /** 创建默认配置。 */
    public AIConfig createDefault() {
        return new AIConfig();
    }

    /** C++ Soldier：沿路径推进、允许追击，归位后继续压线。 */
    public AIConfig createSoldierDefault() {
        AIConfig config = new AIConfig();
        config.setPatrolRadius(0.0f);
        config.setCanPatrol(true);
        config.setCanChase(true);
        config.setSkillUseProbability(0.2f);
        return config;
    }

    /** C++ Wild：被动唤醒、允许追击，但回出生点时不做随机巡逻。 */
    public AIConfig createWildDefault() {
        AIConfig config = new AIConfig();
        config.setPatrolRadius(0.0f);
        config.setCanPatrol(false);
        config.setCanChase(true);
        config.setSkillUseProbability(0.2f);
        return config;
    }

    /** C++ Building：站桩找敌，不做巡逻/追击。 */
    public AIConfig createBuildingDefault() {
        AIConfig config = new AIConfig();
        config.setPatrolRadius(0.0f);
        config.setCanPatrol(false);
        config.setCanChase(false);
        config.setCanFlee(false);
        config.setSkillUseProbability(0.2f);
        return config;
    }

    /** 创建被动型AI配置。 */
    public AIConfig createPassive() {
        AIConfig config = new AIConfig();
        config.setAiType(AIType.PASSIVE);
        config.setDetectionRange(100.0f);
        config.setChaseRange(200.0f);
        config.setCanChase(false);
        config.setSkillUseProbability(0.1f);
        return config;
    }

    /** 创建激进型AI配置。 */
    public AIConfig createAggressive() {
        AIConfig config = new AIConfig();
        config.setAiType(AIType.AGGRESSIVE);
        config.setDetectionRange(500.0f);
        config.setChaseRange(800.0f);
        config.setAttackInterval(800);
        config.setSkillInterval(2000);
        config.setSkillUseProbability(0.5f);
        config.setThreatDecayRate(0.98f); // 威胁值衰减更慢
        return config;
    }

    /** 创建防御型AI配置。 */
    public AIConfig createDefensive() {
        AIConfig config = new AIConfig();
        config.setAiType(AIType.DEFENSIVE);
        config.setDetectionRange(200.0f);
        config.setChaseRange(300.0f);
        config.setAttackInterval(1200);
        config.setSkillUseProbability(0.4f);
        config.setCanFlee(true);
        config.setFleeHealthThreshold(0.3f);
        return config;
    }

    /** 创建狂战士型AI配置。 */
    public AIConfig createBerserker() {
        AIConfig config = new AIConfig();
        config.setAiType(AIType.BERSERKER);
        config.setDetectionRange(400.0f);
        config.setChaseRange(600.0f);
        config.setAttackInterval(600);
        config.setSkillInterval(1500);
        config.setSkillUseProbability(0.7f);
        config.setCanFlee(false);
        return config;
    }
}
