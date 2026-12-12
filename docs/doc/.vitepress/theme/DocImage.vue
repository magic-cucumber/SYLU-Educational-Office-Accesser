<script setup lang="ts">
import { ref } from 'vue'

const expanded = ref(false)
</script>

<template>
  <button
    type="button"
    class="doc-image"
    :aria-expanded="expanded"
    @click="expanded = !expanded"
  >
    <slot />
  </button>
</template>
