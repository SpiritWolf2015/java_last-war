package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Set;

import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiController;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 单位非战斗行为能力：承接 GameObject / GameUnit / Hero / NPC 贫血化迁出的
 * 成长 / 经济 / 战绩 / 道具槽 / 狂暴 / 机器人 AI / NPC 行为与受击记录逻辑。
 *
 * <p>由本场 BattleSession 委托给无状态 BattleUnitBehaviorService；调用方经
 * GameUnitService.getBehaviorAccess(unit) 取得本场实例（standalone 单位回退到无状态 service）。
 * 方法首参统一为 GameUnit，service 内按 Hero / NPC 强转，调用方无需持有具体子类型。
 */
public interface BattleUnitBehaviorAccess {

    void activate(GameUnit unit);

    void deactivate(GameUnit unit);

    void recordDamageTakenForRobotAi(GameUnit unit, int actualDamage, GameUnit attacker, long nowMillis);

    void clearRecentDamageTakenRecords(GameUnit unit);

    void clearSkillSyncState(GameUnit unit);

    void gainExperience(GameUnit unit, long amount);

    void levelUp(GameUnit unit);

    void gainGold(GameUnit unit, int amount);

    boolean spendGold(GameUnit unit, int amount);

    void applyBuyRebornSuccess(GameUnit unit, int cost);

    void addKillNPC(GameUnit unit);

    void addKillStreak(GameUnit unit);

    void resetKillStreak(GameUnit unit);

    void addAssist(GameUnit unit);

    void selectHero(GameUnit unit);

    void completeLoading(GameUnit unit);

    double calculateBattlePower(GameUnit unit);

    void reviveHero(GameUnit unit, int healthPercent);

    void clearGoodsSlot(GameUnit unit, int pos);

    void bindGoodsPassiveUniqueId(GameUnit unit, int passiveSkillId, long uniqueId);

    long unbindGoodsPassiveUniqueId(GameUnit unit, int passiveSkillId);

    void resetGoodsStateAt(GameUnit unit, int pos);

    void swapGoodsSlots(GameUnit unit, int fromPos, int toPos);

    void resetFuryOnEnterBattle(GameUnit unit);

    boolean tryEnterFuryRunState(GameUnit unit);

    boolean tryEnterFuryRunState(GameUnit unit, long currentTime);

    boolean checkFuryRunTimeout(GameUnit unit, long currentTime);

    void demoteRobotAi(GameUnit unit);

    HeroRobotAiController ensureRobotAi(GameUnit unit);

    void clearHoldNpcState(GameUnit unit);

    void applyOccupyPathMoveIfNeeded(GameUnit unit);

    void onDeath(GameUnit unit);

    NPC.NpcAiKind resolveAiKind(GameUnit unit);

    void enableAI(GameUnit unit);

    void disableAI(GameUnit unit);

    int classifyHurtSourceType(GameUnit attacker);

    int sumDamageTakenForRobotAi(GameUnit unit, long windowMs, int sourceFilter, long nowMillis);

    Set<Long> getRecentHeroAttackerObjGuidsForRobotAi(GameUnit unit, long windowMs, long nowMillis);

    Set<Long> getRecentAttackerObjGuidsForAssist(GameUnit unit, long windowMs, long nowMillis);
}
