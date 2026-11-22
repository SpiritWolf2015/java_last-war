package com.gzc.just.play.last.war.common.compat;

import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.Properties;
import java.util.logging.Logger;
import javax.sql.DataSource;

/** 基于 {@code DriverManager} 的轻量数据源（无 Spring 依赖的自有等价类型）。 */
public class DriverManagerDataSource implements DataSource {

    private String url;

    private Properties connectionProperties = new Properties();

    /**
     * 设置驱动类名。
     *
     * @param driverClassName 驱动类名
     */
    public void setDriverClassName(String driverClassName) {
        try {
            Class.forName(driverClassName);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("JDBC driver not found: " + driverClassName, e);
        }
    }

    /**
     * 设置连接 URL。
     *
     * @param newUrl 连接 URL
     */
    public void setUrl(String newUrl) {
        this.url = newUrl;
    }

    /**
     * 设置连接属性。
     *
     * @param properties 连接属性
     */
    public void setConnectionProperties(Properties properties) {
        this.connectionProperties = properties == null ? new Properties() : properties;
    }

    @Override
    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(url, connectionProperties);
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        Properties merged = new Properties();
        merged.putAll(connectionProperties);
        merged.put("user", username);
        merged.put("password", password);
        return DriverManager.getConnection(url, merged);
    }

    @Override
    public PrintWriter getLogWriter() {
        return null;
    }

    @Override
    public void setLogWriter(PrintWriter out) {
        // 轻量数据源不持有日志写入器
    }

    @Override
    public void setLoginTimeout(int seconds) {
        // 轻量数据源不设置登录超时
    }

    @Override
    public int getLoginTimeout() {
        return 0;
    }

    @Override
    public Logger getParentLogger() throws SQLFeatureNotSupportedException {
        throw new SQLFeatureNotSupportedException("parent logger is not supported");
    }

    @Override
    public <T> T unwrap(Class<T> iface) throws SQLException {
        if (iface.isInstance(this)) {
            return iface.cast(this);
        }
        throw new SQLException("Not a wrapper for " + iface.getName());
    }

    @Override
    public boolean isWrapperFor(Class<?> iface) {
        return iface.isInstance(this);
    }
}
