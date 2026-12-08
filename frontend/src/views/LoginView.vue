<script setup lang="ts">
import { nextTick, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuth } from '../stores/auth'
import { readStoredTheme, setTheme, type ThemeMode } from '../ui/theme'
import { Grid, Lock, User, Key, ArrowRight, Document, DataAnalysis, Sunny, Moon } from '@element-plus/icons-vue'

const auth = useAuth()
const router = useRouter()
const username = ref('')
const password = ref('')
const busy = ref(false)
const error = ref('')
const errorField = ref('')
const theme = ref<ThemeMode>(readStoredTheme())
const appVersion = typeof __APP_VERSION__ !== 'undefined' ? __APP_VERSION__ : '2026.12.8'

function toggleTheme() {
  theme.value = setTheme(theme.value === 'dark' ? 'light' : 'dark')
}

async function submit() {
  error.value = ''
  errorField.value = ''
  if (!username.value || username.value !== username.value.trim() || username.value.length > 64) {
    error.value = '请填写账号，首尾不能有空白'
    errorField.value = 'username'
    await nextTick()
    document.getElementById('username')?.focus()
    return
  }
  if (!password.value || new TextEncoder().encode(password.value).length > 72) {
    error.value = '密码不能为空，且不能超过 72 个 UTF-8 字节'
    errorField.value = 'password'
    await nextTick()
    document.getElementById('password')?.focus()
    return
  }
  busy.value = true
  try {
    await auth.login(username.value, password.value)
    await router.push(auth.identity ? '/' : '/unavailable')
  } catch (e) {
    error.value = e instanceof Error ? e.message : '登录失败'
    await nextTick()
    document.getElementById('login-error')?.focus()
  } finally {
    busy.value = false
    password.value = ''
  }
}
</script>

<template>
  <main class="login-page">
    <section class="login-intro">
      <div class="brand">
        <span class="brand-mark" aria-hidden="true"><Grid /></span>
        <span class="brand-copy">
          <span class="brand-title">ManagentCenter</span>
          <span class="brand-sub">CONSOLE</span>
        </span>
      </div>

      <div class="login-story">
        <span class="intro-label">企业级基础管理与个人账单工作台</span>
        <h1>统一治理 · 清晰审计</h1>
        <p>将账号权限管理、关键操作留痕与个人财务账单分析整合于一套克制、精确的控制界面。</p>

        <div class="login-pillars" aria-hidden="true">
          <div class="login-pillar">
            <span class="login-pillar-icon"><Key /></span>
            <div>
              <strong>细粒度角色授权</strong>
              <small>按职责分配菜单与操作权限，变更即时生效</small>
            </div>
          </div>
          <div class="login-pillar">
            <span class="login-pillar-icon"><Document /></span>
            <div>
              <strong>全链路审计留痕</strong>
              <small>登录活动与关键变更独立事务记录，可追溯</small>
            </div>
          </div>
          <div class="login-pillar">
            <span class="login-pillar-icon"><DataAnalysis /></span>
            <div>
              <strong>多钱包与多支付渠道记账</strong>
              <small>支持负余额钱包、二级分类目录与收支统计分析</small>
            </div>
          </div>
        </div>
      </div>

      <div class="login-intro-foot">
        <span>系统管理</span><i></i><span>访问控制</span><i></i><span>操作审计</span><i></i><span>个人账单</span><i></i><span>v{{ appVersion }}</span>
      </div>
    </section>

    <section class="login-panel">
      <div class="login-panel-top">
        <span class="login-mobile-brand"><Grid aria-hidden="true" />ManagentCenter</span>
        <div class="account">
          <span class="login-security"><Lock aria-hidden="true" />授权访问</span>
          <button
            type="button"
            class="icon-button"
            :aria-label="theme === 'dark' ? '切换到浅色主题' : '切换到深色主题'"
            :title="theme === 'dark' ? '切换到浅色主题' : '切换到深色主题'"
            :aria-pressed="theme === 'dark'"
            @click="toggleTheme"
          >
            <component :is="theme === 'dark' ? Sunny : Moon" aria-hidden="true" />
          </button>
        </div>
      </div>

      <div class="login-card">
        <h2>登录控制台</h2>
        <p class="muted">使用已授权的平台账号进入工作台</p>

        <form :aria-busy="busy" @submit.prevent="submit">
          <label class="login-field-label" for="username">账号<span class="required-mark">*</span></label>
          <el-input
            id="username"
            v-model="username"
            autocomplete="username"
            maxlength="64"
            placeholder="请输入账号"
            :aria-invalid="errorField === 'username'"
            :aria-describedby="errorField === 'username' ? 'login-error' : 'username-help'"
            :prefix-icon="User"
          />
          <small id="username-help" class="field-hint">账号区分大小写</small>

          <label class="login-field-label" for="password">密码<span class="required-mark">*</span></label>
          <el-input
            id="password"
            v-model="password"
            type="password"
            show-password
            autocomplete="current-password"
            placeholder="请输入密码"
            :aria-invalid="errorField === 'password'"
            :aria-describedby="errorField === 'password' ? 'login-error' : undefined"
            :prefix-icon="Lock"
          />

          <p v-if="error" id="login-error" class="form-error" role="alert" tabindex="-1">{{ error }}</p>

          <el-button native-type="submit" type="primary" :loading="busy" class="full-width">
            {{ busy ? '正在登录…' : '登录' }}
            <ArrowRight v-if="!busy" aria-hidden="true" class="button-icon trailing" />
          </el-button>
        </form>

        <div class="login-support">
          <span>账号或权限问题？</span>
          <strong>请联系平台管理员</strong>
        </div>
      </div>

      <footer class="login-panel-footer">ManagentCenter · 基础管理与个人账单平台</footer>
    </section>
  </main>
</template>
