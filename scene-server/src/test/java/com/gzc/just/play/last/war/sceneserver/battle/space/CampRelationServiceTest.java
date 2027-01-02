package com.gzc.just.play.last.war.sceneserver.battle.space;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectCampService;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;

/**
 * 验证 CampRelationService 的四个静态判定与 C++ CFunction::IfEnemy 的奇偶分组语义一致。
 *
 * <p>对齐 change verify-align-cpp-camp-semantics：覆盖 -1/0/1..6 全组合、ALL_ENEMY 自反、
 * ALL_PEACE 边界、null 兜底与单位级委托；原「ALL_ENEMY 自反为 true」断言按 C++ 语义
 * 更新为 false（有意行为变更）。
 */
@DisplayName("阵营关系规则服务（对齐 C++ 奇偶分组）")
class CampRelationServiceTest {

    private static final int[] CAMP_CODES = {-1, 0, 1, 2, 3, 4, 5, 6};

    private static int cppMod(int n) {
        return n - (n / 2) * 2;   // C++ / Java 向零取模：-1 % 2 == -1
    }

    private static boolean cppIfEnemy(int left, int right) {
        if (left == 0 || right == 0 || left == right) {
            return false;
        }
        return cppMod(left) != cppMod(right);
    }

    @Test
    @DisplayName("isEnemy：-1/0/1..6 全组合逐项对齐 C++ IfEnemy")
    void isEnemyShouldMatchCppForAllCombinations() {
        for (int left : CAMP_CODES) {
            for (int right : CAMP_CODES) {
                GameObjectCamp c1 = new GameObjectCampService(
                    new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao()).fromCode(left);
                GameObjectCamp c2 = new GameObjectCampService(
                    new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao()).fromCode(right);
                assertEquals(cppIfEnemy(left, right),
                    new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(c1, c2),
                    "isEnemy(" + left + "," + right + ")");
            }
        }
    }

    @Test
    @DisplayName("isAlly：与敌对结果取反一致，且 null 不友方")
    void isAllyShouldBeComplementOfIsEnemy() {
        for (int left : CAMP_CODES) {
            for (int right : CAMP_CODES) {
                GameObjectCamp c1 = new GameObjectCampService(
                    new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao()).fromCode(left);
                GameObjectCamp c2 = new GameObjectCampService(
                    new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao()).fromCode(right);
                assertEquals(!new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(c1, c2),
                    new CampRelationService(new ProcessGameObjectCampQueryDao()).isAlly(c1, c2),
                    "isAlly(" + left + "," + right + ")");
            }
        }
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isAlly(null, GameObjectCamp.CAMP_1));
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isAlly(GameObjectCamp.CAMP_1, null));
    }

    @Test
    @DisplayName("边界：同奇偶不敌对、不同奇偶敌对、ALL_ENEMY 自反不敌对、ALL_PEACE 不敌对")
    void isEnemyShouldCoverKeyBoundaries() {
        // 有意行为变更：同奇偶不同阵营此前为敌对，对齐 C++ 后为不敌对
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(GameObjectCamp.CAMP_1,
            GameObjectCamp.CAMP_3));
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(GameObjectCamp.CAMP_2,
            GameObjectCamp.CAMP_4));
        assertTrue(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(GameObjectCamp.CAMP_1,
            GameObjectCamp.CAMP_2));
        assertTrue(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(GameObjectCamp.CAMP_3,
            GameObjectCamp.CAMP_6));
        // 有意行为变更：两侧同为 ALL_ENEMY 此前为敌对，对齐 C++（相同阵营）后为不敌对
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(GameObjectCamp.ALL_ENEMY,
            GameObjectCamp.ALL_ENEMY));
        assertTrue(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(GameObjectCamp.ALL_ENEMY,
            GameObjectCamp.CAMP_1));
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(GameObjectCamp.ALL_PEACE,
            GameObjectCamp.CAMP_1));
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(GameObjectCamp.ALL_ENEMY,
            GameObjectCamp.ALL_PEACE));
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(null, GameObjectCamp.CAMP_1));
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(GameObjectCamp.CAMP_1, null));
    }

    @Test
    @DisplayName("野怪（ALL_ENEMY）与 CAMP_1 / CAMP_2 英雄均敌对（两队对称）")
    void wildMonsterShouldBeEnemyToBothHeroCamps() {
        assertTrue(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(GameObjectCamp.CAMP_1,
            GameObjectCamp.ALL_ENEMY));
        assertTrue(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(GameObjectCamp.CAMP_2,
            GameObjectCamp.ALL_ENEMY));
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isAlly(GameObjectCamp.CAMP_1,
            GameObjectCamp.ALL_ENEMY));
    }

    @Test
    @DisplayName("单位级委托：读双方阵营按同一规则判定，other 为 null 返回 false")
    void isEnemyByUnitShouldDelegateAndRejectNull() {
        GameUnit self = mock(GameUnit.class);
        GameUnit other = mock(GameUnit.class);
        when(self.getCamp()).thenReturn(GameObjectCamp.CAMP_1);
        when(other.getCamp()).thenReturn(GameObjectCamp.CAMP_2);

        assertTrue(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(self, other));
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isAlly(self, other));
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(self, null));
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isAlly(self, null));

        when(other.getCamp()).thenReturn(GameObjectCamp.CAMP_3);
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(self, other));
        assertTrue(new CampRelationService(new ProcessGameObjectCampQueryDao()).isAlly(self, other));
    }

    @Test
    @DisplayName("ALL_ENEMY 野怪对 CAMP_1..CAMP_6 英雄恒敌对（吸附追加校验恒真）")
    void allEnemyWildMonsterShouldBeEnemyToEveryHeroCamp() {
        for (int heroCode : new int[]{1, 2, 3, 4, 5, 6}) {
            GameObjectCamp heroCamp = new GameObjectCampService(
                new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao()).fromCode(heroCode);
            assertTrue(new CampRelationService(
                new ProcessGameObjectCampQueryDao()).isEnemy(GameObjectCamp.ALL_ENEMY, heroCamp),
                "ALL_ENEMY 与英雄 camp " + heroCode + " 应敌对");
            assertTrue(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(heroCamp,
                GameObjectCamp.ALL_ENEMY),
                "对称性：英雄 camp " + heroCode + " 与 ALL_ENEMY 应敌对");
        }
        // 对齐 C++ IfEnemy：相同阵营 / ALL_PEACE 均不敌对
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(GameObjectCamp.ALL_ENEMY,
            GameObjectCamp.ALL_ENEMY));
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(GameObjectCamp.ALL_ENEMY,
            GameObjectCamp.ALL_PEACE));
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(GameObjectCamp.ALL_PEACE,
            GameObjectCamp.ALL_ENEMY));
    }
}
