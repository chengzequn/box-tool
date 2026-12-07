# 架构说明

## 1. 总体分层

```text
┌──────────────────────────────────────────────────────────────────┐
│ 客户端（一套代码，三端复用）                                     │
│  Vue3 + TS + Vite + Element Plus + Pinia                         │
│  ├─ platform/runtime.ts      判断是否运行在 Tauri 中             │
│  ├─ platform/tauriPdf.ts     本地 Rust 通道（图片转 PDF）        │
│  ├─ platform/tauriNet.ts     本地 Rust 通道（端口 / A·AAAA）     │
│  └─ api/tool.ts              HTTP 通道（Web / 移动端 / 回落）    │
└───────────────┬──────────────────────────────┬───────────────────┘
                │ 桌面端本地执行                │ HTTPS /app-api
                ▼                              ▼
┌──────────────────────────────┐  ┌─────────────────────────────────┐
│ Tauri 宿主（Rust）            │  │ Spring Boot 3（apps/server）     │
│ convert_images_to_pdf 命令    │  │ box-boot                         │
│ probe_port / dns_lookup 命令  │  │  └─ box-module-tool              │
│ image 解码 + 自研 PDF 写入器   │  │      ├─ catalog 工具注册表        │
└──────────────────────────────┘  │      ├─ support 公共支撑层        │
                                   │      ├─ imagepdf 图片转 PDF      │
                                   │      ├─ image   压缩/尺寸/水印    │
                                   │      ├─ pdf     合并/拆分/转图片  │
                                   │      ├─ net     端口/DNS/HTTP    │
                                   │      └─ controller REST 接口     │
                                   │  └─ box-framework                │
                                   │      ├─ auth   身份扩展点        │
                                   │      ├─ quota  配额扩展点        │
                                   │      ├─ file   存储扩展点        │
                                   │      └─ web    异常/CORS         │
                                   │  └─ box-common                   │
                                   │      统一响应 / 错误码 / 工具类   │
                                   └─────────────────────────────────┘
```

模块依赖方向单向：`box-boot → box-module-tool → box-framework → box-common`，
新工具模块（如 `box-module-net`）只需依赖 `box-framework`，由 `box-boot` 聚合启动。

## 2. 服务端关键设计

### 2.1 统一响应与异常

- `CommonResult<T>{code,msg,data}`：`code=0` 成功；工具业务错误以 HTTP 200 + 业务码返回。
- `ErrorCode` 分段：`0` 成功、`4xx/5xx` 与 HTTP 语义对齐、`1xxx` 工具业务错误（新工具按百位分段）。
- `ServiceException(ErrorCode[, msg])` 由 `GlobalExceptionHandler` 统一转换为响应，
  同时处理参数绑定、上传超限、方法不支持等场景，兜底异常只记日志不暴露堆栈。

### 2.2 三个扩展点（对接芋道会员体系的落点）

| 接口 | 当前实现 | 未来替换 |
| --- | --- | --- |
| `AuthService#currentUser()` | `AnonymousAuthService`：读 `X-Device-Id`，缺失时取 `X-Forwarded-For` + `User-Agent` 摘要 | `YudaoAuthService`：解析 `Authorization: Bearer`，调芋道 `/member/auth/get-member`，返回 `UserContext(identityType=MEMBER, userId, memberLevel)` |
| `QuotaService` | `InMemoryQuotaService`：Caffeine `expireAfterWrite` 26h，key = `ownerKey:toolCode:yyyyMMdd`，限额取 `box.quota.*` | `RedisQuotaService`：`INCR` + `EXPIRE`，支持多实例计数 |
| `FileStorageService` | `LocalFileStorageService`：落 `./data/tmp`，元数据在 `ConcurrentHashMap`，`@Scheduled` 每小时清理过期文件 | `YudaoFileStorageService`：调用芋道 `FileApi` 上传 OSS，返回可直链 URL |

