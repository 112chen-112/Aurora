package com.quanxiaoha.framework.common.util;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import com.quanxiaoha.framework.common.constants.DateConstants;
import lombok.SneakyThrows;
import org.apache.commons.lang3.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

public class JsonUtil {

    private static ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    static {
        //忽略未知属性
        OBJECT_MAPPER.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        //忽略空属性
        OBJECT_MAPPER.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);


        JavaTimeModule javaTimeModule = new JavaTimeModule();
//        javaTimeModule.addSerializer(LocalDateTime.class,new LocalDateTimeSerializer(DateTimeFormatter.ofPattern(DateConstants.Y_M_D_H_M_S_FORMAT)));
//        javaTimeModule.addDeserializer(LocalDateTime.class,new LocalDateTimeDeserializer(DateTimeFormatter.ofPattern(DateConstants.Y_M_D_H_M_S_FORMAT)));
//        OBJECT_MAPPER.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        OBJECT_MAPPER.registerModules(javaTimeModule);
    }

    public static void init(ObjectMapper om)
    {
        OBJECT_MAPPER = om;
    }

    @SneakyThrows
    public static String toJsonString(Object o)
    {
        return OBJECT_MAPPER.writeValueAsString(o);
    }

    public static Function<Object,String> toJsonStr() {
        return JsonUtil::toJsonString;
    }


    @SneakyThrows
    public static <T> T parseObjects(String json,Class<T> clazz)
    {
        if(StringUtils.isBlank(json))
        {
            return null;
        }
        return OBJECT_MAPPER.readValue(json,clazz);
    }

    @SneakyThrows
    public static<K,V> Map<K,V> parseMap(String jsonStr,Class<K> keyClass,Class<V> valueClass)
    {
//        TypeReference<Map<K,V>> typeReference = new TypeReference<Map<K, V>>() {
//        };

        return OBJECT_MAPPER.readValue(jsonStr,
                OBJECT_MAPPER.getTypeFactory().constructMapType(Map.class,keyClass,valueClass));

    }

    public static <T> List<T> parseList(String jsonStr, Class<T> clazz) throws Exception {
        return OBJECT_MAPPER.readValue(jsonStr,
                OBJECT_MAPPER.getTypeFactory().constructCollectionType(List.class, clazz));
    }

    public static <T> Set<T> parseSet(String jsonStr, Class<T> clazz) throws Exception {
        return OBJECT_MAPPER.readValue(jsonStr,
                OBJECT_MAPPER.getTypeFactory().constructCollectionType(Set.class, clazz));
    }

}
