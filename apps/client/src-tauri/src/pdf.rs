//! 本地图片转 PDF：不依赖服务端与外部进程，直接按 PDF 1.4 规范拼装文档。
//!
//! 说明：图片统一解码为 RGB 后以 JPEG（DCTDecode）内嵌，保证 PDF 阅读器兼容性；
//! 该通道暂不处理 EXIF 方向，手机拍摄且带旋转标记的图片如需纠正请使用服务端通道。

use std::path::Path;

use image::codecs::jpeg::JpegEncoder;
use serde::Deserialize;

/// 1 毫米对应的 PDF 点数
const POINTS_PER_MM: f32 = 72.0 / 25.4;

/// 屏幕基准 DPI，用于 "按图片尺寸" 的页面换算
const POINTS_PER_PIXEL: f32 = 72.0 / 96.0;

const MIN_CONTENT_SIZE: f32 = 1.0;

/// 本地转换参数，字段与前端 camelCase 一一对应。
#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase", default)]
pub struct PdfOptions {
    pub page_size: String,
    pub orientation: String,
    pub margin_mm: f32,
    pub fit: String,
    pub jpeg_quality: u8,
}

impl Default for PdfOptions {
    fn default() -> Self {
        Self {
            page_size: "A4".to_string(),
            orientation: "AUTO".to_string(),
            margin_mm: 10.0,
            fit: "CONTAIN".to_string(),
            jpeg_quality: 88,
        }
    }
}

/// 转换结果。
pub struct ConvertedPdf {
    pub bytes: Vec<u8>,
    pub page_count: usize,
}

/// 单页绘制参数。
struct Page {
    page_width: f32,
    page_height: f32,
    clip_x: f32,
    clip_y: f32,
    clip_width: f32,
    clip_height: f32,
    draw_x: f32,
    draw_y: f32,
    draw_width: f32,
    draw_height: f32,
    cover: bool,
    image_width: u32,
    image_height: u32,
    jpeg: Vec<u8>,
}

/// 将多张图片合成为 PDF 字节流。
pub fn build(input_paths: &[String], options: &PdfOptions) -> Result<ConvertedPdf, String> {
    if input_paths.is_empty() {
        return Err("请至少选择一张图片".to_string());
    }
    let mut pages = Vec::with_capacity(input_paths.len());
    for path in input_paths {
        pages.push(load_page(Path::new(path), options)?);
    }
    let bytes = write_pdf(&pages);
    Ok(ConvertedPdf {
        bytes,
        page_count: pages.len(),
    })
}

/// 读取并计算单页的绘制参数。
fn load_page(path: &Path, options: &PdfOptions) -> Result<Page, String> {
    let image = image::open(path).map_err(|error| format!("无法解析图片 {}: {}", path.display(), error))?;
    let rgb = image.to_rgb8();
    let (width, height) = rgb.dimensions();
    if width == 0 || height == 0 {
        return Err(format!("图片尺寸异常: {}", path.display()));
    }

    let mut jpeg = Vec::new();
    {
        let quality = options.jpeg_quality.clamp(40, 100);
        let mut encoder = JpegEncoder::new_with_quality(&mut jpeg, quality);
        encoder
            .encode_image(&rgb)
            .map_err(|error| format!("图片编码失败: {}", error))?;
    }

    let margin = options.margin_mm.max(0.0) * POINTS_PER_MM;
    let (page_width, page_height) = page_size_points(width, height, options, margin);
    let margin_x = margin.min(page_width / 4.0);
    let margin_y = margin.min(page_height / 4.0);
    let content_width = (page_width - margin_x * 2.0).max(MIN_CONTENT_SIZE);
    let content_height = (page_height - margin_y * 2.0).max(MIN_CONTENT_SIZE);

    let image_width_px = width as f32;
    let image_height_px = height as f32;
    let cover = options.fit.eq_ignore_ascii_case("COVER");
    let scale = if cover {
        (content_width / image_width_px).max(content_height / image_height_px)
    } else {
        (content_width / image_width_px).min(content_height / image_height_px)
    };
    let draw_width = image_width_px * scale;
    let draw_height = image_height_px * scale;
    let draw_x = margin_x + (content_width - draw_width) / 2.0;
    let draw_y = margin_y + (content_height - draw_height) / 2.0;

    Ok(Page {
        page_width,
        page_height,
        clip_x: margin_x,
        clip_y: margin_y,
        clip_width: content_width,
        clip_height: content_height,
        draw_x,
        draw_y,
        draw_width,
        draw_height,
        cover,
        image_width: width,
        image_height: height,
        jpeg,
    })
}

