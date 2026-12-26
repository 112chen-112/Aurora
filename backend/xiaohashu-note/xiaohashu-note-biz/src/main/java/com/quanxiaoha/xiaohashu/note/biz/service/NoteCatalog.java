package com.quanxiaoha.xiaohashu.note.biz.service;

import com.quanxiaoha.framework.common.exception.BizException;
import com.quanxiaoha.xiaohashu.note.biz.enums.ResponseCodeEnum;
import com.quanxiaoha.xiaohashu.note.biz.model.vo.FindNoteDetailRespVO;
import com.quanxiaoha.xiaohashu.note.biz.model.vo.PublishNoteReqVO;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;

/** 发布频道与话题相互独立。写关联、首话题快照和笔记行共用一个 MySQL 事务。 */
@Service
@RequiredArgsConstructor
public class NoteCatalog {
    private final JdbcTemplate db;

    public record Topic(Long id, String name) {}

    public List<Topic> resolveForPublish(PublishNoteReqVO req) {
        if (req.getTopics() == null) {
            return resolve(req.getChannelId(), req.getTopicIds(), req.getNewTopicNames(), req.getTopicId());
        }
        if (req.getTopicId() != null || req.getTopicIds() != null || req.getNewTopicNames() != null) {
            throw new BizException(ResponseCodeEnum.PARAM_NOT_VALID);
        }
        checkChannel(req.getChannelId());
        Set<Long> selected = new LinkedHashSet<>();
        for (var item : req.getTopics()) {
            if (item != null && item.isIntegralNumber() && item.canConvertToLong()) {
                selected.add(item.longValue());
            } else if (item != null && item.isTextual()) {
                selected.add(resolveName(item.textValue()));
            } else {
                throw new BizException(ResponseCodeEnum.PARAM_NOT_VALID);
            }
        }
        return activeTopics(selected);
    }

    // 兼容旧客户端的两组参数。旧格式只提供组内顺序。
    public List<Topic> resolve(Long channelId, List<Long> ids, List<String> names, Long legacyId) {
        checkChannel(channelId);
        Set<Long> selected = new LinkedHashSet<>();
        if (ids != null) selected.addAll(ids);
        else if (legacyId != null) selected.add(legacyId);
        if (names != null) for (String raw : names) selected.add(resolveName(raw));
        return activeTopics(selected);
    }

    private void checkChannel(Long channelId) {
        if (channelId != null && db.queryForObject(
                "SELECT COUNT(*) FROM t_channel WHERE id=? AND is_deleted=0", Integer.class, channelId) == 0) {
            throw new BizException(ResponseCodeEnum.PARAM_NOT_VALID);
        }
    }

    private Long resolveName(String raw) {
        String name = raw == null ? "" : raw.strip();
        if (name.isEmpty() || name.codePointCount(0, name.length()) > 12) {
            throw new BizException(ResponseCodeEnum.PARAM_NOT_VALID);
        }
        db.update("INSERT INTO t_topic(name) VALUES(?) ON DUPLICATE KEY UPDATE id=id", name);
        return db.queryForObject("SELECT id FROM t_topic WHERE name=?", Long.class, name);
    }

    private List<Topic> activeTopics(Set<Long> selected) {
        if (selected.size()>10) throw new BizException(ResponseCodeEnum.PARAM_NOT_VALID);
        List<Topic> result = new ArrayList<>();
        for (Long id : selected) {
            var topics = db.query("SELECT id,name FROM t_topic WHERE id=? AND is_deleted=0",
                    (rs,i) -> new Topic(rs.getLong(1), rs.getString(2)), id);
            if (topics.isEmpty()) throw new BizException(ResponseCodeEnum.TOPIC_NOT_FOUND);
            result.add(topics.get(0));
        }
        return result;
    }

    public void initializeCount(Long id) {
        db.update("INSERT INTO t_note_count(note_id) VALUES(?)", id);
    }

    public void lockForEdit(Long id, Long user) {
        var ids = db.queryForList("SELECT id FROM t_note WHERE id=? AND creator_id=? AND status=1 FOR UPDATE",
                Long.class,id,user);
        if (ids.isEmpty()) throw new BizException(ResponseCodeEnum.NOTE_CANT_OPERATE);
    }

    public void bind(Long noteId, Long channelId, List<Topic> topics) {
        db.update("DELETE FROM t_note_topic_rel WHERE note_id=?", noteId);
        int position = 0;
        for (Topic topic : topics) {
            db.update("INSERT INTO t_note_topic_rel(note_id,topic_id,position_no) VALUES(?,?,?)",
                    noteId, topic.id(), position++);
            if (channelId != null) {
                db.update("INSERT INTO t_channel_topic_rel(channel_id,topic_id) VALUES(?,?) ON DUPLICATE KEY UPDATE id=id",
                        channelId, topic.id());
            }
        }
    }

    public List<Topic> topics(Long noteId) {
        return db.query("""
                SELECT t.id,t.name FROM t_topic t JOIN t_note_topic_rel r ON r.topic_id=t.id
                WHERE r.note_id=? AND t.is_deleted=0 ORDER BY r.position_no
                """, (rs,i) -> new Topic(rs.getLong(1),rs.getString(2)), noteId);
    }

    public void requireReadable(Long noteId, Long viewer) {
        if (db.queryForObject("""
                SELECT COUNT(*) FROM t_note n JOIN t_user u ON n.creator_id=u.id
                WHERE n.id=? AND n.status=1 AND u.status=0 AND u.is_deleted=0
                  AND (n.visible=0 OR n.creator_id=?)
                """, Integer.class,noteId,viewer) == 0) {
            throw new BizException(ResponseCodeEnum.NOTE_NOT_FOUND);
        }
    }

    // 计数和话题不写入正文缓存，互动后刷新可立即得到最新的数据库明细。
    public FindNoteDetailRespVO enrich(FindNoteDetailRespVO vo) {
        long id = vo.getId();
        vo.setTopics(topics(id));
        db.queryForObject("""
                SELECT channel_id,
                 (SELECT COUNT(*) FROM t_note_like WHERE note_id=n.id AND status=1) AS likes,
                 (SELECT COUNT(*) FROM t_note_collection WHERE note_id=n.id AND status=1) AS collections,
                 (SELECT COUNT(*) FROM t_comment WHERE note_id=n.id) AS comments
                FROM t_note n WHERE n.id=?
                """, (rs, i) -> {
            vo.setChannelId(rs.getObject("channel_id",Long.class));
            vo.setLikeTotal(rs.getLong("likes"));
            vo.setCollectTotal(rs.getLong("collections"));
            vo.setCommentTotal(rs.getLong("comments"));
            return vo;
        },id);
        return vo;
    }
}
