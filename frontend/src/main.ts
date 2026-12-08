import { createApp } from 'vue'
import { createPinia } from 'pinia'
// Element Plus 按需引入（见 vite.config.ts）：组件与 v-loading 样式由编译器按需注入，
// 这里只需补函数式组件（ElMessage / ElMessageBox / 加载遮罩）的样式，否则弹窗会「有逻辑无外观」。
import 'element-plus/es/components/message/style/css'
import 'element-plus/es/components/message-box/style/css'
import 'element-plus/es/components/loading/style/css'
import './styles/theme.css'
import App from './App.vue'
import router from './router'

createApp(App)
  .use(createPinia())
  .use(router)
  .mount('#app')
