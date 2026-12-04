<script setup lang="ts">
import { computed } from 'vue'

import type { QuotaInfo } from '@/api/types'

const props = defineProps<{
  quota: QuotaInfo | null
  serverOnline: boolean
}>()

const percent = computed(() => {
  if (!props.quota || props.quota.dailyLimit <= 0) {
    return 0
  }
  return Math.round((props.quota.remain / props.quota.dailyLimit) * 100)
})
</script>

<template>
  <div class="quota-badge">
    <el-tooltip :content="serverOnline ? '服务端已连接' : '服务端不可用，桌面端将优先本地处理'" placement="bottom">
      <span class="quota-badge__dot" :class="serverOnline ? 'is-online' : 'is-offline'"></span>
    </el-tooltip>
    <template v-if="quota">
      <span class="quota-badge__text">
        今日剩余 <b>{{ quota.remain }}</b> / {{ quota.dailyLimit }} 次
      </span>
      <el-progress
        class="quota-badge__progress"
        :percentage="percent"
        :show-text="false"
        :stroke-width="5"
        :status="quota.remain > 0 ? 'success' : 'exception'"
      />
    </template>
    <span v-else class="quota-badge__text">配额未知</span>
  </div>
</template>

<style scoped lang="scss">
@use '@/styles/var' as *;

.quota-badge {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 180px;

  &__dot {
    width: 8px;
    height: 8px;
    border-radius: 50%;
    background: #c0c4cc;

    &.is-online {
      background: #52c41a;
      box-shadow: 0 0 0 3px rgba(82, 196, 26, 0.16);
    }

    &.is-offline {
      background: #f56c6c;
      box-shadow: 0 0 0 3px rgba(245, 108, 108, 0.16);
    }
  }

  &__text {
    font-size: 12.5px;
    color: $text-secondary;
    white-space: nowrap;

    b {
      color: $text-primary;
      font-weight: 600;
    }
  }

  &__progress {
    width: 60px;
  }
}

@media (max-width: 720px) {
  .quota-badge {
    min-width: auto;

    &__progress {
      display: none;
    }
  }
}
</style>
