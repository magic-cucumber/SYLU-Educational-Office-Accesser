<script setup lang="ts">
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    cols?: 2 | 3 | '2' | '3'
  }>(),
  {
    cols: 2
  }
)

const gridClass = computed(() =>
  Number(props.cols) === 3 ? 'doc-grid--cols-3' : 'doc-grid--cols-2'
)
</script>

<template>
  <div class="doc-grid" :class="gridClass">
    <slot />
  </div>
</template>
