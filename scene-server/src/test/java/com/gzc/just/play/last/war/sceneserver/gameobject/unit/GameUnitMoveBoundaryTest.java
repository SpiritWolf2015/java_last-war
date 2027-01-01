package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.move.BattleMoveConsts;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.move.astar.AStarConsts;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMapFactory;

/**
 * 移动边界回归：地图边界 SHALL 来自导航地图，而不是写死的常量。
 *
 * 背景：{@code GameUnit} 曾有 {@code MAP_MIN_X/MAX_X = ∓2000} 的写死边界，而英雄出生点来自
 * {@code SS_HeroBirthConfig.xml}（mapId 1001 的泉水点是 {@code 7069,5971,10018} /
 * {@code 23263,5971,9949}）。起步后 {@code newX = clamp(rawX)} 会把英雄从泉水位置直接拉回 2000，
 * 客户端看到的就是"一移动就跳出地图，之后再也动不了"。
 */
@DisplayName("GameUnit：移动边界取自导航地图")
class GameUnitMoveBoundaryTest {

    private static Hero newHero() {
        return new Hero(8243732942015168513L, 1L, 10001, "Hero_10001", "Player_1",
            GameObjectCamp.CAMP_1, 1000, 100);
    }

    private static void invokeUpdateMove(GameUnit unit, long now, long deltaMs) {
        QuerySupport.unitQuery().getMovementAccess(unit).updateMove(unit, now, deltaMs);
    }

    @Test
    @DisplayName("泉水出生点起步 SHALL 正常推进，不被边界 clamp 回去")
    void heroShouldAdvanceNormallyFromSpawnPoint() {
        Hero hero = newHero();
        new GameUnitWriteDao(new SkillStateAccessImpl()).setNavMap(hero,
            new GridNavMapFactory().createDefaultBattleMap());
        hero.setPosX(7269);
        hero.setPosZ(10018);

        QuerySupport.unitQuery().getMovementAccess(hero).startMove(hero, new Vector3(1.0f, 0f, 0f), 6.0);
        invokeUpdateMove(hero, System.currentTimeMillis(), 50);

        assertTrue(QuerySupport.unitQuery().isMoving(hero), "泉水点在地图内，起步后 SHALL 仍在移动（不应被边界截断停下）");

        double movedX = hero.getPosX() - 7269;
        assertTrue(movedX > 0, "SHALL 朝摇杆方向推进");
        assertTrue(movedX < 1.0,
            "单 tick 位移 SHALL 是 speed*dt 量级（约 0.3），实际=" + movedX + "，被 clamp 会是上千");
    }

    @Test
    @DisplayName("camp2 泉水出生点起步同样 SHALL 不被 clamp")
    void camp2SpawnPointShouldNotBeClamped() {
        Hero hero = newHero();
        new GameUnitWriteDao(new SkillStateAccessImpl()).setNavMap(hero,
            new GridNavMapFactory().createDefaultBattleMap());
        hero.setPosX(23463);
        hero.setPosZ(9949);

        QuerySupport.unitQuery().getMovementAccess(hero).startMove(hero, new Vector3(-1.0f, 0f, 0f), 6.0);
        invokeUpdateMove(hero, System.currentTimeMillis(), 50);

        assertTrue(QuerySupport.unitQuery().isMoving(hero), "camp2 泉水点在地图内，起步后 SHALL 仍在移动");
        assertTrue(hero.getPosX() < 23463, "SHALL 朝 -x 方向推进");
        assertTrue(Math.abs(hero.getPosX() - 23463) < 1.0, "位移 SHALL 是 speed*dt 量级");
    }

    @Test
    @DisplayName("英雄 1 秒 SHALL 推进约 720 世界单位（对齐 C++ HeroCfg n32BaseMoveSpeed=720）")
    void heroShouldMoveAbout720UnitsPerSecond() {
        Hero hero = newHero();
        new GameUnitWriteDao(new SkillStateAccessImpl()).setNavMap(hero,
            new GridNavMapFactory().createDefaultBattleMap());
        hero.setPosX(7269);
        hero.setPosZ(10018);

        double startX = hero.getPosX();
        QuerySupport.unitQuery().getMovementAccess(hero).startMove(hero, new Vector3(1.0f, 0f, 0f),
            BattleMoveConsts.DEFAULT_MOVE_SPEED);
        // 20 tick x 50ms = 1 秒
        for (int i = 0; i < 20; i++) {
            invokeUpdateMove(hero, System.currentTimeMillis(), 50);
        }

        double moved = hero.getPosX() - startX;
        assertEquals(720.0, moved, 72.0,
            "1 秒 SHALL 推进约 720 世界单位（客户端 /100 后约 7.2 米），实际=" + moved);
    }

    @Test
    @DisplayName("地图世界范围 SHALL 由 GridNavMap 决定（cell=100、300x200 -> 30000x20000）")
    void mapWorldRangeShouldComeFromNavMap() {
        GridNavMap map = new GridNavMapFactory().createDefaultBattleMap();

        assertEquals(0.0, map.getOriginX(), 0.001);
        assertEquals(0.0, map.getOriginZ(), 0.001);
        assertEquals(30000.0, map.getMaxWorldX(), 0.001);
        assertEquals(20000.0, map.getMaxWorldZ(), 0.001);

        assertEquals(AStarConsts.FALLBACK_WORLD_MAX_X, map.getMaxWorldX(), 0.001);
        assertEquals(AStarConsts.FALLBACK_WORLD_MAX_Z, map.getMaxWorldZ(), 0.001);
    }
}
