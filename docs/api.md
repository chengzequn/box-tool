# 接口契约

## 通用约定

- 服务基地址：`http://localhost:48081`（由 `server.port` 控制）
- 客户端接口前缀：`/app-api`；后台接口前缀 `/admin-api`（预留，暂未实现）
- 响应结构统一为 `CommonResult<T>`：

```json
{ "code": 0, "msg": "成功", "data": {} }
```

`code = 0` 表示成功，其余为错误码（见文末表格）。

### 身份识别

首期无登录。客户端生成并持久化一个设备标识，放在请求头：

```
X-Device-Id: 6f1d2c9a4b7e8f03a1c5d6e7f8091a2b
```

- 缺失时服务端回落到 `X-Forwarded-For` + `User-Agent` 摘要，仍缺失则视为同一匿名用户；
- 配额按「身份 + 工具 + 自然日」计数，接入会员体系后由 `AuthService` 换成 Bearer Token 即可。

## 接口列表

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/app-api/tool/catalog` | 工具清单 |
| GET | `/app-api/tool/quota?toolCode=image-to-pdf` | 当前身份剩余次数（按工具独立计数） |
| GET | `/app-api/tool/health` | 服务可用性探测 |
| POST | `/app-api/tool/image-to-pdf` | 图片转 PDF |
| POST | `/app-api/tool/image-compress` | 图片压缩 |
| POST | `/app-api/tool/image-resize` | 图片尺寸调整 |
| POST | `/app-api/tool/image-watermark` | 图片加水印 |
| POST | `/app-api/tool/pdf-merge` | PDF 合并 |
| POST | `/app-api/tool/pdf-split` | PDF 拆分 |
| POST | `/app-api/tool/pdf-to-image` | PDF 转图片 |
| POST | `/app-api/tool/port-check` | 端口检测（JSON） |
| POST | `/app-api/tool/dns-lookup` | DNS 查询（JSON） |
| POST | `/app-api/tool/http-probe` | HTTP 探测（JSON） |
| POST | `/app-api/tool/browser-ext-trust` | 写入 / 移除浏览器扩展信任策略（Windows） |
| GET | `/app-api/tool/browser-ext-trust/status` | 查询浏览器扩展信任策略现状（Windows） |
| GET | `/app-api/tool/download/{token}` | 下载生成物 |

---

### GET /app-api/tool/catalog

返回全部工具定义，前端首页宫格、分类菜单与「即将上线」置灰状态均由它驱动。

```json
{
  "code": 0,
  "msg": "成功",
  "data": [
    {
      "code": "image-to-pdf",
      "name": "图片转 PDF",
      "categoryCode": "image",
      "categoryName": "图片处理",
      "description": "多张图片合并导出为一个 PDF，支持页尺寸、方向、边距与适应方式",
      "icon": "Picture",
      "path": "/tools/image-to-pdf",
      "status": "ENABLED",
      "platforms": ["web", "desktop", "mobile"]
    },
    {
      "code": "video-transcode",
      "name": "视频转码",
      "categoryCode": "video",
      "categoryName": "视频处理",
      "description": "常见视频格式互转，支持压缩体积",
      "icon": "VideoCamera",
      "path": null,
      "status": "COMING_SOON",
      "platforms": ["web", "desktop", "mobile"]
    }
  ]
}
```

`status` 取值：`ENABLED`（可用）/ `COMING_SOON`（置灰占位）。

---

### GET /app-api/tool/quota

| 参数 | 位置 | 必填 | 说明 |
| --- | --- | --- | --- |
| toolCode | query | 否 | 默认 `image-to-pdf` |

```json
{
  "code": 0,
  "msg": "成功",
  "data": { "dailyLimit": 20, "used": 3, "remain": 17, "resetAt": "2026-12-05T00:00:00" }
}
```

`resetAt` 为下一次配额重置时间（服务端本地时区）。

---

### GET /app-api/tool/health

```json
{ "code": 0, "msg": "成功", "data": { "status": "UP", "app": "box-server", "time": "2026-12-04T09:10:11.123" } }
```

桌面端在调用本地 Rust 通道前可先探测此接口，用于判断是否具备回落到服务端的条件。

---

### POST /app-api/tool/image-to-pdf

`Content-Type: multipart/form-data`

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| files | file[] | 是 | 有序图片，顺序即 PDF 页顺序；数量 ≤ 20，单文件 ≤ 20MB |
| options | string(JSON) | 否 | 页面参数，省略则用默认值 |

`options` 字段：

| 字段 | 取值 | 默认 | 说明 |
| --- | --- | --- | --- |
| pageSize | `A4` / `A5` / `LETTER` / `AUTO` | `A4` | `AUTO` 按图片像素（96 DPI）生成页面，长边不超过 A4 长边 |
| orientation | `AUTO` / `PORTRAIT` / `LANDSCAPE` | `AUTO` | `AUTO` 按图片横竖自动选择 |
| marginMm | 0 - 50 | `10` | 页边距（毫米） |
| fit | `CONTAIN` / `COVER` | `CONTAIN` | `CONTAIN` 等比完整显示；`COVER` 等比铺满后裁剪 |
| fileName | string | 自动生成 | 输出文件名，可含 `.pdf` 后缀 |

枚举值大小写不敏感（`a4` / `contain` 同样可用）。

请求示例（PowerShell）：

```powershell
curl.exe -X POST http://localhost:48081/app-api/tool/image-to-pdf `
  -H "X-Device-Id: demo-device" `
  -F "files=@a.jpg" -F "files=@b.png" `
  -F 'options={"pageSize":"A4","orientation":"AUTO","marginMm":10,"fit":"CONTAIN"}'
