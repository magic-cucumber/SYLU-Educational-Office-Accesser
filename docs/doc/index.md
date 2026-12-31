---
layout: home

hero:
  name: 沈理学生的教务助手
  tagline: 开源透明，简洁直达
  image:
    src: /hero.png
    alt: EOA Website
  actions:
    - theme: brand
      text: 立即下载
      link: /install.html
    - theme: alt
      text: 查看文档
      link: /welcome

features:
  - title: 无广告，隐私由我们自己掌控
    details: 全程零广告打扰，也不会把教务账号和成绩交给第三方托管。敏感数据本地加密保存，用起来更踏实。
  - title: 本地缓存，没网也能随时查
    details: 同步过的课表、考试与成绩均缓存在手机本地。平时翻看不用反复加载，信号差或断网也能正常查看。
  - title: 打开首页，今日安排一眼掌握
    details: 首页用智能排序轮播与卡片网格，集中展示上课状态、今明课表、实验课与 30 天考试倒计时。轻点卡片即可展开详情，重要安排不错过。
  - title: 课表随心整理，支持日历与小组件
    details: 支持添加临时课、AI 整理课表与核对冲突课程。还能一键导出到手机日历或添加桌面小组件，抬眼就看今日课表。
  - title: 考试、成绩与绩点集中速查
    details: 支持按课程、老师或学期即时筛选成绩。分数、学分、绩点与补考/重修历程一目了然，省去在网页间翻找的麻烦。
  - title: 第二课堂与体测，校外也能查
    details: 无需连接校园网，在校外也能随时查看第二课堂各模块学分进度。同时支持一键查询体育测试成绩与补测记录。
---

<script setup>
import { withBase } from 'vitepress'
import { onMounted } from 'vue'

onMounted(() => {
  const { userAgent, maxTouchPoints } = navigator
  const isIPadDesktopMode = /Macintosh/i.test(userAgent) && maxTouchPoints > 1
  const downloadLink = document.querySelector(`.VPHomeHero a[href="${withBase('/install.html')}"]`)

  if (!downloadLink) return

  if (/iPhone|iPad|iPod/i.test(userAgent) || isIPadDesktopMode) {
    downloadLink.href = 'https://testflight.apple.com/join/PpvGHsA6'
  } else if (/Android/i.test(userAgent)) {
    downloadLink.href = 'https://gitee.com/kagg886/sylu-educational-office-accesser/releases'
  }
})
</script>
