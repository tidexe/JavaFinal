<script setup>
import { useI18n } from 'vue-i18n'

defineProps({
  title: { type: String, default: '' },
})

const emit = defineEmits(['retry'])
const { t } = useI18n()
</script>

<template>
  <div class="load-error">
    <el-empty :description="title || t('errors.loadFailedTitle')" :image-size="80">
      <p class="load-error-hint">{{ t('errors.loadFailedHint') }}</p>
      <el-button type="primary" plain @click="emit('retry')">
        {{ t('common.actions.retry') }}
      </el-button>
    </el-empty>
  </div>
</template>

<style scoped>
.load-error-hint {
  margin: 0 0 12px;
  font-size: 12.5px;
  color: var(--app-muted);
}
</style>
