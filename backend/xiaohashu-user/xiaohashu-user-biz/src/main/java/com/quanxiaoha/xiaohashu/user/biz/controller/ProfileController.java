package com.quanxiaoha.xiaohashu.user.biz.controller;

import com.quanxiaoha.framework.biz.context.holder.LoginUserContextHolder;
import com.quanxiaoha.framework.common.response.Response;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/user")
@RequiredArgsConstructor
public class ProfileController {
    private final JdbcTemplate db;
    public record Request(Long userId) {}

    @PostMapping("/profile")
    public Response<?> profile(@RequestBody(required=false) Request req) {
        Long viewer = LoginUserContextHolder.getUserId();
        Long id = req==null || req.userId()==null ? viewer : req.userId();
        if (id==null) return Response.fail("请先登录");
        var rows = db.queryForList("""
                SELECT CAST(u.id AS CHAR) AS userId,u.nickname,u.avatar,u.xiaohashu_id AS xiaohashuId,u.sex,
                       IF(u.id=?,u.birthday,NULL) AS birthday,TIMESTAMPDIFF(YEAR,u.birthday,CURDATE()) AS age,
                       u.introduction,u.background_img AS backgroundImg,
                       EXISTS(SELECT 1 FROM t_following WHERE user_id=? AND following_user_id=u.id) AS following,
                       (SELECT COUNT(*) FROM t_following WHERE user_id=u.id) AS followingTotal,
                       (SELECT COUNT(*) FROM t_fans WHERE user_id=u.id) AS fansTotal,
                       (SELECT COUNT(*) FROM t_note WHERE creator_id=u.id AND status=1 AND (visible=0 OR creator_id=?)) AS noteTotal,
                       (SELECT COUNT(*) FROM t_note_collection c JOIN t_note n ON n.id=c.note_id
                        WHERE c.user_id=u.id AND c.status=1 AND n.status=1 AND (n.visible=0 OR n.creator_id=?)) AS collectTotal,
                       (SELECT COALESCE(SUM(s.like_total+s.collect_total),0) FROM t_note_count s JOIN t_note n ON s.note_id=n.id
                        WHERE n.creator_id=u.id AND n.status=1 AND (n.visible=0 OR n.creator_id=?)) AS likeAndCollectTotal
                FROM t_user u WHERE u.id=? AND u.status=0 AND u.is_deleted=0
                """,viewer,viewer,viewer,viewer,viewer,id);
        return rows.isEmpty() ? Response.fail("用户不存在") : Response.success(rows.get(0));
    }
}
