-- 可选。仅用于已执行 01 至 07 的独立演示库；只运行一次，遇到错误立即停止。
-- 生成 100 个虚构账号和 300 篇无正文的图文笔记。封面来自前端，无需附加 Cassandra 数据。
USE xiaohashu;
SET NAMES utf8mb4;
START TRANSACTION;
CREATE TEMPORARY TABLE demo_seq (i INT PRIMARY KEY);
INSERT INTO demo_seq (i)
WITH RECURSIVE seq AS (SELECT 0 i UNION ALL SELECT i+1 FROM seq WHERE i<299)
SELECT i FROM seq;

INSERT INTO t_user (id,xiaohashu_id,nickname,phone)
SELECT 2000+i,CONCAT('demo',2000+i),CONCAT('校园体验员',i+1),CONCAT('0000000',2000+i)
FROM demo_seq WHERE i<100;
INSERT INTO t_user_role_rel(user_id, role_id)
SELECT 2000+i,1 FROM demo_seq WHERE i<100;

INSERT INTO t_note (id,title,creator_id,channel_id,topic_id,topic_name,img_uris,
                    is_content_empty,status,visible,create_time,update_time)
SELECT 3000+i,CONCAT(ELT(1+MOD(i,3),'傍晚的校园','自习室打卡','数据库练习'),' · ',1+FLOOR(i/3)),
       2000+MOD(i,100),IF(MOD(i,3)=0,1,2),IF(MOD(i,3)=0,11,12),
       IF(MOD(i,3)=0,'校园生活','学习交流'),CONCAT('/campus/',201+MOD(i,3),'.svg'),
       1,1,0,TIMESTAMPADD(MINUTE,i,'2026-11-01 09:00:00'),TIMESTAMPADD(MINUTE,i,'2026-11-01 09:00:00')
FROM demo_seq;
INSERT INTO t_note_topic_rel(note_id, topic_id, position_no)
SELECT id,topic_id,0 FROM t_note WHERE id BETWEEN 3000 AND 3299;

-- 每个用户关注 10 位其他用户。粉丝表是关注关系的反向投影。
INSERT INTO t_following(user_id,following_user_id)
SELECT u.id,2000+MOD(u.id+1+s.i,100) FROM t_user u CROSS JOIN demo_seq s
WHERE u.id BETWEEN 2000 AND 2099 AND s.i<10;
INSERT INTO t_fans(user_id,fans_user_id)
SELECT following_user_id,user_id FROM t_following WHERE user_id BETWEEN 2000 AND 2099;

-- 每篇笔记产生不同数量的有效互动，部分记录处于已取消状态。
INSERT INTO t_note_like(user_id,note_id,status)
SELECT 2000+MOD(n.id+1+s.i,100),n.id,MOD(s.i,7)<>6
FROM t_note n JOIN demo_seq s ON s.i<MOD(n.id,25) WHERE n.id BETWEEN 3000 AND 3299;
INSERT INTO t_note_collection(user_id,note_id,status)
SELECT 2000+MOD(n.id+7+s.i,100),n.id,MOD(s.i,5)<>4
FROM t_note n JOIN demo_seq s ON s.i<MOD(n.id,11) WHERE n.id BETWEEN 3000 AND 3299;

INSERT INTO t_note_count(note_id,like_total,collect_total)
SELECT note_id,likes,collections FROM v_note_interactions WHERE note_id BETWEEN 3000 AND 3299;
INSERT INTO t_user_count(user_id,fans_total,following_total,note_total,like_total,collect_total)
SELECT n.creator_id,10,10,COUNT(*),SUM(c.like_total),SUM(c.collect_total)
FROM t_note n JOIN t_note_count c ON c.note_id=n.id
WHERE n.id BETWEEN 3000 AND 3299 GROUP BY n.creator_id;
DROP TEMPORARY TABLE demo_seq;
COMMIT;

SELECT COUNT(*) AS public_notes,SUM(likes) AS likes,SUM(collections) AS collections,
       SUM(result <> '一致') AS pending FROM v_note_interactions;
