package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.google.protobuf.Message;

import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishSink;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleMapNpcManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleReconnectSnapshotService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 本场战斗阶段上下文窄接口：供进程级编排经方法参数取得本场能力，SHALL NOT 提供跨战斗反查入口。
 *
 * <p>实现由 {@code @BattleScope} 编译期图构造，进程级编排 SHALL NOT 持有本接口字段，
 * SHALL NOT 经进程级会话管理器按 battleId 反查本场根对象。
 */
public interface BattlePhaseContextAccess {

    /** 启动本场战斗生命周期编排。 */
    void startBattle();

    /** 玩家断线时通知本场视野系统。 */
    void notifyPlayerDisconnected(long playerGuid);

    /** 向本场 OB 观众下发消息。 */
    void sendMsgToOB(Message msg, int msgId);

    /** 本场结束规则是否已装配。 */
    boolean hasFinishRules();

    /** 判定全员离线超时。 */
    boolean checkAllOfflineTimeout(BattleInfo battle, long now);

    /** 重置本场结束规则。 */
    void resetFinishRules();

    /** 注册战斗结束出口。 */
    void bindBattleFinishSink(BattleFinishSink sink);

    /** 加载本场地图配置 NPC。 */
    void loadMapConfigNpc();

    /** 取本场随机种子。 */
    long getRandomSeed();

    /** 找败方基地的对外 objGUID。 */
    long resolveLoserBaseObjGuid(int winnerCamp);

    /** 取玩家的英雄 objGUID。 */
    long resolveHeroObjGuid(BattleUserInfo userInfo);

    /** 按 objGUID 取本场单位。 */
    GameUnit getUnit(long objGuid);

    /** 下发个人与团队 CP 变化。 */
    void notifyCurCp(long targetGuid, int personCp, int teamCp);

    /** 本场能力包。 */
    BattleCapabilityBundle capabilityBundle();

    /** 本场重连快照能力承载者。 */
    BattleReconnectSnapshotService reconnectSnapshotService();

    /** 本场地图 NPC 管理承载者。 */
    BattleMapNpcManager mapNpcManager();

    /** 本场单位表具名更新能力。 */
    GameUnitTableAccess gameUnitTableAccess();

    /** 本场单位运行态具名写入能力。 */
    GameUnitWriteAccess gameUnitWriteAccess();
}
