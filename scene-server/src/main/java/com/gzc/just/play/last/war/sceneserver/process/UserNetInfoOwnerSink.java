package com.gzc.just.play.last.war.sceneserver.process;

/**
 * 用户网络索引在进程全局 actor 线程内的窄接口：命令只依赖本接口，SHALL NOT 直接依赖上层 service 契约。
 */
public interface UserNetInfoOwnerSink {

    /** 在 owner 线程内登记 guid 到 (gsid,gcnid) 的映射。 */
    void updateUserNetInfoInOwnerThread(long guid, int gateServerId, int gameClientNetId);

    /** 在 owner 线程内清理 guid 网络索引。 */
    void clearUserNetInfoInOwnerThread(long guid);

    /** 在 owner 线程内按 (gsid,nsid) 反查 guid，未登记时返回 null。 */
    Long resolveGuidByNetInfoInOwnerThread(int gsid, int nsid);
}
