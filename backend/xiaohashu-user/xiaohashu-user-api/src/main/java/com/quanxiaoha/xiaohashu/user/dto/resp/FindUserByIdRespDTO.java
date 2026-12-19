package com.quanxiaoha.xiaohashu.user.dto.resp;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class FindUserByIdRespDTO {

    @NotNull(message = "用户id不能为空！")
    Long id;
    String nickName;
    String avatar;
    /**
     * 简介
     */
    private String introduction;
}
