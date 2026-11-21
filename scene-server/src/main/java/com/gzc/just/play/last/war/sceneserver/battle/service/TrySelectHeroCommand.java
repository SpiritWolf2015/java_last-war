package com.gzc.just.play.last.war.sceneserver.battle.service;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/** 试选英雄 command：委托 trySelectHero。 */
public class TrySelectHeroCommand implements BattleCommand {

    /** 承载动作逻辑的服务。 */
    private final BattlePlayerStateMessageService owner;

    /** 用户 ID。 */
    private final long uid;

    /** 英雄 ID。 */
    private final int hid;

    public TrySelectHeroCommand(BattlePlayerStateMessageService owner, long uid, int hid) {
        this.owner = owner;
        this.uid = uid;
        this.hid = hid;
    }

    @Override
    public void execute(BattleSession session) {
        owner.runTrySelectHero(session, uid, hid);
    }
}
