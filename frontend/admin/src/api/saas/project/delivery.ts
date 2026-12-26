import request from '@/config/axios'

export const getDeliveryPage = (params: any) => request.get({ url: '/saas/project/delivery/page', params })
export const getDeliveryStats = (projectId?: string) => request.get({ url: '/saas/project/delivery/stats', params: projectId ? { projectId } : {} })
export const saveDelivery = (data: any) => request.post({ url: '/saas/project/delivery/save', data })
export const completeDelivery = (id: string) => request.put({ url: '/saas/project/delivery/complete', params: { id } })
export const deleteDelivery = (id: string) => request.delete({ url: '/saas/project/delivery/delete', params: { id } })
