// https://vitepress.dev/guide/custom-theme
import { h } from 'vue'
import type { Theme } from 'vitepress'
import DefaultTheme from 'vitepress/theme'
import { enhanceAppWithTabs } from 'vitepress-plugin-tabs/client'
import HomeSurveyBanner from './HomeSurveyBanner.vue'
import DocGrid from './DocGrid.vue'
import DocCard from './DocCard.vue'
import DocImage from './DocImage.vue'
import './style.css'

export default {
  extends: DefaultTheme,
  Layout: () => {
    return h(DefaultTheme.Layout, null, {
      'layout-top': () => h(HomeSurveyBanner)
    })
  },
  enhanceApp({ app }) {
    enhanceAppWithTabs(app)
    app.component('DocGrid', DocGrid)
    app.component('DocCard', DocCard)
    app.component('DocImage', DocImage)
  }
} satisfies Theme
