package com.quanxiaoha.xiaohashu.note.biz.constant;


public class RedisKeyConstants {

    private static final String NOTE_DETAIL_KEY = "note:detail:";

    public static String buildNoteDetailKey(Long id)
    {
        return NOTE_DETAIL_KEY+id;
    }
    public static final String BLOOM_USER_NOTE_LIKE_LIST_KEY = "bloom:note:likes:";
    public static String buildBloomUserNoteLikeListKey(Long userId)
    {
        return BLOOM_USER_NOTE_LIKE_LIST_KEY+userId;
    }

    private static final String USER_NOTE_LIKE_ZSET_KEY = "user:note:likes:";
    public static String buildUserNoteLikesKey(Long userId)
    {
        return USER_NOTE_LIKE_ZSET_KEY+userId;
    }


    public static final String BLOOM_USER_NOTE_COLLECT_LIST_KEY = "bloom:note:collects:";
    public static String buildBloomUserNoteCollectListKey(Long userId) {
        return BLOOM_USER_NOTE_COLLECT_LIST_KEY + userId;
    }
    public static final String USER_NOTE_COLLECT_ZSET_KEY = "user:note:collects:";
    public static String buildUserNoteCollectZSetKey(Long userId) {
        return USER_NOTE_COLLECT_ZSET_KEY + userId;
    }
}
