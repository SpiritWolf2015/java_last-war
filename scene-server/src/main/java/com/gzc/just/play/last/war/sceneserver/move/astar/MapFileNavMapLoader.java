package com.gzc.just.play.last.war.sceneserver.move.astar;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * 读取 C++ 侧导出的二进制地图阻挡文件（.map），并构建 {@link GridNavMap}。
 * <p>
 * C++ 侧格式（见 CommonCPlus/Include/FBAll_Const.h + Client ImportMapData.cs）：
 * <pre>
 * [int32 mapId][int32 xCellNum][int32 zCellNum][byte[xCellNum*zCellNum] block]
 * </pre>
 * - block: 0=可走，非0=不可走
 * <p>
 * 三角阻挡（TriBlock）在 C++ 里是从四邻静态方格派生出来的（SSCfgMgr::LoadMapStaticData）。
 */
public final class MapFileNavMapLoader implements InBattleService {

    private static final Logger LOGGER = LoggerFactory.getLogger(MapFileNavMapLoader.class);

    /** 对齐 C++ c_n32CellSize=100。 */
    public static final double DEFAULT_CELL_SIZE = 100.0;

    /** 对齐 C++：默认地图坐标以 (0,0) 为原点，格子索引按 x/z 正方向增长。 */
    public static final double DEFAULT_ORIGIN_X = 0.0;

    public static final double DEFAULT_ORIGIN_Z = 0.0;

    public GridNavMap tryLoad(int mapId) {
        Path p = resolveMapFile(mapId);
        if (p == null) {
            return null;
        }
        try {
            return loadFromFile(mapId, p);
        } catch (Exception e) {
            LOGGER.warn("Failed to load map file for mapId={}, file={}", mapId, p, e);
            return null;
        }
    }

    private GridNavMap loadFromFile(int expectedMapId, Path file) throws IOException {
        byte[] bytes = Files.readAllBytes(file);
        if (bytes.length < 12) {
            throw new IOException("invalid map file, too small: " + file);
        }

        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        int mapId = buf.getInt();
        int width = buf.getInt();
        int height = buf.getInt();

        if (width <= 0 || height <= 0) {
            throw new IOException("invalid map header width/height: " + width + "x" + height + ", file=" + file);
        }

        int expectLen = width * height;
        if (buf.remaining() < expectLen) {
            throw new IOException("invalid map file payload length, expect=" + expectLen + ", actual=" + buf.remaining()
                + ", file=" + file);
        }

        if (expectedMapId > 0 && mapId != expectedMapId) {
            // 允许不一致（比如文件名不是 mapId），但打日志便于排查。
            LOGGER.info("MapId mismatch: expected={}, header={}, file={}", expectedMapId, mapId, file);
        }

        boolean[] staticBlocked = new boolean[expectLen];
        for (int i = 0; i < expectLen; i++) {
            int v = buf.get() & 0xFF;
            staticBlocked[i] = (v != 0);
        }

        // 按 C++ SSCfgMgr::LoadMapStaticData 派生三角静态阻挡。
        TriBlockDir[] triDirs = deriveTriBlocks(width, height, staticBlocked);

        return new GridNavMap(
            DEFAULT_ORIGIN_X,
            DEFAULT_ORIGIN_Z,
            DEFAULT_CELL_SIZE,
            width,
            height,
            staticBlocked,
            triDirs);
    }

