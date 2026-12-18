import { defineStore } from 'pinia'

import { getMe, login as loginApi } from '@/api/auth'
import i18n from '@/i18n'
import { clearAuth, getStoredUser, getToken, setAuth, setStoredUser } from '@/utils/auth'

export const useUserStore = defineStore('user', {
  state: () => ({
    token: getToken(),
    user: getStoredUser(),
    reader: null,
  }),

  getters: {
    role: (state) => state.user?.role || null,
    isAuthenticated: (state) => Boolean(state.token && state.user),
    isStaff: (state) => ['LIBRARIAN', 'ADMIN'].includes(state.user?.role),
    isAdmin: (state) => state.user?.role === 'ADMIN',
    displayName: (state) =>
      state.reader?.name || state.user?.username || i18n.global.t('common.guest'),
    homeRoute: (state) =>
      ['LIBRARIAN', 'ADMIN'].includes(state.user?.role) ? '/dashboard' : '/books',
  },

  actions: {
    async login(credentials) {
      const data = await loginApi(credentials)
      this.token = data.token
      this.user = data.user
      this.reader = null
      setAuth(data.token, data.user)
      return data
    },

    async fetchMe() {
      const me = await getMe()
      this.user = { id: me.id, username: me.username, role: me.role }
      this.reader = me.reader
      setStoredUser(this.user)
      return me
    },

    logout() {
      this.token = null
      this.user = null
      this.reader = null
      clearAuth()
    },
  },
})
