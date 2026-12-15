import { createRouter, createWebHistory } from 'vue-router'
import { ElMessage } from 'element-plus'

import MainLayout from '@/layouts/MainLayout.vue'
import { useUserStore } from '@/stores/user'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: () => import('@/views/auth/LoginView.vue'),
      meta: { public: true, title: 'Sign in' },
    },
    {
      path: '/register',
      name: 'register',
      component: () => import('@/views/auth/RegisterView.vue'),
      meta: { public: true, title: 'Create account' },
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
          meta: { roles: ['LIBRARIAN', 'ADMIN'], title: 'Dashboard' },
        },
        {
          path: 'books',
          name: 'books',
          component: () => import('@/views/books/BookListView.vue'),
          meta: { title: 'Catalogue' },
        },
        {
          path: 'books/:id',
          name: 'book-detail',
          component: () => import('@/views/books/BookDetailView.vue'),
          meta: { title: 'Book detail' },
        },
        {
          path: 'circulation',
          name: 'circulation',
          component: () => import('@/views/circulation/CirculationView.vue'),
          meta: { roles: ['LIBRARIAN', 'ADMIN'], title: 'Circulation desk' },
        },
        {
          path: 'overdue',
          name: 'overdue',
          component: () => import('@/views/circulation/OverdueView.vue'),
          meta: { roles: ['LIBRARIAN', 'ADMIN'], title: 'Overdue loans' },
        },
        {
          path: 'readers',
          name: 'readers',
          component: () => import('@/views/readers/ReaderListView.vue'),
          meta: { roles: ['LIBRARIAN', 'ADMIN'], title: 'Readers' },
        },
        {
          path: 'fines',
          name: 'fines',
          component: () => import('@/views/fines/FineListView.vue'),
          meta: { roles: ['LIBRARIAN', 'ADMIN'], title: 'Fines' },
        },
        {
          path: 'my-borrows',
          name: 'my-borrows',
          component: () => import('@/views/portal/MyBorrowsView.vue'),
          meta: { roles: ['READER'], title: 'My borrows' },
        },
        {
          path: 'my-fines',
          name: 'my-fines',
          component: () => import('@/views/portal/MyFinesView.vue'),
          meta: { roles: ['READER'], title: 'My fines' },
        },
        {
          path: 'profile',
          name: 'profile',
          component: () => import('@/views/portal/ProfileView.vue'),
          meta: { roles: ['READER'], title: 'My profile' },
        },
      ],
    },
    {
      path: '/:pathMatch(.*)*',
      redirect: '/',
    },
  ],
})

router.beforeEach(async (to) => {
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
    ElMessage.warning('You do not have permission to open that page')
    return { name: 'home' }
  }

  return true
})

router.afterEach((to) => {
  document.title = to.meta.title
    ? `${to.meta.title} · Library Management System`
    : 'Library Management System'
})

export default router
