package com.gzc.just.play.last.war.sceneserver.sight.cssight;

import java.util.Objects;

/**
 * Sight 的唯一标识。
 *
 * <p>由 {@link SightGroup}（分组类型）和 {@code group}（分组 ID）共同组成 Key。
 *
 * <p>{@link SightType} 描述视野判定机制（DEFAULT/OB），
 * {@link SightGroup} 描述视野分组（DEFAULT/CAMP/SPECIAL），
 * 两个维度正交，分别对应 C++ 的 ESightType 和多个 CSSight 实例设计。
 */
public final class SightKey {

    private final SightGroup groupType;
    /**
     * 分组 ID：
     * - DEFAULT：通常可为 0
     * - CAMP：阵营 ID
     * - SPECIAL：关卡/阶段 ID
     */
    private final int group;

    public SightKey(SightGroup groupType, int group) {
        this.groupType = groupType != null ? groupType : SightGroup.DEFAULT;
        this.group = group;
    }

    public SightGroup getGroupType() {
        return groupType;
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
        return group == that.group && groupType == that.groupType;
    }

    @Override
    public int hashCode() {
        return Objects.hash(groupType, group);
    }

    @Override
    public String toString() {
        return "SightKey{" + "groupType=" + groupType + ", group=" + group + '}';
    }
}
