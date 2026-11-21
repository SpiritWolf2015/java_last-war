package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** ClearWantUseSkillCommand：owner 线程内重入本方法。 */
public class ClearWantUseSkillCommand implements BattleCommand {

    /** 重入参数 playerId。 */
    private final long playerId;

    public ClearWantUseSkillCommand(long playerId) {
        this.playerId = playerId;
    }

    @Override
    public void execute(BattleSession session) {
        session.clearWantUseSkill(playerId);
    }
}
