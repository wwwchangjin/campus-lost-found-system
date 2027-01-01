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
    { path: '/', component: Home, meta: { public: true } },
    { path: '/items', component: () => import('./PublicItems.vue'), meta: { public: true } },
    { path: '/items/:id', component: () => import('./ItemDetail.vue'), meta: { public: true } },
    { path: '/guidance', component: () => import('./Guidance.vue'), meta: { public: true } },
    { path: '/posts/lost', component: () => import('./Publish.vue'), meta: { student: true } },
    { path: '/posts/found', component: () => import('./Publish.vue'), props: { found: true }, meta: { student: true } },
    { path: '/posts/mine', component: () => import('./Maintain.vue'), meta: { student: true } },
    { path: '/login', component: Login, meta: { public: true } },
    { path: '/admin/users', component: () => import('./Users.vue'), meta: { admin: true } },
    { path: '/admin/audit', component: () => import('./Audit.vue'), meta: { admin: true } },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
})
router.beforeEach(async to => {
  await session.refresh()
  if (!session.user && !to.meta.public) return '/login'
  if (session.user && to.path === '/login') return '/'
  if (to.meta.student && !session.user?.roles.includes('R2')) return '/'
  if (to.meta.admin && !session.admin) return '/'
})
window.addEventListener('session-expired', () => {
  session.user = null
  void router.replace('/login')
})
app.use(router).mount('#app')
