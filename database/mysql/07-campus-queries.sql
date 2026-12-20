USE xiaohashu;
-- 发现页只展示公开笔记。查询笔记、作者和所属频道。
SELECT n.id,n.title,u.nickname,c.name AS channel
FROM t_note n JOIN t_user u ON u.id=n.creator_id LEFT JOIN t_channel c ON c.id=n.channel_id
WHERE n.status=1 AND n.visible=0 AND u.status=0 AND u.is_deleted=0
ORDER BY n.create_time DESC,n.id DESC LIMIT 10;

-- 与互动分析页共用多话题视图。每篇笔记在每个关联话题下计一次，保留空话题。
SELECT name, public_notes AS total FROM v_topic_distribution
ORDER BY public_notes DESC, topic_id LIMIT 10;

-- 互动总量按公开笔记计算，不能累加各话题笔记数。
SELECT COUNT(*) AS notes,COALESCE(SUM(likes),0) AS likes,COALESCE(SUM(collections),0) AS collections,
       COALESCE(SUM(comments),0) AS comments,COALESCE(SUM(result<>'一致'),0) AS pending
FROM v_note_interactions;

-- 有效点赞排行，以及互动明细与计数表不一致的笔记。
SELECT * FROM v_note_interactions ORDER BY likes DESC,note_id LIMIT 10;
SELECT * FROM v_note_interactions WHERE result<>'一致' ORDER BY note_id LIMIT 20;
