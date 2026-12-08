<script setup></script>

<template>
  <el-container class="app-shell">
    <el-header class="app-header">
      <span class="app-title">Library Management System</span>
    </el-header>
    <el-main class="app-main">
      <router-view />
    </el-main>
  </el-container>
</template>

<style scoped>
.app-shell {
  min-height: 100vh;
}

.app-header {
  display: flex;
  align-items: center;
  background-color: #1f2d3d;
  color: #ffffff;
}

.app-title {
  font-size: 18px;
  font-weight: 600;
  letter-spacing: 0.5px;
}

.app-main {
  background-color: #f5f7fa;
}
</style>
