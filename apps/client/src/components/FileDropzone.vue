<script setup lang="ts">
import { ref } from 'vue'
import { UploadFilled } from '@element-plus/icons-vue'

const props = withDefaults(
  defineProps<{
    hint?: string
    accept?: string
    disabled?: boolean
    /** 主标题文案，默认按图片场景描述 */
    title?: string
  }>(),
  {
    hint: '支持 JPG / PNG / BMP / GIF',
    accept: 'image/jpeg,image/png,image/bmp,image/gif',
    disabled: false,
    title: '拖拽图片到这里，或点击选择文件'
  }
)

const emit = defineEmits<{ (event: 'select', files: File[]): void }>()

const inputRef = ref<HTMLInputElement | null>(null)
const dragging = ref(false)

function openPicker() {
  if (props.disabled) {
    return
  }
  inputRef.value?.click()
}

function onChange(event: Event) {
  const target = event.target as HTMLInputElement
  emitFiles(target.files)
  target.value = ''
}

function onDrop(event: DragEvent) {
  dragging.value = false
  if (props.disabled) {
    return
  }
  emitFiles(event.dataTransfer?.files ?? null)
}

function emitFiles(fileList: FileList | null) {
  if (!fileList || fileList.length === 0) {
    return
  }
  emit('select', Array.from(fileList))
}
</script>

<template>
  <div
    class="dropzone"
    :class="{ 'is-dragging': dragging, 'is-disabled': disabled }"
    @click="openPicker"
    @dragover.prevent="dragging = true"
    @dragleave.prevent="dragging = false"
    @drop.prevent="onDrop"
  >
    <input ref="inputRef" class="dropzone__input" type="file" multiple :accept="accept" @change="onChange" />
    <el-icon class="dropzone__icon" :size="34"><UploadFilled /></el-icon>
    <p class="dropzone__title">{{ title }}</p>
    <p class="dropzone__hint">{{ hint }}</p>
  </div>
</template>

<style scoped lang="scss">
@use '@/styles/var' as *;

.dropzone {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 34px 18px;
  border: 1.5px dashed rgba(61, 107, 255, 0.32);
  border-radius: $radius-lg;
  background: rgba(61, 107, 255, 0.03);
  cursor: pointer;
  transition: border-color 0.18s ease, background 0.18s ease;

  &:hover,
  &.is-dragging {
    border-color: $primary;
    background: rgba(61, 107, 255, 0.08);
  }

  &.is-disabled {
    cursor: not-allowed;
    opacity: 0.6;
  }

  &__input {
    display: none;
  }

  &__icon {
    color: $primary;
  }

  &__title {
    margin: 0;
    font-size: 14px;
    font-weight: 500;
  }

  &__hint {
    margin: 0;
    font-size: 12px;
    color: $text-secondary;
  }
}
</style>
