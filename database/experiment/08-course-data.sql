-- Aurora 正式实验样例，仅限隔离课程库。先运行 database/mysql/01 至 07，再运行这份扩展一次。
-- 使用遇错即停的 MySQL 客户端，整份脚本在一个连接中执行，不要启用 --force。
-- 已加载正式样例时不要重导。若主键冲突，停止并回滚，不覆盖已有同编号的记录。
SET NAMES utf8mb4;
USE xiaohashu;
START TRANSACTION;

-- 三个已有演示账号仍可登录，新增的虚构作者只用于展示，不分配密码。
INSERT INTO t_user (id,xiaohashu_id,nickname,phone,create_time,update_time) VALUES
  (104,'1004','青禾','00000000104','2026-11-02 08:00:00','2026-11-02 08:00:00'),
  (105,'1005','北辰','00000000105','2026-11-03 13:30:00','2026-11-03 13:30:00'),
  (106,'1006','白露','00000000106','2026-11-05 10:00:00','2026-11-05 10:00:00');
INSERT INTO t_user_role_rel(user_id,role_id) VALUES (104,1),(105,1),(106,1);
INSERT INTO t_user_count(user_id) VALUES (104),(105),(106);
UPDATE t_user SET avatar=CONCAT('/campus/avatar-',id,'.svg'), introduction=CASE id
  WHEN 101 THEN '在图书馆写代码，也在窗边等日落。'
  WHEN 102 THEN '喜欢把复杂的问题画成简单的图。'
  WHEN 103 THEN '每个月读两本书，偶尔组织周末读书会。'
  WHEN 104 THEN '一支画笔，记录校园里的四季。'
  WHEN 105 THEN '夜跑社成员，喜欢在操场收集晚霞。'
  WHEN 106 THEN '校园摄影社，背着相机慢慢走。' END
WHERE (id,xiaohashu_id) IN ((101,'1001'),(102,'1002'),(103,'1003'),(104,'1004'),(105,'1005'),(106,'1006'))
  AND avatar IS NULL AND introduction IS NULL;

-- 17 为空话题，便于演示 LEFT JOIN 与 COUNT(非空列)。
INSERT INTO t_topic(id,name) VALUES (14,'校园摄影'),(15,'运动打卡'),(16,'数据库原理'),(17,'失物招领');
INSERT INTO t_channel_topic_rel(channel_id,topic_id) VALUES
  (3,14),
  (3,15),
  (2,16),
  (1,14),
  (3,12),
  (1,15),
  (1,17);

UPDATE t_topic SET create_time='2026-11-07 08:00:00',update_time='2026-11-07 08:00:00'
WHERE id BETWEEN 11 AND 17;
UPDATE t_channel SET create_time='2026-11-07 08:00:00',update_time='2026-11-07 08:00:00'
WHERE id IN (1,2,3);
UPDATE t_channel_topic_rel SET create_time='2026-11-07 09:00:00',update_time='2026-11-07 09:00:00'
WHERE channel_id IN (1,2,3) AND topic_id BETWEEN 11 AND 17;
UPDATE t_following SET create_time='2026-12-01 10:30:00' WHERE user_id IN (102,103) AND following_user_id=101;
UPDATE t_fans SET create_time='2026-12-01 10:30:00' WHERE user_id=101 AND fans_user_id IN (102,103);
UPDATE t_comment SET update_time=create_time WHERE id IN (301,302) AND note_id=201;

-- 旧版字段保留首话题，全部归属及顺序由 t_note_topic_rel 表示。
INSERT INTO t_note(id,title,creator_id,channel_id,topic_id,topic_name,img_uris,
                   is_content_empty,content_uuid,status,visible,create_time,update_time) VALUES
  (205,'摄影社的第一张星轨',106,3,13,'社团活动','/campus/205.svg',0,'aaaa0000-0000-4000-8000-000000000205',1,0,'2026-12-03 20:40:00','2026-12-03 20:40:00'),
  (206,'周三夜跑，操场见',105,3,13,'社团活动','/campus/206.svg',0,'aaaa0000-0000-4000-8000-000000000206',1,0,'2026-12-09 12:15:00','2026-12-09 12:15:00'),
  (207,'两张表，三种连接',102,2,12,'学习交流','/campus/207.svg',0,'aaaa0000-0000-4000-8000-000000000207',1,0,'2026-12-08 18:25:00','2026-12-08 18:25:00'),
  (208,'梧桐路的冬日配色',104,1,11,'校园生活','/campus/208.svg',0,'aaaa0000-0000-4000-8000-000000000208',1,0,'2026-12-10 16:10:00','2026-12-10 16:10:00'),
  (209,'读书会的十二月书单',103,3,13,'社团活动','/campus/209.svg',0,'aaaa0000-0000-4000-8000-000000000209',1,0,'2026-12-12 09:45:00','2026-12-12 09:45:00'),
  (210,'从图书馆走到湖心亭',106,1,11,'校园生活','/campus/210.svg',0,'aaaa0000-0000-4000-8000-000000000210',1,0,'2026-12-14 17:05:00','2026-12-14 17:05:00'),
  (211,'选课系统的 E-R 图怎么画',101,2,12,'学习交流','/campus/211.svg',0,'aaaa0000-0000-4000-8000-000000000211',1,0,'2026-12-16 11:20:00','2026-12-16 11:20:00');
