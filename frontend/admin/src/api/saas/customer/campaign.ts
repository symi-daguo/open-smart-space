import request from '@/config/axios'

export const getCampaignPage = (params: any) => request.get({ url: '/saas/customer/campaign/page', params })
export const saveCampaign = (data: any) => request.post({ url: '/saas/customer/campaign/save', data })
export const deleteCampaign = (id: string) => request.delete({ url: '/saas/customer/campaign/delete', params: { id } })
export const getOperatingMap = (deptId?: number) =>
  request.get({ url: '/saas/customer/campaign/operating-map', params: deptId ? { deptId } : {} })
