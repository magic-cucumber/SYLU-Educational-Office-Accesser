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
    details: 全程零广告打扰，也不会把我们的教务账号和成绩交给第三方托管。敏感数据在本地加密保存，用起来更踏实。
  - title: 本地缓存，没网也能随时查
    details: 同步过的课表、考试和成绩都会留在我们的手机里。平时上下课翻看不用反复转圈联网，信号差或断网时也能正常查看。
  - title: 打开首页，今日安排一眼掌握
    details: 首页直接展示当前教学周、今日课程、学期进度与本周实验课提示，还会自动提醒即将到来的考试倒计时，重要安排不再错过。
  - title: 课表随心整理，支持日历与小组件
    details: 我们可以自由添加临时课、借助 AI 整理课表、处理冲突课程，还能一键导出到手机日历或添加到桌面小组件，抬眼就能看今天上什么课。
  - title: 考试、成绩与绩点集中速查
    details: 按课程、老师或学期快速筛选，分数、学分、绩点以及补考、重修的历史变化一目了然，省去在网页间反复翻找的麻烦。
  - title: 第二课堂与体测，校外也能查
    details: 不必专门跑回校园网，我们在校外也能随时查看第二课堂各模块的得分进度，还能一键查询体育测试成绩与历次补测记录。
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
