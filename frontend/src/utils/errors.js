import i18n from '@/i18n'

/**
 * Business error codes from docs/API.md §1.4 mapped to localized messages.
 */
export const ERROR_CODE_KEYS = {
  40001: 'errors.codes.invalidParameter',
  40002: 'errors.codes.businessRule',
  40100: 'errors.codes.unauthorized',
  40101: 'errors.codes.badCredentials',
  40300: 'errors.codes.forbidden',
  40400: 'errors.codes.notFound',
  40500: 'errors.codes.methodNotAllowed',
  40600: 'errors.codes.notAcceptable',
  40900: 'errors.codes.conflict',
  41500: 'errors.codes.unsupportedMediaType',
  42200: 'errors.codes.unprocessable',
  42900: 'errors.codes.tooManyRequests',
  50000: 'errors.codes.internal',
}

export function localizedErrorMessage(code, fallback) {
  const key = ERROR_CODE_KEYS[Number(code)]
  if (key) {
    return i18n.global.t(key)
  }
  return fallback || i18n.global.t('errors.requestFailed')
}

export function createRequestError({ message, code = null, status = null, response = null, data = null, serverMessage = null }) {
  const error = new Error(message)
  error.name = 'RequestError'
  error.code = code
  error.status = status
  error.response = response
  error.data = data
  error.serverMessage = serverMessage
  return error
}
