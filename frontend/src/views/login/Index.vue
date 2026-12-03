<script setup lang="ts">
// M6 / T-053/054：登录页。令牌仅存内存（ADR-04），不落 localStorage、不进 URL。
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { login } from '@/api/auth'
import { errorText } from '@/api/client'

const router = useRouter()
const username = ref('')
const password = ref('')
const loading = ref(false)

async function onSubmit(): Promise<void> {
  if (!username.value || !password.value) {
    ElMessage.warning('请输入用户名与口令')
    return
  }
  loading.value = true
  try {
    await login({ username: username.value, password: password.value })
    ElMessage.success('登录成功')
    // 回跳登录前目标页；无 redirect 则进工作台
    const redirect = router.currentRoute.value.query.redirect
    await router.push(typeof redirect === 'string' && redirect.startsWith('/') ? redirect : '/dashboard')
  } catch (e: unknown) {
    const code = (e as { message?: string })?.message?.match(/E\d+/)?.[0] ?? 'E401'
    ElMessage.error(errorText(code, '登录失败'))
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-wrap">
    <el-card class="login-card">
      <template #header><span class="title">高校产业数据库与人才需求预测系统</span></template>
      <el-form label-width="70px" @submit.prevent="onSubmit">
        <el-form-item label="用户名">
          <el-input v-model="username" autocomplete="username" placeholder="请输入用户名" />
        </el-form-item>
        <el-form-item label="口令">
          <el-input v-model="password" type="password" autocomplete="current-password"
                    placeholder="请输入口令" show-password @keyup.enter="onSubmit" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="onSubmit">登录</el-button>
        </el-form-item>
      </el-form>
    </el-card>
  </div>
</template>

<style scoped>
.login-wrap { height: 100vh; display: flex; align-items: center; justify-content: center; background: #f0f2f5; }
.login-card { width: 420px; }
.title { font-weight: 600; }
</style>