```

响应：

```json
{
  "code": 0,
  "msg": "成功",
  "data": {
    "taskId": "3f2c1d0e9b8a4c5d9e7f6a1b2c3d4e5f",
    "fileName": "a.pdf",
    "size": 15071,
    "pageCount": 2,
    "downloadUrl": "/app-api/tool/download/3f2c1d0e9b8a4c5d9e7f6a1b2c3d4e5f",
    "expiresAt": "2026-12-04T11:10:11.123",
    "remainQuota": 19
  }
}
```

处理规则：

1. 文件数、体积、MIME 与真实图片解码（`ImageIO`）三重校验，伪装扩展名会被拒绝；
2. JPEG 原图走 `JPEGFactory` 无损嵌入，其余格式走 `LosslessFactory`；
3. 服务端按 EXIF Orientation 自动纠正旋转；
4. 配额在转换成功后扣减，失败不计次；
5. 产物默认保留 120 分钟（`box.storage.ttl-minutes`），定时任务每小时清理过期文件。

---

### 文件产出类工具（图片 / PDF）

`image-compress`、`image-resize`、`image-watermark`、`pdf-merge`、`pdf-split`、`pdf-to-image` 六个接口均使用
`multipart/form-data`，字段与 `image-to-pdf` 一致：`files`（文件数组）+ `options`（JSON 字符串，可省略）。

响应统一为 `ToolResult`：

```json
{
  "code": 0,
  "msg": "成功",
  "data": {
    "taskId": "3f2c1d0e9b8a4c5d9e7f6a1b2c3d4e5f",
    "fileName": "images-compressed.zip",
    "size": 22414,
    "downloadUrl": "/app-api/tool/download/3f2c1d0e9b8a4c5d9e7f6a1b2c3d4e5f",
    "expiresAt": "2026-12-04T11:10:11.123",
    "remainQuota": 19,
    "details": [
      { "label": "处理图片", "value": "2 张" },
      { "label": "原始体积", "value": "48.3 KB" },
      { "label": "输出体积", "value": "47.0 KB" },
      { "label": "压缩率", "value": "2.7%" }
    ]
  }
}
```

`details` 为各工具自描述的指标列表，前端统一渲染，新增工具无需改动前端类型。

**输出策略**：单个产出文件时直接返回该文件（`%PDF-` / `\x89PNG` / `\xFF\xD8`）；多个产出文件时自动打包为 ZIP（`PK\x03\x04`）。

#### POST /app-api/tool/image-compress

| 字段 | 取值 | 默认 | 说明 |
| --- | --- | --- | --- |
| quality | 10 - 100 | 75 | 仅 JPEG 生效，按 `ImageWriter` 质量参数重编码 |
| format | `AUTO` / `JPEG` / `PNG` | `AUTO` | `AUTO` 跟随原图扩展名 |
| fileName | string | 自动生成 | 输出名（不含扩展名）；多文件时叠加序号 |

单批 ≤ 20 张、单张 ≤ 20MB，限 JPG/JPEG/PNG/BMP/GIF；GIF 按首帧处理。

#### POST /app-api/tool/image-resize

| 字段 | 取值 | 默认 | 说明 |
| --- | --- | --- | --- |
| width / height | 0 - 12000 | 0 | 至少填一项；0 表示按比例由另一边推导 |
| keepRatio | boolean | true | 等比缩放时按目标框取较小边 |
| allowUpscale | boolean | false | 关闭时目标大于原图则保持原尺寸 |
| format | `AUTO` / `JPEG` / `PNG` | `AUTO` | 输出格式 |
| fileName | string | 自动生成 | 输出名 |

#### POST /app-api/tool/image-watermark

| 字段 | 取值 | 默认 | 说明 |
| --- | --- | --- | --- |
| text | string | - | 必填，水印文字 |
| mode | `TILE` / `SINGLE` | `TILE` | `TILE` 绕中心旋转后平铺铺满整图，`SINGLE` 单条按九宫格定位 |
| fontSizePercent | 1 - 20 | 5 | 字号占图片宽度的百分比，按原图分辨率换算 |
| spacing | 0.5 - 8 | 2 | 平铺间距，字号大小的倍数，仅 `TILE` 生效 |
| angle | 0 - 90 | 30 | 逆时针倾斜角度（度），仅 `TILE` 生效 |
| color | `#RRGGBB` | `#9CA3AF` | 文字颜色 |
| opacity | 5 - 100 | 35 | 不透明度（百分比） |
| position | `TOP_LEFT` … `BOTTOM_RIGHT` | `CENTER` | 单条模式的位置，仅 `SINGLE` 生效 |
| padding | 0 - 500 | 24 | 单条模式距图片边缘留白（像素） |
| format / fileName | 同压缩 | - | 输出格式与文件名 |

