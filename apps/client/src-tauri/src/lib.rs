mod net;
mod pdf;

use serde::Deserialize;

/// 前端传入的本地转换参数。
#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
struct LocalPdfOptions {
    page_size: String,
    orientation: String,
    margin_mm: f32,
    fit: String,
    jpeg_quality: Option<u8>,
}

impl From<LocalPdfOptions> for pdf::PdfOptions {
    fn from(value: LocalPdfOptions) -> Self {
        pdf::PdfOptions {
            page_size: value.page_size,
            orientation: value.orientation,
            margin_mm: value.margin_mm,
            fit: value.fit,
            jpeg_quality: value.jpeg_quality.unwrap_or(88),
        }
    }
}

/// 本地将多张图片合成为 PDF 并写入指定路径，返回页数。
#[tauri::command]
fn convert_images_to_pdf(
    input_paths: Vec<String>,
    output_path: String,
    options: Option<LocalPdfOptions>,
) -> Result<u32, String> {
    let pdf_options: pdf::PdfOptions = options.map(Into::into).unwrap_or_default();
    let converted = pdf::build(&input_paths, &pdf_options)?;

    let target = std::path::Path::new(&output_path);
    if let Some(parent) = target.parent() {
        if !parent.as_os_str().is_empty() {
            std::fs::create_dir_all(parent).map_err(|error| format!("创建输出目录失败: {}", error))?;
        }
    }
    std::fs::write(target, &converted.bytes).map_err(|error| format!("写入 PDF 失败: {}", error))?;
    Ok(converted.page_count as u32)
}

/// 本地探测 TCP 端口连通性，供桌面端网络工具优先使用。
#[tauri::command]
fn probe_port(
    host: String,
    ports: Vec<u16>,
    timeout_ms: Option<u64>,
) -> Result<net::PortCheckResponse, String> {
    net::probe_port(&host, &ports, timeout_ms.unwrap_or(3000))
}

/// 本地解析 A / AAAA 记录，其他类型返回错误由前端回落服务端。
#[tauri::command]
fn dns_lookup(host: String, record_type: String) -> Result<net::DnsLookupResponse, String> {
    net::dns_lookup(&host, &record_type)
}

/// 启动桌面应用。
#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .plugin(tauri_plugin_dialog::init())
        .plugin(tauri_plugin_fs::init())
        .invoke_handler(tauri::generate_handler![
            convert_images_to_pdf,
            probe_port,
            dns_lookup
        ])
        .run(tauri::generate_context!())
        .expect("启动 Tauri 应用失败");
}
