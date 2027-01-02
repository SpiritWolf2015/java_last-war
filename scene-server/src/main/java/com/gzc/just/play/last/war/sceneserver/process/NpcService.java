package com.gzc.just.play.last.war.sceneserver.process;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.NpcAccess;
import com.gzc.just.play.last.war.sceneserver.config.UnitCfgConsts;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;

/**
 * NPC 贫血化迁出的就近业务工具：承载野怪出生点、占位路径、祭坛持有态与建筑判定逻辑。
 *
 * <p>D4 子批把 {@link NPC} 上的派生/带逻辑实例方法迁到本工具类，方法以首参显式接收
 * NPC 实例，通过 Lombok 生成的裸访问器读写字段，逻辑与迁出前逐字一致。
 * {@link NPC} 仅保留字段、构造器与 Lombok 注解。
 */
@BattleScope
public final class NpcService implements ProcessService, NpcAccess {

    /** 战斗内值对象构造能力，由编译期图注入。 */
    private final BattleValueFactoryAccess battleValueFactoryAccess;

    /** 纯函数服务 / dao，由编译期图注入。 */
    private final ProcessPositionQueryDao processPositionQueryDao;

    /** NPC pojo 的 dao 具名查询入口，由编译期图注入。 */
    private final ProcessNpcQueryDao processNpcQueryDao;

    /** 战斗内 pojo 只读查询窄接口，由编译期图注入。 */
    private final BattlePojoAccess battlePojoAccess;

    @Inject
    public NpcService(BattlePojoAccess battlePojoAccess, ProcessNpcQueryDao processNpcQueryDao,
        ProcessPositionQueryDao processPositionQueryDao, BattleValueFactoryAccess battleValueFactoryAccess) {
        this.battleValueFactoryAccess = battleValueFactoryAccess;

        this.processPositionQueryDao = processPositionQueryDao;
        this.processNpcQueryDao = processNpcQueryDao;
        this.battlePojoAccess = battlePojoAccess;
    }

    /** 取野怪出生点（防御性拷贝）。 */
    public Position getWmBornPos(NPC npc) {
        Position p = battlePojoAccess.getWmBornPos(npc);
        return p == null ? battleValueFactoryAccess.position(0, 0, 0)
            : battleValueFactoryAccess.position(p.getX(), p.getY(), p.getZ());
    }

    /** 写野怪出生点（防御性拷贝，null 归零）。 */
    public void setWmBornPos(NPC npc, Position wmBornPos) {
        if (wmBornPos == null) {
            processNpcQueryDao.updateWmBornPos(npc, battleValueFactoryAccess.position(0, 0, 0));
            return;
        }
        processNpcQueryDao.updateWmBornPos(npc,
            battleValueFactoryAccess.position(processPositionQueryDao.queryX(wmBornPos),
                processPositionQueryDao.queryY(wmBornPos), processPositionQueryDao.queryZ(wmBornPos)));
    }

    /** 取占位巡逻路径（防御性拷贝，不可变）。 */
    public List<Position> getOccupyPath(NPC npc) {
        List<Position> path = processNpcQueryDao.queryOccupyPath(npc);
        if (path == null || path.isEmpty()) {
            return Collections.emptyList();
        }
        List<Position> copy = new ArrayList<>(path.size());
        for (Position p : path) {
            if (p == null) {
                continue;
            }
            copy.add(
                battleValueFactoryAccess.position(processPositionQueryDao.queryX(p), processPositionQueryDao.queryY(p),
                    processPositionQueryDao.queryZ(p)));
        }
        return Collections.unmodifiableList(copy);
    }

    /** 写占位巡逻路径（防御性拷贝，null/空归零）。 */
    public void setOccupyPath(NPC npc, List<Position> path) {
        if (path == null || path.isEmpty()) {
            processNpcQueryDao.updateOccupyPath(npc, Collections.emptyList());
            return;
        }
        List<Position> copy = new ArrayList<>(path.size());
        for (Position p : path) {
            if (p == null) {
                continue;
            }
            copy.add(
                battleValueFactoryAccess.position(processPositionQueryDao.queryX(p), processPositionQueryDao.queryY(p),
                    processPositionQueryDao.queryZ(p)));
        }
        processNpcQueryDao.updateOccupyPath(npc,
            copy.isEmpty() ? Collections.emptyList() : Collections.unmodifiableList(copy));
    }

