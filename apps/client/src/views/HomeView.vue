<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'

import ToolCard from '@/components/ToolCard.vue'
import { useAppStore } from '@/stores/app'
import type { ToolDefinition } from '@/api/types'

const store = useAppStore()
const route = useRoute()

const activeCategory = computed(() => (route.query.category as string | undefined) ?? 'all')

const visibleTools = computed<ToolDefinition[]>(() => {
  if (activeCategory.value === 'all') {
    return store.tools
  }
  return store.tools.filter((tool) => tool.categoryCode === activeCategory.value)
})

const groups = computed(() => {
  const map = new Map<string, { code: string; name: string; tools: ToolDefinition[] }>()
  visibleTools.value.forEach((tool) => {
    const existing = map.get(tool.categoryCode)
    if (existing) {
      existing.tools.push(tool)
      return
    }
    map.set(tool.categoryCode, { code: tool.categoryCode, name: tool.categoryName, tools: [tool] })
  })
  return Array.from(map.values())
})

const enabledCount = computed(() => store.tools.filter((tool) => tool.status === 'ENABLED').length)
</script>

<template>
  <div class="page">
    <section class="hero">
      <div>
        <h1 class="hero__title">把常用小工具，收进一个箱子</h1>
        <p class="hero__desc">
          网络维护、文件转换、图片处理、视频处理，一条链路同时覆盖网页、桌面与手机。当前已上线
          {{ enabledCount }} 个工具，其余正在路上。
        </p>
      </div>
      <div class="hero__stats">
        <div class="hero__stat">
          <span class="hero__stat-value">{{ store.tools.length }}</span>
          <span class="hero__stat-label">规划工具</span>
        </div>
        <div class="hero__stat">
          <span class="hero__stat-value">{{ enabledCount }}</span>
          <span class="hero__stat-label">已上线</span>
        </div>
      </div>
    </section>

    <el-skeleton v-if="store.catalogLoading" :rows="4" animated />

    <template v-else-if="groups.length > 0">
      <section v-for="group in groups" :key="group.code" class="group">
        <div class="group__header">
          <h2 class="group__title">{{ group.name }}</h2>
          <span class="group__count">{{ group.tools.length }} 个工具</span>
        </div>
        <div class="group__grid">
          <ToolCard v-for="tool in group.tools" :key="tool.code" :tool="tool" />
        </div>
      </section>
    </template>

    <el-empty v-else description="暂时拿不到工具清单，请确认服务端已启动">
      <el-button type="primary" @click="store.initialize(true)">重新加载</el-button>
    </el-empty>
  </div>
</template>

<style scoped lang="scss">
@use '@/styles/var' as *;

.hero {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  padding: 26px 28px;
  margin-bottom: 22px;
  border-radius: $radius-lg;
  background: linear-gradient(135deg, rgba(61, 107, 255, 0.1), rgba(111, 139, 255, 0.04));
  border: 1px solid rgba(61, 107, 255, 0.14);

  &__title {
    margin: 0 0 8px;
    font-size: 22px;
    font-weight: 600;
  }

  &__desc {
    margin: 0;
    max-width: 620px;
    font-size: 13px;
    line-height: 1.75;
    color: $text-secondary;
  }

  &__stats {
    display: flex;
    gap: 18px;
  }

  &__stat {
    display: flex;
    flex-direction: column;
    align-items: center;
    min-width: 76px;
    padding: 10px 12px;
    border-radius: $radius-md;
    background: rgba(255, 255, 255, 0.85);
  }

  &__stat-value {
    font-size: 20px;
    font-weight: 700;
    color: $primary;
  }

  &__stat-label {
    font-size: 11.5px;
    color: $text-secondary;
  }
}

.group {
  margin-bottom: 26px;

  &__header {
    display: flex;
    align-items: baseline;
    gap: 10px;
    margin-bottom: 12px;
  }

  &__title {
    margin: 0;
    font-size: 15.5px;
    font-weight: 600;
  }

  &__count {
    font-size: 12px;
    color: $text-secondary;
  }

  &__grid {
    display: grid;
    grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
    gap: 14px;
  }
}

@media (max-width: 720px) {
  .hero {
    flex-direction: column;
    align-items: flex-start;
    padding: 20px;

    &__title {
      font-size: 19px;
    }

    &__stats {
      width: 100%;
    }

    &__stat {
      flex: 1;
    }
  }

  .group__grid {
    grid-template-columns: 1fr;
  }
}
</style>
