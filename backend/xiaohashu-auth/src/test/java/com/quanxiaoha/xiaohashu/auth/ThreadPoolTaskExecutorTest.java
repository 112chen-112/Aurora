package com.quanxiaoha.xiaohashu.auth;


import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@SpringBootTest
@Slf4j
public class ThreadPoolTaskExecutorTest {


    @Autowired
    private ThreadPoolTaskExecutor e;

    @Test
    public void test1()
    {
        e.submit(()->{
            log.info("异步输出：abcde");
        });
    }
}
