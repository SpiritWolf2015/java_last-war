package com.gzc.just.play.last.war.centralserver.config;

import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * 地图逻辑配置管理器。
 *
 * 移植 C++：
 * - `CCSCfgMgr::LoadMapLogicCfg()`（`CentralServer/CSBattleMgr/CSCfgMgr.cpp:429`）：
 *   读 `./CSBattleMgr/MapLoadCfg.xml`，解析 `<MapLoadCfg>` 下各 `<info>` 的
 *   `MapID` / `NameCn` / `ShowPic` / `PlayerNum` / `PlayerMode`，并断言
 *   `SeatCount == sum(PlayerModel)`。
 * - `CFunction::SplitInt`（`CommonCPlus/Include/FBAll_Const.h:2857`）：把 `"3V3"`
 *   解析为 `[3, 3]`。
 *
 * C++ 用 boost `property_tree::read_xml`，此处以 JDK DOM 等价实现；C++ 的
 * `Assert` 改为抛 `IllegalStateException`（与本项目「配置缺失即启动失败」的取向一致）。
 */
@Component("mapLogicCfgManager")
public class MapLogicCfgManager {

    private static final Logger LOGGER = LoggerFactory.getLogger(MapLogicCfgManager.class);

    /** 与 C++ 一致：相对工作目录的 ./CSBattleMgr/MapLoadCfg.xml，此处放 classpath 下 */
    private static final String CFG_PATH = "CSBattleMgr/MapLoadCfg.xml";

    /** 与 C++ 一致：teamcount[10] */
    private static final int TEAM_COUNT_BUFF_SIZE = 10;

    private final Map<Integer, SMapLogicCfg> mapLogicCfgMap = new LinkedHashMap<>();

    @PostConstruct
    public void init() {
        loadMapLogicCfg();
    }

    /**
     * 加载地图逻辑配置（移植 `CCSCfgMgr::LoadMapLogicCfg`）。
     */
    public void loadMapLogicCfg() {
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(CFG_PATH)) {
            if (in == null) {
                throw new IllegalStateException("Map logic cfg file not found on classpath: " + CFG_PATH);
            }

            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(in);
            doc.getDocumentElement().normalize();

            NodeList infoNodes = doc.getElementsByTagName("info");
            for (int i = 0; i < infoNodes.getLength(); i++) {
                if (!(infoNodes.item(i) instanceof Element info)) {
                    continue;
                }
                int mapId = parseIntOrDefault(info.getAttribute("MapID"), 0);
                if (mapId == 0) {
                    LOGGER.warn("[MapLogicCfg] skip <info> without valid MapID");
                    continue;
                }

                SMapLogicCfg cfg = mapLogicCfgMap.get(mapId);
                if (cfg == null) {
                    cfg = new SMapLogicCfg();
                    mapLogicCfgMap.put(mapId, cfg);
                }
                cfg.setMapId(mapId);
                cfg.setMapName(childText(info, "NameCn", ""));
                cfg.setMapPic(parseIntOrDefault(childText(info, "ShowPic", "0"), 0));
                cfg.setSeatCount(parseIntOrDefault(childText(info, "PlayerNum", "0"), 0));

                String model = childText(info, "PlayerMode", "");
                int[] teamCount = new int[TEAM_COUNT_BUFF_SIZE];
                int found = splitInt(model, teamCount);

                int totalCount = 0;
                for (int k = 0; k < found; k++) {
                    if (teamCount[k] == 0) {
                        break;
                    }
                    totalCount += teamCount[k];
                    cfg.getPlayerModel().add(teamCount[k]);
                }

                if (cfg.getSeatCount() != totalCount) {
                    throw new IllegalStateException(String.format(
                        "[MapLogicCfg] mapId=%d SeatCount(%d) != sum(PlayerModel)(%d), PlayerMode='%s'",
                        mapId, cfg.getSeatCount(), totalCount, model));
                }
            }
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load map logic cfg: " + CFG_PATH, e);
        }

        LOGGER.info("[MapLogicCfg] loaded {} map(s) from {}", mapLogicCfgMap.size(), CFG_PATH);
    }

    /**
     * 取地图逻辑配置（移植 `CCSCfgMgr::GetMapLogicCfg`）。
     *
     * @param mapId 地图 id
     * @return 配置，未找到返回 null（与 C++ `m_cMapLogicCfg[id]` 语义一致）
     */
    public SMapLogicCfg getMapLogicCfg(int mapId) {
        return mapLogicCfgMap.get(mapId);
    }

    /**
     * 移植 C++ `CFunction::SplitInt`：从字符串中依次提取整数，跳过非数字字符。
     *
     * `"3V3"` → `[3, 3]`；受 `buff` 长度限制，返回实际提取到的个数。
     */
    public static int splitInt(String str, int[] buff) {
        if (str == null || buff == null || buff.length == 0) {
            return 0;
        }
        int pos = 0;
        int found = 0;
        while (found < buff.length && pos < str.length()) {
            // 跳到第一个数字字符（或负号 + 数字）
            while (pos < str.length()) {
                char c = str.charAt(pos);
                if (isDigit(c)) {
                    break;
                }
                if (isLeadingMinus(str, pos)) {
                    break;
                }
                pos++;
            }
            if (pos >= str.length()) {
                break;
            }
            // 等价于 C++ 的 atoi(pszTemp)
            buff[found++] = atoi(str, pos);
            // 跳到数字末尾
            while (pos < str.length()) {
                char c = str.charAt(pos);
                if (isDigit(c)) {
                    pos++;
                } else if (isLeadingMinus(str, pos)) {
                    pos++;
                } else {
                    break;
                }
            }
        }
        return found;
    }

    private static int atoi(String str, int start) {
        int i = start;
        boolean negative = false;
        if (i < str.length() && str.charAt(i) == '-') {
            negative = true;
            i++;
        }
        long value = 0;
        while (i < str.length() && isDigit(str.charAt(i))) {
            value = value * 10 + (str.charAt(i) - '0');
            i++;
        }
        return (int) (negative ? -value : value);
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static boolean isLeadingMinus(String str, int pos) {
        return str.charAt(pos) == '-' && pos + 1 < str.length() && isDigit(str.charAt(pos + 1));
    }

    private static String childText(Element parent, String tag, String defaultValue) {
        NodeList nodes = parent.getElementsByTagName(tag);
        if (nodes.getLength() == 0 || nodes.item(0) == null) {
            return defaultValue;
        }
        String text = nodes.item(0).getTextContent();
        return text == null ? defaultValue : text.trim();
    }

    private static int parseIntOrDefault(String text, int defaultValue) {
        if (text == null || text.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
