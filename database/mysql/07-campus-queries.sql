USE xiaohashu;
-- 发现页只展示公开笔记。查询笔记、作者和所属频道。
SELECT n.id,n.title,u.nickname,c.name AS channel
FROM t_note n JOIN t_user u ON u.id=n.creator_id LEFT JOIN t_channel c ON c.id=n.channel_id
WHERE n.status=1 AND n.visible=0 AND u.status=0 AND u.is_deleted=0
ORDER BY n.create_time DESC,n.id DESC LIMIT 10;

-- 话题分布。跨话题的笔记在每个话题下各算一次，保留空话题。
SELECT t.id,t.name,COUNT(v.note_id) AS public_notes
FROM t_topic t LEFT JOIN t_note_topic_rel r ON r.topic_id=t.id
LEFT JOIN v_note_interactions v ON v.note_id=r.note_id
WHERE t.is_deleted=0 GROUP BY t.id,t.name ORDER BY public_notes DESC,t.id;

-- 有效点赞排行，以及互动明细与计数表不一致的笔记。
SELECT * FROM v_note_interactions ORDER BY likes DESC,note_id LIMIT 10;
SELECT * FROM v_note_interactions WHERE result<>'一致' ORDER BY note_id;
