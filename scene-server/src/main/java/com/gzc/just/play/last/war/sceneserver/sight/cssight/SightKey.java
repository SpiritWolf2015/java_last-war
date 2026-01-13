package com.gzc.just.play.last.war.sceneserver.sight.cssight;

import java.util.Objects;

/**
 * Sight 的唯一标识。
 *
 * 对齐 C++ 里 battle 按 camp/ob 构建多 CSSight 的思路；
 * Java 先预留结构，当前阶段默认仅使用 {@link SightType#DEFAULT}。
 */
public final class SightKey {

    private final SightType type;
    /**
     * 阵营或分组：
     * - DEFAULT：通常可为 0
     * - CAMP：可用 camp code
     */
    private final int group;

    public SightKey(SightType type, int group) {
        this.type = type != null ? type : SightType.DEFAULT;
        this.group = group;
    }

    public SightType getType() {
        return type;
    }

    public int getGroup() {
        return group;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof SightKey)) {
            return false;
        }
        SightKey that = (SightKey) o;
        return group == that.group && type == that.type;
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, group);
    }

    @Override
    public String toString() {
        return "SightKey{" + "type=" + type + ", group=" + group + '}';
    }
}
