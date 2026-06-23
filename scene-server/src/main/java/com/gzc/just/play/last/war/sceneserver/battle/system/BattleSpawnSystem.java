package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.action.BattleSpecialActionAppService;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.battle.world.PlayerRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 出生/刷新系统：集中管理 Guide 出兵、祭坛正式出兵、通用野怪刷新与死亡回写。
 */
public class BattleSpawnSystem {

    private static final Logger logger = LoggerFactory.getLogger(BattleSpawnSystem.class);

    private final BattleSession session;

    private final UnitRegistry unitRegistry;
    private final PlayerRegistry playerRegistry;

    /** Guide 出兵状态（对齐 C++ `m_CurtBornSolder`）。key=stepId。 */

    private final ConcurrentHashMap<Integer, GuideBornSoldierState> guideBornSoldierStates = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Integer, AltarBornSoldierState> altarBornSoldierStates = new ConcurrentHashMap<>();

    /** 通用野怪出生统计（对齐 C++ `CSSVMBornMgr::m_CurtMonsterInfo`）。 */
    private final ConcurrentHashMap<Integer, WildMonsterBornInfo> wildMonsterBornInfos = new ConcurrentHashMap<>();

    /** 通用野怪刷新点（对齐 C++ `GetWildMonsterCfg` 的运行态）。key=pointId。 */
    private final ConcurrentHashMap<Integer, CommonWildMonsterSpawnPoint> commonWildMonsterSpawnPoints = new ConcurrentHashMap<>();

    /** 野怪等级刷新延迟（对齐 C++ `m_WMLevelDelayTimeCfg`）。key=level。 */
    private final ConcurrentHashMap<Integer, Long> commonWildMonsterLevelDelayUntilMillis = new ConcurrentHashMap<>();

    /** 超级兵出兵状态（对齐 C++ `SSSolderSev::SetAltarBrokenAboutSuperSolder`）。key=pathId。 */
    private final ConcurrentHashMap<Integer, SuperSolderState> superSolderStates = new ConcurrentHashMap<>();

    public BattleSpawnSystem(BattleSession session) {
        this.session = session;
        this.unitRegistry = session.getUnitRegistry();
        this.playerRegistry = session.getPlayerRegistry();
    }


    public void tick(long nowMillis) {
        runTickStage("WILD_BORN", nowMillis, () -> processCommonWildMonsterBorn(nowMillis));
        runTickStage("GUIDE_BORN", nowMillis, () -> processGuideBornSoldier(nowMillis));
        runTickStage("ALTAR_BORN", nowMillis, () -> processAltarBornSoldier(nowMillis));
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
        Position pos = bornPos != null ? new Position(bornPos.getX(), bornPos.getY(), bornPos.getZ()) : new Position(0, 0, 0);
        Vector3 dir = bornDir != null ? new Vector3(bornDir.getX(), bornDir.getY(), bornDir.getZ()) : new Vector3(1, 0, 0);
        CommonWildMonsterSpawnPoint point = new CommonWildMonsterSpawnPoint(
                pointId,
                Math.max(0, level),
                ids,
                Math.max(1, num),
                random,
                pos,
                dir,
                Math.max(0, refreshTimeMillis)
        );
        commonWildMonsterSpawnPoints.put(pointId, point);
    }

    public void setCommonWildMonsterLevelDelay(int level, long delayMillis) {
        if (level <= 0) {
            return;
        }
        commonWildMonsterLevelDelayUntilMillis.computeIfAbsent(level, k -> System.currentTimeMillis() + Math.max(0, delayMillis));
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

        Long heroObjGuid = playerRegistry.getPlayerHeroObjGuid(playerGuid);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return false;
        }
        GameUnit heroUnit = unitRegistry.getUnit(heroObjGuid);
        if (!(heroUnit instanceof Hero hero) || hero.isDead()) {
            return false;
        }

        GameUnit altarUnit = unitRegistry.getUnit(altarId);
        if (!(altarUnit instanceof NPC altarNpc) || !altarNpc.isAltarBuildingForIcon()) {
            return false;
        }
        if (GameObjectCamp.isEnemy(altarNpc.getCamp(), hero.getCamp())) {
            return false;
        }

        Integer battleMapId = session.getMapId();
        if (battleMapId == null || battleMapId <= 0) {
            return false;
        }
        AltarBornNpcConfigManager.AltarBornNpcCfg cfg = AltarBornNpcConfigManager.getInstance().getConfig(battleMapId, altarId);
        if (cfg == null) {
            return false;
        }

