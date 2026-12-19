package com.quanxiaoha.xiaohashu.search.model.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NoteIndexRefreshMqDTO {

    private Long noteId;

    private String reason;

    private Long timestamp;
}
