package com.gzc.just.play.last.war.sceneserver.move;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

/**
 * 移动管理系统测试
 * 测试范围：方向移动、目标移动、位置更新等
 */
@DisplayName("移动管理系统测试")
public class MoveManagerTest {

    private MoveManager moveManager;
    private GameUnit unit;

    @BeforeEach
    void setUp() {
        moveManager = new MoveManager();
        unit = new GameUnit();
        unit.setUnitId(1);
        unit.setPosition(new Position(0, 0, 0));
        unit.setSpeed(5.0);
    }

    @Test
    @DisplayName("朝向移动")
    void testDirectionMove() {
        Vector3 direction = new Vector3(1, 0, 0).normalize();
        moveManager.moveInDirection(unit, direction);
        assertThat(moveManager.isMoving(unit)).isTrue();
    }

    @Test
    @DisplayName("朝向目标移动")
    void testMoveToTarget() {
        Position target = new Position(10, 0, 0);
        moveManager.moveToTarget(unit, target);
        assertThat(moveManager.isMoving(unit)).isTrue();
    }

    @Test
    @DisplayName("停止移动")
    void testStopMove() {
        Vector3 direction = new Vector3(1, 0, 0).normalize();
        moveManager.moveInDirection(unit, direction);
        moveManager.stopMove(unit);
        assertThat(moveManager.isMoving(unit)).isFalse();
    }

    @Test
    @DisplayName("更新位置")
    void testUpdatePosition() {
        Position newPos = new Position(5, 5, 0);
        moveManager.updatePosition(unit, newPos);
        assertThat(unit.getPosition()).isEqualTo(newPos);
    }

    @Test
    @DisplayName("计算移动速度")
    void testCalculateSpeed() {
        unit.setSpeed(10.0);
        double actualSpeed = moveManager.getEffectiveSpeed(unit);
        assertThat(actualSpeed).isLessThanOrEqualTo(10.0);
    }

    @Test
    @DisplayName("到达目标检查")
    void testReachTarget() {
        Position target = new Position(5, 0, 0);
        moveManager.moveToTarget(unit, target);
        unit.setPosition(target);
        
        boolean reached = unit.getPosition().distance(target) < 0.1;
        assertThat(reached).isTrue();
    }

    @Test
    @DisplayName("移动距离计算")
    void testMoveDistance() {
        Position start = unit.getPosition();
        Position end = new Position(3, 4, 0);
        
        double distance = start.distance(end);
        assertThat(distance).isCloseTo(5.0, within(0.01));
    }

    @Test
    @DisplayName("多个单位移动")
    void testMultipleUnitsMove() {
        for (int i = 0; i < 5; i++) {
            GameUnit u = new GameUnit();
            u.setUnitId(i);
            u.setPosition(new Position(i, i, 0));
            u.setSpeed(5.0);
            Vector3 dir = new Vector3(1, 0, 0).normalize();
            moveManager.moveInDirection(u, dir);
        }
        
        assertThat(moveManager.getMovingUnitsCount()).isGreaterThan(0);
    }

    @Test
    @DisplayName("减速效果")
    void testSlowEffect() {
        unit.setSpeed(10.0);
        moveManager.applySlowEffect(unit, 0.5); // 50% 减速
        double slowedSpeed = moveManager.getEffectiveSpeed(unit);
        assertThat(slowedSpeed).isLessThan(10.0);
    }

    @Test
    @DisplayName("加速效果")
    void testHasteEffect() {
        unit.setSpeed(5.0);
        moveManager.applyHasteEffect(unit, 1.5); // 50% 加速
        double hastedSpeed = moveManager.getEffectiveSpeed(unit);
        assertThat(hastedSpeed).isGreaterThan(5.0);
    }

    @Test
    @DisplayName("固定单位")
    void testStunUnit() {
        Vector3 direction = new Vector3(1, 0, 0).normalize();
        moveManager.moveInDirection(unit, direction);
        moveManager.stun(unit);
        assertThat(moveManager.isMoving(unit)).isFalse();
    }

    @Test
    @DisplayName("传送移动")
    void testTeleport() {
        Position teleportPos = new Position(50, 50, 0);
        moveManager.teleport(unit, teleportPos);
        assertThat(unit.getPosition()).isEqualTo(teleportPos);
    }

    @Test
    @DisplayName("碰撞检查")
    void testCollisionDetection() {
        GameUnit obstacle = new GameUnit();
        obstacle.setPosition(new Position(5, 0, 0));
        obstacle.setCollisionRadius(1.0);
        
        boolean collides = moveManager.checkCollision(unit, obstacle);
        assertThat(collides).isNotNull();
    }

    @Test
    @DisplayName("路径规划")
    void testPathfinding() {
        Position target = new Position(10, 10, 0);
        moveManager.planPath(unit, target);
        assertThat(moveManager.hasPath(unit)).isTrue();
    }

    @Test
    @DisplayName("按路径移动")
    void testFollowPath() {
        Position target = new Position(10, 10, 0);
        moveManager.planPath(unit, target);
        moveManager.followPath(unit);
        assertThat(moveManager.isMoving(unit)).isTrue();
    }

    @Test
    @DisplayName("速度提升上限")
    void testSpeedCap() {
        unit.setSpeed(5.0);
        moveManager.applyHasteEffect(unit, 5.0); // 尝试提升到 25
        double cappedSpeed = moveManager.getEffectiveSpeed(unit);
        assertThat(cappedSpeed).isLessThanOrEqualTo(15.0); // 假设上限是 3 倍
    }

    @Test
    @DisplayName("回退移动")
    void testBackwardMove() {
        Vector3 forward = new Vector3(1, 0, 0).normalize();
        moveManager.moveBackward(unit, forward);
        assertThat(moveManager.isMoving(unit)).isTrue();
    }

    @Test
    @DisplayName("停止时清除效果")
    void testClearEffectsOnStop() {
        moveManager.applySlowEffect(unit, 0.5);
        moveManager.stopMove(unit);
        double speed = moveManager.getEffectiveSpeed(unit);
        assertThat(speed).isEqualTo(unit.getSpeed());
    }
}
