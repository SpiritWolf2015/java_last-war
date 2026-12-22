package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.goods.GoodsType;

/**
 * 物品类型的判定服务。
 *
 * <p>{@link GoodsType} 是纯数据载体，其类型判定按贫血化判据落在服务层。
 */
public class GoodsTypeService implements InBattleService {
    /**
     * 判断是否为装备类。
     *
     * @param type 物品类型
     * @return 是装备类返回 true
     */
    public static boolean isEquipment(GoodsType type) {
        return type.ordinal() >= GoodsType.WEAPON.ordinal()
            && type.ordinal() <= GoodsType.AMULET.ordinal();
    }

    /**
     * 判断是否为消耗品。
     *
     * @param type 物品类型
     * @return 是消耗品返回 true
     */
    public static boolean isConsumable(GoodsType type) {
        return type.ordinal() >= GoodsType.HEALTH_POTION.ordinal()
            && type.ordinal() <= GoodsType.TELEPORT_SCROLL.ordinal();
    }
}
