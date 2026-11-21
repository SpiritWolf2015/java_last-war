package com.gzc.just.play.last.war.sceneserver.sight.cssight;

import java.util.List;

/** EventSink（自 CssSightMgr 拆分出的顶层类型）。 */
public interface EventSink {
    void onAppear(long watcherGuid, List<Long> objGuids);

    void onDisappear(long watcherGuid, List<Long> objGuids);
}
