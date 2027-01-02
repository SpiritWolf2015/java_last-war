package com.gzc.just.play.last.war.sceneserver.process;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.world.NpcAccess;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NpcAiKind;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;

/**
 * NPC AI 类型判定规则服务：无状态，按单位对象类型、祭坛归属与 NPC 配置判定 AI 类型。
 *
 * <p>承接自 BattleUnitBehaviorService.resolveAiKind 与 NPC.isSoldier，逻辑逐句迁移；
 * 判定均为静态纯函数，调用方无需持有本场 service 实例。
 */
@BattleScope
public final class NpcAiKindService implements ProcessService {

    /** GameUnit 运行态查询 dao，由编译期图注入。 */
    private final ProcessGameUnitQueryDao processGameUnitQueryDao;

    @Inject
    public NpcAiKindService(NpcAccess npcService,
        ProcessNpcQueryDao processNpcQueryDao, ProcessGameUnitQueryDao processGameUnitQueryDao) {
        this.processGameUnitQueryDao = processGameUnitQueryDao;
        this.npcService = npcService;
        this.processNpcQueryDao = processNpcQueryDao;
    }

    private final ProcessNpcQueryDao processNpcQueryDao;

    private final NpcAccess npcService;

    /**
     * 判定 NPC 的 AI 类型（对齐 C++ `CSSAI_Soldier` / `CSSAI_Wild` 的分派）。
     *
     * @param unit 目标 NPC
     * @return AI 类型
     */
    public NpcAiKind resolveAiKind(GameUnit unit) {
        NPC npc = (NPC) unit;
        if (processGameUnitQueryDao.queryObjectType(unit) == GameObjectType.BUILDING) {
            return NpcAiKind.BUILDING;
        }
        if (processGameUnitQueryDao.queryObjectType(unit) == GameObjectType.SOLDIER) {
            return NpcAiKind.SOLDIER;
        }
        if (processGameUnitQueryDao.queryObjectType(unit) == GameObjectType.MONSTER
            && processNpcQueryDao.queryBelongAltar(npc) <= 0) {
            return NpcAiKind.WILD;
        }
        UnitConfig cfg = npcService.getNpcTypeConfig((NPC) unit);
        if (cfg != null) {
            if (cfg.npcCate == 3) {
                return NpcAiKind.BUILDING;
            }
            if (cfg.npcCate == 2) {
                return NpcAiKind.SOLDIER;
            }
            if (cfg.npcCate == 1) {
                return processNpcQueryDao.queryBelongAltar(npc) > 0 ? NpcAiKind.SOLDIER : NpcAiKind.WILD;
            }
        }
        if (processNpcQueryDao.queryBelongAltar(npc) > 0) {
            return NpcAiKind.SOLDIER;
        }
        if (processGameUnitQueryDao.queryObjectType(unit) == GameObjectType.MONSTER) {
            return NpcAiKind.WILD;
        }
        return NpcAiKind.DEFAULT;
    }

    /**
     * 判定单位是否按 Soldier 语义处理（对齐 C++ `IfSolider()`）。
     *
     * @param unit 目标单位
     * @return 是否为 Soldier
     */
    public boolean isSoldier(GameUnit unit) {
        if (!(unit instanceof NPC)) {
            return false;
        }
        return resolveAiKind(unit) == NpcAiKind.SOLDIER;
    }
}
