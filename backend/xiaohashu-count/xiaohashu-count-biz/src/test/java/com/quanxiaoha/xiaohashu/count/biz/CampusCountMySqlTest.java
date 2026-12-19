package com.quanxiaoha.xiaohashu.count.biz;

import com.quanxiaoha.xiaohashu.count.biz.controller.CountController;
import com.quanxiaoha.xiaohashu.count.biz.controller.CountController.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CampusCountMySqlTest {
    @Test
    @EnabledIfEnvironmentVariable(named = "AURORA_TEST_PORT", matches = "[0-9]+")
    void summariesUseBusinessKeysAndDefaultToZero() {
        var source = new DriverManagerDataSource("jdbc:mysql://127.0.0.1:" + System.getenv("AURORA_TEST_PORT") +
                "/xiaohashu?allowPublicKeyRetrieval=true&useSSL=false&serverTimezone=Asia/Shanghai",
                "campus_test", System.getenv("AURORA_TEST_PASSWORD"));
        var controller = new CountController(new JdbcTemplate(source));
        assertEquals(new NoteCounts(201, 2, 2, 2), controller.note(new NoteKey(201L)).getData());
        assertEquals(new UserCounts(101, 2, 0, 2, 2, 2), controller.user(new UserKey(101L)).getData());
        assertEquals(new NoteCounts(9999, 0, 0, 0), controller.note(new NoteKey(9999L)).getData());
    }
}
