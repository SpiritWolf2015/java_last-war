package com.gzc.just.play.last.war.sceneserver.battle.space;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 验证 CampRelationService 的四个静态判定与迁移前 GameObjectCamp / GameUnit 行为一致。
 *
 * <p>迁移前这四个方法没有直接单测（仅被生产调用点与 mock 桩间接覆盖），本类补齐分支覆盖，
 * 作为「行为逐句迁移、不变」的实证。
 */
@DisplayName("阵营关系规则服务")
class CampRelationServiceTest {

    @Test
    @DisplayName("isEnemy(阵营)：null / ALL_PEACE 不敌对，ALL_ENEMY 全敌对，不同阵营敌对")
    void isEnemyByCampShouldMatchLegacyBehavior() {
        assertFalse(CampRelationService.isEnemy(null, GameObjectCamp.CAMP_1));
        assertFalse(CampRelationService.isEnemy(GameObjectCamp.CAMP_1, null));
        assertFalse(CampRelationService.isEnemy(GameObjectCamp.ALL_PEACE, GameObjectCamp.CAMP_1));
        assertFalse(CampRelationService.isEnemy(GameObjectCamp.CAMP_1, GameObjectCamp.ALL_PEACE));
        assertTrue(CampRelationService.isEnemy(GameObjectCamp.ALL_ENEMY, GameObjectCamp.CAMP_1));
        assertTrue(CampRelationService.isEnemy(GameObjectCamp.ALL_ENEMY, GameObjectCamp.ALL_ENEMY));
        assertTrue(CampRelationService.isEnemy(GameObjectCamp.CAMP_1, GameObjectCamp.CAMP_2));
        assertFalse(CampRelationService.isEnemy(GameObjectCamp.CAMP_1, GameObjectCamp.CAMP_1));
    }

    @Test
    @DisplayName("isAlly(阵营)：null 不友方，ALL_PEACE 全友方，ALL_ENEMY 不友方，同阵营友方")
    void isAllyByCampShouldMatchLegacyBehavior() {
        assertFalse(CampRelationService.isAlly(null, GameObjectCamp.CAMP_1));
        assertFalse(CampRelationService.isAlly(GameObjectCamp.CAMP_1, null));
        assertTrue(CampRelationService.isAlly(GameObjectCamp.ALL_PEACE, GameObjectCamp.CAMP_1));
        assertTrue(CampRelationService.isAlly(GameObjectCamp.CAMP_1, GameObjectCamp.ALL_PEACE));
        assertFalse(CampRelationService.isAlly(GameObjectCamp.ALL_ENEMY, GameObjectCamp.CAMP_1));
        assertTrue(CampRelationService.isAlly(GameObjectCamp.CAMP_1, GameObjectCamp.CAMP_1));
        assertFalse(CampRelationService.isAlly(GameObjectCamp.CAMP_1, GameObjectCamp.CAMP_2));
    }

    @Test
    @DisplayName("isEnemy/isAlly(单位)：读双方阵营委托，other 为 null 返回 false")
    void isEnemyByUnitShouldDelegateAndRejectNull() {
        GameUnit self = mock(GameUnit.class);
        GameUnit other = mock(GameUnit.class);
        when(self.getCamp()).thenReturn(GameObjectCamp.CAMP_1);
        when(other.getCamp()).thenReturn(GameObjectCamp.CAMP_2);

        assertTrue(CampRelationService.isEnemy(self, other));
        assertFalse(CampRelationService.isAlly(self, other));
        assertFalse(CampRelationService.isEnemy(self, null));
        assertFalse(CampRelationService.isAlly(self, null));

        when(other.getCamp()).thenReturn(GameObjectCamp.CAMP_1);
        assertFalse(CampRelationService.isEnemy(self, other));
        assertTrue(CampRelationService.isAlly(self, other));
    }
}
