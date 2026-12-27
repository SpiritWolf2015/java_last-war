package com.gzc.just.play.last.war.sceneserver.config;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * SceneServer 本地配置（移植 C++ SSCfgMgr::Initialize 与 SSCfgMgrExt 的本地加载部分）。
 *
 * 与 CS 下发的全局表不同，这些配置由 SS 自己从资源里读取：地图物件、地图几何、
 * SS_* 地图与野外/祭坛布点、新手引导脚本（按 mapId / taskId 索引）。
 *
 * 当前阶段按「条目 + 字段」的通用模型加载（保留原始字段名与文本），保证文件被
 * 解析并可查询；后续按消费点需要再做字段级建模。
 */
@Singleton
public class SsLocalCfgManager implements ProcessDao {

    /** 由图构造的默认实例。 */
    @Inject
    public SsLocalCfgManager() {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(SsLocalCfgManager.class);

    private final Map<String, List<Map<String, String>>> tables = new LinkedHashMap<>();

    public void init() {
        load("MapObjCfg", SsLocalCfgConsts.DIR + "MapObjCfg.xml");
        load("SS_HeroBirthConfig", SsLocalCfgConsts.DIR + "MapConfig/SS_HeroBirthConfig.xml");
        load("SS_SoldierWaypoints", SsLocalCfgConsts.DIR + "MapConfig/SS_SoldierWaypoints.xml");
        load("SS_MapBaseConfig", SsLocalCfgConsts.DIR + "MapConfig/SS_MapBaseConfig.xml");
        load("SS_AltarConfig", SsLocalCfgConsts.DIR + "MapConfig/SS_AltarConfig.xml");
        load("SS_DelayConfig", SsLocalCfgConsts.DIR + "MapConfig/SS_DelayConfig.xml");
        load("SS_CreepsConfig", SsLocalCfgConsts.DIR + "MapConfig/SS_CreepsConfig.xml");
        load("SS_bornhero", SsLocalCfgConsts.DIR + "SSGuideCfg/SS_bornhero.xml");
        load("SS_bornnpc", SsLocalCfgConsts.DIR + "SSGuideCfg/SS_bornnpc.xml");
        load("SS_userHero", SsLocalCfgConsts.DIR + "SSGuideCfg/SS_userHero.xml");
        load("SS_BuildBeHurt", SsLocalCfgConsts.DIR + "SSGuideCfg/SS_BuildBeHurt.xml");
        LOGGER.info("[SsLocalCfg] loaded tables: {}", tables.size());
    }

    /** 通用加载：根元素下的 info（或其它一级子元素）条目化为字段映射 */
    public void load(String tableName, String resourcePath) {
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(resourcePath)) {
            if (in == null) {
                LOGGER.warn("[SsLocalCfg] resource not found: {}", resourcePath);
                return;
            }
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            DocumentBuilder builder = factory.newDocumentBuilder();
            Element root = builder.parse(in).getDocumentElement();

            List<Map<String, String>> rows = new ArrayList<>();
            NodeList children = root.getChildNodes();
            for (int i = 0; i < children.getLength(); i++) {
                Node node = children.item(i);
                if (node.getNodeType() != Node.ELEMENT_NODE) {
                    continue;
                }
                Element element = (Element) node;
                Map<String, String> fields = new LinkedHashMap<>();
                // 属性（如 un32ID / number / mapId）
                for (int a = 0; a < element.getAttributes().getLength(); a++) {
                    Node attr = element.getAttributes().item(a);
                    fields.put("@" + attr.getNodeName(), attr.getNodeValue());
                }
                NodeList fieldsNodes = element.getChildNodes();
                for (int f = 0; f < fieldsNodes.getLength(); f++) {
                    Node fieldNode = fieldsNodes.item(f);
                    if (fieldNode.getNodeType() != Node.ELEMENT_NODE) {
                        continue;
                    }
                    fields.put(fieldNode.getNodeName(),
                        fieldNode.getTextContent() == null ? "" : fieldNode.getTextContent().trim());
                }
                rows.add(fields);
            }
            tables.put(tableName, rows);
            LOGGER.info("[SsLocalCfg] {} loaded rows={} ({})", tableName, rows.size(), resourcePath);
        } catch (Exception e) {
            LOGGER.error("[SsLocalCfg] failed to load " + resourcePath, e);
        }
    }

    public List<Map<String, String>> getTable(String tableName) {
        return tables.getOrDefault(tableName, List.of());
    }

    public int size(String tableName) {
        return getTable(tableName).size();
    }

    public Map<String, Integer> snapshot() {
        Map<String, Integer> snapshot = new LinkedHashMap<>();
        for (Map.Entry<String, List<Map<String, String>>> entry : tables.entrySet()) {
            snapshot.put(entry.getKey(), entry.getValue().size());
        }
        return snapshot;
    }
}
