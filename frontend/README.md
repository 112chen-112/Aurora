# Aurora 前端

本目录来自 2025 年 4 月 4 日小哈书代码包中的 `xiaohashu-vue3.zip`。保留原工程的页面、文案、资源和依赖锁文件。仓库的 `backend/` 是小组已有的后端版本。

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

## 与现有后端联调

下表根据 [前端请求代码](src/api)、[网关路由](../backend/xiaohashu-gateway/src/main/resources/application.yaml) 和现有后端控制器整理。路径均为移除 `/api` 后的网关请求路径。运行时若加载了外部配置，请以实际配置为准。

| 页面或操作 | 网关路径 | 需核对的内容 |
| --- | --- | --- |
| 发现页 | `/note/channel/list`、`/note/discover/note/list` | 当前笔记服务缺少频道和发现页列表接口。优先联调这两项。 |
| 个人主页 | `/user/user/profile`、`/note/profile/note/list` | 当前用户和笔记服务缺少对应查询接口。登录后也会请求个人资料。 |
| 话题与互动状态 | `/note/topic/list`、`/note/note/isLikedAndCollectedData` | 需要补齐话题列表及当前用户点赞、收藏状态查询。 |
| 图片和视频上传 | `/oss/file/upload` | 文件服务有上传接口，仓库内的网关配置尚未声明 `/oss/**` 路由。 |
| 登录态 | 需要身份验证的请求 | 前端发送 `Authorization: Bearer <token>`，网关配置的令牌名为 `satoken`。联调时检查请求头、Cookie 和服务端解析方式。 |

原代码包的后端包含 `DiscoverController`、`ChannelController`、`ProfileController` 和 `TopicController` 等实现，可用于比对接口。构建前端不需要启动中间件，验证真实业务数据需要启动相关服务。
