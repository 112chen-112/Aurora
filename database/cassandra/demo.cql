USE xiaohashu;
INSERT INTO note_content (id, content) VALUES (aaaa0000-0000-4000-8000-000000000201, '日落时西侧窗边的光线最适合拍照。');
INSERT INTO note_content (id, content) VALUES (aaaa0000-0000-4000-8000-000000000202, '需要插座的同学可以优先选靠墙的位置。');
INSERT INTO note_content (id, content) VALUES (aaaa0000-0000-4000-8000-000000000203, '先复习关系代数，再做连接和分组查询练习。');
-- 对应 MySQL 06-campus-demo.sql 中的评论 301 和回复 302。
INSERT INTO comment_content (note_id, year_month, content_id, content)
VALUES (201, '2026-12', bbbb0000-0000-4000-8000-000000000301, '西侧阅览室几点能看到日落？');
INSERT INTO comment_content (note_id, year_month, content_id, content)
VALUES (201, '2026-12', bbbb0000-0000-4000-8000-000000000302, '我上周五点到，正好赶上。');
