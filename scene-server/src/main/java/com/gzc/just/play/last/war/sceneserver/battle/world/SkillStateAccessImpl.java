package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;

/**
 * 技能状态判定窄接口的实现承载者：承载枚举谓词逻辑，供 dao 层持有。
 */
public class SkillStateAccessImpl implements InBattleDao, SkillStateAccess {

    /** 由编译期图构造。 */
    @Inject
    public SkillStateAccessImpl() {
    }

    @Override
    public boolean isRunning(SkillState state) {
        return state != SkillState.FREE && state != SkillState.END;
    }

    @Override
    public boolean canBeInterrupted(SkillState state) {
        return state == SkillState.PREPARING || state == SkillState.RELEASING;
    }
}
