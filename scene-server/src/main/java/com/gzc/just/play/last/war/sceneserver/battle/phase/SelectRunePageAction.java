package com.gzc.just.play.last.war.sceneserver.battle.phase;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/** 选择符文页阶段动作：委托 selectRunePage。 */
public class SelectRunePageAction implements Consumer<BattleSession> {

    /** 承载动作逻辑的服务。 */
    private final BattlePhaseAppService owner;

    /** 用户 ID。 */
    private final long uid;

    /** 符文页序号。 */
    private final int page;

    public SelectRunePageAction(BattlePhaseAppService owner, long uid, int page) {
        this.owner = owner;
        this.uid = uid;
        this.page = page;
    }

    @Override
    public void accept(BattleSession session) {
        owner.runSelectRunePage(session, uid, page);
    }
}
