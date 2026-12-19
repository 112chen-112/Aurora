package com.quanxiaoha.framework.common.util;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 普通 Redis 可用精确集合保存去重记录。两种模式的 Key 隔离，防止切换时类型冲突。 */
public final class RedisMembership {
    private static final boolean USE_SETS = "set".equalsIgnoreCase(System.getenv("REDIS_MEMBERSHIP"));
    private static final Map<String, String> SCRIPTS = new ConcurrentHashMap<>();

    private RedisMembership() {}

    public static String key(String bloomKey) {
        return USE_SETS ? "set:" + bloomKey : bloomKey;
    }

    public static String script(String name) {
        return SCRIPTS.computeIfAbsent(name, RedisMembership::load);
    }

    private static String load(String name) {
        try (var input = RedisMembership.class.getResourceAsStream("/lua/" + name)) {
            if (input == null) throw new IllegalArgumentException("Missing Redis script " + name);
            String lua = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            return USE_SETS ? lua.replace("BF.EXISTS", "SISMEMBER").replace("BF.ADD", "SADD") : lua;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
