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

    /** queryPassiveSkillId 的具名入口。 */
    public int queryPassiveSkillId(PassiveSkillConfig pojo) {
        return pojo.getPassiveSkillId();
    }

    /** queryRangeType 的具名入口。 */
    public int queryRangeType(PassiveSkillConfig pojo) {
        return pojo.getRangeType();
    }

    /** queryHasStartEffect 的具名入口。 */
    public boolean queryHasStartEffect(PassiveSkillConfig pojo) {
        return pojo.isHasStartEffect();
    }
}
