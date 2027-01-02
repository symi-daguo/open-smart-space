import type { App } from 'vue'
import { Icon } from './Icon'
import { Permission } from './Permission'
import TableEmptyState from './TableEmptyState/index.vue'

export { Icon, registerIcons } from './Icon'
export type { IconRegistry } from './Icon'

export const setupGlobCom = (app: App<Element>): void => {
  app.component('Icon', Icon)
  app.component('Permission', Permission)
  app.component('TableEmptyState', TableEmptyState)
}
