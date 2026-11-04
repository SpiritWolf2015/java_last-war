package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Set;

import com.google.protobuf.Message;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession.BattleOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession.BattleUnicastOutbound;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightMsgType;

/**
 * 出站 / 通知能力窄接口：把战斗对外下发的能力从战斗根对象中收窄出来。
 *
 * <p>由 {@code BattleSession} 实现（门面转发到 SightSystem / BattleNotifyService）；
 * 战斗级通知服务与视野通知服务 SHALL 依赖本接口，SHALL NOT 持有战斗根对象引用。
 * 出站回调在装配后由工厂注入，故此处只暴露取用入口，不固化具体实现。
 */
public interface BattleOutboundGateway {

    BattleOutbound getBattleOutboundInternal();

    BattleUnicastOutbound getBattleUnicastOutboundInternal();

    void sendMsgToAllWatcher(long objGuid, Message msg, int msgId);

    void sendMsgToAllWatcher(Message msg, int msgId);

    void sendMsgToAllWatcher(long objGuid, Message msg, int msgId, long delayTimeMs);

    void sendMsgToAllWatcher(Message msg, int msgId, long delayTimeMs);

    void sendMsgToWatchers(Message msg, int msgId, Set<Long> watcherGuids);

    void sendMsgToWatchers(Message msg, int msgId, Set<Long> watcherGuids, long delayTimeMs);

    void sendMsgToWatchersByType(SightMsgType sightType, Message msg, int msgId,
        Set<Long> watcherGuids, long delayTimeMs);

    void sendMsgToSelfAndOB(Message msg, int msgId, long selfUserGuid);

    void sendMsgToOB(Message msg, int msgId);

    void sendHeroInfoSnapshotToWatcher(long watcherGuid, GameUnit unit);

    void sendSummonLifeSnapshotToWatcher(long watcherGuid, GameUnit unit, long nowMillis);

    void sendStateSnapshotToWatcher(long watcherGuid, GameUnit unit);

    void sendAltarIconSnapshotToWatcher(long watcherGuid, GameUnit unit);

    void notifyHeroInfoChanged(long heroObjGuid);

    void notifyCurCp(long targetGuid, int personCp, int teamCp);

    void notifyPassitiveSkillRelease(long guid, int passiveSkillId, int timeLeftMillis);

    void notifyAltarBSIco(long altarGuid, int objType, int opType);

    void notifyBornSoler(long objGuid, int objType, int campId, Position bornPos);
}
