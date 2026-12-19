package com.quanxiaoha.xiaohashu.search.model.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserIndexRefreshMqDTO {

    private Long userId;

    private String reason;

    private Long timestamp;
}
