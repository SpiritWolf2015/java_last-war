package com.gzc.just.play.last.war.sceneserver.battle.system;

/**
 * 视野通知所需的绑定子对象补发入口窄接口：由本场 {@link SightSystem} 承接，
 * 供进程级 {@code SightNotifyService} 持有，避免跨契约族直接引用视野系统实现类型。
 */
public interface SightNotifyTargetAccess {

    /** 按 watcher 补发绑定子对象的出现通知。 */
    void notifyBoundChildAppearForWatcher(long watcherGuid, long parentObjGuid);

    /** 按 watcher 补发绑定子对象的消失通知。 */
    void notifyBoundChildDisappearForWatcher(long watcherGuid, long parentObjGuid);
}
