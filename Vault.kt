package app.veil
import android.content.Context
import android.security.keystore.*
import android.util.Base64
import org.json.*
import java.security.KeyStore
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec

/** AES-GCM encrypted list; the key needs a biometric or screen-lock check within 30 s. */
class Vault(c: Context) {
    private val p = c.getSharedPreferences("vault", Context.MODE_PRIVATE)
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey("vault", null) as SecretKey?)?.let { return it }
        val spec = KeyGenParameterSpec.Builder("vault", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes("GCM").setEncryptionPaddings("NoPadding").setUserAuthenticationRequired(true)
            .setUserAuthenticationParameters(30, KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL).build()
        return KeyGenerator.getInstance("AES", "AndroidKeyStore").apply { init(spec) }.generateKey()
    }
    fun load(): JSONArray {
        val s = p.getString("d", null) ?: return JSONArray()
        val b = Base64.decode(s, Base64.NO_WRAP)
        val x = Cipher.getInstance("AES/GCM/NoPadding")
        x.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b, 0, 12))
        return JSONArray(String(x.doFinal(b, 12, b.size - 12)))
    }
    fun save(a: JSONArray) {
        val x = Cipher.getInstance("AES/GCM/NoPadding")
        x.init(Cipher.ENCRYPT_MODE, key())
        val out = x.iv + x.doFinal(a.toString().toByteArray())
        p.edit().putString("d", Base64.encodeToString(out, Base64.NO_WRAP)).apply()
    }
}
