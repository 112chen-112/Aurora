-- 仅适用于导入过 03 的本地演示库。登录使用密码，无需真实短信。
USE xiaohashu;
SET NAMES utf8mb4;
START TRANSACTION;
-- 固定资料和发布时间，使笔记先于互动。仅用于这批虚构样例。
UPDATE t_user SET create_time='2026-11-01 09:00:00',update_time='2026-11-01 09:00:00'
WHERE (id,xiaohashu_id) IN ((101,'1001'),(102,'1002'),(103,'1003'));
UPDATE t_note SET create_time=CASE id
    WHEN 201 THEN '2026-11-30 16:50:00' WHEN 202 THEN '2026-11-29 08:10:00'
    WHEN 203 THEN '2026-12-04 19:30:00' WHEN 204 THEN '2026-12-06 16:20:00' END,
    update_time=create_time
WHERE id IN (201,202,203,204);
INSERT INTO t_channel(id,name) VALUES(1,'校园生活'),(2,'学习交流'),(3,'社团活动');
INSERT INTO t_channel_topic_rel(channel_id,topic_id) VALUES(1,11),(2,12),(3,13),(1,12);
UPDATE t_note SET channel_id=IF(topic_id=11,1,2),img_uris=CONCAT('/campus/',id,'.svg')
WHERE id IN (201,202,203,204);
INSERT INTO t_note_topic_rel(note_id,topic_id,position_no) VALUES(202,12,1);
UPDATE t_user SET phone=CONCAT('19900000',id),
  password='$2a$10$uYLJpW9ys1w3DPd07cL5b.q20nmFy537pzuc0wKTba/Y80lgTYfJC'
WHERE id IN (101,102,103) AND phone=CONCAT('00000000',id);
INSERT INTO t_note_collection(user_id,note_id,status,create_time) VALUES
(102,201,1,'2026-12-01 08:05:00'),(103,201,1,'2026-12-01 09:20:00'),(101,202,1,'2026-12-01 09:30:00');
UPDATE t_note_count SET collect_total=2 WHERE note_id=201;
UPDATE t_note_count SET collect_total=1 WHERE note_id=202;
INSERT INTO t_following(user_id,following_user_id) VALUES(102,101),(103,101);
INSERT INTO t_fans(user_id,fans_user_id) VALUES(101,102),(101,103);
UPDATE t_user_count SET fans_total=2,collect_total=2 WHERE user_id=101;
UPDATE t_user_count SET following_total=1,collect_total=1 WHERE user_id=102;
UPDATE t_user_count SET following_total=1 WHERE user_id=103;
-- 201 包含一条一级评论和一条回复。正文分区由 create_time 的 yyyy-MM 确定。
INSERT INTO t_comment(id,note_id,user_id,content_uuid,level,parent_id,reply_comment_id,reply_user_id,
                      child_comment_total,first_reply_comment_id,create_time,reply_total,heat) VALUES
(301,201,102,'bbbb0000-0000-4000-8000-000000000301',1,201,0,0,1,302,'2026-12-01 17:05:00',1,0.30),
(302,201,101,'bbbb0000-0000-4000-8000-000000000302',2,301,301,102,0,0,'2026-12-01 17:08:00',0,0.00);
UPDATE t_note_count SET comment_total=2 WHERE note_id=201;
COMMIT;
