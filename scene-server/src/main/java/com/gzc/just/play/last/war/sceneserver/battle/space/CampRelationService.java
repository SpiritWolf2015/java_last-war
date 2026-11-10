package com.gzc.just.play.last.war.sceneserver.battle.space;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 单位阵营关系规则服务：无状态，按两个阵营枚举或两个单位的阵营字段判定敌对 / 友方关系。
 *
 * <p>承接自 GameObjectCamp 的 isEnemy/isAlly 与 GameUnit 的 isEnemy/isAlly，逻辑逐句迁移；
 * C++ 对齐注释随迁移保留。判定均为静态纯函数，不依赖战斗上下文，调用方无需持有本场 service 实例。
 */
public class CampRelationService implements InBattleService {

    /**
     * 判断两个阵营是否为敌对关系。
     *
     * <p>对齐 C++ CFunction::IfEnemy（CommonCPlus/Include/FBAll_Const.h:2935）。C++ 以
     * 「0 为和平、相同不敌对、同奇偶分组不敌对」判定，Java 侧为
     * 「ALL_PEACE 不敌对、ALL_ENEMY 与所有敌对、其余不同即敌对」，两者存在既有语义差异；
     * 本方法按 Java 现状逐句迁移，行为不变。
     *
     * @param camp1 阵营一
     * @param camp2 阵营二
     * @return 是否敌对
     */
    public static boolean isEnemy(GameObjectCamp camp1, GameObjectCamp camp2) {
        if (camp1 == null || camp2 == null) {
            return false;
        }
        // ALL_PEACE（所有友方/和平）不与任何阵营敌对
        if (camp1 == GameObjectCamp.ALL_PEACE || camp2 == GameObjectCamp.ALL_PEACE) {
            return false;
        }
        // ALL_ENEMY（所有敌人）与所有阵营敌对（实现不排除两侧同为 ALL_ENEMY）
        if (camp1 == GameObjectCamp.ALL_ENEMY || camp2 == GameObjectCamp.ALL_ENEMY) {
            return true;
        }
        // 不同阵营且都不是 ALL_PEACE/ALL_ENEMY 时，视为敌对
        return camp1 != camp2;
    }

    /**
     * 判断两个阵营是否为友方关系。
     *
     * <p>对齐 C++ CFunction::IfEnemy 的反向判定（SSSkillEffect.cpp:92 以取反方式表达友方）；
     * Java 侧为独立实现，本方法按现状逐句迁移，行为不变。
     *
     * @param camp1 阵营一
     * @param camp2 阵营二
     * @return 是否友方
     */
    public static boolean isAlly(GameObjectCamp camp1, GameObjectCamp camp2) {
        if (camp1 == null || camp2 == null) {
            return false;
        }
        // ALL_PEACE（所有友方/和平）与所有阵营为友
        if (camp1 == GameObjectCamp.ALL_PEACE || camp2 == GameObjectCamp.ALL_PEACE) {
            return true;
        }
        // ALL_ENEMY（所有敌人）不与任何阵营为友
        if (camp1 == GameObjectCamp.ALL_ENEMY || camp2 == GameObjectCamp.ALL_ENEMY) {
            return false;
        }
        // 相同阵营且都不是 ALL_PEACE/ALL_ENEMY 时，视为友方
        return camp1 == camp2;
    }

    /**
     * 判断单位与另一单位是否为敌对关系。
     *
     * <p>对齐 C++ CSSGameObject::IfEnemy（SSGameObject.cpp:118），由本方法读取双方阵营后
     * 委托 {@link #isEnemy(GameObjectCamp, GameObjectCamp)} 判定。
     *
     * @param self 判定发起单位
     * @param other 被判定单位
     * @return 是否敌对
     */
    public static boolean isEnemy(GameUnit self, GameUnit other) {
        if (other == null) {
            return false;
        }
        return isEnemy(self.getCamp(), other.getCamp());
    }

    /**
     * 判断单位与另一单位是否为友方关系。
     *
     * @param self 判定发起单位
     * @param other 被判定单位
     * @return 是否友方
     */
    public static boolean isAlly(GameUnit self, GameUnit other) {
        if (other == null) {
            return false;
        }
        return isAlly(self.getCamp(), other.getCamp());
    }
}
