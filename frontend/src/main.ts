import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { createRouter, createWebHistory } from 'vue-router'
import { useSession } from './session'
import App from './App.vue'
import Login from './Login.vue'
import Home from './Home.vue'
import './style.css'

const app = createApp(App)
app.use(createPinia())
const session = useSession()
const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', component: Home },
    { path: '/handover', component: () => import('./Handover.vue'), meta: { staff: true } },
    { path: '/login', component: Login },
    { path: '/admin/users', component: () => import('./Users.vue'), meta: { admin: true } },
    { path: '/admin/audit', component: () => import('./Audit.vue'), meta: { admin: true } },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
})
router.beforeEach(async to => {
  await session.refresh()
  if (!session.user && to.path !== '/login') return '/login'
  if (session.user && to.path === '/login') return '/'
  if (to.meta.staff && !session.user?.roles.includes('R3')) return '/'
  if (to.meta.admin && !session.admin) return '/'
})
window.addEventListener('session-expired', () => {
  session.user = null
  void router.replace('/login')
})
app.use(router).mount('#app')
