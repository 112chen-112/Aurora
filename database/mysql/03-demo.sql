-- Only for an empty development schema. All examples are fictional.
SET NAMES utf8mb4;
USE xiaohashu;
START TRANSACTION;
INSERT INTO leaf.leaf_alloc (biz_tag, max_id, step) VALUES
  ('leaf-segment-user-id', 10000, 1000),
  ('leaf-segment-xiaohashu-id', 10000, 1000);
INSERT INTO t_role (id,role_name,role_key) VALUES (1,'普通用户','common_user');
INSERT INTO t_user (id,xiaohashu_id,nickname,phone) VALUES
  (101,'1001','星野','00000000101'), (102,'1002','云帆','00000000102'),
  (103,'1003','小满','00000000103');
INSERT INTO t_user_role_rel (user_id,role_id) VALUES (101,1),(102,1),(103,1);
INSERT INTO t_topic (id,name) VALUES (11,'校园生活'),(12,'学习交流'),(13,'社团活动');
INSERT INTO t_note (id,title,creator_id,topic_id,topic_name,is_content_empty,content_uuid,status,visible) VALUES
  (201,'傍晚的图书馆',101,11,'校园生活',0,'aaaa0000-0000-4000-8000-000000000201',1,0),
  (202,'自习室选座指南',102,11,'校园生活',0,'aaaa0000-0000-4000-8000-000000000202',1,0),
  (203,'数据库复习清单',101,12,'学习交流',0,'aaaa0000-0000-4000-8000-000000000203',1,0),
  (204,'仅自己可见的草稿',103,12,'学习交流',1,'',1,1);
INSERT INTO t_note_like (user_id,note_id,status,create_time) VALUES
  (102,201,1,'2026-12-01 08:00:00'),(103,201,1,'2026-12-01 09:00:00'),
  (103,202,0,'2026-12-01 10:00:00');
INSERT INTO t_note_count (note_id,like_total) VALUES (201,2),(202,0),(203,0),(204,0);
INSERT INTO t_user_count (user_id,note_total,like_total) VALUES (101,2,2),(102,1,0),(103,1,0);
COMMIT;