平铺算法参考常见证照水印：以画布中心为原点逆时针旋转，横向步长为 `文字宽度 + 字号 × spacing`，
纵向步长为 `字号 + 字号 × spacing × 0.6`，并按旋转后的外接矩形扩大绘制范围，保证四角铺满。

#### POST /app-api/tool/pdf-merge

| 字段 | 取值 | 默认 | 说明 |
| --- | --- | --- | --- |
| fileName | string | `merged.pdf` | 输出文件名 |

至少 2 个 PDF，列表顺序即合并顺序；单批 ≤ 20 个、单个 ≤ 50MB，合并后 ≤ 500 页。

#### POST /app-api/tool/pdf-split

| 字段 | 取值 | 默认 | 说明 |
| --- | --- | --- | --- |
| mode | `EVERY_PAGE` / `RANGE` | `EVERY_PAGE` | 拆分方式 |
| ranges | string | - | 仅 `RANGE` 生效，形如 `1-3,5`；页码从 1 开始 |
| fileName | string | 原文件名 | 输出名 |

仅接受 1 个 PDF；单段范围直接输出 PDF，多段输出 ZIP（`page-001.pdf`）。

#### POST /app-api/tool/pdf-to-image

| 字段 | 取值 | 默认 | 说明 |
| --- | --- | --- | --- |
| dpi | 72 - 300 | 150 | 渲染清晰度 |
| format | `PNG` / `JPEG` | `PNG` | 输出图片格式 |
| fileName | string | `page` | 仅单页时生效 |

仅接受 1 个 PDF，最多渲染 200 页；单页直接输出图片，多页输出 ZIP。

