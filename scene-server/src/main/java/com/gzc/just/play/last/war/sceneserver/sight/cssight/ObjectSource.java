package com.gzc.just.play.last.war.sceneserver.sight.cssight;

import java.util.Collection;
import java.util.Collections;

/** ObjectSource（自 CssSightMgr 拆分出的顶层类型）。 */
public interface ObjectSource {
    Collection<Long> getObjectGuids();

    double getX(long objGuid);

    double getZ(long objGuid);

    boolean isVisible(long objGuid);

    /**
     * 隐身/不可见（按 watcher 判定）：即使在距离内也不进入视野。
     * <p>
     * 对齐语义：典型用法是"对敌方隐身"，因此需要 watcherGuid 参与判断。
     */
    boolean isInvisible(long watcherGuid, long objGuid);

    /**
     * 对齐 C++ owner/sight：对象若"属于该 sight 容器"，则强制可见（不受距离/隐身影响）。
     * <p>
     * 常见用法：阵营 sight（同阵营对象恒可见）、特殊观战/关卡 sight 等。
     */
    default boolean isInSightContainer(CssSight sight, long objGuid) {
        return false;
    }

    /**
     * 对齐 C++ `ISSightLight`：给定 light（通常是英雄/单位）返回其视野半径。
     * <p>
     * 用于实现"多 light 并集"的视野判定：敌方对象只要进入任意一个 light 的范围就应被看到。
     */
    default double getLightRange(long lightObjGuid) {
        return 0.0;
    }

    /**
     * 对齐 C++ `CSSight::m_sightLightSet`：某个 sight 的"额外 light"。
     * <p>
     * 典型用法：Range/场域效果自身提供视野（C++ `AddSightLight(effect, effect, camp)`），
     * 这些 light 不一定是 watcher 的 observer（英雄）。
     */
    default Collection<Long> getExtraLights(CssSight sight) {
        return Collections.emptyList();
    }

    /**
     * 对齐 C++ owner/sight 规则：即使不在距离内，也应当强制可见（按 watcher 维度）。
     * <p>
     * 说明：这是 {@link #isInSightContainer(CssSight, long)} 的 watcher 版本，便于平滑迁移。
     */
    default boolean isAlwaysVisibleToWatcher(long watcherGuid, long objGuid) {
        return false;
    }

    /** 是否敏感对象（对齐 C++ ESSSightObjectType_Sensitive）。 */
    boolean isSensitive(long objGuid);

}
