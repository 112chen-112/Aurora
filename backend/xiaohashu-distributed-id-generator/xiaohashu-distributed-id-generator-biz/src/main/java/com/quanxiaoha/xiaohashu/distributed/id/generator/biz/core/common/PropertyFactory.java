package com.quanxiaoha.xiaohashu.distributed.id.generator.biz.core.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.Properties;

public class PropertyFactory {
    private static final Logger logger = LoggerFactory.getLogger(PropertyFactory.class);
    private static final Properties prop = new Properties();
    static {
        try {
            prop.load(PropertyFactory.class.getClassLoader().getResourceAsStream("leaf.properties"));
            // Leaf reads this file directly, outside Spring's configuration system.
            prop.setProperty("leaf.jdbc.url", System.getenv().getOrDefault("LEAF_JDBC_URL", prop.getProperty("leaf.jdbc.url")));
            prop.setProperty("leaf.snowflake.zk.address", System.getenv().getOrDefault("LEAF_ZK_ADDRESS",
                    prop.getProperty("leaf.snowflake.zk.address")));
            prop.setProperty("leaf.jdbc.username", System.getenv().getOrDefault("MYSQL_USERNAME", prop.getProperty("leaf.jdbc.username", "")));
            prop.setProperty("leaf.jdbc.password", System.getenv().getOrDefault("MYSQL_PASSWORD", prop.getProperty("leaf.jdbc.password", "")));
        } catch (IOException e) {
            logger.warn("Load Properties Ex", e);
        }
    }
    public static Properties getProperties() {
        return prop;
    }
}
