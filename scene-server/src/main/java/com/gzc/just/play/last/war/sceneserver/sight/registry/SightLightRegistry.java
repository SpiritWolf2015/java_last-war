package com.gzc.just.play.last.war.sceneserver.sight.registry;

import java.util.Collection;

import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightLight;

/**
 * 视野光源注册表：提供 guid -> `ISSightLight` 查询与快照。
 */
public interface SightLightRegistry {

    void registerLight(ISSightLight sightLight);

    void unregisterLight(long objGuid);

    ISSightLight getLight(long objGuid);

    Collection<Long> snapshotLightGuids();
}