INSERT INTO t_note_topic_rel(note_id,topic_id,position_no) VALUES
  (203,16,1),
  (205,13,0),
  (205,14,1),
  (206,13,0),
  (206,15,1),
  (207,12,0),
  (207,16,1),
  (208,11,0),
  (208,14,1),
  (209,13,0),
  (209,12,1),
  (210,11,0),
  (210,15,1),
  (210,14,2),
  (211,12,0),
  (211,16,1);
INSERT INTO t_note_count(note_id) SELECT id FROM t_note WHERE id BETWEEN 205 AND 211;

-- 已取消的互动仍有明细行。203 特意保留为零互动样本。
INSERT INTO t_note_like(user_id,note_id,status,create_time) VALUES
  (101,202,1,'2026-12-17 10:10:00'),
  (106,202,1,'2026-12-17 10:20:00'),
  (101,205,1,'2026-12-17 10:30:00'),
  (102,205,1,'2026-12-17 10:40:00'),
  (103,205,1,'2026-12-17 11:10:00'),
  (104,205,1,'2026-12-17 11:20:00'),
  (105,205,1,'2026-12-17 11:30:00'),
  (102,206,1,'2026-12-17 11:40:00'),
  (104,206,1,'2026-12-17 12:10:00'),
  (101,207,1,'2026-12-17 12:20:00'),
  (103,207,1,'2026-12-17 12:30:00'),
  (104,207,1,'2026-12-17 12:40:00'),
  (106,207,1,'2026-12-17 13:10:00'),
  (101,208,1,'2026-12-17 13:20:00'),
  (105,208,1,'2026-12-17 13:30:00'),
  (106,208,1,'2026-12-17 13:40:00'),
  (105,209,1,'2026-12-17 14:10:00'),
  (102,210,1,'2026-12-17 14:20:00'),
  (103,210,1,'2026-12-17 14:30:00'),
  (102,211,1,'2026-12-17 14:40:00'),
  (103,211,1,'2026-12-17 15:10:00'),
  (105,211,1,'2026-12-17 15:20:00'),
  (106,211,1,'2026-12-17 15:30:00'),
  (101,209,0,'2026-12-17 15:40:00'),
  (105,207,0,'2026-12-17 16:10:00');
INSERT INTO t_note_collection(user_id,note_id,status,create_time) VALUES
  (101,205,1,'2026-12-18 13:10:00'),
  (104,205,1,'2026-12-18 13:20:00'),
  (103,206,1,'2026-12-18 13:30:00'),
  (101,207,1,'2026-12-18 13:40:00'),
  (104,207,1,'2026-12-18 14:10:00'),
  (106,207,1,'2026-12-18 14:20:00'),
  (106,208,1,'2026-12-18 14:30:00'),
  (101,209,1,'2026-12-18 14:40:00'),
  (102,209,1,'2026-12-18 15:10:00'),
  (103,210,1,'2026-12-18 15:20:00'),
  (104,210,1,'2026-12-18 15:30:00'),
  (102,211,1,'2026-12-18 15:40:00'),
  (103,211,1,'2026-12-18 16:10:00'),
  (104,211,1,'2026-12-18 16:20:00'),
  (105,211,1,'2026-12-18 16:30:00'),
  (102,210,0,'2026-12-18 16:40:00');

-- 303 收到 304 的直接回复，305 直接回复 304。两条都归属根评论 303。
INSERT INTO t_comment(id,note_id,user_id,content_uuid,level,parent_id,reply_comment_id,
                      reply_user_id,create_time,update_time) VALUES
  (303,205,104,'bbbb0000-0000-4000-8000-000000000303',1,205,0,0,'2026-12-03 20:55:00','2026-12-03 20:55:00'),
  (304,205,106,'bbbb0000-0000-4000-8000-000000000304',2,303,303,104,'2026-12-03 21:03:00','2026-12-03 21:03:00'),
  (305,205,104,'bbbb0000-0000-4000-8000-000000000305',2,303,304,106,'2026-12-03 21:11:00','2026-12-03 21:11:00'),
  (306,205,101,'bbbb0000-0000-4000-8000-000000000306',1,205,0,0,'2026-12-03 21:28:00','2026-12-03 21:28:00'),
  (307,207,101,'bbbb0000-0000-4000-8000-000000000307',1,207,0,0,'2026-12-08 19:02:00','2026-12-08 19:02:00'),
  (308,207,102,'bbbb0000-0000-4000-8000-000000000308',2,307,307,101,'2026-12-08 19:16:00','2026-12-08 19:16:00'),
  (309,208,106,'bbbb0000-0000-4000-8000-000000000309',1,208,0,0,'2026-12-10 16:50:00','2026-12-10 16:50:00'),
  (310,209,102,'bbbb0000-0000-4000-8000-000000000310',1,209,0,0,'2026-12-12 10:15:00','2026-12-12 10:15:00'),
  (311,210,103,'bbbb0000-0000-4000-8000-000000000311',1,210,0,0,'2026-12-14 17:50:00','2026-12-14 17:50:00'),
  (312,211,105,'bbbb0000-0000-4000-8000-000000000312',1,211,0,0,'2026-12-16 12:05:00','2026-12-16 12:05:00'),
  (313,211,101,'bbbb0000-0000-4000-8000-000000000313',2,312,312,105,'2026-12-16 12:25:00','2026-12-16 12:25:00');
