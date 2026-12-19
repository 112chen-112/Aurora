package com.quanxiaoha.xiaohashu.data.align.constants;

public class RedisKeyConstants {

    /**
     * 布隆过滤器：日增量变更数据，用户笔记点赞，取消点赞 前缀
     */
    public static final String BLOOM_TODAY_NOTE_LIKE_USER_ID_LIST_LEY = "bloom:dataAlign:note:likes:userId:";

    public static final String BLOOM_TODAY_NOTE_LIKE_NOTE_ID_LIST_KEY = "bloom:dataAlign:note:likes:noteId:";
    /**
     * 构建完整的布隆过滤器：日增量变更数据，用户笔记点赞，取消点赞 KEY
     * @param date
     * @return
     */
    public static String buildBloomUserNoteLikeNoteIdListKey(String date) {
        return BLOOM_TODAY_NOTE_LIKE_NOTE_ID_LIST_KEY + date;
    }
    public static String buildBloomUserNoteLikeUserIdListKey(String date)
    {
        return BLOOM_TODAY_NOTE_LIKE_USER_ID_LIST_LEY+date;
    }
    public static final String BLOOM_TODAY_NOTE_COLLECT_USER_ID_LIST_KEY = "bloom:dataAlign:note:collects:userId:";
    public static final String BLOOM_TODAY_NOTE_COLLECT_NOTE_ID_LIST_KEY = "bloom:dataAlign:note:collects:noteId:";

    public static String buildBloomUserNoteCollectUserIdListKey(String date) {
        return BLOOM_TODAY_NOTE_COLLECT_USER_ID_LIST_KEY + date;
    }
    public static String buildBloomUserNoteCollectNoteIdListKey(String date)
    {
        return BLOOM_TODAY_NOTE_COLLECT_NOTE_ID_LIST_KEY + date;
    }

    public static final String BLOOM_TODAY_USER_NOTE_OPERATOR_LIST_KEY = "bloom:dataAlign:user:note:operators:";
    public static String buildBloomUserNoteOperateListKey(String date) {
        return BLOOM_TODAY_USER_NOTE_OPERATOR_LIST_KEY + date;
    }

    public static final String BLOOM_TODAY_USER_FOLLOW_LIST_KEY = "bloom:dataAlign:user:follows:";
    public static final String BLOOM_TODAY_USER_FANS_LIST_KEY =  "bloom:dataAlign:user:fans:";

    public static String buildBloomUserFollowListKey(String date) {
        return BLOOM_TODAY_USER_FOLLOW_LIST_KEY + date;
    }

    /**
     * 构建完整的布隆过滤器：日增量变更数据，用户粉丝数 KEY
     * @param date
     * @return
     */
    public static String buildBloomUserFansListKey(String date) {
        return BLOOM_TODAY_USER_FANS_LIST_KEY + date;
    }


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

    public static String buildCountNoteKey(Long noteId)
    {
        return COUNT_NOTE_KEY_PREFIX + noteId;
    }
}
