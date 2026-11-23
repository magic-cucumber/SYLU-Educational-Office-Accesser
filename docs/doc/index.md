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
  - title: 无广告，隐私更安心
    details: 没有广告，也不会把你的教务信息托管给第三方。所有数据都会加密处理，使用更安心。
  - title: 信息尽量留在自己的手机上
    details: 已经更新过的课表、考试和成绩会保存在手机上，日常查看不必反复联网，没网时也能继续查看。
  - title: 打开就能看今天的课
    details: 首页直接显示教学周、今日课程和学期进度，课程名称、时间和教室一眼就能找到。
  - title: 课表能按自己的习惯整理
    details: 可以添加临时课程、隐藏暂时不想看的内容、查看课程冲突，并把安排加入手机日历。
  - title: 考试、成绩、绩点集中查看
    details: 快速找到某门课或某位老师的记录，查看分数、学分、绩点，以及补考和重修的变化。
  - title: 第二课堂，校外也能查
    details: 随时查看各类活动的已获分数和完成进度，不必专门回到校园网。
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
