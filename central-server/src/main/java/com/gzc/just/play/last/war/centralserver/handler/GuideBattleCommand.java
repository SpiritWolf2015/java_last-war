package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.centralserver.service.GuideBattleCreationService;

/**
 * 把引导战建战收口到全局 actor 线程串行执行的具名命令。
 *
 * <p>照 {@link SyncAllBattleInfoCommand} 形态：{@code ReportGCMsgHandler} 只做反序列化
 * 与身份解析，校验、发号、战斗状态写入与 {@code CreateBattle} 下发 SHALL 全部在本命令的
 * {@link #run()} 内完成，避免连接虚拟线程与全局 actor 并发写普通 {@code long} 发号器。</p>
 */
public class GuideBattleCommand implements Runnable {

    private final GuideBattleCreationService guideBattleCreationService;

    private final long userId;

    private final int nsid;

    private final int mapId;

    private final int ntype;

    private final ChannelHandlerContext gateCtx;

    /**
     * 构造引导战建战命令。
     *
     * @param guideBattleCreationService 建战业务服务
     * @param userId 玩家 id
     * @param nsid Gate 连接 id，用于客户端下发回包
     * @param mapId 地图 id
     * @param ntype 引导战类型（1=First，2=Second）
     * @param gateCtx Gate 连接上下文
     */
    public GuideBattleCommand(GuideBattleCreationService guideBattleCreationService,
        long userId, int nsid, int mapId, int ntype, ChannelHandlerContext gateCtx) {
        this.guideBattleCreationService = guideBattleCreationService;
        this.userId = userId;
        this.nsid = nsid;
        this.mapId = mapId;
        this.ntype = ntype;
        this.gateCtx = gateCtx;
    }

    @Override
    public void run() {
        guideBattleCreationService.create(userId, nsid, mapId, ntype, gateCtx);
    }
}
