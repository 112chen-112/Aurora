-- 在 01、02、03 后运行一次。升级已有库请先备份，并先在副本检查重名话题、重复关联及孤儿记录。
-- MySQL DDL 会隐式提交。这里保留已有 ID，绝不删除或覆盖旧数据。
USE xiaohashu;
SET NAMES utf8mb4;

ALTER TABLE t_topic ADD UNIQUE KEY uk_topic_name (name);
ALTER TABLE t_channel_topic_rel
  ADD UNIQUE KEY uk_channel_topic (channel_id,topic_id),
  ADD CONSTRAINT fk_ct_channel FOREIGN KEY (channel_id) REFERENCES t_channel(id),
  ADD CONSTRAINT fk_ct_topic FOREIGN KEY (topic_id) REFERENCES t_topic(id);
ALTER TABLE t_note
  MODIFY img_uris VARCHAR(2048) NULL, MODIFY video_uri VARCHAR(255) NULL,
  ADD COLUMN channel_id BIGINT UNSIGNED NULL COMMENT '发布频道，旧笔记可为空' AFTER creator_id,
  ADD KEY idx_feed (status,visible,create_time,id),
  ADD KEY idx_channel_feed (channel_id,status,visible,create_time,id),
  ADD CONSTRAINT fk_note_author FOREIGN KEY (creator_id) REFERENCES t_user(id),
  ADD CONSTRAINT fk_note_topic FOREIGN KEY (topic_id) REFERENCES t_topic(id),
  ADD CONSTRAINT fk_note_channel FOREIGN KEY (channel_id) REFERENCES t_channel(id);

