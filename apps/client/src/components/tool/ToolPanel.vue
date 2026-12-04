<script setup lang="ts">
import { computed, useSlots } from 'vue'

withDefaults(
  defineProps<{
    title: string
    description: string
    /** 端侧标签文案，留空不显示 */
    tagText?: string
    tagType?: 'success' | 'info' | 'warning'
    /** 右侧设置栏宽度（px） */
    settingsWidth?: number
  }>(),
  {
    tagText: '',
    tagType: 'info',
    settingsWidth: 340
  }
)

const slots = useSlots()
const hasSettings = computed(() => !!slots.settings)
</script>

<template>
  <div class="page">
    <header class="page__header tool-header">
      <div>
        <h1 class="page__title">{{ title }}</h1>
        <p class="page__desc">{{ description }}</p>
      </div>
      <el-tag v-if="tagText" :type="tagType" effect="plain" round>{{ tagText }}</el-tag>
    </header>

    <div
      class="tool-body"
      :class="{ 'tool-body--split': hasSettings }"
      :style="{ '--tool-settings-width': `${settingsWidth}px` }"
    >
      <section class="box-card">
        <slot name="workspace" />
      </section>
      <section v-if="hasSettings" class="box-card">
        <slot name="settings" />
      </section>
    </div>
  </div>
</template>

<style scoped lang="scss">
@use '@/styles/var' as *;

.tool-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}

.tool-body {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 16px;
  align-items: start;

  &--split {
    grid-template-columns: minmax(0, 1fr) var(--tool-settings-width);
  }
}

@media (max-width: 1080px) {
  .tool-body--split {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
