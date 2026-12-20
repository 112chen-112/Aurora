-- 本文件与 08-course-data.sql 成对使用。先加载 database/cassandra/schema.cql 和 demo.cql。
-- 仅新增课程样例。IF NOT EXISTS 保护已有正文，月份必须与 MySQL 的 create_time 一致。
USE xiaohashu;

INSERT INTO note_content (id, content)
VALUES (aaaa0000-0000-4000-8000-000000000205, '天台的灯太亮，我们最后把三脚架架在了湖边。第一张照片里有路过的自行车灯，叠起来反而像多了一条流星。周五社团活动会带上原片，大家一起试试堆栈。') IF NOT EXISTS;
INSERT INTO note_content (id, content)
VALUES (aaaa0000-0000-4000-8000-000000000206, '这周三晚七点在东操场入口集合，先一起绕场走一圈，再按各自的节奏跑。第一次参加的同学认准看台边的橙色小旗，结束后一起去喝热豆浆。') IF NOT EXISTS;
INSERT INTO note_content (id, content)
VALUES (aaaa0000-0000-4000-8000-000000000207, '拿学生表和选课记录做练习。内连接只留下有选课记录的学生。学生表放在左边做左连接，没选课的同学也会出现。再交换表的位置做右连接，看看结果为什么相同。') IF NOT EXISTS;
INSERT INTO note_content (id, content)
VALUES (aaaa0000-0000-4000-8000-000000000208, '今天把速写本带到了梧桐路。树梢的赭黄、旧墙的砖红、阴影里的灰蓝，刚好凑成三块色卡。最后一片叶子落在画纸上，就让它留在那里了。') IF NOT EXISTS;
INSERT INTO note_content (id, content)
VALUES (aaaa0000-0000-4000-8000-000000000209, '这次读书会选了《乡土中国》和《边城》。周日下午两点在图书馆二楼围桌，每个人带一张摘录卡，写下最想和别人讨论的一个问题。') IF NOT EXISTS;
INSERT INTO note_content (id, content)
VALUES (aaaa0000-0000-4000-8000-000000000210, '从图书馆南门出来，沿着银杏大道向东，过白桥再顺湖岸走到小亭。傍晚的水面能映出整座钟楼。今天边走边拍，用了二十多分钟。') IF NOT EXISTS;
INSERT INTO note_content (id, content)
VALUES (aaaa0000-0000-4000-8000-000000000211, '学生与课程之间是多对多关系，选课时间和成绩都属于这次选课。转换为关系模式时，我把选课单独列成一张表。若允许重修，还得把开课学期或教学班考虑进去。') IF NOT EXISTS;

INSERT INTO comment_content (note_id, year_month, content_id, content)
VALUES (205, '2026-12', bbbb0000-0000-4000-8000-000000000303, '没有快门线可以参加吗？') IF NOT EXISTS;
INSERT INTO comment_content (note_id, year_month, content_id, content)
VALUES (205, '2026-12', bbbb0000-0000-4000-8000-000000000304, '可以，机身的间隔拍摄模式也能用。') IF NOT EXISTS;
INSERT INTO comment_content (note_id, year_month, content_id, content)
VALUES (205, '2026-12', bbbb0000-0000-4000-8000-000000000305, '找到了，周五我带三脚架来。') IF NOT EXISTS;
INSERT INTO comment_content (note_id, year_month, content_id, content)
VALUES (205, '2026-12', bbbb0000-0000-4000-8000-000000000306, '倒影里的灯光也连成了一道弧线。') IF NOT EXISTS;
INSERT INTO comment_content (note_id, year_month, content_id, content)
VALUES (207, '2026-12', bbbb0000-0000-4000-8000-000000000307, '统计没选课的学生时，为什么不用 COUNT(*)？') IF NOT EXISTS;
INSERT INTO comment_content (note_id, year_month, content_id, content)
VALUES (207, '2026-12', bbbb0000-0000-4000-8000-000000000308, '左连接保留了学生这一行，COUNT(*) 会得到 1。对选课表的非空主键计数才会得到 0。') IF NOT EXISTS;
INSERT INTO comment_content (note_id, year_month, content_id, content)
VALUES (208, '2026-12', bbbb0000-0000-4000-8000-000000000309, '灰蓝和砖红放在一起很像旧图书馆的窗台。') IF NOT EXISTS;
INSERT INTO comment_content (note_id, year_month, content_id, content)
VALUES (209, '2026-12', bbbb0000-0000-4000-8000-000000000310, '我准备了一张关于差序格局的讨论卡。') IF NOT EXISTS;
INSERT INTO comment_content (note_id, year_month, content_id, content)
VALUES (210, '2026-12', bbbb0000-0000-4000-8000-000000000311, '我在白桥上也拍到了钟楼，下次试试从亭子往回看。') IF NOT EXISTS;
INSERT INTO comment_content (note_id, year_month, content_id, content)
VALUES (211, '2026-12', bbbb0000-0000-4000-8000-000000000312, '同一门课下学期重修，学生号和课程号还能作主键吗？') IF NOT EXISTS;
INSERT INTO comment_content (note_id, year_month, content_id, content)
VALUES (211, '2026-12', bbbb0000-0000-4000-8000-000000000313, '会重复。可以先建立教学班表，再用学生号和教学班号组成联合主键。') IF NOT EXISTS;
