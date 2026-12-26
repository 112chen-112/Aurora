-- Aurora 图 8.3 和表 10.4 复核。独立新会话，仅读取当前快照。
-- 在发布前、逻辑删除后各执行一次并保存输出。历史截图需要对应时刻的记录才能确认来源。
USE xiaohashu;
START TRANSACTION READ ONLY, WITH CONSISTENT SNAPSHOT;
SELECT NOW() AS sampled_at, VERSION() AS mysql_version,
       (SELECT COUNT(*) FROM t_note) AS physical_rows,
       (SELECT COUNT(*) FROM t_note WHERE status=1 AND visible=1) AS active_private,
       (SELECT COUNT(*) FROM t_note WHERE status=2) AS deleted_rows,
       COUNT(*) AS public_rows,
       (SELECT SUM(public_notes) FROM v_topic_distribution) AS public_assignments,
       SUM(likes) AS likes, SUM(collections) AS collections, SUM(comments) AS comments,
       SUM(result <> '一致') AS pending
FROM v_note_interactions;
-- 分组查询与报告截图同口径。无标注的话题也会有 1 行左连接结果。
SELECT t.id,t.name,COUNT(*) AS joined_rows,COUNT(v.note_id) AS public_notes
FROM t_topic t
LEFT JOIN t_note_topic_rel r ON r.topic_id=t.id
LEFT JOIN v_note_interactions v ON v.note_id = r.note_id
WHERE t.is_deleted=0
GROUP BY t.id,t.name ORDER BY public_notes DESC,t.id;
-- 只列未出现在公开视图的笔记，保留状态和话题以便解释差额。
SELECT n.id,n.status,n.visible,n.create_time,n.update_time,
       GROUP_CONCAT(r.topic_id ORDER BY r.position_no) AS topic_ids
FROM t_note n LEFT JOIN t_note_topic_rel r ON r.note_id=n.id
LEFT JOIN v_note_interactions v ON v.note_id=n.id
WHERE v.note_id IS NULL
GROUP BY n.id,n.status,n.visible,n.create_time,n.update_time ORDER BY n.id;
-- 正式样例中，用户 101 已赞笔记 205 下的评论 303。
SELECT c.note_id,c.id AS comment_id,c.like_total AS saved_likes,
       COUNT(l.user_id) AS actual_likes,
       MAX(CASE WHEN l.user_id=101 THEN 1 ELSE 0 END) AS liked_by_101
FROM t_comment c LEFT JOIN t_comment_like l ON l.comment_id=c.id
WHERE c.id=303 AND c.note_id=205 GROUP BY c.note_id,c.id,c.like_total;
COMMIT;
