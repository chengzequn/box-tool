# box-tool 工具百宝箱

一套前端同时服务 **网页 / Tauri 桌面 / 移动端** 的在线工具集，服务端基于 Spring Boot 3。
现已上线 11 个工具（图片转 PDF、图片压缩 / 尺寸调整 / 加水印、PDF 合并 / 拆分 / 转图片、端口检测 / DNS 查询 / HTTP 探测、
浏览器插件信任），视频类工具（视频转码、视频转 GIF）仍在规划中，已在工具注册表中占位。

## 特性

- **一套前端，三端复用**：Vue3 + TS + Vite + Element Plus，桌面端由 Tauri v2 打包。
- **双通道执行**：桌面端优先调用本地 Rust 命令离线处理（图片转 PDF、端口探测、A/AAAA 解析），失败或不可用时自动回落到服务端接口；Web/移动端直接走服务端。
- **游客可用 + 可扩展身份**：首期无登录，按设备指纹（`X-Device-Id`）计次；`AuthService` / `QuotaService` / `FileStorageService` 三个扩展点已预留芋道会员体系与 OSS 接入。
- **声明式工具注册表**：新增工具只需登记一条 `ToolDefinition`，前端首页宫格与分类菜单自动出现。
- **纯本地零部署依赖**：临时文件落本地磁盘并定时清理，配额用 Caffeine 内存计数，无需 MySQL/Redis。

## 目录结构

```text
box-tool/
├─ apps/
│  ├─ server/                 # Spring Boot 3 多模块
│  │  ├─ box-common/          # 统一响应、错误码、工具类
│  │  ├─ box-framework/       # 鉴权 / 配额 / 存储扩展点、全局异常、CORS
│  │  ├─ box-module-tool/     # 工具注册表 + 图片 / PDF / 网络工具实现与接口
│  │  └─ box-boot/            # 启动模块与配置文件
│  └─ client/                 # Vue3 客户端
│     ├─ src/                 # 页面、组件、api、platform 双通道
│     └─ src-tauri/           # Tauri v2 骨架（本地转换与网络探测命令）
├─ docs/                      # 环境、架构、接口文档
├─ tools/
│  └─ browser-ext-trust/      # 独立命令行工具：浏览器扩展信任（无需启动服务）
└─ .editorconfig  .gitignore
```

## 环境要求

| 组件 | 版本 | 说明 |
| --- | --- | --- |
| JDK | 17 | Spring Boot 3 基线 |
| Node.js | ≥ 20 | 推荐 22/24 |
| Rust | 可选 | 仅编译 Tauri 桌面端时需要 |
| Maven | 无需全局安装 | 使用 `apps/server/mvnw` 包装器 |

详细安装与本机路径见 [docs/dev-setup.md](docs/dev-setup.md)。

## 快速开始

### 1. 启动服务端

```bash
cd apps/server
# Windows
mvnw.cmd -pl box-boot -am spring-boot:run
# macOS / Linux
./mvnw -pl box-boot -am spring-boot:run
```

服务默认监听 `http://localhost:48081`（`server.port`），接口前缀 `/app-api`。

### 2. 启动前端（网页）

```bash
cd apps/client
npm install
npm run dev
```

打开 `http://localhost:5174`，开发期 `/app-api` 由 Vite 代理到服务端，无需额外配置。

### 3. 启动桌面端（需已安装 Rust 与 WebView2）

```bash
cd apps/client
npm run tauri:dev
```

## 常用命令

| 场景 | 命令 |
| --- | --- |
| 服务端打包 | `apps/server/mvnw.cmd -DskipTests package` |
| 服务端单元测试 | `apps/server/mvnw.cmd test` |
| 前端类型检查 + 构建 | `cd apps/client && npm run build` |
| 前端本地预览产物 | `cd apps/client && npm run preview` |
| Tauri 桌面打包 | `cd apps/client && npm run tauri:build` |

## 浏览器插件信任

Chrome / Edge 会把解压版（unpacked）扩展标记为不受信任并停用，需要把扩展 ID 写入组策略白名单
（`ExtensionInstallAllowlist`）。项目提供两种用法：

- **网页 / 桌面端**：打开「系统维护 → 浏览器插件信任」，粘贴 32 位扩展 ID，默认同时写入 Chrome 与 Edge，点击「写入信任」。
- **独立脚本**（无需启动服务）：双击 `tools/browser-ext-trust/grant-ext-trust.cmd`，按提示粘贴 ID 后回车即可；
  也可直接传参：

```bat
tools\browser-ext-trust\grant-ext-trust.cmd abcdefghijklmnopabcdefghijklmnop
tools\browser-ext-trust\grant-ext-trust.cmd abcdefghijklmnopabcdefghijklmnop -Remove
```

写入 `HKEY_LOCAL_MACHINE\SOFTWARE\Policies\...` 需要管理员权限，脚本与服务端都会在需要时弹出 UAC 授权窗口，
选择「是」即可。完成后需完全退出并重新打开浏览器，或到 `chrome://policy` / `edge://policy` 点「重新加载政策」。

## 已上线 / 规划中的工具

| 工具 | 分类 | 状态 |
| --- | --- | --- |
| 图片转 PDF | 图片处理 | ✅ 已上线（桌面端本地优先） |
| 图片压缩 / 尺寸调整 / 加水印 | 图片处理 | ✅ 已上线 |
| PDF 合并 / 拆分 / 转图片 | 文件转换 | ✅ 已上线 |
| 端口检测 / DNS 查询 / HTTP 探测 | 网络维护 | ✅ 已上线（端口与 A/AAAA 桌面端本地优先） |
| 浏览器插件信任 | 系统维护 | ✅ 已上线（Windows，写注册表策略） |
| 视频转码 / 视频转 GIF | 视频处理 | 规划中（依赖 ffmpeg，暂未实现） |

工具清单由服务端 `ToolRegistry` 统一维护，前端无需硬编码。

## 文档

- [docs/dev-setup.md](docs/dev-setup.md)：本机环境、构建与常见问题
- [docs/architecture.md](docs/architecture.md)：分层设计、扩展点、新增工具接入模板
- [docs/api.md](docs/api.md)：接口契约与示例

## 当前限制

- 图片格式白名单为 jpg / jpeg / png / bmp / gif（JDK 内置 ImageIO 能力范围），未接入 WebP 解码库；GIF 动图按首帧处理。
- 图片单批最多 20 张、单张 20MB；PDF 单批最多 20 个、单个 50MB；PDF 合并上限 500 页、PDF 转图片最多渲染 200 页。
- 加密 PDF 不支持处理，会返回「PDF 已加密」错误码。
- 网络工具默认放行内网与本机目标（`box.net.allow-private-target=true`，本地工具箱需要），仅拦截云元数据地址；生产部署应改为 `false`。
- 桌面端网络工具只做 TCP 端口探测与 A/AAAA 解析，MX / TXT / NS / CNAME 与 HTTP 探测一律回落服务端。
- 配额计数与临时文件均为实例内存 / 本地磁盘，重启后计数清零、未下载产物失效，符合首期纯游客定位。
- 桌面端本地转换不处理 EXIF 方向信息（服务端通道会按 EXIF 自动纠正）。
- 浏览器插件信任仅支持 Windows 本机：写入 Policies 键需要管理员授权（UAC），且 Chrome 137+ 仍需保持「开发者模式」；
  写策略接口操作的是运行服务端那台机器的注册表，部署到远程服务器时不要暴露给外部用户。
- `src-tauri/icons` 仅含占位说明，打包安装包前需执行 `npx tauri icon ./logo.png` 生成图标。
