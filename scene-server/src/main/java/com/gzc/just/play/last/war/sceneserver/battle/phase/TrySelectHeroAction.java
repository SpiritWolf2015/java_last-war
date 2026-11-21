package com.gzc.just.play.last.war.sceneserver.battle.phase;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/** 试选英雄阶段动作：委托 trySelectHero。 */
public class TrySelectHeroAction implements Consumer<BattleSession> {

    /** 承载动作逻辑的服务。 */
    private final BattlePhaseAppService owner;

    /** 用户 ID。 */
    private final long uid;

    /** 英雄 ID。 */
    private final int hid;

    public TrySelectHeroAction(BattlePhaseAppService owner, long uid, int hid) {
        this.owner = owner;
        this.uid = uid;
        this.hid = hid;
    }

    @Override
    public void accept(BattleSession session) {
        owner.runTrySelectHero(session, uid, hid);
    }
}
