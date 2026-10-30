package com.gzc.just.play.last.war.sceneserver.sight.registry;

import java.util.Collection;

import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;

/**
 * 视野对象注册表：提供 guid -> `ISSightObject` 查询与快照。
 */
public interface SightObjectRegistry {

    void registerObject(ISSightObject sightObject);

    void unregisterObject(long objGuid);

    ISSightObject getObject(long objGuid);

    Collection<Long> snapshotObjectGuids();
}
