package com.gzc.just.play.last.war.sceneserver.battle.finish;

import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.NpcAccess;
import com.gzc.just.play.last.war.sceneserver.config.BattleFinishProtectConfig;
import com.gzc.just.play.last.war.sceneserver.config.MapBaseConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;

/**
 * 战斗结束规则的判定层（对齐 C++ CSSBattle::CheckBattleFinish 与 CheckPlayTimeout）。
 *
 * <p>C++ 里普通战场的结束条件只有三类（全库 Finish 共 7 处）：
 * <ol>
 *   <li>推掉基地：CheckBattleFinish（SSBattle_Func.cpp:314-330）—— 建筑 && 子类型
 *       eNPCChild_BUILD_Base(11) && CheckObjIdIsBaseBuild 命中且 pathId>0，胜者 = 摧毁者阵营</li>
 *   <li>全员离线超过保护窗：CheckPlayTimeout（SSBattle.cpp:442-491）—— 胜者固定为 0</li>
 *   <li>GM / 客户端主动结束（SSBattleMgr_CSGMMsg.cpp:108、SSBattleMgr_GCMsg.cpp:285-295）</li>
 * </ol>
 * 既没有全灭即结束，也没有任何打满 X 秒结束。
 *
 * <p>本类只做判定，不执行结束动作（广播 / 上报 / 收尾由 BattleService 负责）。
 */
@BattleScope
public class BattleFinishRulesService implements InBattleService {

    /** 阵营编码查询 dao，由编译期图注入。 */
    private final ProcessGameObjectCampQueryDao processGameObjectCampQueryDao;

    private final BattleUserInfoService battleUserInfoService;

    private final NpcAccess npcService;

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleFinishRulesService.class);

    private final MapBaseConfigManager mapBaseConfig;

    private final BattleFinishProtectConfig protectConfig;

    /**
     * 全员离线保护的到期时刻（对齐 C++ m_BattleFinishProtectTime）。
     *
     * <p>per-battle 实例：由 BattleSessionRuntimeFactory 每场 new 并注入 BattleSession，
     * 状态只被本战斗的 owner 线程读写，因此是普通字段，而不是按 battleId 索引的并发容器。
     */
    private long allOfflineDeadlineMillis;

    /** 上次做全员离线检查的时刻（对齐 C++ m_tLastCheckPlayTimeout）；0 表示尚未检查过。 */
    private long lastOfflineCheckMillis;

    @Inject

    public BattleFinishRulesService(MapBaseConfigManager mapBaseConfig,
        BattleFinishProtectConfig protectConfig, BattleUserInfoService battleUserInfoService, NpcAccess npcService,
            ProcessGameObjectCampQueryDao processGameObjectCampQueryDao) {
        this.processGameObjectCampQueryDao = processGameObjectCampQueryDao;
        this.battleUserInfoService = battleUserInfoService;
        this.npcService = npcService;
        this.mapBaseConfig = mapBaseConfig;
        this.protectConfig = protectConfig;
    }

    /**
     * 推基地判定（对齐 C++ CheckBattleFinish）。
     *
     * @param session 战斗会话
     * @param deadNpc 死亡的建筑 NPC
     * @param killer  击杀者（C++ pcReasonGO）
     * @return 胜方阵营（>0 表示应结束战斗）；0 表示不满足结束条件
     */
    public int checkBaseDestroyed(BattleIdentityAccess session, NPC deadNpc, GameUnit killer) {
        if (session == null || deadNpc == null) {
            return 0;
        }
        if (!npcService.isBaseBuilding(deadNpc)) {
            return 0;
        }

        Integer mapId = session.getMapId();
        long objIdx = deadNpc.getObjectId();
        int pathId = mapBaseConfig.findBasePathId(mapId != null ? mapId : 0, objIdx);
        if (pathId <= 0) {
            LOGGER.warn("[BATTLE_FINISH] base building dead but not registered in SS_MapBaseConfig: "
                + "battleId={}, mapId={}, objIdx={}, objGuid={}", session.getBattleId(), mapId, objIdx,
                deadNpc.getObjectId());
            return 0;
        }
        if (killer == null) {
            LOGGER.warn("[BATTLE_FINISH] base building destroyed without killer: battleId={}, objIdx={}",
                session.getBattleId(), objIdx);
            return 0;
        }

        GameObjectCamp camp = killer.getCamp();
        int winnerCamp = camp != null ? processGameObjectCampQueryDao.getCode(camp) : 0;
        LOGGER.info("[BATTLE_FINISH] base destroyed: battleId={}, objIdx={}, pathId={}, winnerCamp={}",
            session.getBattleId(), objIdx, pathId, winnerCamp);
        return winnerCamp;
    }

    /**
     * 是否全员离线（对齐 C++ CheckPlayTimeout 里对 m_asBattleUserInfo 的遍历）。
     *
     * <p>只要有一个非旁观者在线就不算全员离线；C++ 里空座位（piUser == NULL）不算在线，
     * Java 侧 BattleUserInfo 即已入场的玩家，等价处理。
     */
    public boolean isAllUsersOffline(BattleInfo battle) {
        if (battle == null || battle.getPlayerInfos() == null || battle.getPlayerInfos().isEmpty()) {
            return true;
        }
        for (BattleUserInfo user : battle.getPlayerInfos().values()) {
            if (user == null || Boolean.TRUE.equals(battleUserInfoService.getIsObserver(user))) {
                continue;
            }
            if (!Boolean.TRUE.equals(battleUserInfoService.getOffline(user))) {
                return false;
            }
        }
        return true;
    }

    /**
     * 全员离线保护到期判定（对齐 C++ CheckPlayTimeout，SSBattle.cpp:442-491）。
     *
     * <p>照抄两处原件语义：
     * <ul>
     *   <li>10s 节流：心跳 1s 一次，但全员离线检查每 MaxBattleTimeout 才做一次</li>
     *   <li>有人回来则把 deadline 清零；首次全员离线才置位 now + protect</li>
     * </ul>
     *
     * @return true 表示应结束战斗（胜方为 0）
     */
    public boolean checkAllOfflineTimeout(BattleInfo battle, long now) {
        if (battle == null) {
            return false;
        }

        if (lastOfflineCheckMillis == 0L) {
            lastOfflineCheckMillis = now;
            return false;
        }
        if (now - lastOfflineCheckMillis < protectConfig.getOfflineCheckIntervalMillis()) {
            return false;
        }
        lastOfflineCheckMillis = now;

        boolean allOffline = isAllUsersOffline(battle);
        if (!allOffline) {
            allOfflineDeadlineMillis = 0L;
            return false;
        }

        if (allOfflineDeadlineMillis == 0L) {
            allOfflineDeadlineMillis = now + protectConfig.getFinishProtectMillis();
        }
        boolean expired = now > allOfflineDeadlineMillis;
        if (expired) {
            LOGGER.info("[BATTLE_FINISH] all users offline beyond protect window: battleId={}, protectMs={}",
                battle.getBattleId(), protectConfig.getFinishProtectMillis());
        }
        return expired;
    }

    /** 战斗收尾后重置本场状态（对齐 C++ 里 CSSBattle 析构即释放）。 */
    public void reset() {
        allOfflineDeadlineMillis = 0L;
        lastOfflineCheckMillis = 0L;
    }
}
