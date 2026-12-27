package com.gzc.just.play.last.war.centralserver.service;

import javax.inject.Inject;

import com.gzc.just.play.last.war.centralserver.battle.model.AiRobotIdentity;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * AI 机器人身份构造入口（dao 独占 pojo 所有权）。
 */
public class AiRobotIdentityFactoryDao implements ProcessDao {

    @Inject
    public AiRobotIdentityFactoryDao() {
    }

    /** 构造 AI 机器人身份值对象。 */
    public static AiRobotIdentity create(String nickname, int headId) {
        return new AiRobotIdentity(nickname, headId);
    }

}
