-- 只读。顺序执行 01 至 07 及 08-course-data.sql 后使用，既往软删除的笔记不计入当前笔记数。
SET NAMES utf8mb4;
USE xiaohashu;

-- 公开 10 篇、私密 1 篇。话题归属计 20 次，同一篇笔记可归入多个话题。
SELECT (SELECT COUNT(*) FROM t_user WHERE status=0 AND is_deleted=0) AS authors,
       (SELECT COUNT(*) FROM t_note WHERE status=1 AND visible=1) AS private_notes,
       COUNT(*) AS public_notes, SUM(likes) AS likes, SUM(collections) AS collections,
       SUM(comments) AS comments, SUM(result<>'一致') AS pending
FROM v_note_interactions;
SELECT topic_id,name,public_notes FROM v_topic_distribution ORDER BY public_notes DESC,topic_id;
SELECT c.name, COUNT(v.note_id) AS public_notes
FROM t_channel c LEFT JOIN t_note n ON n.channel_id=c.id
LEFT JOIN v_note_interactions v ON v.note_id=n.id
WHERE c.is_deleted=0 GROUP BY c.id,c.name ORDER BY c.id;

-- 分别比较直接回复数、整个讨论串的子评论数以及热度。303 的两种回复数分别为 1 和 2。
WITH children AS (
  SELECT note_id,parent_id,COUNT(*) AS all_children,SUM(reply_comment_id=parent_id) AS direct_replies
  FROM t_comment WHERE level=2 GROUP BY note_id,parent_id
), likes AS (
  SELECT comment_id,COUNT(*) AS votes FROM t_comment_like GROUP BY comment_id
)
SELECT c.id,c.reply_total,c.child_comment_total,c.like_total,c.heat,
       CASE WHEN c.reply_total=COALESCE(r.direct_replies,0)
              AND c.child_comment_total=COALESCE(r.all_children,0)
              AND c.like_total=COALESCE(l.votes,0)
              AND c.heat=ROUND(0.70*COALESCE(l.votes,0)+0.30*COALESCE(r.all_children,0),2)
            THEN '一致' ELSE '待核对' END AS result
FROM t_comment c
LEFT JOIN children r ON r.parent_id=c.id AND r.note_id=c.note_id
LEFT JOIN likes l ON l.comment_id=c.id
WHERE c.level=1 AND c.id BETWEEN 301 AND 313 ORDER BY c.id;

-- 无异常时以下结果集均为空。
SELECT * FROM v_note_interactions WHERE result<>'一致';
SELECT n.id,n.topic_id,r.topic_id AS first_topic
FROM t_note n LEFT JOIN t_note_topic_rel r ON r.note_id=n.id AND r.position_no=0
WHERE n.status=1 AND NOT (n.topic_id <=> r.topic_id);
SELECT a.user_id,a.following_user_id FROM t_following a
LEFT JOIN t_fans f ON f.user_id=a.following_user_id AND f.fans_user_id=a.user_id WHERE f.id IS NULL
UNION ALL
SELECT f.fans_user_id,f.user_id FROM t_fans f
LEFT JOIN t_following a ON f.user_id=a.following_user_id AND f.fans_user_id=a.user_id WHERE a.id IS NULL;
SELECT c.id AS invalid_reply FROM t_comment c
LEFT JOIN t_comment p ON p.id=c.parent_id AND p.note_id=c.note_id AND p.level=1
LEFT JOIN t_comment r ON r.id=c.reply_comment_id AND r.note_id=c.note_id
  AND (r.id=p.id OR r.parent_id=p.id)
WHERE c.level=2 AND (p.id IS NULL OR r.id IS NULL OR c.reply_user_id<>r.user_id OR r.create_time>c.create_time);

-- 作者总量使用独立的分组核对。私密笔记归入作者自己的发表总数。
WITH published AS (
    SELECT n.creator_id,COUNT(*) AS notes,SUM(s.like_total) AS likes,SUM(s.collect_total) AS saves
    FROM t_note n LEFT JOIN t_note_count s ON s.note_id=n.id
    WHERE n.status=1 GROUP BY n.creator_id
), follows AS (
    SELECT user_id,COUNT(*) AS follow_count FROM t_following GROUP BY user_id
), followers AS (
    SELECT following_user_id AS user_id,COUNT(*) AS fans FROM t_following GROUP BY following_user_id
)
SELECT u.id AS inconsistent_author FROM t_user u
LEFT JOIN t_user_count s ON s.user_id=u.id
LEFT JOIN published p ON p.creator_id=u.id
LEFT JOIN follows f ON f.user_id=u.id
LEFT JOIN followers r ON r.user_id=u.id
WHERE u.id BETWEEN 101 AND 106 AND (
    s.id IS NULL OR NOT (s.note_total <=> COALESCE(p.notes,0))
    OR NOT (s.like_total <=> COALESCE(p.likes,0)) OR NOT (s.collect_total <=> COALESCE(p.saves,0))
    OR NOT (s.following_total <=> COALESCE(f.follow_count,0)) OR NOT (s.fans_total <=> COALESCE(r.fans,0)));
