package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.config.UnitCfgConsts;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * NPC 贫血化迁出的就近业务工具：承载野怪出生点、占位路径、祭坛持有态与建筑判定逻辑。
 *
 * <p>D4 子批把 {@link NPC} 上的派生/带逻辑实例方法迁到本工具类，方法以首参显式接收
 * NPC 实例，通过 Lombok 生成的裸访问器读写字段，逻辑与迁出前逐字一致。
 * {@link NPC} 仅保留字段、构造器与 Lombok 注解。
 */
@BattleScope
public class NpcService implements InBattleService {
    @Inject
    public NpcService() {
    }

    /** 取野怪出生点（防御性拷贝）。 */
    public static Position getWmBornPos(NPC npc) {
        Position p = npc.getWmBornPos();
        return p == null ? new Position(0, 0, 0) : new Position(p.getX(), p.getY(), p.getZ());
    }

    /** 写野怪出生点（防御性拷贝，null 归零）。 */
    public static void setWmBornPos(NPC npc, Position wmBornPos) {
        if (wmBornPos == null) {
            npc.setWmBornPos(new Position(0, 0, 0));
            return;
        }
        npc.setWmBornPos(new Position(wmBornPos.getX(), wmBornPos.getY(), wmBornPos.getZ()));
    }

    /** 取占位巡逻路径（防御性拷贝，不可变）。 */
    public static List<Position> getOccupyPath(NPC npc) {
        List<Position> path = npc.getOccupyPath();
        if (path == null || path.isEmpty()) {
            return Collections.emptyList();
        }
        List<Position> copy = new ArrayList<>(path.size());
        for (Position p : path) {
            if (p == null) {
                continue;
            }
            copy.add(new Position(p.getX(), p.getY(), p.getZ()));
        }
        return Collections.unmodifiableList(copy);
    }

    /** 写占位巡逻路径（防御性拷贝，null/空归零）。 */
    public static void setOccupyPath(NPC npc, List<Position> path) {
        if (path == null || path.isEmpty()) {
            npc.setOccupyPath(Collections.emptyList());
            return;
        }
        List<Position> copy = new ArrayList<>(path.size());
        for (Position p : path) {
            if (p == null) {
                continue;
            }
            copy.add(new Position(p.getX(), p.getY(), p.getZ()));
        }
        npc.setOccupyPath(copy.isEmpty() ? Collections.emptyList() : Collections.unmodifiableList(copy));
    }

    /** 记录祭坛建筑头顶 icon 状态。 */
    public static void setHoldNpcState(NPC npc, boolean enabled, int objectType, long ownerGuid) {
        if (!enabled || objectType <= 0 || ownerGuid <= 0) {
            npc.setHoldNpcHeadIconState(false);
            npc.setHoldNpcObjectType(0);
            npc.setHoldNpcOwnerGuid(0L);
            return;
        }
        npc.setHoldNpcHeadIconState(true);
        npc.setHoldNpcObjectType(objectType);
        npc.setHoldNpcOwnerGuid(ownerGuid);
    }

    /** 是否持有有效的祭坛 icon 状态。 */
    public static boolean hasHoldNpcState(NPC npc) {
        return npc.isHoldNpcHeadIconState()
            && npc.getHoldNpcObjectType() > 0
            && npc.getHoldNpcOwnerGuid() > 0;
    }

    /** 读取 NPC 类型配置（只读查询，供建筑判定与 behavior service 使用）。 */
    public static UnitConfig getNpcTypeConfig(NPC npc) {
        BattleConfigLookup session = npc.getBattleSession();
        if (session == null || session.getUnitConfig() == null) {
            return null;
        }
        return session.getUnitConfig().getNpcConfigByTypeId(npc.getNpcTypeId());
    }

    /** 是否允许补发祭坛建筑头顶 icon。 */
    public static boolean isAltarBuildingForIcon(NPC npc) {
        if (npc.getObjectType() != GameObjectType.BUILDING) {
            return false;
        }
        UnitConfig cfg = getNpcTypeConfig(npc);
        return cfg != null
            && cfg.npcCate == UnitCfgConsts.NPC_CATE_BUILDING
            && cfg.npcCateChild == UnitCfgConsts.NPC_CATE_CHILD_ALTAR;
    }

    /** 本 NPC 是不是基地建筑（推基地结束战斗判定的第一环）。 */
    public static boolean isBaseBuilding(NPC npc) {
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
    public static boolean isNotNeedSynSight(NPC npc) {
        UnitConfig cfg = getNpcTypeConfig(npc);
        return cfg != null
            && cfg.npcCate == UnitCfgConsts.NPC_CATE_BUILDING
            && cfg.npcCateChild != UnitCfgConsts.NPC_CATE_CHILD_SUMMON
            && cfg.npcCateChild != UnitCfgConsts.NPC_CATE_CHILD_SUMMON_END;
    }

    /** 调试展示串，格式与原 {@code NPC.toString()} 保持一致。 */
    public static String toDebugString(NPC npc) {
        return String.format("NPC{id=%d, npcId=%d, npcName=%s, camp=%s, hp=%d/%d, hasAI=%b, alive=%b}",
            npc.getObjectId(), npc.getNpcTypeId(), npc.getNpcName(), npc.getCamp(),
            npc.getCurrentHealth(), npc.getMaxHealth(), npc.isHasAI(), !npc.isDead());
    }
}
