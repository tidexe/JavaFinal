<script setup>
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'

const router = useRouter()
const { t } = useI18n()
</script>

<template>
  <div class="page not-found-page">
    <el-result icon="warning" :title="t('notFound.title')" :sub-title="t('notFound.description')">
      <template #extra>
        <el-button type="primary" @click="router.push('/')">
          {{ t('notFound.backHome') }}
        </el-button>
      </template>
    </el-result>
  </div>
</template>
