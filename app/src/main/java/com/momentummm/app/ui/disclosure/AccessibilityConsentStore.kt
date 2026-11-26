package com.momentummm.app.ui.disclosure

import android.content.Context

/**
 * Registro, en el teléfono, de la respuesta de la persona al aviso destacado
 * del servicio de accesibilidad.
 *
 * - [acceptedAt]: cuándo tocó «Aceptar y continuar». Sin esa marca, un
 *   servicio que ya estaba activo (porque se activó antes de que existiera el
 *   aviso, o directamente desde los ajustes de Android) vuelve a mostrar el
 *   aviso al abrir la app, para pedir el consentimiento que falta.
 * - [isInviteDismissed]: si cerró con «Ahora no» la tarjeta de Hoy que invita
 *   a activar el bloqueo. Solo oculta la invitación: el aviso de que hay
 *   bloqueos configurados que no se aplican no se puede cerrar.
 *
 * Es SharedPreferences y no DataStore porque se lee de forma síncrona al
 * decidir qué se muestra y se escribe desde el clic de un botón cuyo
 * diálogo desaparece en ese mismo momento.
 */
object AccessibilityConsentStore {

    private const val PREFS = "momentum_a11y_consent"
    private const val KEY_ACCEPTED_AT = "accepted_at"
    private const val KEY_INVITE_DISMISSED = "invite_dismissed"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun acceptedAt(context: Context): Long? =
        prefs(context).getLong(KEY_ACCEPTED_AT, 0L).takeIf { it > 0L }

    fun hasAccepted(context: Context): Boolean = acceptedAt(context) != null

    fun recordAccepted(context: Context, now: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong(KEY_ACCEPTED_AT, now).apply()
    }

    /** «No, gracias»: se borra la marca para que el aviso vuelva a pedir permiso. */
    fun recordDeclined(context: Context) {
        prefs(context).edit().remove(KEY_ACCEPTED_AT).apply()
    }

    fun isInviteDismissed(context: Context): Boolean =
        prefs(context).getBoolean(KEY_INVITE_DISMISSED, false)

    fun dismissInvite(context: Context) {
        prefs(context).edit().putBoolean(KEY_INVITE_DISMISSED, true).apply()
    }
}
