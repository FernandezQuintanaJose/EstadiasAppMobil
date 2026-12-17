package com.cecapi.app.feature.modulo1_aplicacionprincipal.cuenta
import com.cecapi.app.core.voice.VoiceText

/** Convierte lo que se dicta en el correo o el código de la cuenta, para que no haga falta escribir. */
object DictadoDeDatos {
    private val DIGITOS = mapOf(
        "cero" to "0", "uno" to "1", "una" to "1", "dos" to "2", "tres" to "3", "cuatro" to "4",
        "cinco" to "5", "seis" to "6", "siete" to "7", "ocho" to "8", "nueve" to "9",
    )

    /** "juan punto perez arroba gmail punto com" -> "juan.perez@gmail.com". También deja igual lo ya escrito. */
    fun correo(dicho: String): String {
        // Primero los números dichos con palabra (cuando son una palabra suelta), y después los símbolos.
        var texto = " " + dicho.trim().lowercase().split(Regex("\\s+")).joinToString(" ") { DIGITOS[it] ?: it } + " "
        listOf(
            " arroba " to "@", " guion bajo " to "_", " guión bajo " to "_", " guion medio " to "-",
            " guion " to "-", " guión " to "-", " punto " to ".", " más " to "+", " signo mas " to "+",
        ).forEach { (palabra, simbolo) -> texto = texto.replace(palabra, simbolo) }
        return quitarAcentos(texto.replace(Regex("\\s+"), ""))
    }

    /** "uno dos tres, 4 5 6" -> "123456". Ignora lo que no sea número. */
    fun codigo(dicho: String): String =
        VoiceText.normalize(dicho).split(Regex("[^\\p{L}\\p{N}]+"))
            .joinToString("") { DIGITOS[it] ?: it.filter(Char::isDigit) }

    /** El código dígito por dígito, para decirlo y que la persona lo compruebe. */
    fun deletrear(codigo: String): String = codigo.toList().joinToString(", ")

    /** El servidor (como la web y Windows) guarda el usuario sin acentos. */
    fun quitarAcentos(texto: String): String =
        java.text.Normalizer.normalize(texto, java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
}
