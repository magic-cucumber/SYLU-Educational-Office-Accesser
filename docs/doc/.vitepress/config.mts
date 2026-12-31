import { defineConfig } from 'vitepress'
import { tabsMarkdownPlugin } from 'vitepress-plugin-tabs'

export default defineConfig({
  lang: 'zh-CN',
  title: "EOA - Website",
  description: "沈阳理工大学神秘小软件",
  head: [
    ['link', { rel: 'icon', type: 'image/png', href: '/icon.png' }]
  ],
  markdown: {
    config(md) {
      md.use(tabsMarkdownPlugin)
      const renderImage = md.renderer.rules.image!
      md.renderer.rules.image = (...args) => `<DocImage>${renderImage(...args)}</DocImage>`
    }
  },
  themeConfig: {
    logo: '/icon.png',
    search: {
      provider: 'local',
      options: {
        translations: {
          button: { buttonText: '搜索文档', buttonAriaLabel: '搜索文档' },
          modal: {
            noResultsText: '无法找到相关结果',
            resetButtonTitle: '清除查询条件',
            footer: { selectText: '选择', navigateText: '切换', closeText: '关闭' }
          }
        },
        miniSearch: {
          options: {
            tokenize: (text) => {
              if (typeof text !== 'string') return []
              const segmenter = typeof Intl !== 'undefined' && Intl.Segmenter ? new Intl.Segmenter('zh-CN', { granularity: 'word' }) : null
              if (!segmenter) return text.toLowerCase().split(/\s+/).filter(Boolean)
              const tokens: string[] = []
              for (const seg of segmenter.segment(text)) {
                const token = seg.segment.trim()
                if (token) tokens.push(token)
              }
              return tokens
            }
          },
          searchOptions: {
            combineWith: 'AND',
            fuzzy: 0.2,
            prefix: true
          }
        }
      }
    },
    nav: [
      { text: '首页', link: '/' },
      { text: '文档', link: '/welcome' },
      { text: '用户协议和隐私政策', link: '/privacy' },
      { text: '友情链接', link: '/links' }
    ],

    sidebar: [
      {
        text: '快速上手',
        items: [
          { text: '欢迎', link: '/welcome' },
          { text: '安装', link: '/install' },
          { text: '登录', link: '/login' },
          { text: '首页概要', link: '/summary' }
        ]
      },
      {
        text: '课表与学业',
        items: [
          { text: '课表页面', link: '/course-timetable' },
          { text: '课表总览', link: '/course-overview' },
          { text: '考试', link: '/exam' },
          { text: 'GPA', link: '/gpa' }
        ]
      },
      {
        text: '校园服务',
        items: [
          { text: '第二课堂(自4.4.3起)', link: '/second-class' },
          { text: '体育测试(自4.6.1起)', link: '/gym' },
          { text: '教务通知', link: '/academic-notice' }
        ]
      },
      {
        text: '实用工具',
        items: [
          { text: '小组件', link: '/widget' },
          { text: '图片标记', link: '/image-markup' }
        ]
      },
      {
        text: '设置与帮助',
        items: [
          { text: '设置', link: '/settings' },
          { text: '故障排查', link: '/bug-report' },
          { text: '更新日志', link: '/update' }
        ]
      }
    ],

    socialLinks: [
      { icon: 'github', link: 'https://gitee.com/kagg886/SYLU-Educational-Office-Accesser' }
    ]
  }
})
