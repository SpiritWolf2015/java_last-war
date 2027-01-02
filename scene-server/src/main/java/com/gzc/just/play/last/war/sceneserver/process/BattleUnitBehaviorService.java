package com.gzc.just.play.last.war.sceneserver.process;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiState;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServiceAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.NpcAccess;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.HeroConsts;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NpcAiKind;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessHeroQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessWorldPointQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessWorldPointWriteDao;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;

/**
 * 单位非战斗行为服务：承接 GameObject / GameUnit / Hero / NPC 贫血化迁出的逻辑。
 *
 * <p>覆盖生命周期激活、受击记录、成长 / 经济 / 战绩 / 道具槽 / 狂暴、机器人 AI 与 NPC 行为。
 * 无状态，由本场 BattleSession 持有，调用方经 BattleUnitBehaviorAccess 窄接口访问；
 * 方法体与迁移前逐句对齐，仅把隐式 this 换成显式 unit，状态读写经 pojo 的访问器完成。
 * 首参统一为 GameUnit，Hero / NPC 专属逻辑在方法内按类型强转。
 */
@BattleScope
public class BattleUnitBehaviorService implements ProcessService, ProcessUnitBehaviorAccess {

    /** 英雄贫血化业务能力，由编译期图注入。 */
    private final HeroServiceAccess heroServiceAccess;

    /** 战斗内值对象构造能力，由编译期图注入。 */
    private final BattleValueFactoryAccess battleValueFactoryAccess;

    /** 单位运行态具名写入窄接口，由编译期图注入。 */
    private final GameUnitWriteAccess gameUnitWriteAccess;

    /** 单位运行态具名更新窄接口，由编译期图注入。 */
    private final GameUnitTableAccess gameUnitTableAccess;

    /** 单位运行态查询窄接口，由编译期图注入。 */
    private final GameUnitQueryAccess gameUnitQueryAccess;

    /** Hero pojo 的 dao 具名查询入口，由编译期图注入。 */
    private final ProcessHeroQueryDao processHeroQueryDao;

    /** GameUnit 运行态查询 dao，由编译期图注入。 */
    private final ProcessGameUnitQueryDao processGameUnitQueryDao;

    /** NPC 就近业务规则窄接口，由编译期图注入。 */
    private final NpcAccess npcAccess;

    /** 战斗内 pojo 只读查询窄接口，由编译期图注入。 */
    private final BattlePojoAccess battlePojoAccess;

    @Inject
    public BattleUnitBehaviorService(NpcAiKindService npcAiKindService,
        ProcessNpcQueryDao processNpcQueryDao,
        ProcessWorldPointQueryDao processWorldPointQueryDao,
        ProcessWorldPointWriteDao processWorldPointWriteDao,
        BattlePojoAccess battlePojoAccess,
        NpcAccess npcAccess,
        ProcessGameUnitQueryDao processGameUnitQueryDao,
        ProcessHeroQueryDao processHeroQueryDao,
        GameUnitQueryAccess gameUnitQueryAccess, GameUnitTableAccess gameUnitTableAccess,
        GameUnitWriteAccess gameUnitWriteAccess, BattleValueFactoryAccess battleValueFactoryAccess,
        HeroServiceAccess heroServiceAccess) {
        this.heroServiceAccess = heroServiceAccess;

        this.battleValueFactoryAccess = battleValueFactoryAccess;

        this.gameUnitWriteAccess = gameUnitWriteAccess;
        this.gameUnitTableAccess = gameUnitTableAccess;
        this.gameUnitQueryAccess = gameUnitQueryAccess;
        this.processHeroQueryDao = processHeroQueryDao;
        this.processGameUnitQueryDao = processGameUnitQueryDao;
        this.npcAccess = npcAccess;
        this.battlePojoAccess = battlePojoAccess;
        this.npcAiKindService = npcAiKindService;
        this.processNpcQueryDao = processNpcQueryDao;
        this.processWorldPointQueryDao = processWorldPointQueryDao;
        this.processWorldPointWriteDao = processWorldPointWriteDao;
    }

