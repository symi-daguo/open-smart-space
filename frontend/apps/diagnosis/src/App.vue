<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<script setup lang="ts">
import { computed, ref } from 'vue'
import { QUESTIONS } from './data'
import { diagnose, type DiagnosisResult } from './scoring'
import RadarChart from './RadarChart.vue'

type Stage = 'cover' | 'quiz' | 'result'

const stage = ref<Stage>('cover')
const current = ref(0)
const answers = ref<number[]>(new Array(QUESTIONS.length).fill(-1))
const result = ref<DiagnosisResult | null>(null)

const q = computed(() => QUESTIONS[current.value])
const picked = computed(() => answers.value[current.value])
const progress = computed(() => Math.round((current.value / QUESTIONS.length) * 100))

function start() {
  stage.value = 'quiz'
  current.value = 0
  answers.value = new Array(QUESTIONS.length).fill(-1)
  result.value = null
}

function choose(index: number) {
  answers.value[current.value] = index
  // 留一点反馈时间再跳，避免误触后无法确认选中项
  window.setTimeout(() => {
    if (current.value < QUESTIONS.length - 1) current.value += 1
    else finish()
  }, 180)
}

function prev() {
  if (current.value > 0) current.value -= 1
}

function finish() {
  result.value = diagnose(answers.value)
  stage.value = 'result'
  window.scrollTo({ top: 0 })
}

function restart() {
  stage.value = 'cover'
  current.value = 0
  answers.value = new Array(QUESTIONS.length).fill(-1)
  result.value = null
  window.scrollTo({ top: 0 })
}

const formUrl = import.meta.env.VITE_FORM_URL || ''

function enroll() {
  if (formUrl) {
    window.location.href = formUrl
    return
  }
  window.alert('报名入口待接入报名表单，请联系门店顾问。')
}
</script>

<template>
  <main class="page">
    <!-- 封面 -->
    <section v-if="stage === 'cover'" class="card cover">
      <p class="eyebrow">智能空间平台</p>
      <h1>门店经营能力<br />六维诊断</h1>
      <p class="lede">
        10 道场景题，看清产品认知、方案设计、施工交付、客户经营、团队管理、数字运营六项能力的真实水位，并指出最该先补的那一项。
      </p>
      <ul class="bullets">
        <li><span>10</span> 道场景题，约 3 分钟</li>
        <li><span>6</span> 维雷达图，短板一眼可见</li>
        <li><span>1</span> 份改进建议，可直接落地</li>
      </ul>
      <button class="btn primary" type="button" @click="start">开始诊断</button>
      <p class="foot">结果只保存在本机浏览器，不上传个人信息。</p>
    </section>

    <!-- 答题 -->
    <section v-else-if="stage === 'quiz'" class="card quiz">
      <header class="quiz-head">
        <div
          class="progress"
          role="progressbar"
          :aria-valuenow="progress"
          aria-valuemin="0"
          aria-valuemax="100"
        >
          <i :style="{ width: progress + '%' }"></i>
        </div>
        <p class="counter">第 {{ current + 1 }} / {{ QUESTIONS.length }} 题</p>
      </header>

      <h2 class="q-title">{{ q.title }}</h2>

      <div class="options">
        <button
          v-for="(opt, i) in q.options"
          :key="i"
          type="button"
          class="option"
          :class="{ picked: picked === i }"
          @click="choose(i)"
        >
          <span class="tag">{{ String.fromCharCode(65 + i) }}</span>
          <span class="text">{{ opt.label }}</span>
        </button>
      </div>

      <footer class="quiz-foot">
        <button class="btn ghost" type="button" :disabled="current === 0" @click="prev">
          上一题
        </button>
        <span class="hint">选择后自动进入下一题</span>
      </footer>
    </section>

    <!-- 结果 -->
    <section v-else-if="stage === 'result' && result" class="card result">
      <p class="eyebrow">诊断结果</p>

      <div class="score-row">
        <div class="score">
          <strong>{{ result.total }}</strong>
          <span>综合分</span>
        </div>
        <div class="level">
          <b>{{ result.level.name }}</b>
          <p>{{ result.level.desc }}</p>
        </div>
      </div>

      <RadarChart
        :labels="result.scores.map((s) => s.name)"
        :values="result.scores.map((s) => s.value)"
      />

      <ul class="dims">
        <li v-for="s in result.scores" :key="s.key">
          <span class="dim-name">{{ s.name }}</span>
          <span class="dim-bar"><i :style="{ width: s.value + '%' }"></i></span>
          <span class="dim-val">{{ s.value }}</span>
        </li>
      </ul>

      <div class="block">
        <h3>最该先补的两项</h3>
        <p class="weak">最弱：{{ result.weakest.map((w) => w.name).join('、') }}</p>
        <ol class="advice">
          <li v-for="(a, i) in result.advices" :key="i">{{ a }}</li>
        </ol>
      </div>

      <div class="block">
        <h3>推荐导师</h3>
        <p class="mentor-name">
          {{ result.mentor.name }}<span>{{ result.mentor.focus }}</span>
        </p>
        <p class="mentor-intro">{{ result.mentor.intro }}</p>
      </div>

      <button class="btn primary" type="button" @click="enroll">预约导师诊断</button>
      <button class="btn ghost wide" type="button" @click="restart">重新测一次</button>
    </section>
  </main>
</template>
