import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { ElButton, ElDescriptions, ElDescriptionsItem, ElDialog, ElForm, ElFormItem, ElInput, ElTag, ElConfigProvider, ElLoading } from 'element-plus'
import 'element-plus/dist/index.css'
// 官方暗色变量仅在 html.dark 下生效，浅色外观保持不变。
import 'element-plus/theme-chalk/dark/css-vars.css'
import App from './App.vue'
import { router } from './router'
import './styles.css'
import { bootstrapTheme } from './ui/theme'

// 首屏前应用已保存主题，避免闪烁。
bootstrapTheme()

const app = createApp(App).use(createPinia()).use(router)
for (const component of [ElButton, ElDescriptions, ElDescriptionsItem, ElDialog, ElForm, ElFormItem, ElInput, ElTag, ElConfigProvider]) app.use(component)
app.use(ElLoading).mount('#app')
