package com.gzc.just.play.last.war.sceneserver.battle.service;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/** 引导步骤完成 command：委托战斗根对象处理。 */
public class GuideStepCompCommand implements BattleCommand {

    /** 用户 ID。 */
    private final long uid;

    /** 引导步骤完成消息。 */
    private final GCToSS.AskSSGuideStepComp msg;

    public GuideStepCompCommand(long uid, GCToSS.AskSSGuideStepComp msg) {
        this.uid = uid;
        this.msg = msg;
    }

    @Override
    public void execute(BattleSession session) {
        session.handleGuideStepComp(uid, msg);
    }
}