`UserContext` 的 `ownerKey()` 统一生成计数归属键（匿名用 `ANONYMOUS:deviceId`，会员用 `MEMBER:userId`），
配额与存储无需关心身份来源。

### 2.3 图片转 PDF 执行链

```text
ImageToPdfController           解析 multipart 的 files + options(JSON)
      │
      ▼
ImageToPdfService              配额预检 → 转换 → 扣减配额 → 存储 → 组装结果
      │
      ├─ QuotaService.snapshot  剩余为 0 直接抛 QUOTA_EXCEEDED（不消耗）
      │
      ▼
ImagePdfConverter              PDFBox 逐图渲染
      ├─ ImageTypeUtils        MIME + 真实解码校验（防伪装扩展名）
      ├─ ImageExifSupport      读取 EXIF Orientation，必要时旋转
      ├─ PdfPageSize/AUTO      按 96 DPI 换算点数，长边不超过 A4
      ├─ JPEG → JPEGFactory    无损嵌入；其他 → LosslessFactory
      └─ CONTAIN 等比内缩居中 / COVER 放大后 clip 裁剪
      │
      ▼
FileStorageService.save        生成 token，落盘 + 记录过期时间
      │
      ▼
ImageToPdfResultVO             taskId/fileName/size/pageCount/downloadUrl/expiresAt/remainQuota
```

### 2.4 新增工具的执行链（图片 / PDF / 网络）

九个新工具共用一套支撑层，避免重复实现校验与落库：

```text
ImageToolController / PdfToolController / NetworkToolController
      │  multipart(files + options JSON) 或 JSON body
      ▼
ToolFileSupport（@Component）
      ├─ validateFiles       数量 / 扩展名 / 体积三重校验
      ├─ ensureQuota         QuotaService.snapshot，剩余为 0 抛 QUOTA_EXCEEDED
      ├─ parseOptions        Jackson 解析 options，非法枚举转 400
      ├─ finish              扣配额 → FileStorageService.save → ToolResultVO
      └─ finishAsFileOrZip   1 个产物直出，多个产物 ZIP 打包（重名加序号）
      │
      ├─ ImageProcessor      ImageIO 解码 + EXIF 校正 + 缩放/水印 + 质量参数编码
      ├─ PdfTools            PDFBox 合并 / 拆分（importPage）/ 逐页渲染
      └─ NetworkToolService  Socket 连接 / JNDI 查询 / HttpClient 手动重定向
      │
      ▼
ToolResultVO{taskId,fileName,size,downloadUrl,expiresAt,remainQuota,details[]}
```

`ResultDetail{label,value}` 让工具自描述指标（压缩率、页数、耗时等），前端一个 `ResultPanel` 即可泛化渲染，
新增工具不需要新增 VO 与前端类型。

网络工具的准入由 `TargetGuard` 统一负责：云元数据地址始终拒绝；`box.net.allow-private-target`
控制是否放行内网/本机（本地工具箱默认 `true`，生产建议 `false`）。

### 2.5 浏览器扩展信任（Windows 注册表）

Chrome / Edge 会把解压版扩展判定为不受信任并停用，需要把扩展 ID 写入组策略白名单。该工具不经过
`ToolFileSupport`，链路更短：

```text
BrowserExtTrustController  POST /app-api/tool/browser-ext-trust
      │  BrowserPolicyRequest（ids / browser / scope / action / blockOthers）
      ▼
BrowserExtTrustService
      ├─ 归一化 ID（32 位 a-p、小写去重、最多 20 个）
      ├─ 计算目标白名单 / 阻止清单（按 1..N 连续编号）
      └─ WindowsRegistryAccessor
            ├─ reg query  读取现有值（按数字键名排序）
            ├─ 写临时 .cmd 批量执行 reg delete / reg add
            └─ 直写失败 → powershell Start-Process -Verb RunAs 提权重试
      ▼
BrowserPolicyResultVO{action, scope, entries[], elevated, message}
```

