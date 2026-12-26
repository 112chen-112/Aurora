# Aurora 前端

本目录来自 2025 年 4 月 4 日小哈书代码包中的 `xiaohashu-vue3.zip`。课程版沿用原有 Vue 3 和 Pinia，增加作者编辑和删除笔记、删除评论、取消关注、密码登录和互动分析，并调整多话题发布及接口字段。

## 本地启动

在仓库根目录执行以下命令。需要 Node.js 和 npm。

```sh
cd frontend
npm ci
npm run dev
```

打开 Vite 输出的地址，通常是 `http://localhost:5173`。首页会跳转到 `/discover`。运行 `npm run build` 生成 `dist/`。请勿提交 `node_modules/` 和 `dist/`。

## 连接网关

[请求客户端](src/axios.js) 统一使用 `/api` 前缀。[Vite 开发代理](vite.config.js) 转发前会去掉该前缀，默认网关为 `http://127.0.0.1:8000`。例如，浏览器请求 `/api/auth/login` 时，网关收到 `/auth/login`。

如需连接另一台机器上的网关，在启动 Vite 的同一个 PowerShell 窗口设置环境变量，把示例地址换成实际网关地址。

```powershell
$env:AURORA_GATEWAY_URL = 'http://localhost:8000'
npm run dev
```

部署静态文件时，需要由 Web 服务器转发 `/api/` 请求并移除该前缀。直接访问前端路由时，服务器应返回 `index.html`。

## 课程版联调

下列路径已移除 `/api` 前缀。认证与网关统一采用 `Authorization: Bearer <token>`，更新配置后请重新登录。外部 Nacos 配置如有同名属性，需要同步调整。

| 操作 | 网关路径 | 预期 |
| --- | --- | --- |
| 发现与筛选 | `/note/channel/list`、`/note/discover/note/list` | 区分无结果与加载失败，支持重试 |
| 密码登录 | `/auth/login`、`/user/user/profile` | 登录类型 2，用户资料来自数据库 |
| 个人页 | `/note/profile/note/list` | 类型 1、2、3 分别为发布、收藏、点赞 |
| 多话题图文 | `/oss/file/upload`、`/note/topic/list`、`/note/note/publish` | 上传返回可访问地址，按选择顺序提交频道和混合话题数组 `topics` |
| 笔记详情 | `/note/note/detail`、`/note/note/isLikedAndCollectedData` | 详情返回话题、正文及明细计数 |
| 作者操作 | `/note/note/update`、`/note/note/delete` | 编辑标题与正文，删除需确认，后端校验作者 |
| 关注与取消 | `/relation/relation/follow`、`/relation/relation/unfollow` | 分别传 `followUserId` 和 `unfollowUserId`。关注状态以当前登录者为准 |
| 评论点赞 | `/comment/comment/list`、`/comment/comment/child/list`、`/comment/comment/like`、`/comment/comment/unlike` | 主评、首条回复和展开后的回复均按当前用户的 `liked` 渲染，刷新后可撤销 |
| 搜索 | `/search/search/note`、`/search/search/user` | 请求页码从 1 开始。按响应中的 `pageNo` 和 `totalPage` 判断下一页，可滚动或点击加载更多 |
| 删除评论 | `/comment/comment/delete` | 传 `commentId`，仅评论作者可操作。确认后连同该条评论下的回复一起删除 |
| 互动分析 | `/note/analytics/overview` | 登录后进入 `/overview`，查看公开笔记排行、话题和统计差异 |

开发代理只在 `npm run dev` 下生效。真实联调需要[课程数据库和后端服务](../docs/课程版结构与验证.md)。`tests/frontend_check.cjs` 使用模拟接口，`tests/live_browser.cjs` 操作真实页面。启动时设置 `AURORA_DEVTOOLS=true` 可打开 Vue 调试浮窗。详见[真实联调与验收](../docs/真实联调与验收.md)。
