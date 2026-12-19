package com.quanxiaoha.xiaohashu.data.align.model.dto;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class CollectUnCollectNoteMqDTO {

    Long userId;
    Long noteId;
    Integer status;
    LocalDateTime createTime;
    Long noteCreatorId;
}
