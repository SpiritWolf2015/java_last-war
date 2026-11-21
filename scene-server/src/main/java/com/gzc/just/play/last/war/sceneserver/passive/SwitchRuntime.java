package com.gzc.just.play.last.war.sceneserver.passive;

import java.util.ArrayList;
import java.util.List;

/** SwitchRuntime（自 PassiveSkillManager 拆分出的顶层类型）。 */
public final class SwitchRuntime {
    public boolean open;

    public final List<Long> passiveUniqueIds = new ArrayList<>();
}
