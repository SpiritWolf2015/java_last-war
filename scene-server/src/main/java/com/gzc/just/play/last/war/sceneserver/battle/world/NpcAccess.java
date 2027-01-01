package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * NPC 就近业务规则的只读窄接口：由本场 NpcService 承接，
 * 供跨契约族调用方持有，避免直接引用实现类型。
 */
public interface NpcAccess {

    Position getWmBornPos(NPC npc);

    void setWmBornPos(NPC npc, Position wmBornPos);

    List<Position> getOccupyPath(NPC npc);

    void setOccupyPath(NPC npc, List<Position> path);

    void setHoldNpcState(NPC npc, boolean enabled, int objectType, long ownerGuid);

    boolean hasHoldNpcState(NPC npc);

    UnitConfig getNpcTypeConfig(NPC npc);

    boolean isAltarBuildingForIcon(NPC npc);

    boolean isBaseBuilding(NPC npc);

    boolean isNotNeedSynSight(NPC npc);

    String toDebugString(NPC npc);
}
