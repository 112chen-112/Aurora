package com.quanxiaoha.xiaohashu.count.biz.constants;

public interface MQConstants {


    /**
     * Topic: 关注数计数
     */
    String TOPIC_COUNT_FOLLOWING = "CountFollowingTopic";

    /**
     * Topic: 粉丝数计数
     */
    String TOPIC_COUNT_FANS = "CountFansTopic";

    String TOPIC_COUNT_FANS_2_DB = "CountFans2DB";

    String TOPIC_COUNT_FOLLOWING_2_DB = "CountFollowing2DBTopic";

    String TOPIC_COUNT_NOTE_COMMENT = "CountNoteCommentTopic";

    String TOPIC_COUNT_NOTE_LIKES = "CountNoteLikeTopic";

    String TOPIC_COUNT_LIKES_2_DB = "CountLikes2DBTopic";




    String TOPIC_COUNT_NOTE_COLLECT = "CountNoteCollectTopic";

    String TOPIC_COUNT_NOTE_COLLECT_2_DB = "CountNoteCollect2DBTopic";


    String TOPIC_NOTE_OPERATE = "NoteOperateTopic";

    String TAG_PUBLISH_NOTE = "PublishNoteTag";

    String TAG_DELETE_NOTE = "DeleteNoteTag";

    String TOPIC_COMMENT_HEAT_UPDATE = "CommentHeatUpdateTopic";

    String TOPIC_COMMENT_LIKE_OR_UNLIKE = "CommentLikeUnlikeTopic";
    String TOPIC_COUNT_COMMENT_LIKE_2_DB = "CountCommentLike2DBTTopic";

    /**
     * Topic: 笔记搜索索引刷新
     */
    String TOPIC_NOTE_INDEX_REFRESH = "NoteIndexRefreshTopic";

    /**
     * Topic: 用户搜索索引刷新
     */
    String TOPIC_USER_INDEX_REFRESH = "UserIndexRefreshTopic";
}
