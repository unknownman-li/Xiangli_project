<script setup lang="ts">
withDefaults(
  defineProps<{
    text?: string
    hint?: string
    variant?: 'empty' | 'error'
    retryText?: string
  }>(),
  {
    text: '这里还什么都没有',
    hint: '',
    variant: 'empty',
    retryText: '重新加载',
  }
)

defineEmits<{ (e: 'retry'): void }>()
</script>

<template>
  <div class="empty" :class="`empty--${variant}`">
    <div class="mark">
      <span></span><span></span><span></span>
    </div>
    <p class="text">{{ text }}</p>
    <p v-if="hint" class="hint">{{ hint }}</p>
    <button v-if="variant === 'error'" class="retry" type="button" @click="$emit('retry')">
      {{ retryText }}
    </button>
    <slot />
  </div>
</template>

<style scoped>
.empty {
  padding: 48px 24px;
  text-align: center;
}

.mark {
  display: flex;
  justify-content: center;
  gap: 6px;
  margin-bottom: 14px;
}

.mark span {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #ded6cd;
}

.mark span:nth-child(2) {
  background: var(--xl-primary);
}

.empty--error .mark span {
  background: #e6cfc6;
}

.empty--error .mark span:nth-child(2) {
  background: #c4461f;
}

.text {
  margin: 0;
  font-size: 14px;
  color: var(--xl-ink-2);
}

.hint {
  margin: 6px 0 0;
  font-size: 12px;
  color: var(--xl-ink-3);
  line-height: 1.6;
}

.retry {
  margin-top: 16px;
  height: 34px;
  padding: 0 18px;
  border-radius: 999px;
  border: 1px solid rgba(228, 87, 46, 0.35);
  background: #fff;
  color: var(--xl-primary);
  font-size: 13px;
  font-family: inherit;
}
</style>
