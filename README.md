# Aurora 极光社区

Aurora 是一个内容分享社区，支持笔记、评论、点赞、收藏、关注和搜索。本仓库用于数据库课程小组协作，沿用原小哈书工程的 Java 包名、Maven 模块名、数据库名和服务名。

## 从这里开始

1. 使用 JDK 17 或更高版本和 Maven 3.9，在 IDEA 中打开 `backend/pom.xml`。在仓库根目录执行 `mvn -f backend/pom.xml -DskipTests compile` 编译后端。
2. 按 [变量清单](.env.example) 在 IDEA 运行配置或启动服务的终端中设置环境变量。Spring 服务不会自动读取这个示例文件。MySQL 和 Leaf 使用同一组 `MYSQL_USERNAME`、`MYSQL_PASSWORD`，Druid 控制台使用 `DRUID_USERNAME`、`DRUID_PASSWORD`。请勿提交真实密码和云服务密钥。
3. 在独立的空白开发实例里，按下表加载所需数据。不要在有业务数据的实例里运行样例脚本。
4. 按模块核对 `application-dev.yml`、`bootstrap.yml` 和网关配置。服务发现默认使用本地 Nacos 的 `xiaohashu` 命名空间。先确认数据库和服务注册，再联调用户、笔记、评论和搜索。
5. 按 [前端启动和联调说明](frontend/README.md) 启动 Vue 3 工程。在仓库根目录依次执行 `cd frontend`、`npm ci`、`npm run dev`，打开终端显示的本地地址。

## 数据库脚本

| 目录 | 用法 |
| --- | --- |
| [MySQL](database/mysql) | 依次运行 01、02、03，最后用 04 检查查询结果。01 包含 18 张业务及支撑表，02 是 Leaf 发号服务的表，03 是一次性演示数据。 |
| [Cassandra](database/cassandra) | 用 cqlsh 依次运行 schema.cql 和 demo.cql。笔记正文的 UUID 对应 MySQL 的 t_note.content_uuid。按单节点开发环境配置。 |
| [Redis](database/redis) | 在独立的 0 号库执行 init.redis 中的命令。用 `ZRANGE user:note:likes:102 0 -1` 检查，应返回 201。点赞和收藏代码还使用 RedisBloom 的 BF 命令。 |
| [Elasticsearch](database/elasticsearch) | 在空实例通过 PUT /note 与 PUT /user 分别加载同名 JSON 请求体。字段来自搜索模块，使用默认文本分析器。索引数据还需由搜索服务同步。 |

MySQL 建表脚本根据 8.0.27 的表元数据还原，保留原主键、唯一约束和普通索引。原表未设置显式外键。按日生成的 21 张临时统计表不随仓库分发。Cassandra 和 Elasticsearch 的定义依据代码整理，需在目标环境验证。演示数据全部虚构，供查询和跨库关联使用，未配置可登录账号。

## 联调与分工

- 用户和笔记服务依赖 MySQL、Redis 和服务发现。发号服务还需 Leaf 数据库和 ZooKeeper，正文由 KV 服务访问 Cassandra，异步消息通过 RocketMQ 传递。
- 文件上传可使用 MinIO。搜索服务需要 Elasticsearch，增量同步涉及 Canal。数据校对涉及 XXL-JOB。按需要开启模块。
- 当前仓库包含前端、后端源码和数据库脚本。小组还需补充 Docker Compose、运行环境联调、课程设计报告与演示材料。优先验证发笔记、读详情和评论，再测试搜索和异步统计。

## 协作

从最新的 main 创建个人分支，例如 `git switch -c feature/docker-compose`。提交后运行 `git push -u origin feature/docker-compose`，在 GitHub 发起 Pull Request，附上验证步骤和结果。请勿提交本地数据库目录、日志、密钥或带真实用户信息的导出文件。