-- 频道是发布归属，话题可跨频道。topic_id/topic_name 是兼容旧接口的首话题快照，统计与搜索均以关联表为准。
CREATE TABLE t_note_topic_rel (
  note_id BIGINT UNSIGNED NOT NULL,
  topic_id BIGINT UNSIGNED NOT NULL,
  position_no TINYINT UNSIGNED NOT NULL,
  PRIMARY KEY (note_id,topic_id),
  UNIQUE KEY uk_note_position (note_id,position_no),
  KEY idx_topic_note (topic_id,note_id),
  CONSTRAINT fk_nt_note FOREIGN KEY (note_id) REFERENCES t_note(id),
  CONSTRAINT fk_nt_topic FOREIGN KEY (topic_id) REFERENCES t_topic(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
INSERT INTO t_note_topic_rel (note_id,topic_id,position_no)
SELECT id,topic_id,0 FROM t_note WHERE topic_id IS NOT NULL;

ALTER TABLE t_note_like
  MODIFY user_id BIGINT UNSIGNED NOT NULL, MODIFY note_id BIGINT UNSIGNED NOT NULL,
  ADD KEY idx_like_note_status (note_id,status),
  ADD CONSTRAINT fk_like_user FOREIGN KEY (user_id) REFERENCES t_user(id),
  ADD CONSTRAINT fk_like_note FOREIGN KEY (note_id) REFERENCES t_note(id);
ALTER TABLE t_note_collection
  MODIFY user_id BIGINT UNSIGNED NOT NULL, MODIFY note_id BIGINT UNSIGNED NOT NULL,
  ADD KEY idx_collect_note_status (note_id,status),
  ADD CONSTRAINT fk_collect_user FOREIGN KEY (user_id) REFERENCES t_user(id),
  ADD CONSTRAINT fk_collect_note FOREIGN KEY (note_id) REFERENCES t_note(id);
ALTER TABLE t_note_count ADD CONSTRAINT fk_count_note FOREIGN KEY (note_id) REFERENCES t_note(id);
ALTER TABLE t_comment
  MODIFY image_url VARCHAR(255) NOT NULL DEFAULT '',
  ADD KEY idx_comment_page (note_id,level,heat,id),
  ADD KEY idx_reply_page (parent_id,level,id),
  ADD CONSTRAINT fk_comment_note FOREIGN KEY (note_id) REFERENCES t_note(id),
  ADD CONSTRAINT fk_comment_author FOREIGN KEY (user_id) REFERENCES t_user(id);
ALTER TABLE t_comment_like
  MODIFY user_id BIGINT UNSIGNED NOT NULL, MODIFY comment_id BIGINT UNSIGNED NOT NULL,
  ADD CONSTRAINT fk_comment_like_user FOREIGN KEY (user_id) REFERENCES t_user(id),
  ADD CONSTRAINT fk_comment_like_comment FOREIGN KEY (comment_id) REFERENCES t_comment(id);
ALTER TABLE t_user_count ADD CONSTRAINT fk_count_user FOREIGN KEY (user_id) REFERENCES t_user(id);
ALTER TABLE t_following
  ADD CONSTRAINT fk_follow_source FOREIGN KEY (user_id) REFERENCES t_user(id),
  ADD CONSTRAINT fk_follow_target FOREIGN KEY (following_user_id) REFERENCES t_user(id);
ALTER TABLE t_fans
  ADD CONSTRAINT fk_fans_target FOREIGN KEY (user_id) REFERENCES t_user(id),
  ADD CONSTRAINT fk_fans_source FOREIGN KEY (fans_user_id) REFERENCES t_user(id);
ALTER TABLE t_user_role_rel
  ADD CONSTRAINT fk_ur_user FOREIGN KEY (user_id) REFERENCES t_user(id),
  ADD CONSTRAINT fk_ur_role FOREIGN KEY (role_id) REFERENCES t_role(id);
ALTER TABLE t_role_permission_rel
  ADD CONSTRAINT fk_rp_role FOREIGN KEY (role_id) REFERENCES t_role(id),
  ADD CONSTRAINT fk_rp_permission FOREIGN KEY (permission_id) REFERENCES t_permission(id);

-- 汇总与真实互动明细对照。分别聚合，避免多组一对多连接放大计数。
CREATE OR REPLACE VIEW v_note_interactions AS
SELECT n.id AS note_id, n.title, u.nickname AS author,
       COALESCE(l.cnt,0) AS likes, COALESCE(f.cnt,0) AS collections, COALESCE(c.cnt,0) AS comments,
       s.like_total AS saved_likes, s.collect_total AS saved_collections, s.comment_total AS saved_comments,
       CASE WHEN s.id IS NULL THEN '缺少汇总'
            WHEN COALESCE(l.cnt,0) <=> s.like_total AND COALESCE(f.cnt,0) <=> s.collect_total
             AND COALESCE(c.cnt,0) <=> s.comment_total THEN '一致'
            ELSE '待核对' END AS result
FROM t_note n JOIN t_user u ON u.id=n.creator_id
LEFT JOIN t_note_count s ON s.note_id=n.id
LEFT JOIN (SELECT note_id,COUNT(*) cnt FROM t_note_like WHERE status=1 GROUP BY note_id) l ON l.note_id=n.id
LEFT JOIN (SELECT note_id,COUNT(*) cnt FROM t_note_collection WHERE status=1 GROUP BY note_id) f ON f.note_id=n.id
LEFT JOIN (SELECT note_id,COUNT(*) cnt FROM t_comment GROUP BY note_id) c ON c.note_id=n.id
WHERE n.status=1 AND n.visible=0 AND u.status=0 AND u.is_deleted=0;

-- 应用与报告共用同一个统计定义。旧版课程库升级时只需单独执行本条建视图语句。
CREATE OR REPLACE VIEW v_topic_distribution AS
SELECT t.id AS topic_id, t.name, COUNT(v.note_id) AS public_notes
FROM t_topic t
LEFT JOIN t_note_topic_rel r ON r.topic_id = t.id
LEFT JOIN v_note_interactions v ON v.note_id = r.note_id
WHERE t.is_deleted = 0
GROUP BY t.id, t.name;
