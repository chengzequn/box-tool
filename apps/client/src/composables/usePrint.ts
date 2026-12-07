/**
 * 本地图片打印：把 Canvas 导出的图片放进独立的打印层，只输出图片本身。
 *
 * 不依赖后端或第三方库，浏览器与 Tauri WebView 均可调用系统打印对话框。
 * 纸张尺寸与方向按调用参数动态写入 @page 规则。
 */

const STYLE_ID = 'app-print-styles'
const AREA_ID = 'app-print-area'
const MARGIN_MM = 12
/** 给标题与说明预留的高度 */
const HEADER_MM = 18

export type PaperSize = 'A3' | 'A4' | 'A5' | 'B4' | 'B5' | 'LETTER'

export type PrintOrientation = 'portrait' | 'landscape'

interface PaperDimension {
  label: string
  width: number
  height: number
}

/** 常用纸张规格，单位毫米（短边 × 长边）。 */
export const PAPER_SIZES: Record<PaperSize, PaperDimension> = {
  A3: { label: 'A3（297 × 420 mm）', width: 297, height: 420 },
  A4: { label: 'A4（210 × 297 mm）', width: 210, height: 297 },
  A5: { label: 'A5（148 × 210 mm）', width: 148, height: 210 },
  B4: { label: 'B4（250 × 353 mm）', width: 250, height: 353 },
  B5: { label: 'B5（176 × 250 mm）', width: 176, height: 250 },
  LETTER: { label: 'Letter（216 × 279 mm）', width: 216, height: 279 }
}

export const PAPER_OPTIONS = (Object.keys(PAPER_SIZES) as PaperSize[]).map((value) => ({
  value,
  label: PAPER_SIZES[value].label
}))

export interface PrintOptions {
  /** 打印页标题 */
  title: string
  /** 标题下方的说明 */
  subtitle?: string
  /** 期望打印宽度（毫米），留空则按比例适应页面 */
  widthMm?: number
  /** 纸张规格，默认 A4 */
  paper?: PaperSize
  /** 纸张方向，默认纵向 */
  orientation?: PrintOrientation
}

/** 纸张在当前方向下的可打印区域（毫米）。 */
export function printableArea(paper: PaperSize, orientation: PrintOrientation) {
  const size = PAPER_SIZES[paper] ?? PAPER_SIZES.A4
  return {
    width: (orientation === 'landscape' ? size.height : size.width) - MARGIN_MM * 2,
    height: (orientation === 'landscape' ? size.width : size.height) - MARGIN_MM * 2 - HEADER_MM
  }
}

function buildPrintCss(paper: PaperSize, orientation: PrintOrientation): string {
  const size = PAPER_SIZES[paper] ?? PAPER_SIZES.A4
  const pageHeight = orientation === 'landscape' ? size.width : size.height
  const maxHeight = Math.max(60, pageHeight - MARGIN_MM * 2 - HEADER_MM)
  return `
#${AREA_ID} { display: none; }
@media print {
  @page { size: ${paper} ${orientation}; margin: ${MARGIN_MM}mm; }
  body > *:not(#${AREA_ID}) { display: none !important; }
  #${AREA_ID} {
    display: block !important;
    position: absolute;
    left: 0;
    top: 0;
    width: 100%;
    color: #111827;
    text-align: center;
    font-family: 'PingFang SC', 'Microsoft YaHei', sans-serif;
  }
  #${AREA_ID} h1 { margin: 0 0 6pt; font-size: 16pt; }
  #${AREA_ID} p { margin: 0 0 8pt; font-size: 9pt; color: #4B5563; }
  #${AREA_ID} img {
    display: block;
    max-width: 100%;
    max-height: ${maxHeight}mm;
    margin: 0 auto;
    image-rendering: pixelated;
  }
}
`
}

function escapeHtml(value: string): string {
  return value.replace(/[&<>"']/g, (char) => {
    const map: Record<string, string> = {
      '&': '&amp;',
      '<': '&lt;',
      '>': '&gt;',
      '"': '&quot;',
      "'": '&#39;'
    }
    return map[char]
  })
}

function ensurePrintStyles(paper: PaperSize, orientation: PrintOrientation): void {
  let style = document.getElementById(STYLE_ID) as HTMLStyleElement | null
  if (!style) {
    style = document.createElement('style')
    style.id = STYLE_ID
    document.head.appendChild(style)
  }
  style.textContent = buildPrintCss(paper, orientation)
}

function ensurePrintArea(): HTMLElement {
  let area = document.getElementById(AREA_ID)
  if (!area) {
    area = document.createElement('div')
    area.id = AREA_ID
    document.body.appendChild(area)
  }
  return area
}

/**
 * 打印一张本地生成的图片。
 *
 * @param dataUrl PNG 的 data URL
 * @param options 打印标题、纸张与尺寸
 */
export function printImage(dataUrl: string, options: PrintOptions): void {
  const paper = options.paper ?? 'A4'
  const orientation = options.orientation ?? 'portrait'
  ensurePrintStyles(paper, orientation)

  const area = ensurePrintArea()
  const subtitle = options.subtitle
    ? `<p>${escapeHtml(options.subtitle)}</p>`
    : ''
  const widthStyle = options.widthMm ? ` style="width:${options.widthMm}mm"` : ''
  const title = escapeHtml(options.title)
  area.innerHTML = `<h1>${title}</h1>${subtitle}<img src="${dataUrl}"${widthStyle} alt="${title}" />`

  const cleanup = () => {
    window.removeEventListener('afterprint', cleanup)
    area.innerHTML = ''
  }
  window.addEventListener('afterprint', cleanup)

  const image = area.querySelector('img')
  if (image && !(image as HTMLImageElement).complete) {
    image.addEventListener('load', () => window.print(), { once: true })
    image.addEventListener('error', () => window.print(), { once: true })
  } else {
    window.print()
  }
}
