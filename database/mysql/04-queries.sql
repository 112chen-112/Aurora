USE xiaohashu;
-- 公开笔记及其作者。样例应显示 201、202、203。
SELECT n.id, n.title, u.nickname, n.topic_name AS first_topic
FROM t_note AS n JOIN t_user AS u ON u.id = n.creator_id
WHERE n.visible = 0 AND n.status = 1 AND u.is_deleted = 0 AND u.status = 0
ORDER BY n.id;

-- 05 升级前按作者分组。保留还没有公开笔记的用户，完整话题统计见 07。
SELECT u.id, u.nickname, COUNT(n.id) AS public_notes
FROM t_user u LEFT JOIN t_note n
  ON n.creator_id=u.id AND n.visible=0 AND n.status=1
WHERE u.is_deleted=0 AND u.status=0
GROUP BY u.id,u.nickname ORDER BY public_notes DESC,u.id;

-- 按有效点赞数排名。取消的赞不计入总数，零赞笔记也保留。
SELECT n.id, n.title, COUNT(l.user_id) AS active_likes
FROM t_note AS n JOIN t_user u ON u.id=n.creator_id
LEFT JOIN t_note_like AS l ON n.id = l.note_id AND l.status = 1
WHERE n.visible = 0 AND n.status = 1 AND u.is_deleted=0 AND u.status=0
GROUP BY n.id, n.title ORDER BY active_likes DESC, n.id LIMIT 10;
