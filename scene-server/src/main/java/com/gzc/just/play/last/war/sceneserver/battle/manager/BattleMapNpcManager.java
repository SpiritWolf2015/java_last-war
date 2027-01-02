package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSpawnSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSystemConsts;
import com.gzc.just.play.last.war.sceneserver.battle.system.CommonWildMonsterSpawnPoint;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectCampService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleLifecycleAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleWorldLifecycleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.NpcAccess;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcCfg;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapObjConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapStaticNpcCfg;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMapFactory;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapLookup;

/**
 * 地图与 NPC 管理器：覆盖 C++ `CSSBattle` 5.9 节中未实现的 5 个函数。
 *
 * <p>已覆盖（由 `BattleSpawnSystem` 实现）：
 * <ul>
 *   <li>`OnBornNPCFunc()` → `BattleSpawnSystem.processGuideBornSoldier()`</li>
 *   <li>`DoAltarBornMonster()` → `BattleSpawnSystem.processAltarBornSoldier()`</li>
 *   <li>`CheckWildMonsterBorn()` → `BattleSpawnSystem.processCommonWildMonsterBorn()`</li>
 *   <li>`DoWildMonsterBorn()` → `BattleSpawnSystem.startCommonWildMonsterBorn()`</li>
 *   <li>`StartBornWildMonster()` → `BattleSpawnSystem.spawnWildMonsterNpc()`</li>
 *   <li>`DoWildMonsterDead()` → `BattleSpawnSystem.onWildMonsterDead()`</li>
 * </ul>
 *
 * <p>本类覆盖：
 * <ul>
 *   <li>`LoadMapData()` → {@link #loadMapData(int)}</li>
 *   <li>`LoadMapConfigNpc()` → {@link #loadMapConfigNpc()}</li>
 *   <li>`DoNPCBuildDead()` → {@link #doNpcBuildDead(NPC, GameUnit)}</li>
 *   <li>`SetWildNPCGroupCurEnemy()` → {@link #setWildNpcGroupCurEnemy(GameUnit, GameUnit)}</li>
 *   <li>`InitBattleParamCfg()` → {@link #initBattleParamCfg()}</li>
 * </ul>
 */
@BattleScope
public class BattleMapNpcManager implements InBattleService {

    /** 战斗内值对象构造能力，由编译期图注入。 */
    private final BattleValueFactoryAccess battleValueFactoryAccess;

    private final GameUnitWriteDao gameUnitWriteDao;

    private final GameObjectService gameObjectService;

    private final NpcAccess npcService;