        if (!removeHeroAbsorbByMonsterType(hero, monsterTypeId)) {
            return false;
        }

        long nowMillis = System.currentTimeMillis();
        long firstBornTime = nowMillis + Math.max(0L, AltarBornNpcConfigManager.getInstance().getFirstBornDelayMillis(battleMapId));
        altarBornSoldierStates.compute(altarId, (id, old) -> {
            if (old == null || old.cfg == null) {
                return new AltarBornSoldierState(altarId, cfg, monsterTypeId, hero.getCamp().getCode(), firstBornTime);
            }
            old.monsterTypeId = monsterTypeId;
            old.campId = hero.getCamp().getCode();
            return old;

        });

        altarNpc.setHoldNpcState(true, monsterTypeId, heroObjGuid);
        session.notifyHeroInfoChanged(heroObjGuid);
        session.notifyAltarBSIco(altarId, monsterTypeId, BattleSession.ALTAR_ICON_OP_ADD);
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
                Position effectPos = state.cfg.bornPos() != null ? state.cfg.bornPos() : new Position(npc.getPosX(), npc.getPosY(), npc.getPosZ());
                session.notifyBornSoler(npc.getObjectId(), state.monsterTypeId, state.campId, effectPos);
                state.nextBornTimeMillis = nowMillis + Math.max(0L, state.cfg.bornSpaceTimeMillis());
                state.aliveBornNum += 1;
            }
        }
    }

    public void enableGuideBornSoldierByStep(int mapId, int stepId) {
        GuideBornNpcConfigManager.GuideBornNpcCfg cfg = GuideBornNpcConfigManager.getInstance().getConfig(mapId, stepId);
        if (cfg == null || cfg.npcTypeIds() == null || cfg.npcTypeIds().isEmpty()) {
            return;
        }
        guideBornSoldierStates.computeIfAbsent(stepId, sid -> new GuideBornSoldierState(cfg, System.currentTimeMillis()));
    }

    public void disableGuideBornSoldierByCloseStep(int closeStepId) {
        guideBornSoldierStates.entrySet().removeIf(e -> e.getValue() != null && e.getValue().cfg != null && e.getValue().cfg.closeTaskId() == closeStepId);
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

        superSolderStates.compute(pathId, (k, old) -> {
            if (old == null) {
                List<Integer> idxCopy = altarIdx == null ? new ArrayList<>() : new ArrayList<>(altarIdx);
                return new SuperSolderState(pathId, altarObjGuid, idxCopy, System.currentTimeMillis());
            }
            old.addBrokenAltar(altarObjGuid, altarIdx);
            return old;
        });

        logger.info("superSolderState registered: pathId={} altarObjGuid={} altarIdx={}", pathId, altarObjGuid, altarIdx);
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
            logger.debug("[{}] tick failed: battleId={} now={}", stageName, session.getBattleId(), nowMillis, e);
        }
    }

    private boolean isCommonWildMonsterLevelReady(int level, long nowMillis) {

        if (level <= 0) {
            return true;
        }
        Long until = commonWildMonsterLevelDelayUntilMillis.get(level);
        return until == null || nowMillis >= until;
    }

    private void startCommonWildMonsterBorn(CommonWildMonsterSpawnPoint point) {
        if (point == null || point.npcTypeIds == null || point.npcTypeIds.isEmpty()) {
            return;
        }
        int total = Math.max(1, point.num);
        for (int i = 0; i < total; i++) {
            int npcTypeId;
            if (point.random && point.npcTypeIds.size() > 1) {
                npcTypeId = point.npcTypeIds.get(session.getRandom().nextInt(point.npcTypeIds.size()));
            } else {



                npcTypeId = point.npcTypeIds.get(0);
            }
            spawnWildMonsterNpc("wild-monster-" + npcTypeId, point.bornPos, point.bornDir, npcTypeId, point.pointId, point.refreshTimeMillis);
        }
    }

    private boolean removeHeroAbsorbByMonsterType(Hero hero, int monsterTypeId) {
        if (hero == null || monsterTypeId <= 0) {
            return false;
        }
        boolean removed = false;
        for (int slot = 0; slot < 2; slot++) {
            if (hero.getAbsorbMonsterTypeId(slot) == monsterTypeId) {
                // 对齐 C++ AskRemoveAbsorbSkill -> ChangeFPInAbsorb(sNPCCfg, FALSE)：清槽前回退属性
                UnitConfigManager.UnitConfig npcCfg = UnitConfigManager.getInstance().getNpcConfigByTypeId(monsterTypeId);
                BattleSpecialActionAppService.applyAbsorbFpChanges(hero,
                        npcCfg != null ? npcCfg.absorbFpEntries : null, false);
                hero.setAbsorbSlot(slot, 0, 0);
                removed = true;
            }
        }
        return removed;
    }

    private NPC spawnAltarBornNpc(AltarBornSoldierState state) {
        if (state == null || state.cfg == null || state.monsterTypeId <= 0 || state.altarId <= 0) {
            return null;
        }
        long objGuid = session.nextSummonObjGuid();
        if (objGuid <= 0) {
            return null;
        }

        Position bornPos = state.cfg.bornPos() != null ? state.cfg.bornPos() : new Position(0, 0, 0);
        Vector3 bornDir = state.cfg.bornDir() != null ? state.cfg.bornDir() : new Vector3(1, 0, -0.1);
        NPC npc = new NPC(
                objGuid,
                state.monsterTypeId,
                "altar-born-" + state.monsterTypeId,
                GameObjectCamp.fromCode(state.campId),
                1000,
                0,
                30,
                10,
                4
        ) {
            @Override
            protected void processAI(long currentTime, long deltaTime) {
            }
        };
        npc.setBelongAltar(state.altarId);
        npc.setOccupyPath(state.cfg.pathPoints());

        Position fixed = session.resetPos(new Position(bornPos.getX(), bornPos.getY(), bornPos.getZ()), objGuid, true, true, 8);
        Position spawnPos = fixed != null ? fixed : bornPos;
        npc.setPosition(spawnPos);
        npc.setDirection(bornDir);

        session.registerUnit(npc);
        npc.applyOccupyPathMoveIfNeeded();
        return npc;
    }

    private void spawnGuideNpc(GuideBornSoldierState state, int npcTypeId) {
        Position bornPos = state.cfg.bornPos() != null ? state.cfg.bornPos() : new Position(0, 0, 0);
        Vector3 bornDir = state.cfg.bornDir() != null ? state.cfg.bornDir() : new Vector3(1, 0, -0.1);

        boolean isWildMonster = state.cfg.campId() == -1;
        if (isWildMonster) {
            spawnWildMonsterNpc("guide-born-" + npcTypeId, bornPos, bornDir, npcTypeId, npcTypeId, Math.max(0, state.cfg.bornSpaceTimeMs()));
            return;
        }

        long objGuid = session.nextSummonObjGuid();
        if (objGuid <= 0) {
            return;
        }

        NPC npc = new NPC(
                objGuid,
                npcTypeId,
                "guide-born-" + npcTypeId,
                toGuideCamp(state.cfg.campId()),
                1000,
                0,
                30,
                10,
                4
        ) {
            @Override
            protected void processAI(long currentTime, long deltaTime) {
            }
        };
        npc.setOccupyPath(state.cfg.pathPoints());

        Position fixed = session.resetPos(new Position(bornPos.getX(), bornPos.getY(), bornPos.getZ()), objGuid, true, true, 8);
        Position spawnPos = fixed != null ? fixed : bornPos;
        npc.setPosition(spawnPos);
        npc.setDirection(bornDir);

        session.registerUnit(npc);
        npc.applyOccupyPathMoveIfNeeded();
    }

    private void spawnWildMonsterNpc(String npcName, Position bornPos, Vector3 bornDir,
                                     int npcTypeId, int belongPoint, long nextBornTimeCfgMillis) {
        long objGuid = session.nextSummonObjGuid();
        if (objGuid <= 0 || npcTypeId <= 0 || belongPoint <= 0) {
            return;
        }
        Position spawnBornPos = bornPos != null ? bornPos : new Position(0, 0, 0);
        Vector3 spawnBornDir = bornDir != null ? bornDir : new Vector3(1, 0, -0.1);

        NPC npc = new NPC(
                objGuid,
                npcTypeId,
                npcName,
                GameObjectCamp.CAMP_3,  // 对齐 C++ 的 eGOCamp_3
                1000,
                0,
                30,
                10,
                4
        ) {
            @Override
            protected void processAI(long currentTime, long deltaTime) {
            }
        };
        npc.setObjectType(GameObjectType.MONSTER);

        Position fixed = session.resetPos(new Position(spawnBornPos.getX(), spawnBornPos.getY(), spawnBornPos.getZ()), objGuid, true, true, 8);
        Position spawnPos = fixed != null ? fixed : spawnBornPos;
        npc.setPosition(spawnPos);
        npc.setDirection(spawnBornDir);

        npc.setWmBornPos(spawnPos);
        npc.setBelongPoint(belongPoint);
        registerWildMonsterBornInfo(belongPoint, npcTypeId, nextBornTimeCfgMillis);

        session.registerUnit(npc);

        var ai = npc.getAiController();
        if (ai != null) {
            Position wmBornPos = npc.getWmBornPos();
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
        wildMonsterBornInfos.compute(pointId, (pid, old) -> {
            WildMonsterBornInfo info = old != null ? old : new WildMonsterBornInfo();
            info.nextBornTimeCfgMillis = Math.max(0, nextBornTimeCfgMillis);
            info.nextBornTimeMillis = 0;
            info.aliveMonsterTypeIds.add(monsterTypeId);
            return info;
        });
    }

    private static GameObjectCamp toGuideCamp(int campId) {
        if (campId == -1) {
            return GameObjectCamp.ALL_ENEMY; // 对齐 C++ 的 eGOCamp_AllEnemy = -1
        }
        return GameObjectCamp.fromCode(campId);
    }

    private static final class GuideBornSoldierState {
        private final GuideBornNpcConfigManager.GuideBornNpcCfg cfg;
        private int cursor;
        private long nextBornTimeMillis;

        private GuideBornSoldierState(GuideBornNpcConfigManager.GuideBornNpcCfg cfg, long nowMillis) {
            this.cfg = cfg;
            this.cursor = 0;
            this.nextBornTimeMillis = nowMillis;
        }
    }

    private static final class AltarBornSoldierState {
        private final int altarId;
        private final AltarBornNpcConfigManager.AltarBornNpcCfg cfg;
        private int monsterTypeId;
        private int campId;
        private long nextBornTimeMillis;

        private int aliveBornNum;

        private AltarBornSoldierState(int altarId,
                                      AltarBornNpcConfigManager.AltarBornNpcCfg cfg,
                                      int monsterTypeId,
                                      int campId,
                                      long nextBornTimeMillis) {
            this.altarId = altarId;
            this.cfg = cfg;
            this.monsterTypeId = monsterTypeId;
            this.campId = campId;
            this.nextBornTimeMillis = nextBornTimeMillis;
            this.aliveBornNum = 0;
        }
    }

    private static final class WildMonsterBornInfo {
        private long nextBornTimeCfgMillis;
        private long nextBornTimeMillis;
        private final Set<Integer> aliveMonsterTypeIds = new HashSet<>();
    }

    private static final class CommonWildMonsterSpawnPoint {
        private final int pointId;
        private final int level;
        private final List<Integer> npcTypeIds;
        private final int num;
        private final boolean random;
        private final Position bornPos;
        private final Vector3 bornDir;
        private final long refreshTimeMillis;

        private CommonWildMonsterSpawnPoint(int pointId, int level, List<Integer> npcTypeIds, int num, boolean random,
                                            Position bornPos, Vector3 bornDir, long refreshTimeMillis) {
            this.pointId = pointId;
            this.level = level;
            this.npcTypeIds = npcTypeIds;
            this.num = num;
            this.random = random;
            this.bornPos = bornPos;
            this.bornDir = bornDir;
            this.refreshTimeMillis = refreshTimeMillis;
        }
    }

    /**
     * 超级兵出兵状态（对齐 C++ `SSSolderSev` 超级兵出兵标记）。
     * 当祭坛被摧毁后，记录对应的兵线路径和已摧毁的祭坛信息。
     */
    private static final class SuperSolderState {
        final int pathId;
        /** 已摧毁的祭坛 objGuid 列表。 */
        final Set<Integer> brokenAltarObjGuids = new HashSet<>();
        /** 已摧毁的祭坛索引列表（对齐 C++ `tAltarIdx`）。 */
        final Set<Integer> brokenAltarIdx = new HashSet<>();
        /** 标记时间。 */
        final long markTimeMillis;

        SuperSolderState(int pathId, int firstAltarObjGuid, List<Integer> firstAltarIdx, long markTimeMillis) {
            this.pathId = pathId;
            this.brokenAltarObjGuids.add(firstAltarObjGuid);
            if (firstAltarIdx != null) {
                this.brokenAltarIdx.addAll(firstAltarIdx);
            }
            this.markTimeMillis = markTimeMillis;
        }

        void addBrokenAltar(int altarObjGuid, List<Integer> altarIdx) {
            this.brokenAltarObjGuids.add(altarObjGuid);
            if (altarIdx != null) {
                this.brokenAltarIdx.addAll(altarIdx);
            }
        }
    }
}
