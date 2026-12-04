<script setup lang="ts">
import { computed } from 'vue'
import { ElMessage } from 'element-plus'
import { useRouter } from 'vue-router'

import type { ToolDefinition } from '@/api/types'

const props = defineProps<{ tool: ToolDefinition }>()

const router = useRouter()

const disabled = computed(() => props.tool.status !== 'ENABLED' || !props.tool.path)

function handleClick() {
  if (disabled.value) {
    ElMessage.info('该工具正在开发中，敬请期待')
    return
  }
  router.push(props.tool.path as string)
}
</script>

<template>
  <div class="tool-card" :class="{ 'is-disabled': disabled }" @click="handleClick">
    <div class="tool-card__icon">
      <el-icon :size="22">
        <component :is="tool.icon" />
      </el-icon>
    </div>
    <div class="tool-card__body">
      <div class="tool-card__title">
        <span>{{ tool.name }}</span>
        <el-tag v-if="disabled" size="small" type="info" effect="plain" round>即将上线</el-tag>
      </div>
      <p class="tool-card__desc">{{ tool.description }}</p>
    </div>
  </div>
</template>

<style scoped lang="scss">
@use '@/styles/var' as *;

.tool-card {
  display: flex;
  gap: 14px;
  padding: 18px;
  background: $bg-card;
  border: 1px solid $border-color;
  border-radius: $radius-lg;
  box-shadow: $shadow-card;
  cursor: pointer;
  transition: transform 0.18s ease, box-shadow 0.18s ease, border-color 0.18s ease;

  &:hover {
    transform: translateY(-2px);
    border-color: rgba(61, 107, 255, 0.35);
    box-shadow: 0 12px 28px rgba(61, 107, 255, 0.12);
  }

  &.is-disabled {
    cursor: not-allowed;
    opacity: 0.62;
    box-shadow: none;

    &:hover {
      transform: none;
      border-color: $border-color;
    }
  }

  &__icon {
    display: flex;
    align-items: center;
    justify-content: center;
    width: 42px;
    height: 42px;
    flex: 0 0 42px;
    border-radius: 12px;
    color: $primary;
    background: rgba(61, 107, 255, 0.1);
  }

  &__body {
    min-width: 0;
  }

  &__title {
    display: flex;
    align-items: center;
    gap: 8px;
    font-size: 15px;
    font-weight: 600;
    margin-bottom: 6px;
  }

  &__desc {
    margin: 0;
    font-size: 12.5px;
    line-height: 1.65;
    color: $text-secondary;
  }
}
</style>
