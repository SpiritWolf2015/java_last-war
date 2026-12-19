package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.HashMap;
import java.util.Map;
import javax.inject.Inject;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 移动同步系统：决定何时下发 RunState/FreeState，并把消息仅发送给“可见 watcher”。
 */
@BattleScope
public class MovementSyncSystem implements InBattleService {

    private final GameUnitQueryService gameUnitQueryService;

    private final GameObjectService gameObjectService;

    private final BattleMathService battleMathService;

    private final BattleNotifyGateway notifyGateway;

    private final BattleUnitSpaceLookup unitSpace;

    private final Map<Long, UnitMoveSyncState> unitMoveSyncStates = new HashMap<>();

    @Inject
    public MovementSyncSystem(BattleNotifyGateway notifyGateway,
                BattleUnitSpaceLookup unitSpace, SightSystem sightSystem,
            GameUnitQueryService gameUnitQueryService, GameObjectService gameObjectService,
            BattleMathService battleMathService) {
        this.gameUnitQueryService = gameUnitQueryService;
        this.gameObjectService = gameObjectService;
        this.battleMathService = battleMathService;
        this.notifyGateway = notifyGateway;
        this.unitSpace = unitSpace;
    }

    public void onUnitRemoved(long objGuid) {
        if (objGuid > 0) {
            unitMoveSyncStates.remove(objGuid);
        }
    }

    public void syncIfNeeded(GameUnit unit, long nowMillis) {
        if (unit == null) {
            return;
        }
        long objGuid = unit.getObjectId();
        if (objGuid <= 0) {
            return;
        }

        // 对齐 C++：死亡/回生阶段由 SyncState/ReliveState/DeadState 驱动，这里不要误发 Free/Run。
        // 同时清空本地缓存，确保从 Dead/Reliving 恢复后会立即补发一次 Free/Run。
        if (unit.isDead() || unit.isReliving() || gameUnitQueryService.isInSkillSyncState(unit)) {
            unitMoveSyncStates.remove(objGuid);
            return;
        }

        // 需要有发送能力
        if (notifyGateway.getBattleOutboundInternal() == null
            && notifyGateway.getBattleUnicastOutboundInternal() == null) {
            return;
        }

        // GS->GC 协议使用 int32 坐标
        int x = (int) Math.round(unit.getPosX());
        int z = (int) Math.round(unit.getPosZ());
        int angle = battleMathService.calcAngleRadTimes10000(gameObjectService.getDirection(unit));
        boolean moving = gameUnitQueryService.isMoving(unit);

        UnitMoveSyncState st = unitMoveSyncStates.get(objGuid);
        if (st == null) {
            st = new UnitMoveSyncState();
            unitMoveSyncStates.put(objGuid, st);
        }

        boolean posChanged = (x != st.sentX) || (z != st.sentZ) || (angle != st.sentAngle);
        boolean shouldSend;

        if (moving) {
            shouldSend = (!st.sentInitialized) || (!st.sentMoving)
                || (posChanged && (nowMillis - st.lastSentAt) >= BattleSystemConsts.MOVE_SYNC_INTERVAL_MS);
            if (shouldSend) {
                int moveSpeed = (int) Math.max(0, Math.round(gameUnitQueryService.getMoveSpeed(unit)));
                GSToGC.RunningState msg = GSToGC.RunningState.newBuilder()
                    .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectRunState)
                    .setObjguid(objGuid)
                    .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                    .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                    .setMovespeed(moveSpeed)
                    .build();
                // 对齐 C++ SSSkillEffect_Move.cpp: NotifyMoveToGC -> GetBattle()->SendMsgToAllWatcher
                notifyGateway.sendMsgToAllWatcher(objGuid, msg,
                    GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectRunState_VALUE);

                // 同步 HeroRuntime（如果是英雄）
                unitSpace.updateHeroPos(objGuid, x, z, angle);

                st.sentInitialized = true;
                st.sentMoving = true;
                st.sentX = x;
                st.sentZ = z;
                st.sentAngle = angle;
                st.lastSentAt = nowMillis;
            }
        } else {
            // 停止移动 or 静止时位置变化（例如 MoveTar/Teleport）都用 FreeState
            shouldSend = (!st.sentInitialized) || (st.sentMoving) || posChanged;
            if (shouldSend) {
                GSToGC.FreeState msg = GSToGC.FreeState.newBuilder()
                    .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState)
                    .setObjguid(objGuid)
                    .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                    .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                    .build();
                // 对齐 C++ SSSkillEffect_Move.cpp: NotifyStopMoveToGC -> GetBattle()->SendMsgToAllWatcher
                notifyGateway.sendMsgToAllWatcher(objGuid, msg,
                    GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE);

                // 同步 HeroRuntime（如果是英雄）
                unitSpace.updateHeroPos(objGuid, x, z, angle);

                st.sentInitialized = true;
                st.sentMoving = false;
                st.sentX = x;
                st.sentZ = z;
                st.sentAngle = angle;
                st.lastSentAt = nowMillis;
            }
        }
    }

}
