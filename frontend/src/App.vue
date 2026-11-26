<script setup lang="ts">
import { useRoute } from 'vue-router'
const route = useRoute()
</script>

<template>
  <el-container class="app-shell">
    <el-aside width="220px" class="app-aside">
      <div class="brand">产业人才需求预测系统</div>
      <el-menu :default-active="route.path" router background-color="#001529" text-color="#bfcbd9" active-text-color="#409eff">
        <el-menu-item index="/dashboard"><span>工作台</span></el-menu-item>
        <el-menu-item index="/collection"><span>数据采集</span></el-menu-item>
        <el-menu-item index="/analysis"><span>多维分析</span></el-menu-item>
        <el-menu-item index="/prediction"><span>预测看板</span></el-menu-item>
        <el-menu-item index="/curriculum"><span>课程体系</span></el-menu-item>
        <el-menu-item index="/report"><span>报告中心</span></el-menu-item>
        <el-menu-item index="/system"><span>系统管理</span></el-menu-item>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header class="app-header">
        <span>{{ (route.meta.title as string) ?? '工作台' }}</span>
      </el-header>
      <el-main class="app-main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
.app-shell { height: 100vh; }
.app-aside { background: #001529; }
.brand { height: 60px; line-height: 60px; text-align: center; color: #fff; font-weight: 600; font-size: 15px; }
.app-header { background: #fff; border-bottom: 1px solid #e8e8e8; display: flex; align-items: center; font-size: 16px; }
.app-main { background: #f0f2f5; padding: 20px; }
</style>