    /** 记录祭坛建筑头顶 icon 状态。 */
    public void setHoldNpcState(NPC npc, boolean enabled, int objectType, long ownerGuid) {
        if (!enabled || objectType <= 0 || ownerGuid <= 0) {
            processNpcQueryDao.updateHoldNpcHeadIconState(npc, false);
            processNpcQueryDao.updateHoldNpcObjectType(npc, 0);
            processNpcQueryDao.updateHoldNpcOwnerGuid(npc, 0L);
            return;
        }
        processNpcQueryDao.updateHoldNpcHeadIconState(npc, true);
        processNpcQueryDao.updateHoldNpcObjectType(npc, objectType);
        processNpcQueryDao.updateHoldNpcOwnerGuid(npc, ownerGuid);
    }

    /** 是否持有有效的祭坛 icon 状态。 */
    public boolean hasHoldNpcState(NPC npc) {
        return processNpcQueryDao.queryHoldNpcHeadIconState(npc)
            && processNpcQueryDao.queryHoldNpcObjectType(npc) > 0
            && processNpcQueryDao.queryHoldNpcOwnerGuid(npc) > 0;
    }

    /** 读取 NPC 类型配置（只读查询，供建筑判定与 behavior service 使用）。 */
    public UnitConfig getNpcTypeConfig(NPC npc) {
        BattleConfigLookup session = processNpcQueryDao.queryBattleSession(npc);
        if (session == null || session.getUnitConfig() == null) {
            return null;
        }
        return session.getUnitConfig().getNpcConfigByTypeId(processNpcQueryDao.queryNpcTypeId(npc));
    }

    /** 是否允许补发祭坛建筑头顶 icon。 */
    public boolean isAltarBuildingForIcon(NPC npc) {
        if (processNpcQueryDao.queryObjectType(npc) != GameObjectType.BUILDING) {
            return false;
        }
        UnitConfig cfg = getNpcTypeConfig(npc);
        return cfg != null
            && cfg.npcCate == UnitCfgConsts.NPC_CATE_BUILDING
            && cfg.npcCateChild == UnitCfgConsts.NPC_CATE_CHILD_ALTAR;
    }

    /** 本 NPC 是不是基地建筑（推基地结束战斗判定的第一环）。 */
    public boolean isBaseBuilding(NPC npc) {
        UnitConfig cfg = getNpcTypeConfig(npc);
        return cfg != null
            && cfg.npcCate == UnitCfgConsts.NPC_CATE_BUILDING
            && cfg.npcCateChild == UnitCfgConsts.NPC_CATE_CHILD_BASE;
    }

    /**
     * 是否不需要同步视野出现/消失，对齐 C++ {@code CSSNPC::IfNotNeedSynSight}
     * （{@code SSNPC.cpp:505-509}）：建筑类 NPC 且非召唤物/召唤结束时跳过
     * {@code SendAppearMsg} 与 {@code OnDisappearInSight}。
     *
     * <p>客户端建筑由地图场景预置（{@code MapObjCfg.xml} 的 {@code ReplaceID}），
     * 服务端只按 objguid 同步 HPMP / State / AltarIcon，不下发 GOAppear。
     *
     * @param npc 待判定的 NPC
     * @return 需要抑制视野出现/消失同步时返回 true
     */
    public boolean isNotNeedSynSight(NPC npc) {
        UnitConfig cfg = getNpcTypeConfig(npc);
        return cfg != null
            && cfg.npcCate == UnitCfgConsts.NPC_CATE_BUILDING
            && cfg.npcCateChild != UnitCfgConsts.NPC_CATE_CHILD_SUMMON
            && cfg.npcCateChild != UnitCfgConsts.NPC_CATE_CHILD_SUMMON_END;
    }

    /** 调试展示串，格式与原 {@code NPC.toString()} 保持一致。 */
    public String toDebugString(NPC npc) {
        return String.format("NPC{id=%d, npcId=%d, npcName=%s, camp=%s, hp=%d/%d, hasAI=%b, alive=%b}",
            processNpcQueryDao.queryObjectId(npc), processNpcQueryDao.queryNpcTypeId(npc),
            processNpcQueryDao.queryNpcName(npc), processNpcQueryDao.queryCamp(npc),
            processNpcQueryDao.queryCurrentHealth(npc), processNpcQueryDao.queryMaxHealth(npc),
            processNpcQueryDao.queryHasAI(npc),
            !processNpcQueryDao.queryDead(npc));
    }
}