---

### 网络探测类工具（JSON）

三个接口均为 `application/json` 请求体，每次请求消耗对应工具的 1 次配额。

#### POST /app-api/tool/port-check

```json
{ "host": "127.0.0.1", "ports": [80, 443, 8080], "timeoutMs": 2000 }
```

| 字段 | 取值 | 默认 | 说明 |
| --- | --- | --- | --- |
| host | string | - | 必填，域名或 IP |
| ports | number[] | - | 必填，1 - 16 个，自动去重 |
| timeoutMs | 200 - 10000 | 3000 | 单端口连接超时 |

```json
{
  "code": 0,
  "msg": "成功",
  "data": {
    "host": "127.0.0.1",
    "elapsedMs": 22,
    "results": [
      { "port": 8080, "open": true, "elapsedMs": 2, "message": "端口开放" },
      { "port": 64999, "open": false, "elapsedMs": 14, "message": "连接失败或被拒绝" }
    ]
  }
}
```

#### POST /app-api/tool/dns-lookup

```json
{ "domain": "example.com", "recordType": "A" }
```

`recordType` 取值：`A` / `AAAA` / `CNAME` / `MX` / `TXT` / `NS`，基于 JDK 自带 JNDI（`com.sun.jndi.dns`），无第三方依赖。

```json
{
  "code": 0,
  "msg": "成功",
  "data": { "domain": "localhost", "recordType": "A", "records": ["127.0.0.1"], "elapsedMs": 22 }
}
```

未查到记录时返回 `1009`。

#### POST /app-api/tool/http-probe

```json
{ "url": "https://example.com", "method": "GET", "followRedirects": true }
```

| 字段 | 取值 | 默认 | 说明 |
| --- | --- | --- | --- |
| url | string | - | 必填，仅支持 `http://` / `https://` |
| method | `GET` / `HEAD` | `GET` | 请求方法 |
| followRedirects | boolean | true | 手动逐跳跟随，最多 5 跳 |

```json
{
  "code": 0,
  "msg": "成功",
  "data": {
    "status": 200,
    "finalUrl": "https://example.com/",
    "elapsedMs": 83,
    "redirects": [{ "statusCode": 301, "fromUrl": "http://example.com", "location": "https://example.com/" }],
    "headers": { "content-type": ["text/html"] },
    "contentType": "text/html",
    "contentLength": -1
  }
}
```

`contentLength` 为 -1 表示响应未携带 `Content-Length`（如分块传输）。

#### 目标准入（TargetGuard）

- 始终拒绝云元数据地址（`169.254.0.0/16`、`metadata.google.internal`）；
- `box.net.allow-private-target=true`（默认）允许探测本机与内网，方便本地工具箱使用；生产部署应改为 `false`，
  届时回环、私有网段、链路本地与组播地址一律拒绝（错误码 `1008`）。

---

### 系统维护类工具（JSON）

#### POST /app-api/tool/browser-ext-trust

把解压版扩展的 ID 写入 Chrome / Edge 的 `ExtensionInstallAllowlist` 组策略，或从白名单移除。
仅 Windows 可用；`Policies` 键默认只有管理员可写，服务端先尝试直写，失败后通过 UAC 提权重试。

```json
{
  "extensionIds": ["abcdefghijklmnopabcdefghijklmnop"],
  "browser": "BOTH",
  "scope": "MACHINE",
  "action": "ALLOW",
  "blockOthers": false
}
```

| 字段 | 取值 | 默认 | 说明 |
| --- | --- | --- | --- |
| extensionIds | string[] | - | 必填，1 - 20 项；元素内可用逗号、分号或空白分隔，统一小写去重 |
| browser | `CHROME` / `EDGE` / `BOTH` | `BOTH` | 目标浏览器 |
| scope | `MACHINE` / `USER` | `MACHINE` | 写 HKLM（所有用户）或 HKCU（当前用户） |
| action | `ALLOW` / `REMOVE` | `ALLOW` | 写入或移除 |
| blockOthers | boolean | false | 写入时同时把 `ExtensionInstallBlocklist\1` 设为 `*`；移除时撤销该条目 |

