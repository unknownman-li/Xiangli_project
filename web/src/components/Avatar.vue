<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { imgUrl } from '@/utils/format'

const props = withDefaults(
  defineProps<{ src?: string | null; name?: string | null; size?: number; variant?: 'soft' | 'plain' }>(),
  { size: 36, variant: 'soft' }
)

const broken = ref(false)
watch(
  () => props.src,
  () => (broken.value = false)
)

const url = computed(() => imgUrl(props.src))
const initial = computed(() => (props.name || '巷').slice(0, 1))
</script>

<template>
  <span
    class="av"
    :class="`av--${variant}`"
    :style="{ width: `${size}px`, height: `${size}px`, fontSize: `${Math.round(size * 0.4)}px` }"
  >
    <img v-if="url && !broken" :src="url" alt="" loading="lazy" @error="broken = true" />
    <span v-else>{{ initial }}</span>
  </span>
</template>

<style scoped>
.av {
  border-radius: 50%;
  overflow: hidden;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: 0 0 auto;
  font-family: 'Songti SC', 'Noto Serif SC', serif;
  line-height: 1;
}

.av--soft {
  background: var(--xl-primary-soft);
  color: var(--xl-primary);
}

.av--plain {
  background: #fff;
  border: 1px solid var(--xl-line);
  color: var(--xl-primary);
  box-sizing: border-box;
}

.av img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
</style>
