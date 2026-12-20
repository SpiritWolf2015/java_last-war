package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiState;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.HeroConsts;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NpcAiKind;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;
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
public class BattleUnitBehaviorService implements InBattleService, BattleUnitBehaviorAccess {
    @Inject
    public BattleUnitBehaviorService(NpcAiKindService npcAiKindService,
        GameUnitQueryService gameUnitQueryService) {
        this.npcAiKindService = npcAiKindService;
        this.gameUnitQueryService = gameUnitQueryService;
    }

    private final GameUnitWriteDao gameUnitWriteDao = new GameUnitWriteDao();

    private final GameUnitQueryService gameUnitQueryService;

    private final GameUnitTableDao gameUnitTableDao = new GameUnitTableDao();

    private final HeroService heroService = new HeroService();

    private final NpcService npcService = new NpcService();

    private final NpcAiKindService npcAiKindService;

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleUnitBehaviorService.class);

    @Override
    public void activate(GameUnit unit) {
        unit.setActive(true);
        unit.setLastUpdateTime(System.currentTimeMillis());
    }

    @Override
    public void deactivate(GameUnit unit) {
        unit.setActive(false);
        unit.setLastUpdateTime(System.currentTimeMillis());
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
        long attackerGuid = (attacker != null) ? Math.max(0L, attacker.getObjectId()) : 0L;
        int pos = unit.getHurtRecordPos();
        gameUnitTableDao.updateHurtRecordPos(unit, pos + 1);
        int idx = pos & (unit.getHurtTimesMillis().length - 1);
        unit.getHurtTimesMillis()[idx] = nowMillis;
        unit.getHurtAmounts()[idx] = actualDamage;
        unit.getHurtSourceTypes()[idx] = sourceType;
        unit.getHurtAttackerObjGuids()[idx] = attackerGuid;
    }

    @Override
    public void clearRecentDamageTakenRecords(GameUnit unit) {
        Arrays.fill(unit.getHurtTimesMillis(), 0L);
        Arrays.fill(unit.getHurtAmounts(), 0);
        Arrays.fill(unit.getHurtSourceTypes(), 0);
        Arrays.fill(unit.getHurtAttackerObjGuids(), 0L);
        gameUnitTableDao.updateHurtRecordPos(unit, 0);
    }

    @Override
    public void clearSkillSyncState(GameUnit unit) {
        gameUnitWriteDao.setSkillSyncState(unit, SkillState.FREE, 0, 0);
    }

    @Override
    public void gainExperience(GameUnit unit, long amount) {
        Hero hero = (Hero) unit;
        if (hero.isDead() || hero.isOffline()) {
            return;
        }
        hero.setExperience(hero.getExperience() + amount);
        LOGGER.debug("Hero {} gained {} exp, current exp {}/{}",
            hero.getUserId(), amount, hero.getExperience(), hero.getNextLevelExp());
        while (hero.getExperience() >= hero.getNextLevelExp()) {
            levelUp(unit);
        }
    }

    @Override
    public void levelUp(GameUnit unit) {
        Hero hero = (Hero) unit;
        hero.setLevel(hero.getLevel() + 1);
        hero.setExperience(hero.getExperience() - hero.getNextLevelExp());
        hero.setNextLevelExp((long) (hero.getNextLevelExp() * 1.2));
        gameUnitTableDao.updateMaxHealth(hero, (int) (hero.getMaxHealth() * 1.1));
        gameUnitTableDao.updateMaxMana(hero, (int) (hero.getMaxMana() * 1.1));
        gameUnitTableDao.updateAttack(hero, hero.getAttack() * 1.05);
        gameUnitTableDao.updateDefense(hero, hero.getDefense() * 1.05);
        LOGGER.info("Hero {} leveled up to {}", hero.getUserId(), hero.getLevel());
    }

    @Override
    public void gainGold(GameUnit unit, int amount) {
        Hero hero = (Hero) unit;
        if (hero.isDead()) {
            return;
        }
        hero.setGold(hero.getGold() + amount);
        LOGGER.debug("Hero {} gained {} gold, current gold {}", hero.getUserId(), amount, hero.getGold());
    }

    @Override
    public boolean spendGold(GameUnit unit, int amount) {
        Hero hero = (Hero) unit;
        if (amount < 0) {
            return false;
        }
        if (hero.getGold() < amount) {
            LOGGER.warn("Hero {} gold insufficient: need {}, current {}", hero.getUserId(), amount, hero.getGold());
            return false;
        }
        hero.setGold(hero.getGold() - amount);
        hero.setGoldSpent(hero.getGoldSpent() + amount);
        LOGGER.debug("Hero {} spent {} gold, remaining {}", hero.getUserId(), amount, hero.getGold());
        return true;
    }

    @Override
    public void applyBuyRebornSuccess(GameUnit unit, int cost) {
        Hero hero = (Hero) unit;
        if (cost <= 0 || hero.getHeroRebornTimes() <= 0) {
            return;
        }
        hero.setDiamondUsed(hero.getDiamondUsed() + cost);
        hero.setHeroRebornTimes(Math.max(0, hero.getHeroRebornTimes() - 1));
        hero.setBuyRebornTimes(hero.getBuyRebornTimes() + 1);
    }

    @Override
    public void addKillNPC(GameUnit unit) {
        Hero hero = (Hero) unit;
        hero.setKillNPC(hero.getKillNPC() + 1);
    }

    @Override
    public void addKillStreak(GameUnit unit) {
        Hero hero = (Hero) unit;
        hero.setKillStreak(hero.getKillStreak() + 1);
        if (hero.getKillStreak() > hero.getMaxKillStreak()) {
            hero.setMaxKillStreak(hero.getKillStreak());
        }
        LOGGER.debug("Hero {} kill streak: {}", hero.getUserId(), hero.getKillStreak());
    }

    @Override
    public void resetKillStreak(GameUnit unit) {
        Hero hero = (Hero) unit;
        if (hero.getKillStreak() > 0) {
            LOGGER.debug("Hero {} kill streak reset, final streak: {}", hero.getUserId(), hero.getKillStreak());
        }
        hero.setKillStreak(0);
    }

    @Override
    public void addAssist(GameUnit unit) {
        Hero hero = (Hero) unit;
        hero.setAssistCount(hero.getAssistCount() + 1);
        LOGGER.debug("Hero {} assist count: {}", hero.getUserId(), hero.getAssistCount());
    }

    @Override
    public void selectHero(GameUnit unit) {
        Hero hero = (Hero) unit;
        hero.setHeroChoosed(true);
        LOGGER.info("Hero {} selected", hero.getUserId());
    }

    @Override
    public void completeLoading(GameUnit unit) {
        Hero hero = (Hero) unit;
        hero.setLoadComplete(true);
        LOGGER.info("Hero {} load complete", hero.getUserId());
    }

    @Override
    public double calculateBattlePower(GameUnit unit) {
        Hero hero = (Hero) unit;
        double power = 0;
        power += hero.getMaxHealth() * 0.1;
        power += hero.getMaxMana() * 0.05;
        power += hero.getAttack() * 2.0;
        power += hero.getDefense() * 1.5;
        power += gameUnitQueryService.getSpeed(hero) * 1.0;
        power += hero.getLevel() * 10;
        power += hero.getGoldSpent() * 0.5;
        hero.setBattlePower(power);
        return power;
    }

    @Override
    public void reviveHero(GameUnit unit, int healthPercent) {
        Hero hero = (Hero) unit;
        gameUnitQueryService.getCombatAccess(unit).revive(unit, healthPercent);
        hero.setKillStreak(0);
    }

    @Override
    public void clearGoodsSlot(GameUnit unit, int pos) {
        Hero hero = (Hero) unit;
        if (pos < 0 || pos >= hero.getGoodsTypeIds().length) {
            return;
        }
        hero.getGoodsTypeIds()[pos] = 0;
        hero.getGoodsSkillIds()[pos] = 0;
        hero.getGoodsCounts()[pos] = 0;
        hero.getGoodsSpecialFlags()[pos] = HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL;
        hero.getGoodsComposedFlags()[pos] = false;
        hero.getGoodsStates()[pos] = HeroConsts.GOODS_STATE_FREE;
        hero.getGoodsStateBeginTimeMillis()[pos] = 0L;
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
        heroService.setGoodsStateAt((Hero) unit, pos, HeroConsts.GOODS_STATE_FREE, 0L);
    }

    @Override
    public void swapGoodsSlots(GameUnit unit, int fromPos, int toPos) {
        Hero hero = (Hero) unit;
        if (fromPos < 0 || fromPos >= hero.getGoodsTypeIds().length
            || toPos < 0 || toPos >= hero.getGoodsTypeIds().length || fromPos == toPos) {
            return;
        }
        int[] typeIds = hero.getGoodsTypeIds();
        int tmpTypeId = typeIds[fromPos];
        typeIds[fromPos] = typeIds[toPos];
        typeIds[toPos] = tmpTypeId;
        int[] skillIds = hero.getGoodsSkillIds();
        int tmpSkillId = skillIds[fromPos];
        skillIds[fromPos] = skillIds[toPos];
        skillIds[toPos] = tmpSkillId;
        int[] counts = hero.getGoodsCounts();
        int tmpCount = counts[fromPos];
        counts[fromPos] = counts[toPos];
        counts[toPos] = tmpCount;
        int[] specialFlags = hero.getGoodsSpecialFlags();
        int tmpSpecialFlag = specialFlags[fromPos];
        specialFlags[fromPos] = specialFlags[toPos];
        specialFlags[toPos] = tmpSpecialFlag;
        boolean[] composedFlags = hero.getGoodsComposedFlags();
        boolean tmpComposed = composedFlags[fromPos];
        composedFlags[fromPos] = composedFlags[toPos];
        composedFlags[toPos] = tmpComposed;
        int[] states = hero.getGoodsStates();
        int tmpState = states[fromPos];
        states[fromPos] = states[toPos];
        states[toPos] = tmpState;
        long[] beginTimes = hero.getGoodsStateBeginTimeMillis();
        long tmpBegin = beginTimes[fromPos];
        beginTimes[fromPos] = beginTimes[toPos];
        beginTimes[toPos] = tmpBegin;
    }

    @Override
    public void resetFuryOnEnterBattle(GameUnit unit) {
        Hero hero = (Hero) unit;
        hero.setFuryRuntimeInitialized(true);
        hero.setFuryValue(0);
        heroService.setFuryState(hero, HeroConsts.FURY_STATE_NULL);
        hero.setFuryRunStartTimeMillis(0L);
        clearSkillSyncState(unit);
    }

    @Override
    public boolean tryEnterFuryRunState(GameUnit unit) {
        return tryEnterFuryRunState(unit, System.currentTimeMillis());
    }

    @Override
    public boolean tryEnterFuryRunState(GameUnit unit, long currentTime) {
        Hero hero = (Hero) unit;
        if (hero.isDead() || heroService.isFuryRunState(hero) || !heroService.hasFullFuryValue(hero)) {
            return false;
        }
        hero.setFuryRuntimeInitialized(true);
        heroService.setFuryState(hero, HeroConsts.FURY_STATE_RUN);
        hero.setFuryValue(0);
        hero.setFuryRunStartTimeMillis(currentTime > 0L ? currentTime : System.currentTimeMillis());
        clearSkillSyncState(unit);
        return true;
    }

    @Override
    public boolean checkFuryRunTimeout(GameUnit unit, long currentTime) {
        Hero hero = (Hero) unit;
        if (!heroService.isFuryRunState(hero)) {
            return false;
        }
        long now = currentTime > 0L ? currentTime : System.currentTimeMillis();
        if (hero.getFuryRunStartTimeMillis() <= 0L) {
            hero.setFuryRunStartTimeMillis(now);
            return false;
        }
        if (now - hero.getFuryRunStartTimeMillis() < HeroConsts.FURY_RUN_DURATION_MS) {
            return false;
        }
        hero.setFuryRuntimeInitialized(true);
        hero.setFuryValue(0);
        heroService.setFuryState(hero, HeroConsts.FURY_STATE_NULL);
        hero.setFuryRunStartTimeMillis(0L);
        resetSelfSkillCooldowns(unit);
        return true;
    }

    /** 重置自身技能冷却，对齐迁移前 Hero.resetSelfSkillCooldowns。 */
    private void resetSelfSkillCooldowns(GameUnit unit) {
        BattleUnitSpaceLookup session = unit.getBattleSession();
        if (session == null) {
            return;
        }
        SkillManager skillManager = session.getSkillManager(unit.getObjectId());
        if (skillManager != null) {
            skillManager.resetAllCooldowns();
        }
    }

    @Override
    public void demoteRobotAi(GameUnit unit) {
        Hero hero = (Hero) unit;
        if (hero.getHeroAi() instanceof HeroRobotAiState) {
            hero.setHeroAi(new HeroAiState(hero));
        }
    }

    @Override
    public HeroRobotAiState ensureRobotAi(GameUnit unit) {
        Hero hero = (Hero) unit;
        if (!(hero.getHeroAi() instanceof HeroRobotAiState)) {
            hero.setHeroAi(new HeroRobotAiState(hero));
        }
        return (HeroRobotAiState) hero.getHeroAi();
    }

    @Override
    public void clearHoldNpcState(GameUnit unit) {
        npcService.setHoldNpcState((NPC) unit, false, 0, 0L);
    }

    @Override
    public void applyOccupyPathMoveIfNeeded(GameUnit unit) {
        NPC npc = (NPC) unit;
        if (npcService.getOccupyPath(npc) == null || npcService.getOccupyPath(npc).isEmpty()) {
            return;
        }
        List<WorldPoint> waypoints = new ArrayList<>(npcService.getOccupyPath(npc).size());
        for (Position p : npcService.getOccupyPath(npc)) {
            if (p == null) {
                continue;
            }
            waypoints.add(new WorldPoint(p.getX(), p.getZ()));
        }
        if (waypoints.isEmpty()) {
            return;
        }
        WorldPoint target = waypoints.get(waypoints.size() - 1);
        gameUnitQueryService.getMovementAccess(unit).moveToPositionWithPath(unit, waypoints, target.x(), target.z(),
            Math.max(0.1, gameUnitQueryService.getMoveSpeed(unit)));
    }

    @Override
    public void onDeath(GameUnit unit) {
        NPC npc = (NPC) unit;
        LOGGER.info("NPC {} died: npcId={}, npcName={}",
            unit.getObjectId(), npc.getNpcTypeId(), npc.getNpcName());
    }

    @Override
    public NpcAiKind resolveAiKind(GameUnit unit) {
        return npcAiKindService.resolveAiKind(unit);
    }

    @Override
    public void enableAI(GameUnit unit) {
        ((NPC) unit).setHasAI(true);
        LOGGER.info("NPC {} AI enabled", unit.getObjectId());
    }

    @Override
    public void disableAI(GameUnit unit) {
        ((NPC) unit).setHasAI(false);
        LOGGER.info("NPC {} AI disabled", unit.getObjectId());
    }

    @Override
    public int classifyHurtSourceType(GameUnit attacker) {
        if (attacker == null) {
            return 1;
        }
        if (npcAiKindService.isSoldier(attacker)) {
            return 2;
        }
        if (gameUnitQueryService.isHero(attacker)) {
            return 3;
        }
        if (attacker.getObjectType() == GameObjectType.BUILDING) {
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
        for (int i = 0; i < unit.getHurtTimesMillis().length; i++) {
            long t = unit.getHurtTimesMillis()[i];
            if (t <= 0 || t < from || t > nowMillis) {
                continue;
            }
            int st = unit.getHurtSourceTypes()[i];
            if (sourceFilter != 1 && st != sourceFilter) {
                continue;
            }
            int v = unit.getHurtAmounts()[i];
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
        for (int i = 0; i < unit.getHurtTimesMillis().length; i++) {
            long t = unit.getHurtTimesMillis()[i];
            if (t <= 0 || t < from || t > nowMillis) {
                continue;
            }
            if (unit.getHurtSourceTypes()[i] != 3) {
                continue;
            }
            long guid = unit.getHurtAttackerObjGuids()[i];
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
        for (int i = 0; i < unit.getHurtTimesMillis().length; i++) {
            long t = unit.getHurtTimesMillis()[i];
            if (t <= 0 || t < from || t > nowMillis) {
                continue;
            }
            long guid = unit.getHurtAttackerObjGuids()[i];
            if (guid > 0) {
                result.add(guid);
            }
        }
        return result;
    }
}
