<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import QuotaBadge from '@/components/QuotaBadge.vue'
import { platformLabel } from '@/platform/runtime'
import { useAppStore } from '@/stores/app'

const store = useAppStore()
const route = useRoute()
const router = useRouter()

const platform = platformLabel()

const navItems = [
  { label: '工具工作台', path: '/' },
  { label: '关于', path: '/about' }
]

const activeCategory = computed(() => (route.query.category as string | undefined) ?? 'all')

const ASIDE_COLLAPSED_KEY = 'boxtool.layout.asideCollapsed'
const collapsed = ref(false)

onMounted(() => {
  store.initialize()
  try {
    collapsed.value = localStorage.getItem(ASIDE_COLLAPSED_KEY) === '1'
  } catch {
    /* localStorage 不可用时忽略 */
  }
})

function toggleCollapsed() {
  collapsed.value = !collapsed.value
  try {
    localStorage.setItem(ASIDE_COLLAPSED_KEY, collapsed.value ? '1' : '0')
  } catch {
    /* localStorage 不可用时忽略 */
  }
}

function isActive(path: string) {
  return path === '/' ? route.path === '/' : route.path.startsWith(path)
}

function go(path: string) {
  router.push(path)
}

function selectCategory(code: string) {
  router.push({ path: '/', query: code === 'all' ? {} : { category: code } })
}
</script>

<template>
  <div class="layout" :class="{ 'is-collapsed': collapsed }">
    <header class="layout__header">
      <button
        class="layout__toggle"
        type="button"
        :title="collapsed ? '展开工具分类' : '收起工具分类'"
        :aria-label="collapsed ? '展开工具分类' : '收起工具分类'"
        :aria-expanded="!collapsed"
        @click="toggleCollapsed"
      >
        <svg viewBox="0 0 24 24" width="16" height="16" aria-hidden="true">
          <path
            fill="none"
            stroke="currentColor"
            stroke-width="2"
            stroke-linecap="round"
            stroke-linejoin="round"
            :d="collapsed ? 'M15 18l-6-6 6-6' : 'M9 18l6-6-6-6'"
          />
        </svg>
      </button>

      <div class="layout__brand" @click="go('/')">
        <div class="layout__logo">箱</div>
        <div class="layout__brand-text">
          <div class="layout__name">工具百宝箱</div>
          <div class="layout__env">{{ platform }}</div>
        </div>
      </div>

      <nav class="layout__nav">
        <span
          v-for="item in navItems"
          :key="item.path"
          class="layout__nav-item"
          :class="{ 'is-active': isActive(item.path) }"
          @click="go(item.path)"
        >
          {{ item.label }}
        </span>
      </nav>

      <div class="layout__right">
        <QuotaBadge :quota="store.quota" :server-online="store.serverOnline" />
      </div>
    </header>

    <div class="layout__body">
      <aside class="layout__aside">
        <div class="layout__aside-title">工具分类</div>
        <div
          class="layout__category"
          :class="{ 'is-active': activeCategory === 'all' }"
          @click="selectCategory('all')"
        >
          全部工具
        </div>
        <div
          v-for="category in store.categories"
          :key="category.code"
          class="layout__category"
          :class="{ 'is-active': activeCategory === category.code }"
          @click="selectCategory(category.code)"
        >
          {{ category.name }}
        </div>
      </aside>

      <main class="layout__main">
        <router-view />
      </main>
    </div>
  </div>
</template>

<style scoped lang="scss">
@use '@/styles/var' as *;

.layout {
  display: flex;
  flex-direction: column;
  min-height: 100%;
  background: $bg-page;

  &__header {
    position: sticky;
    top: 0;
    z-index: 10;
    display: flex;
    align-items: center;
    gap: 24px;
    padding: 12px 24px;
    background: rgba(255, 255, 255, 0.92);
    backdrop-filter: blur(12px);
    border-bottom: 1px solid $border-color;
  }

  &__brand {
    display: flex;
    align-items: center;
    gap: 10px;
    cursor: pointer;
  }

  &__toggle {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 30px;
    height: 30px;
    padding: 0;
    border: 1px solid $border-color;
    border-radius: 8px;
    background: #fff;
    color: $text-secondary;
    cursor: pointer;
    transition: color 0.15s ease, border-color 0.15s ease;

    &:hover {
      color: $primary;
      border-color: $primary;
    }
  }

  &__logo {
    display: flex;
    align-items: center;
    justify-content: center;
    width: 34px;
    height: 34px;
    border-radius: 10px;
    color: #fff;
    font-weight: 700;
    background: linear-gradient(135deg, $primary, #6f8bff);
  }

  &__name {
    font-size: 15px;
    font-weight: 600;
    line-height: 1.2;
  }

  &__env {
    font-size: 11px;
    color: $text-secondary;
  }

  &__nav {
    display: flex;
    gap: 18px;
  }

  &__nav-item {
    font-size: 13.5px;
    color: $text-secondary;
    cursor: pointer;
    padding: 4px 0;
    border-bottom: 2px solid transparent;

    &.is-active,
    &:hover {
      color: $primary;
      border-bottom-color: $primary;
    }
  }

  &__right {
    margin-left: auto;
  }

  &__body {
    display: flex;
    flex: 1;
    min-height: 0;
  }

  &__aside {
    width: 194px;
    flex: 0 0 194px;
    padding: 20px 14px;
    border-right: 1px solid $border-color;
    background: #fff;
    overflow: hidden;
    transition:
      width 0.22s ease,
      flex-basis 0.22s ease,
      padding 0.22s ease;
  }

  &.is-collapsed &__aside {
    width: 0;
    flex: 0 0 0;
    padding: 20px 0;
    border-right-width: 0;
  }

  &__aside-title {
    margin: 0 8px 10px;
    font-size: 11.5px;
    letter-spacing: 1px;
    color: $text-secondary;
    text-transform: uppercase;
  }

  &__category {
    padding: 9px 12px;
    margin-bottom: 4px;
    border-radius: $radius-md;
    font-size: 13.5px;
    color: $text-primary;
    cursor: pointer;

    &:hover {
      background: rgba(61, 107, 255, 0.06);
    }

    &.is-active {
      color: $primary;
      font-weight: 600;
      background: rgba(61, 107, 255, 0.1);
    }
  }

  &__main {
    flex: 1;
    min-width: 0;
    overflow-x: hidden;
  }
}

@media (max-width: 900px) {
  .layout {
    &__header {
      flex-wrap: wrap;
      gap: 10px;
      padding: 10px 14px;
    }

    &__nav {
      order: 3;
      width: 100%;
    }

    &__body {
      flex-direction: column;
    }

    &__aside {
      display: flex;
      gap: 8px;
      width: 100%;
      flex: none;
      overflow-x: auto;
      padding: 10px 14px;
      border-right: none;
      border-bottom: 1px solid $border-color;
    }

    &__aside-title {
      display: none;
    }

    &__category {
      margin-bottom: 0;
      white-space: nowrap;
    }
  }
}
</style>