    private final GameObjectCampService gameObjectCampService;

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleMapNpcManager.class);

    private final BattleIdentityAccess identity;

    private final BattleUnitSpaceLookup space;

    private final BattleEffectChainAccess effectChain;

    private final BattleConfigLookup config;

    private final BattleNotifyGateway notifyGateway;

    private final BattleLifecycleAccess lifecycle;

    private final BattleWorldLifecycleService worldLifecycleService;

    private final BattleSpawnSystem spawnSystem;

    /** 进程级导航网格管理器（8.2d-3 起由构造器注入，SHALL NOT 反查 Spring 容器）。 */
    private final NavMapLookup navMapManager;

    /** 默认导航网格工厂，由编译期图注入。 */
    private final GridNavMapFactory gridNavMapFactory;

    /** 地图 ID */
    private int mapId;

    /** 导航网格（对齐 C++ `CSSMoveMgr`） */
    private GridNavMap navMap;

    /** 静态 NPC 配置（对齐 C++ `SMapObjCfg`） */
    private final Map<Integer, StaticNpcCfg> staticNpcCfgMap = new HashMap<>();

    /**
     * 基地建筑集合（对齐 C++ `m_BuildingBaseSet`，`SSBattle.h:237`）：objguid -> 阵营 code。
     *
     * <p>C++ 在 `AddNPC` 时按 `eNPCChild_BUILD_Base` 登记（`SSBattle.cpp:1460-1463`），
     * 只在 `PostMsgToGC_BattleResult` 里遍历找败方基地 objGUID（`SSBattle_MsgPoster.cpp:81-95`），
     * 全程没有 erase——基地被打掉后指针仍留在集合里。Java 同样只登记不移除。
     */
    private final Map<Long, Integer> baseBuildingCampByGuid = new HashMap<>();

    @Inject

    public BattleMapNpcManager(BattleIdentityAccess identity,
        BattleUnitSpaceLookup space,
        BattleEffectChainAccess effectChain,
        BattleConfigLookup config,
        BattleNotifyGateway notifyGateway,
        BattleLifecycleAccess lifecycle,
        BattleWorldLifecycleService worldLifecycleService,
                BattleSpawnSystem spawnSystem, NavMapLookup navMapManager, GameUnitWriteDao gameUnitWriteDao,
            GameObjectService gameObjectService, NpcAccess npcService,
            GameObjectCampService gameObjectCampService, GridNavMapFactory gridNavMapFactory,
                BattleValueFactoryAccess battleValueFactoryAccess) {
        this.battleValueFactoryAccess = battleValueFactoryAccess;

        this.gridNavMapFactory = gridNavMapFactory;
        this.gameUnitWriteDao = gameUnitWriteDao;
        this.gameObjectService = gameObjectService;
        this.npcService = npcService;
        this.gameObjectCampService = gameObjectCampService;
        this.identity = identity;
        this.space = space;
        this.effectChain = effectChain;
        this.config = config;
        this.notifyGateway = notifyGateway;
        this.lifecycle = lifecycle;
        this.worldLifecycleService = worldLifecycleService;
        this.spawnSystem = spawnSystem;
        this.navMapManager = navMapManager;
    }

    // ------------------------------------------------------------------------
    // 2. 地图加载（对齐 C++ `LoadMapData()`）
    // ------------------------------------------------------------------------

    /**
     * 加载地图数据（对齐 C++ `CSSBattle::LoadMapData()`）。
     *
     * <p>C++ 流程：
     * <ol>
     *   <li>根据 `un32MapID` 获取 `SMapCfg` 地图配置</li>
     *   <li>获取 `MapStaticData` 地图静态数据</li>
     *   <li>将静态阻挡、三角阻挡加入 `m_pMoveMgr`</li>
     * </ol>
     *
     * <p>Java 实现：
     * <ol>
     *   <li>通过构造器注入的 `NavMapManager`（进程级单例）加载 C++ `.map` 二进制文件，构造带静态阻挡和三角阻挡的 `GridNavMap`</li>
     *   <li>将 `GridNavMap` 设置到 `BattleSession`，供寻路和碰撞使用</li>
     * </ol>
     *
     * @param mapId 地图 ID
     * @return 是否加载成功
     */
    public boolean loadMapData(int mapId) {
        if (mapId <= 0) {
            LOGGER.error("loadMapData failed: invalid mapId={}", mapId);
            return false;
        }

        this.mapId = mapId;

        // 2.2 通过构造器注入的进程级 NavMapManager 加载地图（SHALL NOT 反查 Spring 容器）
        if (navMapManager == null) {
            LOGGER.warn("NavMapManager not available, using default battle map for mapId={}", mapId);
            this.navMap = gridNavMapFactory.createDefaultBattleMap();
        } else {
            this.navMap = navMapManager.getNavMap(mapId);
        }

        // 2.3 将导航网格设置到 BattleSession（供寻路、碰撞等系统使用）
        space.setNavMap(navMap);

        // 2.4 地图配置 `SMapCfg` 元信息（mapSize 等）已通过 GridNavMap.getWidth()/getHeight() 间接覆盖
        // 2.5 静态 NPC 配置 `SMapObjCfg` 由 `MapObjConfigManager` 独立管理，通过 `loadMapConfigNpc()` 消费

        LOGGER.info("loadMapData success: mapId={}, navMap={}", mapId,
            navMap != null ? navMap.getWidth() + "x" + navMap.getHeight() : "null");
        return true;
    }

    /**
     * 确保内部地图数据已加载（用于 `BattleSessionRuntimeFactory.configureSession()` 流程）。
     *
     * <p>与 {@link #loadMapData(int)} 不同，本方法不负责加载 navMap——navMap 已由
     * `BattleSessionRuntimeFactory` 通过 `NavMapManager` 加载并设置到 `BattleSession`。
     * 本方法仅确保 `BattleMapNpcManager` 内部状态（mapId、navMap 引用）与 session 一致。
     *
     * <p>当 `navMap` 参数为 null 或 `mapId <= 0` 时不做任何操作。
     *
     * @param mapId  地图 ID
     * @param navMap 已加载的地图导航网格（可能为 null）
     */
    public void ensureNavMapLoaded(int mapId, GridNavMap navMap) {
        if (mapId <= 0 || navMap == null) {
            return;
        }
        this.mapId = mapId;
        this.navMap = navMap;
    }

    // ------------------------------------------------------------------------
    // 3. 静态 NPC 加载（对齐 C++ `LoadMapConfigNpc()`）
    // ------------------------------------------------------------------------

    /**
     * 加载地图静态 NPC（对齐 C++ `CSSBattle::LoadMapConfigNpc()`）。
     *
     * <p>C++ 流程：
     * <ol>
     *   <li>根据 `SMapObjCfg` 地图对象配置，遍历所有静态 NPC（基地、炮塔、祭坛等）</li>
     *   <li>调用 `AddNPC()` 创建 NPC 对象并注册到战斗世界</li>
     * </ol>
     *
     * <p>Java 实现：
     * <ol>
     *   <li>通过 `MapObjConfigManager#getConfigs(mapId)` 读取静态 NPC 配置</li>
     *   <li>为每个配置创建 NPC 实例，设置位置和方向</li>
     *   <li>通过 `space.registerUnit(npc)` 注册到战斗世界</li>
     * </ol>
     *
     * <p>注意：静态 NPC 的 objguid 取配置的 `objIdx`（对齐 C++ `AddNPC`：`un32ObjIdx >= 1` 时
     * 直接把 objIdx 当 objGUID，`SSBattle.cpp:1428-1432`），并额外带上 battleId 高位
     * （见 {@link BattleRuntimeContext#nextStaticNpcObjGuid(int)}）。
     * 因此 objguid 才能命中 `SS_MapBaseConfig.xml` 的 `<BaseID>`。
     *
     * <p>注：`SS_MapObjConfig.xml` 已有真实数据（379 行），基地为 objTypeId 21006 / 21007
     * （C++ `NPCCfg.xml`：Base_A / Base_B，子类型 11）。
     *
     * @return 创建的 NPC 数量
     */
    public int loadMapConfigNpc() {
        int effectiveMapId = getEffectiveMapId();
        if (effectiveMapId <= 0) {
            LOGGER.error("loadMapConfigNpc failed: mapId not set");
            return 0;
        }

        // 3.2 读取地图对象配置（对齐 C++ `SMapObjCfg`）
        MapObjConfigManager mgr = config.getMapObjConfig();
        List<MapStaticNpcCfg> cfgs = mgr.getConfigs(effectiveMapId);
        if (cfgs.isEmpty()) {
            LOGGER.info("loadMapConfigNpc: no static NPC configs for mapId={} (SS_MapObjConfig.xml empty)",
                effectiveMapId);
            return 0;
        }

        // 3.3 遍历静态 NPC 并创建（对齐 C++ `AddNPC()`）
        int created = 0;
        for (MapStaticNpcCfg cfg : cfgs) {
            // 对齐 C++ AddNPC：静态建筑的 objGUID 就是配置的 un32ObjIdx
            long objGuid = space.nextStaticNpcObjGuid(cfg.objIdx());
            if (objGuid <= 0) {
                LOGGER.warn("loadMapConfigNpc: failed to generate objGuid for static NPC, objIdx={}", cfg.objIdx());
                continue;
            }

            NPC npc = createStaticNpc(objGuid, cfg);
            if (npc == null) {
                continue;
            }

            // 设置位置和方向
            Position spawnPos = cfg.bornPos() != null ? cfg.bornPos() : battleValueFactoryAccess.position(0, 0, 0);
            Position fixed = space.resetPos(spawnPos, objGuid, true, true, 8);
            gameObjectService.setPosition(npc, fixed != null ? fixed : spawnPos);
            gameObjectService.setDirection(npc,
                cfg.bornDir() != null ? cfg.bornDir() : battleValueFactoryAccess.vector3(1, 0, 0));

            // 注册到战斗世界（对齐 C++ `AddNPC`）
            if (!space.registerUnit(npc)) {
                LOGGER.error(
                    "[MAP_NPC] register static npc failed (duplicate objGuid): mapId={}, objIdx={}, objGuid={}",
                    effectiveMapId, cfg.objIdx(), objGuid);
                continue;
            }

            // 对齐 C++ AddNPC 末尾：基地进 m_BuildingBaseSet（依赖 npcCateChild，须在注册后判定）
            staticNpcCfgMap.put(cfg.objIdx(), new StaticNpcCfg(cfg.objTypeId(), cfg.objIdx(),
                cfg.bornPos(), cfg.bornDir(), cfg.campId()));
            if (npcService.isBaseBuilding(npc)) {
                int campCode = npc.getCamp() != null ? npc.getCamp().getCode() : 0;
                baseBuildingCampByGuid.put(objGuid, campCode);
                LOGGER.info("[BASE] registered base building: mapId={}, objIdx={}, objGuid={}, camp={}",
                    effectiveMapId, cfg.objIdx(), objGuid, campCode);
            }
            created++;
        }

        LOGGER.info("loadMapConfigNpc success: mapId={} created={} static NPCs, baseBuildings={}",
            effectiveMapId, created, baseBuildingCampByGuid.size());
        return created;
    }

    /**
     * 基地建筑集合（对齐 C++ `m_BuildingBaseSet`）：objguid -> 阵营 code。
     */
    public Map<Long, Integer> getBaseBuildings() {
        return baseBuildingCampByGuid;
    }

    /**
     * 找败方基地的 objGUID（对齐 C++ `PostMsgToGC_BattleResult`，`SSBattle_MsgPoster.cpp:81-95`）。
     *
     * <p>C++ 的判据是 `camp % 2 != winCamp % 2`（阵营奇偶），不是直接相等比较。
     * 找不到（例如该地图没有基地配置）返回 0，调用方按 0 处理。
     *
     * @param winnerCamp 胜方阵营；0 表示无胜者（全员离线结束），此时没有"败方基地"，返回 0
     * @return 败方基地 objGUID，0 表示无
     */
    public long findLoserBaseObjGuid(int winnerCamp) {
        if (winnerCamp <= 0 || baseBuildingCampByGuid.isEmpty()) {
            return 0L;
        }
        int winParity = winnerCamp % 2;
        for (Map.Entry<Long, Integer> entry : baseBuildingCampByGuid.entrySet()) {
            Integer camp = entry.getValue();
            if (camp != null && camp % 2 != winParity) {
                return entry.getKey();
            }
        }
        return 0L;
    }

    /**
     * 创建一个静态 NPC 实例（对齐 C++ `AddNPC()`）。
     */
    private NPC createStaticNpc(long objGuid, MapStaticNpcCfg cfg) {
        if (cfg == null || cfg.objTypeId() <= 0) {
            return null;
        }
        return effectChain.getUnitFactory().createNpc(
            objGuid,
            cfg.objTypeId(),
            "static-npc-" + cfg.objIdx(),
            gameObjectCampService.fromCode(cfg.campId()),
            5000,   // 默认血量（会由 UnitConfigManager.applyTo 覆盖）
            0,
            30,
            10,
            4,
            effectChain.capabilityBundle());
    }

    // ------------------------------------------------------------------------
    // 4. 建筑死亡处理（对齐 C++ `DoNPCBuildDead()`）
    // ------------------------------------------------------------------------

    /**
     * 处理建筑类 NPC 死亡（对齐 C++ `CSSBattle::DoNPCBuildDead()`）。
     *
     * <p>C++ 逻辑（见 SSBattle_Func.cpp:38-66）：
     * <ol>
     *   <li>若 NPC 的 `belongAltar` > 0（祭坛兵死亡）：
     *     → 委托 `m_cpAltarSev->MinusAltarSolderNumWhenDead(belongAltar)` 减少出兵计数</li>
     *   <li>若 NPC 是建筑且 `eNPCChild_BUILD_Altar`（祭坛本体死亡）：
     *     <ul>
     *       <li>将祭坛从 altar info 中移除 `m_cpAltarSev->RemoveAltarInfoWhenDead(objGuid)`</li>
     *       <li>获取该祭坛对应的路径ID和祭坛索引 `GetSSAltarBelongPathCfg(mapId, objGuid, altarIdx)`</li>
     *       <li>若 pathId > 0 且 altarIdx 非空：
     *         <ul>
     *           <li>广播所有玩家 "超级兵即将出发" 提示 `BroadTipsByType(eTips_SuperNPCBorn)`</li>
     *           <li>设置超级兵出兵标记 `m_SolderSev->SetAltarBrokenAboutSuperSolder(pathId, objGuid, altarIdx)`</li>
     *         </ul>
     *       </li>
     *     </ul>
     *   </li>
     * </ol>
     *
     * <p>Java 现状：
     * <ul>
     *   <li>祭坛兵死亡 → 已委托 `BattleSpawnSystem.onAltarBornSoldierDead()` 处理</li>
     *   <li>祭坛本体死亡 → 已委托 `BattleSpawnSystem.removeAltarBornSoldierState()` 清理</li>
     *   <li>超级兵出兵逻辑 → 需要实现 `BattleSpawnSystem.setAltarBrokenAboutSuperSolder()`</li>
     *   <li>超级兵提示通知 → 需要实现 `BattleNotifyService.broadcastTips(eTips_SuperNPCBorn)`</li>
     * </ul>
     *
     * @param npc    死亡的 NPC
     * @param killer 杀手
     */
    public void doNpcBuildDead(NPC npc, GameUnit killer) {
        if (npc == null) {
            return;
        }

        // 4.2 若为祭坛兵，更新祭坛出兵数量
        // 对齐 C++: `m_cpAltarSev->MinusAltarSolderNumWhenDead(pNPC->GetBelongAltar())`
        if (npc.getBelongAltar() > 0) {
            spawnSystem.onAltarBornSoldierDead(npc);
            return;
        }

        // 4.3 若为祭坛本身，清理祭坛信息，触发超级兵提示和出兵逻辑
        // 对齐 C++: `pNPC->IfNPC_Building() && pNPC->GetNPCCfg()->eNPCCateChild == eNPCChild_BUILD_Altar`
        if (npcService.isAltarBuildingForIcon(npc)) {
            int altarId = (int) npc.getObjectId();
            spawnSystem.removeAltarBornSoldierState(altarId);

            // 4.4 获取该祭坛对应的路径ID和祭坛索引
            // 对齐 C++: `CSSCfgMgr::GetInstance().GetSSAltarBelongPathCfg(m_un32MapID, pNPC->GetObjGUID(), tAltarIdx)`
            int effectiveMapId = getEffectiveMapId();
            AltarBornNpcConfigManager altarMgr = config.getAltarBornNpcConfig();
            AltarBornNpcCfg altarCfg = altarMgr.getConfig(effectiveMapId, altarId);

            if (altarCfg != null && altarCfg.pathId() > 0) {
                int pathId = altarCfg.pathId();

                // 收集同路径下的所有祭坛索引（对齐 C++ tAltarIdx）
                List<Integer> altarIdx = new ArrayList<>();
                List<AltarBornNpcCfg> allCfgs = altarMgr.getConfigs(effectiveMapId);
                for (AltarBornNpcCfg cfg : allCfgs) {
                    if (cfg.pathId() == pathId) {
                        altarIdx.add(cfg.altarId());
                    }
                }

                // 4.5 广播 "超级兵即将出发" 提示给所有玩家
                // 对齐 C++: `this->BroadTipsByType(eTips_SuperNPCBorn)`
                notifyGateway.getNotifyService().broadcastGameTips(BattleSystemConsts.TIPS_SUPER_NPC_BORN);

                // 4.6 设置超级兵出兵标记
                // 对齐 C++: `m_SolderSev->SetAltarBrokenAboutSuperSolder(pathId, pNPC->GetObjGUID(), tAltarIdx)`
                spawnSystem.setAltarBrokenAboutSuperSolder(pathId, altarId, altarIdx);

                LOGGER.info("altar destroyed: altarId={} pathId={} altarIdx={}, super soldier broadcast + spawn marked",
                    altarId, pathId, altarIdx);
            } else {
                LOGGER.warn("altar destroyed but no config found: altarId={} mapId={}", altarId, mapId);
            }
        }
    }

    // ------------------------------------------------------------------------
    // 5. 野怪敌人设置（对齐 C++ `SetWildNPCGroupCurEnemy()`）
    // ------------------------------------------------------------------------

    /**
     * 设置野怪的当前敌人（对齐 C++ `CSSBattle::SetWildNPCGroupCurEnemy()`）。
     *
     * <p>C++ 逻辑（见 SSBattle_Scene.cpp:337-389）：
     * <ol>
     *   <li>若 masterObj 为 null → 返回 false</li>
     *   <li>若不是野怪 NPC（`!pNpc->IfWildNPC()`）→ 返回 false</li>
     *   <li>若 reasonGo 不为 null：
     *     <ul>
     *       <li>若 reasonGo 对 master 不是敌人（`!pcReasonGO->IfEnemy(pcMasterObj)`）→ 返回 false</li>
     *       <li>设置当前敌人 GUID 为 reasonGo 的 GUID</li>
     *       <li>将 reasonGo 所在的整组 Enemy 都加入 master 的仇人列表</li>
     *     </ul>
     *   </li>
     *   <li>若 reasonGo 为 null → 清除当前敌人（野怪进入巡逻/归位状态）</li>
     * </ol>
     *
     * <p>Java 实现：
     * <ul>
     *   <li>野怪判断：`npc.getObjectType() == GameObjectType.MONSTER`</li>
     *   <li>敌我判断：通过 `GameObjectCamp` 比较阵营（不同阵营即为敌人）</li>
     *   <li>敌人设置：通过 AI Controller 设置仇恨目标</li>
     * </ul>
     *
     * @param master   野怪单位
     * @param reasonGo 敌人单位（null 表示清除敌人）
     * @return 是否成功设置
     */
    public boolean setWildNpcGroupCurEnemy(GameUnit master, GameUnit reasonGo) {
        // 5.2 参数校验
        if (master == null || !(master instanceof NPC npc)) {
            return false;
        }

        // 5.3 野怪判断（对齐 C++ `!pNpc->IfWildNPC()`）
        // 使用 GameObjectType.MONSTER 判断野怪
        // （参见 BattleSpawnSystem.spawnWildMonsterNpc 中 setObjectType(GameObjectType.MONSTER)）
        if (npc.getObjectType() != GameObjectType.MONSTER) {
            return false;
        }

        // 5.4 若 reasonGo 不为 null，检查敌我关系并设置敌人
        if (reasonGo != null) {
            // 对齐 C++: `pcReasonGO->IfEnemy(pcMasterObj)`
            // Java 侧通过阵营判断：不同阵营即为敌人
            if (npc.getCamp() != null && npc.getCamp().equals(reasonGo.getCamp())) {
                LOGGER.debug("setWildNpcGroupCurEnemy: not enemy, skip. npc={} camp={}, reasonGo={} camp={}",
                    npc.getObjectId(), npc.getCamp(), reasonGo.getObjectId(), reasonGo.getCamp());
                return false;
            }

            // 5.5 设置敌人仇恨目标
            // 对齐 C++ `pNpc->SetCurEnemyGUID(pcReasonGO->GetObjGUID())`
            // Java 侧通过 `gameUnitWriteDao.setCurrentEnemyObjGuid(GameUnit)` 实现，该方法在 AI `selectTarget()` 的 WILD 策略中
            // 使用 `owner.getCurrentEnemyObjGuid()` 读取（参见 AiBehaviorService.selectWildTarget()）
            gameUnitWriteDao.setCurrentEnemyObjGuid(npc, reasonGo.getObjectId());

            // 对齐 C++: 将 reasonGo 所在 group 的所有单位加入野怪的敌人列表
            // Java 侧 AI Controller 在 tick 中通过 `selectTarget()` 从 threatTable 选择目标，
            // threatTable 由受伤时自动添加（GameUnit 第 1088-1091 行），此处只需设置 CurEnemyGUID
        } else {
            // 5.6 清除敌人（对齐 C++ 野怪归位 `SetWildNPCGroupCurEnemy(m_pcWildGU, NULL)`）
            // 对齐 C++ 行为：清除当前敌人 → AI 进入巡逻/归位状态
            // Java 侧通过清空 CurEnemyObjGuid 让 AI 失去目标，配合 AiBehaviorService 的 WILD 策略自动归位
            gameUnitWriteDao.setCurrentEnemyObjGuid(npc, 0);
        }

        LOGGER.debug("setWildNpcGroupCurEnemy: npc={} type={} enemyGuid={}",
            npc.getObjectId(), npc.getObjectType(),
            reasonGo != null ? reasonGo.getObjectId() : 0);
        return true;
    }

    // ------------------------------------------------------------------------
    // 6. 战斗参数初始化（对齐 C++ `InitBattleParamCfg()`）
    // ------------------------------------------------------------------------

    /**
     * 初始化战斗参数配置（对齐 C++ `CSSBattle::InitBattleParamCfg()`）。
     *
     * <p>C++ 逻辑：
     * <ol>
     *   <li>初始化野怪刷新延迟</li>
     *   <li>初始化出兵间隔</li>
     * </ol>
     */
    public void initBattleParamCfg() {
        if (mapId <= 0) {
            LOGGER.warn("initBattleParamCfg skipped: mapId not set");
            return;
        }

        // 6.2 初始化战斗参数配置（野怪刷新延迟、出兵间隔等）
        // 委托给 CommonWildMonsterConfigManager
        config.getCommonWildMonsterConfig().applyToSession(mapId, lifecycle);

        LOGGER.info("initBattleParamCfg success: mapId={}", mapId);
    }

    // ------------------------------------------------------------------------
    // 内部配置记录与辅助方法
    // ------------------------------------------------------------------------

    /**
     * 获取有效的 mapId：优先使用内部 `mapId`，若未设置则回退到 `session.getMapId()`。
     *
     * <p>内部 `mapId` 通过 `loadMapData()` 或 `ensureNavMapLoaded()` 设置；
     * 若两者均未调用（如测试中直接调用 `setMapId()`），则从 session 获取。
     */
    private int getEffectiveMapId() {
        if (this.mapId > 0) {
            return this.mapId;
        }
        Integer sessionMapId = identity.getMapId();
        return sessionMapId != null ? sessionMapId : 0;
    }

    // ------------------------------------------------------------------------
    // 5.9 节门面方法：命名对齐 C++ CSSBattle，内部委托给 BattleSpawnSystem
    // ------------------------------------------------------------------------

    /**
     * 引导/普通出兵心跳（对齐 C++ {@code CSSBattle::OnBornNPCFunc()}）。
     *
     * @param nowMillis 当前时间戳（毫秒）
     */
    public void onBornNpcFunc(long nowMillis) {
        // 对齐 C++ CSSBattle::OnBornNPCFunc()
        spawnSystem.processGuideBornSoldier(nowMillis);
    }

    /**
     * 祭坛出兵心跳（对齐 C++ {@code CSSBattle::DoAltarBornMonster()}）。
     *
     * @param nowMillis 当前时间戳（毫秒）
     */
    public void doAltarBornMonster(long nowMillis) {
        // 对齐 C++ CSSBattle::DoAltarBornMonster()
        spawnSystem.processAltarBornSoldier(nowMillis);
    }

    /**
     * 检查并触发野怪刷新（对齐 C++ {@code CSSBattle::CheckWildMonsterBorn()}）。
     *
     * @param nowMillis 当前时间戳（毫秒）
     */
    public void checkWildMonsterBorn(long nowMillis) {
        // 对齐 C++ CSSBattle::CheckWildMonsterBorn()
        spawnSystem.processCommonWildMonsterBorn(nowMillis);
    }

    /**
     * 执行野怪出生（对齐 C++ {@code CSSBattle::DoWildMonsterBorn()}）。
     *
     * @param point 野怪刷新点配置
     */
    public void doWildMonsterBorn(CommonWildMonsterSpawnPoint point) {
        // 对齐 C++ CSSBattle::DoWildMonsterBorn()
        spawnSystem.startCommonWildMonsterBorn(point);
    }

    /**
     * 在指定野怪点创建野怪 NPC（对齐 C++ {@code CSSBattle::StartBornWildMonster()}）。
     *
     * @param npcName            NPC 名称
     * @param bornPos            出生位置
     * @param bornDir            出生方向
     * @param npcTypeId         NPC 类型 ID
     * @param belongPoint       所属刷新点 ID
     * @param nextBornTimeCfgMillis 下次刷新时间配置（毫秒）
     */
    public void startBornWildMonster(String npcName, Position bornPos, Vector3 bornDir,
        int npcTypeId, int belongPoint, long nextBornTimeCfgMillis) {
        // 对齐 C++ CSSBattle::StartBornWildMonster()
        spawnSystem.spawnWildMonsterNpc(npcName, bornPos, bornDir, npcTypeId, belongPoint, nextBornTimeCfgMillis);
    }

    /**
     * 野怪死亡处理（对齐 C++ {@code CSSBattle::DoWildMonsterDead()}）。
     *
     * @param npc 死亡的野怪 NPC
     */
    public void doWildMonsterDead(NPC npc) {
        // 对齐 C++ CSSBattle::DoWildMonsterDead()
        spawnSystem.onWildMonsterDead(npc);
    }
}
