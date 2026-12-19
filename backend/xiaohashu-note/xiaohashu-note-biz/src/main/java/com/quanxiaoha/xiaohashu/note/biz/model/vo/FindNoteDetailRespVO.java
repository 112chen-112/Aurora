package com.quanxiaoha.xiaohashu.note.biz.model.vo;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.quanxiaoha.xiaohashu.note.biz.service.NoteCatalog.Topic;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class FindNoteDetailRespVO {

    @JsonSerialize(using=ToStringSerializer.class)
    Long id;
    Integer type;
    String title;
    String content;
    List<String> imgUris;
    Long topicId;
    String topicName;
    @JsonSerialize(using=ToStringSerializer.class)
    Long creatorId;
    String creatorName;
    String avatar;
    String videoUri;
    LocalDateTime updateTime;
    Integer visible;
    Long channelId;
    List<Topic> topics;
    long likeTotal;
    long collectTotal;
    long commentTotal;
}
