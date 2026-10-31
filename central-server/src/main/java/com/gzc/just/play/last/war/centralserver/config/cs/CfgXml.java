package com.gzc.just.play.last.war.centralserver.config.cs;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * 配置 XML 读取工具（移植 C++ boost::property_tree::read_xml 的等价能力）。
 *
 * 与 {@code MapLogicCfgManager} 同范式：classpath 定位资源 + JDK DOM 解析；
 * 取值一律显式给默认值，不做隐式兜底。
 */
public final class CfgXml {

    private CfgXml() {
    }

    /** 加载 classpath 资源并返回根元素；失败直接抛异常（配置缺失属于启动失败） */
    public static Element loadRoot(String path) {
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Config resource not found on classpath: " + path);
            }
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            // 禁用外部实体与 DTD，避免解析外部 XML 时的 XXE 风险
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(in);
            return doc.getDocumentElement();
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load config resource: " + path, e);
        }
    }

    public static List<Element> children(Element parent, String tag) {
        List<Element> result = new ArrayList<>();
        if (parent == null) {
            return result;
        }
        NodeList nodes = parent.getElementsByTagName(tag);
        for (int i = 0; i < nodes.getLength(); i++) {
            Node node = nodes.item(i);
            if (node.getNodeType() == Node.ELEMENT_NODE && node.getParentNode() == parent) {
                result.add((Element) node);
            }
        }
        return result;
    }

    public static String textOf(Element parent, String tag, String defaultValue) {
        List<Element> children = children(parent, tag);
        if (children.isEmpty()) {
            return defaultValue;
        }
        String text = children.get(0).getTextContent();
        return text == null || text.isBlank() ? defaultValue : text.trim();
    }

    public static int intOf(Element parent, String tag, int defaultValue) {
        String text = textOf(parent, tag, null);
        return text == null ? defaultValue : (int) parseDouble(text, defaultValue);
    }

    public static long longOf(Element parent, String tag, long defaultValue) {
        String text = textOf(parent, tag, null);
        return text == null ? defaultValue : (long) parseDouble(text, defaultValue);
    }

    public static float floatOf(Element parent, String tag, float defaultValue) {
        String text = textOf(parent, tag, null);
        return text == null ? defaultValue : (float) parseDouble(text, defaultValue);
    }

    public static boolean boolOf(Element parent, String tag, boolean defaultValue) {
        String text = textOf(parent, tag, null);
        return text == null ? defaultValue : parseDouble(text, 0) != 0;
    }

    public static String attrOf(Element element, String name, String defaultValue) {
        String value = element.getAttribute(name);
        return value == null || value.isBlank() ? defaultValue : value.trim();
    }

    public static int attrIntOf(Element element, String name, int defaultValue) {
        String value = attrOf(element, name, null);
        return value == null ? defaultValue : (int) parseDouble(value, defaultValue);
    }

    /** 逗号分隔的整数列表（C++ 里大量使用）；超过 max 的部分截断 */
    public static int[] intListOf(Element parent, String tag, int max) {
        String text = textOf(parent, tag, null);
        return parseIntList(text, max);
    }

    public static int[] parseIntList(String text, int max) {
        int[] result = new int[Math.max(0, max)];
        if (text == null || text.isBlank()) {
            return result;
        }
        String[] parts = text.split(",");
        for (int i = 0; i < parts.length && i < max; i++) {
            String part = parts[i].trim();
            if (!part.isEmpty()) {
                result[i] = (int) parseDouble(part, 0);
            }
        }
        return result;
    }

    /** C++ 的 cEmitPos / cOnHitPos：逗号分隔 3 段，各段 /1000 */
    public static float[] posOf(Element parent, String tag) {
        float[] result = new float[3];
        String text = textOf(parent, tag, null);
        if (text == null || text.isBlank()) {
            return result;
        }
        String[] parts = text.split(",");
        for (int i = 0; i < parts.length && i < 3; i++) {
            String part = parts[i].trim();
            if (!part.isEmpty()) {
                result[i] = (float) (parseDouble(part, 0) / 1000.0);
            }
        }
        return result;
    }

    private static double parseDouble(String text, double defaultValue) {
        try {
            return Double.parseDouble(text.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    /** 逗号分隔列表的元素个数（C++ 用三列表长度一致性做校验） */
    public static int listSize(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        return text.split(",").length;
    }
}
