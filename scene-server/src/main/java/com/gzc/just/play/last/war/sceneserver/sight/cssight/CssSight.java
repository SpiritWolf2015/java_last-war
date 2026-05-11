package com.gzc.just.play.last.war.sceneserver.sight.cssight;

import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightLight;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 对齐 C++ {@code CSSight} 独立类的设计。
 *
 * <p>C++ {@code CSSight} 是一个独立类，管理：
 * <ul>
 *   <li>{@code m_sightLishtMap}：光源集合（对应 Java {@code lightSet}）</li>
 *   <li>{@code m_watcherVec}：观察者列表（对应 Java {@code watchers}）</li>
 *   <li>{@code m_sightType}：视野类型（对应 Java {@code sightType}）</li>
 * </ul>
 *
 * <p>Java 侧将原内部类 {@code CssSightMgr.Sight} 提取为独立类 {@code CssSight}，
 * 与 C++ 设计对齐。
 */
public class CssSight {

    private final SightKey key;
    private final Map<Long, Set<Long>> watchers = new HashMap<>();
    private final Set<ISSightLight> lightSet = new HashSet<>();
    private SightType sightType = SightType.DEFAULT;

    /**
     * 构造一个 CssSight 实例。
     *
     * @param key 视野容器的唯一标识（由 SightGroup + group 组成）
     */
    public CssSight(SightKey key) {
        this.key = key;
        // sightType 的实际赋值在 CssSightMgr 中处理（根据 key.getGroupType() 判断是否为 OB）
        // 这里暂时设为 DEFAULT，由 CssSightMgr 在 doSightDiff() 中修改
        this.sightType = SightType.DEFAULT;
    }

    /**
     * 判断是否有观察者。
     *
     * @return 如果 watchers 非空则返回 true
     */
    boolean hasWatcher() {
        return !watchers.isEmpty();
    }

    /**
     * 添加光源。
     *
     * @param light 光源对象
     */
    void addSightLight(ISSightLight light) {
        if (light != null) {
            lightSet.add(light);
        }
    }

    /**
     * 移除光源。
     *
     * @param light 光源对象
     */
    void removeSightLight(ISSightLight light) {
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
    boolean isInSight(SightContext ctx, ISSightObject pObject) {
        if (!hasWatcher()) {
            return false;
        }

        // OB 系统具有全视野
        if (sightType == SightType.OB) {
            return true;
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

    // Getters（包级私有，供 CssSightMgr 访问）

    SightKey getKey() {
        return key;
    }

    Map<Long, Set<Long>> getWatchers() {
        return watchers;
    }

    Set<ISSightLight> getLightSet() {
        return lightSet;
    }

    SightType getSightType() {
        return sightType;
    }

    void setSightType(SightType sightType) {
        this.sightType = sightType;
    }
}
