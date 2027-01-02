package com.gzc.just.play.last.war.sceneserver.process.dao;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;

/**
 * PassiveSkillConfig 跨族 pojo 访问的 dao 具名入口（pojo 由 dao 独占）。
 */
public final class ProcessPassiveSkillConfigQueryDao implements ProcessDao {

    @Inject
    public ProcessPassiveSkillConfigQueryDao() {
    }

    /** getPassiveSkillId 的具名入口。 */
    public int getPassiveSkillId(PassiveSkillConfig pojo) {
        return pojo.getPassiveSkillId();
    }

    /** getRangeType 的具名入口。 */
    public int getRangeType(PassiveSkillConfig pojo) {
        return pojo.getRangeType();
    }

    /** isHasStartEffect 的具名入口。 */
    public boolean isHasStartEffect(PassiveSkillConfig pojo) {
        return pojo.isHasStartEffect();
    }
}
