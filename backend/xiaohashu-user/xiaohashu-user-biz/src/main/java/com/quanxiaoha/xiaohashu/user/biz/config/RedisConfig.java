package com.quanxiaoha.xiaohashu.user.biz.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

@Configuration
public class RedisConfig {

    @Bean
    public RedisTemplate<String,Object> redisTemplate(RedisConnectionFactory redisConnectionFactory)
    {
        RedisTemplate<String,Object> r = new RedisTemplate<>();
        r.setConnectionFactory(redisConnectionFactory);

        //确保key是可读的String
        r.setHashKeySerializer(new StringRedisSerializer());
        r.setKeySerializer(new StringRedisSerializer());

        //确保value序列化为json
        Jackson2JsonRedisSerializer<Object> j = new Jackson2JsonRedisSerializer<>(Object.class);
        r.setValueSerializer(j);
        r.setHashValueSerializer(j);

        r.afterPropertiesSet();
        return r;


    }
}
