<script setup lang="ts">
import { withBase } from 'vitepress'
import { computed } from 'vue'

const props = defineProps<{
  title: string
  desc?: string
  badge?: string
  link?: string
}>()

const isExternal = computed(() =>
  Boolean(props.link && /^(https?:|mailto:|tel:)/.test(props.link))
)

const resolvedHref = computed(() => {
  if (!props.link) return undefined
  if (isExternal.value || props.link.startsWith('#')) return props.link
  return props.link.startsWith('/') ? withBase(props.link) : props.link
})
</script>

<template>
  <component
    :is="resolvedHref ? 'a' : 'div'"
    class="doc-card"
    :class="{ 'doc-card--link no-icon': Boolean(resolvedHref) }"
    :href="resolvedHref"
    :target="isExternal ? '_blank' : undefined"
    :rel="isExternal ? 'noopener noreferrer' : undefined"
  >
    <div class="doc-card__header">
      <span class="doc-card__title">{{ title }}</span>
      <span v-if="badge" class="doc-card__badge">{{ badge }}</span>
      <span v-if="resolvedHref" class="doc-card__arrow" aria-hidden="true">
        {{ isExternal ? '↗' : '→' }}
      </span>
    </div>
    <p v-if="desc" class="doc-card__desc">{{ desc }}</p>
    <div v-if="$slots.default" class="doc-card__body">
      <slot />
    </div>
  </component>
</template>
