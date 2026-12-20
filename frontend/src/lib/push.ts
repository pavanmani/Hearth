import { request } from './db'

// Device side of push notifications: permission, the browser's subscription, and telling the
// server about it. The server decides what to send and when (backend/Hearth.Api/Push).

export interface PushStatus { public_key: string | null; configured: boolean; subscriptions: number }

export const pushStatus = () => request<PushStatus>('GET', 'push/key')
export const sendTestPush = () => request<{ sent: number; removed: number; failed: number }>('POST', 'push/test')

export const pushSupported = () => 'serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window

/** base64url VAPID key to the bytes pushManager.subscribe wants. */
function keyBytes(base64url: string): Uint8Array<ArrayBuffer> {
  const b64 = base64url.replace(/-/g, '+').replace(/_/g, '/').padEnd(Math.ceil(base64url.length / 4) * 4, '=')
  const raw = atob(b64)
  const out = new Uint8Array(new ArrayBuffer(raw.length))
  for (let i = 0; i < raw.length; i++) out[i] = raw.charCodeAt(i)
  return out
}

export async function currentSubscription(): Promise<PushSubscription | null> {
  if (!pushSupported()) return null
  const reg = await navigator.serviceWorker.getRegistration()
  return (await reg?.pushManager.getSubscription()) ?? null
}

/** Asks for permission, subscribes this device and registers it with the server. */
export async function enablePushOnThisDevice(publicKey: string): Promise<void> {
  if ((await Notification.requestPermission()) !== 'granted') throw new Error('Notifications are blocked. Allow them in the browser or app settings.')
  const reg = await navigator.serviceWorker.ready
  const sub = (await reg.pushManager.getSubscription()) ?? (await reg.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: keyBytes(publicKey) }))
  await request('POST', 'push/subscribe', sub.toJSON())
}

export async function disablePushOnThisDevice(): Promise<void> {
  const sub = await currentSubscription()
  if (!sub) return
  await request('POST', 'push/unsubscribe', { endpoint: sub.endpoint })
  await sub.unsubscribe()
}
