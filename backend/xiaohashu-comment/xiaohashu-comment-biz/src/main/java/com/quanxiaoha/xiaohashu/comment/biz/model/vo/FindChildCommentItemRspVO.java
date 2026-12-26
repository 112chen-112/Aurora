package com.quanxiaoha.xiaohashu.comment.biz.model.vo;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder(toBuilder = true)
public class FindChildCommentItemRspVO {

    /**
     * 评论 ID
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long commentId;

    /**
     * 发布者用户 ID
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long userId;

    /**
     * 头像
     */
    private String avatar;

    /**
     * 昵称
     */
    private String nickname;

    /**
     * 评论内容
     */
    private String content;

    /**
     * 评论内容
     */
    private String imageUrl;

    /**
     * 发布时间
     */
    private String createTime;

    /**
     * 被点赞数
     */
    private Long likeTotal;

    // 只在出参副本上设置，公共缓存不存观看者状态。
    private boolean liked;

    /**
     * 回复的用户昵称
     */
    private String replyUserName;

    /**
     * 回复的用户 ID
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long replyUserId;
}