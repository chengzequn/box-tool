# 开发环境搭建

## 1. 必需组件

| 组件 | 版本要求 | 本机实测 |
| --- | --- | --- |
| JDK | 17 | `D:\App\jdk\jdk-17.0.0.1`（另有 `D:\App\jdk\jdk-21` 可选，未验证兼容性） |
| Node.js | ≥ 20 | `v24.11.1`（`D:\Data\nvm4w\nodejs`） |
| Maven | 无需全局安装 | 由 `apps/server/mvnw` 自动下载 3.9.9 |
| Rust + Cargo | 可选，仅桌面端 | 本机未安装 |
| Git | — | `2.56.1` |

## 2. 服务端

### 2.1 指定 JDK 17

`mvnw` 读取 `JAVA_HOME`，Windows PowerShell 下临时设置：

```powershell
$env:JAVA_HOME = 'D:\App\jdk\jdk-17.0.0.1'
```

持久化可用：

```powershell
[Environment]::SetEnvironmentVariable('JAVA_HOME', 'D:\App\jdk\jdk-17.0.0.1', 'User')
```

### 2.2 常用命令

在 `apps/server` 目录执行：

```powershell
# 编译打包（跳过测试）
.\mvnw.cmd -DskipTests package

# 运行全部单元测试
.\mvnw.cmd test

# 只跑某个模块的测试
.\mvnw.cmd -pl box-module-tool test

# 启动服务（默认端口见 server.port，当前 48081）
.\mvnw.cmd -pl box-boot -am spring-boot:run
```

产物：`apps/server/box-boot/target/box-server.jar`，可直接 `java -jar` 启动。

### 2.3 首次构建慢/失败

若 Maven 中央仓连接不稳定，在 `C:\Users\<用户>\.m2\settings.xml` 增加镜像：

```xml
<mirrors>
  <mirror>
    <id>aliyun</id>
    <mirrorOf>central</mirrorOf>
    <url>https://maven.aliyun.com/repository/public</url>
  </mirror>
</mirrors>
```

### 2.4 端口与配置

主要配置在 `apps/server/box-boot/src/main/resources/application.yml`：

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `server.port` | 48081 | 服务端口（需与 `vite.config.ts` 代理 target、`tauri.conf.json` 无冲突） |
| `spring.servlet.multipart.max-file-size` | 20MB | 单文件上限 |
| `spring.servlet.multipart.max-request-size` | 100MB | 单次请求上限 |
| `box.storage.tmp-dir` | ./data/tmp | 转换产物目录 |
| `box.storage.ttl-minutes` | 120 | 产物保留时长 |
| `box.quota.anonymous-daily-limit` | 20 | 匿名用户每日次数 |
| `box.quota.member-daily-limit` | 200 | 会员每日次数（接入后生效） |
| `box.image-pdf.max-files` | 20 | 单次最多图片数 |
| `box.image-pdf.max-file-size-mb` | 20 | 单张图片体积上限 |
| `box.web.cors-allowed-origin-patterns` | `http://localhost:[*]` 等 | 跨域白名单；开发期放行本机任意端口（Vite 代理会透传 `Origin` 头，端口一变就会被拦），生产环境需改成具体域名 |

`application-local.yml` 用于本地覆盖，启动加 `--spring.profiles.active=local` 生效。

## 3. 前端（网页）

在 `apps/client` 目录执行：

```powershell
npm.cmd install
npm.cmd run dev
```

> Windows 提示「无法加载文件 npm.ps1，因为在此系统上禁止运行脚本」时，用 `npm.cmd` 代替 `npm`，
> 或执行 `Set-ExecutionPolicy -Scope CurrentUser RemoteSigned` 放开脚本策略。

构建（含 `vue-tsc` 类型检查）：

```powershell
npm.cmd run build
npm.cmd run preview
```

环境变量：`.env.development` 中的 `VITE_API_BASE` 默认留空，开发期由 Vite 代理
`/app-api` → `http://localhost:48080`；生产部署若前后端不同域，设置该变量为完整接口前缀。

## 4. 桌面端（Tauri v2）

仅在需要编译桌面端时安装：

1. **Rust 工具链**

```powershell
# 安装 rustup 后（https://rustup.rs）
rustup default stable-x86_64-pc-windows-msvc
```

2. **MSVC 生成工具**：安装 Visual Studio Build Tools，勾选「使用 C++ 的桌面开发」。
3. **WebView2**：Windows 10/11 通常已内置，缺失时装 Evergreen Runtime。

安装后：

```powershell
cd apps/client
npm.cmd run tauri:dev     # 开发模式
npm.cmd run tauri:build   # 打包安装包
```

首次打包前需生成图标（`src-tauri/icons` 目前只有占位说明）：

```powershell
cd apps/client
npx tauri icon ./logo.png
```

### 4.1 本地通道说明

桌面端 `src-tauri/src/lib.rs` 暴露 `convert_images_to_pdf` 命令，内部用 `image` 解码 +
自研 PDF 1.4 写入器（`src/pdf.rs`），不依赖外部进程。前端 `src/platform/tauriPdf.ts` 会先尝试本地通道，
遇到任何错误自动回落到 `/app-api/tool/image-to-pdf`。

已知差异：本地通道不读取 EXIF 方向，竖拍照片可能旋转方向不一致；服务端通道已处理该情况。

## 5. 移动端（预留）

`tauri.conf.json` 已按 Tauri v2 结构组织，接入手机端需额外：

```powershell
cd apps/client
npm.cmd run tauri android init   # 需已安装 Android SDK / NDK
npm.cmd run tauri ios init       # 需 macOS + Xcode
```

本轮不执行，仅保留配置与响应式布局。

## 6. 常见问题

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| `mvn` 不是内部或外部命令 | 本机未装全局 Maven | 改用 `apps/server/mvnw.cmd` |
| `mvnw.cmd` 报找不到 Java | 未设置 `JAVA_HOME` | 按 2.1 设置后重开终端 |
| `npm.ps1 禁止运行脚本` | PowerShell 执行策略 | 用 `npm.cmd` 或放开策略 |
| `Port 5174 is already in use` | 端口被其他项目或另一个 dev 进程占用 | 临时换端口 `npm.cmd run dev -- --port 5175 --strictPort`；若要改默认端口，需同步修改 `vite.config.ts`、`tauri.conf.json` 的 `devUrl` 与服务端 CORS 白名单 |
| 前端请求 404/跨域 | 服务端未启动或端口不符 | 先确认 `server.port` 与 `vite.config.ts` 代理 target 一致（当前 48081），再检查代理配置 |
| 上传返回 1002 | 图片格式不在白名单 | 仅支持 JPG/PNG/BMP/GIF |
| 上传返回 1005 | 当日配额用尽 | 调整 `box.quota.anonymous-daily-limit` 或换设备标识 |
| POST 返回 **403 `Invalid CORS request`** | 浏览器 `Origin` 不在白名单（同源 GET 不带 `Origin`，所以首页正常、上传才报错） | 确认 `box.web.cors-allowed-origin-patterns` 包含实际端口，开发环境用 `http://localhost:[*]`；修改后需重启后端 |
