package com.gzc.just.play.last.war.sceneserver.battle.target;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitUtils;

/**
 * 默认仇恨策略：对齐 C++ `CSSGameUnit::GetHateLevel` 的主干类型优先级。
 */
public class DefaultHatePolicy implements InBattleService, HatePolicy {

    @Override
    public int getHateLevel(BattleUnitSpaceLookup session, GameUnit self, GameUnit enemy) {
        if (session == null || self == null || enemy == null) {
            return Integer.MAX_VALUE;
        }

        GameUnit beAtkOurTeamGo = null;
        long atkGuid = enemy.getCurrentAttackerObjGuid();
        if (atkGuid > 0) {
            beAtkOurTeamGo = session.getUnit(atkGuid);
        }

        boolean selfIsBuilding = isBuilding(self);
        boolean enemyIsHero = GameUnitUtils.isHero(enemy);
        boolean enemyIsNpc = GameUnitUtils.isNPC(enemy);
        boolean enemyIsSoldier = GameUnitUtils.isSoldier(enemy);
        boolean enemyIsWild = enemy.getObjectType() == GameObjectType.MONSTER;
        boolean enemyIsBuilding = isBuilding(enemy);

        if (selfIsBuilding) {
            if (beAtkOurTeamGo != null && GameUnitUtils.isHero(beAtkOurTeamGo)) {
                if (enemyIsHero) {
                    return 1;
                }
                if (enemyIsNpc) {
                    return 2;
                }
            }

            if (enemyIsNpc) {
                return 3;
            }
            if (enemyIsHero) {
                return 4;
            }
        } else {
            if (beAtkOurTeamGo != null && GameUnitUtils.isHero(beAtkOurTeamGo)) {
                if (enemyIsHero) {
                    return 1;
                }
                if (enemyIsSoldier) {
                    return 2;
                }
            }

            if (enemyIsSoldier || enemyIsWild) {
                return 6;
            }
            if (enemyIsBuilding) {
                return 7;
            }
            if (enemyIsHero) {
                return 8;
            }
        }

        return Integer.MAX_VALUE - 1;
    }

    private boolean isBuilding(GameUnit unit) {
        return unit != null && unit.getObjectType() == GameObjectType.BUILDING;
    }
}
