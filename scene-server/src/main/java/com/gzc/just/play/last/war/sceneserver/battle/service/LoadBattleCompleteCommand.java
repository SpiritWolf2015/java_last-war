package com.gzc.just.play.last.war.sceneserver.battle.service;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/** 加载完成 command：标记完成并按重连状态回放快照。 */
public class LoadBattleCompleteCommand implements BattleCommand {

    /** 承载动作逻辑的服务。 */
    private final BattlePlayerStateMessageService owner;

    /** 用户 ID。 */
    private final long uid;

    public LoadBattleCompleteCommand(BattlePlayerStateMessageService owner, long uid) {
        this.owner = owner;
        this.uid = uid;
    }

    @Override
    public void execute(BattleSession session) {
        owner.runLoadBattleComplete(session, uid);
    }
}
