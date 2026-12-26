# Aurora 正式实验数据

一组虚构的校园社区数据，用来演示同一条笔记在发现页、话题列表、互动分析和两类数据库中的表现。所有封面及头像均是随前端分发的本地 SVG 文件。

## 三种数据集

| 用途 | 导入方式 | 用户 | 公开笔记 | 私密笔记 |
|---|---|---:|---:|---:|
| 基础示例与原回归用例 | MySQL 01 至 07 | 3 | 3 | 1 |
| 课程报告 | 基础示例加本目录的 08 和对应 Cassandra 正文 | 6 | 10 | 1 |
| 数据规模与索引分析 | 在另一份基础示例上加载 [scale-demo.sql](../optional/scale-demo.sql) | 103 | 303 | 1 |

两种扩展分别从基础示例开始。请在独立开发库导入，避免把不同数据集的结果放在一起比较。

## 从空库初始化

1. 按 [MySQL 基础脚本](../mysql)的编号执行 01 至 07。05 已包含 `v_note_interactions` 和 `v_topic_distribution` 两个视图，07 仅查询。
2. 在 Cassandra 的 cqlsh 中依次加载 [schema.cql](../cassandra/schema.cql)、[demo.cql](../cassandra/demo.cql) 和 [course-content.cql](course-content.cql)。新增内容以 `IF NOT EXISTS` 写入。若复用既有实例，要先核对记录内容，不能用同一个 UUID 表示不同正文。
3. 在 MySQL 的同一个连接里执行 [08-course-data.sql](08-course-data.sql) 一次。脚本使用固定样例主键和单个事务。使用遇错停止的客户端，发现主键冲突应停止导入并回滚。不要在已有正式数据的库中重放初始化脚本。
4. 运行只读的 [09-check-data.sql](09-check-data.sql) 进行数据核对，再使用 [07-campus-queries.sql](../mysql/07-campus-queries.sql) 查看正式样例的业务结果。
5. 使用独立的空 Redis 缓存启动，应用按需从 MySQL 加载互动记录。`database/redis/init.redis` 只预填了基础示例的点赞。若启用搜索，按[搜索初始化](../../docs/真实联调与验收.md#搜索初始化)构建正式样例的 10 篇公开笔记和 6 位用户索引。

在仓库根目录启动相应客户端后，扩展部分的命令如下。

```sql
-- cqlsh 内执行，先确保基础正文已加载
SOURCE 'database/experiment/course-content.cql';
```

```sql
-- MySQL 内执行，先确保已完整运行 01 至 07
SOURCE database/experiment/08-course-data.sql
SOURCE database/experiment/09-check-data.sql
SOURCE database/mysql/07-campus-queries.sql
```

### 已有旧版样例库

旧版 `3c9ed47` 的 05 不能整体重放。已有库在升级前先备份，切换到 `xiaohashu`，仅执行[新版 05](../mysql/05-campus-schema.sql) 末尾的 `CREATE OR REPLACE VIEW v_topic_distribution` 语句。已用过的课程库应保留其中的联调记录。新建正式样例时优先使用单独的空库按前述步骤导入，尤其要保留第 06 步的发布时间和 301 评论修正。

## 对照报告中的实验时点

从空库初始化时，笔记表有 11 行，其中公开 10 篇、私密 1 篇。运行 [10-snapshot.sql](10-snapshot.sql) 记录当前快照。该脚本也列出未进入公开视图的笔记、状态和关联话题。查询后可在独立演示库完成业务操作，再新开连接记录结束快照。

| 时点 | 学习交流（连接行 / 公开篇） | 校园生活（连接行 / 公开篇） | 说明 |
|---|---:|---:|---|
| 全新正式样例 | 6 / 5 | 4 / 4 | 204 为私密笔记，带有话题 12 |
| 报告图 8.3 取样时 | 8 / 5 | 6 / 4 | 保留历史实验数据。连接行包含未进入公开视图的标注 |

报告表 10.4 使用当时的实验库，发布前 13 条底表记录，逻辑删除后 14 条。两次公开指标均为 10 篇、20 次话题归属、25 赞、18 收藏、13 条评论与回复。两条额外记录的状态需以原快照为准。复现无需补造这些行。

## 可核对的数据

| 项目 | 初始结果 | 业务含义 |
|---|---|---|
| 公开笔记的互动 | 25 个有效赞、18 次有效收藏、13 条评论与回复 | 已取消的点赞和收藏不计入互动总量。笔记 203 保留零互动 |
| 频道 | 校园生活 4、学习交流 3、社团活动 3 | 每篇样例笔记属于一个频道 |
| 话题 | 学习交流 5、校园生活 4、社团活动 3、校园摄影 3、数据库原理 3、运动打卡 2、失物招领 0 | 10 篇公开笔记共 20 次话题归属。笔记 210 关联 3 个话题 |
| 可见性 | 204 是用户 103 的私密笔记 | 本人的发表总数含私密笔记，公开列表、搜索和统计排除它 |
| 回复 | 301 有 1 条直接回复，热度 0.30。303 有 1 条直接回复、2 条子评论和 2 个赞，热度 2.00 | 304 回复 303，305 回复 304。一级评论热度为 0.70 × 点赞数 + 0.30 × 全部子评论数 |
| 关注 | 10 条有向关注关系，对应 10 条粉丝记录 | 双向关注属于两条有向关系。粉丝表是反向查询副本 |

三个基础演示账号沿用[仓库运行说明](../../README.md)中的设置。新增 104 至 106 为虚构的展示作者，没有设置登录密码。

## 用相同业务键核对正文

MySQL 存储笔记、评论、话题及作者等结构化字段。Cassandra 按笔记 UUID 查正文，评论则先按笔记号和创建月份定位分区，再按评论 UUID 查找。

```sql
SELECT id, title, content_uuid FROM t_note WHERE id=205;
SELECT id, note_id, DATE_FORMAT(create_time,'%Y-%m') AS partition_month,
       content_uuid, parent_id, reply_comment_id
FROM t_comment WHERE note_id=205 ORDER BY id;
```

```sql
SELECT id, content FROM xiaohashu.note_content
WHERE id=aaaa0000-0000-4000-8000-000000000205;
SELECT content_id, content FROM xiaohashu.comment_content
WHERE note_id=205 AND year_month='2026-12';
```

MySQL 事务不能撤销另一套数据库已经写入的正文。导入中断后先比较业务键和记录内容，单独补齐缺失的一侧。
