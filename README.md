# Aurora 极光社区

Aurora 是一个内容分享社区，支持笔记、评论、点赞、收藏、关注和搜索。本仓库用于数据库课程小组协作，沿用原小哈书工程的 Java 包名、Maven 模块名、数据库名和服务名。

## 课程版入口

**写报告时使用[正式实验数据](database/experiment/README.md)。** 在空白的教学环境中先建基础样例，再添加 08 和配套 Cassandra 正文。正式样例有 6 位作者、10 篇公开笔记和 1 篇私密笔记。已有正式样例的库不需要再导入。

旧版课程库升级时要先创建 `v_topic_distribution` 视图，再启动新的笔记服务。升级说明见[正式实验数据说明](database/experiment/README.md#已有旧版样例库)。

[真实联调与验收](docs/真实联调与验收.md) 包含服务启动顺序、隔离库配置、真实浏览器测试和并发计数验证。

课程版以 GitHub 提交 `8464534` 为基础，参考了 2025 年 4 月 4 日小哈书代码包中的接口和表结构。原工程来自[犬小哈实战专栏](https://www.quanxiaoha.com/column/)。请在课程报告中说明来源、沿用部分和组内实际完成的改造。

- [项目结构、压缩包对照、E-R 图与验证步骤](docs/课程版结构与验证.md)
- [课程表结构升级](database/mysql/05-campus-schema.sql) · [本地演示数据](database/mysql/06-campus-demo.sql) · [多表查询](database/mysql/07-campus-queries.sql)
- [前端运行与交互](frontend/README.md) · [接口对照检查](tests/contract_check.py) · [数据库回归测试](tests/mysql_check.py)

## 复现实验和检查修订

1. [从空库准备正式样例](database/experiment/README.md) · [环境变量](.env.example) · [依赖、服务顺序和端口](docs/真实联调与验收.md) · [前端启动](frontend/README.md)。
2. 初始建表、导入及视图维护都用部署账户。MySQL 8.0.18 以上的独立教学库执行 01–07 后，可用管理员在交互式 mysql 客户端运行 [app-user.sql](database/deploy/app-user.sql) 一次。若已有同名账户，先核对现有配置，勿重复创建或覆盖。脚本仅供回环 TCP 连接，创建账户后会显示随机口令，避免将输出写入日志或截图。
3. 将 `MYSQL_USERNAME` 设为 `aurora`，把首次返回的口令填入本机的 `MYSQL_PASSWORD`。业务库和 Leaf 数据源的主机均填 `127.0.0.1`。在新终端从仓库根目录执行 `mysql --protocol=TCP -h 127.0.0.1 -P 13307 -u aurora -p`，按实际端口调整，进入后执行 `SOURCE database/deploy/check-user.sql`。核对生效账户、两库读写权限和示例查询。正式库有 10 篇公开笔记，基础库为 3 篇。
4. 正式库用 [10-snapshot.sql](database/experiment/10-snapshot.sql) 保存演示前后快照。另见[功能变更及回归步骤](docs/课程版复测.md)。正式库与批量实验库分开使用。

## 从这里开始

1. 使用 JDK 17 或更高版本和 Maven 3.9，在 IDEA 中打开 `backend/pom.xml`。在仓库根目录执行 `mvn -f backend/pom.xml -DskipTests compile` 编译后端。
2. 按 [变量清单](.env.example) 在 IDEA 运行配置或启动服务的终端中设置环境变量。Spring 服务不会自动读取这个示例文件。MySQL 和 Leaf 使用同一组 `MYSQL_USERNAME`、`MYSQL_PASSWORD`，Druid 控制台使用 `DRUID_USERNAME`、`DRUID_PASSWORD`。请勿提交真实密码和云服务密钥。
3. 在独立的空白开发实例里，按下表加载所需数据。不要在有业务数据的实例里运行样例脚本。
4. 按模块核对 `application-dev.yml`、`bootstrap.yml` 和网关配置。服务发现默认使用本地 Nacos 的 `xiaohashu` 命名空间。先确认数据库和服务注册，再联调用户、笔记、评论和搜索。
5. 按 [前端启动和联调说明](frontend/README.md) 启动 Vue 3 工程。在仓库根目录依次执行 `cd frontend`、`npm ci`、`npm run dev`，打开终端显示的本地地址。

## 数据库脚本

| 目录 | 用法 |
| --- | --- |
| [MySQL](database/mysql) | 空白开发库按 01 → 02 → 03 → 04 → 05 → 06 → 07 执行。05 是课程版必需的一次性变更，06 仅供导入了 03 的空白样例库使用。已有数据库请先阅读升级说明。 |
| [Cassandra](database/cassandra) | 用 cqlsh 依次运行 schema.cql 和 demo.cql。笔记正文的 UUID 对应 MySQL 的 t_note.content_uuid。按单节点开发环境配置。 |
| [Redis](database/redis) | 基础样例可在独立的 0 号库执行 init.redis 中的命令。正式样例从空缓存启动。用 `ZRANGE user:note:likes:102 0 -1` 检查，应返回 201。使用普通 Redis 时设置 `REDIS_MEMBERSHIP=set`。默认模式需启用 RedisBloom。 |
| [Elasticsearch](database/elasticsearch) | 在空实例通过 PUT /note 与 PUT /user 分别加载同名 JSON 请求体。字段来自搜索模块，使用默认文本分析器。索引数据还需由搜索服务同步。 |

课程库包含 19 张业务及支撑表、25 条外键、2 个视图（互动核对、话题分布），另有 Leaf 发号表。小样本包含 3 篇公开笔记、1 篇私密笔记及 2 条评论和回复。仅在全新的演示环境，可以使用 `19900000101`、`19900000102` 或 `19900000103` 和演示密码 `Aurora2026!` 登录。勿将演示数据用于对外服务。

可选的 [批量数据](database/optional/scale-demo.sql) 在另一份仅包含基础样例的数据库运行一次。导入后共有 103 个用户、303 篇公开笔记、1 篇私密笔记。追加笔记均为有封面、无正文的测试数据。

## 联调与分工

- 用户和笔记服务依赖 MySQL、Redis 和服务发现。发号服务还需 Leaf 数据库和 ZooKeeper，正文由 KV 服务访问 Cassandra，异步消息通过 RocketMQ 传递。
- 文件上传可使用 MinIO。搜索服务需要 Elasticsearch，增量同步涉及 Canal。数据校对涉及 XXL-JOB。按需要开启模块。
- 基础样例的历史记录覆盖 11 个应用服务。本轮复测范围见[课程版复测](docs/课程版复测.md)。使用 `node tests/live_browser.cjs` 复测真实登录与详情页，隔离演示库可用 `node tests/live_flow.cjs --write-demo` 测试写入和异步汇总。两套命令的运行条件和数据保留范围见联调说明。

## 协作

从最新的 main 创建个人分支，例如 `git switch -c feature/docker-compose`。提交后运行 `git push -u origin feature/docker-compose`，在 GitHub 发起 Pull Request，附上验证步骤和结果。请勿提交本地数据库目录、日志、密钥或带真实用户信息的导出文件。
