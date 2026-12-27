package com.gzc.just.play.last.war.common.config;

import java.util.LinkedHashMap;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;

import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import com.gzc.just.play.last.war.common.compat.Environment;
import com.gzc.just.play.last.war.common.config.cs.CfgXml;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * 进程级启动配置读取器（ProcessDao），从 classpath 的 XML 构造 {@link ServerConfig} 快照。
 *
 * <p>复用 {@link CfgXml} 的 classpath 加载与 XXE 防护能力，显式遍历 DOM 子节点收集根节点下的
 * 直接子元素；取值一律显式传入默认值，不做隐式兜底。本类方法均为实例方法（四层契约禁 static）。
 */
@Singleton
public class ServerConfigXml implements ProcessDao {

    /** 由图构造的默认实例。 */
    @Inject
    public ServerConfigXml() {
    }

    /**
     * 加载聚合配置 ServerConfig.xml。
     *
     * @return 聚合配置快照
     */
    public ServerConfig load() {
        return toConfig(CfgXml.loadRoot(ServerConfigConsts.SERVER_CONFIG_RESOURCE));
    }

    /**
     * 加载 C++ 服务器级 XML 原件。
     *
     * @param fileName legacy 目录下的文件名，例如 SSKernelCfg.xml
     * @return 由该 XML 根节点直接子元素构成的不可变配置快照
     */
    public ServerConfig loadLegacy(String fileName) {
        return toConfig(CfgXml.loadRoot(ServerConfigConsts.LEGACY_PREFIX + fileName));
    }

    /**
     * 取文本配置，缺失或空值时返回 defaultValue。
     *
     * @param config 配置快照
     * @param key 配置键
     * @param defaultValue 缺失时的默认值
     * @return 配置文本
     */
    public String textConfig(ServerConfig config, String key, String defaultValue) {
        String value = config.getValues().get(key);
        return value == null || value.isEmpty() ? defaultValue : value;
    }

    /**
     * 取 Nacos 服务地址，容器部署形态允许 NACOS_SERVER_ADDR 环境变量覆盖。
     *
     * <p>覆盖只作用于 Nacos 地址键，其它配置键仍由 {@link #textConfig} 按 XML 快照取值；
     * 未配置环境变量时回落到 XML 的默认值，保持本机 ALL_IN_ONE 形态不变。
     *
     * @param config 启动配置快照
     * @return Nacos 服务地址
     */
    public String nacosServerAddr(ServerConfig config) {
        String override = new Environment().getProperty("NACOS_SERVER_ADDR");
        if (override != null && !override.isBlank()) {
            return override.trim();
        }
        return textConfig(config, "spring.cloud.nacos.discovery.server-addr", "127.0.0.1:8848");
    }

    /**
     * 取注册实例 IP，容器部署形态允许 NACOS_REGISTER_IP 环境变量覆盖。
     *
     * <p>覆盖只作用于注册 IP 键，其它配置键仍由 {@link #textConfig} 按 XML 快照取值；
     * 未配置环境变量时回落到 XML 的默认值，保持本机 ALL_IN_ONE 形态不变。
     *
     * @param config 启动配置快照
     * @return 注册实例 IP
     */
    public String nacosRegisterIp(ServerConfig config) {
        String override = new Environment().getProperty("NACOS_REGISTER_IP");
        if (override != null && !override.isBlank()) {
            return override.trim();
        }
        return textConfig(config, "nacos.service.register.ip", "127.0.0.1");
    }

    /**
     * 取服务监听地址，容器部署形态允许 SERVER_BIND_HOST 环境变量覆盖。
     *
     * <p>键名由各启动壳按服务器类型传入，覆盖只作用于该键；未配置环境变量时回落到
     * XML 的默认值，保持本机 ALL_IN_ONE 形态不变。
     *
     * @param config 启动配置快照
     * @param key 监听地址配置键
     * @return 服务监听地址
     */
    public String serverBindHost(ServerConfig config, String key) {
        String override = new Environment().getProperty("SERVER_BIND_HOST");
        if (override != null && !override.isBlank()) {
            return override.trim();
        }
        return textConfig(config, key, "127.0.0.1");
    }

    /**
     * 取 int 配置，缺失或非法时返回 defaultValue。
     *
     * @param config 配置快照
     * @param key 配置键
     * @param defaultValue 缺失时的默认值
     * @return 配置值
     */
    public int intConfig(ServerConfig config, String key, int defaultValue) {
        String text = textConfig(config, key, null);
        return text == null ? defaultValue : parseInt(text, defaultValue);
    }

    /**
     * 取 long 配置，缺失或非法时返回 defaultValue。
     *
     * @param config 配置快照
     * @param key 配置键
     * @param defaultValue 缺失时的默认值
     * @return 配置值
     */
    public long longConfig(ServerConfig config, String key, long defaultValue) {
        String text = textConfig(config, key, null);
        return text == null ? defaultValue : parseLong(text, defaultValue);
    }

    /**
     * 取 boolean 配置，缺失时返回 defaultValue。
     *
     * @param config 配置快照
     * @param key 配置键
     * @param defaultValue 缺失时的默认值
     * @return 配置值
     */
    public boolean boolConfig(ServerConfig config, String key, boolean defaultValue) {
        String text = textConfig(config, key, null);
        return text == null ? defaultValue : Boolean.parseBoolean(text.trim());
    }

    /** 把根节点下的直接子元素收集为不可变配置快照。 */
    private ServerConfig toConfig(Element root) {
        Map<String, String> values = new LinkedHashMap<>();
        NodeList nodes = root.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            Node node = nodes.item(i);
            if (node.getNodeType() == Node.ELEMENT_NODE) {
                values.put(node.getNodeName(), node.getTextContent().trim());
            }
        }
        return new ServerConfig(values);
    }

    /** 解析 int，非法文本回退到 defaultValue。 */
    private int parseInt(String text, int defaultValue) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    /** 解析 long，非法文本回退到 defaultValue。 */
    private long parseLong(String text, long defaultValue) {
        try {
            return Long.parseLong(text.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