    private final ProcessNpcQueryDao processNpcQueryDao;

    private final ProcessWorldPointQueryDao processWorldPointQueryDao;

    private final ProcessWorldPointWriteDao processWorldPointWriteDao;

    private final NpcAiKindService npcAiKindService;

    /** 本场战斗能力域 service，由装配期后置 bind 提供，避免与 combat 形成编译期环。 */
    private BattleUnitCombatService combatService;

    /** 本场移动能力域 service，由装配期后置 bind 提供，避免与 combat 形成编译期环。 */
    private BattleUnitMovementService movementService;

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleUnitBehaviorService.class);

    /** 装配期绑定本场战斗能力域 service，供无 session 单位的同族路由回退。 */
    public void bindCombatService(BattleUnitCombatService combatService) {
        this.combatService = combatService;
    }

    /** 装配期绑定本场移动能力域 service，供无 session 单位的同族路由回退。 */
    public void bindMovementService(BattleUnitMovementService movementService) {
        this.movementService = movementService;
    }

    @Override
    public void activate(GameUnit unit) {
        processGameUnitQueryDao.updateActive(unit, true);
        processGameUnitQueryDao.updateLastUpdateTime(unit, System.currentTimeMillis());
    }

    @Override
    public void deactivate(GameUnit unit) {
        processGameUnitQueryDao.updateActive(unit, false);
        processGameUnitQueryDao.updateLastUpdateTime(unit, System.currentTimeMillis());
    }

    @Override
    public void recordDamageTakenForRobotAi(GameUnit unit, int actualDamage, GameUnit attacker, long nowMillis) {
        if (actualDamage <= 0) {
            return;
        }
        if (nowMillis <= 0) {
            nowMillis = System.currentTimeMillis();
        }
        int sourceType = classifyHurtSourceType(attacker);
        long attackerGuid = (attacker != null) ? Math.max(0L, processGameUnitQueryDao.queryObjectId(attacker)) : 0L;
        int pos = processGameUnitQueryDao.queryHurtRecordPos(unit);
        gameUnitTableAccess.updateHurtRecordPos(unit, pos + 1);
        int idx = pos & (processGameUnitQueryDao.queryHurtTimesMillis(unit).length - 1);
        processGameUnitQueryDao.queryHurtTimesMillis(unit)[idx] = nowMillis;
        processGameUnitQueryDao.queryHurtAmounts(unit)[idx] = actualDamage;
        processGameUnitQueryDao.queryHurtSourceTypes(unit)[idx] = sourceType;
        processGameUnitQueryDao.queryHurtAttackerObjGuids(unit)[idx] = attackerGuid;
    }

    @Override
    public void clearRecentDamageTakenRecords(GameUnit unit) {
        Arrays.fill(processGameUnitQueryDao.queryHurtTimesMillis(unit), 0L);
        Arrays.fill(processGameUnitQueryDao.queryHurtAmounts(unit), 0);
        Arrays.fill(processGameUnitQueryDao.queryHurtSourceTypes(unit), 0);
        Arrays.fill(processGameUnitQueryDao.queryHurtAttackerObjGuids(unit), 0L);
        gameUnitTableAccess.updateHurtRecordPos(unit, 0);
    }

    @Override
    public void clearSkillSyncState(GameUnit unit) {
        gameUnitWriteAccess.setSkillSyncState(unit, SkillState.FREE, 0, 0);
    }

    @Override
    public void gainExperience(GameUnit unit, long amount) {
        Hero hero = (Hero) unit;
        if (processHeroQueryDao.queryDead(hero) || processHeroQueryDao.queryOffline(hero)) {
            return;
        }
        processHeroQueryDao.updateExperience(hero, processHeroQueryDao.queryExperience(hero) + amount);
        LOGGER.debug("Hero {} gained {} exp, current exp {}/{}",
            processHeroQueryDao.queryUserId(hero), amount, processHeroQueryDao.queryExperience(hero),
            processHeroQueryDao.queryNextLevelExp(hero));
        while (processHeroQueryDao.queryExperience(hero) >= processHeroQueryDao.queryNextLevelExp(hero)) {
            levelUp(unit);
        }
    }

    @Override
    public void levelUp(GameUnit unit) {
        Hero hero = (Hero) unit;
        processHeroQueryDao.updateLevel(hero, processHeroQueryDao.queryLevel(hero) + 1);
        processHeroQueryDao.updateExperience(hero,
            processHeroQueryDao.queryExperience(hero) - processHeroQueryDao.queryNextLevelExp(hero));
        processHeroQueryDao.updateNextLevelExp(hero, (long) (processHeroQueryDao.queryNextLevelExp(hero) * 1.2));
        gameUnitTableAccess.updateMaxHealth(hero, (int) (processHeroQueryDao.queryMaxHealth(hero) * 1.1));
        gameUnitTableAccess.updateMaxMana(hero, (int) (processHeroQueryDao.queryMaxMana(hero) * 1.1));
        gameUnitTableAccess.updateAttack(hero, processHeroQueryDao.queryAttack(hero) * 1.05);
        gameUnitTableAccess.updateDefense(hero, processHeroQueryDao.queryDefense(hero) * 1.05);
        LOGGER.info("Hero {} leveled up to {}", processHeroQueryDao.queryUserId(hero),
            processHeroQueryDao.queryLevel(hero));
    }

    @Override
    public void gainGold(GameUnit unit, int amount) {
        Hero hero = (Hero) unit;
        if (processHeroQueryDao.queryDead(hero)) {
            return;
        }
        processHeroQueryDao.updateGold(hero, processHeroQueryDao.queryGold(hero) + amount);
        LOGGER.debug("Hero {} gained {} gold, current gold {}", processHeroQueryDao.queryUserId(hero), amount,
            processHeroQueryDao.queryGold(hero));
    }

    @Override
    public boolean spendGold(GameUnit unit, int amount) {
        Hero hero = (Hero) unit;
        if (amount < 0) {
            return false;
        }
        if (processHeroQueryDao.queryGold(hero) < amount) {
            LOGGER.warn("Hero {} gold insufficient: need {}, current {}", processHeroQueryDao.queryUserId(hero), amount,
                processHeroQueryDao.queryGold(hero));
            return false;
        }
        processHeroQueryDao.updateGold(hero, processHeroQueryDao.queryGold(hero) - amount);
        processHeroQueryDao.updateGoldSpent(hero, processHeroQueryDao.queryGoldSpent(hero) + amount);
        LOGGER.debug("Hero {} spent {} gold, remaining {}", processHeroQueryDao.queryUserId(hero), amount,
            processHeroQueryDao.queryGold(hero));
        return true;
    }

    @Override
    public void applyBuyRebornSuccess(GameUnit unit, int cost) {
        Hero hero = (Hero) unit;
        if (cost <= 0 || processHeroQueryDao.queryHeroRebornTimes(hero) <= 0) {
            return;
        }
        processHeroQueryDao.updateDiamondUsed(hero, processHeroQueryDao.queryDiamondUsed(hero) + cost);
        processHeroQueryDao.updateHeroRebornTimes(hero,
            Math.max(0, processHeroQueryDao.queryHeroRebornTimes(hero) - 1));
        processHeroQueryDao.updateBuyRebornTimes(hero, processHeroQueryDao.queryBuyRebornTimes(hero) + 1);
    }

    @Override
    public void addKillNPC(GameUnit unit) {
        Hero hero = (Hero) unit;
        processHeroQueryDao.updateKillNPC(hero, processHeroQueryDao.queryKillNPC(hero) + 1);
    }

    @Override
    public void addKillStreak(GameUnit unit) {
        Hero hero = (Hero) unit;
        processHeroQueryDao.updateKillStreak(hero, processHeroQueryDao.queryKillStreak(hero) + 1);
        if (processHeroQueryDao.queryKillStreak(hero) > processHeroQueryDao.queryMaxKillStreak(hero)) {
            processHeroQueryDao.updateMaxKillStreak(hero, processHeroQueryDao.queryKillStreak(hero));
        }
        LOGGER.debug("Hero {} kill streak: {}", processHeroQueryDao.queryUserId(hero),
            processHeroQueryDao.queryKillStreak(hero));
    }

    @Override
    public void resetKillStreak(GameUnit unit) {
        Hero hero = (Hero) unit;
        if (processHeroQueryDao.queryKillStreak(hero) > 0) {
            LOGGER.debug("Hero {} kill streak reset, final streak: {}", processHeroQueryDao.queryUserId(hero),
                processHeroQueryDao.queryKillStreak(hero));
        }
        processHeroQueryDao.updateKillStreak(hero, 0);
    }

    @Override
    public void addAssist(GameUnit unit) {
        Hero hero = (Hero) unit;
        processHeroQueryDao.updateAssistCount(hero, processHeroQueryDao.queryAssistCount(hero) + 1);
        LOGGER.debug("Hero {} assist count: {}", processHeroQueryDao.queryUserId(hero),
            processHeroQueryDao.queryAssistCount(hero));
    }

    @Override
    public void selectHero(GameUnit unit) {
        Hero hero = (Hero) unit;
        processHeroQueryDao.updateHeroChoosed(hero, true);
        LOGGER.info("Hero {} selected", processHeroQueryDao.queryUserId(hero));
    }

    @Override
    public void completeLoading(GameUnit unit) {
        Hero hero = (Hero) unit;
        processHeroQueryDao.updateLoadComplete(hero, true);
        LOGGER.info("Hero {} load complete", processHeroQueryDao.queryUserId(hero));
    }

    @Override
    public double calculateBattlePower(GameUnit unit) {
        Hero hero = (Hero) unit;
        double power = 0;
        power += processHeroQueryDao.queryMaxHealth(hero) * 0.1;
        power += processHeroQueryDao.queryMaxMana(hero) * 0.05;
        power += processHeroQueryDao.queryAttack(hero) * 2.0;
        power += processHeroQueryDao.queryDefense(hero) * 1.5;
        power += gameUnitQueryAccess.getSpeed(hero) * 1.0;
        power += processHeroQueryDao.queryLevel(hero) * 10;
        power += processHeroQueryDao.queryGoldSpent(hero) * 0.5;
        processHeroQueryDao.updateBattlePower(hero, power);
        return power;
    }

    @Override
    public void reviveHero(GameUnit unit, int healthPercent) {
        Hero hero = (Hero) unit;
        BattleUnitAccessRouting.combatAccess(unit, combatService).revive(unit, healthPercent);
        processHeroQueryDao.updateKillStreak(hero, 0);
    }

    @Override
    public void clearGoodsSlot(GameUnit unit, int pos) {
        Hero hero = (Hero) unit;
        if (pos < 0 || pos >= processHeroQueryDao.queryGoodsTypeIds(hero).length) {
            return;
        }
        processHeroQueryDao.queryGoodsTypeIds(hero)[pos] = 0;
        processHeroQueryDao.queryGoodsSkillIds(hero)[pos] = 0;
        processHeroQueryDao.queryGoodsCounts(hero)[pos] = 0;
        processHeroQueryDao.queryGoodsSpecialFlags(hero)[pos] = HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL;
        processHeroQueryDao.queryGoodsComposedFlags(hero)[pos] = false;
        processHeroQueryDao.queryGoodsStates(hero)[pos] = HeroConsts.GOODS_STATE_FREE;
        processHeroQueryDao.queryGoodsStateBeginTimeMillis(hero)[pos] = 0L;
    }

    @Override
    public void bindGoodsPassiveUniqueId(GameUnit unit, int passiveSkillId, long uniqueId) {
        if (passiveSkillId <= 0 || uniqueId <= 0) {
            return;
        }
        ((Hero) unit).getGoodsPassiveUniqueIds().put(passiveSkillId, uniqueId);
    }

    @Override
    public long unbindGoodsPassiveUniqueId(GameUnit unit, int passiveSkillId) {
        if (passiveSkillId <= 0) {
            return 0L;
        }
        Long removed = ((Hero) unit).getGoodsPassiveUniqueIds().remove(passiveSkillId);
        return removed != null ? removed : 0L;
    }

    @Override
    public void resetGoodsStateAt(GameUnit unit, int pos) {
        heroServiceAccess.setGoodsStateAt((Hero) unit, pos, HeroConsts.GOODS_STATE_FREE, 0L);
    }

    @Override
    public void swapGoodsSlots(GameUnit unit, int fromPos, int toPos) {
        Hero hero = (Hero) unit;
        if (fromPos < 0 || fromPos >= processHeroQueryDao.queryGoodsTypeIds(hero).length
            || toPos < 0 || toPos >= processHeroQueryDao.queryGoodsTypeIds(hero).length || fromPos == toPos) {
            return;
        }
        int[] typeIds = processHeroQueryDao.queryGoodsTypeIds(hero);
        int tmpTypeId = typeIds[fromPos];
        typeIds[fromPos] = typeIds[toPos];
        typeIds[toPos] = tmpTypeId;
        int[] skillIds = processHeroQueryDao.queryGoodsSkillIds(hero);
        int tmpSkillId = skillIds[fromPos];
        skillIds[fromPos] = skillIds[toPos];
        skillIds[toPos] = tmpSkillId;
        int[] counts = processHeroQueryDao.queryGoodsCounts(hero);
        int tmpCount = counts[fromPos];
        counts[fromPos] = counts[toPos];
        counts[toPos] = tmpCount;
        int[] specialFlags = processHeroQueryDao.queryGoodsSpecialFlags(hero);
        int tmpSpecialFlag = specialFlags[fromPos];
        specialFlags[fromPos] = specialFlags[toPos];
        specialFlags[toPos] = tmpSpecialFlag;
        boolean[] composedFlags = processHeroQueryDao.queryGoodsComposedFlags(hero);
        boolean tmpComposed = composedFlags[fromPos];
        composedFlags[fromPos] = composedFlags[toPos];
        composedFlags[toPos] = tmpComposed;
        int[] states = processHeroQueryDao.queryGoodsStates(hero);
        int tmpState = states[fromPos];
        states[fromPos] = states[toPos];
        states[toPos] = tmpState;
        long[] beginTimes = processHeroQueryDao.queryGoodsStateBeginTimeMillis(hero);
        long tmpBegin = beginTimes[fromPos];
        beginTimes[fromPos] = beginTimes[toPos];
        beginTimes[toPos] = tmpBegin;
    }

    @Override
    public void resetFuryOnEnterBattle(GameUnit unit) {
        Hero hero = (Hero) unit;
        processHeroQueryDao.updateFuryRuntimeInitialized(hero, true);
        processHeroQueryDao.updateFuryValue(hero, 0);
        heroServiceAccess.setFuryState(hero, HeroConsts.FURY_STATE_NULL);
        processHeroQueryDao.updateFuryRunStartTimeMillis(hero, 0L);
        clearSkillSyncState(unit);
    }

    @Override
    public boolean tryEnterFuryRunState(GameUnit unit) {
        return tryEnterFuryRunState(unit, System.currentTimeMillis());
    }

    @Override
    public boolean tryEnterFuryRunState(GameUnit unit, long currentTime) {
        Hero hero = (Hero) unit;
        if (processHeroQueryDao.queryDead(hero) || heroServiceAccess.isFuryRunState(hero)
            || !heroServiceAccess.hasFullFuryValue(hero)) {
            return false;
        }
        processHeroQueryDao.updateFuryRuntimeInitialized(hero, true);
        heroServiceAccess.setFuryState(hero, HeroConsts.FURY_STATE_RUN);
        processHeroQueryDao.updateFuryValue(hero, 0);
        processHeroQueryDao.updateFuryRunStartTimeMillis(hero,
            currentTime > 0L ? currentTime : System.currentTimeMillis());
        clearSkillSyncState(unit);
        return true;
    }

    @Override
    public boolean checkFuryRunTimeout(GameUnit unit, long currentTime) {
        Hero hero = (Hero) unit;
        if (!heroServiceAccess.isFuryRunState(hero)) {
            return false;
        }
        long now = currentTime > 0L ? currentTime : System.currentTimeMillis();
        if (processHeroQueryDao.queryFuryRunStartTimeMillis(hero) <= 0L) {
            processHeroQueryDao.updateFuryRunStartTimeMillis(hero, now);
            return false;
        }
        if (now - processHeroQueryDao.queryFuryRunStartTimeMillis(hero) < HeroConsts.FURY_RUN_DURATION_MS) {
            return false;
        }
        processHeroQueryDao.updateFuryRuntimeInitialized(hero, true);
        processHeroQueryDao.updateFuryValue(hero, 0);
        heroServiceAccess.setFuryState(hero, HeroConsts.FURY_STATE_NULL);
        processHeroQueryDao.updateFuryRunStartTimeMillis(hero, 0L);
        resetSelfSkillCooldowns(unit);
        return true;
    }

    /** 重置自身技能冷却，对齐迁移前 Hero.resetSelfSkillCooldowns。 */
    private void resetSelfSkillCooldowns(GameUnit unit) {
        BattleUnitSpaceLookup session = processGameUnitQueryDao.queryBattleSession(unit);
        if (session == null) {
            return;
        }
        UnitSkillManagerAccess skillManager = session.getSkillManager(processGameUnitQueryDao.queryObjectId(unit));
        if (skillManager != null) {
            skillManager.resetAllCooldowns();
        }
    }

    @Override
    public void demoteRobotAi(GameUnit unit) {
        Hero hero = (Hero) unit;
        if (battlePojoAccess.getHeroAi(hero) instanceof HeroRobotAiState) {
            processHeroQueryDao.updateHeroAi(hero, battleValueFactoryAccess.heroAiState(hero));
        }
    }

    @Override
    public HeroRobotAiState ensureRobotAi(GameUnit unit) {
        Hero hero = (Hero) unit;
        if (!(battlePojoAccess.getHeroAi(hero) instanceof HeroRobotAiState)) {
            processHeroQueryDao.updateHeroAi(hero, new HeroRobotAiState(hero));
        }
        return (HeroRobotAiState) battlePojoAccess.getHeroAi(hero);
    }

    @Override
    public void clearHoldNpcState(GameUnit unit) {
        npcAccess.setHoldNpcState((NPC) unit, false, 0, 0L);
    }

    @Override
    public void applyOccupyPathMoveIfNeeded(GameUnit unit) {
        NPC npc = (NPC) unit;
        if (npcAccess.getOccupyPath(npc) == null || npcAccess.getOccupyPath(npc).isEmpty()) {
            return;
        }
        List<WorldPoint> waypoints = new ArrayList<>(npcAccess.getOccupyPath(npc).size());
        for (Position p : npcAccess.getOccupyPath(npc)) {
            if (p == null) {
                continue;
            }
            waypoints.add(processWorldPointWriteDao.create(battlePojoAccess.getX(p), battlePojoAccess.getZ(p)));
        }
        if (waypoints.isEmpty()) {
            return;
        }
        WorldPoint target = waypoints.get(waypoints.size() - 1);
        BattleUnitAccessRouting.movementAccess(unit, movementService).moveToPositionWithPath(unit, waypoints,
            processWorldPointQueryDao.queryX(target), processWorldPointQueryDao.queryZ(target),
            Math.max(0.1, gameUnitQueryAccess.getMoveSpeed(unit)));
    }

    @Override
    public void onDeath(GameUnit unit) {
        NPC npc = (NPC) unit;
        LOGGER.info("NPC {} died: npcId={}, npcName={}",
            processGameUnitQueryDao.queryObjectId(unit), processNpcQueryDao.queryNpcTypeId(npc),
            processNpcQueryDao.queryNpcName(npc));
    }

    @Override
    public NpcAiKind resolveAiKind(GameUnit unit) {
        return npcAiKindService.resolveAiKind(unit);
    }

    @Override
    public void enableAI(GameUnit unit) {
        ((NPC) unit).setHasAI(true);
        LOGGER.info("NPC {} AI enabled", processGameUnitQueryDao.queryObjectId(unit));
    }

    @Override
    public void disableAI(GameUnit unit) {
        ((NPC) unit).setHasAI(false);
        LOGGER.info("NPC {} AI disabled", processGameUnitQueryDao.queryObjectId(unit));
    }

    @Override
    public int classifyHurtSourceType(GameUnit attacker) {
        if (attacker == null) {
            return 1;
        }
        if (npcAiKindService.isSoldier(attacker)) {
            return 2;
        }
        if (gameUnitQueryAccess.isHero(attacker)) {
            return 3;
        }
        if (processGameUnitQueryDao.queryObjectType(attacker) == GameObjectType.BUILDING) {
            return 4;
        }
        return 1;
    }

    @Override
    public int sumDamageTakenForRobotAi(GameUnit unit, long windowMs, int sourceFilter, long nowMillis) {
        if (windowMs < 0) {
            windowMs = 0;
        }
        if (nowMillis <= 0) {
            nowMillis = System.currentTimeMillis();
        }
        long from = nowMillis - windowMs;
        int sum = 0;
        for (int i = 0; i < processGameUnitQueryDao.queryHurtTimesMillis(unit).length; i++) {
            long t = processGameUnitQueryDao.queryHurtTimesMillis(unit)[i];
            if (t <= 0 || t < from || t > nowMillis) {
                continue;
            }
            int st = processGameUnitQueryDao.queryHurtSourceTypes(unit)[i];
            if (sourceFilter != 1 && st != sourceFilter) {
                continue;
            }
            int v = processGameUnitQueryDao.queryHurtAmounts(unit)[i];
            if (v > 0) {
                sum += v;
            }
        }
        return sum;
    }

    @Override
    public Set<Long> getRecentHeroAttackerObjGuidsForRobotAi(GameUnit unit, long windowMs, long nowMillis) {
        if (windowMs < 0) {
            windowMs = 0;
        }
        if (nowMillis <= 0) {
            nowMillis = System.currentTimeMillis();
        }
        long from = nowMillis - windowMs;
        Set<Long> result = new HashSet<>();
        for (int i = 0; i < processGameUnitQueryDao.queryHurtTimesMillis(unit).length; i++) {
            long t = processGameUnitQueryDao.queryHurtTimesMillis(unit)[i];
            if (t <= 0 || t < from || t > nowMillis) {
                continue;
            }
            if (processGameUnitQueryDao.queryHurtSourceTypes(unit)[i] != 3) {
                continue;
            }
            long guid = processGameUnitQueryDao.queryHurtAttackerObjGuids(unit)[i];
            if (guid > 0) {
                result.add(guid);
            }
        }
        return result;
    }

    @Override
    public Set<Long> getRecentAttackerObjGuidsForAssist(GameUnit unit, long windowMs, long nowMillis) {
        if (windowMs < 0) {
            windowMs = 0;
        }
        if (nowMillis <= 0) {
            nowMillis = System.currentTimeMillis();
        }
        long from = nowMillis - windowMs;
        Set<Long> result = new HashSet<>();
        for (int i = 0; i < processGameUnitQueryDao.queryHurtTimesMillis(unit).length; i++) {
            long t = processGameUnitQueryDao.queryHurtTimesMillis(unit)[i];
            if (t <= 0 || t < from || t > nowMillis) {
                continue;
            }
            long guid = processGameUnitQueryDao.queryHurtAttackerObjGuids(unit)[i];
            if (guid > 0) {
                result.add(guid);
            }
        }
        return result;
    }
}
