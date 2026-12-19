package com.quanxiaoha.xiaohashu.count.biz.constants;

public class RedisKeyConstant {

    private static final String COUNT_USER_KEY_PREFIX = "count:user:";
    public static final String FIELD_FANS_TOTAL = "fansTotal";
    public static final String FIELD_FOLLOWING_TOTAL = "followingTotal";

    public static String buildCountUserKey(Long userId)
    {
        return COUNT_USER_KEY_PREFIX+userId;
    }

    public static final String COUNT_NOTE_KEY_PREFIX = "count:note:";

    public static final String FIELD_LIKE_TOTAL = "likeTotal";

    public static final String FIELD_COLLECT_TOTAL = "CollectTotal";

    public static final String FIELD_NOTE_TOTAL = "NoteTotal";

    /**
     * Hash Field: 笔记评论总数
     */
    public static final String FIELD_COMMENT_TOTAL = "commentTotal";

    public static String buildCountNoteKey(Long noteId)
    {
        return COUNT_NOTE_KEY_PREFIX + noteId;
    }

    /**
     * 评论维度计数 Key 前缀
     */
    private static final String COUNT_COMMENT_KEY_PREFIX = "count:comment:";



    /**
     * Hash Field: 子评论总数
     */
    public static final String FIELD_CHILD_COMMENT_TOTAL = "childCommentTotal";




    /**
     * 构建评论维度计数 Key
     * @param commentId
     * @return
     */
    public static String buildCountCommentKey(Long commentId) {
        return COUNT_COMMENT_KEY_PREFIX + commentId;
    }

}