INSERT INTO t_comment_like(user_id,comment_id,create_time) VALUES
  (101,303,'2026-12-04 09:05:00'),(105,303,'2026-12-05 09:45:00'),
  (104,304,'2026-12-04 09:15:00'),(106,307,'2026-12-09 10:10:00'),
  (101,309,'2026-12-10 17:30:00'),(103,312,'2026-12-16 14:40:00');

INSERT INTO t_following(user_id,following_user_id,create_time) VALUES
  (101,102,'2026-12-13 12:05:00'),(101,106,'2026-12-13 12:07:00'),
  (102,104,'2026-12-13 15:27:00'),(103,106,'2026-12-13 16:05:00'),
  (104,106,'2026-12-14 09:30:00'),(105,103,'2026-12-14 10:00:00'),
  (105,101,'2026-12-14 12:40:00'),(106,104,'2026-12-14 15:40:00');
INSERT INTO t_fans(user_id,fans_user_id,create_time)
SELECT a.following_user_id,a.user_id,a.create_time FROM t_following a
LEFT JOIN t_fans f ON f.user_id=a.following_user_id AND f.fans_user_id=a.user_id
WHERE a.user_id BETWEEN 101 AND 106 AND a.following_user_id BETWEEN 101 AND 106 AND f.id IS NULL;

-- 先由明细重建计数，不直接写排行榜或对账结果。
UPDATE t_comment c
LEFT JOIN (SELECT parent_id,COUNT(*) AS children,SUM(reply_comment_id=parent_id) AS direct_replies,
                  MIN(id) AS first_id
             FROM t_comment WHERE level=2 AND id BETWEEN 301 AND 313 GROUP BY parent_id) r
       ON c.id=r.parent_id
LEFT JOIN (SELECT comment_id,COUNT(*) AS likes FROM t_comment_like GROUP BY comment_id) l
       ON c.id=l.comment_id
SET c.like_total=COALESCE(l.likes,0),c.reply_total=COALESCE(r.direct_replies,0),
    c.child_comment_total=COALESCE(r.children,0),c.first_reply_comment_id=COALESCE(r.first_id,0),
    c.heat=IF(c.level=1,ROUND(0.70*COALESCE(l.likes,0)+0.30*COALESCE(r.children,0),2),0)
WHERE c.id BETWEEN 301 AND 313 AND c.note_id BETWEEN 201 AND 211;

UPDATE t_note_count s
SET s.like_total=(SELECT COUNT(*) FROM t_note_like l WHERE l.note_id=s.note_id AND l.status=1),
    s.collect_total=(SELECT COUNT(*) FROM t_note_collection f WHERE f.note_id=s.note_id AND f.status=1),
    s.comment_total=(SELECT COUNT(*) FROM t_comment c WHERE c.note_id=s.note_id)
WHERE s.note_id BETWEEN 201 AND 211;

-- 个人发表总数含本人的私密笔记，互动分析页只统计公开笔记。
UPDATE t_user_count s
SET s.fans_total=(SELECT COUNT(*) FROM t_fans f WHERE f.user_id=s.user_id),
    s.following_total=(SELECT COUNT(*) FROM t_following f WHERE f.user_id=s.user_id),
    s.note_total=(SELECT COUNT(*) FROM t_note n WHERE n.creator_id=s.user_id AND n.status=1),
    s.like_total=(SELECT COALESCE(SUM(c.like_total),0) FROM t_note n JOIN t_note_count c ON c.note_id=n.id
                  WHERE n.creator_id=s.user_id AND n.status=1),
    s.collect_total=(SELECT COALESCE(SUM(c.collect_total),0) FROM t_note n JOIN t_note_count c ON c.note_id=n.id
                     WHERE n.creator_id=s.user_id AND n.status=1)
WHERE s.user_id BETWEEN 101 AND 106;
COMMIT;
