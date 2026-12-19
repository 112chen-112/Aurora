package com.quanxiaoha.xiaohashu.kv.dto.req;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record DeleteCommentContentReqDTO(
        @NotNull Long noteId,
        @NotBlank @Pattern(regexp = "[0-9]{4}-(0[1-9]|1[0-2])") String yearMonth,
        @NotBlank String contentId) {}
