package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleNotifyService;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;

/**
 * 出站通知能力：在 BattleOutboundGateway 之外补充技能模型与英雄状态类通知。
 */
public interface BattleNotifyGateway extends BattleOutboundGateway {

    void notifySkillModelStartForceMove(long guid, int effectId, Position beginPos, Vector3 dir, int speed);

    void notifySkillModelStartForceMoveStop(long guid, int effectId, Position pos);

    void notifySkillModelStartForceMoveTeleport(long guid, int effectId, Position beginPos, Vector3 beginDir,
        Position tarPos);

    void notifySkillModelRange(long guid, int effectId, int uniqueId, Vector3 dir, Position pos);

    void notifySkillModelRangeEnd(long guid, int uniqueId);

    void notifySkillModelRangeEnd(long guid, int uniqueId, Position pos);

    void notifySkillModelLeading(long guid, int effectId, int uniqueId, long targetGuid, int state);

    void notifySummonLifeTime(long anchorGuid, long npcGuid, int lifeTimeMs, int restTimeMs, Position pos, Vector3 dir);

    long notifySkillModelStartLink(long guid,  Position beginPos, long targetGuid, int effectId, int uniqueId,
        boolean useCasterPosAsStartPoint);

    long notifySkillModelStartLink(long guid, Position beginPos, long targetGuid, int effectId, int uniqueId);

    void notifySkillModelPurification(long guid, long targetGuid, int effectId);

    void notifySkillInfoChanged(long heroObjGuid);

    void notifyBlastHurt(long objGuid, int blastHp);

    void notifySkillModelStopLink(long anchorGuid, int uniqueId);

    void notifySkillModelHitTarget(long casterGuid, int effectId, long targetGuid);

    BattleNotifyService getNotifyService();

    void notifyFuryStateChanged(long heroObjGuid);

    GameUnitListener createUnitBroadcastListener(long objGuid);
}
