package cl.duoc.sabaterreno

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import cl.duoc.sabaterreno.data.local.SabaDatabase
import cl.duoc.sabaterreno.data.local.SesionStore
import cl.duoc.sabaterreno.data.repo.SabaRepository
import cl.duoc.sabaterreno.ui.SabaApp
import cl.duoc.sabaterreno.ui.theme.SabaTerrenoTheme

/**
 * Hereda de FragmentActivity porque BiometricPrompt lo exige para poder
 * mostrar su diálogo sobre la pantalla actual.
 */
class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // El repositorio se arma con los clientes HTTP reales de los
        // microservicios y de la API externa; en las pruebas se le pasan dobles.
        val repo = SabaRepository.deProduccion(SabaDatabase.obtener(applicationContext))
        val store = SesionStore(applicationContext)
        setContent {
            SabaTerrenoTheme {
                SabaApp(repo, store)
            }
        }
    }
}
