USE xiaohashu;
-- 公开笔记及其作者。样例应显示 201、202、203。
SELECT n.id, n.title, u.nickname, n.topic_name
FROM t_note AS n JOIN t_user AS u ON u.id = n.creator_id
WHERE n.visible = 0 AND n.status = 1 AND u.is_deleted = 0 AND u.status = 0
ORDER BY n.id;

-- 按话题统计公开笔记。保留暂无笔记的话题，样例结果依次为 2、1、0。
SELECT t.id, t.name, COUNT(n.id) AS public_notes
FROM t_topic AS t LEFT JOIN t_note AS n
  ON t.id = n.topic_id AND n.visible = 0 AND n.status = 1
WHERE t.is_deleted = 0 GROUP BY t.id, t.name ORDER BY t.id;

-- 按有效点赞数排名。取消的赞不计入总数，零赞笔记也保留。
SELECT n.id, n.title, COUNT(l.user_id) AS active_likes
FROM t_note AS n LEFT JOIN t_note_like AS l ON n.id = l.note_id AND l.status = 1
WHERE n.visible = 0 AND n.status = 1
GROUP BY n.id, n.title ORDER BY active_likes DESC, n.id LIMIT 10;