```json
{
  "code": 0,
  "msg": "成功",
  "data": {
    "action": "ALLOW",
    "scope": "MACHINE",
    "entries": [
      {
        "browser": "Chrome",
        "hive": "HKEY_LOCAL_MACHINE",
        "keyPath": "HKEY_LOCAL_MACHINE\\SOFTWARE\\Policies\\Google\\Chrome\\ExtensionInstallAllowlist",
        "allowlist": ["abcdefghijklmnopabcdefghijklmnop"],
        "added": ["abcdefghijklmnopabcdefghijklmnop"],
        "removed": [],
        "blockedOthers": false
      }
    ],
    "elevated": true,
    "message": "已允许 1 个扩展，重启浏览器或到策略页重新加载后生效（经管理员授权写入）"
  }
}
```

扩展 ID 必须是 32 位 `a-p` 字符，否则返回 `1014`；写入失败（拒绝 UAC 或权限不足）返回 `1015`。

#### GET /app-api/tool/browser-ext-trust/status

| 参数 | 位置 | 必填 | 说明 |
| --- | --- | --- | --- |
| browser | query | 否 | `CHROME` / `EDGE`，默认 `CHROME`；`BOTH` 按 Chrome 处理 |
| scope | query | 否 | `MACHINE` / `USER`，默认 `MACHINE` |

```json
{
  "code": 0,
  "msg": "成功",
  "data": {
    "browser": "Chrome",
    "hive": "HKEY_LOCAL_MACHINE",
    "keyPath": "HKEY_LOCAL_MACHINE\\SOFTWARE\\Policies\\Google\\Chrome\\ExtensionInstallAllowlist",
    "allowlist": ["abcdefghijklmnopabcdefghijklmnop"],
    "blocklist": []
  }
}
```

白名单与阻止清单均按注册表值名 `1..N` 的数字顺序返回；`blocklist` 含 `*` 表示已阻止白名单以外的扩展。

---

### GET /app-api/tool/download/{token}

成功时直接返回二进制流，响应头：

```
Content-Type: application/pdf
Content-Disposition: attachment; filename*=UTF-8''a.pdf
```

令牌不存在或已过期时返回统一错误结构：

```json
{ "code": 1007, "msg": "文件不存在或已过期，请重新转换", "data": null }
```

---

## 错误码

下表所有错误均以 **HTTP 200** 返回（`GlobalExceptionHandler` 统一转换），前端只需判断 `code`：

| code | 含义 |
| --- | --- |
| 0 | 成功 |
| 400 | 请求参数不正确 |
| 401 | 未登录或登录已过期（预留） |
| 403 | 没有该操作权限（预留） |
| 404 | 请求的资源不存在 |
| 405 | 请求方法不支持 |
| 500 | 系统异常，请稍后重试 |
| 1001 | 上传文件不能为空 |
| 1002 | 不支持的图片格式，仅支持 JPG/PNG/BMP/GIF |
| 1003 | 单个文件大小超出限制 |
| 1004 | 文件数量超出限制 |
| 1005 | 今日转换次数已用完，请明天再来 |
| 1006 | 转换失败，请更换图片后重试 |
| 1007 | 文件不存在或已过期，请重新转换 |
| 1008 | 目标地址不允许探测（云元数据 / 受限内网） |
| 1009 | 探测失败，请检查目标地址或网络 |
| 1010 | PDF 已加密，暂不支持处理 |
| 1011 | 页码范围不正确 |
| 1012 | 图片解析失败，请更换图片后重试 |
| 1013 | 该功能仅支持在 Windows 本机使用 |
| 1014 | 扩展 ID 不合法，应为 32 位 a-p 字符 |
| 1015 | 写入注册表策略失败，请检查管理员授权 |

业务错误统一以 HTTP 200 + 业务错误码返回，便于前端统一拦截并映射 `ElMessage` 文案；
新增工具按百位分段（如图片类 1xxx、文件类 2xxx）。
