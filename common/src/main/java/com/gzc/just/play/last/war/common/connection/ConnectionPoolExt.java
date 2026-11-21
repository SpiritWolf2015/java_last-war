package com.gzc.just.play.last.war.common.connection;

import io.netty.channel.Channel;

/** ConnectionPool 的关闭辅助。 */
public class ConnectionPoolExt {
    public static void closeAll(ConnectionPool pool) {
        Channel channel;
        while ((channel = pool.getConnection()) != null) {
            channel.close();
        }
    }
}