`WindowsRegistryAccessor` 只依赖系统自带 `reg.exe` / `powershell.exe`，命令统一落临时批处理，
避免逐条命令行转义；读取失败返回空列表，写入失败透传退出码与输出摘要。策略键固定为：

- Chrome：`SOFTWARE\Policies\Google\Chrome\ExtensionInstallAllowlist`
- Edge：`SOFTWARE\Policies\Microsoft\Edge\ExtensionInstallAllowlist`

该接口操作的是 **运行服务端那台机器** 的注册表，定位为本地工具箱；部署到远程服务器时不应暴露给外部用户。

## 3. 客户端设计

### 3.1 目录职责

| 目录 | 职责 |
| --- | --- |
| `src/api` | axios 实例（注入 `X-Device-Id`、统一解包 `CommonResult`）、工具接口封装、类型定义 |
| `src/platform` | 双通道：`runtime.ts` 探测 `window.__TAURI_INTERNALS__`；`tauriPdf.ts` / `tauriNet.ts` 本地通道与回落 |
| `src/composables` | `useFileQueue`（文件队列与校验）、`useToolRunner`（提交、配额同步、下载） |
| `src/stores` | Pinia：工具清单、配额快照（按当前工具）、服务端健康状态 |
| `src/layouts` | 侧栏 + 顶栏响应式骨架，窄屏收成抽屉 |
| `src/views` | `HomeView` 工具宫格、`ToolsImageToPdf`、`ToolsImageCompress/Resize/Watermark`、`ToolsPdfMerge/Split/ToImage`、`ToolsPortCheck/DnsLookup/HttpProbe`、`ToolsBrowserExtTrust`、`AboutView` |
| `src/components` | `ToolCard`、`FileDropzone`、`QuotaBadge`；`components/tool/` 下 `ToolPanel`（双栏骨架）、`ResultPanel`、`FileQueue` |
| `src-tauri` | Tauri v2 配置、能力声明、`convert_images_to_pdf` / `probe_port` / `dns_lookup` 命令 |

### 3.2 双通道决策

```text
用户点击转换
   │
   ├─ isTauri() == false ──────────────────────► HTTP: POST /app-api/tool/image-to-pdf
   │
   └─ isTauri() == true
        ├─ 弹出保存路径（plugin-dialog）
        ├─ invoke('convert_images_to_pdf', { inputPaths, outputPath, options })
        │     └─ 成功 → 结束，不上传任何数据
        └─ 失败（无权限 / 解码失败 / 命令不可用）
              └─ 读本地文件 → 走 HTTP 通道，并在界面提示已回落
```

本地通道不上传文件，隐私更好；HTTP 通道保证功能始终可用。两条通道使用同一套 `options` 参数结构。

网络工具同样本地优先，但能力范围更窄：

```text
端口检测 / DNS 查询 / HTTP 探测
   │
   ├─ 桌面端 probe_port     ── TCP 连接探测，失败回 null
   ├─ 桌面端 dns_lookup     ── 仅 A / AAAA（ToSocketAddrs），其余记录返 Err
   └─ null / Err 或非桌面端 ──► JSON 接口：/port-check、/dns-lookup、/http-probe
```

Rust 侧只用 `std::net`，不引入新 crate；MX / TXT / NS / CNAME 与 HTTP 探测固定由服务端发起，
页面在标题标签中标注当前通道。

## 4. 新增工具接入模板

以「PDF 合并」为例，服务端 3 步 + 前端 2 步。

### 4.1 服务端

**Step 1 — 注册工具定义**（`ToolRegistry` 中把对应条目改为 `ENABLED` 并补 `path`）

```java
new ToolDefinition("pdf-merge", "PDF 合并", CATEGORY_FILE, "文件转换",
        "多个 PDF 按顺序合并为一个文件", "DocumentCopy",
        "/tools/pdf-merge", ToolStatus.ENABLED, ALL_PLATFORMS)
```

**Step 2 — 实现业务组件**（`com.boxtool.tool.pdf.PdfToolService`）

