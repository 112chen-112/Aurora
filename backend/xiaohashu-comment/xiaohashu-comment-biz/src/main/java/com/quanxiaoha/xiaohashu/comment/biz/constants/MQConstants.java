package com.quanxiaoha.xiaohashu.comment.biz.constants;

public interface MQConstants {

    String TOPIC_PUBLISH_COMMENT = "PublishCommentTopic";

    String TOPIC_COUNT_NOTE_COMMENT = "CountNoteCommentTopic";

    String TOPIC_COMMENT_HEAT_UPDATE = "CommentHeatUpdateTopic";

    /**
     * Topic: 评论点赞、取消点赞共用一个 Topic
     */
    String TOPIC_COMMENT_LIKE_OR_UNLIKE = "CommentLikeUnlikeTopic";

    /**
     * Tag 标签：点赞
     */
    String TAG_LIKE = "Like";
    String TAG_UNLIKE = "UnLike";
}
