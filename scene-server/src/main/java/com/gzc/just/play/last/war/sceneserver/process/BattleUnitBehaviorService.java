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
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitBehaviorAccess;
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
public class BattleUnitBehaviorService implements ProcessService, BattleUnitBehaviorAccess {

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
        processGameUnitQueryDao.setActive(unit, true);
        processGameUnitQueryDao.setLastUpdateTime(unit, System.currentTimeMillis());
    }

    @Override
    public void deactivate(GameUnit unit) {
        processGameUnitQueryDao.setActive(unit, false);
        processGameUnitQueryDao.setLastUpdateTime(unit, System.currentTimeMillis());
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
        long attackerGuid = (attacker != null) ? Math.max(0L, processGameUnitQueryDao.getObjectId(attacker)) : 0L;
        int pos = processGameUnitQueryDao.getHurtRecordPos(unit);
        gameUnitTableAccess.updateHurtRecordPos(unit, pos + 1);
        int idx = pos & (processGameUnitQueryDao.getHurtTimesMillis(unit).length - 1);
        processGameUnitQueryDao.getHurtTimesMillis(unit)[idx] = nowMillis;
        processGameUnitQueryDao.getHurtAmounts(unit)[idx] = actualDamage;
        processGameUnitQueryDao.getHurtSourceTypes(unit)[idx] = sourceType;
        processGameUnitQueryDao.getHurtAttackerObjGuids(unit)[idx] = attackerGuid;
    }

    @Override
    public void clearRecentDamageTakenRecords(GameUnit unit) {
        Arrays.fill(processGameUnitQueryDao.getHurtTimesMillis(unit), 0L);
        Arrays.fill(processGameUnitQueryDao.getHurtAmounts(unit), 0);
        Arrays.fill(processGameUnitQueryDao.getHurtSourceTypes(unit), 0);
        Arrays.fill(processGameUnitQueryDao.getHurtAttackerObjGuids(unit), 0L);
        gameUnitTableAccess.updateHurtRecordPos(unit, 0);
    }

    @Override
    public void clearSkillSyncState(GameUnit unit) {
        gameUnitWriteAccess.setSkillSyncState(unit, SkillState.FREE, 0, 0);
    }

    @Override
    public void gainExperience(GameUnit unit, long amount) {
        Hero hero = (Hero) unit;
        if (hero.isDead() || hero.isOffline()) {
            return;
        }
        processHeroQueryDao.setExperience(hero, processHeroQueryDao.getExperience(hero) + amount);
        LOGGER.debug("Hero {} gained {} exp, current exp {}/{}",
            processHeroQueryDao.getUserId(hero), amount, processHeroQueryDao.getExperience(hero),
            processHeroQueryDao.getNextLevelExp(hero));
        while (processHeroQueryDao.getExperience(hero) >= processHeroQueryDao.getNextLevelExp(hero)) {
            levelUp(unit);
        }
    }

    @Override
    public void levelUp(GameUnit unit) {
        Hero hero = (Hero) unit;
        processHeroQueryDao.setLevel(hero, processHeroQueryDao.getLevel(hero) + 1);
        processHeroQueryDao.setExperience(hero,
            processHeroQueryDao.getExperience(hero) - processHeroQueryDao.getNextLevelExp(hero));
        processHeroQueryDao.setNextLevelExp(hero, (long) (processHeroQueryDao.getNextLevelExp(hero) * 1.2));
        gameUnitTableAccess.updateMaxHealth(hero, (int) (processHeroQueryDao.getMaxHealth(hero) * 1.1));
        gameUnitTableAccess.updateMaxMana(hero, (int) (processHeroQueryDao.getMaxMana(hero) * 1.1));
        gameUnitTableAccess.updateAttack(hero, processHeroQueryDao.getAttack(hero) * 1.05);
        gameUnitTableAccess.updateDefense(hero, processHeroQueryDao.getDefense(hero) * 1.05);
        LOGGER.info("Hero {} leveled up to {}", processHeroQueryDao.getUserId(hero),
            processHeroQueryDao.getLevel(hero));
    }

    @Override
    public void gainGold(GameUnit unit, int amount) {
        Hero hero = (Hero) unit;
        if (hero.isDead()) {
            return;
        }
        processHeroQueryDao.setGold(hero, processHeroQueryDao.getGold(hero) + amount);
        LOGGER.debug("Hero {} gained {} gold, current gold {}", processHeroQueryDao.getUserId(hero), amount,
            processHeroQueryDao.getGold(hero));
    }

    @Override
    public boolean spendGold(GameUnit unit, int amount) {
        Hero hero = (Hero) unit;
        if (amount < 0) {
            return false;
        }
        if (processHeroQueryDao.getGold(hero) < amount) {
            LOGGER.warn("Hero {} gold insufficient: need {}, current {}", processHeroQueryDao.getUserId(hero), amount,
                processHeroQueryDao.getGold(hero));
            return false;
        }
        processHeroQueryDao.setGold(hero, processHeroQueryDao.getGold(hero) - amount);
        processHeroQueryDao.setGoldSpent(hero, processHeroQueryDao.getGoldSpent(hero) + amount);
        LOGGER.debug("Hero {} spent {} gold, remaining {}", processHeroQueryDao.getUserId(hero), amount,
            processHeroQueryDao.getGold(hero));
        return true;
    }

    @Override
    public void applyBuyRebornSuccess(GameUnit unit, int cost) {
        Hero hero = (Hero) unit;
        if (cost <= 0 || processHeroQueryDao.getHeroRebornTimes(hero) <= 0) {
            return;
        }
        processHeroQueryDao.setDiamondUsed(hero, processHeroQueryDao.getDiamondUsed(hero) + cost);
        processHeroQueryDao.setHeroRebornTimes(hero, Math.max(0, processHeroQueryDao.getHeroRebornTimes(hero) - 1));
        processHeroQueryDao.setBuyRebornTimes(hero, processHeroQueryDao.getBuyRebornTimes(hero) + 1);
    }

    @Override
    public void addKillNPC(GameUnit unit) {
        Hero hero = (Hero) unit;
        processHeroQueryDao.setKillNPC(hero, processHeroQueryDao.getKillNPC(hero) + 1);
    }

    @Override
    public void addKillStreak(GameUnit unit) {
        Hero hero = (Hero) unit;
        processHeroQueryDao.setKillStreak(hero, processHeroQueryDao.getKillStreak(hero) + 1);
        if (processHeroQueryDao.getKillStreak(hero) > processHeroQueryDao.getMaxKillStreak(hero)) {
            processHeroQueryDao.setMaxKillStreak(hero, processHeroQueryDao.getKillStreak(hero));
        }
        LOGGER.debug("Hero {} kill streak: {}", processHeroQueryDao.getUserId(hero),
            processHeroQueryDao.getKillStreak(hero));
    }

    @Override
    public void resetKillStreak(GameUnit unit) {
        Hero hero = (Hero) unit;
        if (processHeroQueryDao.getKillStreak(hero) > 0) {
            LOGGER.debug("Hero {} kill streak reset, final streak: {}", processHeroQueryDao.getUserId(hero),
                processHeroQueryDao.getKillStreak(hero));
        }
        processHeroQueryDao.setKillStreak(hero, 0);
    }

    @Override
    public void addAssist(GameUnit unit) {
        Hero hero = (Hero) unit;
        processHeroQueryDao.setAssistCount(hero, processHeroQueryDao.getAssistCount(hero) + 1);
        LOGGER.debug("Hero {} assist count: {}", processHeroQueryDao.getUserId(hero),
            processHeroQueryDao.getAssistCount(hero));
    }

    @Override
    public void selectHero(GameUnit unit) {
        Hero hero = (Hero) unit;
        processHeroQueryDao.setHeroChoosed(hero, true);
        LOGGER.info("Hero {} selected", processHeroQueryDao.getUserId(hero));
    }

    @Override
    public void completeLoading(GameUnit unit) {
        Hero hero = (Hero) unit;
        processHeroQueryDao.setLoadComplete(hero, true);
        LOGGER.info("Hero {} load complete", processHeroQueryDao.getUserId(hero));
    }

    @Override
    public double calculateBattlePower(GameUnit unit) {
        Hero hero = (Hero) unit;
        double power = 0;
        power += processHeroQueryDao.getMaxHealth(hero) * 0.1;
        power += processHeroQueryDao.getMaxMana(hero) * 0.05;
        power += processHeroQueryDao.getAttack(hero) * 2.0;
        power += processHeroQueryDao.getDefense(hero) * 1.5;
        power += gameUnitQueryAccess.getSpeed(hero) * 1.0;
        power += processHeroQueryDao.getLevel(hero) * 10;
        power += processHeroQueryDao.getGoldSpent(hero) * 0.5;
        processHeroQueryDao.setBattlePower(hero, power);
        return power;
    }

    @Override
    public void reviveHero(GameUnit unit, int healthPercent) {
        Hero hero = (Hero) unit;
        BattleUnitAccessRouting.combatAccess(unit, combatService).revive(unit, healthPercent);
        processHeroQueryDao.setKillStreak(hero, 0);
    }

    @Override
    public void clearGoodsSlot(GameUnit unit, int pos) {
        Hero hero = (Hero) unit;
        if (pos < 0 || pos >= processHeroQueryDao.getGoodsTypeIds(hero).length) {
            return;
        }
        processHeroQueryDao.getGoodsTypeIds(hero)[pos] = 0;
        processHeroQueryDao.getGoodsSkillIds(hero)[pos] = 0;
        processHeroQueryDao.getGoodsCounts(hero)[pos] = 0;
        processHeroQueryDao.getGoodsSpecialFlags(hero)[pos] = HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL;
        processHeroQueryDao.getGoodsComposedFlags(hero)[pos] = false;
        processHeroQueryDao.getGoodsStates(hero)[pos] = HeroConsts.GOODS_STATE_FREE;
        processHeroQueryDao.getGoodsStateBeginTimeMillis(hero)[pos] = 0L;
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
        if (fromPos < 0 || fromPos >= processHeroQueryDao.getGoodsTypeIds(hero).length
            || toPos < 0 || toPos >= processHeroQueryDao.getGoodsTypeIds(hero).length || fromPos == toPos) {
            return;
        }
        int[] typeIds = processHeroQueryDao.getGoodsTypeIds(hero);
        int tmpTypeId = typeIds[fromPos];
        typeIds[fromPos] = typeIds[toPos];
        typeIds[toPos] = tmpTypeId;
        int[] skillIds = processHeroQueryDao.getGoodsSkillIds(hero);
        int tmpSkillId = skillIds[fromPos];
        skillIds[fromPos] = skillIds[toPos];
        skillIds[toPos] = tmpSkillId;
        int[] counts = processHeroQueryDao.getGoodsCounts(hero);
        int tmpCount = counts[fromPos];
        counts[fromPos] = counts[toPos];
        counts[toPos] = tmpCount;
        int[] specialFlags = processHeroQueryDao.getGoodsSpecialFlags(hero);
        int tmpSpecialFlag = specialFlags[fromPos];
        specialFlags[fromPos] = specialFlags[toPos];
        specialFlags[toPos] = tmpSpecialFlag;
        boolean[] composedFlags = processHeroQueryDao.getGoodsComposedFlags(hero);
        boolean tmpComposed = composedFlags[fromPos];
        composedFlags[fromPos] = composedFlags[toPos];
        composedFlags[toPos] = tmpComposed;
        int[] states = processHeroQueryDao.getGoodsStates(hero);
        int tmpState = states[fromPos];
        states[fromPos] = states[toPos];
        states[toPos] = tmpState;
        long[] beginTimes = processHeroQueryDao.getGoodsStateBeginTimeMillis(hero);
        long tmpBegin = beginTimes[fromPos];
        beginTimes[fromPos] = beginTimes[toPos];
        beginTimes[toPos] = tmpBegin;
    }

    @Override
    public void resetFuryOnEnterBattle(GameUnit unit) {
        Hero hero = (Hero) unit;
        processHeroQueryDao.setFuryRuntimeInitialized(hero, true);
        processHeroQueryDao.setFuryValue(hero, 0);
        heroServiceAccess.setFuryState(hero, HeroConsts.FURY_STATE_NULL);
        processHeroQueryDao.setFuryRunStartTimeMillis(hero, 0L);
        clearSkillSyncState(unit);
    }

    @Override
    public boolean tryEnterFuryRunState(GameUnit unit) {
        return tryEnterFuryRunState(unit, System.currentTimeMillis());
    }

    @Override
    public boolean tryEnterFuryRunState(GameUnit unit, long currentTime) {
        Hero hero = (Hero) unit;
        if (hero.isDead() || heroServiceAccess.isFuryRunState(hero) || !heroServiceAccess.hasFullFuryValue(hero)) {
            return false;
        }
        processHeroQueryDao.setFuryRuntimeInitialized(hero, true);
        heroServiceAccess.setFuryState(hero, HeroConsts.FURY_STATE_RUN);
        processHeroQueryDao.setFuryValue(hero, 0);
        processHeroQueryDao.setFuryRunStartTimeMillis(hero,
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
        if (processHeroQueryDao.getFuryRunStartTimeMillis(hero) <= 0L) {
            processHeroQueryDao.setFuryRunStartTimeMillis(hero, now);
            return false;
        }
        if (now - processHeroQueryDao.getFuryRunStartTimeMillis(hero) < HeroConsts.FURY_RUN_DURATION_MS) {
            return false;
        }
        processHeroQueryDao.setFuryRuntimeInitialized(hero, true);
        processHeroQueryDao.setFuryValue(hero, 0);
        heroServiceAccess.setFuryState(hero, HeroConsts.FURY_STATE_NULL);
        processHeroQueryDao.setFuryRunStartTimeMillis(hero, 0L);
        resetSelfSkillCooldowns(unit);
        return true;
    }

    /** 重置自身技能冷却，对齐迁移前 Hero.resetSelfSkillCooldowns。 */
    private void resetSelfSkillCooldowns(GameUnit unit) {
        BattleUnitSpaceLookup session = processGameUnitQueryDao.getBattleSession(unit);
        if (session == null) {
            return;
        }
        SkillManager skillManager = session.getSkillManager(processGameUnitQueryDao.getObjectId(unit));
        if (skillManager != null) {
            skillManager.resetAllCooldowns();
        }
    }

    @Override
    public void demoteRobotAi(GameUnit unit) {
        Hero hero = (Hero) unit;
        if (battlePojoAccess.getHeroAi(hero) instanceof HeroRobotAiState) {
            processHeroQueryDao.setHeroAi(hero, battleValueFactoryAccess.heroAiState(hero));
        }
    }

    @Override
    public HeroRobotAiState ensureRobotAi(GameUnit unit) {
        Hero hero = (Hero) unit;
        if (!(battlePojoAccess.getHeroAi(hero) instanceof HeroRobotAiState)) {
            processHeroQueryDao.setHeroAi(hero, new HeroRobotAiState(hero));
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
            waypoints.add(processWorldPointWriteDao.create(p.getX(), p.getZ()));
        }
        if (waypoints.isEmpty()) {
            return;
        }
        WorldPoint target = waypoints.get(waypoints.size() - 1);
        BattleUnitAccessRouting.movementAccess(unit, movementService).moveToPositionWithPath(unit, waypoints,
            processWorldPointQueryDao.x(target), processWorldPointQueryDao.z(target),
            Math.max(0.1, gameUnitQueryAccess.getMoveSpeed(unit)));
    }

    @Override
    public void onDeath(GameUnit unit) {
        NPC npc = (NPC) unit;
        LOGGER.info("NPC {} died: npcId={}, npcName={}",
            processGameUnitQueryDao.getObjectId(unit), processNpcQueryDao.getNpcTypeId(npc),
            processNpcQueryDao.getNpcName(npc));
    }

    @Override
    public NpcAiKind resolveAiKind(GameUnit unit) {
        return npcAiKindService.resolveAiKind(unit);
    }

    @Override
    public void enableAI(GameUnit unit) {
        ((NPC) unit).setHasAI(true);
        LOGGER.info("NPC {} AI enabled", processGameUnitQueryDao.getObjectId(unit));
    }

    @Override
    public void disableAI(GameUnit unit) {
        ((NPC) unit).setHasAI(false);
        LOGGER.info("NPC {} AI disabled", processGameUnitQueryDao.getObjectId(unit));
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
        if (processGameUnitQueryDao.getObjectType(attacker) == GameObjectType.BUILDING) {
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
        for (int i = 0; i < processGameUnitQueryDao.getHurtTimesMillis(unit).length; i++) {
            long t = processGameUnitQueryDao.getHurtTimesMillis(unit)[i];
            if (t <= 0 || t < from || t > nowMillis) {
                continue;
            }
            int st = processGameUnitQueryDao.getHurtSourceTypes(unit)[i];
            if (sourceFilter != 1 && st != sourceFilter) {
                continue;
            }
            int v = processGameUnitQueryDao.getHurtAmounts(unit)[i];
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
        for (int i = 0; i < processGameUnitQueryDao.getHurtTimesMillis(unit).length; i++) {
            long t = processGameUnitQueryDao.getHurtTimesMillis(unit)[i];
            if (t <= 0 || t < from || t > nowMillis) {
                continue;
            }
            if (processGameUnitQueryDao.getHurtSourceTypes(unit)[i] != 3) {
                continue;
            }
            long guid = processGameUnitQueryDao.getHurtAttackerObjGuids(unit)[i];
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
        for (int i = 0; i < processGameUnitQueryDao.getHurtTimesMillis(unit).length; i++) {
            long t = processGameUnitQueryDao.getHurtTimesMillis(unit)[i];
            if (t <= 0 || t < from || t > nowMillis) {
                continue;
            }
            long guid = processGameUnitQueryDao.getHurtAttackerObjGuids(unit)[i];
            if (guid > 0) {
                result.add(guid);
            }
        }
        return result;
    }
}
