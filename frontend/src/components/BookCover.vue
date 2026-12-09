<script setup>
import { computed, ref, watch } from 'vue'

import { initials } from '@/utils/format'

const props = defineProps({
  src: { type: String, default: '' },
  title: { type: String, default: '' },
  size: { type: Number, default: 44 },
  radius: { type: Number, default: 6 },
})

const failed = ref(false)

watch(
  () => props.src,
  () => {
    failed.value = false
  }
)

const coverStyle = computed(() => ({
  width: `${props.size}px`,
  height: `${Math.round(props.size * 1.4)}px`,
  borderRadius: `${props.radius}px`,
}))

const letterStyle = computed(() => ({
  fontSize: `${Math.round(props.size / 2.6)}px`,
}))
</script>

<template>
  <el-image
    v-if="src && !failed"
    :src="src"
    fit="cover"
    class="book-cover"
    :style="coverStyle"
    @error="failed = true"
  />
  <div v-else class="book-cover placeholder" :style="coverStyle">
    <span :style="letterStyle">{{ initials(title) }}</span>
  </div>
</template>

<style scoped>
.book-cover {
  display: block;
  flex: none;
  object-fit: cover;
  background: #e9eeec;
}

.placeholder {
  display: grid;
  place-items: center;
  background: linear-gradient(135deg, #e8efe9 0%, #d5e1dc 100%);
  color: #35564c;
  font-weight: 650;
  letter-spacing: 0.5px;
  text-align: center;
  padding: 4px;
  overflow: hidden;
}
</style>
