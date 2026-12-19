package com.quanxiaoha.xiaohashu.note.biz.model.vo;



import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
public class PublishNoteReqVO {

    @NotNull(message = "笔记类型不能为空！")
    private Integer type;

    private List<String> imgUris;

    private String videoUri;

    @NotBlank
    @Size(max=64)
    private String title;

    private String content;

    private Long topicId;

    // 兼容原版 Vue 的混合数组，整数为已有 ID，字符串为新名称。
    @Size(max=10)
    private List<JsonNode> topics;

    private Long channelId;

    @Size(max=10)
    private List<Long> topicIds;

    @Size(max=10)
    private List<String> newTopicNames;
}
