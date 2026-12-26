package com.gzc.just.play.last.war.centralserver.battle.model;

import lombok.Getter;

import com.gzc.just.play.last.war.common.layer.process.ProcessPojo;

/** 单个 AI 补位的身份：同场唯一中文名与随机头像（对齐 C++ SAiRobot 的 nickname / headid）。 */
@Getter
public class AiRobotIdentity implements ProcessPojo {

    private final String nickname;

    private final int headId;

    public AiRobotIdentity(String nickname, int headId) {
        this.nickname = nickname;
        this.headId = headId;
    }

}