```java
@Component
public class PdfToolService {
    public ToolResultVO merge(List<MultipartFile> files, PdfMergeOptions options, UserContext user) {
        // toolFileSupport.validateFiles(...) → ensureQuota(user, ToolCodes.PDF_MERGE)
        // → PDFBox 处理 → toolFileSupport.finish(...) / finishAsFileOrZip(...)
    }
}
```

参数类（`*Options`）为普通 POJO，用 `toolFileSupport.parseOptions(optionsJson, PdfMergeOptions.class, null)` 解析，
解析失败自动转为 `400`。

**Step 3 — 暴露接口**（`com.boxtool.tool.controller.PdfToolController`）

```java
@RestController
@RequestMapping("/app-api/tool")
public class PdfToolController {
    @PostMapping("/pdf-merge")
    public CommonResult<ToolResultVO> merge(@RequestPart("files") List<MultipartFile> files,
                                            @RequestParam(value = "options", required = false) String options) { ... }
}
```

下载复用现有 `GET /app-api/tool/download/{token}`，无需新增。

### 4.2 前端

**Step 1 — 新增页面** `src/views/ToolsPdfMerge.vue`：复用 `ToolPanel`（标题 + 双栏骨架）、`FileDropzone`、
`FileQueue`、`ResultPanel` 与 `useFileQueue` / `useToolRunner` 两个 composable，只需写表单与提交函数；
并在 `src/router/index.ts` 注册路由 `tools/pdf-merge`。

**Step 2 — 新增接口封装** `src/api/tool.ts` 追加 `mergePdfs(files, options)`（`postForm` + `buildForm`），
类型在 `src/api/types.ts` 追加。

首页宫格与左侧分类菜单无需改动——它们完全由 `/app-api/tool/catalog` 驱动。

### 4.3 检查清单

- [ ] 工具编码加入 `ToolCodes` 常量，`ToolRegistry` 改为 `ENABLED` 并补 `path`
- [ ] 错误码按新工具分段（如 2xxx）
- [ ] 配额 key 使用工具编码，避免与其他工具串号
- [ ] 限流/体积上限写入 `box.image` / `box.pdf` / `box.net` 配置，不硬编码
- [ ] 单元测试覆盖参数校验与产物页数/尺寸
- [ ] 桌面端如需离线能力，再补 `src-tauri` 对应命令与回落分支

## 5. 设计取舍

| 取舍 | 说明 |
| --- | --- |
| 自建轻量多模块，不用芋道整包 | 启动快、依赖少；芋道能力通过 3 个扩展点在适配层接入，不改业务代码 |
| 无 DB / 无 Redis | 首期纯游客、单实例即可运行；接口抽象保证后续平滑替换 |
| 业务错误返回 HTTP 200 | 前端统一拦截 `code` 映射文案，避免与网关/代理层 4xx 行为耦合 |
| 手写 PDF 写入器（Rust 侧） | 避免 `printpdf` 等库 API 变动风险；只覆盖「图片转 PDF」这一确定场景 |
| 图片白名单限定 JDK ImageIO 支持格式 | 零额外原生依赖；WebP 需引入解码库，后续按需评估 |
| 多产物统一 ZIP，不新增多文件下载接口 | 一次请求一个令牌，前端只需一个下载按钮；ZIP 由 `ZipPacker` 内存打包，限制 500 条目 / 512MB |
| 网络工具不引入 netty/dnsjava | 端口用 `Socket.connect(timeout)`、DNS 用 JDK 自带 JNDI、HTTP 用 `java.net.http.HttpClient`（手动跟随以便记录重定向链），零新增 Maven 依赖 |
| 网络探测默认允许内网 | 本地工具箱需探测本机服务；云元数据地址始终拦截，生产部署改 `box.net.allow-private-target=false` |
| 视频工具暂不上线 | 视频转码依赖 ffmpeg，本机与其后部署均需额外二进制，故保持 `COMING_SOON` |
