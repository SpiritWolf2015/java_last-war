package com.gzc.just.play.last.war.sceneserver.battle.target;

import java.util.Objects;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * battle 目标选择服务。
 *
 * <p>普攻/技能目标解析严格对齐 C++ {@code CSSAI_Hero::CheckAttackTarget()}（SSAI_Hero.cpp:487-491）：
 * 只认锁定目标（{@code GetLockedTargetGUID() >= 1} 且目标存在），没有锁定目标或锁定目标失效就直接不打，
 * <b>不做半径内自动索敌</b>——C++ 没有这条兜底。
 *
 * <p>机器人 AI 的索敌（对齐 C++ {@code SSBTreeCon_HasTarget}）走 {@link #findNearestEnemyByHate}，
 * 与普攻解析分离，避免把 AI 索敌语义混进普攻链路。
 */
@BattleScope
public class TargetSelectionService implements InBattleService {

    /** 阵营关系判定服务，由编译期图注入。 */
    private final CampRelationService campRelationService;

    private static final Logger LOGGER = LoggerFactory.getLogger(TargetSelectionService.class);

    private final HatePolicy hatePolicy;

    @Inject
    public TargetSelectionService(HatePolicy hatePolicy, CampRelationService campRelationService) {
        this.campRelationService = campRelationService;
        this.hatePolicy = Objects.requireNonNull(hatePolicy, "hatePolicy");
    }

    /**
     * 解析普攻/技能目标：只返回当前玩家的有效锁定目标，其余一律返回 0。
     *
     * @return 锁定目标的 objGuid；无锁定目标或锁定目标失效（不存在/已死亡/非敌方）时返回 0
     */
    public long resolveAttackTargetObjGuid(BattlePlayerIntentLookup intent,
        BattleUnitSpaceLookup space, BattleIdentityAccess identity, GameUnit attacker, long playerGuid) {
        if (intent == null || space == null || identity == null
            || attacker == null || attacker.isDead() || playerGuid <= 0) {
            return 0L;
        }

        Long locked = intent.getLockedTarget(playerGuid);
        if (locked == null || locked <= 0) {
            logNoAttackTarget(identity, attacker, playerGuid, "no-locked-target", 0L);
            return 0L;
        }

        GameUnit lockedTarget = space.getUnit(locked);
        if (lockedTarget == null) {
            logNoAttackTarget(identity, attacker, playerGuid, "locked-target-missing", locked);
            return 0L;
        }
        if (lockedTarget.isDead()) {
            logNoAttackTarget(identity, attacker, playerGuid, "locked-target-dead", locked);
            return 0L;
        }
        if (!campRelationService.isEnemy(attacker.getCamp(), lockedTarget.getCamp())) {
            logNoAttackTarget(identity, attacker, playerGuid, "locked-target-not-enemy", locked);
            return 0L;
        }

        return locked;
    }

    /**
     * 机器人 AI 索敌：在指定半径内按“仇恨优先级升序、同仇恨按距离升序”挑一个敌方单位。
     *
     * <p>仅供机器人行为树的索敌分支使用（对齐 C++ {@code SSBTreeCon_HasTarget} 的“扫描并回写锁定目标”语义），
     * 普攻链路不经过这里。
     *
     * @return 选中的敌方 objGuid；无候选时返回 0
     */
    public long findNearestEnemyByHate(BattleUnitSpaceLookup session, GameUnit attacker, double maxRange) {
        if (session == null || attacker == null || attacker.isDead() || maxRange <= 0) {
            return 0L;
        }

        double ax = attacker.getPosX();
        double az = attacker.getPosZ();
        double maxR2 = maxRange * maxRange;

        long bestObjGuid = 0L;
        int bestHate = Integer.MAX_VALUE;
        double bestD2 = Double.MAX_VALUE;

        for (GameUnit unit : session.getAllUnits()) {
            if (unit == null || unit.isDead() || unit.getObjectId() == attacker.getObjectId()) {
                continue;
            }
            if (!campRelationService.isEnemy(attacker.getCamp(), unit.getCamp())) {
                continue;
            }

            double dx = unit.getPosX() - ax;
            double dz = unit.getPosZ() - az;
            double d2 = dx * dx + dz * dz;
            if (d2 > maxR2) {
                continue;
            }

            int hate = hatePolicy.getHateLevel(session, attacker, unit);
            if (hate < bestHate || (hate == bestHate && d2 < bestD2)) {
                bestHate = hate;
                bestD2 = d2;
                bestObjGuid = unit.getObjectId();
            }
        }

        return bestObjGuid;
    }

    private void logNoAttackTarget(BattleIdentityAccess session,
        GameUnit attacker,
        long playerGuid,
        String reason,
        long lockedTarget) {
        if (!LOGGER.isDebugEnabled()) {
            return;
        }
        LOGGER.debug("[BATTLE_TARGET] no attack target: battleId={} userId={} attacker={} reason={} lockedTarget={}",
            session.getBattleId(), playerGuid, attacker.getObjectId(), reason, lockedTarget);
    }
}
