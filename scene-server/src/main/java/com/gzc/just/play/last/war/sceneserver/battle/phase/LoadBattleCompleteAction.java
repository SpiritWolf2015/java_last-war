package com.gzc.just.play.last.war.sceneserver.battle.phase;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/** 加载完成阶段动作：标记完成并按重连状态回放快照。 */
public class LoadBattleCompleteAction implements Consumer<BattleSession> {

    /** 承载动作逻辑的服务。 */
    private final BattlePhaseAppService owner;

    /** 用户 ID。 */
    private final long uid;

    public LoadBattleCompleteAction(BattlePhaseAppService owner, long uid) {
        this.owner = owner;
        this.uid = uid;
    }

    @Override
    public void accept(BattleSession session) {
        owner.runLoadBattleComplete(session, uid);
    }
}
