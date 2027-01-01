package com.gzc.just.play.last.war.sceneserver.passive;

import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveEffectConfigService;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillConfigService;
import com.gzc.just.play.last.war.sceneserver.battle.world.PassiveEffectConfigWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.PassiveSkillConfigWriteDao;

/**
 * 被动配置约束服务的测试夹具：为静态入口改实例方法后的调用点提供共享实例。
 */
public final class PassiveConfigServices {

    /** 被动效果配置约束服务实例。 */
    public static final PassiveEffectConfigService EFFECT =
        new PassiveEffectConfigService(new PassiveEffectConfigWriteDao());

    /** 被动技能配置约束服务实例。 */
    public static final PassiveSkillConfigService SKILL =
        new PassiveSkillConfigService(new PassiveSkillConfigWriteDao());

    private PassiveConfigServices() {
    }
}
