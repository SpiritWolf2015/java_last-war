package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * NPC AI 类型判定规则服务：无状态，按单位对象类型、祭坛归属与 NPC 配置判定 AI 类型。
 *
 * <p>承接自 BattleUnitBehaviorService.resolveAiKind 与 NPC.isSoldier，逻辑逐句迁移；
 * 判定均为静态纯函数，调用方无需持有本场 service 实例。
 */
public class NpcAiKindService implements InBattleService {

    /**
     * 判定 NPC 的 AI 类型（对齐 C++ `CSSAI_Soldier` / `CSSAI_Wild` 的分派）。
     *
     * @param unit 目标 NPC
     * @return AI 类型
     */
    public static NPC.NpcAiKind resolveAiKind(GameUnit unit) {
        NPC npc = (NPC) unit;
        if (unit.getObjectType() == GameObjectType.BUILDING) {
            return NPC.NpcAiKind.BUILDING;
        }
        if (unit.getObjectType() == GameObjectType.SOLDIER) {
            return NPC.NpcAiKind.SOLDIER;
        }
        if (unit.getObjectType() == GameObjectType.MONSTER && npc.getBelongAltar() <= 0) {
            return NPC.NpcAiKind.WILD;
        }
        UnitConfigManager.UnitConfig cfg = ((NPC) unit).getNpcTypeConfig();
        if (cfg != null) {
            if (cfg.npcCate == 3) {
                return NPC.NpcAiKind.BUILDING;
            }
            if (cfg.npcCate == 2) {
                return NPC.NpcAiKind.SOLDIER;
            }
            if (cfg.npcCate == 1) {
                return npc.getBelongAltar() > 0 ? NPC.NpcAiKind.SOLDIER : NPC.NpcAiKind.WILD;
            }
        }
        if (npc.getBelongAltar() > 0) {
            return NPC.NpcAiKind.SOLDIER;
        }
        if (unit.getObjectType() == GameObjectType.MONSTER) {
            return NPC.NpcAiKind.WILD;
        }
        return NPC.NpcAiKind.DEFAULT;
    }

    /**
     * 判定单位是否按 Soldier 语义处理（对齐 C++ `IfSolider()`）。
     *
     * @param unit 目标单位
     * @return 是否为 Soldier
     */
    public static boolean isSoldier(GameUnit unit) {
        if (!(unit instanceof NPC)) {
            return false;
        }
        return resolveAiKind(unit) == NPC.NpcAiKind.SOLDIER;
    }
}
