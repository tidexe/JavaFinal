import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus, { ElMessage } from 'element-plus'
import 'element-plus/dist/index.css'

import App from './App.vue'
import i18n from './i18n'
import router from './router'
import './assets/styles/main.css'

const app = createApp(App)

app.use(createPinia())
app.use(i18n)
app.use(router)
app.use(ElementPlus)

app.config.errorHandler = (error) => {
  console.error(error)
  ElMessage.error(i18n.global.t('errors.unexpected'))
}

app.mount('#app')
