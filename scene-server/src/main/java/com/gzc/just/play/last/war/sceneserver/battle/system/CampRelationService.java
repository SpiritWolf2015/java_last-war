package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;

/**
 * 单位阵营关系规则服务：无状态，按两个阵营枚举或两个单位的阵营字段判定敌对 / 友方关系。
 *
 * <p>承接自 GameObjectCamp 的 isEnemy/isAlly 与 GameUnit 的 isEnemy/isAlly；判定语义按
 * change verify-align-cpp-camp-semantics 对齐 C++ CFunction::IfEnemy 的奇偶分组规则。
 * 判定均为静态纯函数，不依赖战斗上下文，调用方无需持有本场 service 实例。
 */
public final class CampRelationService implements InBattleService {

    /** 阵营编码查询 dao，由编译期图注入。 */
    private final ProcessGameObjectCampQueryDao processGameObjectCampQueryDao;

    @Inject
    public CampRelationService(ProcessGameObjectCampQueryDao processGameObjectCampQueryDao) {
        this.processGameObjectCampQueryDao = processGameObjectCampQueryDao;
    }

    /**
     * 判断两个阵营是否为敌对关系（静态纯函数，供值对象等无需本场 service 实例的调用方复用）。
     *
     * @param camp1 阵营一
     * @param camp2 阵营二
     * @return 是否敌对
     */
    public boolean isEnemyCamp(GameObjectCamp camp1, GameObjectCamp camp2) {
        if (camp1 == null || camp2 == null) {
            return false;
        }
        int left = processGameObjectCampQueryDao.queryCode(camp1);
        int right = processGameObjectCampQueryDao.queryCode(camp2);
        // 对齐 C++：0（ALL_PEACE）为和平、相同阵营不敌对
        if (left == 0 || right == 0 || left == right) {
            return false;
        }
        // 对齐 C++：同奇偶分组不敌对（负数取模向零，ALL_ENEMY(-1) % 2 == -1）
        if (left % 2 == right % 2) {
            return false;
        }
        return true;
    }

    /**
     * 判断两个阵营是否为友方关系（静态纯函数）。
     *
     * @param camp1 阵营一
     * @param camp2 阵营二
     * @return 是否友方
     */
    public boolean isAllyCamp(GameObjectCamp camp1, GameObjectCamp camp2) {
        if (camp1 == null || camp2 == null) {
            return false;
        }
        return !isEnemyCamp(camp1, camp2);
    }

    /**
     * 判断单位与另一单位是否为敌对关系（静态纯函数）。
     *
     * @param self 判定发起单位
     * @param other 被判定单位
     * @return 是否敌对
     */
    public boolean isEnemyUnits(GameUnit self, GameUnit other) {
        if (other == null) {
            return false;
        }
        return isEnemyCamp(self.getCamp(), other.getCamp());
    }

    /**
     * 判断单位与另一单位是否为友方关系（静态纯函数）。
     *
     * @param self 判定发起单位
     * @param other 被判定单位
     * @return 是否友方
     */
    public boolean isAllyUnits(GameUnit self, GameUnit other) {
        if (other == null) {
            return false;
        }
        return isAllyCamp(self.getCamp(), other.getCamp());
    }

    /**
     * 判断两个阵营是否为敌对关系。
     *
     * <p>对齐 C++ CFunction::IfEnemy（CommonCPlus/Include/FBAll_Const.h:2935）：
     * 「0 为和平、相同阵营、同奇偶分组均不敌对，其余敌对」。本方法按 C++ 语义逐句对齐，
     * 修正此前「不同阵营即敌对 + ALL_ENEMY 特判」的实现偏差（见 change
     * verify-align-cpp-camp-semantics）。Java 的 `%` 与 C++ 一致为向零取模，
     * ALL_ENEMY(-1) % 2 == -1，与 1..6 的模值均不同，故与所有普通阵营敌对。
     *
     * @param camp1 阵营一
     * @param camp2 阵营二
     * @return 是否敌对
     */
    public boolean isEnemy(GameObjectCamp camp1, GameObjectCamp camp2) {
        return isEnemyCamp(camp1, camp2);
    }

    /**
     * 判断两个阵营是否为友方关系。
     *
     * <p>对齐 C++ SSSkillEffect.cpp:92 以 `FALSE == CFunction::IfEnemy(...)` 表达友方：
     * 友方结果 SHALL 与敌对结果相反；null 入参保持不友方。
     *
     * @param camp1 阵营一
     * @param camp2 阵营二
     * @return 是否友方
     */
    public boolean isAlly(GameObjectCamp camp1, GameObjectCamp camp2) {
        return isAllyCamp(camp1, camp2);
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
    public boolean isEnemy(GameUnit self, GameUnit other) {
        return isEnemyUnits(self, other);
    }

    /**
     * 判断单位与另一单位是否为友方关系。
     *
     * @param self 判定发起单位
     * @param other 被判定单位
     * @return 是否友方
     */
    public boolean isAlly(GameUnit self, GameUnit other) {
        return isAllyUnits(self, other);
    }
}
