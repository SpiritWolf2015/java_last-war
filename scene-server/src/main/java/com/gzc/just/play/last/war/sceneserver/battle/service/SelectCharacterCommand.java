package com.gzc.just.play.last.war.sceneserver.battle.service;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/** 选角 command：写入角色与英雄类型。 */
public class SelectCharacterCommand implements BattleCommand {

    /** 承载动作逻辑的服务。 */
    private final BattlePlayerStateMessageService owner;

    /** 用户 ID。 */
    private final long uid;

    /** 角色 ID。 */
    private final Long cid;

    /** 英雄类型 ID。 */
    private final Integer hid;

    public SelectCharacterCommand(BattlePlayerStateMessageService owner, long uid, Long cid, Integer hid) {
        this.owner = owner;
        this.uid = uid;
        this.cid = cid;
        this.hid = hid;
    }

    @Override
    public void execute(BattleSession session) {
        owner.runSelectCharacter(session, uid, cid, hid);
    }
}
