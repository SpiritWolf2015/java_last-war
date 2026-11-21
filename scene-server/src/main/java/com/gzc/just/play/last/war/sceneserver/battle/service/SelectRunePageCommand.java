package com.gzc.just.play.last.war.sceneserver.battle.service;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/** 选择符文页 command：委托 selectRunePage。 */
public class SelectRunePageCommand implements BattleCommand {

    /** 承载动作逻辑的服务。 */
    private final BattlePlayerStateMessageService owner;

    /** 用户 ID。 */
    private final long uid;

    /** 符文页序号。 */
    private final int page;

    public SelectRunePageCommand(BattlePlayerStateMessageService owner, long uid, int page) {
        this.owner = owner;
        this.uid = uid;
        this.page = page;
    }

    @Override
    public void execute(BattleSession session) {
        owner.runSelectRunePage(session, uid, page);
    }
}
