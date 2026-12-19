package com.quanxiaoha.xiaohashu.note.biz.controller;

import com.quanxiaoha.framework.biz.context.holder.LoginUserContextHolder;
import com.quanxiaoha.framework.common.exception.BizException;
import com.quanxiaoha.framework.common.response.PageResponse;
import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.xiaohashu.note.biz.enums.ResponseCodeEnum;
import com.quanxiaoha.xiaohashu.note.biz.service.NoteCatalog;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequiredArgsConstructor
public class NoteBrowseController {
    private final JdbcTemplate db;
    private final NoteCatalog catalog;

    public record TopicFilter(String keyword) {}
    public record Discover(Long channelId, Integer pageNo) {}
    public record Profile(Long userId, Integer type, Integer pageNo) {}
    public record NoteKey(Long noteId) {}

    @PostMapping("/channel/list")
    public Response<?> channels() {
        return Response.success(db.queryForList("SELECT id,name FROM t_channel WHERE is_deleted=0 ORDER BY id"));
    }

    @PostMapping("/topic/list")
    public Response<?> topics(@RequestBody(required=false) TopicFilter filter) {
        String word = filter == null || filter.keyword()==null ? "" : filter.keyword().strip();
        return Response.success(db.queryForList("""
                SELECT id,name FROM t_topic WHERE is_deleted=0 AND LOCATE(?,name)>0 ORDER BY name,id LIMIT 30
                """,word));
    }

    @PostMapping("/discover/note/list")
    public PageResponse<?> discover(@RequestBody Discover req) {
        boolean filtered = req.channelId()!=null && req.channelId()!=0;
        return cards("", " AND n.visible=0" + (filtered ? " AND n.channel_id=?" : ""),
                "n.create_time", req.pageNo(), filtered ? List.of(req.channelId()) : List.of());
    }

    @PostMapping("/profile/note/list")
    public PageResponse<?> profile(@RequestBody Profile req) {
        Long viewer = LoginUserContextHolder.getUserId();
        Long target = req.userId()==null ? viewer : req.userId();
        if (target==null) throw new BizException(ResponseCodeEnum.PARAM_NOT_VALID);
        int type = req.type()==null ? 1 : req.type();
        String visibility = target.equals(viewer) ? " AND (n.visible=0 OR n.creator_id=?)" : " AND n.visible=0";
        List<Long> args = target.equals(viewer) ? List.of(target,viewer) : List.of(target);
        if (type==1) return cards("", " AND n.creator_id=?"+visibility, "n.is_top DESC,n.create_time",req.pageNo(),args);
        String link = switch(type) {
            case 2 -> " JOIN t_note_collection a ON a.note_id=n.id ";
            case 3 -> " JOIN t_note_like a ON a.note_id=n.id ";
            default -> throw new BizException(ResponseCodeEnum.PARAM_NOT_VALID);
        };
        return cards(link, " AND a.user_id=? AND a.status=1"+visibility, "a.create_time",req.pageNo(),args);
    }

    // SQL 结构只由上面的固定分支选取，所有客户端值用参数绑定。
    private PageResponse<?> cards(String join, String where, String sort, Integer page, List<Long> args) {
        int no = page==null ? 1 : Math.max(1,page);
        Long viewer = LoginUserContextHolder.getUserId();
        String source = " FROM t_note n JOIN t_user u ON u.id=n.creator_id " + join
                + " WHERE n.status=1 AND u.status=0 AND u.is_deleted=0 " + where;
        long count = db.queryForObject("SELECT COUNT(*)"+source, Long.class,args.toArray());
        List<Object> params = new ArrayList<>();
        params.add(viewer);
        params.addAll(args);
        params.add((no-1L)*10);
        var rows = db.queryForList("""
                SELECT CAST(n.id AS CHAR) AS id,n.title,n.type,CAST(u.id AS CHAR) AS creatorId,u.nickname,u.avatar,
                       SUBSTRING_INDEX(n.img_uris,',',1) AS cover,n.video_uri AS videoUri,
                       (SELECT COUNT(*) FROM t_note_like WHERE note_id=n.id AND status=1) AS likeTotal,
                       EXISTS(SELECT 1 FROM t_note_like WHERE note_id=n.id AND status=1 AND user_id=?) AS liked
                """+source+" ORDER BY "+sort+" DESC,n.id DESC LIMIT 10 OFFSET ?",params.toArray());
        return PageResponse.success(rows,no,count);
    }

    @PostMapping("/note/isLikedAndCollectedData")
    public Response<?> interaction(@RequestBody NoteKey req) {
        Long viewer = LoginUserContextHolder.getUserId();
        catalog.requireReadable(req.noteId(),viewer);
        return Response.success(db.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM t_note_like WHERE note_id=? AND user_id=? AND status=1),
                       EXISTS(SELECT 1 FROM t_note_collection WHERE note_id=? AND user_id=? AND status=1),
                       EXISTS(SELECT 1 FROM t_following f JOIN t_note n ON f.following_user_id=n.creator_id
                              WHERE f.user_id=? AND n.id=?)
                """, (rs,i) -> Map.of("noteId",req.noteId().toString(),"isLiked",rs.getBoolean(1),"isCollected",rs.getBoolean(2),
                        "following",rs.getBoolean(3)), req.noteId(),viewer,req.noteId(),viewer,viewer,req.noteId()));
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    @PostMapping("/analytics/overview")
    public Response<?> overview() {
        var topics = db.queryForList("""
                SELECT t.name,COUNT(v.note_id) AS total FROM t_topic t
                LEFT JOIN t_note_topic_rel r ON r.topic_id=t.id LEFT JOIN v_note_interactions v ON v.note_id=r.note_id
                WHERE t.is_deleted=0 GROUP BY t.id,t.name ORDER BY total DESC,t.id LIMIT 10
                """);
        var totals = db.queryForMap("""
                SELECT COUNT(*) AS notes,COALESCE(SUM(likes),0) AS likes,COALESCE(SUM(collections),0) AS collections,
                       COALESCE(SUM(comments),0) AS comments,COALESCE(SUM(result<>'一致'),0) AS pending
                FROM v_note_interactions
                """);
        var ranking = db.queryForList("SELECT * FROM v_note_interactions ORDER BY likes DESC,note_id LIMIT 10");
        var pending = db.queryForList("SELECT * FROM v_note_interactions WHERE result<>'一致' ORDER BY note_id LIMIT 20");
        return Response.success(Map.of("topics",topics,"totals",totals,"ranking",ranking,"pending",pending));
    }
}
