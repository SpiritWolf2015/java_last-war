package com.gzc.just.play.last.war.sceneserver.sight.cssight;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightLight;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;

/**
 * 对齐 C++ {@code CSSight} 独立类的设计。
 *
 * <p>C++ {@code CSSight} 是一个独立类，管理：
 * <ul>
 *   <li>{@code m_sightLightSet}：光源集合（对应 Java {@code lightSet}）</li>
 *   <li>{@code m_watcherVec}：观察者列表（对应 Java {@code watchers}）</li>
 *   <li>{@code m_sightType}：视野类型（对应 Java {@code sightType}）</li>
 * </ul>
 *
 * <p>Java 侧直接将 {@code CssSight} 设计为独立类，与 C++ 设计完全对齐。
 * 调用者通过 {@code CssSight} 对象引用（对齐 C++ {@code CSSight*} 指针）来操作 sight 实例。
 */
public class CssSight implements InBattleDao {

    private final Map<Long, Set<Long>> watchers = new HashMap<>();

    private final Set<ISSightLight> lightSet = new HashSet<>();

    private SightType sightType = SightType.DEFAULT;

    private boolean campSight = false;

    private int specialGroup = 0;  // 0 表示非专用 sight，>0 表示专用 sight 的分组 ID

    private GameObjectCamp camp = null;  // 阵营信息（仅当 campSight = true 时有效）

    /**
     * 构造一个 CssSight 实例（对齐 C++ {@code CSSight()}）。
     */
    public CssSight() {
        // C++ 中由构造函数初始化，Java 中由字段初始化
    }

    /**
     * 判断是否有观察者。
     *
     * @return 如果 watchers 非空则返回 true
     */
    public boolean hasWatcher() {
        return !watchers.isEmpty();
    }

    /**
     * 添加观察者。
     *
     * @param watcherGuid 观察者 GUID
     */
    public void addWatcher(long watcherGuid) {
        watchers.computeIfAbsent(watcherGuid, k -> new HashSet<>());
    }

    /**
     * 移除观察者。
     *
     * @param watcherGuid 观察者 GUID
     */
    public void removeWatcher(long watcherGuid) {
        watchers.remove(watcherGuid);
    }

    /**
     * 添加光源。
     *
     * @param light 光源对象
     */
    public void addSightLight(ISSightLight light) {
        if (light != null) {
            lightSet.add(light);
        }
    }

    /**
     * 移除光源。
     *
     * @param light 光源对象
     */
    public void removeSightLight(ISSightLight light) {
        if (light != null) {
            lightSet.remove(light);
        }
    }

    /**
     * 清空所有观察者和光源。
     */
    void clear() {
        watchers.clear();
        lightSet.clear();
    }

    /**
     * 对应 C++ {@code CSSight::IsInSight(ISSightObject* pSObject)}。
     *
     * <p>判断一个对象是否在该 sight 的视野内。遍历所有光源，只要有一个光源能看到该对象，就返回 true。
     *
     * @param ctx     视野上下文
     * @param pObject 被观察对象
     * @return 是否在视野内
     */
    public boolean isInSight(SightContext ctx, ISSightObject pObject) {
        // OB 系统具有全视野（优先级最高，不受 hasWatcher 限制）
        if (sightType == SightType.OB) {
            return true;
        }

        if (!hasWatcher()) {
            return false;
        }

        if (pObject == null || ctx == null) {
            return false;
        }

        // 遍历所有光源，只要有一个能看到该对象，就返回 true
        double x = pObject.getSightX(ctx);
        double y = pObject.getSightZ(ctx);  // C++ 的 Y 对应 Java 的 Z

        for (ISSightLight light : lightSet) {
            if (light != null && light.isInSight(x, y, ctx)) {
                return true;
            }
        }

        return false;
    }

    // Getters（包级私有，供 CssSightMgr 访问）：

    public Map<Long, Set<Long>> getWatchers() {
        return watchers;
    }

    public Set<ISSightLight> getLightSet() {
        return lightSet;
    }

    public SightType getSightType() {
        return sightType;
    }

    public void setSightType(SightType sightType) {
        this.sightType = sightType;
    }

    public boolean isCampSight() {
        return campSight;
    }

    public void setCampSight(boolean campSight) {
        this.campSight = campSight;
    }

    public int getSpecialGroup() {
        return specialGroup;
    }

    public void setSpecialGroup(int specialGroup) {
        this.specialGroup = specialGroup;
    }

    public GameObjectCamp getCamp() {
        return camp;
    }

    public void setCamp(GameObjectCamp camp) {
        this.camp = camp;
    }
}
