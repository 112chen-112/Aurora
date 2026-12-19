package com.quanxiaoha.xiaohashu.note.biz.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Objects;

@AllArgsConstructor
@Getter
public enum NoteTypeEnum {

    IMAGE_TEXT(0,"图文"),
    VIDEO(1,"视频")
    ;


    public static boolean isValid(Integer e)
    {
        for (NoteTypeEnum value : NoteTypeEnum.values()) {
            if(Objects.equals(value.getCode(),e)) return true;
        }
        return false;
    }

    public static NoteTypeEnum valueOf(Integer code)
    {
        for(NoteTypeEnum typeEnum:NoteTypeEnum.values())
        {
            if(Objects.equals(typeEnum.getCode(),code))
            {
                return typeEnum;
            }

        }
        return null;
    }


    private Integer code;
    private String description;
}
