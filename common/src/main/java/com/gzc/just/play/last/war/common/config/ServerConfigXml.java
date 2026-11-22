package com.gzc.just.play.last.war.common.config;

import java.util.LinkedHashMap;
import java.util.Map;

import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import com.gzc.just.play.last.war.common.config.cs.CfgXml;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * 进程级启动配置读取器（ProcessDao），从 classpath 的 XML 构造 {@link ServerConfig} 快照。
 *
 * <p>复用 {@link CfgXml} 的 classpath 加载与 XXE 防护能力，显式遍历 DOM 子节点收集根节点下的
 * 直接子元素；取值一律显式传入默认值，不做隐式兜底。本类方法均为实例方法（四层契约禁 static）。
 */
public class ServerConfigXml implements ProcessDao {

    /** 聚合配置资源名。 */
    private static final String SERVER_CONFIG_RESOURCE = "ServerConfig.xml";

    /** C++ 原件集中存放目录前缀。 */
    private static final String LEGACY_PREFIX = "legacy/";

    /**
     * 加载聚合配置 ServerConfig.xml。
     *
     * @return 聚合配置快照
     */
    public ServerConfig load() {
        return toConfig(CfgXml.loadRoot(SERVER_CONFIG_RESOURCE));
    }

    /**
     * 加载 C++ 服务器级 XML 原件。
     *
     * @param fileName legacy 目录下的文件名，例如 SSKernelCfg.xml
     * @return 由该 XML 根节点直接子元素构成的不可变配置快照
     */
    public ServerConfig loadLegacy(String fileName) {
        return toConfig(CfgXml.loadRoot(LEGACY_PREFIX + fileName));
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
