package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.service.GuideBattleCreationService;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;

/**
 * 把引导战建战收口到全局 actor 线程串行执行的具名命令。
 *
 * <p>身份解析、校验、发号、战斗状态写入与 {@code CreateBattle} 下发 SHALL 全部在本命令的
 * {@link #run()} 内完成，避免连接虚拟线程与全局 actor 并发写普通 {@code long} 发号器。</p>
 */
public class GuideBattleCommand implements Runnable {

    private static final Logger LOGGER = LoggerFactory.getLogger(GuideBattleCommand.class);

    private final GuideBattleCreationService guideBattleCreationService;

    private final UserStatusService userStatusService;

    private final int nsid;

    private final int mapId;

    private final int ntype;

    private final ChannelHandlerContext gateCtx;

    /** 构造引导战建战命令。 */
    public GuideBattleCommand(GuideBattleCreationService guideBattleCreationService,
        UserStatusService userStatusService, int nsid, int mapId, int ntype,
        ChannelHandlerContext gateCtx) {
        this.guideBattleCreationService = guideBattleCreationService;
        this.userStatusService = userStatusService;
        this.nsid = nsid;
        this.mapId = mapId;
        this.ntype = ntype;
        this.gateCtx = gateCtx;
    }

    @Override
    public void run() {
        Long userId = userStatusService.resolveUserIdByNsid(nsid);
        if (userId == null || userId <= 0) {
            LOGGER.warn("Player nsid {} has no bound userId, reject ask guide battle", nsid);
            return;
        }
        guideBattleCreationService.create(userId, nsid, mapId, ntype, gateCtx);
    }
}
