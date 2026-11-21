package com.gzc.just.play.last.war.sceneserver.battle.phase;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/** 选角阶段动作：在 battle 线程内写入角色与英雄类型。 */
public class SelectCharacterAction implements Consumer<BattleSession> {

    /** 承载动作逻辑的服务。 */
    private final BattlePhaseAppService owner;

    /** 用户 ID。 */
    private final long uid;

    /** 角色 ID。 */
    private final Long cid;

    /** 英雄类型 ID。 */
    private final Integer hid;

    public SelectCharacterAction(BattlePhaseAppService owner, long uid, Long cid, Integer hid) {
        this.owner = owner;
        this.uid = uid;
        this.cid = cid;
        this.hid = hid;
    }

    @Override
    public void accept(BattleSession session) {
        owner.runSelectCharacter(session, uid, cid, hid);
    }
}
