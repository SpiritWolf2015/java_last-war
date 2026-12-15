package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 单位空间落点所需的部分能力窄接口。
 *
 * <p>把 {@link BattleUnitSpaceLookupImpl} 需要的 7 个方法与带 {@code InBattleController}
 * 契约的部分能力网关实现隔离开，使 service 层 SHALL 只依赖无契约标记的层间窄接口。
 */
public interface BattleUnitSpacePartialAccess {

    /**
     * 在指定半径内寻找可用落点。
     *
     * @param desired 期望位置
     * @param ignoreObjGuid 忽略的单位主键
     * @param checkStatic 是否检查静态碰撞
     * @param checkDynamic 是否检查动态碰撞
     * @param maxRadiusCells 最大搜索半径
     * @return 可用落点
     */
    Position resetPos(Position desired, long ignoreObjGuid, boolean checkStatic, boolean checkDynamic,
        int maxRadiusCells);

    /**
     * 寻找默认半径内的可用落点。
     *
     * @param desired 期望位置
     * @param ignoreObjGuid 忽略的单位主键
     * @param checkStatic 是否检查静态碰撞
     * @param checkDynamic 是否检查动态碰撞
     * @return 可用落点
     */
    Position resetPos(Position desired, long ignoreObjGuid, boolean checkStatic, boolean checkDynamic);

    /**
     * 沿路径修正落点。
     *
     * @param moverObjGuid 移动单位主键
     * @param startX 起点 X
     * @param startZ 起点 Z
     * @param endX 终点 X
     * @param endZ 终点 Z
     * @param checkStatic 是否检查静态碰撞
     * @param checkDynamic 是否检查动态碰撞
     * @return 修正后的坐标数组
     */
    double[] resetPosByPath(long moverObjGuid, double startX, double startZ, double endX, double endZ,
        boolean checkStatic, boolean checkDynamic);

    /**
     * 沿路径寻找首个空闲落点。
     *
     * @param start 起点
     * @param end 终点
     * @param ignoreObjGuid 忽略的单位主键
     * @param checkStatic 是否检查静态碰撞
     * @param checkDynamic 是否检查动态碰撞
     * @return 首个空闲落点
     */
    Position getFirstFreePosByPath(Position start, Position end, long ignoreObjGuid,
        boolean checkStatic, boolean checkDynamic);

    /**
     * 判断对象是否可受伤。
     *
     * @param beHurtObj 被攻击对象
     * @param atkObj 攻击对象
     * @return 可受伤时返回 true
     */
    boolean checkObjCanBeHurt(GameUnit beHurtObj, GameUnit atkObj);

    /**
     * 把召唤物主人解析为英雄。
     *
     * @param master 主人对象
     * @return 解析后的英雄对象
     */
    GameUnit resolveMasterAsHeroForEffects(GameUnit master);

    /**
     * 生成静态 NPC 对象主键。
     *
     * @param objIdx 配置索引
     * @return 静态 NPC 对象主键
     */
    long nextStaticNpcObjGuid(int objIdx);
}
