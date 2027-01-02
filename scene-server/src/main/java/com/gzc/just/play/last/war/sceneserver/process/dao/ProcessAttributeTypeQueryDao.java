package com.gzc.just.play.last.war.sceneserver.process.dao;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;

/**
 * AttributeType 跨族 pojo 访问的 dao 具名入口（pojo 由 dao 独占）。
 */
public final class ProcessAttributeTypeQueryDao implements ProcessDao {

    @Inject
    public ProcessAttributeTypeQueryDao() {
    }

    /** queryDisplayName 的具名入口。 */
    public String queryDisplayName(AttributeType pojo) {
        return pojo.getDisplayName();
    }
}