    /**
     * 复刻 C++ SSCfgMgr::LoadMapStaticData 的 tri-block 生成逻辑：
     * <ul>
     *   <li>只对非静态方块格子生成</li>
     *   <li>按四邻 Up/Right/Below/Left 的静态方块组合生成四种方向的三角阻挡</li>
     * </ul>
     */
    TriBlockDir[] deriveTriBlocks(int width, int height, boolean[] staticBlocked) {
        TriBlockDir[] out = new TriBlockDir[width * height];
        for (int i = 0; i < out.length; i++) {
            out[i] = TriBlockDir.NONE;
        }

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int idx = y * width + x;
                if (staticBlocked[idx]) {
                    continue;
                }

                int near = 0;
                // C++：Up 是 z+1。
                if (y + 1 < height && staticBlocked[(y + 1) * width + x]) {
                    near += 1;
                }
                if (x + 1 < width && staticBlocked[y * width + (x + 1)]) {
                    near += 2;
                }
                if (y - 1 >= 0 && staticBlocked[(y - 1) * width + x]) {
                    near += 4;
                }
                if (x - 1 >= 0 && staticBlocked[y * width + (x - 1)]) {
                    near += 8;
                }

                // C++ 生成结果是 eIntDir_*，在 SSBattle::LoadMapData 中再映射到 ETriDir。
                // 这里直接生成最终 ETriDir 等价方向（TriBlockDir）。
                if (near == 3) {
                    // Up + Right => eIntDir_BelowLeft => ETriDir_LeftBelow
                    out[idx] = TriBlockDir.LEFT_BELOW;
                } else if (near == 6) {
                    // Right + Below => eIntDir_UpLeft => ETriDir_LeftUp
                    out[idx] = TriBlockDir.LEFT_UP;
                } else if (near == 12) {
                    // Below + Left => eIntDir_UpRight => ETriDir_RightUp
                    out[idx] = TriBlockDir.RIGHT_UP;
                } else if (near == 9) {
                    // Left + Up => eIntDir_BelowRight => ETriDir_RightBelow
                    out[idx] = TriBlockDir.RIGHT_BELOW;
                }
            }
        }
        return out;
    }

    /**
     * 列出候选地图目录中所有 {@code <mapId>.map} 文件的 mapId（去重、升序）。
     *
     * @return 启动期可预加载的地图 ID 列表
     */
    public List<Integer> listAvailableMapIds() {
        Set<Integer> ids = new TreeSet<>();
        for (Path base : candidateDirs()) {
            if (base == null) {
                continue;
            }
            Path dir = base.toAbsolutePath().normalize();
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (Stream<Path> walk = Files.list(dir)) {
                Iterator<Path> it = walk.iterator();
                while (it.hasNext()) {
                    Path file = it.next();
                    if (!Files.isRegularFile(file)) {
                        continue;
                    }
                    String name = file.getFileName().toString();
                    if (name.endsWith(".map")) {
                        try {
                            ids.add(Integer.parseInt(name.substring(0, name.length() - ".map".length())));
                        } catch (NumberFormatException ignored) {
                            // 非 <mapId>.map 命名的文件忽略
                        }
                    }
                }
            } catch (IOException e) {
                LOGGER.debug("Failed to list map dir: {}", dir, e);
            }
        }
        return new ArrayList<>(ids);
    }

    private Path resolveMapFile(int mapId) {
        if (mapId <= 0) {
            return null;
        }
        String fileName = mapId + ".map";
        for (Path base : candidateDirs()) {
            try {
                if (base == null) {
                    continue;
                }
                Path dir = base.toAbsolutePath().normalize();
                Path f = dir.resolve(fileName);
                if (Files.isRegularFile(f)) {
                    return f;
                }
            } catch (Exception ignored) {
                // ignore
            }
        }
        return null;
    }

    private List<Path> candidateDirs() {
        // 允许外部通过环境变量/系统属性指定（便于本地与部署环境切换）。
        String override = System.getProperty("lastwar.map.dir");
        if (override == null || override.isBlank()) {
            override = System.getenv("LASTWAR_MAP_DIR");
        }

        List<Path> candidates = new ArrayList<>();
        if (override != null && !override.isBlank()) {
            candidates.add(Paths.get(override));
        }

        // 工作区默认：与 C++ Bin 目录保持一致。
        candidates.add(Paths.get("c:/lastWar/Server_2015021/Bin/x64/Release/CSBattleMgr/Map"));
        // 运行时相对路径兜底（从 java_last-war 或 scene-server 启动时通常可命中）。
        candidates.add(Paths.get("../Bin/x64/Release/CSBattleMgr/Map"));
        candidates.add(Paths.get("../../Bin/x64/Release/CSBattleMgr/Map"));
        // C++ 源码工程里的地图副本：cpp_lastwar 与 java_last-war 同级，
        // 当前工作区 .map 只在这里（Bin 目录已不存在），缺了它就只能落到兜底地图。
        candidates.add(Paths.get("../cpp_lastwar/conf/CSBattleMgr/Map"));
        candidates.add(Paths.get("../../cpp_lastwar/conf/CSBattleMgr/Map"));
        candidates.add(Paths.get("../cpp_lastwar/Bin/x64/Release/CSBattleMgr/Map"));
        return candidates;
    }
}
