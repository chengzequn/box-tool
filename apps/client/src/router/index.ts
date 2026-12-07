import { createRouter, createWebHashHistory } from 'vue-router'

import DefaultLayout from '@/layouts/DefaultLayout.vue'

// 使用 hash 路由，避免 Tauri 桌面端与静态托管时的服务端 rewrite 依赖
const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    {
      path: '/',
      component: DefaultLayout,
      children: [
        {
          path: '',
          name: 'home',
          component: () => import('@/views/HomeView.vue'),
          meta: { title: '工具工作台' }
        },
        {
          path: 'tools/image-to-pdf',
          name: 'image-to-pdf',
          component: () => import('@/views/ToolsImageToPdf.vue'),
          meta: { title: '图片转 PDF' }
        },
        {
          path: 'tools/image-compress',
          name: 'image-compress',
          component: () => import('@/views/ToolsImageCompress.vue'),
          meta: { title: '图片压缩' }
        },
        {
          path: 'tools/image-resize',
          name: 'image-resize',
          component: () => import('@/views/ToolsImageResize.vue'),
          meta: { title: '图片尺寸调整' }
        },
        {
          path: 'tools/image-watermark',
          name: 'image-watermark',
          component: () => import('@/views/ToolsImageWatermark.vue'),
          meta: { title: '图片加水印' }
        },
        {
          path: 'tools/image-badge',
          name: 'image-badge',
          component: () => import('@/views/ToolsImageBadge.vue'),
          meta: { title: '照片制作徽章' }
        },
        {
          path: 'tools/image-bead-pattern',
          name: 'image-bead-pattern',
          component: () => import('@/views/ToolsImageBeadPattern.vue'),
          meta: { title: '照片制作拼豆图纸' }
        },
        {
          path: 'tools/pdf-merge',
          name: 'pdf-merge',
          component: () => import('@/views/ToolsPdfMerge.vue'),
          meta: { title: 'PDF 合并' }
        },
        {
          path: 'tools/pdf-split',
          name: 'pdf-split',
          component: () => import('@/views/ToolsPdfSplit.vue'),
          meta: { title: 'PDF 拆分' }
        },
        {
          path: 'tools/pdf-to-image',
          name: 'pdf-to-image',
          component: () => import('@/views/ToolsPdfToImage.vue'),
          meta: { title: 'PDF 转图片' }
        },
        {
          path: 'tools/port-check',
          name: 'port-check',
          component: () => import('@/views/ToolsPortCheck.vue'),
          meta: { title: '端口检测' }
        },
        {
          path: 'tools/dns-lookup',
          name: 'dns-lookup',
          component: () => import('@/views/ToolsDnsLookup.vue'),
          meta: { title: 'DNS 查询' }
        },
        {
          path: 'tools/http-probe',
          name: 'http-probe',
          component: () => import('@/views/ToolsHttpProbe.vue'),
          meta: { title: 'HTTP 探测' }
        },
        {
          path: 'tools/browser-ext-trust',
          name: 'browser-ext-trust',
          component: () => import('@/views/ToolsBrowserExtTrust.vue'),
          meta: { title: '浏览器插件信任' }
        },
        {
          path: 'about',
          name: 'about',
          component: () => import('@/views/AboutView.vue'),
          meta: { title: '关于' }
        }
      ]
    },
    { path: '/:pathMatch(.*)*', redirect: '/' }
  ]
})

router.afterEach((to) => {
  const title = (to.meta?.title as string | undefined) ?? '工具百宝箱'
  document.title = `${title} · 工具百宝箱`
})

export default router
