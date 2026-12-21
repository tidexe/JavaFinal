/**
 * Full-page redirect used after session expiry. Isolated so tests can observe it
 * without touching jsdom's non-configurable Location object.
 */
export function redirectToLogin() {
  if (!window.location.pathname.endsWith('/login')) {
    window.location.assign('/login')
  }
}
