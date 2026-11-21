package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** SetWantUseSkillCommand：owner 线程内重入本方法。 */
public class SetWantUseSkillCommand implements BattleCommand {

    /** 重入参数 playerId。 */
    private final long playerId;

    /** 重入参数 skillId。 */
    private final int skillId;

    /** 重入参数 targetObjGuid。 */
    private final long targetObjGuid;

    /** 重入参数 targetX。 */
    private final double targetX;

    /** 重入参数 targetZ。 */
    private final double targetZ;

    /** 重入参数 nowMillis。 */
    private final long nowMillis;

    public SetWantUseSkillCommand(
        long playerId,
        int skillId,
        long targetObjGuid,
        double targetX,
        double targetZ,
        long nowMillis) {
        this.playerId = playerId;
        this.skillId = skillId;
        this.targetObjGuid = targetObjGuid;
        this.targetX = targetX;
        this.targetZ = targetZ;
        this.nowMillis = nowMillis;
    }

    @Override
    public void execute(BattleSession session) {
        session.setWantUseSkill(playerId, skillId, targetObjGuid, targetX, targetZ, nowMillis);
    }
}
