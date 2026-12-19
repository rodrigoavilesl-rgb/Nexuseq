package cl.nexus.eq.nowplaying

import android.service.notification.NotificationListenerService

/**
 * Servicio vacío: su única función es que el usuario le dé «Acceso a notificaciones»,
 * lo que permite a la app leer y controlar las sesiones de medios (Spotify, Deezer…).
 */
class NexusNotificationListener : NotificationListenerService()
