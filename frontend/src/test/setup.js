import { config } from '@vue/test-utils'

// jsdom does not implement ResizeObserver / matchMedia, both of which Element Plus
// components touch while mounting.
class ResizeObserverStub {
  observe() {}
  unobserve() {}
  disconnect() {}
}

globalThis.ResizeObserver = globalThis.ResizeObserver || ResizeObserverStub

if (!window.matchMedia) {
  window.matchMedia = (query) => ({
    matches: false,
    media: query,
    onchange: null,
    addListener() {},
    removeListener() {},
    addEventListener() {},
    removeEventListener() {},
    dispatchEvent() {
      return false
    },
  })
}

// Silence Vue's production tip noise while keeping real warnings.
config.global.renderStubDefaultSlot = true
