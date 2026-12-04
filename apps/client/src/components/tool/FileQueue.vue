<script setup lang="ts">
import { ArrowDown, ArrowUp, Delete, Document, Picture } from '@element-plus/icons-vue'

import type { QueueItem } from '@/composables/useFileQueue'
import { formatBytes } from '@/utils/format'

withDefaults(
  defineProps<{
    items: QueueItem[]
    /** 是否允许调整顺序 */
    sortable?: boolean
    /** 数量单位，如「张」「个」 */
    unit?: string
    emptyText?: string
  }>(),
  {
    sortable: true,
    unit: '个',
    emptyText: '还没有选择文件'
  }
)

const emit = defineEmits<{
  (event: 'remove', index: number): void
  (event: 'move', index: number, offset: number): void
  (event: 'clear'): void
}>()

function isPdf(name: string): boolean {
  return name.toLowerCase().endsWith('.pdf')
}
</script>

<template>
  <div v-if="items.length" class="queue">
    <div class="queue__header">
      <span>已选 {{ items.length }} {{ unit }}</span>
      <el-button link type="danger" @click="emit('clear')">清空</el-button>
    </div>
    <ul class="queue__list">
      <li v-for="(item, index) in items" :key="item.key" class="queue__item">
        <span class="queue__index">{{ index + 1 }}</span>
        <img v-if="item.preview" class="queue__thumb" :src="item.preview" alt="" />
        <span v-else class="queue__thumb queue__thumb--icon">
          <el-icon :size="18">
            <Document v-if="isPdf(item.name)" />
            <Picture v-else />
          </el-icon>
        </span>
        <div class="queue__meta">
          <span class="queue__name" :title="item.name">{{ item.name }}</span>
          <span class="queue__size">{{ formatBytes(item.size) }}</span>
        </div>
        <div class="queue__actions">
          <template v-if="sortable">
            <el-button link :icon="ArrowUp" :disabled="index === 0" @click="emit('move', index, -1)" />
            <el-button link :icon="ArrowDown" :disabled="index === items.length - 1" @click="emit('move', index, 1)" />
          </template>
          <el-button link type="danger" :icon="Delete" @click="emit('remove', index)" />
        </div>
      </li>
    </ul>
  </div>
  <el-empty v-else :description="emptyText" :image-size="80" />
</template>

<style scoped lang="scss">
@use '@/styles/var' as *;

.queue {
  margin-top: 18px;

  &__header {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin-bottom: 10px;
    font-size: 12.5px;
    color: $text-secondary;
  }

  &__list {
    display: flex;
    flex-direction: column;
    gap: 8px;
    max-height: 420px;
    margin: 0;
    padding: 0;
    list-style: none;
    overflow-y: auto;
  }

  &__item {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 8px 10px;
    border: 1px solid $border-color;
    border-radius: $radius-md;
    background: #fbfcff;
  }

  &__index {
    width: 20px;
    font-size: 12px;
    color: $text-secondary;
    text-align: center;
  }

  &__thumb {
    width: 46px;
    height: 46px;
    flex: 0 0 46px;
    border-radius: 8px;
    object-fit: cover;
    background: #eef1f8;

    &--icon {
      display: flex;
      align-items: center;
      justify-content: center;
      color: $text-secondary;
    }
  }

  &__meta {
    display: flex;
    flex: 1;
    flex-direction: column;
    min-width: 0;
  }

  &__name {
    font-size: 13px;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  &__size {
    font-size: 11.5px;
    color: $text-secondary;
  }

  &__actions {
    display: flex;
    gap: 2px;
  }
}
</style>
