package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleGuideAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleOutboundGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.NpcAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.NpcWriteDao;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcCfg;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcCfg;
import com.gzc.just.play.last.war.sceneserver.config.MapBaseConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SceneFunctionSwitchLookup;
import com.gzc.just.play.last.war.sceneserver.config.SolderBornCfg;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 出生/刷新系统：集中管理 Guide 出兵、祭坛正式出兵、通用野怪刷新与死亡回写。
 */
@BattleScope
public class BattleSpawnSystem implements InBattleService {

    /** 战斗内值对象构造能力，由编译期图注入。 */
    private final BattleValueFactoryAccess battleValueFactoryAccess;

    /** NPC pojo 的 dao 具名写入入口，由编译期图注入。 */
    private final NpcWriteDao npcWriteDao;

    private final GameUnitQueryService gameUnitQueryService;

    private final HeroService heroService;

    private final GameObjectService gameObjectService;

    private final AbsorbFpChangeService absorbFpChangeService;

    private final CampRelationService campRelationService;

    private final NpcAccess npcService;

    private final GameObjectCampService gameObjectCampService;

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleSpawnSystem.class);

    private final BattleConfigLookup config;

    private final BattleIdentityAccess identity;

    private final BattleUnitSpaceLookup space;

    private final BattleEffectChainAccess effectChain;

    private final BattleOutboundGateway outbound;

    private final BattleGuideAccess guide;

    private final BattleUnitLookup unitLookup;

    private final BattlePlayerLookup playerLookup;

    /** 进程级功能开关（对齐 C++ SSFuncSwitch 三路 born switch）。 */
    private final SceneFunctionSwitchLookup functionSwitch;

    /** Guide 出兵状态（对齐 C++ `m_CurtBornSolder`）。key=stepId。 */
    private final Map<Integer, GuideBornSoldierState> guideBornSoldierStates = new HashMap<>();

    private final Map<Integer, AltarBornSoldierState> altarBornSoldierStates = new HashMap<>();

    /** 通用野怪出生统计（对齐 C++ `CSSVMBornMgr::m_CurtMonsterInfo`）。 */
    private final Map<Integer, WildMonsterBornInfo> wildMonsterBornInfos = new HashMap<>();

    /** 通用野怪刷新点（对齐 C++ `GetWildMonsterCfg` 的运行态）。key=pointId。 */
    private final Map<Integer, CommonWildMonsterSpawnPoint> commonWildMonsterSpawnPoints =
        new HashMap<>();

    /** 野怪等级刷新延迟（对齐 C++ `m_WMLevelDelayTimeCfg`）。key=level。 */
    private final Map<Integer, Long> commonWildMonsterLevelDelayUntilMillis = new HashMap<>();

    /** 超级兵出兵状态（对齐 C++ `SSSolderSev::SetAltarBrokenAboutSuperSolder`）。key=pathId。 */
    private final Map<Integer, SuperSolderState> superSolderStates = new HashMap<>();

    /**
     * 兵线小兵下一次出生的绝对时间戳（对齐 C++ `SSSolderSev::m_tNPCNextBornCDMilsec`）。
     *
     * <p>C++ `CheckBornSolder` 的闸门是 `m_tNPCNextBornCDMilsec == 0 || curttime < m_tNPCNextBornCDMilsec`
     * → 即 0 表示“未初始化（尚未到出兵时间）”，恒不出兵。
     */
    private long solderNextBornCdMillis = 0L;

    /** 兵线首兵延迟（C++ `eDelay_Solder` / `BatmanDelay`），由 `initSolderBorn` 写入。 */
    private long solderFirstBornDelayMillis = 0L;

    /** 对齐 C++ `CSSBattle::m_bIsCanRushNpc`：Playing 开始后是否已完成一次首兵延迟起算。 */
    private boolean solderRushNpcArmed = false;

    /** 对齐 C++ `m_BattleRushNpcTime`：Playing 后允许 OnAllNPCFunc 的解锁时刻（initSolderBorn 写入）。 */
    private long spawnWindowUnlockAtMillis = 0L;

    /** 每条兵线的出兵游标（对齐 C++ `SMapCurtBornSolderInfo`）。key=pathId。 */
    private final Map<Integer, SolderBornState> solderBornStates = new HashMap<>();

    /**
     * 已打印过失败日志的兵线（key=pathId）。出兵失败只打一次，之后转 debug，
     * 避免配置问题在 20Hz 的 tick 里刷爆日志（实测 2026-10-28 刷了 9116 条）。
     */
    private final Set<Integer> solderBornFailureLoggedPaths = new HashSet<>();

    @Inject
    public BattleSpawnSystem(BattleIdentityAccess identity, BattleConfigLookup config,
        BattleUnitSpaceLookup space, BattleEffectChainAccess effectChain,
        BattleOutboundGateway outbound, BattleGuideAccess guide,
        BattlePlayerLookup playerLookup, BattleUnitLookup unitLookup,
                SceneFunctionSwitchLookup functionSwitch, GameUnitQueryService gameUnitQueryService,
            HeroService heroService, GameObjectService gameObjectService,
            AbsorbFpChangeService absorbFpChangeService, CampRelationService campRelationService,
            NpcAccess npcService, GameObjectCampService gameObjectCampService, NpcWriteDao npcWriteDao,
                BattleValueFactoryAccess battleValueFactoryAccess) {
        this.battleValueFactoryAccess = battleValueFactoryAccess;

        this.npcWriteDao = npcWriteDao;
        this.gameUnitQueryService = gameUnitQueryService;
        this.heroService = heroService;
        this.gameObjectService = gameObjectService;
        this.absorbFpChangeService = absorbFpChangeService;
        this.campRelationService = campRelationService;
        this.npcService = npcService;
        this.gameObjectCampService = gameObjectCampService;
        this.identity = identity;
        this.config = config;
        this.space = space;
        this.effectChain = effectChain;
        this.outbound = outbound;
        this.guide = guide;
        this.playerLookup = Objects.requireNonNull(playerLookup, "playerLookup");
        this.unitLookup = Objects.requireNonNull(unitLookup, "unitLookup");
        this.functionSwitch = Objects.requireNonNull(functionSwitch, "functionSwitch");
    }

    /**
     * 出生 tick 的四路分发（对齐 C++ {@code CSSBattle::OnAllNPCFunc}，{@code SSBattle.cpp:585-600}）。
     *
     * <p>总闸对齐 {@code SSBattle.cpp:548-562} 的 {@code if (m_bIsCanRushNpc) OnAllNPCFunc(t)}：
     * Playing 后要过首兵延迟才允许任何一路出生。解锁时刻复用 {@link #initSolderBorn} 写入的
     * {@code spawnWindowUnlockAtMillis}，SHALL NOT 在 {@code BattleSession} 另叠一套计时
     * （{@code battleRushNpcUnlocked} 只驱动 BattleDelayTime / BattleSpanTime 下行快照）。
     *
     * <p>三路开关对齐 C++ 三个独立 if、无 else、无短路：monsterSwitch → CheckWildMonsterBorn、
     * altarSwitch → DoAltarBornMonster、solderSwitch → CheckBornSolder。GUIDE_BORN 是引导战独立
     * 路径（C++ CSSGuideBattle 覆盖基类），不纳入 SSFuncSwitch 门控，保持无条件执行。
     */
    public void tick(long nowMillis) {
        if (spawnWindowUnlockAtMillis > 0 && nowMillis < spawnWindowUnlockAtMillis) {
            return;
        }
        if (functionSwitch.isMonsterEnabled()) {
            runTickStage("WILD_BORN", nowMillis, new WildBornTickAction(this, nowMillis));
        }
        runTickStage("GUIDE_BORN", nowMillis, new GuideBornTickAction(this, nowMillis));
        if (functionSwitch.isAltarEnabled()) {
            runTickStage("ALTAR_BORN", nowMillis, new AltarBornTickAction(this, nowMillis));
        }
        if (functionSwitch.isSolderEnabled()) {
            runTickStage("SOLDIER_BORN", nowMillis, new SolderBornTickAction(this, nowMillis));
        }
    }

    public void registerCommonWildMonsterSpawnPoint(int pointId, int level, List<Integer> npcTypeIds,

        int num, boolean random, Position bornPos, Vector3 bornDir,
        long refreshTimeMillis) {
        if (pointId <= 0 || npcTypeIds == null || npcTypeIds.isEmpty()) {
            return;
        }
        List<Integer> ids = new ArrayList<>();
        for (Integer id : npcTypeIds) {
            int npcTypeId = id == null ? 0 : Math.max(0, id);
            if (npcTypeId > 0) {
                ids.add(npcTypeId);
            }
        }
        if (ids.isEmpty()) {
            return;
        }
        Position pos =
            bornPos != null
                ? battleValueFactoryAccess.position(bornPos.getX(), bornPos.getY(), bornPos.getZ())
                : battleValueFactoryAccess.position(0, 0, 0);
        Vector3 dir =
            bornDir != null
                ? battleValueFactoryAccess.vector3(bornDir.getX(), bornDir.getY(), bornDir.getZ())
                : battleValueFactoryAccess.vector3(1, 0, 0);
        CommonWildMonsterSpawnPoint point = new CommonWildMonsterSpawnPoint(
            pointId,
            Math.max(0, level),
            ids,
            Math.max(1, num),
            random,
            pos,
            dir,
            Math.max(0, refreshTimeMillis));
        commonWildMonsterSpawnPoints.put(pointId, point);
    }

    public void setCommonWildMonsterLevelDelay(int level, long delayMillis) {
        if (level <= 0) {
            return;
        }
        if (!commonWildMonsterLevelDelayUntilMillis.containsKey(level)) {
            commonWildMonsterLevelDelayUntilMillis.put(level,
                System.currentTimeMillis() + Math.max(0, delayMillis));
        }
    }

    public void processCommonWildMonsterBorn(long nowMillis) {
        if (commonWildMonsterSpawnPoints.isEmpty()) {
            return;
        }
        for (CommonWildMonsterSpawnPoint point : commonWildMonsterSpawnPoints.values()) {
            if (point == null) {
                continue;
            }
            if (!isCommonWildMonsterLevelReady(point.level, nowMillis)) {
                continue;
            }
            if (!canWildMonsterSpawn(point.pointId, nowMillis)) {
                continue;
            }
            startCommonWildMonsterBorn(point);
        }
    }

    public boolean reportAltarStrawSolder(long playerGuid, int altarId, int monsterTypeId) {
        if (playerGuid <= 0 || altarId <= 0 || monsterTypeId <= 0) {
            return false;
        }

        Long heroObjGuid = playerLookup.getPlayerHeroObjGuid(playerGuid);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return false;
        }
        GameUnit heroUnit = unitLookup.getUnit(heroObjGuid);
        if (!(heroUnit instanceof Hero hero) || hero.isDead()) {
            return false;
        }

        // altarId 来自协议，是配置域的裸 objIdx（MapObjCfg.un32ObjIdx）；
        // 静态建筑在单位表里的 key 就是配置的 objIdx，须按创建端同源规则组装后再查
        GameUnit altarUnit = unitLookup.getUnit(space.nextStaticNpcObjGuid(altarId));
        if (!(altarUnit instanceof NPC altarNpc) || !npcService.isAltarBuildingForIcon(altarNpc)) {
            return false;
        }
        if (campRelationService.isEnemy(altarNpc.getCamp(), hero.getCamp())) {
            return false;
        }

        Integer battleMapId = identity.getMapId();
        if (battleMapId == null || battleMapId <= 0) {
            return false;
        }
        AltarBornNpcCfg cfg = config.getAltarBornNpcConfig().getConfig(battleMapId, altarId);
        if (cfg == null) {
            return false;
        }

        if (!removeHeroAbsorbByMonsterType(hero, monsterTypeId)) {
            return false;
        }

        long nowMillis = System.currentTimeMillis();
        long firstBornTime =
            nowMillis + Math.max(0L, config.getAltarBornNpcConfig().getFirstBornDelayMillis(battleMapId));
        AltarBornSoldierState existingState = altarBornSoldierStates.get(altarId);
        if (existingState == null || existingState.cfg == null) {
            altarBornSoldierStates.put(altarId,
                new AltarBornSoldierState(altarId, cfg, monsterTypeId, hero.getCamp().getCode(), firstBornTime));
        } else {
            existingState.monsterTypeId = monsterTypeId;
            existingState.campId = hero.getCamp().getCode();
        }

        npcService.setHoldNpcState(altarNpc, true, monsterTypeId, heroObjGuid);
        outbound.notifyHeroInfoChanged(heroObjGuid);
        outbound.notifyAltarBSIco(altarId, monsterTypeId, BattleSession.ALTAR_ICON_OP_ADD);
        return true;
    }

    public void processAltarBornSoldier(long nowMillis) {
        if (altarBornSoldierStates.isEmpty()) {
            return;
        }
        for (AltarBornSoldierState state : altarBornSoldierStates.values()) {
            if (state == null || state.cfg == null || state.monsterTypeId <= 0) {
                continue;
            }
            if (state.nextBornTimeMillis > nowMillis) {
                continue;
            }
            int maxBornNum = state.cfg.maxBornNum();
            if (maxBornNum != -1 && state.aliveBornNum >= maxBornNum) {
                continue;
            }

            for (int i = 0; i < Math.max(1, state.cfg.bornNum()); i++) {
                if (maxBornNum != -1 && state.aliveBornNum >= maxBornNum) {
                    break;
                }
                NPC npc = spawnAltarBornNpc(state);
                if (npc == null) {
                    continue;
                }
                Position effectPos = state.cfg.bornPos() != null ? state.cfg.bornPos()
                    : battleValueFactoryAccess.position(npc.getPosX(), npc.getPosY(), npc.getPosZ());
                outbound.notifyBornSoler(npc.getObjectId(), state.monsterTypeId, state.campId, effectPos);
                state.nextBornTimeMillis = nowMillis + Math.max(0L, state.cfg.bornSpaceTimeMillis());
                state.aliveBornNum += 1;
            }
        }
    }

    // ------------------------------------------------------------------------
    // 兵线小兵出兵（对齐 C++ `CSSBattle::OnBornNPCFunc` / `SSSolderSev`）
    // ------------------------------------------------------------------------

    /**
     * 初始化兵线出兵 CD（对齐 C++ `CSSBattle::InitBattleParamCfg()` 里的
     * `m_SolderSev->SetNPCNextBornCDMisec(GetSSMapFuncDelayTimeCfg(eDelay_Solder, mapId))`）。
     *
     * @param mapId 战斗地图 ID；CD = 当前时间 + 该地图的 `BatmanDelay`（map1001 = 15000ms）
     */
    public void initSolderBorn(int mapId) {
        if (mapId <= 0) {
            return;
        }
        AltarBornNpcConfigManager altarCfgMgr = config.getAltarBornNpcConfig();
        long delayMillis = altarCfgMgr == null ? 0L : altarCfgMgr.getFirstSolderBornDelayMillis(mapId);
        solderFirstBornDelayMillis = Math.max(0L, delayMillis);
        solderRushNpcArmed = false;
        solderNextBornCdMillis = System.currentTimeMillis() + solderFirstBornDelayMillis;
        spawnWindowUnlockAtMillis = solderNextBornCdMillis;
        LOGGER.info("initSolderBorn: battleId={} mapId={} firstDelayMillis={} nextBornAt={}",
            identity.getBattleId(), mapId, delayMillis, solderNextBornCdMillis);
    }

    /**
     * 兵线小兵出兵（对齐 C++ `CSSBattle::OnBornNPCFunc()`，`SSBattle_Func.cpp:74-173`）。
     *
     * <p>C++ 步骤：
     * <ol>
     *   <li>闸门 `CheckBornSolder(t)`：`m_tNPCNextBornCDMilsec == 0 || t < CD` 直接返回</li>
     *   <li>取 `GetSSSolderSearPathPointCfg`（路径点 + 阵营）与 `GetSSSolderBornInfoCfg`（出生配置）</li>
     *   <li>按 pathId 升序遍历每条兵线，各出一只</li>
     *   <li>兵种：`times > 0 && times % SiegeVehicles == 0` → 工程车；超级兵状态 → SuperBatmanID[pos]；否则 BatmanID[pos]</li>
     *   <li>`AddNPC` + `SetOccupyPath(path.vecPoint)`</li>
     *   <li>推进：工程车分支 `times = 0` + CD = 单只间隔；否则 `pos++`，
     *       `pos >= BatmanTotal` → CD = 轮间隔 + `pos = 0` + `times++`，否则 CD = 单只间隔</li>
     * </ol>
     *
     * <p>注意 C++ 的 CD 是**全局一份**（`m_tNPCNextBornCDMilsec`），每条兵线都会覆写它，
     * 因此四条兵线是同步推进的；这里保持同样的写法。
     */
    public void processSolderBorn(long nowMillis) {
        if (solderNextBornCdMillis > 0 && !solderRushNpcArmed) {
            // 对齐 C++ CSSBattle::m_bIsCanRushNpc（SSBattle.cpp:537-541）：进入 eSSBS_Playing 之后还要
            // 再等一个 eDelay_Solder 才允许出兵。Java 的 spawn tick 只在 IN_PROGRESS 跑，所以首次 tick
            // 就是“进入 Playing”的时刻；若建战阶段（选人/加载）已把首兵 CD 耗尽，这里重新起算，
            // 否则会被视为“开局立刻就有小兵”。
            solderRushNpcArmed = true;
            if (nowMillis >= solderNextBornCdMillis) {
                solderNextBornCdMillis = nowMillis + solderFirstBornDelayMillis;
            }
        }
        if (solderNextBornCdMillis <= 0 || nowMillis < solderNextBornCdMillis) {
            return;
        }
        // 对齐 C++ CSSGuideBattle::OnBornNPCFunc（SSGuideBattle.cpp:364）覆盖基类版本：
        // 引导战斗走 m_CurtBornSolder（guide step 出兵），不自动出兵线小兵。
        if (guide.supportsGuideBattleSpecialization()) {
            return;
        }
        Integer mapIdObj = identity.getMapId();
        if (mapIdObj == null || mapIdObj <= 0) {
            return;
        }
        int mapId = mapIdObj;
        MapBaseConfigManager mapBaseCfg = config.getMapBaseConfig();
        AltarBornNpcConfigManager altarCfgMgr = config.getAltarBornNpcConfig();
        if (mapBaseCfg == null || altarCfgMgr == null) {
            return;
        }
        List<SolderBornCfg> cfgs = mapBaseCfg.listSolderBornCfg(mapId);
        if (cfgs.isEmpty()) {
            return;
        }

        for (SolderBornCfg cfg : cfgs) {
            int pathId = cfg.pathId();
            List<Position> pathPoints = altarCfgMgr.getPathPoints(mapId, pathId);
            if (pathPoints.isEmpty()) {
                skipSolderBorn(nowMillis, cfg, mapId, pathId, 0, "no path points");
                continue;
            }
            SolderBornState state = solderBornStates.get(pathId);
            if (state == null) {
                state = new SolderBornState(pathId);
                solderBornStates.put(pathId, state);
            }

            boolean chariot = state.curtBornSolderTimes > 0
                && cfg.chariotSolderBornTimes() > 0
                && state.curtBornSolderTimes % cfg.chariotSolderBornTimes() == 0;
            int npcTypeId;
            if (chariot) {
                npcTypeId = cfg.chariotSolderIdx();
            } else if (isSuperSolderUnlocked(pathId, cfg.superAltarIdx())) {
                npcTypeId = cfg.superSolderIdxAt(state.curtBornSolderPos);
            } else {
                npcTypeId = cfg.solderIdxAt(state.curtBornSolderPos);
            }
            if (npcTypeId <= 0) {
                skipSolderBorn(nowMillis, cfg, mapId, pathId, npcTypeId,
                    "invalid npcTypeId, pos=" + state.curtBornSolderPos);
                continue;
            }

            // objguid 在调用前取好，失败日志才能带上真实原因（objguid 非正是唯一的历史失败点）
            long objGuid = identity.nextSummonObjGuid();
            if (objGuid <= 0) {
                skipSolderBorn(nowMillis, cfg, mapId, pathId, npcTypeId, "invalid objGuid=" + objGuid);
                continue;
            }

            NPC npc = spawnSolderNpc(objGuid, mapId, pathId, npcTypeId, cfg, pathPoints);
            if (npc == null) {
                skipSolderBorn(nowMillis, cfg, mapId, pathId, npcTypeId, "spawnSolderNpc returned null");
                continue;
            }
            solderBornFailureLoggedPaths.remove(pathId);
            LOGGER.info("born-solder: battleId={} mapId={} pathId={} npcTypeId={} camp={} guid={} pos={} times={}",
                identity.getBattleId(), mapId, pathId, npcTypeId, npc.getCamp().getCode(),
                npc.getObjectId(), state.curtBornSolderPos, state.curtBornSolderTimes);

            if (chariot) {
                // C++ 工程车分支：轮次归零、游标不动、CD 走单只间隔（SSBattle_Func.cpp:139-145）
                state.curtBornSolderTimes = 0;
                setSolderNextBornCdMillis(nowMillis, cfg.everyTimeSpaceMillis());
                continue;
            }
            state.curtBornSolderPos += 1;
            if (state.curtBornSolderPos >= cfg.totalSolder()) {
                setSolderNextBornCdMillis(nowMillis, cfg.solderTimeSpaceMillis());
                state.curtBornSolderPos = 0;
                state.curtBornSolderTimes += 1;
            } else {
                setSolderNextBornCdMillis(nowMillis, cfg.everyTimeSpaceMillis());
            }
        }
    }

    /** 兵线小兵下一次出生的绝对时间戳；0 表示未初始化（不出兵）。 */
    public long getSolderNextBornCdMillis() {
        return solderNextBornCdMillis;
    }

    /** 指定兵线当前出到第几只（对齐 C++ `curtBornSolderPos`）。 */
    public int getSolderBornPos(int pathId) {
        SolderBornState state = solderBornStates.get(pathId);
        return state == null ? 0 : state.curtBornSolderPos;
    }

    /** 指定兵线当前轮次（对齐 C++ `curtBornSolderTimes`）。 */
    public int getSolderBornTimes(int pathId) {
        SolderBornState state = solderBornStates.get(pathId);
        return state == null ? 0 : state.curtBornSolderTimes;
    }

    private void setSolderNextBornCdMillis(long nowMillis, long intervalMillis) {
        solderNextBornCdMillis = nowMillis + Math.max(0L, intervalMillis);
    }

    /**
     * 本 tick 该兵线不出兵：先推进 CD 再记日志。
     *
     * <p><b>必须推进 CD</b>：CD 是全局一份且不推进的话，下一 tick（50ms）会立刻重入同一分支，
     * 失败日志按 tick 刷屏（实测 2026-10-28 一局刷了 9116 条 born-solder failed）。
     *
     * @param reason 失败原因，直接进日志（便于定位 objguid / 配置问题）
     */
    private void skipSolderBorn(long nowMillis, SolderBornCfg cfg,
        int mapId, int pathId, int npcTypeId, String reason) {
        long intervalMillis = Math.max(BattleSystemConsts.SOLDER_BORN_RETRY_MIN_INTERVAL_MILLIS,
            cfg == null ? 0L : cfg.everyTimeSpaceMillis());
        setSolderNextBornCdMillis(nowMillis, intervalMillis);
        if (solderBornFailureLoggedPaths.add(pathId)) {
            LOGGER.warn(
                "born-solder skipped: reason={} battleId={} mapId={} pathId={} npcTypeId={} retryIntervalMillis={}"
                    + " (no more logs for this solder path)",
                reason, identity.getBattleId(), mapId, pathId, npcTypeId, intervalMillis);
        } else {
            LOGGER.debug("born-solder skipped again: reason={} battleId={} pathId={}", reason, identity.getBattleId(),
                pathId);
        }
    }

    /**
     * 兵线小兵落盘：复用 `spawnAltarBornNpc` 的骨架
     * （nextSummonObjGuid → BattleUnitFactory.createNpc(阵营取兵线 Camp) → setOccupyPath → resetPos → registerUnit → 巡线）。
     */
    private NPC spawnSolderNpc(long objGuid, int mapId, int pathId, int npcTypeId,
        SolderBornCfg cfg, List<Position> pathPoints) {
        if (objGuid <= 0 || npcTypeId <= 0) {
            return null;
        }
        int campCode = config.getAltarBornNpcConfig().getPathCamp(mapId, pathId);
        Position bornPos = cfg.bornPos() != null ? cfg.bornPos() : battleValueFactoryAccess.position(0, 0, 0);
        Vector3 bornDir = cfg.bornDir() != null ? cfg.bornDir() : battleValueFactoryAccess.vector3(1, 0, -0.1);

        NPC npc = effectChain.getUnitFactory().createNpc(
            objGuid,
            npcTypeId,
            "solder-born-" + npcTypeId,
            gameObjectCampService.fromCode(campCode),
            1000,
            0,
            30,
            10,
            4,
            effectChain.capabilityBundle());
        npcService.setOccupyPath(npc, pathPoints);

        Position fixed =
            space.resetPos(
                battleValueFactoryAccess.position(bornPos.getX(), bornPos.getY(), bornPos.getZ()),
                objGuid, true, true, 8);
        Position spawnPos = fixed != null ? fixed : bornPos;
        gameObjectService.setPosition(npc, spawnPos);
        gameObjectService.setDirection(npc, bornDir);

        if (!space.registerUnit(npc)) {
            // 对齐 C++：AddNPC 返回 NULL，调用方按判空跳过（兵线 SSBattle_Func.cpp:132-139）
            LOGGER.warn("[SPAWN] register npc failed (duplicate objGuid): objGuid={}", objGuid);
            return null;
        }
        gameUnitQueryService.getBehaviorAccess(npc).applyOccupyPathMoveIfNeeded(npc);
        return npc;
    }

    /**
     * 该兵线是否已解锁超级兵（对齐 C++ `SSSolderSev::SetAltarBrokenAboutSuperSolder` + `Comp2Vector`）。
     *
     * <p>C++ 只在“已打爆的祭坛集合 == 该兵线配置的 SuperBatmanAltar 集合”时把 `bSuperState` 置位，
     * 未打爆全部祭坛前不出超级兵。
     *
     * @param pathId   兵线 ID
     * @param altarCfg 该兵线要求的祭坛列表（C++ `SMapSolderInfoCfg::mSuperSolderCfg::altarIdx`）
     */
    private boolean isSuperSolderUnlocked(int pathId, List<Integer> altarCfg) {
        SuperSolderState state = superSolderStates.get(pathId);
        if (state == null) {
            return false;
        }
        if (state.superUnlocked) {
            return true;
        }
        if (!compTwoVectors(state.brokenAltarIdx, altarCfg)) {
            return false;
        }
        state.superUnlocked = true;
        return true;
    }

    /** 对齐 C++ `SSSolderSev::Comp2Vector()`：两个集合排序后逐元素相等才算命中。 */
    private boolean compTwoVectors(Set<Integer> vs, List<Integer> vd) {
        List<Integer> left = new ArrayList<>(vs);
        List<Integer> right = new ArrayList<>(vd == null ? List.<Integer>of() : vd);
        if (left.isEmpty() || right.isEmpty() || left.size() != right.size()) {
            return false;
        }
        Collections.sort(left);
        Collections.sort(right);
        for (int i = 0; i < left.size(); i++) {
            if (!Objects.equals(left.get(i), right.get(i))) {
                return false;
            }
        }
        return true;
    }

    public void enableGuideBornSoldierByStep(int mapId, int stepId) {
        GuideBornNpcCfg cfg = config.getGuideBornNpcConfig().getConfig(mapId, stepId);
        if (cfg == null || cfg.npcTypeIds() == null || cfg.npcTypeIds().isEmpty()) {
            return;
        }
        if (!guideBornSoldierStates.containsKey(stepId)) {
            guideBornSoldierStates.put(stepId, new GuideBornSoldierState(cfg, System.currentTimeMillis()));
        }
    }

    public void disableGuideBornSoldierByCloseStep(int closeStepId) {
        for (Integer stepKey : new ArrayList<>(guideBornSoldierStates.keySet())) {
            GuideBornSoldierState stepState = guideBornSoldierStates.get(stepKey);
            if (stepState != null && stepState.cfg != null && stepState.cfg.closeTaskId() == closeStepId) {
                guideBornSoldierStates.remove(stepKey);
            }
        }
    }

    public void processGuideBornSoldier(long nowMillis) {
        if (guideBornSoldierStates.isEmpty()) {
            return;
        }
        for (GuideBornSoldierState state : guideBornSoldierStates.values()) {
            if (state == null || state.cfg == null) {
                continue;
            }
            boolean isGuideWildMonster = state.cfg.campId() == -1;
            if (!isGuideWildMonster && state.nextBornTimeMillis > nowMillis) {
                continue;
            }

            List<Integer> ids = state.cfg.npcTypeIds();
            if (ids == null || ids.isEmpty()) {
                continue;
            }
            if (state.cursor < 0 || state.cursor >= ids.size()) {
                state.cursor = 0;
            }

            int npcTypeId = Math.max(0, ids.get(state.cursor));
            if (npcTypeId > 0 && (!isGuideWildMonster || canWildMonsterSpawn(npcTypeId, nowMillis))) {
                spawnGuideNpc(state, npcTypeId);
            }

            state.cursor += 1;
            if (state.cursor >= ids.size()) {
                state.cursor = 0;
                state.nextBornTimeMillis = nowMillis + Math.max(0, state.cfg.bornAheadTimeMs());
            } else {
                state.nextBornTimeMillis = nowMillis + Math.max(0, state.cfg.bornSpaceTimeMs());
            }
        }
    }

    public void onWildMonsterDead(NPC npc) {
        if (npc == null) {
            return;
        }
        int pointId = npc.getBelongPoint();
        if (pointId <= 0) {
            return;
        }
        WildMonsterBornInfo info = wildMonsterBornInfos.get(pointId);
        if (info == null) {
            return;
        }
        info.aliveMonsterTypeIds.remove(Math.max(0, npc.getNpcTypeId()));
        if (info.aliveMonsterTypeIds.isEmpty()) {
            info.nextBornTimeMillis = System.currentTimeMillis() + Math.max(0, info.nextBornTimeCfgMillis);
        }
    }

    public void onAltarBornSoldierDead(NPC npc) {
        if (npc == null) {
            return;
        }
        int altarId = npc.getBelongAltar();
        if (altarId <= 0) {
            return;
        }
        AltarBornSoldierState state = altarBornSoldierStates.get(altarId);
        if (state != null && state.aliveBornNum > 0) {
            state.aliveBornNum -= 1;
        }
    }

    public void removeAltarBornSoldierState(int altarId) {
        if (altarId <= 0) {
            return;
        }
        altarBornSoldierStates.remove(altarId);
    }

    // ------------------------------------------------------------------------
    // 超级兵出兵管理（对齐 C++ `SSSolderSev::SetAltarBrokenAboutSuperSolder`）
    // ------------------------------------------------------------------------

    /**
     * 设置超级兵出兵标记（对齐 C++ `SSSolderSev::SetAltarBrokenAboutSuperSolder()`）。
     *
     * <p>C++ 逻辑：当祭坛被摧毁时，标记该路径为"超级兵已解锁"，后续出兵逻辑会沿该路径派出超级兵。
     *
     * <p>Java 实现：
     * <ol>
     *   <li>记录 pathId → SuperSolderState 映射</li>
     *   <li>状态中包含：已摧毁的祭坛 objGuid 列表、已摧毁的祭坛索引列表</li>
     *   <li>后续在 `tick()` 中调用 `processSuperSolderBorn()` 实现超级兵出生</li>
     * </ol>
     *
     * @param pathId      路径 ID（对齐 C++ 的 pathId）
     * @param altarObjGuid 被摧毁的祭坛 objGuid
     * @param altarIdx    被摧毁的祭坛在该兵线上的索引列表
     */
    public void setAltarBrokenAboutSuperSolder(int pathId, int altarObjGuid, List<Integer> altarIdx) {
        if (pathId <= 0 || altarObjGuid <= 0) {
            return;
        }

        SuperSolderState brokenState = superSolderStates.get(pathId);
        if (brokenState == null) {
            List<Integer> idxCopy = altarIdx == null ? new ArrayList<>() : new ArrayList<>(altarIdx);
            superSolderStates.put(pathId,
                new SuperSolderState(pathId, altarObjGuid, idxCopy, System.currentTimeMillis()));
        } else {
            brokenState.addBrokenAltar(altarObjGuid, altarIdx);
        }

        LOGGER.info("superSolderState registered: pathId={} altarObjGuid={} altarIdx={}", pathId, altarObjGuid,
            altarIdx);
    }

    /**
     * 获取指定路径的超级兵状态。
     */
    public SuperSolderState getSuperSolderState(int pathId) {
        return superSolderStates.get(pathId);
    }

    /**
     * 是否有超级兵出兵状态。
     */
    public boolean hasSuperSolderState() {
        return !superSolderStates.isEmpty();
    }

    public int getGuideWildMonsterAliveCount(int pointId) {
        WildMonsterBornInfo info = wildMonsterBornInfos.get(pointId);
        return info == null ? 0 : info.aliveMonsterTypeIds.size();
    }

    public long getGuideWildMonsterNextBornTimeMillis(int pointId) {
        WildMonsterBornInfo info = wildMonsterBornInfos.get(pointId);
        return info == null ? 0 : info.nextBornTimeMillis;
    }

    public int getAltarBornAliveCount(int altarId) {
        AltarBornSoldierState state = altarBornSoldierStates.get(altarId);
        return state == null ? 0 : Math.max(0, state.aliveBornNum);
    }

    public long getAltarBornNextBornTimeMillis(int altarId) {
        AltarBornSoldierState state = altarBornSoldierStates.get(altarId);
        return state == null ? 0 : state.nextBornTimeMillis;
    }

    public boolean hasAltarBornSoldierState(int altarId) {
        return altarId > 0 && altarBornSoldierStates.containsKey(altarId);
    }

    private void runTickStage(String stageName, long nowMillis, Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            LOGGER.debug("[{}] tick failed: battleId={} now={}", stageName, identity.getBattleId(), nowMillis, e);
        }
    }

    private boolean isCommonWildMonsterLevelReady(int level, long nowMillis) {

        if (level <= 0) {
            return true;
        }
        Long until = commonWildMonsterLevelDelayUntilMillis.get(level);
        return until == null || nowMillis >= until;
    }

    public void startCommonWildMonsterBorn(CommonWildMonsterSpawnPoint point) {
        if (point == null || point.npcTypeIds == null || point.npcTypeIds.isEmpty()) {
            return;
        }
        int total = Math.max(1, point.num);
        for (int i = 0; i < total; i++) {
            int npcTypeId;
            if (point.random && point.npcTypeIds.size() > 1) {
                npcTypeId = point.npcTypeIds.get(identity.getRandom().nextInt(point.npcTypeIds.size()));
            } else {

                npcTypeId = point.npcTypeIds.get(0);
            }
            spawnWildMonsterNpc("wild-monster-" + npcTypeId, point.bornPos, point.bornDir, npcTypeId, point.pointId,
                point.refreshTimeMillis);
        }
    }

    private boolean removeHeroAbsorbByMonsterType(Hero hero, int monsterTypeId) {
        if (hero == null || monsterTypeId <= 0) {
            return false;
        }
        boolean removed = false;
        for (int slot = 0; slot < 2; slot++) {
            if (heroService.getAbsorbMonsterTypeId(hero, slot) == monsterTypeId) {
                // 对齐 C++ AskRemoveAbsorbSkill -> ChangeFPInAbsorb(sNPCCfg, FALSE)：清槽前回退属性
                UnitConfig npcCfg = config.getUnitConfig().getNpcConfigByTypeId(monsterTypeId);
                absorbFpChangeService.applyAbsorbFpChanges(hero,
                    npcCfg != null ? npcCfg.absorbFpEntries : null, false);
                heroService.setAbsorbSlot(hero, slot, 0, 0);
                removed = true;
            }
        }
        return removed;
    }

    private NPC spawnAltarBornNpc(AltarBornSoldierState state) {
        if (state == null || state.cfg == null || state.monsterTypeId <= 0 || state.altarId <= 0) {
            return null;
        }
        long objGuid = identity.nextSummonObjGuid();
        if (objGuid <= 0) {
            return null;
        }

        Position bornPos = state.cfg.bornPos() != null ? state.cfg.bornPos() : battleValueFactoryAccess.position(0,
            0, 0);
        Vector3 bornDir = state.cfg.bornDir() != null ? state.cfg.bornDir() : battleValueFactoryAccess.vector3(1,
            0, -0.1);
        NPC npc = effectChain.getUnitFactory().createNpc(
            objGuid,
            state.monsterTypeId,
            "altar-born-" + state.monsterTypeId,
            gameObjectCampService.fromCode(state.campId),
            1000,
            0,
            30,
            10,
            4,
            effectChain.capabilityBundle());
        npcWriteDao.setBelongAltar(npc, state.altarId);
        npcService.setOccupyPath(npc, state.cfg.pathPoints());

        Position fixed =
            space.resetPos(
                battleValueFactoryAccess.position(bornPos.getX(), bornPos.getY(), bornPos.getZ()),
                objGuid, true, true, 8);
        Position spawnPos = fixed != null ? fixed : bornPos;
        gameObjectService.setPosition(npc, spawnPos);
        gameObjectService.setDirection(npc, bornDir);

        if (!space.registerUnit(npc)) {
            // 对齐 C++：AddNPC 返回 NULL，调用方按判空跳过（兵线 SSBattle_Func.cpp:132-139）
            LOGGER.warn("[SPAWN] register npc failed (duplicate objGuid): objGuid={}", objGuid);
            return null;
        }
        gameUnitQueryService.getBehaviorAccess(npc).applyOccupyPathMoveIfNeeded(npc);
        return npc;
    }

    private void spawnGuideNpc(GuideBornSoldierState state, int npcTypeId) {
        Position bornPos = state.cfg.bornPos() != null ? state.cfg.bornPos() : battleValueFactoryAccess.position(0,
            0, 0);
        Vector3 bornDir = state.cfg.bornDir() != null ? state.cfg.bornDir() : battleValueFactoryAccess.vector3(1,
            0, -0.1);

        boolean isWildMonster = state.cfg.campId() == -1;
        if (isWildMonster) {
            spawnWildMonsterNpc("guide-born-" + npcTypeId, bornPos, bornDir, npcTypeId, npcTypeId,
                Math.max(0, state.cfg.bornSpaceTimeMs()));
            return;
        }

        long objGuid = identity.nextSummonObjGuid();
        if (objGuid <= 0) {
            return;
        }

        NPC npc = effectChain.getUnitFactory().createNpc(
            objGuid,
            npcTypeId,
            "guide-born-" + npcTypeId,
            toGuideCamp(state.cfg.campId()),
            1000,
            0,
            30,
            10,
            4,
            effectChain.capabilityBundle());
        npcService.setOccupyPath(npc, state.cfg.pathPoints());

        Position fixed =
            space.resetPos(
                battleValueFactoryAccess.position(bornPos.getX(), bornPos.getY(), bornPos.getZ()),
                objGuid, true, true, 8);
        Position spawnPos = fixed != null ? fixed : bornPos;
        gameObjectService.setPosition(npc, spawnPos);
        gameObjectService.setDirection(npc, bornDir);

        if (!space.registerUnit(npc)) {
            // 对齐 C++：AddNPC 返回 NULL 时不发消息、不更新祭坛、不巡线（SSBattle_Scene.cpp:385-392）
            LOGGER.warn("[SPAWN] register npc failed (duplicate objGuid): objGuid={}", objGuid);
            return;
        }
        gameUnitQueryService.getBehaviorAccess(npc).applyOccupyPathMoveIfNeeded(npc);
    }

    public void spawnWildMonsterNpc(String npcName, Position bornPos, Vector3 bornDir,
        int npcTypeId, int belongPoint, long nextBornTimeCfgMillis) {
        long objGuid = identity.nextSummonObjGuid();
        if (objGuid <= 0 || npcTypeId <= 0 || belongPoint <= 0) {
            return;
        }
        Position spawnBornPos = bornPos != null ? bornPos : battleValueFactoryAccess.position(0, 0, 0);
        Vector3 spawnBornDir = bornDir != null ? bornDir : battleValueFactoryAccess.vector3(1, 0, -0.1);

        NPC npc = effectChain.getUnitFactory().createNpc(
            objGuid,
            npcTypeId,
            npcName,
            GameObjectCamp.ALL_ENEMY,  // 对齐 C++ SSBattle_Scene.cpp:350 野怪 eGOCamp_AllEnemy = -1
            1000,
            0,
            30,
            10,
            4,
            effectChain.capabilityBundle());
        npcWriteDao.setObjectType(npc, GameObjectType.MONSTER);

        Position fixed = space.resetPos(
            battleValueFactoryAccess.position(spawnBornPos.getX(), spawnBornPos.getY(), spawnBornPos.getZ()),
            objGuid, true, true, 8);
        Position spawnPos = fixed != null ? fixed : spawnBornPos;
        gameObjectService.setPosition(npc, spawnPos);
        gameObjectService.setDirection(npc, spawnBornDir);

        npcService.setWmBornPos(npc, spawnPos);
        npcWriteDao.setBelongPoint(npc, belongPoint);

        if (!space.registerUnit(npc)) {
            // 对齐 C++：AddNPC 返回 NULL 时跳过后续装配（SSBattle_Scene.cpp:298）
            LOGGER.warn("[SPAWN] register npc failed (duplicate objGuid): objGuid={}", objGuid);
            return;
        }
        registerWildMonsterBornInfo(belongPoint, npcTypeId, nextBornTimeCfgMillis);

        var ai = gameUnitQueryService.getAiController(npc);
        if (ai != null) {
            Position wmBornPos = npcService.getWmBornPos(npc);
            ai.setPatrolCenter((float) wmBornPos.getX(), (float) wmBornPos.getZ(), 50f);
        }
    }

    private boolean canWildMonsterSpawn(int pointId, long nowMillis) {
        if (pointId <= 0) {
            return true;
        }
        WildMonsterBornInfo info = wildMonsterBornInfos.get(pointId);
        if (info == null) {
            return true;
        }
        if (!info.aliveMonsterTypeIds.isEmpty()) {
            return false;
        }
        long nextBornTime = info.nextBornTimeMillis;
        return nextBornTime <= 0 || nowMillis >= nextBornTime;
    }

    private void registerWildMonsterBornInfo(int pointId, int monsterTypeId, long nextBornTimeCfgMillis) {
        if (pointId <= 0 || monsterTypeId <= 0) {
            return;
        }
        WildMonsterBornInfo info = wildMonsterBornInfos.get(pointId);
        if (info == null) {
            info = new WildMonsterBornInfo();
            wildMonsterBornInfos.put(pointId, info);
        }
        info.nextBornTimeCfgMillis = Math.max(0, nextBornTimeCfgMillis);
        info.nextBornTimeMillis = 0;
        info.aliveMonsterTypeIds.add(monsterTypeId);
    }

    private GameObjectCamp toGuideCamp(int campId) {
        if (campId == -1) {
            return GameObjectCamp.ALL_ENEMY; // 对齐 C++ 的 eGOCamp_AllEnemy = -1
        }
        return gameObjectCampService.fromCode(campId);
    }

}
