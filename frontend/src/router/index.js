import { createRouter, createWebHistory } from 'vue-router'
import { ElMessage } from 'element-plus'

import MainLayout from '@/layouts/MainLayout.vue'
import i18n from '@/i18n'
import { useUserStore } from '@/stores/user'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  scrollBehavior(to, from, savedPosition) {
    return savedPosition || { top: 0 }
  },
  routes: [
    {
      path: '/login',
      name: 'login',
      component: () => import('@/views/auth/LoginView.vue'),
      meta: { public: true, title: 'routes.login' },
    },
    {
      path: '/register',
      name: 'register',
      component: () => import('@/views/auth/RegisterView.vue'),
      meta: { public: true, title: 'routes.register' },
    },
    {
      path: '/',
      component: MainLayout,
      children: [
        {
          path: '',
          name: 'home',
          redirect: () => useUserStore().homeRoute,
        },
        {
          path: 'dashboard',
          name: 'dashboard',
          component: () => import('@/views/reports/DashboardView.vue'),
          meta: { roles: ['LIBRARIAN', 'ADMIN'], title: 'routes.dashboard' },
        },
        {
          path: 'books',
          name: 'books',
          component: () => import('@/views/books/BookListView.vue'),
          meta: { title: 'routes.catalogue' },
        },
        {
          path: 'books/:id',
          name: 'book-detail',
          component: () => import('@/views/books/BookDetailView.vue'),
          meta: { title: 'routes.bookDetail' },
        },
        {
          path: 'circulation',
          name: 'circulation',
          component: () => import('@/views/circulation/CirculationView.vue'),
          meta: { roles: ['LIBRARIAN', 'ADMIN'], title: 'routes.circulation' },
        },
        {
          path: 'overdue',
          name: 'overdue',
          component: () => import('@/views/circulation/OverdueView.vue'),
          meta: { roles: ['LIBRARIAN', 'ADMIN'], title: 'routes.overdue' },
        },
        {
          path: 'readers',
          name: 'readers',
          component: () => import('@/views/readers/ReaderListView.vue'),
          meta: { roles: ['LIBRARIAN', 'ADMIN'], title: 'routes.readers' },
        },
        {
          path: 'fines',
          name: 'fines',
          component: () => import('@/views/fines/FineListView.vue'),
          meta: { roles: ['LIBRARIAN', 'ADMIN'], title: 'routes.fines' },
        },
        {
          path: 'my-borrows',
          name: 'my-borrows',
          component: () => import('@/views/portal/MyBorrowsView.vue'),
          meta: { roles: ['READER'], title: 'routes.myBorrows' },
        },
        {
          path: 'my-fines',
          name: 'my-fines',
          component: () => import('@/views/portal/MyFinesView.vue'),
          meta: { roles: ['READER'], title: 'routes.myFines' },
        },
        {
          path: 'profile',
          name: 'profile',
          component: () => import('@/views/portal/ProfileView.vue'),
          meta: { roles: ['READER'], title: 'routes.profile' },
        },
        {
          path: ':pathMatch(.*)*',
          name: 'not-found',
          component: () => import('@/views/NotFoundView.vue'),
          meta: { title: 'routes.notFound' },
        },
      ],
    },
  ],
})

export async function authGuard(to) {
  const userStore = useUserStore()
  const hasToken = Boolean(userStore.token)

  if (to.meta.public) {
    return hasToken ? { name: 'home' } : true
  }

  if (!hasToken) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }

  if (!userStore.user) {
    try {
      await userStore.fetchMe()
    } catch {
      userStore.logout()
      return { name: 'login', query: { redirect: to.fullPath } }
    }
  }

  if (to.meta.roles && !to.meta.roles.includes(userStore.role)) {
    ElMessage.warning(i18n.global.t('errors.forbidden'))
    return { name: 'home' }
  }

  return true
}

router.beforeEach(authGuard)

export default router