/// 计算页面尺寸（单位：点）。
fn page_size_points(px_width: u32, px_height: u32, options: &PdfOptions, margin: f32) -> (f32, f32) {
    let mut width;
    let mut height;
    match options.page_size.to_uppercase().as_str() {
        "A5" => {
            width = 148.0 * POINTS_PER_MM;
            height = 210.0 * POINTS_PER_MM;
        }
        "LETTER" => {
            width = 215.9 * POINTS_PER_MM;
            height = 279.4 * POINTS_PER_MM;
        }
        "AUTO" => {
            width = px_width as f32 * POINTS_PER_PIXEL + margin * 2.0;
            height = px_height as f32 * POINTS_PER_PIXEL + margin * 2.0;
            let max_edge = 297.0 * POINTS_PER_MM;
            let scale = (max_edge / width).min(max_edge / height).min(1.0);
            width *= scale;
            height *= scale;
        }
        _ => {
            width = 210.0 * POINTS_PER_MM;
            height = 297.0 * POINTS_PER_MM;
        }
    }

    let landscape = match options.orientation.to_uppercase().as_str() {
        "LANDSCAPE" => true,
        "PORTRAIT" => false,
        _ => px_width > px_height,
    };
    let need_swap = (landscape && width < height) || (!landscape && width > height);
    if need_swap {
        std::mem::swap(&mut width, &mut height);
    }
    (width, height)
}

/// 生成页面内容流。
fn page_content(page: &Page) -> String {
    let mut content = String::from("q\n");
    if page.cover {
        content.push_str(&format!(
            "{:.4} {:.4} {:.4} {:.4} re W n\n",
            page.clip_x, page.clip_y, page.clip_width, page.clip_height
        ));
    }
    content.push_str(&format!(
        "{:.4} 0 0 {:.4} {:.4} {:.4} cm\n/Im0 Do\nQ\n",
        page.draw_width, page.draw_height, page.draw_x, page.draw_y
    ));
    content
}

/// 按 PDF 1.4 规范输出文档字节。
fn write_pdf(pages: &[Page]) -> Vec<u8> {
    let mut objects: Vec<Vec<u8>> = Vec::with_capacity(2 + pages.len() * 3);

    objects.push(b"<< /Type /Catalog /Pages 2 0 R >>".to_vec());

    let kids = (0..pages.len())
        .map(|index| format!("{} 0 R", 3 + index * 3))
        .collect::<Vec<String>>()
        .join(" ");
    objects.push(format!("<< /Type /Pages /Count {} /Kids [{}] >>", pages.len(), kids).into_bytes());

    for (index, page) in pages.iter().enumerate() {
        let page_id = 3 + index * 3;
        objects.push(
            format!(
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 {:.4} {:.4}] /Resources << /XObject << /Im0 {} 0 R >> >> /Contents {} 0 R >>",
                page.page_width,
                page.page_height,
                page_id + 2,
                page_id + 1
            )
            .into_bytes(),
        );

        let content = page_content(page);
        let mut content_object = format!("<< /Length {} >>\nstream\n", content.len()).into_bytes();
        content_object.extend_from_slice(content.as_bytes());
        content_object.extend_from_slice(b"\nendstream");
        objects.push(content_object);

        let mut image_object = format!(
            "<< /Type /XObject /Subtype /Image /Width {} /Height {} /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length {} >>\nstream\n",
            page.image_width,
            page.image_height,
            page.jpeg.len()
        )
        .into_bytes();
        image_object.extend_from_slice(&page.jpeg);
        image_object.extend_from_slice(b"\nendstream");
        objects.push(image_object);
    }

    let mut output: Vec<u8> = Vec::new();
    output.extend_from_slice(b"%PDF-1.4\n%\xE2\xE3\xCF\xD3\n");

    let mut offsets: Vec<usize> = Vec::with_capacity(objects.len());
    for (index, object) in objects.iter().enumerate() {
        offsets.push(output.len());
        output.extend_from_slice(format!("{} 0 obj\n", index + 1).as_bytes());
        output.extend_from_slice(object);
        output.extend_from_slice(b"\nendobj\n");
    }

    let xref_offset = output.len();
    output.extend_from_slice(format!("xref\n0 {}\n", objects.len() + 1).as_bytes());
    output.extend_from_slice(b"0000000000 65535 f \n");
    for offset in &offsets {
        output.extend_from_slice(format!("{:010} 00000 n \n", offset).as_bytes());
    }
    output.extend_from_slice(
        format!(
            "trailer\n<< /Size {} /Root 1 0 R >>\nstartxref\n{}\n%%EOF\n",
            objects.len() + 1,
            xref_offset
        )
        .as_bytes(),
    );
    output
}
