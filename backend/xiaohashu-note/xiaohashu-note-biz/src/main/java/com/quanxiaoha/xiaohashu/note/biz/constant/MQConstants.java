package com.quanxiaoha.xiaohashu.note.biz.constant;

public class MQConstants {

    /**
     * Topic 主题：删除笔记本地缓存
     */
    public static final String TOPIC_DELETE_NOTE_LOCAL_CACHE = "DeleteNoteLocalCacheTopic";

    public static final String TOPIC_DELAY_DELETE_NOTE_REDIS_CACHE = "DeleteNoteRedisCacheTopic";

    public static final String  TOPIC_LIKE_OR_UNLIKE = "LikeOrUnLikeTopic";

    public static final String TOPIC_COUNT_NOTE_LIKE = "CountNoteLikeTopic";

    public static final String TAG_LIKE = "Like";

    public static final String TAG_UNLIKE = "UnLike";

    public static final String TOPIC_COLLECT_OR_UNCOLLECT = "CollectOrUnCollectTopic";

    public static final String TAG_COLLECT = "Collect";

    public static final String TAG_UnCollect = "UnCollect";

    public static final String TOPIC_COUNT_NOTE_COLLECT = "CountNoteCollectTopic";

    public static final String TOPIC_NOTE_OPERATE = "NoteOperateTopic";

    public static final String TAG_PUBLISH_NOTE = "PublishNoteTag";

    public static final String TAG_DELETE_NOTE = "DeleteNoteTag";



}
