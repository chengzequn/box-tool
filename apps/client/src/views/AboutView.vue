<script setup lang="ts">
import { computed } from 'vue'

import { isTauri, platformLabel } from '@/platform/runtime'

const rows = computed(() => [
  { label: '运行环境', value: platformLabel() },
  {
    label: '客户端',
    value: `Vue 3 + TypeScript + Vite + Element Plus${isTauri() ? ' + Tauri 2' : ''}`
  },
  { label: '服务端', value: 'Spring Boot 3（Java 17）+ Apache PDFBox' },
  { label: '接口前缀', value: '/app-api' },
  {
    label: '会员体系',
    value: '已预留 AuthService / QuotaService / FileStorageService 扩展点，后续接入芋道源码登录与会员'
  }
])

const roadmap = [
  '图片：压缩、尺寸调整、加水印',
  '文件：PDF 合并 / 拆分、PDF 转图片',
  '视频：格式转码、视频转 GIF',
  '网络维护：端口检测、DNS 查询、HTTP 探测'
]
</script>

<template>
  <div class="page">
    <header class="page__header">
      <h1 class="page__title">关于工具百宝箱</h1>
      <p class="page__desc">一个可插拔的多端工具集，当前以图片转 PDF 打通全链路。</p>
    </header>

    <section class="box-card">
      <h2 class="section-title">技术信息</h2>
      <dl class="info">
        <div v-for="row in rows" :key="row.label" class="info__row">
          <dt>{{ row.label }}</dt>
          <dd>{{ row.value }}</dd>
        </div>
      </dl>
    </section>

    <section class="box-card roadmap">
      <h2 class="section-title">后续规划</h2>
      <ul class="roadmap__list">
        <li v-for="item in roadmap" :key="item">{{ item }}</li>
      </ul>
    </section>
  </div>
</template>

<style scoped lang="scss">
@use '@/styles/var' as *;

.box-card + .box-card {
  margin-top: 16px;
}

.section-title {
  margin: 0 0 14px;
  font-size: 15px;
  font-weight: 600;
}

.info {
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;

  &__row {
    display: flex;
    gap: 16px;
    font-size: 13px;
    line-height: 1.7;

    dt {
      flex: 0 0 96px;
      color: $text-secondary;
    }

    dd {
      margin: 0;
      color: $text-primary;
    }
  }
}

.roadmap__list {
  margin: 0;
  padding-left: 18px;
  font-size: 13px;
  line-height: 2;
  color: $text-secondary;
}
</style>
