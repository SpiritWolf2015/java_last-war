package com.gzc.just.play.last.war.sceneserver.process;

import java.util.Collection;
import java.util.Set;

import com.gzc.just.play.last.war.sceneserver.buff.BuffInstance;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillInstance;
import com.gzc.just.play.last.war.sceneserver.sight.object.LinkSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.object.RangeSightObject;

/**
 * 视野出入事件通知窄接口：由 {@link SightNotifyService} 承接，
 * 供视野系统、SightObject 与 {@code SightContext} 持有，
 * 避免跨契约族直接引用具体 service 实现类型。
 */
public interface SightNotifyAccess {

    void sendUnitAppear(long watcherGuid, GameUnit unit, long nowMillis, boolean includeSummonLifeSnapshot);

    void sendUnitDisappear(long watcherGuid, GameUnit unit, long nowMillis);

    void sendUnitsAppear(long watcherGuid, Collection<GameUnit> units, long nowMillis,
        boolean includeSummonLifeSnapshot);

    void sendUnitsAppearToWatchers(Set<Long> watcherGuids, Collection<GameUnit> units, long nowMillis,
        boolean includeSummonLifeSnapshot);

    void sendUnitsDisappear(long watcherGuid, Collection<GameUnit> units, long nowMillis);

    void sendUnitsDisappearToWatchers(Set<Long> watcherGuids, Collection<GameUnit> units, long nowMillis,
        long delayTimeMs);

    void sendDisappearInfo(long watcherGuid, Collection<Long> objGuids);

    void sendRangeAppear(long watcherGuid, RangeSightObject sightObject);

    void sendRangeAppearToWatchers(Set<Long> watcherGuids, RangeSightObject sightObject);

    void sendRangeDisappear(long watcherGuid, RangeSightObject sightObject);

    void sendRangeDisappearToWatchers(Set<Long> watcherGuids, RangeSightObject sightObject);

    void sendLinkAppear(long watcherGuid, LinkSightObject sightObject);

    void sendLinkAppearToWatchers(Set<Long> watcherGuids, LinkSightObject sightObject);

    void sendLinkDisappear(long watcherGuid, LinkSightObject sightObject);

    void sendLinkDisappearToWatchers(Set<Long> watcherGuids, LinkSightObject sightObject);

    void sendBuffAppear(long watcherGuid, BuffInstance buff, long nowMillis);

    void sendBuffAppearToWatchers(Set<Long> watcherGuids, BuffInstance buff, long nowMillis);

    void sendBuffDisappear(long watcherGuid, BuffInstance buff);

    void sendBuffDisappearToWatchers(Set<Long> watcherGuids, BuffInstance buff);

    void sendPassiveAppear(long watcherGuid, PassiveSkillInstance passive);

    void sendPassiveAppearToWatchers(Set<Long> watcherGuids, PassiveSkillInstance passive);

    void sendPassiveDisappear(long watcherGuid, PassiveSkillInstance passive);

    void sendPassiveDisappearToWatchers(Set<Long> watcherGuids, PassiveSkillInstance passive);
}
